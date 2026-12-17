---
title: Module correspondence — sổ công văn, công văn đến và công văn đi
category: reference
status: active
owner: backend
updated: 2026-12-16
---
# Module correspondence — sổ công văn, công văn đến và công văn đi

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Quản lý tập trung sổ công văn đến/đi theo năm, quy trình công văn đến (đăng ký cấp số tự động, chuyển xử lý kèm hạn và thông báo, hoàn thành lượt xử lý, quét nhắc quá hạn hằng ngày theo `Asia/Ho_Chi_Minh`) và quy trình công văn đi (soạn dự thảo, trình ký qua `workflow` `OUTGOING_LETTER`, cấp số tuần tự không trùng/không nhảy số bằng khoá bi quan `SELECT ... FOR UPDATE` trên `cor_register` sau khi duyệt xong, từ chối quay về `DRAFT` giữ nguyên lịch sử và trình ký lại trên cùng bản ghi, phát hành kèm bản scan đã ký). Chưa làm: ký số / đóng dấu điện tử trên file PDF.

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/correspondence/` (`CorrespondenceFacade`, `LetterDirection`, `LetterStatus`, `CorrespondenceAssigned`, `CorrespondenceOverdue`, `internal/{controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/correspondence/` (`/correspondence/registers`, `/correspondence/incoming`, `/correspondence/incoming/:id`, `/correspondence/outgoing`, `/correspondence/outgoing/:id`) |
| Migration | `V202612162000__iam_add_correspondence_permission.sql`, `V202612162010__workflow_add_outgoing_letter_template.sql`, `V202612162020__correspondence_module.sql` |
| Tests | `CorrespondenceRulesTest`, `CorrespondenceIncomingIntegrationTest`, `CorrespondenceOutgoingIntegrationTest`, `ModularityTest`, `errors.test.ts`, `incoming.test.tsx`, `outgoing.test.tsx`; ca kiểm thử [TASK-071](../qa/TASK-071.md) |

## Dữ liệu
- `cor_register`: sổ công văn theo `(company_id, direction, year)` (`INCOMING | OUTGOING`), bộ đếm `current_number >= 0`, `code`, cờ `is_default`, `@Version`, ràng buộc duy nhất tên sổ theo năm/hướng và tối đa 1 sổ mặc định đang hoạt động.
- `cor_letter`: công văn đến (`NEW -> IN_PROGRESS -> COMPLETED`) và công văn đi (`DRAFT -> PENDING_APPROVAL -> NUMBERED -> PUBLISHED`, hoặc quay về `DRAFT` khi bị từ chối/rút trình ký, hoặc `CANCELLED`), `formatted_number` = `<number>/<year>` (hoặc `<number>/<year>/<code>` nếu sổ có mã), `workflow_request_id`, `last_rejection_reason`, `draft_attachment_id`, `scan_attachment_id`, `@Version`, ràng buộc kiểm tra trạng thái–số và index duy nhất `(register_id, year, number) where number is not null`.
- `cor_assignment`: các lượt chuyển xử lý công văn đến (`PENDING | COMPLETED`), `assignee_employee_id`, `assignee_account_id`, `due_date`, `result_note`, `reminded_at` chống nhắc trùng.
- Cả 3 bảng bật RLS `app_company_visible(group_id, company_id)`. Chi tiết cột: [data-model](../architecture/data-model.md).

## API & Quyền (`docs/api/openapi.yaml`)
- Sổ công văn: `GET /api/v1/companies/{companyId}/correspondence/registers` (`CORRESPONDENCE:VIEW`), `POST` (`CORRESPONDENCE:CREATE`), `PUT /api/v1/correspondence/registers/{id}` (`CORRESPONDENCE:UPDATE`).
- Công văn đến: `GET /api/v1/companies/{companyId}/correspondence/incoming` (`CORRESPONDENCE:VIEW`), `POST` (`CORRESPONDENCE:CREATE` — cấp số đến tuần tự), `GET /api/v1/correspondence/incoming/{id}`, `PUT` (`CORRESPONDENCE:UPDATE` khi chưa `COMPLETED`, bất biến `(register_id, year, number)`), `POST .../assign` (`CORRESPONDENCE:UPDATE`, phát `CorrespondenceAssigned`), `POST .../assignments/{assignmentId}/complete` (người được giao hoặc `CORRESPONDENCE:UPDATE`).
- Công văn đi: `GET /api/v1/companies/{companyId}/correspondence/outgoing` (`CORRESPONDENCE:VIEW`), `POST` (`CORRESPONDENCE:CREATE` — tạo `DRAFT` chưa có số), `GET/PUT /api/v1/correspondence/outgoing/{id}` (sửa khi `DRAFT`), `POST .../submit` (kiểm có bước duyệt `OUTGOING_LETTER`, nếu chưa có trả `422 COR_APPROVAL_ROUTE_NOT_CONFIGURED`; gửi đơn qua `WorkflowFacade`), `POST .../cancel` (rút `PENDING_APPROVAL` về `DRAFT` hoặc huỷ `DRAFT` thành `CANCELLED`), `POST .../publish` (`CORRESPONDENCE:UPDATE` khi `NUMBERED`, bắt buộc `scanAttachmentId`).
- Tệp đính kèm: `POST /api/v1/companies/{companyId}/correspondence/attachments?kind=SCAN|DRAFT`, `GET /api/v1/correspondence/letters/{id}/attachments/{attachmentId}` (uỷ quyền qua `AttachmentFacade` của `document`, fail-closed ClamAV `503`).
- Phạm vi xem với `EMPLOYEE` (`DataScope.SELF`): chỉ xem/tìm công văn đi do chính tài khoản tạo hoặc công văn đến có lượt chuyển xử lý cho chính tài khoản đó.

## Tích hợp module & Scheduler
- `CorrespondenceWorkflowListener` lắng nghe `RequestDecided` từ `workflow`: khi `OUTGOING_LETTER` được `APPROVED`, nạp `TenantSessions.apply(entityManager, context)` trên giao dịch hiện tại (không mở `REQUIRES_NEW` lồng nhau), khoá `cor_letter` rồi `cor_register` (`SELECT ... FOR UPDATE`), tăng `current_number += 1`, gán `number` + `formatted_number` và chuyển `NUMBERED`; khi `REJECTED` giữ `current_number` nguyên vẹn, lưu `last_rejection_reason` và đưa về `DRAFT`; khi `CANCELLED`/`REVOKED` đưa về `DRAFT`.
- `CorrespondenceOverdueScheduler` chạy theo `app.correspondence.overdue-cron` (`0 0 8 * * *` `Asia/Ho_Chi_Minh`) với `@SchedulerLock` + `TransactionTemplate(REQUIRES_NEW)` + `findForUpdateSkipLockedById`, quét `cor_assignment` có `status = PENDING`, `due_date < today`, `reminded_at is null`, đặt `reminded_at` và phát `CorrespondenceOverdue`.
- `notification` (`CorrespondenceNotificationListener`) lắng nghe `CorrespondenceAssigned` (`NotificationKind.CORRESPONDENCE_ASSIGNED`) và `CorrespondenceOverdue` (`NotificationKind.CORRESPONDENCE_REMINDER`), lưu thông báo kèm deep link `/correspondence/incoming/{letterId}` và gửi email bất đồng bộ.
- `CorrespondenceDevSeed` (`@DevSeedOnly`, `order = 70`) khởi tạo sổ đến/đi và công văn mẫu cho công ty seed; mọi test tích hợp phải lọc phạm vi correspondence, không đếm toàn bảng.

## Điểm dễ sai
- Không sửa `number`, `year`, `register_id` sau khi công văn đã được cấp số; công văn `COMPLETED` / `PUBLISHED` phải trả `409 COR_INVALID_STATE` khi cập nhật.
- Không mở `TransactionTemplate(REQUIRES_NEW)` bên trong `@ApplicationModuleListener` (`HikariPool` size 5 sẽ deadlock); dùng `TenantSessions.apply(entityManager, context)` trên giao dịch listener hiện có.
- Kiểm tra `file.getSize()` trước `file.getBytes()` trong upload controller để tránh đọc tệp quá 20 MB vào heap.

## Nguồn
US-42, US-43, UC-25, UC-26, FR-52, FR-53, BR-34, BR-35, BR-10 (`docs/ba/`) · TASK-071.
