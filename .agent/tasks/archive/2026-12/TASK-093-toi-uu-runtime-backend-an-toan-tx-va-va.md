---
id: TASK-093
title: Tối ưu runtime backend, an toàn TX và vá test flake
status: done
type: perf
priority: P1
tags: [perf,backend,reliability]
size: M
template: 4
goal_ref: G1
change: 
depends_on: []
assignee:
branch: perf/TASK-093-toi-uu-runtime-backend-an-toan-tx-va-va
worktree: ../HRM-TASK-093
issue:
created: 2026-12-18
plan_approved: Tùng Nguyễn 2026-12-18 08:45
started: 2026-12-18
done: 2026-12-18
---
# TASK-093 — Tối ưu runtime backend, an toàn TX và vá test flake
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ size_loc_s changed lines, one obvious approach) · M (one vertical slice, ≤ size_loc_m) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS, shows the plan and asks
     "Approve this plan?"; on the human's yes it runs `kit-task plan-ok --by <name>` and the human Allows it (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand

**Source:** `.agent/memory/STATE.md` (mục Next up #2a — Wave 2A refactor sau khi hoàn tất Wave 1 ngày 2026-12-17 trên `origin/develop` `cbc2a14`), liên quan trực tiếp `NFR-01` (500 người dùng đồng thời, p95 < 1 s), `NFR-02` (5.000 lượt chấm công/15 phút), `NFR-06` (nhập 5.000 dòng ≤ 2 phút), `NFR-07` (lưu/xem trước file p95 < 3 s), `ADR-0003`, `ADR-0004`, `ADR-0005`, `ADR-0006`, `ADR-0008`, `ADR-0011`, `ADR-0018`, `ADR-0022`, `ADR-0023`, `ADR-0024`.

**Vấn đề & đối tượng chịu ảnh hưởng:**
Trong giai đoạn hoàn thiện M1/M2 trước go-live, kiểm toán trực tiếp mã nguồn backend cho thấy 7 nút thắt runtime & độ tin cậy có thể gây cạn bể kết nối HikariPool dưới tải cao (`NFR-01`, `NFR-02`), chạy trùng cron khi triển khai đa bản sao, mất tập chỉ mục phiên Redis khi đầy RAM, truy vấn quét rộng trên bảng nóng và làm flaky CI:

**Sự thật đo đạc trực tiếp trong mã nguồn (`/Users/tungnt/Desktop/Project/HRM-TASK-093`):**
1. **I/O mạng (ClamAV/S3) nằm trong giao dịch DB & trùng lặp pipeline tải file:**
   - `EmployeeDocumentService.upload` (`backend/src/main/java/vn/hrmpig/document/internal/service/EmployeeDocumentService.java:107-136,225-238`) và `LibraryDocumentService.upload` (`LibraryDocumentService.java:141-190`) lặp lại cùng luồng `validate → UploadSteps.scan → UploadSteps.put → tx.execute(persist) → catch { storage.delete }`.
   - `AttachmentService` (`backend/src/main/java/vn/hrmpig/document/internal/service/AttachmentService.java:50,92,116`) gắn `@Transactional` lên `store`, `read`, `delete`: `store` giữ kết nối DB xuyên suốt `UploadSteps.scan` (timeout tối đa 120 s theo `application.yml:132`) và `UploadSteps.put`, lại không dọn object S3 mồ côi nếu `attachments.save` lỗi; `read` gọi `storage.get` trong TX; `delete` gọi `storage.delete` trong TX trước commit.
   - Các caller cũng bọc `@Transactional` ngoài `AttachmentFacade`: `AnnouncementService.uploadAttachment` (`AnnouncementService.java:50`), `AnnouncementQueryService.downloadAttachment` (`AnnouncementQueryService.java:99` — chú ý `Announcement.attachments` là `@ElementCollection(fetch = FetchType.LAZY)` tại `Announcement.java:52`), `CorrespondenceAttachmentService.upload`/`.read` (`CorrespondenceAttachmentService.java:53,93`), và `AdvanceSettlementService.uploadReceipt`/`.readReceipt` (`AdvanceSettlementService.java:84,129`). Đặc biệt `AdvanceSettlementService.uploadReceipt` vừa gọi `advanceService.lockById(advanceId)` (`SELECT ... FOR UPDATE` tại `AdvanceService.java:249-254`) giữ khoá hàng xuyên suốt ClamAV/S3, vừa gọi `file.getBytes()` (`:95`) trước khi kiểm giới hạn 10 MB (`RECEIPT_MAX_BYTES = 10 * 1024 * 1024` tại `:46`, trong khi Spring multipart nhận tới 201 MB theo `ADR-0023`).
   - *Ranh giới file song song:* `AssetService.java` (dòng 263, 283) thuộc phạm vi `TASK-094` (Wave 2B tách `AssetPhotoService`) — KHÔNG sửa trong task này.
2. **SMTP chạy trong giao dịch DB của Spring Modulith:**
   - Trong 6 lớp gửi email (`JavaMailSender`), 2 scheduler đã gửi ngoài TX (`DocumentExpiryService.java:133-141`, `ContractExpiryService.java:139-146`), nhưng 4 `@ApplicationModuleListener` dùng mặc định `Propagation.REQUIRES_NEW` nên giữ kết nối HikariPool suốt thời gian SMTP chặn (`mail.smtp.connectiontimeout: 5000` + `mail.smtp.timeout: 10000` = tới 15 s/email, `application.yml:36-37`): `NotificationEmailListener.on` (`:74` — vòng lặp gửi nhiều email liên tiếp trong 1 TX), `AdvanceMailer.on` (`:55`), `InvitationMailer.on` (`:38`), `LoginAlertMailer.on(NewDeviceLogin)` (`:38`) và `LoginAlertMailer.on(PasswordChanged)` (`:72`).
   - Kiểm tra bytecode `spring-modulith-events-api` 2.2.0 (`javap`): `@ApplicationModuleListener` hỗ trợ sẵn thuộc tính `Propagation propagation()`, giữ nguyên cơ chế outbox `event_publication` và retry của `OutboxRetryConfig`. Bảng `iam_account` / `iam_one_time_token` không bật RLS; `ntf_notification` và `adv_advance` có RLS và đang dùng `TenantSessions.apply`.
3. **Hibernate JDBC batching chưa bật:**
   - `backend/src/main/resources/application.yml:15-18` chỉ đặt `open-in-view: false` và `ddl-auto: validate`, chưa cấu hình `hibernate.jdbc.batch_size` / `order_inserts` / `order_updates`.
   - Kiểm tra toàn bộ `@GeneratedValue` trong `backend/src/main/java/`: 5 vị trí duy nhất (`BaseEntity.java:27`, `AssetEvent.java:26`, `CalendarAttendee.java:23`, `RoomBookingAttendee.java:21`, `AuditLogEntry.java:32`) đều dùng `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)` (`ADR-0008`), **0 entity dùng `GenerationType.IDENTITY`** — hoàn toàn tương thích Hibernate batching.
4. **Redis cache mới nối 1/4 cache, thiếu `transactionAware()` và `allkeys-lru` đe doạ session index:**
   - `CacheNames.java:8-11` và `application.yml:113-117` khai báo 4 cache (`org-unit-tree` 30m, `role-permissions` 15m, `company-settings` 30m, `leave-types` 1h), nhưng `rg` xác nhận mới chỉ `ROLE_PERMISSIONS` được dùng tại `AccessService.java:76,85,92`. Ba cache còn lại (`ORG_UNIT_TREE`, `COMPANY_SETTINGS`, `LEAVE_TYPES`) chưa nối vào đâu.
   - `CacheConfig.java:44-48` dựng `RedisCacheManager` chưa gọi `.transactionAware()` nên thao tác `@CacheEvict`/`@CachePut` trong `@Transactional` chạy ngay cả khi TX rollback. `CacheConfig.java:59-70` dùng `GenericJacksonJsonRedisSerializer` trên Jackson 3 (`tools.jackson.databind`, Spring Boot 4.2.0) với `BasicPolymorphicTypeValidator` chỉ cho phép `vn.hrmpig.`, `java.util.`, `java.time.`, `java.lang.` (cần lưu ý mutable `ArrayList` thay vì `List.of` và kiểm tra `BigDecimal`/`java.math.`).
   - Module `leave` (`backend/src/main/java/vn/hrmpig/leave/internal/entity/`) chỉ có 4 entity (`LeavePolicy`, `LeavePolicySettings`, `LeaveBalanceRecord`, `LeaveAdjustment`) — không có entity `LeaveType` riêng.
   - Redis cấu hình `--maxmemory-policy allkeys-lru` ở cả 3 file: `compose.yaml:104` (`256mb`), `compose/compose.staging.yaml:170` (`256mb`, limit `256m`), `compose/compose.prod.yaml:176` (`256mb`, limit `512m` ở `:180`). Spring Session đặt `namespace: hrm:session` + `repository-type: indexed` (`application.yml:62-65`), tạo các set `hrm:session:index:*` **không có TTL** — dưới `allkeys-lru` các set này có thể bị thu hồi khi đầy RAM, làm hỏng tính năng xem/huỷ phiên (`ADR-0004`, `BR-40`).
5. **Thiếu index cho các truy vấn nóng trên PostgreSQL:**
   - Trần Flyway hiện tại trên `develop` là `V202612171000__payroll_employee_salary.sql`; `TASK-076` đặt chỗ `V202612171100` → migration task này dùng `V202612171200__perf_hot_query_indexes.sql`.
   - `att_punch` (`V202612122200:83`) mới có `ix_att_punch_emp_work_date (company_id, employee_id, work_date)` và partial `ix_att_punch_location_present` (`V202612162110:11`); truy vấn tạo bảng công toàn công ty `AttendancePunchRepository.findByCompanyIdAndWorkDateBetween` (`MonthInputs.java:117`) không lọc `employee_id`.
   - `wf_request` (`V202612112300:32`) mới có `ix_wf_request_submitter (company_id, submitter_account_id, submitted_at desc)`; các truy vấn `ApprovedRequestReader.read` (`:45-50`), `.pending` (`:69-71`), `.pendingSummary` (`:107-108`) lọc `(company_id, status, from_date)` / sắp `submitted_at`.
   - `wf_request_step` chưa có index cho quét nhắc duyệt 15 phút/lần `RequestRepository.findOpenStepIdsPendingReminder` (`RequestRepository.java:79-85`: `state = 'PENDING' AND reminded_at IS NULL AND opened_at IS NOT NULL AND opened_at <= :cutoff`).
   - `ntf_notification` (`V202612161410:64-65`) có `ix_ntf_notification_announcement_read (announcement_id, read_at)`, chưa có index theo `(announcement_id, recipient_account_id)` cho `NotificationRepository.findByAnnouncementIdAndRecipientAccountId` (`:45`) và `findByAnnouncementIdInAndRecipientAccountId` (`:49`, gọi trong `AnnouncementQueryService.list/get/downloadAttachment`).
6. **Kiểm toán `@SchedulerLock` & múi giờ cron:**
   - ShedLock 6.3.0 đã cài sẵn (`pom.xml:164-172`, `SchedulerLockConfig.java:15-21`).
   - Trong 14 method `@Scheduled` toàn repo: 4 đã có `@SchedulerLock` (`CalendarReminderScheduler`, `CorrespondenceOverdueScheduler`, `PseudonymizationScheduler`, `PunchLocationPurgeScheduler`), 1 cố ý không khoá (`NotificationSseRegistry.sendHeartbeats:91` — socket cục bộ từng JVM theo `ADR-0024`), và **9 tác vụ chưa có `@SchedulerLock`**: `DocumentExpiryService.scheduledScan` (`:124`), `ContractExpiryService.scheduledScan` (`:127`), `LeavingScheduler.scheduledRun` (`:66`), `OutboxRetryConfig.resubmit` (`:37`), `DocumentTrashService.scheduledPurge` (`:171`), `AccountDeactivationScheduler.scheduledRun` (`:47`), `ApprovalReminderScheduler.scheduledRun` (`:64`), `TransferScheduler.scheduledRun` (`:57`), `EmployeeImportService.purgeOld` (`:153`).
   - Trong 9 tác vụ đó có **4 cron thiếu `zone = "Asia/Ho_Chi_Minh"`**: `DocumentExpiryService:124`, `ContractExpiryService:127`, `DocumentTrashService:171`, `EmployeeImportService:153`. Ngoài ra `ApprovalReminderIntegrationTest` gọi `scheduler.scheduledRun()` 4 lần liên tiếp (`:122,127,138,177`), sẽ đụng `lockAtLeastFor = "PT10S"` nếu không tách method `scanDueReminders()`.
7. **Test flake nhẹ trên CI (BE + FE):**
   - 4 bài test `failed.resubmit` (`NotificationIntegrationTest.java:203-232`, `AnnouncementIntegrationTest.java:246-277`, `CalendarReminderIntegrationTest.java:232-245`, `AccountIntegrationTest.java:143-162`) gặp 2 race: (a) gọi `failed.resubmit(...)` khi chưa chờ `event_publication.status = 'FAILED'` (`AccountIntegrationTest:390` chỉ kiểm `completion_date is null`), và (b) re-stub `doNothing().when(mail).send(...)` / `clearInvocations(mail)` song song với luồng async `@ApplicationModuleListener`.
   - `frontend/src/features/identity/__tests__/LoginPage.test.tsx`: dòng 75 dùng `screen.getByRole('button', { name: 'Đăng nhập' })` đồng bộ (khi `submit('', '')` không chờ `findByLabelText`) và dòng 118 dùng `screen.getByText('Vui lòng nhập mật khẩu')` đồng bộ ngay sau lỗi email.
   - 3 bài test backend dùng `LocalDate.now()` mặc định theo múi giờ JVM/UTC thay vì `ZoneId.of("Asia/Ho_Chi_Minh")`: `AssignmentIntegrationTest.java:39`, `EmployeeIntegrationTest.java:469`, `DocumentIntegrationTest.java:233,297`, cùng `DocumentExpiryService.scheduledScan:126` và `ContractExpiryService.scheduledScan:129` dùng `LocalDate.now(clock)` không gắn múi giờ VN.

**Kết quả mong muốn:** Không còn I/O mạng (ClamAV/S3/SMTP) giữ kết nối DB hay khoá hàng `FOR UPDATE`, Hibernate JDBC batching và cả 4 cache Redis hoạt động an toàn RLS + `transactionAware` + `volatile-lru`, có đủ index cho truy vấn nóng, 100% scheduler dùng chung được bảo vệ bởi ShedLock + múi giờ VN, và các test flake nhẹ ổn định 100% trên CI.

## 2. Clarifications
- [x] Actor & permission — Không thay đổi ma trận quyền RBAC (`@PreAuthorize`, `AccessPolicy`, `NotificationGuard`, `CorrespondenceGuard`, `AdvanceGuard`, `DocumentAccessGuard`, `LeaveGuard`). Mọi cache mới (`org-unit-tree`, `company-settings`, `leave-types`) đều kiểm tra khả năng nhìn thấy công ty theo PostgreSQL RLS (`companies.existsById` / `companies.load` / `organization.companyVisible`) **trước khi đọc cache** để công ty A tuyệt đối không đọc được dữ liệu công ty B (`ADR-0003`).
- [x] Data & validation — Không đổi schema bảng nghiệp vụ hay định dạng API; chỉ thêm index Flyway `V202612171200__perf_hot_query_indexes.sql`. `AdvanceSettlementService.uploadReceipt` bổ sung kiểm tra `file == null || file.isEmpty()` và `file.getSize() > RECEIPT_MAX_BYTES` (10 MB) trước `file.getBytes()` (trả `400 ADVANCE_RECEIPT_TOO_LARGE` / `422 ADVANCE_INVALID_RECEIPT`). Các DTO lưu Redis cache (`UnitTreeSnapshot`, `CompanySettingsSnapshot`, `LeavePolicyResponse`) dùng `ArrayList` cho tập hợp để tương thích tuần tự hoá đa hình Jackson 3 (`CacheConfig.java:59-70`).
- [x] Edge cases — (1) Lỗi DB sau khi `storage.put` trong `FileUploadPipeline` → tự động gọi `storage.delete` dọn object S3 mồ côi (gắn suppressed exception nếu cleanup lỗi để không che ngoại lệ gốc). (2) `AdvanceSettlementService.uploadReceipt`: trạng thái tạm ứng đổi đồng thời sang `SUBMITTED`/`SETTLED` giữa lúc upload ClamAV/S3 → re-check dưới `FOR UPDATE` trong TX ghi ngắn; nếu thất bại thì gọi `attachments.delete(stored.id())`. (3) `InvitationMailer`: nếu `mail.send` lỗi sau khi phát hành token trong TX ngắn #1 → thu hồi token trong TX ngắn #2 rồi ném lại ngoại lệ để Spring Modulith giữ sự kiện `FAILED` và retry. (4) `NotificationEmailListener`: đánh dấu `markEmailSent` theo từng email ngay sau khi gửi thành công trong TX ngắn riêng để nếu email thứ k lỗi tạm thời thì retry không gửi trùng email 1..k-1. (5) TX rollback sau `@CacheEvict`/`@CachePut` → `RedisCacheManager.transactionAware()` chỉ thực thi sau commit. (6) `ApprovalReminderScheduler`: tách `scanDueReminders()` để test gọi nhiều lần không đụng `lockAtLeastFor = "PT10S"`.
- [x] Errors — Giữ nguyên mã lỗi RFC 9457 (`ProblemDetail`) hiện hành (`DOC_FILE_TOO_LARGE`, `DOC_UNSUPPORTED_TYPE`, `DOC_VIRUS_DETECTED`, `DOC_VIRUS_SCAN_UNAVAILABLE`, `ADVANCE_INVALID_STATE`, `NOT_FOUND`, `FORBIDDEN`). Riêng `AdvanceSettlementService.uploadReceipt` khi file > 10 MB trả `400` với `AdvanceErrorCode.ADVANCE_RECEIPT_TOO_LARGE` (đồng nhất với `400 DOC_FILE_TOO_LARGE` và `400 COR_FILE_TOO_LARGE`) thay vì đọc toàn bộ vào heap trước.
- [x] Numbers — Giới hạn tệp giữ nguyên (`app.document.max-file-size = 200 MB`, `AdvanceSettlementService RECEIPT_MAX_BYTES = 10 MB`, `AnnouncementAttachments` & `CorrespondenceRules = 20 MB`); `hibernate.jdbc.batch_size = 50`; TTL cache giữ đúng `application.yml:114-117` (`org-unit-tree: 30m`, `role-permissions: 15m`, `company-settings: 30m`, `leave-types: 1h`); timeout SMTP giữ 5 s connect + 10 s read (`application.yml:36-37`); ShedLock `lockAtLeastFor = "PT10S"`, `lockAtMostFor` từ `PT4M` tới `PT10M` tuỳ tần suất cron; Redis `maxmemory = 256mb` (dev/staging) và đề xuất `384mb` cho prod (ASSUMPTION #2).
- [x] State — Không thay đổi vòng đời thực thể (`AdvanceStatus`, `RequestStatus`, `AccountStatus`, `LibraryDocument.deletedAt`). Với `event_publication` (Spring Modulith 2.2.0): giữ nguyên vòng đời `PUBLISHED → COMPLETED` (xoá theo `completion-mode: delete`) hoặc `FAILED` khi listener ném ngoại lệ để `OutboxRetryConfig` retry tối đa `maxAttempts = 24`.
- [x] Integrations — Không đổi hợp đồng HTTP (`docs/api/openapi.yaml`) hay hợp đồng công khai `AttachmentFacade` / `OrganizationFacade`. Tương tác hạ tầng: ClamAV TCP (`3310`), Garage S3 (`3900`), SMTP (`1025`/prod), Redis 7 (`volatile-lru`, ShedLock `lock:*`, Spring Cache `hrm:cache:*`, Spring Session `hrm:session:*`), PostgreSQL 16 (Flyway + RLS). Khi ClamAV/S3/SMTP sập: không giữ kết nối DB pool; ClamAV vẫn fail-closed (`503`); SMTP lỗi tạm thời vẫn retry qua outbox.
- [x] Scope — Chặn ranh giới cứng: **KHÔNG sửa `AssetService.java`** (thuộc `TASK-094` / Wave 2B), không xoá `MapStruct`, không tách `RoomBookingService`/`EmployeeFacadeImpl`/large FE pages, không sửa `.github/workflows/ci.yml` hay guardrail hooks, không thêm ShedLock cho `NotificationSseRegistry.sendHeartbeats` (local JVM sockets theo `ADR-0024`).

**Các giả định cần người dùng xác nhận trước khi chốt (`ASSUMPTION:`):**
- CONFIRMED: Vì module `leave` chỉ có bảng `lv_policy` (`LeavePolicy`, `LeavePolicySettings`, `LeaveBalanceRecord`, `LeaveAdjustment` — không có entity `LeaveType` riêng), nối cache `CacheNames.LEAVE_TYPES` (TTL 1h, `ADR-0011`) vào `LeavePolicyService` (`get` và `specFor`, evict tại `update` và `ensureDefault`) thay vì đổi tên hằng số trong `CacheNames` / `application.yml`. (Tùng Nguyễn, 2026-12-18)
- CONFIRMED: Ngoài việc đổi `--maxmemory-policy allkeys-lru` sang `volatile-lru` ở `compose.yaml`, `compose/compose.staging.yaml` và `compose/compose.prod.yaml` (bảo vệ tập `hrm:session:index:*` không có TTL), nâng `--maxmemory` trong `compose/compose.prod.yaml` từ `256mb` lên `384mb` (nằm gọn trong giới hạn container `memory: "512m"` hiện có, chừa 128 MB cho overhead/AOF rewrite). (Tùng Nguyễn, 2026-12-18)
- CONFIRMED: Trong `V202612171200__perf_hot_query_indexes.sql`, bổ sung thêm index thứ 4 dạng partial `ix_ntf_notification_announcement_recipient ON ntf_notification (announcement_id, recipient_account_id) WHERE announcement_id IS NOT NULL` bên cạnh 3 index bắt buộc (`ix_att_punch_company_work_date`, `ix_wf_request_company_status_from`, `ix_wf_request_step_pending_reminder`) để tăng tốc `NotificationRepository.findByAnnouncementIdAndRecipientAccountId` / `findByAnnouncementIdInAndRecipientAccountId`. (Tùng Nguyễn, 2026-12-18)
- CONFIRMED: Bổ sung vá 3 bài test backend dùng `LocalDate.now()` theo múi giờ JVM/UTC (`AssignmentIntegrationTest.java:39`, `EmployeeIntegrationTest.java:469`, `DocumentIntegrationTest.java:233,297`) sang `ZoneId.of("Asia/Ho_Chi_Minh")` đồng bộ với việc sửa `DocumentExpiryService.scheduledScan:126` và `ContractExpiryService.scheduledScan:129` dùng `LocalDate.now(clock.withZone(ZONE))` (loại bỏ flake CI khi chạy trong khung 17:00–23:59 UTC / 00:00–07:00 giờ VN). (Tùng Nguyễn, 2026-12-18)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
- [x] AC1 — Cho yêu cầu tải lên, đọc hoặc xoá tệp qua `EmployeeDocumentService`, `LibraryDocumentService` hoặc `AttachmentService`, Khi thực thi luồng `validate → ClamAV → S3 put → persist DB` (qua `FileUploadPipeline`) hoặc `read`/`delete` của `AttachmentService`, Thì toàn bộ I/O ClamAV và Garage S3 chạy hoàn toàn ngoài giao dịch DB, nếu bước lưu DB thất bại thì đối tượng S3 mới ghi được dọn sạch (`storage.delete`), và `AttachmentService.delete` chỉ gọi `storage.delete` sau khi giao dịch xoá DB commit.
- [x] AC2 — Cho các caller của `AttachmentFacade` (`AnnouncementService.uploadAttachment`, `AnnouncementQueryService.downloadAttachment`, `CorrespondenceAttachmentService.upload`/`.read`, `AdvanceSettlementService.uploadReceipt`/`.readReceipt`), Khi tải lên hoặc tải về tệp đính kèm/chứng từ, Thì không còn `@Transactional` bao ngoài I/O ClamAV/S3, `AdvanceSettlementService.uploadReceipt` không giữ khoá `SELECT ... FOR UPDATE` trong khi quét virus/upload S3, từ chối tệp vượt 10 MB trước khi gọi `file.getBytes()`, dọn tệp đính kèm nếu TX lưu `AdvanceReceipt` thất bại, và `AssetService.java` không bị chỉnh sửa.
- [x] AC3 — Cho 4 `@ApplicationModuleListener` gửi email (`NotificationEmailListener`, `AdvanceMailer`, `InvitationMailer`, `LoginAlertMailer`), Khi có sự kiện outbox kích hoạt gửi email, Thì cả 4 listener chạy với `@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)` và chỉ mở giao dịch ngắn (`TransactionTemplate`, có `TenantSessions.apply` cho bảng bật RLS) để đọc/ghi DB; `JavaMailSender.send` chạy hoàn toàn ngoài giao dịch DB; nếu `InvitationMailer` gửi SMTP lỗi thì token vừa phát hành được thu hồi trong một giao dịch ngắn trước khi ném lại ngoại lệ để Spring Modulith đánh dấu `FAILED` và retry.
- [x] AC4 — Cho cấu hình JPA trong `backend/src/main/resources/application.yml`, Khi ứng dụng khởi động trên PostgreSQL 16 với các thực thể UUIDv7 (0 entity `IDENTITY`), Thì Hibernate kích hoạt `hibernate.jdbc.batch_size: 50`, `hibernate.jdbc.batch_versioned_data: true`, `hibernate.order_inserts: true`, `hibernate.order_updates: true` và toàn bộ kiểm thử tích hợp pass không hồi quy.
- [x] AC5 — Cho cấu hình cache Redis (`CacheConfig`, `compose*.yaml`) và 3 cache `org-unit-tree`, `company-settings`, `leave-types` (`CacheNames`), Khi `app.cache.enabled=true`, Thì `RedisCacheManager` bật `.transactionAware()` (cập nhật `CacheConfigTest`), cả 3 cache được nối với kiểm tra RLS (`companyVisible`/`companies.load`) trước khi đọc cache, tuần tự hoá/giải tuần tự hoá qua Jackson 3 thành công (`ArrayList` trong snapshot), mọi đường ghi (`UnitService`, `CompanyService`, `OrganizationFacadeImpl`, `LeavePolicyService`) đều evict cache tương ứng, và Redis trong `compose.yaml`, `compose/compose.staging.yaml`, `compose/compose.prod.yaml` dùng `--maxmemory-policy volatile-lru`.
- [x] AC6 — Cho migration Flyway `backend/src/main/resources/db/migration/V202612171200__perf_hot_query_indexes.sql`, Khi Flyway migrate PostgreSQL từ `V202612171000`, Thì migration áp dụng thành công và tạo đủ các index cho truy vấn nóng (`ix_att_punch_company_work_date`, `ix_wf_request_company_status_from`, `ix_wf_request_step_pending_reminder`, cùng `ix_ntf_notification_announcement_recipient` nếu ASSUMPTION #3 được xác nhận).
- [x] AC7 — Cho toàn bộ tác vụ `@Scheduled` trong backend, Khi kiểm tra cấu hình chạy định kỳ và triển khai đa replica, Thì cả 9 scheduler chưa khoá đều có `@SchedulerLock` với tên khoá riêng biệt (`DocumentExpiryService`, `ContractExpiryService`, `LeavingScheduler`, `OutboxRetryConfig`, `DocumentTrashService`, `AccountDeactivationScheduler`, `ApprovalReminderScheduler`, `TransferScheduler`, `EmployeeImportService`), 4 cron thiếu múi giờ đều có `zone = "Asia/Ho_Chi_Minh"`, `NotificationSseRegistry.sendHeartbeats` giữ nguyên không dùng `@SchedulerLock`, và `ApprovalReminderScheduler.scanDueReminders()` tách khỏi `scheduledRun()` để `ApprovalReminderIntegrationTest` không va chạm `lockAtLeastFor`.
- [x] AC8 — Cho 4 bài test outbox retry (`NotificationIntegrationTest`, `AnnouncementIntegrationTest`, `CalendarReminderIntegrationTest`, `AccountIntegrationTest`) và `frontend/src/features/identity/__tests__/LoginPage.test.tsx` (cùng 3 bài test múi giờ UTC/VN nếu ASSUMPTION #4 được xác nhận), Khi chạy liên tiếp nhiều vòng và chạy full `.agent/scripts/kit-run testcov`, Thì các bài test outbox dùng Awaitility chờ `event_publication.status = 'FAILED'` kết hợp `AtomicBoolean` + `doAnswer` (không re-stub Mockito đồng thời), `LoginPage.test.tsx` dùng `findByRole` (dòng 75) và `findByText` (dòng 118), và toàn bộ test + độ phủ ≥ 70% pass ổn định.

## Out of scope
- **KHÔNG sửa `backend/src/main/java/vn/hrmpig/asset/internal/service/AssetService.java`** — tách `AssetPhotoService` và tách TX của `uploadPhoto`/`photo` thuộc `TASK-094` (Wave 2B song song).
- Không xoá `MapStruct`, không cập nhật `ADR-0010`, không tách các hot-service/large-page khác (`RoomBookingService`, `EmployeeFacadeImpl`, `DocumentLibraryPage`, `OutgoingLetterDetailPage`, `SettlementSection` — thuộc `TASK-094`).
- Không thay đổi endpoint HTTP, contract `docs/api/openapi.yaml`, hay public interface `AttachmentFacade` / `OrganizationFacade`.
- Không gắn `@SchedulerLock` cho `NotificationSseRegistry.sendHeartbeats` (heartbeat giữ kết nối SSE cục bộ từng JVM theo `ADR-0024`).
- Không sửa `.github/workflows/ci.yml`, `.agent/hooks/`, `.agent/githooks/`.

## 3. Solution

### Approach
1. **Hợp nhất `FileUploadPipeline` & an toàn TX cho `AttachmentService` + caller (`AC1`, `AC2`):**
   - Tạo lớp nội bộ `@Component class FileUploadPipeline` trong `vn.hrmpig.document.internal.service` sử dụng `FileValidator`, `VirusScannerPort`, `FileStoragePort`, `TransactionTemplate` và tái dùng `UploadSteps`.
   - API nội bộ kiểu `execute(String filename, UploadSource source, Consumer<FileValidator.ValidatedFile> extraValidation, String storageKey, Function<UploadedFile, T> persistInTx)`:
     1. Chạy `validator.validate(filename, source)` và `extraValidation` (nếu có, vd. kiểm `allowedContentTypes` cho `AttachmentService`).
     2. Chạy `UploadSteps.scan(scanner, validated.safeFilename(), source)` và `UploadSteps.put(storage, bucket, key, validated.contentType(), source)` **ngoài giao dịch DB**.
     3. Mở `tx.execute(status -> persistInTx.apply(new UploadedFile(bucket, key, validated, source.size())))`.
     4. Trong `catch (RuntimeException ex)`: gọi `storage.delete(bucket, key)` (bọc `try/catch` phụ để `ex.addSuppressed(cleanupEx)` nếu S3 xoá lỗi, không bao giờ che lỗi gốc) rồi `throw ex`.
   - Chuyển `EmployeeDocumentService.upload`, `LibraryDocumentService.upload`, và `AttachmentService.store` sang dùng `FileUploadPipeline` (xoá mã trùng lặp trong 2 service đầu; gỡ `@Transactional` khỏi `AttachmentService.store`, `.read`, `.delete`).
   - Refactor `AttachmentService.read` (dùng `readOnlyTx` lấy `StorageRef(bucket, key, originalName, contentType)` rồi gọi `storage.get` ngoài TX) và `AttachmentService.delete` (dùng `tx.execute` tìm + `delete` + `flush` trả `StorageRef`, sau khi TX commit mới gọi `storage.delete`).
   - Gỡ `@Transactional` ở các caller:
     - `AnnouncementService.uploadAttachment`: bỏ `@Transactional` (`targetResolver.companyVisible` đã chạy trong `@Transactional(readOnly = true)` của `OrganizationFacade`, `guard.checkCreateAnnouncement` đọc từ `CurrentAccess` trong RAM, sau đó `attachments.upload` chạy ClamAV/S3 ngoài TX).
     - `AnnouncementQueryService.downloadAttachment`: bỏ `@Transactional(readOnly = true)`, dùng `readOnlyTx` (qua `PlatformTransactionManager`) gọi `loadAuthorized(announcementId, caller)` và kiểm `announcement.hasAttachment(attachmentId)` **ngay trong TX** (vì `Announcement.attachments` là `LAZY`), trả về `attachmentId`, sau đó gọi `attachments.read(attachmentId)` ngoài TX.
     - `CorrespondenceAttachmentService.upload`: bỏ `@Transactional` (`orgs.companyVisible` đã tự mở read-only TX, `guard.requireAny` đọc in-memory, `readValidatedBytes` kiểm kích thước trước `getBytes()`, rồi `attachments.store` chạy ngoài TX).
     - `CorrespondenceAttachmentService.read`: bỏ `@Transactional(readOnly = true)`, dùng `readOnlyTx` tải `CorrespondenceLetter`, `CorrespondenceAssignment`, kiểm quyền + `belongsToLetter`, rồi gọi `attachments.read(attachmentId)` ngoài TX.
     - `AdvanceSettlementService.uploadReceipt`: bỏ `@Transactional`; (a) kiểm `file == null || file.isEmpty()` (`ADVANCE_INVALID_RECEIPT`) và `file.getSize() > RECEIPT_MAX_BYTES` (`400 ADVANCE_RECEIPT_TOO_LARGE`) **trước** `file.getBytes()`; (b) mở `readOnlyTx` đọc `advances.findById(advanceId)` (KHÔNG `FOR UPDATE`), kiểm `guard.checkSubmitter` + `AdvanceRules.canSubmitSettlement`, lấy `companyId`; (c) gọi `file.getBytes()` + `attachments.store(...)` ngoài TX; (d) mở `writeTx` gọi `advanceService.lockById(advanceId)` (`FOR UPDATE`), re-check submitter + trạng thái `DISBURSED`, lưu `AdvanceReceipt`; nếu `writeTx` ném `RuntimeException` thì gọi `attachments.delete(stored.id())` (dọn orphan, `addSuppressed` nếu lỗi) rồi ném lại.
     - `AdvanceSettlementService.readReceipt`: bỏ `@Transactional(readOnly = true)`, dùng `readOnlyTx` kiểm `advance` + `guard.checkView` + `receipts.findByAdvanceIdAndAttachmentId`, rồi gọi `attachments.read(attachmentId)` ngoài TX.
     - Giữ nguyên tuyệt đối `AssetService.java`.

2. **Tách SMTP khỏi giao dịch DB trên 4 `@ApplicationModuleListener` (`AC3`):**
   - Đổi cả 4 listener sang `@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)` (đã kiểm chứng trên `spring-modulith-events-api:2.2.0` — giữ nguyên outbox `event_publication`, đánh dấu hoàn tất/lỗi và `OutboxRetryConfig` retry):
     - `NotificationEmailListener`: inject `PlatformTransactionManager` dựng `readOnlyTx` & `writeTx`; (a) `tenant.callAs(context, () -> readOnlyTx.execute(...))` gọi `TenantSessions.apply(entityManager, context)` + `loadPending(...)`; (b) vòng lặp ngoài TX gọi `sender.send(message)` (bỏ qua `MailParseException | MailPreparationException` như cũ; để transient `MailException` lan ra cho outbox retry); (c) sau mỗi email gửi thành công, chạy `tenant.runAs(context, () -> writeTx.executeWithoutResult(...))` gọi `TenantSessions.apply(entityManager, context)` + `notificationService.markEmailSent(item.id(), clock.instant())`.
     - `AdvanceMailer`: dùng `readOnlyTx` trong `tenant.callAs(context, ...)` với `TenantSessions.apply(entityManager, context)` + `buildPayload(event)`, rồi gọi `sender.send(msg)` hoàn toàn ngoài TX.
     - `InvitationMailer`: (a) `writeTx` đọc `Account`, kiểm `PENDING`, gọi `invitations.issue(account)` trả `IssuedInvite(accountId, email, token)` và commit; (b) gọi `mail.send(message)` ngoài TX; (c) nếu `mail.send` ném `RuntimeException`, chạy `writeTx` thu hồi token (`invitations.revokeByAccountId(accountId)` — mở quyền package-private trên `Invitations`, bọc try/catch phụ `addSuppressed`) rồi **ném lại ngoại lệ gốc** để Spring Modulith giữ `event_publication.status = 'FAILED'` và retry.
     - `LoginAlertMailer`: đổi cả 2 method `on(NewDeviceLogin)` và `on(PasswordChanged)` sang `Propagation.NOT_SUPPORTED`; đọc `Account` qua `readOnlyTx` lấy `(accountId, email)` (không giữ TX khi gọi `mail.send(message)`).

3. **Bật Hibernate JDBC batching (`AC4`):**
   - Bổ sung vào `backend/src/main/resources/application.yml` dưới `spring.jpa.properties.hibernate`:
     - `jdbc.batch_size: 50`
     - `jdbc.batch_versioned_data: true`
     - `order_inserts: true`
     - `order_updates: true`

4. **Redis `.transactionAware()`, nối đủ 3 cache & `volatile-lru` (`AC5`):**
   - `CacheConfig.java`: thêm `.transactionAware()` vào `RedisCacheManager.builder(connectionFactory)`; mở rộng `BasicPolymorphicTypeValidator` thêm `.allowIfSubType("java.math.")` để `BigDecimal` trong `LeavePolicyResponse` tuần tự hoá/giải tuần tự hoá an toàn qua Jackson 3. Cập nhật `CacheConfigTest.java` để kiểm tra `TransactionAwareCacheDecorator` (unwrap `getTargetCache()` lấy `RedisCache` TTL) và thêm test round-trip Jackson 3 cho 3 snapshot DTO.
   - Tạo `OrganizationCache` (`@Component` trong `vn.hrmpig.organization.internal.service` để tách proxy AOP `@Cacheable`/`@CacheEvict`, tránh self-invocation):
     - `CachedUnit(UUID id, UUID companyId, UUID parentId, String code, String name, UnitType type, UUID headEmployeeId, long version)` + `UnitTreeSnapshot(ArrayList<CachedUnit> units)` — chỉ lưu cột của `org_unit`, **không** lưu `headName`.
     - `@Cacheable(cacheNames = CacheNames.ORG_UNIT_TREE, key = "#companyId")` trên `loadUnitTree(UUID companyId)` và `@CacheEvict(cacheNames = CacheNames.ORG_UNIT_TREE, key = "#companyId")` trên `evictUnitTree(UUID companyId)`.
     - Mọi caller kiểm RLS **trước** khi gọi `OrganizationCache`: `OrganizationFacadeImpl.units` / `.unitIdsByCode` kiểm `if (!companies.existsById(companyId)) return List.of()/Map.of()`; `UnitService.list` giữ `companies.load(companyId)` (ném 404 nếu không thấy) rồi đọc `orgCache.loadUnitTree(companyId)` và tự giải `headNames(...)` ngoài cache. Evict tại `UnitService.create`, `update`, `move`, `delete`.
     - `CompanySettingsSnapshot(UUID id, String code, String name, String employeeCodePrefix, ArrayList<Integer> weeklyDaysOff, int approvalReminderHours, long version)` với `@Cacheable(cacheNames = CacheNames.COMPANY_SETTINGS, key = "#companyId", unless = "#result == null")` và `@CacheEvict(cacheNames = CacheNames.COMPANY_SETTINGS, key = "#companyId")`.
     - `CompanyService.get` kiểm `companies.existsById(id)` (404 nếu ẩn) rồi đọc snapshot; `OrganizationFacadeImpl.weeklyDaysOff`, `approvalReminderHours`, `employeeCodePrefix` kiểm `companies.existsById(companyId)` (`Optional.empty()` nếu ẩn) rồi đọc snapshot. Evict tại `CompanyService.create`, `CompanyService.update`, `OrganizationFacadeImpl.updateWeeklyDaysOff`, `OrganizationFacadeImpl.updateApprovalReminderHours`.
   - Tạo `LeavePolicyCache` (`@Component` trong `vn.hrmpig.leave.internal.service`):
     - `@Cacheable(cacheNames = CacheNames.LEAVE_TYPES, key = "#companyId")` cho `loadPolicy(UUID companyId)` trả `LeavePolicyResponse` (gọi `policies.findByCompanyId(companyId)` → `LeavePolicyResponse` hoặc mặc định); `@CacheEvict(cacheNames = CacheNames.LEAVE_TYPES, key = "#companyId")` cho `evict(UUID companyId)`.
     - `LeavePolicyService.get` vẫn kiểm `guard.checkView(companyId)` + `checkCompanyVisible(companyId)` trước khi gọi cache; `specFor` kiểm `organization.companyVisible(companyId)` (hoặc chạy trong tenant context) rồi ánh xạ từ `LeavePolicyResponse` → `PolicySpec`. Evict tại `LeavePolicyService.update` và `ensureDefault` (khi tạo bản ghi mặc định mới).
   - Redis eviction policy: đổi `--maxmemory-policy allkeys-lru` → `volatile-lru` trong `compose.yaml:104`, `compose/compose.staging.yaml:170`, `compose/compose.prod.yaml:176` (và nâng `--maxmemory 256mb` → `384mb` trong `compose/compose.prod.yaml:176` nếu ASSUMPTION #2 được duyệt).

5. **Flyway hot-query indexes (`AC6`):**
   - Tạo `backend/src/main/resources/db/migration/V202612171200__perf_hot_query_indexes.sql`:
     - `create index if not exists ix_att_punch_company_work_date on att_punch (company_id, work_date);`
     - `create index if not exists ix_wf_request_company_status_from on wf_request (company_id, status, from_date, submitted_at);`
     - `create index if not exists ix_wf_request_step_pending_reminder on wf_request_step (opened_at) where state = 'PENDING' and reminded_at is null and opened_at is not null;`
     - (Nếu ASSUMPTION #3 được duyệt) `create index if not exists ix_ntf_notification_announcement_recipient on ntf_notification (announcement_id, recipient_account_id) where announcement_id is not null;`

6. **Gắn `@SchedulerLock` cho 9 scheduler & chuẩn hoá múi giờ VN (`AC7`):**
   - Quy ước tên khoá `<module>:<job>` khớp 4 scheduler hiện có (`calendar:event-reminder`, `correspondence:overdue`, `employee:pseudonymize`, `attendance:punch-location-purge`):
     1. `DocumentExpiryService.scheduledScan`: `zone = "Asia/Ho_Chi_Minh"`, `@SchedulerLock(name = "document:expiry-scan", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")` (+ sửa `LocalDate.now(clock.withZone(ZONE))` nếu ASSUMPTION #4 được duyệt).
     2. `ContractExpiryService.scheduledScan`: `zone = "Asia/Ho_Chi_Minh"`, `@SchedulerLock(name = "employee:contract-expiry-scan", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")` (+ sửa `LocalDate.now(clock.withZone(ZONE))` nếu ASSUMPTION #4 được duyệt).
     3. `LeavingScheduler.scheduledRun`: `@SchedulerLock(name = "employee:leaving-apply", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")`.
     4. `OutboxRetryConfig.resubmit`: `@SchedulerLock(name = "shared:outbox-retry", lockAtMostFor = "PT4M", lockAtLeastFor = "PT10S")` (chú ý `OutboxRetryConfig` phải để method package-private/public không `final` để proxy AOP của ShedLock hoạt động — cần bỏ `proxyBeanMethods = false` chỉ khi tự gọi nội bộ, nhưng ShedLock dùng `BeanPostProcessor` proxy bean nên `OutboxRetryConfig` cần là non-final method và không dùng `final` class).
     5. `DocumentTrashService.scheduledPurge`: `zone = "Asia/Ho_Chi_Minh"`, `@SchedulerLock(name = "document:trash-purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")`.
     6. `AccountDeactivationScheduler.scheduledRun`: `@SchedulerLock(name = "identity:account-deactivation", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")`.
     7. `ApprovalReminderScheduler.scheduledRun`: `@SchedulerLock(name = "workflow:approval-reminder", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")`, đồng thời trích thân hàm sang `public void scanDueReminders()` và cập nhật `ApprovalReminderIntegrationTest` (`:122,127,138,177`) + `NotificationIntegrationTest:149` gọi `scanDueReminders()` (hoặc giữ `scheduledRun()` 1 lần ở `NotificationIntegrationTest` để kiểm entry point).
     8. `TransferScheduler.scheduledRun`: `@SchedulerLock(name = "employee:transfer-apply", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")`.
     9. `EmployeeImportService.purgeOld`: `zone = "Asia/Ho_Chi_Minh"`, `@SchedulerLock(name = "employee:import-purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")`.
   - `NotificationSseRegistry.sendHeartbeats`: giữ nguyên không khoá phân tán.
   - Viết unit test `SchedulerLockAuditTest` dùng reflection kiểm duyệt tự động toàn bộ `@Scheduled` trong `vn.hrmpig` để ngăn hồi quy ở các module tương lai.

7. **Vá test flake nhẹ (`AC8`):**
   - 4 bài test `failed.resubmit` (`NotificationIntegrationTest`, `AnnouncementIntegrationTest`, `CalendarReminderIntegrationTest`, `AccountIntegrationTest`):
     - Stub `mail.send(...)` đúng 1 lần trước khi phát sự kiện bằng `AtomicBoolean failMail = new AtomicBoolean(true)` trong `doAnswer(inv -> { if (failMail.get()) throw new MailSendException("SMTP down"); return null; })` — xoá hoàn toàn `doNothing().when(mail)` và `clearInvocations(mail)` chạy song song.
     - Dùng Awaitility chờ truy vấn `select count(*) from event_publication where status = 'FAILED' and ...` đạt `>= 1` trước khi đặt `failMail.set(false)` và gọi `failed.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO))`.
   - `frontend/src/features/identity/__tests__/LoginPage.test.tsx`:
     - Dòng 75: `await user.click(await screen.findByRole('button', { name: 'Đăng nhập' }));`
     - Dòng 118: `expect(await screen.findByText('Vui lòng nhập mật khẩu')).toBeInTheDocument();`
   - (Nếu ASSUMPTION #4 được duyệt) Đổi `LocalDate.now()` sang `LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))` tại `AssignmentIntegrationTest.java:39`, `EmployeeIntegrationTest.java:469`, `DocumentIntegrationTest.java:233,297` và trong `DocumentExpiryService.scheduledScan:126`, `ContractExpiryService.scheduledScan:129`.

### Alternatives considered
1. **Thay `@ApplicationModuleListener` bằng `@TransactionalEventListener(phase = AFTER_COMMIT)` + `@Async` thuần:**
   - *Lý do loại:* Mất hoàn toàn bảng outbox `event_publication` và cơ chế tự động thử lại khi SMTP gián đoạn hoặc backend restart (`ADR-0005`). Dùng `@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)` vừa cắt hoàn toàn giao dịch DB khỏi lúc gọi SMTP, vừa giữ nguyên outbox + retry của Spring Modulith 2.2.0.
2. **Cache thẳng `List<UnitResponse>` (có `headName`) hoặc đặt `@Cacheable` trực tiếp lên `OrganizationFacadeImpl.units()` không kiểm RLS trước:**
   - *Lý do loại:* (a) Khi nhân viên trưởng đơn vị đổi tên ở module `employee`, `org-unit-tree` không bị evict nên sẽ hiện tên cũ tối đa 30 phút; tách `headNames` ra ngoài cache giải quyết triệt để. (b) Cache theo key `companyId` mà không kiểm `companies.existsById(companyId)` trước sẽ bỏ qua PostgreSQL RLS (`ADR-0003`), cho phép người dùng công ty A đọc cây đơn vị/cài đặt của công ty B nếu biết `companyId`.
3. **Giữ `allkeys-lru` hoặc dùng `volatile-ttl` cho Redis:**
   - *Lý do loại:* `allkeys-lru` có nguy cơ thu hồi tập `hrm:session:index:*` (không có TTL) khi Redis chạm `maxmemory`, làm hỏng tính năng liệt kê/đăng xuất phiên thiết bị khác (`BR-40`, `ADR-0004`). `volatile-ttl` đuổi khóa sắp hết hạn trước nên có thể đẩy sớm khóa session/ShedLock thay vì cache ít dùng. `volatile-lru` vừa bảo vệ mọi khóa không TTL vừa thu hồi cache ít dùng nhất trước.
4. **Dùng `CREATE INDEX CONCURRENTLY` trong migration Flyway:**
   - *Lý do loại:* Flyway mặc định chạy migration trong giao dịch, PostgreSQL từ chối `CREATE INDEX CONCURRENTLY` bên trong transaction block; phải cấu hình non-transactional migration riêng. Với quy mô hiện tại (chưa go-live, ≤ 5.000 nhân sự), `CREATE INDEX IF NOT EXISTS` tiêu chuẩn hoàn thành trong vài mili-giây, nguyên tử và nhất quán với toàn bộ 40+ migration hiện có.

### Touches
- **Document & upload callers (không chạm `AssetService.java`):**
  - Thêm mới: `backend/src/main/java/vn/hrmpig/document/internal/service/FileUploadPipeline.java`
  - Sửa: `EmployeeDocumentService.java`, `LibraryDocumentService.java`, `AttachmentService.java`
  - Sửa caller: `AnnouncementService.java`, `AnnouncementQueryService.java`, `AnnouncementAttachments.java`, `CorrespondenceAttachmentService.java`, `AdvanceSettlementService.java`, `AdvanceErrorCode.java`
- **Mailers (4 listener):**
  - Sửa: `NotificationEmailListener.java`, `AdvanceMailer.java`, `InvitationMailer.java`, `Invitations.java`, `LoginAlertMailer.java`
- **JPA batching, Redis cache & Compose:**
  - Sửa: `backend/src/main/resources/application.yml`, `backend/src/main/java/vn/hrmpig/shared/cache/CacheConfig.java`
  - Thêm mới: `backend/src/main/java/vn/hrmpig/organization/internal/service/OrganizationCache.java`, `backend/src/main/java/vn/hrmpig/leave/internal/service/LeavePolicyCache.java`
  - Sửa: `OrganizationFacadeImpl.java`, `UnitService.java`, `CompanyService.java`, `LeavePolicyService.java`
  - Sửa hạ tầng: `compose.yaml`, `compose/compose.staging.yaml`, `compose/compose.prod.yaml`
- **Flyway migration & bảng bị ảnh hưởng:**
  - Thêm mới: `backend/src/main/resources/db/migration/V202612171200__perf_hot_query_indexes.sql` (chỉ `CREATE INDEX IF NOT EXISTS` trên `att_punch`, `wf_request`, `wf_request_step`, và `ntf_notification` nếu ASSUMPTION #3 được duyệt)
- **Schedulers (9 file):**
  - Sửa: `DocumentExpiryService.java`, `ContractExpiryService.java`, `LeavingScheduler.java`, `OutboxRetryConfig.java`, `DocumentTrashService.java`, `AccountDeactivationScheduler.java`, `ApprovalReminderScheduler.java`, `TransferScheduler.java`, `EmployeeImportService.java`
- **Tests (BE + FE):**
  - Thêm mới: `FileUploadPipelineTest.java`, `AttachmentServiceTest.java`, `AdvanceSettlementServiceTest.java`, `MailerTransactionBoundaryTest.java`, `SchedulerLockAuditTest.java`
  - Sửa: `CacheConfigTest.java`, `ApplicationIntegrationTest.java`, `OrganizationApiIntegrationTest.java`, `LeaveIntegrationTest.java`, `ApprovalReminderIntegrationTest.java`, `NotificationIntegrationTest.java`, `AnnouncementIntegrationTest.java`, `CalendarReminderIntegrationTest.java`, `AccountIntegrationTest.java`, `frontend/src/features/identity/__tests__/LoginPage.test.tsx` (và nếu ASSUMPTION #4 được duyệt: `AssignmentIntegrationTest.java`, `EmployeeIntegrationTest.java`, `DocumentIntegrationTest.java`)
- **Tài liệu sống (cập nhật ở Bước 7 / §7):** `docs/architecture/data-model.md`, `docs/modules/document.md`, `docs/modules/organization.md`, `docs/modules/leave.md`, `docs/modules/shared.md`, `docs/platform/PLATFORM.md`.
- **Phụ thuộc chéo:** `ModularityTest` (`ApplicationModules.verify()`), `ArchitectureTest` (`redisOnlyInShared`, `servicesAreUsedOnlyByControllersAndServices`).

### Risks
1. **Lỗi giải tuần tự hoá Jackson 3 trên Redis cache (`BasicPolymorphicTypeValidator`):** Jackson 3 từ chối immutable collection (`List.of`/`toList()`) hoặc kiểu ngoài allowlist (`java.math.BigDecimal`). *Phát hiện & giảm thiểu:* Dùng `ArrayList` trong `UnitTreeSnapshot`/`CompanySettingsSnapshot`, thêm `.allowIfSubType("java.math.")`, và viết unit test round-trip serialize/deserialize thật qua `GenericJacksonJsonRedisSerializer` trong `CacheConfigTest` + IT chạy trên Redis 7 Testcontainers.
2. **Bỏ sót kiểm tra RLS trước khi đọc cache → rò rỉ dữ liệu liên công ty (`ADR-0003`):** *Phát hiện & giảm thiểu:* Bắt buộc gọi `companies.existsById`/`companies.load`/`organization.companyVisible` trước mọi lời gọi `OrganizationCache`/`LeavePolicyCache`, và viết cross-company leak test với `app.cache.enabled=true` (công ty A đã warm cache, công ty B gọi vẫn nhận 404/rỗng).
3. **`LazyInitializationException` khi gỡ `@Transactional(readOnly = true)` ở `AnnouncementQueryService.downloadAttachment`:** `Announcement.attachments` là `FetchType.LAZY` (`Announcement.java:52`). *Phát hiện & giảm thiểu:* Gọi `announcement.hasAttachment(attachmentId)` ngay bên trong khối `readOnlyTx` trước khi trả về và đọc S3 ngoài TX; kiểm chứng bằng `AnnouncementIntegrationTest`.
4. **Tệp S3 mồ côi nếu trạng thái `Advance` thay đổi trong lúc upload `uploadReceipt`:** *Phát hiện & giảm thiểu:* Re-lock `FOR UPDATE` + re-check `canSubmitSettlement` trong TX ghi ngắn; bất kỳ `RuntimeException` nào đều gọi `attachments.delete(stored.id())` dọn DB + S3 trước khi ném lại.
5. **Tương tác `Propagation.NOT_SUPPORTED` với Spring Modulith outbox & `TenantSessions.apply`:** Nếu `TenantSessions.apply` chạy ngoài TX thì `set_config(..., true)` sẽ vô hiệu hoặc lỗi `EntityManager`. *Phát hiện & giảm thiểu:* Luôn gọi `TenantSessions.apply(entityManager, context)` bên trong `TransactionTemplate.execute`, và kiểm chứng trực tiếp bằng 4 IT outbox retry + unit test xác nhận `!TransactionSynchronizationManager.isActualTransactionActive()` khi `JavaMailSender.send` chạy.
6. **ShedLock `lockAtLeastFor = "PT10S"` chặn các integration test gọi `scheduledRun()` nhiều lần liên tiếp:** *Phát hiện & giảm thiểu:* Tách `ApprovalReminderScheduler.scanDueReminders()` cho `ApprovalReminderIntegrationTest` (và xác minh toàn bộ các IT gọi `scheduledRun()` khác chỉ gọi 1 lần mỗi test).
7. **Kế hoạch rollback:** Toàn bộ thay đổi cô lập trên nhánh `perf/TASK-093-*`; migration chỉ thêm index nên có thể `DROP INDEX IF EXISTS ...` tức thì không mất dữ liệu; cache tắt nóng bằng biến môi trường `APP_CACHE_ENABLED=false`; Redis `maxmemory-policy` đổi lại qua `compose*.yaml` mà không cần xoá dữ liệu.

### Slices
*(Ngân sách size M: ≤ 8.500 LOC, mỗi checkpoint ≤ 500 weighted LOC — tests tính 50%. Tổng ước lượng ~990 weighted LOC, 5 slice xanh độc lập:)*
1. **Slice 1 (~250 weighted LOC) — `FileUploadPipeline` & an toàn TX upload/download (`AC1`, `AC2`):**
   - Viết test (Red) cho `FileUploadPipelineTest`, `AttachmentServiceTest`, `AdvanceSettlementServiceTest` (size check trước `getBytes()`, cleanup S3/attachment khi DB lỗi, không giữ TX khi quét/tải).
   - Tạo `FileUploadPipeline`, refactor `EmployeeDocumentService`, `LibraryDocumentService`, `AttachmentService`, và gỡ outer `@Transactional` khỏi `AnnouncementService`, `AnnouncementQueryService`, `CorrespondenceAttachmentService`, `AdvanceSettlementService` (không chạm `AssetService.java`).
   - Chạy `kit-run check` + IT liên quan → checkpoint.
2. **Slice 2 (~180 weighted LOC) — Tách SMTP khỏi DB TX trên 4 listener (`AC3`):**
   - Viết test (Red) `MailerTransactionBoundaryTest` xác minh `Propagation.NOT_SUPPORTED`, `sender.send` chạy ngoài TX, và `InvitationMailer` thu hồi token + ném lại khi SMTP lỗi.
   - Cập nhật `NotificationEmailListener`, `AdvanceMailer`, `InvitationMailer`, `Invitations`, `LoginAlertMailer`.
   - Chạy `kit-run check` + IT mailers → checkpoint.
3. **Slice 3 (~250 weighted LOC) — Hibernate batching, Redis `transactionAware`, nối 3 cache & `volatile-lru` (`AC4`, `AC5`):**
   - Viết test (Red): cập nhật `CacheConfigTest` (`TransactionAwareCacheDecorator` + Jackson 3 round-trip 3 snapshot DTO) + cache hit/evict/RLS isolation test trong `OrganizationApiIntegrationTest` và `LeaveIntegrationTest`.
   - Bật Hibernate batching trong `application.yml`, thêm `.transactionAware()` + `java.math.` trong `CacheConfig`, dựng `OrganizationCache` & `LeavePolicyCache` và nối vào `OrganizationFacadeImpl`, `UnitService`, `CompanyService`, `LeavePolicyService`, đổi `allkeys-lru` → `volatile-lru` trong 3 file `compose*.yaml` (+ `384mb` prod nếu duyệt).
   - Chạy `kit-run check` + IT organization/leave/cache → checkpoint.
4. **Slice 4 (~160 weighted LOC) — Flyway hot-query indexes & `@SchedulerLock` cho 9 scheduler (`AC6`, `AC7`):**
   - Viết test (Red): `SchedulerLockAuditTest` + assertion kiểm index `pg_indexes` trong `ApplicationIntegrationTest`.
   - Tạo `V202612171200__perf_hot_query_indexes.sql`, gắn `@SchedulerLock` cho 9 scheduler + `zone = "Asia/Ho_Chi_Minh"` cho 4 cron + tách `ApprovalReminderScheduler.scanDueReminders()`.
   - Chạy `kit-run check` + `ApplicationIntegrationTest` + `ApprovalReminderIntegrationTest` → checkpoint.
5. **Slice 5 (~150 weighted LOC) — Vá test flake nhẹ BE + FE & tổng kiểm chứng (`AC8`):**
   - Vá 4 bài test `failed.resubmit` (Awaitility chờ `event_publication.status = 'FAILED'` + `AtomicBoolean` `doAnswer`), vá `LoginPage.test.tsx:75,118` (và 3 test UTC/VN + 2 expiry scheduler nếu ASSUMPTION #4 được duyệt).
   - Stress-run lặp lại các bài test đã vá + chạy full `.agent/scripts/kit-run testcov` + `kit-review` + cập nhật docs sống (`§7`) → checkpoint.

## 4. Test plan
Xem ma trận kiểm thử chi tiết (Core 6 Test Matrix + ánh xạ đầy đủ `AC1`–`AC8`) tại [`docs/qa/TASK-093.md`](../../docs/qa/TASK-093.md). Mọi test mới được viết và quan sát fail (Red) trước khi cài đặt mã từng slice.

## 5. Implementation steps
1. **Slice 1 (`kit/TASK-093/cp-3`)**: Tạo `FileUploadPipeline`, refactor `EmployeeDocumentService`, `LibraryDocumentService`, `AttachmentService` (S3/ClamAV ngoài TX, dọn S3 mồ côi, `afterCommit` khi đang ở TX ngoài), gỡ `@Transactional` ở `AnnouncementService`, `AnnouncementQueryService` (giữ kiểm lazy `attachments` trong `readOnlyTx`), `CorrespondenceAttachmentService`, `AdvanceSettlementService` (kiểm > 10 MB trước `getBytes()`, bỏ `FOR UPDATE` lúc upload, dọn orphan nếu TX ghi lỗi). Không chạm `AssetService.java`.
2. **Slice 2 (`kit/TASK-093/cp-4`)**: Chuyển 4 `@ApplicationModuleListener` mailer (`NotificationEmailListener`, `AdvanceMailer`, `InvitationMailer`, `LoginAlertMailer`) sang `Propagation.NOT_SUPPORTED` + `TransactionTemplate` ngắn (`TenantSessions.apply` cho RLS); `InvitationMailer` thu hồi đích danh `tokenHash` qua `Invitations.revokeTokenHash` trước khi rethrow khi SMTP lỗi.
3. **Slice 3 (`kit/TASK-093/cp-5`)**: Bật Hibernate JDBC batching (`application.yml`), thêm `.transactionAware()` + `java.math.` vào `CacheConfig`, nối `OrganizationCache` (`org-unit-tree`, `company-settings`) & `LeavePolicyCache` (`leave-types`) kiểm RLS trước cache hit và evict đủ mọi đường ghi, đổi Redis sang `volatile-lru` (+ prod `384mb`).
4. **Slice 4 (`kit/TASK-093/cp-6`)**: Tạo `V202612171200__perf_hot_query_indexes.sql` (4 index nóng, `include (request_id)` trên `ix_wf_request_step_pending_reminder`), gắn `@SchedulerLock` cho 9 scheduler + `zone = "Asia/Ho_Chi_Minh"` cho 4 cron + `LocalDate.now(clock.withZone(VN_ZONE))` cho `DocumentExpiryService`/`ContractExpiryService` + tách `ApprovalReminderScheduler.scanDueReminders()` + `SchedulerLockAuditTest`.
5. **Slice 5 (`kit/TASK-093/cp-7`) & Review Fixes**: Tạo `OutboxTestSupport` (`AtomicBoolean` + `awaitFailedPublications` chờ đủ `N` hàng `FAILED`), vá 4 IT outbox retry, `LoginPage.test.tsx`, 3 IT múi giờ UTC/VN, ánh xạ `ADVANCE_RECEIPT_TOO_LARGE` ở FE (`errors.ts` + `errors.test.ts`), và sửa `AssetOpeningImportService` flush cha `Asset` trước con `AssetEvent` để tương thích `hibernate.order_inserts: true`.

## 7. Result
**Thay đổi chính:**
- **An toàn TX & `FileUploadPipeline` (`AC1`, `AC2`):** Hợp nhất `validate → ClamAV → S3 put → tx(persist) → cleanup` vào `FileUploadPipeline`; tách hoàn toàn ClamAV/S3 khỏi DB TX ở `AttachmentService` (kèm `TransactionSynchronization.afterCommit()` trong `delete`), `AnnouncementService`, `AnnouncementQueryService`, `CorrespondenceAttachmentService`, và `AdvanceSettlementService` (thêm `ADVANCE_RECEIPT_TOO_LARGE` + ánh xạ FE `errors.ts` & `errors.test.ts`, kiểm giới hạn 10 MB trước `file.getBytes()`, bỏ `FOR UPDATE` lúc upload). **Giữ nguyên `AssetService.java` (0 dòng sửa).**
- **SMTP ngoài DB TX (`AC3`):** Chuyển 4 listener (`NotificationEmailListener`, `AdvanceMailer`, `InvitationMailer`, `LoginAlertMailer`) sang `@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)` + `TransactionTemplate` ngắn (`TenantSessions.apply` cho bảng RLS); `InvitationMailer` thu hồi đích danh `tokenHash` qua `Invitations.revokeTokenHash` khi SMTP lỗi để không ảnh hưởng token mới nếu resend song song.
- **Hibernate JDBC batching (`AC4`):** Bật `batch_size: 50`, `batch_versioned_data: true`, `order_inserts: true`, `order_updates: true` trong `application.yml`; đồng thời chuẩn hoá `AssetOpeningImportService.upsertAll` flush lô `Asset` mới trước khi chèn `AssetEvent` để tránh FK violation `23503` dưới `order_inserts: true`.
- **Redis cache & `volatile-lru` (`AC5`):** Bật `.transactionAware()` + allowlist `java.math.` trong `CacheConfig`; nối đủ 3 cache còn lại (`org-unit-tree`, `company-settings` qua `OrganizationCache`; `leave-types` qua `LeavePolicyCache`) kiểm RLS trước mọi cache hit, giải `headNames` ngoài cache, evict đủ mọi đường ghi; đổi Redis sang `volatile-lru` trên `compose.yaml`, `compose/compose.staging.yaml`, `compose/compose.prod.yaml` (nâng prod `--maxmemory 384mb`).
- **Flyway indexes & `@SchedulerLock` (`AC6`, `AC7`):** Thêm `V202612171200__perf_hot_query_indexes.sql` (4 index nóng); gắn `@SchedulerLock` cho 9 scheduler (gồm `public void resubmit()` trên `OutboxRetryConfig`), bổ sung `zone = "Asia/Ho_Chi_Minh"` cho 4 cron và giờ VN cho `DocumentExpiryService`/`ContractExpiryService`, tách `ApprovalReminderScheduler.scanDueReminders()`, giữ nguyên `NotificationSseRegistry.sendHeartbeats` không khoá; bảo vệ chống hồi quy bằng `SchedulerLockAuditTest`.
- **Vá test flake nhẹ (`AC8`):** Thêm `OutboxTestSupport` sửa 4 IT `failed.resubmit` (chờ đủ `N` hàng `status = 'FAILED'` + `AtomicBoolean` `doAnswer`), sửa `LoginPage.test.tsx:74,75,118`, và sửa 3 IT UTC/VN (`AssignmentIntegrationTest`, `EmployeeIntegrationTest`, `DocumentIntegrationTest`).

**Kiểm chứng:**
- `.agent/scripts/kit-run format_check lint typecheck arch ops docs trace dup`: **PASS** (`ops lint OK (8 check(s))`, `104/104` diagram, `kit-trace: 0 error(s)`, `jscpd: 2.92%` ≤ 3%).
- `.agent/scripts/kit-run testcov`: **PASS** — BE unit `304/304`, BE integration `401/401`, JaCoCo `All coverage checks have been met` (≥ 70%), FE `74/74` file / `434/434` test + `c8` ≥ 70%.
- Stress & UTC check: `LoginPage.test.tsx` 5/5 lượt pass; 7 IT outbox/timezone 51/51 pass dưới `-Duser.timezone=UTC`.
- Đánh giá độc lập (Code & Security Review): `BLOCKER 0 · MAJOR 3 fixed · MINOR 3 fixed · NIT 4 fixed`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/document.md`, `docs/modules/organization.md`, `docs/modules/leave.md`, `docs/modules/notification.md`, `docs/modules/shared.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` (`V202612171200__perf_hot_query_indexes.sql`) |
| API contract | n/a — không thay đổi endpoint, payload hay schema trong `docs/api/openapi.yaml` |
| Security / personal data | n/a — không thay đổi phạm vi PII hay mô hình đe doạ; đã bảo toàn RLS trước cache hit và fail-closed ClamAV |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | n/a — giữ nguyên ranh giới module (`ModularityTest` & `ArchitectureTest` pass) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — tác vụ tối ưu hiệu năng/ổn định runtime (`NFR-01`, `NFR-02`, `NFR-06`, `NFR-07`), không đổi phạm vi FR/US/BR |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` (4 mục: ánh xạ FE `ErrorCode`, chờ đủ `N` hàng `FAILED` cho outbox test, `revokeTokenHash` tránh race resend, flush cha trước con khi bật `hibernate.order_inserts: true`) |
| ADR | n/a — tuân thủ các ADR hiện hành (`ADR-0003`, `ADR-0004`, `ADR-0005`, `ADR-0008`, `ADR-0011`, `ADR-0018`, `ADR-0022`, `ADR-0023`, `ADR-0024`), không đổi quyết định kiến trúc mới |

## Risks / rollback notes
- **Rollback nhanh:** Nhánh `perf/TASK-093-*` tách biệt hoàn toàn với `AssetService.java` (`TASK-094`). Migration `V202612171200__perf_hot_query_indexes.sql` chỉ thêm 4 index (`DROP INDEX IF EXISTS ix_att_punch_company_work_date, ix_wf_request_company_status_from, ix_wf_request_step_pending_reminder, ix_ntf_notification_announcement_recipient;`) nên hoàn tác tức thì không mất dữ liệu. Cache Redis tắt nóng qua `APP_CACHE_ENABLED=false`. Chính sách `volatile-lru` và `--maxmemory 384mb` đổi trực tiếp trong `compose*.yaml` mà không xoá dữ liệu Redis.
- **Lưu ý vận hành khi bật `hibernate.order_inserts: true`:** Mọi service tương lai trộn cập nhật cha cũ (chèn bản ghi con có FK `UUID` không `@ManyToOne`) và tạo cha mới trong cùng TX cần `flush()` cha mới trước khi lưu con (đã ghi nhận vào `.agent/memory/LESSONS.md`).

## Progress log
- 2026-12-18 12:11 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — aligned outbox IT count with TASK-076 100-ID batching, all 4 outbox ITs pass [code 901d0e22efa3]
- 2026-12-18 11:55 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — develop sync (PR #83+#84+#85) verified: dup, ops, arch, 79/79 cross-ITs pass [code 5a2afa3ce0df]
- 2026-12-18 09:56 — finished, PR to develop
- 2026-12-18 09:50 — checkpoint cp-9: record code review stamp
- 2026-12-18 09:49 — Review: BLOCKER 0 · MAJOR 3 fixed · MINOR 3 fixed · NIT 4 fixed — by code-reviewer [code c0a702ae9f9d]
- 2026-12-18 09:49 — checkpoint cp-8: review fixes, order_inserts safety, living docs and QA
- 2026-12-18 09:05 — checkpoint cp-7: slice 5: fix outbox retry, LoginPage, and UTC/VN test flakes
- 2026-12-18 09:01 — checkpoint cp-6: slice 4: Flyway hot-query indexes and ShedLock on 9 schedulers
- 2026-12-18 08:58 — checkpoint cp-5: slice 3: Hibernate batching, 3 Redis caches, volatile-lru
- 2026-12-18 08:54 — checkpoint cp-4: slice 2: move SMTP outside DB transactions on 4 mailers
- 2026-12-18 08:51 — checkpoint cp-3: slice 1: FileUploadPipeline and attachment TX safety
- 2026-12-18 08:45 — checkpoint cp-2: confirm 4 assumptions and plan-ok
- 2026-12-18 08:45 — Plan approved by Tùng Nguyễn
- 2026-12-18 01:35 — checkpoint cp-1: plan §1-§4 + docs/qa/TASK-093.md
- 2026-12-18 01:26 — started in worktree ../HRM-TASK-093 on perf/TASK-093-toi-uu-runtime-backend-an-toan-tx-va-va (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-18 — created

## Handoff notes
- Đã hoàn tất 5 slice + sửa toàn bộ 3 MAJOR, 3 MINOR, 4 NIT từ review độc lập + vượt qua `kit-run testcov`, `dup`, `ops`, `docs`, `trace`. Sẵn sàng merge PR vào `develop` sau khi người dùng duyệt (không xung đột file với `TASK-094` — `AssetService.java` không thay đổi).
