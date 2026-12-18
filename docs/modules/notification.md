---
title: Module notification — thông báo, email outbox và thông báo nội bộ
category: reference
status: draft
owner: backend
updated: 2026-12-18
---
# Module notification — thông báo, email outbox và thông báo nội bộ

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Chuông thông báo realtime trong ứng dụng qua Server-Sent Events (`ADR-0024`, `TASK-088`), theo dõi trạng thái gửi email độc lập qua outbox Spring Modulith, và phát hành thông báo nội bộ theo công ty hoặc cây đơn vị kèm tệp đính kèm quét virus (`US-15`, `US-16`, `US-17`, `BR-19` — `TASK-030`). Chưa làm: cấu hình bật/tắt kênh thông báo theo từng cá nhân, sửa/xoá thông báo nội bộ đã phát hành.

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/notification/` (`NotificationFacade` + `internal/{controller,service,repository,entity,dto}`, gồm `NotificationSseService`, `NotificationSseRegistry`, `NotificationSseConnection`) |
| Frontend | `frontend/src/features/notification/` — `NotificationBell` (trên header, kết nối `useNotificationStream` SSE + fallback polling 60s), `/notifications`, `/announcements`, `/announcements/:id` |
| Migration | `V202612161410__notification_module.sql` (`ntf_announcement`, `ntf_announcement_attachment`, `ntf_notification`) |
| Test | `NotificationDevSeedTest`, `NotificationIntegrationTest`, `NotificationSseIntegrationTest`, `NotificationSseRegistryTest`, `NotificationSseServiceTest`, `AnnouncementIntegrationTest`, `DevSeedIntegrationTest`, `notification.test.tsx`; ca kiểm thử [TASK-030](../qa/TASK-030.md), [TASK-082](../qa/TASK-082.md), [TASK-088](../qa/TASK-088.md) |

## Dữ liệu
Bảng `ntf_announcement` (thông báo nội bộ), `ntf_announcement_attachment` (tệp đính kèm `announcement_id + attachment_id`), `ntf_notification` (thông báo cá nhân, `kind`, `read_at`, `email_sent_at`). Chi tiết: [data-model](../architecture/data-model.md). Cả ba bảng đều bật RLS theo `app_company_visible(group_id, company_id)`.

| Ràng buộc | Cách làm | Lỗi trả về |
|---|---|---|
| Nội dung HTML thông báo nội bộ lọc XSS bằng `HtmlSanitizer.clean` | `AnnouncementService.publish` | 422 `NTF_EMPTY_CONTENT` nếu rỗng sau lọc |
| Phạm vi `COMPANY` không truyền `targetUnitId`; `UNIT` lấy đơn vị thuộc cùng công ty và cây con (`unitSubtree`) | `AnnouncementTargetResolver` | 422 `NTF_INVALID_TARGET_UNIT` |
| Chỉ gửi thông báo cho nhân viên đang làm có tài khoản (bỏ qua nhân viên đã nghỉ hoặc `leavingOn < today`) | `AnnouncementTargetResolver` | — |
| Tối đa 5 tệp đính kèm / thông báo, mỗi tệp ≤ 20 MB (PDF, ảnh, Office DOC/XLS/PPT, TXT/CSV), quét ClamAV qua `AttachmentFacade` (I/O ClamAV/S3 chạy ngoài DB TX; `AnnouncementQueryService.downloadAttachment` kiểm quyền + lazy `attachments` trong read-only TX ngắn trước khi đọc S3, `TASK-093`) | `AnnouncementAttachments`, `AnnouncementService`, `AnnouncementQueryService` | 422 `NTF_TOO_MANY_ATTACHMENTS`, 422 `NTF_ATTACHMENT_NOT_FOUND`, 400 `DOC_UNSUPPORTED_TYPE` |
| Khi SMTP lỗi, thông báo trong ứng dụng vẫn lưu & hiển thị ngay; `NotificationService.createAndQueueEmails` gom lô `NotificationEmailRequested` theo chunk 100 ID (`TASK-076`, tránh ngập outbox/cạn `HikariPool(5)` khi chốt 5.000 phiếu lương); `NotificationEmailListener` chạy `@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)` (SMTP ngoài DB TX, `TASK-093`), tải lô và đánh dấu `email_sent_at` từng email bằng `TransactionTemplate` ngắn kèm `TenantSessions.apply` để outbox Spring Modulith chỉ thử lại người chưa gửi | `NotificationService` + `NotificationEmailListener` | — |
| Ai không phải người nhận và không có `ANNOUNCEMENTS:CREATE` bị chặn xem chi tiết & tải tệp | `AnnouncementQueryService.loadAuthorized` | 403 `COMMON_FORBIDDEN` |

## API
Hợp đồng: tag `notification` trong [openapi.yaml](../api/openapi.yaml).

| Endpoint | Quyền |
|---|---|
| `GET /api/v1/companies/{companyId}/notifications`, `…/unread-count`, `…/stream`, `…/read-all`, `POST /api/v1/notifications/{id}/read` | Người dùng đã đăng nhập trong công ty (chỉ đọc/nhận luồng SSE/đánh dấu đã đọc thông báo của chính mình; vượt công ty trả `404`) |
| `GET /api/v1/companies/{companyId}/announcements` | `ANNOUNCEMENTS:CREATE` thấy toàn bộ công ty kèm `readCount`; người thường chỉ thấy thông báo gửi cho mình |
| `POST /api/v1/companies/{companyId}/announcements`, `…/announcements/attachments` | `ANNOUNCEMENTS:CREATE` |
| `GET /api/v1/announcements/{id}`, `…/attachments/{attachmentId}` | Người nhận (tự động đánh dấu `readAt` khi mở) hoặc có `ANNOUNCEMENTS:CREATE` (`403` nếu không thuộc phạm vi) |

## Liên quan module khác
- workflow: nghe `RequestSubmitted`, `RequestDecided`, `RequestStepOverdue` qua `WorkflowNotificationListener`; đọc thông tin đơn bằng `WorkflowFacade.notificationRequestInfo`.
- calendar: nghe `EventReminderDue` qua `CalendarNotificationListener`, tạo thông báo `NotificationKind.EVENT_REMINDER` và gửi email qua outbox (`TASK-069`, [calendar](calendar.md)).
- payroll: nghe `PayrollRunClosed` qua `PayrollNotificationListener` (`TASK-076`), đọc danh sách tài khoản nhận qua `PayrollFacade.payslipRecipientAccountIds`, tạo thông báo `NotificationKind.PAYSLIP_PUBLISHED` trỏ `/my-payslips?month=YYYY-MM` và xếp hàng email chỉ báo có phiếu lương, tuyệt đối không chứa số tiền (`BR-30`, `AC10`).
- organization: `companyVisible`, `unitCompanyId`, `unitNames`, `unitSubtree`.
- employee: `activeEmployees`, `profileByAccount`.
- identity: `emailsByAccountIds`.
- document: `AttachmentFacade` (lưu, đọc, quét virus fail-closed).

## Đẩy realtime SSE & Redis Pub/Sub (ADR-0024, TASK-088)
- `NotificationService` (`createAndQueueEmails`, `markRead`, `markAllRead`, `markAnnouncementRead`) gọi `NotificationSseService.publishAfterCommit(...)`, đăng ký `TransactionSynchronization.afterCommit()` để đẩy `NotificationStreamSignal` sang kênh Redis Pub/Sub `hrm:pubsub:notifications` (qua `shared/redis/RedisPubSub`) mà không ghi vào bảng outbox `event_publication`.
- Thông điệp trên Redis và sự kiện SSE (`NotificationStreamEvent`) **không chứa PII** (`reason`, `kind`, `notificationId`, `occurredAt`); trình duyệt nhận sự kiện và đồng bộ lại qua REST (`unread-count` + danh sách đang mở, giãn ngẫu nhiên `0–500ms` cho `ANNOUNCEMENT`).
- Giới hạn & ổn định proxy (`app.notification.sse.*`): xoay vòng emitter sau `4m` (< `300s` Nginx và `360s` Traefik `writeTimeout`), heartbeat cục bộ mỗi `25s`, tối đa `5` kết nối/tài khoản (FIFO đóng cũ nhất) và trần `2000` (`503 NTF_STREAM_CAPACITY_EXCEEDED`), header `X-Accel-Buffering: no`, `Cache-Control: no-cache, no-transform` cùng location riêng trong `frontend/nginx.conf`.
- Đóng kết nối tức thì khi `SessionDestroyedEvent` nổ (đăng xuất, hết hạn phiên, thu hồi phiên, hoặc khoá tài khoản `AccountService.lock`) và khi ứng dụng nhận `ContextClosedEvent` / `@PreDestroy` (không giữ Tomcat graceful shutdown).
- Frontend `useNotificationStream` tắt polling `60s` khi SSE đang kết nối, tự fallback về polling `60s` + backoff `2s → 30s` khi đứt kết nối, thăm dò `unread-count` để xử lý `401` → `/login` không lặp vô hạn, và resync ngay khi nhận `connected`. Không hiển thị toast mặc định.

## Dữ liệu mẫu dev (`NotificationDevSeed`, TASK-082)
- `NotificationDevSeed` (`@DevSeedOnly`, `order = 90`, cuối chuỗi `DevSeedStep`) tạo cho mỗi công ty demo (`PIG`, `FEED`) 2 `ntf_announcement` đã lọc qua `HtmlSanitizer.clean`:
  1. Thông báo toàn công ty (`COMPANY`, tác giả `hr`, `publishedAt = now - 2d`) gửi tới toàn bộ tài khoản đang làm hợp lệ (4 người; đánh dấu đã đọc `now - 1d` cho `hr` và `quanly`, để `admin` và `nhanvien` chưa đọc).
  2. Thông báo đơn vị (`UNIT`, nhắm `managedUnit`, tác giả `quanly`, `publishedAt = now - 1d`) gửi tới các tài khoản đang làm thuộc `organization.unitSubtree(managedUnit)` (3 người `hr`, `quanly`, `nhanvien`, loại `admin` ở đơn vị cha; đánh dấu đã đọc `publishedAt` cho `quanly`).
- Lưu trực tiếp `Announcement` và `Notification` (`kind = ANNOUNCEMENT`, `emailSentAt = publishedAt`) nên không phát sự kiện outbox email lúc dựng dev và không phụ thuộc S3/ClamAV. Idempotent theo công ty và bỏ qua an toàn khi thiếu tài khoản demo (`APP_SEED_PASSWORD` rỗng).
