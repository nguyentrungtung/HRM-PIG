---
title: Module notification — thông báo, email outbox và thông báo nội bộ
category: reference
status: draft
owner: backend
updated: 2026-12-17
---
# Module notification — thông báo, email outbox và thông báo nội bộ

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Chuông thông báo trong ứng dụng, theo dõi trạng thái gửi email độc lập qua outbox Spring Modulith, và phát hành thông báo nội bộ theo công ty hoặc cây đơn vị kèm tệp đính kèm quét virus (US-15, US-16, US-17, BR-19 — TASK-030). Chưa làm: đẩy realtime WebSocket/SSE, cấu hình bật/tắt kênh thông báo theo từng cá nhân, sửa/xoá thông báo nội bộ đã phát hành.

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/notification/` (`NotificationFacade` + `internal/{controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/notification/` — `NotificationBell` (trên header), `/notifications`, `/announcements`, `/announcements/:id` |
| Migration | `V202612161410__notification_module.sql` (`ntf_announcement`, `ntf_announcement_attachment`, `ntf_notification`) |
| Test | `NotificationDevSeedTest`, `NotificationIntegrationTest`, `AnnouncementIntegrationTest`, `DevSeedIntegrationTest`, `notification.test.tsx`; ca kiểm thử [TASK-030](../qa/TASK-030.md), [TASK-082](../qa/TASK-082.md) |

## Dữ liệu
Bảng `ntf_announcement` (thông báo nội bộ), `ntf_announcement_attachment` (tệp đính kèm `announcement_id + attachment_id`), `ntf_notification` (thông báo cá nhân, `kind`, `read_at`, `email_sent_at`). Chi tiết: [data-model](../architecture/data-model.md). Cả ba bảng đều bật RLS theo `app_company_visible(group_id, company_id)`.

| Ràng buộc | Cách làm | Lỗi trả về |
|---|---|---|
| Nội dung HTML thông báo nội bộ lọc XSS bằng `HtmlSanitizer.clean` | `AnnouncementService.publish` | 422 `NTF_EMPTY_CONTENT` nếu rỗng sau lọc |
| Phạm vi `COMPANY` không truyền `targetUnitId`; `UNIT` lấy đơn vị thuộc cùng công ty và cây con (`unitSubtree`) | `AnnouncementTargetResolver` | 422 `NTF_INVALID_TARGET_UNIT` |
| Chỉ gửi thông báo cho nhân viên đang làm có tài khoản (bỏ qua nhân viên đã nghỉ hoặc `leavingOn < today`) | `AnnouncementTargetResolver` | — |
| Tối đa 5 tệp đính kèm / thông báo, mỗi tệp ≤ 20 MB (PDF, ảnh, Office DOC/XLS/PPT, TXT/CSV), quét ClamAV qua `AttachmentFacade` | `AnnouncementAttachments` | 422 `NTF_TOO_MANY_ATTACHMENTS`, 422 `NTF_ATTACHMENT_NOT_FOUND`, 400 `DOC_UNSUPPORTED_TYPE` |
| Khi SMTP lỗi, thông báo trong ứng dụng vẫn lưu & hiển thị ngay; `NotificationEmailListener` chạy `@ApplicationModuleListener` đánh dấu `email_sent_at` từng người nhận (`REQUIRES_NEW`) và để outbox Spring Modulith thử lại chỉ người chưa gửi | `NotificationService` + `NotificationEmailListener` | — |
| Ai không phải người nhận và không có `ANNOUNCEMENTS:CREATE` bị chặn xem chi tiết & tải tệp | `AnnouncementQueryService.loadAuthorized` | 403 `COMMON_FORBIDDEN` |

## API
Hợp đồng: tag `notification` trong [openapi.yaml](../api/openapi.yaml).

| Endpoint | Quyền |
|---|---|
| `GET /api/v1/companies/{companyId}/notifications`, `…/unread-count`, `…/read-all`, `POST /api/v1/notifications/{id}/read` | Người dùng đã đăng nhập trong công ty (chỉ đọc/đánh dấu đã đọc thông báo của chính mình) |
| `GET /api/v1/companies/{companyId}/announcements` | `ANNOUNCEMENTS:CREATE` thấy toàn bộ công ty kèm `readCount`; người thường chỉ thấy thông báo gửi cho mình |
| `POST /api/v1/companies/{companyId}/announcements`, `…/announcements/attachments` | `ANNOUNCEMENTS:CREATE` |
| `GET /api/v1/announcements/{id}`, `…/attachments/{attachmentId}` | Người nhận (tự động đánh dấu `readAt` khi mở) hoặc có `ANNOUNCEMENTS:CREATE` (`403` nếu không thuộc phạm vi) |

## Liên quan module khác
- workflow: nghe `RequestSubmitted`, `RequestDecided`, `RequestStepOverdue` qua `WorkflowNotificationListener`; đọc thông tin đơn bằng `WorkflowFacade.notificationRequestInfo`.
- calendar: nghe `EventReminderDue` qua `CalendarNotificationListener`, tạo thông báo `NotificationKind.EVENT_REMINDER` và gửi email qua outbox (`TASK-069`, [calendar](calendar.md)).
- organization: `companyVisible`, `unitCompanyId`, `unitNames`, `unitSubtree`.
- employee: `activeEmployees`, `profileByAccount`.
- identity: `emailsByAccountIds`.
- document: `AttachmentFacade` (lưu, đọc, quét virus fail-closed).

## Dữ liệu mẫu dev (`NotificationDevSeed`, TASK-082)
- `NotificationDevSeed` (`@DevSeedOnly`, `order = 90`, cuối chuỗi `DevSeedStep`) tạo cho mỗi công ty demo (`PIG`, `FEED`) 2 `ntf_announcement` đã lọc qua `HtmlSanitizer.clean`:
  1. Thông báo toàn công ty (`COMPANY`, tác giả `hr`, `publishedAt = now - 2d`) gửi tới toàn bộ tài khoản đang làm hợp lệ (4 người; đánh dấu đã đọc `now - 1d` cho `hr` và `quanly`, để `admin` và `nhanvien` chưa đọc).
  2. Thông báo đơn vị (`UNIT`, nhắm `managedUnit`, tác giả `quanly`, `publishedAt = now - 1d`) gửi tới các tài khoản đang làm thuộc `organization.unitSubtree(managedUnit)` (3 người `hr`, `quanly`, `nhanvien`, loại `admin` ở đơn vị cha; đánh dấu đã đọc `publishedAt` cho `quanly`).
- Lưu trực tiếp `Announcement` và `Notification` (`kind = ANNOUNCEMENT`, `emailSentAt = publishedAt`) nên không phát sự kiện outbox email lúc dựng dev và không phụ thuộc S3/ClamAV. Idempotent theo công ty và bỏ qua an toàn khi thiếu tài khoản demo (`APP_SEED_PASSWORD` rỗng).
