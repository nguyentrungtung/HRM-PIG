---
id: TASK-030
title: Uỷ quyền duyệt và nhắc đơn quá hạn + Đăng và nhận thông báo nội bộ
status: done
type: feature
priority: P2
tags: [ui]
size: M
template: 3
goal_ref: G2
change: 
depends_on: [TASK-028]
assignee:
branch: feature/TASK-030-uy-quyen-duyet-va-nhac-don-qua-han-dang
worktree: ../HRM-TASK-030
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-16 12:10
started: 2026-12-16
done: 2026-12-16
---
# TASK-030 — Uỷ quyền duyệt và nhắc đơn quá hạn + Đăng và nhận thông báo nội bộ
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ 150 changed lines, one obvious approach) · M (one vertical slice: 150–350, budget 500) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS and shows the plan; a human runs
     `kit-task plan-ok` (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
Uỷ quyền duyệt và nhắc đơn quá hạn + Đăng và nhận thông báo nội bộ. Giai đoạn: M1 (`docs/plan/ROADMAP.md`).

Source: `US-15` (`docs/ba/stories/US-15-uy-quyen-duyet-khi-vang.md`), `US-16` (`docs/ba/stories/US-16-nhac-don-cho-duyet-qua-han.md`), `US-17` (`docs/ba/stories/US-17-dang-va-nhan-thong-bao-noi-bo.md`), `UC-09` (`docs/ba/use-cases/UC-09-duyet-don.md`), `UC-10` (`docs/ba/use-cases/UC-10-dang-thong-bao-noi-bo.md`), `BR-12`, `BR-19`, `FR-21`, `FR-22`, `FR-23` (`docs/ba/REQUIREMENTS.md`), `docs/plan/ROADMAP.md` (`TASK-008`, 2026-12-09; gộp `TASK-031` vào `TASK-030` ngày 2026-12-09).

Sự kiện đã đo trực tiếp từ codebase:
- **Module `workflow` hiện có** (`backend/src/main/java/vn/hrmpig/workflow/`): `RequestService.submitFor` chụp tuyến duyệt qua `RequestRouteFreezer` → `ApproverResolver` và phát sự kiện outbox `RequestSubmitted(requestId, companyId, approverAccountIds)`; `RequestDecisionService` duyệt/từ chối/huỷ có `PESSIMISTIC_WRITE` + `version` và phát `RequestDecided(requestId, companyId, submitterAccountId, outcome, nextApproverAccountIds)`.
- **Schema `wf_request_step` & `wf_request_approver` hiện tại** (`backend/src/main/resources/db/migration/V202612112300__workflow_create_requests.sql`): chưa có bảng `wf_delegation`; `wf_request_step` chưa có `opened_at`, `reminded_at`; `wf_request_approver` chưa ghi thông tin người uỷ quyền (`delegated_from_account_id`, `delegated_from_name`).
- **Cấu hình N giờ nhắc duyệt đã tồn tại sẵn ở DB & `organization`** (`backend/src/main/resources/db/migration/V202612100900__organization.sql`, `Company.java`, `CompaniesPage.tsx`, `CompanyDialog.tsx`): cột `org_company.approval_reminder_hours` (`1..168`, mặc định `24` theo `TASK-013` Q5), nhưng `OrganizationFacade` chưa expose method đọc/cập nhật giá trị này cho `workflow`, và HR công ty (không phải `ROLE_SYSTEM_ADMIN`) chưa có chỗ tự chỉnh N trong phần Đơn từ.
- **Module `notification` chưa tồn tại** ở cả backend (`vn.hrmpig.notification`) lẫn frontend (`frontend/src/features/notification`); bảng `.agent/rules/project/modules.md` đã định nghĩa sẵn ranh giới `notification` ở đáy DAG (`allowedDependencies`: `shared`, `organization`, `identity`, `employee`, `workflow`, `document`; không module nào phụ thuộc `notification`).
- **Hạ tầng có sẵn để dùng lại**:
  - Quyền `Feature.ANNOUNCEMENTS` đã có sẵn trong `RoleTemplate.java` (Admin & HR = toàn quyền; Manager & Employee = `VIEW`) — không cần migration thêm quyền IAM.
  - Outbox tự thử lại đã có sẵn: Spring Modulith `event_publication` + `OutboxRetryConfig.java` (`@Scheduled` mỗi 5 phút, tối đa 24 lần + `republish-outstanding-events-on-restart: true`); mẫu listener ném lỗi để outbox retry nằm ở `InvitationMailer.java`.
  - Đính kèm file: `AttachmentFacade` (`backend/src/main/java/vn/hrmpig/document/AttachmentFacade.java`) đã có kiểm tra định dạng theo byte, quét virus ClamAV (fail-closed) và lưu Garage S3.
  - Văn bản định dạng & chống XSS: `HtmlSanitizer.clean(...)` (`backend/src/main/java/vn/hrmpig/shared/text/HtmlSanitizer.java`) + `RichTextInput` / `RichTextDisplay`.
  - Extension `btree_gist` đã cài từ `V202612091100__shared_baseline.sql` (dùng được cho exclusion constraint chống chồng ngày uỷ quyền).
  - Hộp "Chờ tôi duyệt": `RequestQueryIntegrationTest.java` (dòng 115–121) kiểm tra nhân viên không có `REQUESTS:APPROVE` (và không được uỷ quyền) gọi `GET /api/v1/companies/{companyId}/requests/pending-approval` nhận `403`.
  - Tránh đụng phiên song song (`HRM-TASK-025`, `HRM-TASK-042`, `HRM-TASK-044`): migration gần nhất trên `develop` là `V202612161010`, các nhánh song song dùng `V202612161100` (`TASK-042`) và `V202612161200`/`1210` (`TASK-025`), các `*IntegrationTest` chiếm dải `AtomicLong SEQ` tới `985_000_000_000L` → `TASK-030` dùng migration `V202612161400__...`, `V202612161410__...` và dải `SEQ` riêng (`990_000_000_000L`, `992_000_000_000L`).


## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — Tạo/thu hồi uỷ quyền: tài khoản có `REQUESTS:APPROVE` + hồ sơ nhân viên đang làm của công ty; xem uỷ quyền của mình (tạo đi / nhận về). Hộp chờ duyệt: mở cho tài khoản có `REQUESTS:APPROVE` hoặc đang nhận uỷ quyền / có bước đang chờ giao cho mình (giữ nguyên 403 cho nhân viên thường không có cả hai theo `RequestQueryIntegrationTest`). Đăng/xem danh sách quản lý & tỉ lệ đã đọc thông báo nội bộ: `ANNOUNCEMENTS:CREATE` trong công ty (nếu chọn đơn vị phải nằm trong `CallerAccess.reaches`). Xem chuông/đánh dấu đã đọc/xem chi tiết thông báo nhận được: mọi tài khoản đã đăng nhập trong công ty, chỉ thấy thông báo có `recipient_account_id = caller.accountId()` (AC3). Sửa N giờ nhắc duyệt: `ROLE_SYSTEM_ADMIN` (qua `CompaniesPage`) hoặc `REQUEST_TYPES:UPDATE` (qua endpoint cài đặt đơn từ của công ty).
- [x] Data & validation — Uỷ quyền: `delegateEmployeeId` (nhân viên đang làm, có tài khoản, cùng công ty, khác người uỷ quyền), `fromDate <= toDate`, `toDate >= hôm nay (Asia/Ho_Chi_Minh)`, không chồng ngày với uỷ quyền `ACTIVE` khác của cùng người uỷ quyền, không uỷ quyền chuỗi 2 chiều. N giờ nhắc duyệt: số nguyên `1..168` (`org_company.approval_reminder_hours`, mặc định `24`). Thông báo nội bộ: `title` bắt buộc (1–200 ký tự), `content` bắt buộc (HTML qua `HtmlSanitizer.clean`, ≤ 5000 ký tự), `targetType` ∈ `{COMPANY, UNIT}`, `targetUnitId` bắt buộc khi `UNIT` và phải thuộc công ty, tối đa 5 đính kèm ≤ 20 MB/file.
- [x] Edge cases — (1) Uỷ quyền tạo xong cho khoảng ngày tương lai rồi đơn gửi trước ngày đó nhưng tới bước 2 đúng ngày trong khoảng → áp uỷ quyền tại thời điểm bước mở (`submitFor` cho bước 1 và `approveBy` khi mở bước kế); đơn đã mở bước từ trước khi tạo uỷ quyền không đổi ngược (FR-21). (2) Nếu người được uỷ quyền Y chính là người gửi đơn → không để Y tự duyệt (giữ nguyên người gốc hoặc leo cấp theo BR-10). (3) Bước `COMPANY_HR` không áp uỷ quyền cá nhân. (4) Race tạo uỷ quyền chuỗi đồng thời (X→Y và Y→Z) hoặc chồng ngày → khoá công ty (`organization.lockCompany`) + GiST exclusion constraint. (5) Đơn vừa được duyệt trong lúc scheduler nhắc quá hạn đang chạy → khoá `PESSIMISTIC_WRITE` trên `Request` và kiểm lại `status.open()` + `step.state == PENDING` + `remindedAt == null` trước khi đánh dấu và phát sự kiện (AC16.2). (6) SMTP tạm lỗi giữa chừng hoặc sập hoàn toàn → `ntf_notification` đã commit ở giao dịch chính nên hiển thị ngay trong ứng dụng; email chạy ở `@ApplicationModuleListener` tách riêng, theo dõi `email_sent_at` từng bản ghi để retry chỉ gửi phần chưa gửi, ném exception ra ngoài cho `OutboxRetryConfig` tự gửi lại (AC2). (7) HR đăng thông báo tới đơn vị chưa có nhân viên có tài khoản → lưu thông báo với `recipientCount = 0`, không lỗi.
- [x] Errors — RFC 9457 `ProblemDetail` + mã lỗi rõ ràng, cập nhật cả map lỗi frontend + test đủ mã: `400 VALIDATION_FAILED`, `401 UNAUTHENTICATED`, `403 FORBIDDEN`, `404 NOT_FOUND`, `409 WORKFLOW_DELEGATION_OVERLAP`, `422 WORKFLOW_DELEGATION_CHAIN`, `422 WORKFLOW_DELEGATION_SELF`, `422 WORKFLOW_DELEGATION_INVALID_DELEGATE`, `422 WORKFLOW_DELEGATION_PAST_DATE`, `409 WORKFLOW_DELEGATION_ALREADY_REVOKED`, `422 NTF_INVALID_TARGET_UNIT`, `422 NTF_TOO_MANY_ATTACHMENTS`, và mã lỗi file từ `DocumentErrorCode` (`DOC_EMPTY_FILE`, `DOC_FILE_TOO_LARGE`, `DOC_UNSUPPORTED_TYPE`, `DOC_VIRUS_DETECTED`, `DOC_VIRUS_SCAN_UNAVAILABLE`).
- [x] Numbers — Danh sách phân trang mặc định 20, tối đa 100 (`PageResponse.MAX_SIZE`). Chuông thông báo tải top 20 mới nhất + bộ đếm chưa đọc (`unreadCount`), invalidate khi thao tác. Job nhắc quá hạn chạy mỗi 15 phút (`app.workflow.reminder-cron`, `Asia/Ho_Chi_Minh`). Outbox retry giữ cấu hình hiện tại (`OutboxRetryConfig`: mỗi 5 phút, tối đa 24 lần ≈ 2 giờ + retry khi khởi động lại). NFR-01 p95 < 1s.
- [x] State — `wf_delegation.status`: `ACTIVE → REVOKED` (một chiều; hết hạn tự nhiên theo `to_date < today` chỉ hiển thị trạng thái dẫn xuất trên UI). `wf_request_step`: thêm `opened_at` (ghi khi bước chuyển `PENDING`), `reminded_at` (ghi 1 lần khi quá N giờ). `ntf_notification`: `read_at` (`null → timestamp`, idempotent khi đánh dấu lại) và `email_sent_at` (`null → timestamp`, idempotent khi retry SMTP).
- [x] Integrations — Nội bộ module (Spring Modulith DAG): `workflow` → `organization` (`approvalReminderHours`, `lockCompany`), `employee` (`profile`, `profileByAccount`), `identity`; `workflow` phát `RequestSubmitted`, `RequestDecided`, `RequestStepOverdue` (chỉ mang id, ADR-0005). `notification` → nghe 3 sự kiện của `workflow` + sự kiện nội bộ `NotificationEmailRequested`, đọc thông tin qua `WorkflowFacade`, `EmployeeFacade`, `OrganizationFacade`, `IdentityFacade`, lưu đính kèm qua `AttachmentFacade` (`document`), gửi email qua `JavaMailSender` (Mailpit ở dev / SMTP ở prod). Không có module nào phụ thuộc `notification`.
- [x] Scope — Gồm US-15 (uỷ quyền duyệt + chống chuỗi), US-16 (nhắc đơn quá N giờ qua email + in-app + cấu hình N), US-17 (đăng/xem/đọc thông báo nội bộ kèm đính kèm & tỉ lệ đã đọc, chuông thông báo trên header cho cả sự kiện đơn từ & thông báo nội bộ, retry email tự động). Không gồm: WebSocket/SSE realtime push (dùng TanStack Query refetch/poll), tuỳ chỉnh bật/tắt kênh thông báo theo từng người dùng, xoá/sửa thông báo đã đăng, nghe các sự kiện M2 chưa làm (lịch/công văn/lương), hay đổi cơ chế gửi mail có sẵn của `advance`/`contract`/`document`.

CONFIRMED (Tùng Nguyễn, 2026-12-16): Người nhận uỷ quyền chỉ cần là nhân viên đang làm, có tài khoản trong cùng công ty (không bắt buộc có sẵn quyền REQUESTS:APPROVE); hộp "Chờ tôi duyệt" mở cho người có REQUESTS:APPROVE hoặc đang nhận uỷ quyền / có đơn giao cho mình.
CONFIRMED (Tùng Nguyễn, 2026-12-16): Mỗi bước chờ quá N giờ gửi nhắc 1 lần duy nhất (ghi reminded_at) theo giờ liên tục kể từ lúc bước mở (opened_at); giữ nguyên cột org_company.approval_reminder_hours (1–168 giờ, mặc định 24) để tương thích OpenAPI và dữ liệu công ty hiện có.
CONFIRMED (Tùng Nguyễn, 2026-12-16): Thông báo nội bộ gửi theo đơn vị (UNIT) sẽ gửi tới nhân viên đang làm có tài khoản thuộc đơn vị đó và các đơn vị con (qua unitSubtree), tính theo đơn vị chính.
CONFIRMED (Tùng Nguyễn, 2026-12-16): Thông báo nội bộ cho phép đính kèm tối đa 5 file, mỗi file ≤ 20 MB (PDF, ảnh JPG/PNG/WEBP/GIF, Office DOC/DOCX/XLS/XLSX/PPT/PPTX, TXT/CSV), lưu qua AttachmentFacade (ClamAV + Garage S3).
CONFIRMED (Tùng Nguyễn, 2026-12-16): Bổ sung endpoint + ô chỉnh approvalReminderHours (1–168 giờ) trong trang Cấu hình loại đơn (quyền REQUEST_TYPES:UPDATE) để HR công ty tự cấu hình N theo wireframe US-16 mà không cần quyền ROLE_SYSTEM_ADMIN.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Người nhận uỷ quyền có bắt buộc có sẵn quyền `REQUESTS:APPROVE` không? | CONFIRMED: chỉ cần nhân viên đang làm có tài khoản cùng công ty; mở hộp "Chờ tôi duyệt" cho người có `REQUESTS:APPROVE` hoặc đang nhận uỷ quyền / có đơn giao cho mình. | Tùng Nguyễn / 2026-12-16 |
| 2 | Cách tính mốc nhắc quá N giờ và số lần nhắc? | CONFIRMED: 1 lần duy nhất sau N giờ liên tục kể từ `opened_at`, giữ `org_company.approval_reminder_hours` (1–168, mặc định 24). | Tùng Nguyễn / 2026-12-16 |
| 3 | Thông báo nội bộ gửi theo đơn vị (UNIT) có bao gồm đơn vị con không? | CONFIRMED: có, theo `unitSubtree` của đơn vị chính. | Tùng Nguyễn / 2026-12-16 |
| 4 | Giới hạn file đính kèm thông báo nội bộ? | CONFIRMED: tối đa 5 file, ≤ 20 MB/file qua `AttachmentFacade`. | Tùng Nguyễn / 2026-12-16 |
| 5 | HR công ty tự chỉnh N giờ ở đâu ngoài trang Công ty của System Admin? | CONFIRMED: bổ sung endpoint + ô chỉnh trong trang Cấu hình loại đơn (`REQUEST_TYPES:UPDATE`). | Tùng Nguyễn / 2026-12-16 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC15.1 — Given tôi uỷ quyền cho Y từ 10/03 đến 14/03 When ngày 11/03 một đơn tới lượt tôi Then đơn giao cho Y và Y nhận thông báo
- [x] AC15.2 — Given Y đang nhận uỷ quyền từ tôi When Y uỷ quyền tiếp cho Z Then hệ thống từ chối uỷ quyền chuỗi (negative)
- [x] AC16.1 — Given công ty đặt N = 8 giờ When một đơn chờ ở bước của tôi quá 8 giờ Then tôi nhận nhắc qua email và trong ứng dụng
- [x] AC16.2 — Given đơn đã được duyệt trước mốc 8 giờ When tới mốc 8 giờ Then không có nhắc nào được gửi (negative)
- [x] AC1 — Given tôi chọn người nhận là phòng Kinh doanh When tôi đăng thông báo Then mọi nhân viên phòng Kinh doanh thấy thông báo trong ứng dụng và nhận email
- [x] AC2 — Given máy chủ email tạm lỗi When tôi đăng thông báo Then thông báo trong ứng dụng vẫn hiển thị và email được gửi lại tự động (negative)
- [x] AC3 — Given tôi là nhân viên phòng Kế toán When phòng Kinh doanh nhận thông báo Then tôi không thấy thông báo đó (negative)

## Out of scope
- Đẩy realtime qua WebSocket hoặc Server-Sent Events (dùng TanStack Query refetch/invalidate và polling nhẹ cho chuông thông báo).
- Cấu hình bật/tắt từng kênh thông báo (email / in-app) theo từng cá nhân người dùng.
- Chỉnh sửa hoặc thu hồi/xoá thông báo nội bộ đã đăng.
- Thông báo cho các module M2 chưa triển khai (lịch, phòng họp, công văn, bảng lương, checklist nghỉ việc) hay thay đổi cơ chế gửi mail sẵn có của `advance`, `employee` (hợp đồng), `document`.

## 3. Solution
### Approach
1. **Tầng dữ liệu (2 migration mới, không trùng nhánh song song):**
   - `V202612161400__workflow_delegation_and_reminder.sql`: tạo bảng `wf_delegation` (RLS `app_company_visible`, check `to_date >= from_date`, `delegator_account_id <> delegate_account_id`, GiST exclusion constraint chống chồng ngày khi `status = 'ACTIVE'`, index theo `(company_id, delegator_account_id, status)` và `(company_id, delegate_account_id, status)`); thêm `opened_at timestamptz`, `reminded_at timestamptz` vào `wf_request_step` (backfill `opened_at` cho các bước `PENDING` hiện có); thêm `delegated_from_account_id uuid`, `delegated_from_name varchar(200)` vào `wf_request_approver`.
   - `V202612161410__notification_module.sql`: tạo `ntf_announcement`, `ntf_announcement_attachment`, `ntf_notification` (có `read_at`, `email_sent_at`, `announcement_id` FK `on delete cascade`, index `(company_id, recipient_account_id, created_at desc)`, partial index chưa đọc `(company_id, recipient_account_id) where read_at is null`, index `(announcement_id, read_at)`); bật RLS `app_company_visible` trên cả 3 bảng.
2. **Mở rộng facade tối thiểu (`organization`, `identity`, `workflow`):**
   - `OrganizationFacade`: thêm `Optional<Integer> approvalReminderHours(UUID companyId)`, `Map<UUID, Integer> approvalReminderHoursByCompany()`, `int updateApprovalReminderHours(UUID companyId, int hours)`.
   - `IdentityFacade`: thêm `Map<UUID, String> emailsByAccountIds(Collection<UUID> accountIds)` để tránh N+1 khi gửi email nhiều người nhận.
   - `WorkflowFacade`: thêm `Optional<NotificationRequestInfo> notificationRequestInfo(UUID requestId)` trả `typeName`, `submitterName`, `status`, `currentStep`, `rejectionReason` cho `notification` soạn nội dung mà không đọc bảng `wf_*`.
3. **Module `workflow` (US-15 & US-16):**
   - `DelegationService` & `DelegationController`: `GET /api/v1/companies/{companyId}/delegations`, `POST /api/v1/companies/{companyId}/delegations`, `POST /api/v1/delegations/{id}/revoke`; `GET/PUT /api/v1/companies/{companyId}/workflow-settings` (đọc/cập nhật `approvalReminderHours`). Dùng `organization.lockCompany(companyId)` trước khi kiểm tra chồng ngày và chống uỷ quyền chuỗi 2 chiều (`X→Y` và `Y→Z`).
   - Áp dụng uỷ quyền động khi bước **mở**: tạo `DelegationResolver` (áp cho bước không phải `COMPANY_HR`, kiểm ngày theo `Clock` tại `Asia/Ho_Chi_Minh`, kiểm delegate còn làm việc, có tài khoản và khác người gửi) gọi trong `RequestService.submitFor` (bước đầu) và `RequestDecisionService.approveBy` (bước kế tiếp khi chuyển bước). Lưu `delegated_from_account_id`/`delegated_from_name` lên `wf_request_approver` để UI hiển thị rõ nguồn uỷ quyền. Mở `RequestQueries.pendingApproval` cho cả người đang nhận uỷ quyền hoặc có bước được giao.
   - Nhắc đơn quá hạn: ghi `opened_at = now` khi bước chuyển `PENDING`. Tạo `ApprovalReminderScheduler` (`@Scheduled` 15 phút, dùng `TenantContext.wholeGroup` + `TransactionTemplate` `PROPAGATION_REQUIRES_NEW`), khoá `Request` bằng `PESSIMISTIC_WRITE`, kiểm lại `status.open()` + `step.state == PENDING` + `reminded_at == null`, đánh dấu `reminded_at = now` và phát sự kiện outbox `RequestStepOverdue(requestId, companyId, stepPosition, approverAccountIds, hoursWaiting)`.
4. **Module `notification` mới (`vn.hrmpig.notification`, US-17 & BR-19):**
   - `package-info.java` khai báo `@ApplicationModule(allowedDependencies = {"shared", "organization", "identity", "employee", "workflow", "document"})`.
   - `NotificationService` & `NotificationController`: `GET /api/v1/companies/{companyId}/notifications` (lọc `unreadOnly`, phân trang), `GET /api/v1/companies/{companyId}/notifications/unread-count`, `POST /api/v1/notifications/{id}/read`, `POST /api/v1/companies/{companyId}/notifications/read-all`.
   - `AnnouncementService` & `AnnouncementController`: `POST /api/v1/companies/{companyId}/announcements/attachments` (qua `AttachmentFacade`, giới hạn 20 MB), `POST /api/v1/companies/{companyId}/announcements` (HTML qua `HtmlSanitizer.clean`, giải danh sách người nhận qua `unitSubtree` + `activeEmployees`, tối đa 5 đính kèm), `GET /api/v1/companies/{companyId}/announcements` (HR thấy danh sách quản lý kèm `readCount`/`recipientCount`; nhân viên chỉ thấy thông báo gửi cho mình), `GET /api/v1/announcements/{id}` (tự động hoặc qua action đánh dấu đã đọc, chặn 403/404 nếu không phải người nhận hoặc HR), `GET /api/v1/announcements/{id}/attachments/{attachmentId}` (kiểm quyền người nhận/HR trước khi trả file).
   - **Outbox 2 pha (AC2):** Khi HR đăng thông báo (hoặc `WorkflowNotificationListener` nhận `RequestSubmitted`, `RequestDecided`, `RequestStepOverdue`), giao dịch chính lưu ngay `ntf_notification` (in-app hiện tức thì) và phát `NotificationEmailRequested(companyId, notificationIds)`. `NotificationEmailListener` (`@ApplicationModuleListener`) nạp các bản ghi có `email_sent_at == null`, gửi từng email qua `JavaMailSender` (kèm link `app.identity.public-url` + `/requests/{id}` hoặc `/announcements/{id}`), ghi `email_sent_at` cho từng bản ghi đã gửi thành công và **ném lại exception** nếu SMTP lỗi để `OutboxRetryConfig` tự gửi lại phần chưa gửi mà không gửi trùng.
5. **OpenAPI & Frontend (`features/workflow` & `features/notification`):**
   - Cập nhật `docs/api/openapi.yaml` (expand-only) và chạy `kit-run apigen` sinh `frontend/src/shared/api/schema.d.ts`.
   - Cập nhật `shared/paths.ts`, `app/router.tsx`, `app/navigation.ts`, `shared/i18n/{vi.ts,en.ts}`: thêm `/delegations`, `/announcements`, `/announcements/:id`, `/notifications` (khớp segment OpenAPI nên qua `paths.test.ts`).
   - Thêm `<NotificationBell />` vào `AppLayout` actions trong `router.tsx` (chuông + badge chưa đọc + popover danh sách + đánh dấu đã đọc); tạo `DelegationsPage` (+ nút nhanh ở `PendingApprovalsPage` & nhãn nguồn uỷ quyền ở `RequestDetailPage`); thêm thẻ cấu hình N giờ trên `RequestTypesPage`; tạo `NotificationsPage`, `AnnouncementsPage` (tỉ lệ đã đọc cho HR, soạn rich text, chọn Công ty/Đơn vị, đính kèm) và `AnnouncementDetailPage`. Đủ 4 trạng thái UI, `busyId` chống double-click, map đủ mã lỗi backend.

### Alternatives considered
- **Lưu trạng thái đọc ở bảng `ntf_read` tách riêng vs cột `read_at` trên `ntf_notification`:** Chọn `read_at` + `email_sent_at` ngay trên `ntf_notification` (kèm FK `announcement_id` và index `(announcement_id, read_at)`) vì mỗi người nhận đã có 1 dòng `ntf_notification` cho hộp chuông — tránh join 2 bảng mỗi lần mở chuông và theo dõi được `email_sent_at` từng người khi retry SMTP.
- **Redis Streams `jobs:email` (ghi chú sớm trong `SOLUTION.md`) vs Spring Modulith Outbox `event_publication` + `OutboxRetryConfig`:** Chọn Spring Modulith Outbox đã dùng ổn định ở `InvitationMailer`/`LoginAlertMailer` để bảo đảm nguyên tử DB + event trong cùng transaction PostgreSQL và dùng sẵn cơ chế retry.
- **Áp uỷ quyền cố định lúc gửi đơn cho mọi bước vs áp uỷ quyền tại thời điểm mỗi bước mở:** Chọn áp tại thời điểm bước mở (`submitFor` cho bước 1 + `approveBy` cho bước kế) để đúng AC15.1 với cả đơn nhiều bước gửi trước ngày nghỉ.
- **Nuốt lỗi SMTP trong listener (`AdvanceMailer`) vs ném lỗi để Outbox retry (`InvitationMailer`):** Chọn tách 2 pha (lưu in-app trước, listener email ném lỗi khi SMTP hỏng) vì AC2 bắt buộc vừa hiện in-app vừa tự thử lại email.

### Touches
- Migrations: `backend/src/main/resources/db/migration/V202612161400__workflow_delegation_and_reminder.sql`, `backend/src/main/resources/db/migration/V202612161410__notification_module.sql`.
- Backend: `organization` (`OrganizationFacade`, `OrganizationFacadeImpl`, `CompanyRepository`), `identity` (`IdentityFacade`, `IdentityFacadeImpl`), `workflow` (`Delegation*`, `WorkflowSettingsController`, `Request`, `RequestStep`, `RequestApprover`, `RequestService`, `RequestDecisionService`, `RequestQueries`, `RequestRouteFreezer`, `ApprovalReminderScheduler`, `RequestStepOverdue`, `WorkflowFacade`), `notification` (module mới: `package-info.java`, `NotificationFacade`, `internal/{entity,repository,service,controller,dto}`).
- API & Frontend: `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, `frontend/src/shared/paths.ts`, `frontend/src/app/{router.tsx,navigation.ts}`, `frontend/src/shared/i18n/{vi.ts,en.ts}`, `frontend/src/features/workflow/*`, `frontend/src/features/notification/*` (mới).
- Living docs (§7): `docs/modules/workflow.md`, `docs/modules/notification.md` (mới), `docs/modules/organization.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`.

### Risks
- **Xung đột merge với nhánh song song (`TASK-025`, `TASK-042`, `TASK-044`):** dùng migration `V202612161400`/`1410`, dải `AtomicLong SEQ` `990_000_000_000L` / `992_000_000_000L`, `employeeCodePrefix` riêng; trước khi merge sẽ kéo `develop`, chạy `kit-run apigen` và `kit-run testcov`.
- **Phá vỡ `ModularityTest` / `depcruise`:** `notification` chỉ gọi public facade/event của module đứng trước theo `.agent/rules/project/modules.md`; frontend chỉ import qua `index.ts`.
- **Hồi quy test cũ (`RequestQueryIntegrationTest`, `DevSeedIntegrationTest`):** giữ nguyên 403 trên `pending-approval` khi không có `REQUESTS:APPROVE` và không có uỷ quyền/đơn giao; không đổi hành vi khi không có uỷ quyền.
- **Gửi trùng email khi retry hoặc khi cron nhắc chạy lặp:** theo dõi `email_sent_at` từng dòng `ntf_notification` và `reminded_at` dưới `PESSIMISTIC_WRITE`.
- **Rò rỉ thông báo/đính kèm nội bộ sang phòng khác (AC3) hoặc công ty khác (RLS):** kiểm chặt `recipient_account_id` / `ANNOUNCEMENTS:CREATE` ở service + RLS PostgreSQL + test chéo đơn vị & chéo công ty.

### Slices
1. **Slice 1 — Hợp đồng OpenAPI + Migration DB + Facade mở rộng:** cập nhật `docs/api/openapi.yaml` (`kit-run api`, `kit-run apigen`), tạo 2 migration `V202612161400`/`1410`, mở rộng `OrganizationFacade` / `IdentityFacade` / `WorkflowFacade`, dựng khung `vn.hrmpig.notification` (`ModularityTest` xanh).
2. **Slice 2 — Backend Uỷ quyền duyệt (US-15, AC15.1–AC15.2):** `wf_delegation`, `DelegationService`, `DelegationController`, `DelegationResolver` tích hợp vào `RequestService`, `RequestDecisionService`, `RequestQueries`, `RoutePreviewService` + unit/integration tests (chống chuỗi, đồng thời, RLS).
3. **Slice 3 — Backend Nhắc đơn quá hạn & Cài đặt N giờ (US-16, AC16.1–AC16.2):** `opened_at`/`reminded_at`, `ApprovalReminderScheduler` (`TransactionTemplate` + `PESSIMISTIC_WRITE`), `RequestStepOverdue`, `WorkflowSettingsController` + unit/integration tests (`scheduledRun()`, không nhắc đơn đã duyệt trước mốc N).
4. **Slice 4 — Backend Module `notification` (in-app + Outbox Email Retry + Workflow listeners):** `ntf_notification`, `NotificationService`, `NotificationController`, `WorkflowNotificationListener`, `NotificationEmailListener` (idempotent + retry khi `JavaMailSender` lỗi — AC2) + integration tests.
5. **Slice 5 — Backend Thông báo nội bộ & Đính kèm (US-17, AC1–AC3):** `ntf_announcement`, `ntf_announcement_attachment`, `AnnouncementService` (HTML sanitize, `unitSubtree`, `AttachmentFacade`, tỉ lệ đã đọc), `AnnouncementController` + integration tests (phòng Kinh doanh, phòng Kế toán 403, SMTP lỗi vẫn hiện in-app & retry thành công, RLS).
6. **Slice 6 — Frontend Uỷ quyền duyệt & Cấu hình N giờ:** `DelegationsPage`, modal tạo/thu hồi uỷ quyền, nhãn nguồn uỷ quyền trên `PendingApprovalsPage` & `RequestDetailPage`, cấu hình N giờ trên `RequestTypesPage`, map lỗi + Vitest component tests.
7. **Slice 7 — Frontend Chuông thông báo & Thông báo nội bộ + Docs sống:** `NotificationBell` trên header `AppLayout`, `NotificationsPage`, `AnnouncementsPage` (tỉ lệ đã đọc HR, soạn rich text, chọn Công ty/Đơn vị, đính kèm), `AnnouncementDetailPage`, Vitest tests + cập nhật `docs/modules/*`, `data-model.md`, `RTM.md`, chạy `kit-run testcov`.

## 4. Test plan
Chi tiết bộ ca kiểm thử (TC-01 … TC-25) xem tại `docs/qa/TASK-030.md`. Toàn bộ test viết theo chu trình đỏ → xanh cho từng lát cắt trước khi viết code sản phẩm.

## 5. Implementation steps
1. Slice 1 — Hợp đồng OpenAPI + Migration DB + Facade mở rộng (`kit-run api`, `kit-run apigen`, `ModularityTest`) + checkpoint.
2. Slice 2 — Backend Uỷ quyền duyệt (`wf_delegation`, `DelegationService`, `DelegationResolver`, tests AC15.1–AC15.2) + checkpoint.
3. Slice 3 — Backend Nhắc đơn quá hạn & Cài đặt N giờ (`ApprovalReminderScheduler`, `WorkflowSettingsController`, tests AC16.1–AC16.2) + checkpoint.
4. Slice 4 — Backend Module `notification` (in-app + Outbox Email Retry + Workflow listeners, tests AC2) + checkpoint.
5. Slice 5 — Backend Thông báo nội bộ & Đính kèm (`AnnouncementService`, `AnnouncementController`, tests AC1–AC3) + checkpoint.
6. Slice 6 — Frontend Uỷ quyền duyệt & Cấu hình N giờ (`DelegationsPage`, `RequestTypesPage`, Vitest) + checkpoint.
7. Slice 7 — Frontend Chuông thông báo & Thông báo nội bộ (`NotificationBell`, `NotificationsPage`, `AnnouncementsPage`, `AnnouncementDetailPage`, Vitest) + Docs sống + `kit-run testcov` + checkpoint.

## 7. Result
Đã hoàn thành trọn vẹn US-15 (uỷ quyền duyệt + chống chuỗi 2 chiều), US-16 (nhắc đơn chờ duyệt quá N giờ + cấu hình N giờ theo công ty), US-17 & BR-19 (module `notification`, chuông thông báo, thông báo nội bộ kèm tệp đính kèm & outbox retry email). Ghi chú phạm vi: khi vượt ngưỡng cảnh báo `kit-task size`, Tùng Nguyễn (2026-12-16) đã xác nhận giữ nguyên đầy đủ US-15, US-16, US-17 trong cùng PR `TASK-030` (bao gồm 811 dòng sinh tự động trong `frontend/src/shared/api/schema.d.ts`).

- **Thay đổi chính:**
  - DB & Facade: 2 migration (`V202612161400__workflow_delegation_and_reminder.sql`, `V202612161410__notification_module.sql`); mở rộng `OrganizationFacade` (`approvalReminderHours*`), `IdentityFacade` (`emailsByAccountIds`), `WorkflowFacade` (`notificationRequestInfo`), `AttachmentFacade` (`metadata`); thêm `TenantSessions.apply` cho các `@ApplicationModuleListener`.
  - Backend (`workflow` + `notification`): CRUD/thu hồi uỷ quyền, chống chuỗi & GiST chồng ngày, áp uỷ quyền khi mở bước (`DelegationResolver`), nhắc đơn quá hạn (`ApprovalReminderScheduler` + `SKIP LOCKED` + `PESSIMISTIC_WRITE`), module `notification` (`NotificationService`, `WorkflowNotificationListener`, `NotificationEmailListener` gửi 1 email/sự kiện & retry outbox, `AnnouncementService` kiểm phạm vi đơn vị & `HtmlSanitizer`).
  - Frontend: `DelegationsPage`, nhãn người uỷ quyền ở `PendingApprovalsPage` & `RequestDetailPage`, cấu hình N giờ ở `RequestTypesPage`, `NotificationBell` ở header, `NotificationsPage`, `AnnouncementsPage`, `AnnouncementDetailPage`, map đầy đủ mã lỗi + i18n `vi`/`en`; giới hạn `maxWorkers: 2` trong `frontend/vite.config.ts` và sửa race ở `attendance-punch.test.tsx`.
- **Kiểm chứng:**
  - `.agent/scripts/kit-run testcov`: pass (backend `mvn -B verify -Dcoverage.min=0.70` đạt 269 integration tests 0 lỗi/0 thất bại + JaCoCo đạt ngưỡng; frontend 44/44 test files, 231/231 tests pass + `c8` ≥ 70%).
  - `.agent/scripts/kit-run format`, `lint`, `typecheck`, `arch` (284 modules, 1725 dependencies, 0 vi phạm), `kit-ci api` (Spectral + `apigen` 0 lỗi), `kit-run docs` (101/101 diagram OK).
  - Rà soát code độc lập (subagent `research`): đã khắc phục 1 BLOCKER, 5 MAJOR và 3 MINOR (1 MINOR giữ nguyên có chủ đích để nhân viên thường không thấy link 403 trên sidebar) + sửa deadlock HikariPool trong async listener (`TenantSessions.apply`).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/notification.md`, `docs/modules/workflow.md`, `docs/modules/organization.md`, `docs/modules/README.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | `n/a — dùng lại Session auth, RLS app_company_visible, HtmlSanitizer và ClamAV/S3 AttachmentFacade sẵn có` |
| Glossary (`docs/GLOSSARY.md`) | `n/a — không phát sinh thuật ngữ miền mới ngoài danh sách đã có` |
| Architecture / module boundaries | `n/a — tuân thủ ranh giới DAG đã khai báo sẵn trong modules.md và xác thực qua ModularityTest / depcruise` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | `n/a — tái sử dụng cơ chế Spring Modulith Outbox (ADR-0005), RLS (ADR-0003) và Document AttachmentFacade hiện hữu` |

## Risks / rollback notes

## Progress log
- 2026-12-16 16:24 — finished, PR to develop
- 2026-12-16 16:18 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — synced TASK-042 & TASK-025 from develop, deduplicated IT fixtures, full apigen/dup/testcov/build verified [code 72e417978b35]
- 2026-12-16 15:28 — finished, PR to develop
- 2026-12-16 15:21 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — synced origin/develop (TASK-080, TASK-068, TASK-044) and stabilized CI Vitest maxWorkers/asyncUtilTimeout [code fad689759660]
- 2026-12-16 15:05 — finished, PR to develop
- 2026-12-16 14:59 — checkpoint cp-9: Record code review in TASK-030
- 2026-12-16 14:58 — Review: BLOCKER 1 fixed · MAJOR 5 fixed · MINOR 3 fixed (1 intentional: sidebar authority) — by independent research reviewer + HikariPool listener fix verified [code 778088d03994]
- 2026-12-16 14:56 — checkpoint cp-8: Fix module listener HikariPool deadlock, stabilize frontend tests, update QA and task docs
- 2026-12-16 13:50 — checkpoint cp-7: Slice 7: frontend notification bell, announcements and living docs
- 2026-12-16 13:21 — checkpoint cp-6: Slice 6: frontend approval delegations and reminder settings
- 2026-12-16 13:08 — checkpoint cp-5: Slice 5: internal announcements with attachments and read tracking (US-17)
- 2026-12-16 12:55 — checkpoint cp-4: Slice 4: notification module, workflow listeners and outbox email retry
- 2026-12-16 12:48 — checkpoint cp-3: Slice 3: overdue approval reminders and workflow settings (US-16)
- 2026-12-16 12:41 — checkpoint cp-2: Slice 2: workflow approval delegation (US-15)
- 2026-12-16 12:26 — checkpoint cp-1: Slice 1: OpenAPI, migrations, facades, notification skeleton
- 2026-12-16 12:10 — Plan approved by Tùng Nguyễn
- 2026-12-16 12:05 — started in worktree ../HRM-TASK-030 on feature/TASK-030-uy-quyen-duyet-va-nhac-don-qua-han-dang (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
