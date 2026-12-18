---
title: Module shared — nền dùng chung (tenant, lỗi, mã hoá, cache, dữ liệu mẫu)
category: reference
status: draft
owner: backend
updated: 2026-12-18
---
# Module shared — nền dùng chung

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Nhân dùng chung (shared kernel) của backend: tách dữ liệu theo công ty, mô hình lỗi RFC 9457, mã hoá trường nhạy cảm và
băm mật khẩu, cache, outbox, phân trang, khoá lạc quan, khung dữ liệu mẫu dev. Module **mở**
(`@ApplicationModule(type = OPEN)`): mọi module dùng được, còn shared không phụ thuộc module nào. Hình thành qua TASK-009,
TASK-046, TASK-012, TASK-049, TASK-050.

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/shared/` (`tenant/`, `crypto/`, `cache/`, `devseed/`, `redis/`, `text/`, `internal/{config,controller,web}`) |
| Migration | `V202612091100__shared_baseline.sql` (bật extension `btree_gist`); hàm RLS `app_company_visible` nằm ở migration organization |
| Test | `GlobalExceptionHandlerTest`, `PageResponseTest`, `TenantIsolationIntegrationTest` (nằm trong gói test organization); ca kiểm thử `docs/qa/TASK-046.md`, `TASK-050.md` |

## Tách dữ liệu theo công ty (ADR-0003)
Hai lớp, cả hai lấy từ một nguồn duy nhất là `CurrentTenant` (code nghiệp vụ lấy công ty từ đây, **không bao giờ** từ body
request):
1. **Hibernate filter** (`TenantFilters`): entity kế thừa `GroupScopedEntity` / `CompanyScopedEntity` chỉ tải dòng của tập
   đoàn / công ty người gọi thấy.
2. **RLS PostgreSQL** (`TenantAwareDataSource`): mỗi lần lấy connection, ghi `app.group_id`, `app.company_ids`,
   `app.all_companies` để policy RLS đọc; giá trị luôn bị ghi đè, không sót từ lần dùng trước.

- `TenantContext.none()` là mặc định: không biết người gọi thì không thấy gì (fail-closed).
- `TenantResolver` (identity cài: `SessionTenantResolver`) tính ngữ cảnh từ phiên và **không được truy vấn DB** — nó chạy
  đúng lúc connection đang được mở.
- Việc hệ thống (seed, job, test) chạy với ngữ cảnh tường minh qua `CurrentTenant.callAs(context, work)`, và phải mở
  **transaction mới** bên trong để connection nhận ngữ cảnh đó.

## Lỗi và phản hồi API
- Mọi lỗi là RFC 9457 problem details có thêm `code` và `correlationId` (`GlobalExceptionHandler`, `ProblemDetails`); lỗi bất
  ngờ không lộ message hay stack trace; tên ràng buộc và SQL chỉ nằm trong log. Với phản hồi đã commit hoặc `text/event-stream` (SSE), `GlobalExceptionHandler` bỏ qua sạch `AsyncRequestTimeoutException` / `AsyncRequestNotUsableException` ở mức `DEBUG` (ADR-0024).
- Lỗi nghiệp vụ: `throw new BusinessException(code[, detail[, facts]])`; mỗi module khai một enum cài `ErrorCode` (mã ổn định,
  cũng là khoá i18n ở frontend). Mã chung: `CommonErrorCode` (`VALIDATION_FAILED` 400, `UNAUTHENTICATED` 401, `FORBIDDEN`
  403, `NOT_FOUND` 404, `CONFLICT` 409, `INTERNAL_ERROR` 500).
- `X-Correlation-Id`: đọc từ request hoặc sinh mới, đưa vào MDC và trả lại ở response; giá trị dị dạng bị thay (`CorrelationIdFilter`).
- Danh sách trả `PageResponse` (trang tính từ 0, `size` tối đa 100).
- `GET /api/v1/health` — liveness, không cần đăng nhập.

## Khoá lạc quan (TASK-049)
Lệnh sửa gửi kèm `version` người dùng đã thấy; `StaleEdits.check(seen, current)` trả 400 khi thiếu `version`, 409 khi đã
cũ. `@Version` của `BaseEntity` vẫn chặn các transaction chồng nhau. Frontend: 409 thì đóng form cũ và tải lại (LESSONS 2026-12-10).

## Thực thể nền
`BaseEntity`: id UUIDv7 (ADR-0008), cột `created_at/by`, `updated_at/by` (điền tự động từ `CurrentUser`, để trống cho việc
hệ thống) và `version`. `CurrentUser` là giao diện của người đăng nhập để shared không phụ thuộc identity.

## Mã hoá (ADR-0013, BR-03)
- `FieldCipher`: AES-256-GCM cho trường nhạy cảm, lưu `key_version (1 byte) ‖ IV (12) ‖ ciphertext + tag (16)`; byte version
  cũng được xác thực, nên sửa dữ liệu lưu là lỗi khi giải mã. Dùng qua `@Convert(converter = EncryptedStringConverter.class)`.
- `BlindIndex`: HMAC-SHA256 có khoá riêng, để kiểm trùng cột mã hoá mà không giải mã (vd. CCCD của employee).
- Khoá: `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY` (base64 của 32 byte, từ môi trường); thiếu hoặc sai độ dài thì ứng dụng
  không khởi động. Khoá không bao giờ ghi log.
- Mật khẩu: Argon2id sau `DelegatingPasswordEncoder` (tiền tố `{argon2}`), mặc định m = 19 MiB, t = 2, p = 1.

## Cache, Redis, outbox, thời gian
- Một `CacheManager` duy nhất (ADR-0011): Redis bật `.transactionAware()` (chỉ ghi/evict sau commit), giá trị JSON qua Jackson 3 (`BasicPolymorphicTypeValidator` cho phép `vn.hrmpig.`, `java.util.`, `java.time.`, `java.math.`, `java.lang.`), TTL và công tắc theo từng cache trong `app.cache.*`; `app.cache.enabled=false` biến mọi cache thành no-op. Cả 4 cache trong `CacheNames` đều đã nối (`TASK-093`): `role-permissions` (15m, `AccessService`), `org-unit-tree` (30m, `OrganizationCache`), `company-settings` (30m, `OrganizationCache`), `leave-types` (1h, `LeavePolicyCache`). Redis trên dev/staging/prod dùng `--maxmemory-policy volatile-lru` (prod `384mb` trong limit `512m`) để không thu hồi tập `hrm:session:index:*` không TTL (`ADR-0004`).
- Hibernate JDBC batching (`application.yml`, `TASK-093`): bật `jdbc.batch_size: 50`, `jdbc.batch_versioned_data: true`, `order_inserts: true`, `order_updates: true` (mọi entity đều dùng UUIDv7, 0 `IDENTITY`).
- Mọi tiền tố khoá Redis ở `RedisKeys`: `hrm:cache:`, `hrm:session`, `jobs:`, `lock:`, `hrm:pubsub:`. Mọi tác vụ `@Scheduled` dùng chung (13/14, kể cả `OutboxRetryConfig.resubmit`) đều gắn `@SchedulerLock` tên duy nhất (`SchedulerLockConfig`, `SchedulerLockAuditTest`) và cron cố định `zone = "Asia/Ho_Chi_Minh"`; ngoại lệ duy nhất là `NotificationSseRegistry.sendHeartbeats` (socket cục bộ từng JVM, `ADR-0024`).
- `RedisPubSub` (`shared/redis/`, `TASK-088`, `ADR-0024`): cổng phát/nghe Redis Pub/Sub dùng chung (`StringRedisTemplate` + `RedisMessageListenerContainer`) giúp module nghiệp vụ (như `notification`) quạt tin đa instance mà vẫn giữ quy tắc `ArchitectureTest.redisOnlyInShared`.
- `RedisStreamQueue` / `SpringRedisStreamQueue` (`shared/redis/`, `TASK-076`, `ADR-0005`): hàng đợi Redis Streams dùng chung (`jobs:<stream>`, consumer group `hrm`, cấu hình `app.redis.streams.*`) hỗ trợ `XGROUP CREATE ... MKSTREAM`, `XREADGROUP`, `XACK`, thử lại giãn cách luỹ thừa tới `max-retries` (mặc định 5) rồi chuyển `jobs:dead` kèm callback `onDeadLetter`, và đóng vòng lặp sạch khi `@PreDestroy` / `DisposableBean`.
- Outbox (Spring Modulith, ADR-0005): các listener gửi email (`NotificationEmailListener`, `AdvanceMailer`, `InvitationMailer`, `LoginAlertMailer`) dùng `@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)` (`TASK-093`) để chạy SMTP hoàn toàn ngoài giao dịch DB (tránh giữ HikariPool tới 15 s/email), chỉ mở `TransactionTemplate` ngắn cho đọc/ghi DB; sự kiện lỗi vẫn ở lại `event_publication` (`FAILED`) và được `OutboxRetryConfig.resubmit()` (dưới ShedLock `shared:outbox-retry`) gửi lại theo `app.outbox.*`.
- Thời gian: tiêm `Clock` (`ClockConfig`), không gọi `now()` trực tiếp.
- Nhập Excel (`shared/excel/ExcelImports`, `TASK-067`): ô công thức (`CellType.FORMULA`) đọc giá trị đã lưu trong tệp (cached result, không chạy `FormulaEvaluator`); ô công thức lỗi hoặc chưa có giá trị lưu được coi là trống.

## Dữ liệu mẫu dev (TASK-050, TASK-082)
- Chỉ tồn tại khi `APP_SEED_DEMO=true` **và** cookie phiên không Secure (`APP_COOKIE_SECURE=false`, tức dev http) —
  `DevSeedEnabled`; staging/prod giữ `APP_SEED_DEMO=false`.
- Mỗi module cài một `DevSeedStep` (`@DevSeedOnly`, thứ tự: organization 10, identity 20, employee 30, leave 35, unit-head 40, attendance 45, asset/document 55, advance/onboarding/payroll/workflow 60, correspondence 70, calendar 85, notification 90), seed **dữ liệu của
  chính nó** (ưu tiên qua service của nó, hoặc trực tiếp qua repository khi cần giữ đúng tác giả/thời điểm lịch sử và tránh bắn email outbox thật như `NotificationDevSeed`), nên kiểm quyền, mã hoá, cấp mã và nhật ký chạy đúng quy tắc nghiệp vụ. Request gửi qua service phải qua
  `DevSeedValidation.valid` vì seed gọi service trực tiếp, bỏ qua `@Valid` của controller.
- `DevSeedContext` truyền id giữa các bước và quy ước email tài khoản mẫu (`<tiền tố>.<mã công ty>@hrm.local`).
- Chỉ seed khi DB chưa có công ty nào; khởi động lại không thêm bản thứ hai.

## Văn bản định dạng & lọc HTML (TASK-062)
- `HtmlSanitizer` (`shared/text/`): lọc HTML bằng OWASP Java HTML Sanitizer theo whitelist (`p`, `br`, `strong`, `em`, `u`, `s`, `ul`, `ol`, `li`, `a[href http/https/mailto]` kèm `rel=noopener`); chuỗi HTML rỗng (`<p></p>`) chuẩn hoá về `null`.
- Frontend `shared/ui/`: `RichTextEditor` / `RichTextView` (TipTap, chỉ đọc qua schema, không dùng `dangerouslySetInnerHTML`), `formRules.ts` (`endNotBefore`, `richTextMax`, `rangeStartRequired`, `allOrNone`, `notBeforeDay`).
- Frontend tiền VND (TASK-065): `shared/ui/money.ts` (`formatVnd` hiển thị `1.500.000 đ`, `formatVndInput`, `parseVnd` bỏ mọi ký tự không phải số, `MAX_VND` = 999.999.999.999.999) và `MoneyInput` (ô nhập số nguyên, nhóm nghìn bằng dấu chấm, hậu tố ₫, nhận chuỗi dán như `1.500.000 ₫`). Mọi ô nhập số tiền dùng `MoneyInput`; rule `required` / `min` đặt trên `Form.Item` như cũ.
- Khoảng ngày "từ – đến" trong form dùng một `DatePicker.RangePicker` (`allowEmpty={[false, true]}` khi ngày kết thúc để trống được) thay vì hai ô rời: gán ca, đơn từ `DATE_RANGE`, hợp đồng lao động, kiêm nhiệm (TASK-065).

## Hiệu năng Frontend: QueryClient, i18n lazy và ranh giới shell (TASK-089)
- **TanStack Query mặc định (`frontend/src/shared/api/queryDefaults.ts`, `frontend/src/app/providers.tsx`):** `createAppQueryClient()` đặt `staleTime = 30s`, `gcTime = 5m`, `refetchOnWindowFocus = false`, và `shouldRetryQuery` không retry lỗi `ApiError` `4xx` (`400..499`), chỉ retry tối đa 1 lần cho lỗi mạng / `5xx`. Danh mục tham chiếu ít đổi (`useCompanies`, `useUnits`, `useRoles`, `EmployeeSelect`) dùng `REFERENCE_STALE_TIME = 5m` và tái sử dụng chung `unitsQueryOptions` / `rolesQueryOptions` / `fetchEmployeesPage` (`shared/api/employees.ts`).
- **i18n nạp động (`frontend/src/shared/i18n/index.ts`):** `vi.ts` sẵn sàng đồng bộ khi khởi động; `en.ts` được nạp động qua `BackendModule` khi gọi `setLanguage('en')` / `i18n.changeLanguage('en')`, đồng bộ `dayjs.locale`.
- **Shell entrypoints & Vite 8 chunking (`frontend/.dependency-cruiser.cjs`, `frontend/vite.config.ts`):** feature có thành phần gắn khung ứng dụng (`notification/shell.ts`, `identity/shell.ts`) xuất riêng thành phần nhẹ cho `router.tsx` để không phá lazy-load trang; `vite.config.ts` tách vendor bằng `rolldownOptions.output.codeSplitting.groups` (`tags: ['$initial']` cho `vendor-react`, `vendor-i18n`, `vendor-antd-rc`, `vendor-antd`; giữ lazy `vendor-tiptap`, `vendor-echarts`). `useWorkingCompany()` memoize tham chiếu và `HomePage` prefetch chunk `reporting` sớm cho người có quyền `REPORTS:VIEW`.

## Điểm dễ sai
- Đọc toàn tập đoàn trong một request thường: phải `callAs` + transaction mới (`REQUIRES_NEW`); RLS gắn vào connection lúc lấy.
- Thêm entity thuộc công ty mà không kế thừa `CompanyScopedEntity` hoặc thiếu policy RLS → lọt dữ liệu chéo công ty; thêm ca
  vào `TenantIsolationIntegrationTest`.
- Thêm cache mới: khai tên ở `CacheNames`, TTL trong `app.cache.specs`, và nói rõ sự kiện nào xoá nó.
- Module mới có dữ liệu mẫu → thêm một `DevSeedStep`, không ghi thẳng vào bảng của module khác.
