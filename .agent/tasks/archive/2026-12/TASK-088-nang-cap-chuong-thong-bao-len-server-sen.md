---
id: TASK-088
title: Nâng cấp chuông thông báo lên Server-Sent Events (SSE) qua Redis Pub/Sub
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G2
change: 
depends_on: []
assignee:
branch: feature/TASK-088-nang-cap-chuong-thong-bao-len-server-sen
worktree: ../HRM-TASK-088
issue:
created: 2026-12-17
plan_approved: Tùng Nguyễn 2026-12-17 11:49
started: 2026-12-17
done: 2026-12-17
---
# TASK-088 — Nâng cấp chuông thông báo lên Server-Sent Events (SSE) qua Redis Pub/Sub
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish. -->

## 1. Understand
Source: Kế hoạch tổng thể nâng cấp realtime thông báo (đã thống nhất với Tùng Nguyễn, 2026-12-17), nối tiếp `TASK-030` (`US-15`, `US-16`, `US-17`, `BR-19`), `ADR-0004`, `ADR-0005`, `ADR-0011`, `docs/modules/notification.md` và `docs/adr/0024-thong-bao-realtime-sse-va-redis-pubsub.md`.

### Hiện trạng đã đọc & đo đạc trên nhánh gốc
- **Backend (`vn.hrmpig.notification`):**
  - `NotificationController.java` có 4 endpoint REST (`GET /companies/{companyId}/notifications`, `GET .../unread-count`, `POST /notifications/{id}/read`, `POST .../read-all`), chưa có endpoint đẩy realtime (`docs/modules/notification.md:14`).
  - Mọi nguồn tạo thông báo (`AnnouncementService.publish`, `WorkflowNotificationListener`, `CalendarNotificationListener`, `CorrespondenceNotificationListener`) đều đi qua một điểm tập trung `NotificationService.createAndQueueEmails(...)`. Các thao tác đánh dấu đã đọc nằm tại `NotificationService.markRead`, `NotificationService.markAllRead` và `AnnouncementQueryService.get`.
  - `application.yml` bật `spring.threads.virtual.enabled: true`, `spring.jpa.open-in-view: false`, `spring.session.data.redis.repository-type: indexed` (bật Redis keyspace notifications phát `SessionDeletedEvent` / `SessionExpiredEvent`), hạn phiên `30m`.
  - `AccountService.lock(id)` (`AccountService.java:184-193`) chỉ đặt trạng thái `DISABLED` mà chưa gọi `sessions.endAll(id)` như `ADR-0004` quy định — với kết nối SSE dài, tài khoản bị khoá sẽ vẫn nhận đẩy cho đến khi kết nối xoay vòng nếu không thu hồi phiên ngay.
  - `ArchitectureTest.redisOnlyInShared` (`ArchitectureTest.java:76-84`) cấm mọi package ngoài `shared.cache`, `shared.redis`, `identity` import `org.springframework.data.redis..`.
  - `frontend/nginx.conf:14-25` chưa có `proxy_buffering off`, `proxy_http_version 1.1`, `proxy_set_header Connection ""`, `gzip off` nên Nginx dev sẽ đệm chunk SSE; `compose.prod.yaml:26` & `compose.staging.yaml:26` đặt Traefik `respondingTimeouts.writeTimeout=360s` và `deploy/traefik/dynamic.yml:21` đặt `idleConnTimeout: 90s`.
- **Frontend (`frontend/src/features/notification/`):**
  - `useUnreadCount` (`useNotificationApi.ts:51-67`) polling `GET .../unread-count` mỗi `60_000 ms`, gây độ trễ tới 60s và vô tình gia hạn phiên Redis mỗi phút (vô hiệu hạn phiên 30m của `ADR-0004`).
  - `useCompanyUnits` (`useNotificationApi.ts:200-214`) bị lặp lại với `useUnits` đã xuất công khai ở `frontend/src/features/organization/index.ts:6`.

**Mục tiêu kỳ vọng:** Nâng cấp chuông thông báo sang đẩy realtime qua Server-Sent Events (`GET /api/v1/companies/{companyId}/notifications/stream`) quạt tin đa instance qua Redis Pub/Sub trong `shared/redis` (không chứa PII), tự động đồng bộ nhiều tab, thu hồi tức thì khi đăng xuất/hết hạn/khoá tài khoản, an toàn sau Nginx & Traefik, tự fallback về polling 60s khi mất kết nối, và loại bỏ hook `useCompanyUnits` trùng lặp.

## 2. Clarifications
- [x] Actor & permission — Mọi tài khoản đã đăng nhập trong công ty được mở `GET /api/v1/companies/{companyId}/notifications/stream` và chỉ nhận tín hiệu thông báo của chính `(companyId, caller.accountId())`. Chưa đăng nhập → `401`; công ty không thuộc phạm vi xem (`!organization.companyVisible(companyId)`) → `404`.
- [x] Data & validation — Endpoint SSE nhận `companyId` (UUID path param), trả `text/event-stream` kèm `Cache-Control: no-cache, no-transform` và `X-Accel-Buffering: no`. Sự kiện SSE gồm `connected`, `notification`, `heartbeat`; dữ liệu JSON của `notification` tuân schema `NotificationStreamEvent` trong `docs/api/openapi.yaml` (`reason: CREATED | READ`, `kind`, `notificationId`, `occurredAt`) — không chứa PII (tiêu đề, nội dung, họ tên) trên Redis Pub/Sub hay SSE.
- [x] Edge cases — Giới hạn tối đa `5` kết nối/tài khoản (mở thứ 6 → đóng FIFO emitter cũ nhất); trần toàn cục `2000` kết nối (vượt trần → từ chối sạch `503`); rollback transaction DB → không phát SSE (chỉ phát ở `TransactionPhase.AFTER_COMMIT`); lỗi `IOException` / `AsyncRequestNotUsableException` khi client đóng tab được dọn emitter sạch không spam `ERROR`; đổi công ty trên header đóng stream cũ và mở stream mới; shutdown ứng dụng đóng toàn bộ emitter ngay lập tức.
- [x] Errors — Chưa đăng nhập → `401 COMMON_UNAUTHENTICATED`; công ty không hiển thị với caller → `404 COMMON_NOT_FOUND`; vượt trần kết nối toàn cục → `503 NTF_STREAM_CAPACITY_EXCEEDED` (RFC 9457 `application/problem+json`). Trên trình duyệt, khi `EventSource` gặp `onerror`, frontend bật lại fallback polling 60s, thăm dò `GET .../unread-count` qua `api.GET` (nếu `401` thì kích hoạt `onUnauthorized` → `/login` và dừng reconnect vĩnh viễn), còn lỗi mạng tạm thời thì backoff nối lại `2s → 4s → 8s → 16s → 30s` và đồng bộ lại ngay khi nhận `connected`.
- [x] Numbers — Heartbeat `PT25S` (nhỏ hơn `idleConnTimeout: 90s` của Traefik); TTL xoay vòng emitter `PT4M` (240s, nhỏ hơn `300s` Nginx và `360s` Traefik `writeTimeout`); tối đa `5` emitter/tài khoản; trần toàn cục `2000` emitter; giãn refetch `0–500ms` cho sự kiện `ANNOUNCEMENT` để tránh dội truy vấn đồng thời; fallback polling `60_000 ms` khi mất kết nối SSE.
- [x] State — Vòng đời emitter: `OPEN` → gửi `connected` → nhận `notification` / `heartbeat` → `CLOSED` (do timeout `4m`, `SessionDestroyedEvent`, FIFO eviction, client ngắt kết nối, hoặc `@PreDestroy` shutdown). Vòng đời hook frontend: `connecting` → `connected` (tắt polling, resync) ↔ `disconnected` (bật fallback polling 60s, backoff nối lại) → `closed` (unmount / đổi công ty / `401`).
- [x] Integrations — Redis Pub/Sub qua `vn.hrmpig.shared.redis` kênh `hrm:pubsub:notifications` (cùng Redis 7 của `ADR-0001`/`ADR-0004`, không thêm dependency mới). Spring Session Redis keyspace notifications (`repository-type: indexed`) phát `SessionDestroyedEvent` trên mọi instance. Nginx dev (`frontend/nginx.conf`) tắt buffering cho đường dẫn `/notifications/stream`. Không đụng `NotificationDevSeed` (thuộc `TASK-082`).
- [x] Scope — Đẩy realtime SSE cho chuông thông báo + Redis Pub/Sub ở `shared/redis` + bảo mật/thu hồi phiên khi khoá tài khoản + cấu hình Nginx SSE + OpenAPI/apigen + thay `useCompanyUnits` bằng `useUnits` từ `organization` + ADR-0024 + test & tài liệu sống. Không làm `NotificationDevSeed`, không sửa `providers.tsx`/`router.tsx`/`vite.config.ts`/`notification/index.ts`, không tạo migration DB, không hiển thị toast khi có thông báo mới.

CONFIRMED: Tạo và phê duyệt ADR-0024 (SSE + Redis Pub/Sub trên kênh `hrm:pubsub:notifications` nằm trong `vn.hrmpig.shared.redis`, không đưa PII vào Redis). (Tùng Nguyễn, 2026-12-17)
CONFIRMED: Cho phép `DispatcherType.ASYNC` trong `SecurityConfig`, xử lý sạch lỗi async đã commit trong `GlobalExceptionHandler`, lắng nghe `SessionDestroyedEvent` đóng emitter theo `sessionId`, và bổ sung `sessions.endAll(id)` vào `AccountService.lock(id)` theo `ADR-0004` để tài khoản bị khoá ngắt SSE tức thì. (Tùng Nguyễn, 2026-12-17)
CONFIRMED: Cấu hình Nginx riêng cho `/notifications/stream` + header `X-Accel-Buffering: no`, heartbeat `PT25S`, xoay vòng emitter `PT4M`, tối đa `5` kết nối/tài khoản (FIFO) và trần `2000`, không giữ `synchronized` qua `emitter.send`, phát tín hiệu ở `@TransactionalEventListener(AFTER_COMMIT)`. (Tùng Nguyễn, 2026-12-17)
CONFIRMED: Frontend chỉ cập nhật badge chuông và danh sách popover/trang thông báo (không hiện toast mặc định), tắt polling 60s khi SSE kết nối, fallback 60s khi mất kết nối, thăm dò `unread-count` để xử lý `401` → `/login`, giãn ngẫu nhiên `0–500ms` cho `ANNOUNCEMENT`, resync ngay khi nhận `connected`. (Tùng Nguyễn, 2026-12-17)
CONFIRMED: Tách độc lập với `TASK-082`, không tạo `NotificationDevSeed` hay chạm `*DevSeed`. (Tùng Nguyễn, 2026-12-17)

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Tạo ADR-0024 cho SSE + Redis Pub/Sub? | Có, phê duyệt ADR-0024 trong master plan | Tùng Nguyễn / 2026-12-17 |
| 2 | Bổ sung `sessions.endAll(id)` trong `AccountService.lock(id)` để ngắt SSE tức thì? | Có, khớp ADR-0004 | Tùng Nguyễn / 2026-12-17 |
| 3 | Khi nhận SSE có hiện toast hay chỉ cập nhật badge + danh sách? | Chỉ cập nhật badge + danh sách (không toast) | Tùng Nguyễn / 2026-12-17 |
| 4 | Hành vi khi SSE gián đoạn? | Fallback polling 60s, probe 401 → `/login`, resync khi nối lại | Tùng Nguyễn / 2026-12-17 |
| 5 | Có gộp `NotificationDevSeed` từ `TASK-082` không? | Không, giữ độc lập hoàn toàn với `TASK-082` | Tùng Nguyễn / 2026-12-17 |

## Acceptance criteria
- [x] AC1 — Given người dùng B đã đăng nhập trong công ty C và mở `NotificationBell` When người dùng A đăng thông báo nội bộ hoặc gửi/duyệt đơn từ nhắm tới B Then B nhận sự kiện SSE `notification` trong < 2 giây (kèm header `X-Accel-Buffering: no`), badge chuông và danh sách cập nhật tức thì mà không cần tải lại hay chờ polling 60 giây, và không hiện toast.
- [x] AC2 — Given người dùng B mở 2 tab cùng công ty C When B đánh dấu đã đọc 1 thông báo, mở chi tiết thông báo nội bộ, hoặc bấm "Đọc tất cả" ở tab 1 Then tab 2 nhận sự kiện SSE `READ` và cập nhật giảm số chưa đọc ngay lập tức.
- [x] AC3 — Given tín hiệu thông báo được phát lên kênh Redis Pub/Sub `hrm:pubsub:notifications` qua `vn.hrmpig.shared.redis` When có emitter kết nối trên công ty và tài khoản tương ứng Then sự kiện chỉ giao đúng các emitter khớp `(companyId, accountId)`, và thông điệp trên Redis không chứa PII (tiêu đề, nội dung, họ tên).
- [x] AC4 — Given người dùng chưa đăng nhập hoặc không thuộc công ty C When gọi `GET /api/v1/companies/{C}/notifications/stream` Then hệ thống trả `401` hoặc `404`; Given phiên của người dùng B bị đăng xuất, hết hạn, thu hồi hoặc tài khoản bị khoá (`AccountService.lock`) When `SessionDestroyedEvent` phát ra Then emitter SSE đang mở của B bị đóng ngay và frontend chuyển về `/login` không lặp kết nối vô hạn.
- [x] AC5 — Given kết nối SSE chạy qua Nginx (`frontend/nginx.conf`) hoặc Traefik (`writeTimeout=360s`) When giữ kết nối dài hoặc gián đoạn mạng Then server gửi heartbeat mỗi `25s`, xoay vòng emitter sau `4m`, đóng FIFO emitter cũ nhất khi vượt `5` kết nối/tài khoản, từ chối sạch khi vượt trần toàn cục, đóng hết emitter lúc shutdown, bỏ qua sạch lỗi broken pipe, còn frontend tự bật fallback polling `60s` khi đứt kết nối và resync ngay khi nhận `connected`.
- [x] AC6 — Given thay đổi hoàn tất (kể cả thay `useCompanyUnits` bằng `useUnits` từ `organization`) When chạy `kit-run api`, `kit-run apigen`, `ArchitectureTest`, `ModularityTest`, và `kit-run testcov` Then toàn bộ kiểm tra hợp đồng, kiến trúc, linter và độ phủ ≥ 70% đều xanh.

## Out of scope
- Không tạo `NotificationDevSeed` hay sửa bất kỳ `*DevSeed` nào (phạm vi `TASK-082`).
- Không thay đổi schema DB / tạo migration Flyway, không thay đổi `NotificationFacade` hay đồ thị phụ thuộc module `.agent/rules/project/modules.md`.
- Không sửa `frontend/src/app/providers.tsx`, `frontend/src/app/router.tsx`, `frontend/vite.config.ts`, `frontend/src/features/notification/index.ts`.
- Không thêm WebSocket/STOMP, cấu hình bật/tắt kênh thông báo theo người dùng, hay thông báo trình duyệt (Web Push).

## 3. Solution
### Approach
1. **Shared Redis Pub/Sub (`vn.hrmpig.shared.redis`) — tuân thủ `ArchitectureTest.redisOnlyInShared`:**
   - Thêm hằng số `RedisKeys.PUBSUB_PREFIX = "hrm:pubsub:"` vào `RedisKeys.java`.
   - Thêm interface công khai `RedisPubSub` (`publish(String channel, String payload)`, `subscribe(String channel, Consumer<String> listener)`) và cấu hình `RedisPubSubConfig` / `SpringRedisPubSub` dùng `StringRedisTemplate` + `RedisMessageListenerContainer` trên `RedisConnectionFactory` sẵn có (không thêm dependency Maven; tương tự mẫu `SchedulerLockConfig.java`).
2. **Bảo mật, thu hồi phiên & xử lý lỗi async (`identity`, `shared`, `nginx`):**
   - `SecurityConfig.java`: thêm `.dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()` trong `authorizeHttpRequests` (xác thực/phân quyền đã chạy ở `DispatcherType.REQUEST`), và kiểm tra `if (response.isCommitted()) return;` trong `write(...)`.
   - `AccountService.java`: gọi `sessions.endAll(id)` trong `lock(UUID id)` (khớp `ADR-0004:26` và tái sử dụng `AccountSessions` đã tiêm sẵn).
   - `GlobalExceptionHandler.java`: ghi đè `handleAsyncRequestTimeoutException` và bắt `AsyncRequestNotUsableException` để trả `null` ở mức `DEBUG` khi response đã commit hoặc là `text/event-stream` (không ghi đè JSON và không log `ERROR`).
   - `frontend/nginx.conf`: thêm `location ~ ^/api/v1/companies/[^/]+/notifications/stream$` với `proxy_http_version 1.1; proxy_set_header Connection ""; proxy_buffering off; proxy_cache off; gzip off; proxy_read_timeout 360s;`.
   - `application.yml`: thêm khối cấu hình `app.notification.sse` (`timeout: PT4M`, `heartbeat-interval: PT25S`, `max-connections-per-account: 5`, `max-total-connections: 2000`).
3. **Backend SSE trong module `notification` (`vn.hrmpig.notification.internal`):**
   - `NotificationStreamReason` (`CREATED`, `READ`), `NotificationStreamSignal` (Spring event nội bộ mang `companyId`, `recipientAccountIds`, `reason`, `kind`, `notificationId`), `NotificationStreamEvent` (DTO JSON gửi xuống trình duyệt, không PII).
   - `NotificationService` (`createAndQueueEmails`, `markRead`, `markAllRead`) và `AnnouncementQueryService.get` (khi `readAt` chuyển từ `null` → đã đọc) phát `NotificationStreamSignal` qua `ApplicationEventPublisher`.
   - `NotificationSseRegistry`: quản lý emitter local theo cấu trúc thread-safe không giữ `synchronized` qua `emitter.send(...)` (`ConcurrentHashMap` + `ConcurrentLinkedDeque`/`CopyOnWriteArrayList` + `ReentrantLock` mỗi entry để tuần tự hoá gửi mà không pin virtual thread), hỗ trợ: giới hạn `5`/tài khoản (FIFO đóng kết nối cũ nhất), trần toàn cục `2000` (ném `BusinessException(NotificationErrorCode.STREAM_CAPACITY_EXCEEDED)` → `503`), `sendHeartbeats()` (`@Scheduled` local, KHÔNG `@SchedulerLock`), `closeBySession(sessionId)` khi nhận `SessionDestroyedEvent`, và `@PreDestroy` đóng sạch toàn bộ emitter khi tắt ứng dụng.
   - `NotificationSseService`:
     - `subscribe(UUID companyId, String sessionId)` kiểm tra `guard.caller()` + `organization.companyVisible(companyId)` trong một helper đọc ngắn (`@Transactional(readOnly = true)` — nhả connection Hikari trước khi trả `SseEmitter`), đăng ký vào `NotificationSseRegistry` và gửi sự kiện `connected` ngay lập tức.
     - `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` chuyển `NotificationStreamSignal` thành JSON không PII và publish lên `RedisPubSub` kênh `hrm:pubsub:notifications` (không ghi bảng outbox `event_publication`).
     - Đăng ký subscriber trên `RedisPubSub` để giải mã thông điệp và giao cho các emitter local khớp `(companyId, accountId)`.
   - `NotificationController`: thêm `@GetMapping(value = "/companies/{companyId}/notifications/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)` đặt header `X-Accel-Buffering: no`, `Cache-Control: no-cache, no-transform` và gọi `sseService.subscribe(companyId, sessionId)`.
4. **Hợp đồng OpenAPI & Frontend (`docs/api/openapi.yaml`, `frontend/src/features/notification/`):**
   - Bổ sung path `/companies/{companyId}/notifications/stream` (`operationId: streamNotifications`) và schema `NotificationStreamEvent` vào `docs/api/openapi.yaml`, chạy `kit-run api && kit-run apigen`.
   - Thêm `useNotificationStream(companyId)` trong `frontend/src/features/notification/api/useNotificationStream.ts`: mở `EventSource` tới `/api/v1/companies/${companyId}/notifications/stream` với `{ withCredentials: true }`; theo dõi trạng thái `connected` (tắt polling 60s khi `connected`, bật lại khi `disconnected`); resync ngay khi nhận `connected`; khi nhận `notification`, invalidate `['notifications', 'unread-count', companyId]` (giãn ngẫu nhiên `0–500ms` nếu `kind === 'ANNOUNCEMENT'`) và `['notifications', 'list', companyId]`; khi `onerror`, đóng `EventSource`, thăm dò `GET .../unread-count` qua `api.GET` (nếu `401` thì dừng hẳn vì `client.ts` đã kích hoạt `onUnauthorized` → `/login`), ngược lại hẹn nối lại theo exponential backoff `2s → 30s` và lắng nghe sự kiện `window` `online`.
   - Cập nhật `useUnreadCount(companyId, { polling })` trong `useNotificationApi.ts` để chấp nhận bật/tắt `refetchInterval: 60_000`; thay `useCompanyUnits` trong `useNotificationApi.ts` & `AnnouncementsPage.tsx` bằng `useUnits` nhập từ `../../organization`.
   - Cập nhật `NotificationBell.tsx` dùng `useNotificationStream(companyId)` và truyền `{ polling: !streamConnected }` vào `useUnreadCount(companyId, ...)` (giữ nguyên export của `features/notification/index.ts`).

### Alternatives considered
- **Chỉ dùng bộ nhớ local trong `NotificationSseRegistry` (không qua Redis Pub/Sub):** Bị loại vì không hoạt động khi triển khai cuốn chiếu (2 container backend cùng chạy trong lúc cắt chuyển `deploy/deploy.sh`) hoặc khi mở rộng nhiều instance về sau, trong khi Redis 7 đã sẵn có và bắt buộc theo `ADR-0001`/`ADR-0004`.
- **Dùng Redis Streams thay cho Redis Pub/Sub:** Bị loại vì Redis Streams dành cho job nền cần consumer group xử lý 1 lần (`ADR-0005`), còn đẩy SSE cần broadcast tức thì tới mọi instance đang giữ TCP socket và không cần lưu trữ bền (PostgreSQL là nguồn chân lý khi reconnect).
- **Dùng WebSocket / STOMP:** Bị loại vì phức tạp hơn (cần thêm dependency, upgrade protocol, xử lý CSRF/auth phức tạp) cho bài toán đẩy một chiều đơn giản.

### Touches
- **ADR:** `docs/adr/0024-thong-bao-realtime-sse-va-redis-pubsub.md`, `.agent/memory/DECISIONS.md`
- **Backend shared / identity / infra:** `backend/src/main/java/vn/hrmpig/shared/redis/{RedisKeys.java,RedisPubSub.java,RedisPubSubConfig.java}`, `backend/src/main/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandler.java`, `backend/src/main/java/vn/hrmpig/identity/internal/config/SecurityConfig.java`, `backend/src/main/java/vn/hrmpig/identity/internal/service/AccountService.java`, `backend/src/main/resources/application.yml`, `frontend/nginx.conf`
- **Backend notification:** `backend/src/main/java/vn/hrmpig/notification/internal/{controller/NotificationController.java,dto/NotificationStreamEvent.java,service/NotificationErrorCode.java,service/NotificationService.java,service/AnnouncementQueryService.java,service/NotificationStreamReason.java,service/NotificationStreamSignal.java,service/NotificationSseProperties.java,service/NotificationSseRegistry.java,service/NotificationSseService.java}`
- **Contract & Frontend:** `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, `frontend/src/features/notification/{api/useNotificationStream.ts,api/useNotificationApi.ts,components/NotificationBell.tsx,pages/AnnouncementsPage.tsx,__tests__/notification.test.tsx}`
- **Tests & Docs:** `backend/src/test/java/vn/hrmpig/support/ApiClient.java` (thêm helper đọc stream), `backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java`, `backend/src/test/java/vn/hrmpig/notification/internal/service/NotificationSseRegistryTest.java`, `backend/src/test/java/vn/hrmpig/notification/NotificationSseIntegrationTest.java`, `docs/modules/{notification,shared}.md`, `docs/qa/TASK-088.md`

### Risks
- **Rò rỉ kết nối SSE trong Testcontainers làm treo `mvn verify`:** Đóng toàn bộ luồng client trong `@AfterEach` và đóng toàn bộ emitter trong `@PreDestroy` của `NotificationSseRegistry`; dùng `SEQ = 995_000_000_000L` tách biệt khỏi mọi test khác.
- **Pinning virtual thread Java 21:** Cấm dùng `synchronized` bao quanh `emitter.send(...)`; dùng `ReentrantLock` mỗi emitter và cấu trúc concurrent chuẩn.
- **Dội truy vấn khi đăng thông báo toàn công ty:** Giãn ngẫu nhiên `0–500ms` trên frontend trước khi invalidate khi `kind === 'ANNOUNCEMENT'`, và chỉ refetch query đang mount.
- **Rollback:** Không có migration DB; có thể quay lại polling 60s tức thì bằng `kit-task rollback` hoặc tắt stream ở frontend mà không ảnh hưởng dữ liệu.

### Slices
1. **Slice 1 (~350 LOC): Hạ tầng Redis Pub/Sub (`shared/redis`), bảo mật/async (`SecurityConfig`, `AccountService.lock`, `GlobalExceptionHandler`), `nginx.conf`, `application.yml` + unit test (TDD)** → `kit-run check` → `kit-task checkpoint`.
2. **Slice 2 (~450 LOC): Backend SSE (`NotificationController`, `NotificationSseRegistry`, `NotificationSseService`, tín hiệu sau commit trong `NotificationService` & `AnnouncementQueryService`) + `NotificationSseRegistryTest` & `NotificationSseIntegrationTest` (TDD)** → `kit-run check` + test tích hợp → `kit-task checkpoint`.
3. **Slice 3 (~350 LOC): OpenAPI (`docs/api/openapi.yaml` + `kit-run api && kit-run apigen`) + Frontend (`useNotificationStream`, `useNotificationApi` + bỏ `useCompanyUnits`, `NotificationBell`, `AnnouncementsPage`) + Vitest `notification.test.tsx` (TDD)** → `kit-run check` → `kit-task checkpoint`.
4. **Slice 4 (~100 LOC): Tài liệu sống (`docs/modules/{notification,shared}.md`), `docs/qa/TASK-088.md` → `pass`, `kit-run testcov`, review cùng `@verifier`, sync `develop` nếu có PR mới merge, `kit-task verify` & `kit-task finish`.**

## 4. Test plan
Xem ma trận ca kiểm thử chi tiết (TC-01…TC-10) tại [docs/qa/TASK-088.md](../../docs/qa/TASK-088.md). Toàn bộ unit, integration và component test được viết trước theo TDD Red → Green.

## 5. Implementation steps
1. Hoàn thiện ADR-0024 (accept theo quyết định người dùng) + kế hoạch §1–§4 + `kit-task plan-ok TASK-088 --by "Tùng Nguyễn"` → checkpoint kế hoạch.
2. Slice 1: TDD cho `GlobalExceptionHandlerTest` + hạ tầng `shared/redis/RedisPubSub*`, `SecurityConfig`, `AccountService.lock`, `frontend/nginx.conf`, `application.yml` → `kit-run check` → `kit-task checkpoint`.
3. Slice 2: TDD cho `NotificationSseRegistryTest` + `NotificationSseIntegrationTest` → cài đặt `NotificationSse*`, `NotificationStream*`, `NotificationController`, `NotificationService`, `AnnouncementQueryService` → `kit-run check` + `NotificationSseIntegrationTest` + `AccountIntegrationTest` → `kit-task checkpoint`.
4. Slice 3: Cập nhật `docs/api/openapi.yaml` → `kit-run api && kit-run apigen` → TDD `notification.test.tsx` → cài đặt `useNotificationStream`, `useNotificationApi` (dùng `useUnits`), `NotificationBell`, `AnnouncementsPage` → `kit-run check` → `kit-task checkpoint`.
5. Slice 4: Cập nhật `docs/modules/{notification,shared}.md`, `docs/qa/TASK-088.md`, điền §7 Result + `Docs impact`, chạy `kit-run testcov`, gửi `@verifier`, sửa phát hiện (nếu có), sync `develop`, chạy `kit-task verify` → `kit-task finish`.

## 7. Result
Đã nâng cấp toàn bộ chuông thông báo từ polling 60 giây sang đẩy realtime Server-Sent Events (SSE) kết hợp Redis Pub/Sub đa instance (ADR-0024):
- **Shared & Security/Proxy:** Thêm cổng `RedisPubSub` (`shared/redis/`) và tiền tố `RedisKeys.PUBSUB_PREFIX = "hrm:pubsub:"`; cho phép `DispatcherType.ASYNC` và kiểm `response.isCommitted()` trong `SecurityConfig`; xử lý sạch `AsyncRequestTimeoutException` / `AsyncRequestNotUsableException` / response đã commit và đặt tường minh `application/problem+json` trong `GlobalExceptionHandler`; bổ sung `sessions.endAll(id)` trong `AccountService.lock(id)` (ADR-0004); thêm location SSE riêng (tắt buffering, HTTP/1.1, `gzip off`) trong `frontend/nginx.conf`; cấu hình `app.notification.sse.*` trong `application.yml`.
- **Backend Notification:** Thêm endpoint `GET /api/v1/companies/{companyId}/notifications/stream` (headers `X-Accel-Buffering: no`, `Cache-Control: no-cache, no-transform`), `NotificationSseService` (`TransactionSynchronizationManager.registerSynchronization` `afterCommit()` + Redis Pub/Sub không PII, không ghi `event_publication`), `NotificationSseRegistry` + `NotificationSseConnection` (`ReentrantLock` an toàn virtual thread, giới hạn 5 kết nối/tài khoản FIFO, trần 2000 → `503 NTF_STREAM_CAPACITY_EXCEEDED`, heartbeat `25s`, xoay vòng `4m`, đóng ngay theo `SessionDestroyedEvent` và `ContextClosedEvent`/`@PreDestroy`), và phát tín hiệu từ `NotificationService` (`createAndQueueEmails`, `markRead`, `markAllRead`, `markAnnouncementRead`) + `AnnouncementQueryService`.
- **OpenAPI & Frontend:** Bổ sung `streamNotifications` + `NotificationStreamEvent` / `NotificationStreamReason` vào `docs/api/openapi.yaml` và tái sinh `frontend/src/shared/api/schema.d.ts`; thêm hook `useNotificationStream` (resync khi `connected`, giãn ngẫu nhiên `0–500ms` cho `ANNOUNCEMENT`, fallback polling 60s + backoff `2s → 30s`, probe `401` → `/login` không lặp vô hạn, không toast), nâng cấp `NotificationBell` & `useUnreadCount`, và bỏ `useCompanyUnits` trùng lặp sang dùng `useUnits` từ `organization`.
- **Kiểm chứng:** `kit-run api`, `kit-run apigen`, `NotificationSseRegistryTest`, `NotificationSseServiceTest`, `RedisPubSubTest`, `GlobalExceptionHandlerTest`, `ArchitectureTest`, `ModularityTest`, `NotificationSseIntegrationTest` (Postgres + Redis Testcontainers thật), `NotificationIntegrationTest`, `AccountIntegrationTest`, `notification.test.tsx` (Vitest + MSW), và full `kit-run testcov`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/notification.md`, `docs/modules/shared.md` |
| Data model (migrations → data-model doc) | n/a — không thêm/sửa bảng hay migration Flyway |
| API contract | `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` |
| Security / personal data | n/a — không lưu hay phát PII qua Redis Pub/Sub hoặc SSE; không đổi mô hình dữ liệu cá nhân trong `PII-REGISTER.md` / `THREAT-MODEL.md` |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | n/a — `RedisPubSub` nằm trong `shared/redis` theo đúng ADR-0011 và DAG hiện tại của `.agent/rules/project/modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — nâng cấp kỹ thuật truyền tải cho US-16, US-17, BR-19 đã có |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | `docs/adr/0024-thong-bao-realtime-sse-va-redis-pubsub.md`, `.agent/memory/DECISIONS.md` |

## Risks / rollback notes
- Không có migration DB nên rollback tức thì bằng `kit-task rollback` hoặc quay về `useUnreadCount(companyId)` với polling 60s mà không ảnh hưởng dữ liệu.
- Lưu ý môi trường dev HTTP/1.1 (`http://127.0.0.1:8081`): trình duyệt giới hạn 6 kết nối/origin nên máy chủ đã giới hạn 5 kết nối SSE/tài khoản (FIFO đóng cũ nhất); staging/prod qua Traefik HTTPS dùng HTTP/2 multiplexing không bị giới hạn này.
- `NotificationSseRegistry` lắng nghe `ContextClosedEvent` trước `WebServerGracefulShutdownLifecycle` nên container tắt tức thì trong rolling deploy và không treo JVM test.

## Progress log
- 2026-12-17 16:46 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 0 (synced origin/develop 8295623 PR #80/#78/#76/#77, regenerated schema.d.ts via kit-run apigen, zero code overlap; verifier LGTM #41 & #73) — by verifier [code eafceb76167e]
- 2026-12-17 14:51 — finished, PR to develop
- 2026-12-17 14:44 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 0 (delta cp-8 afterCommit + mail mock + develop sync verified; prior review 1 BLOCKER + 2 MAJOR + 2 MINOR fixed) — by verifier [code a4f958ef02b9]
- 2026-12-17 14:19 — checkpoint cp-8: Fix Spring Modulith afterCommit HikariPool deadlock and remove reset(mail) race
- 2026-12-17 12:32 — checkpoint cp-7: Fix maxConnectionsPerAccount=1 stale list in NotificationSseRegistry.admit()
- 2026-12-17 12:29 — checkpoint cp-6: Review fixes: NotificationSseRegistry lock, GlobalExceptionHandler pre-commit 500, probeAuth 403/404, ADR-0024, LESSONS
- 2026-12-17 12:12 — checkpoint cp-5: Slice 4: Update living docs, QA matrix, and TASK-088 §7
- 2026-12-17 12:11 — checkpoint cp-4: Slice 3: OpenAPI SSE stream, useNotificationStream, NotificationBell SSE, useUnits dedupe
- 2026-12-17 12:04 — checkpoint cp-3: Slice 2: Backend SSE stream, Redis Pub/Sub bridge, registry & integration tests
- 2026-12-17 11:55 — checkpoint cp-2: Slice 1: RedisPubSub, async security/exception handling, AccountService lock revoke, nginx SSE
- 2026-12-17 11:49 — checkpoint cp-1: plan §1-§4 + ADR-0024 + docs/qa/TASK-088.md
- 2026-12-17 11:49 — Plan approved by Tùng Nguyễn
- 2026-12-17 11:41 — started in worktree ../HRM-TASK-088 on feature/TASK-088-nang-cap-chuong-thong-bao-len-server-sen (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-17 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
