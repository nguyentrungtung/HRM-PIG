---
title: Module calendar — lịch công ty, cá nhân và sự kiện tự động
category: reference
status: active
owner: backend
updated: 2026-12-16
---
# Module calendar — lịch công ty, cá nhân và sự kiện tự động

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Lịch hợp nhất theo công ty gồm sự kiện công ty (`COMPANY`), sự kiện cá nhân (`PERSONAL`), lặp lại (`NONE|DAILY|WEEKLY|MONTHLY|YEARLY`), nhắc sự kiện qua thông báo trong ứng dụng + email qua outbox Spring Modulith + ShedLock trên Redis, và 5 nguồn sự kiện tự động (`LEAVE`, `HOLIDAY`, `BIRTHDAY`, `CONTRACT_EXPIRY`, `DOCUMENT_EXPIRY` — US-44, US-45, UC-27, BR-36, TASK-069). Chưa làm: ngoại lệ một buổi đơn lẻ trong chuỗi lặp (`recurrence exception`), xuất/nhúng ICS bên ngoài.

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/calendar/` (`CalendarFacade`, `EventReminderDue`, `internal/{controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/calendar/` (`/calendar`) |
| Migration | `V202612161600__calendar_module.sql`, `V202612161610__iam_add_calendar_permission.sql`, `V202612161620__notification_add_event_reminder_kind.sql` |
| Tests | `RecurrenceExpanderTest`, `BirthdayMatcherTest`, `CalendarRepositoryIntegrationTest`, `CalendarEventIntegrationTest`, `CalendarFeedIntegrationTest`, `CalendarReminderIntegrationTest`, `calendar.test.tsx`, `e2e/calendar.spec.ts`; ca kiểm thử [TASK-069](../qa/TASK-069.md) |

## Dữ liệu
- `cal_event`: sự kiện theo công ty (`scope`: `COMPANY|PERSONAL`, `owner_account_id`, `audience_type`: `COMPANY|TARGETED|SELF`, `recurrence_rule`, `recurrence_until`, `remind_minutes_before`, `last_reminded_occurrence_at`, `@Version`) + RLS `app_company_visible`.
- `cal_attendee`: đối tượng mời khi `audience_type = TARGETED` (`target_type`: `UNIT|EMPLOYEE`, `target_id`), RLS qua `cal_event` cha.
- Chi tiết cột: [data-model](../architecture/data-model.md).

## API & Quyền (`docs/api/openapi.yaml`)
- `GET /api/v1/companies/{companyId}/calendar/events?from=&to=&layers=`: mọi tài khoản hợp lệ trong công ty (hoặc `CALENDAR:VIEW`), tự lọc theo `scope` / `DataScope` / `unitSubtree`:
  - `COMPANY_EVENT`: mời cả công ty hoặc người dùng thuộc cây đơn vị / danh sách nhân viên được mời (`TARGETED`).
  - `PERSONAL_EVENT`: **chỉ** `owner_account_id == caller` mới thấy và sửa/xoá được (`CAL_EVENT_NOT_FOUND` / `COMMON_FORBIDDEN` với người khác kể cả HR/ADMIN).
  - `LEAVE`: đơn nghỉ phép đã duyệt của chính mình hoặc nhân viên mà `caller.reaches(companyId, unitId, accountId)` là đúng (BR-36).
  - `HOLIDAY`: ngày lễ công ty cho mọi nhân viên trong công ty.
  - `BIRTHDAY`: sinh nhật nhân viên đang làm việc (chỉ trả ngày–tháng / năm mục tiêu, **không** lộ năm sinh / `date_of_birth`).
  - `CONTRACT_EXPIRY`, `DOCUMENT_EXPIRY`: chỉ tài khoản có `EMPLOYEES:UPDATE` (hợp đồng) hoặc `DOCUMENTS:UPDATE` (giấy tờ) mới thấy.
- `POST /api/v1/companies/{companyId}/calendar/events`, `GET/PUT/DELETE /api/v1/calendar/events/{id}`: tạo/sửa/xoá sự kiện `COMPANY` yêu cầu `CALENDAR:CREATE/UPDATE/DELETE`; sự kiện `PERSONAL` chỉ chính chủ sở hữu được thao tác; khoá lạc quan qua `version`.

## Nhắc sự kiện & Liên quan module khác
- `CalendarReminderScheduler` chạy mỗi phút theo `app.calendar.reminder-cron` (bảo vệ bằng `@SchedulerLock` trên Redis qua `SchedulerLockConfig`), tính các lần xuất hiện đến hạn nhắc `[start - remindMinutesBefore, start]` chưa gửi và cập nhật `last_reminded_occurrence_at` rồi phát `EventReminderDue`.
- `notification` (`CalendarNotificationListener`) lắng nghe `EventReminderDue`, lưu thông báo `NotificationKind.EVENT_REMINDER` và đẩy email qua outbox Spring Modulith.
- Phụ thuộc module (`.agent/rules/project/modules.md`): `shared`, `organization`, `identity`, `employee`, `workflow`, `attendance`, `document`.
- `CalendarDevSeed` (`@DevSeedOnly`) tạo sự kiện công ty lặp hằng tuần và sự kiện cá nhân mẫu cho môi trường dev.

## Điểm dễ sai
- Mọi tính toán ngày/tháng, ranh giới 29/02 (`BirthdayMatcher`) và chuỗi lặp `MONTHLY`/`YEARLY` cuối tháng (`RecurrenceExpander`) chạy theo múi giờ `Asia/Ho_Chi_Minh`.
- Với sự kiện `PERSONAL`, không dùng `CallerAccess.reaches(...)` vì HR/Admin có `DataScope.COMPANY` vẫn không được xem lịch cá nhân của nhân viên khác.
- Truyền `Boolean allDay` dạng boxed trên DTO Jackson 3 để tránh lỗi `400` khi thiếu trường hoặc `null`.

## Nguồn
US-44, US-45, UC-27, FR-54, FR-55, BR-36 (`docs/ba/`) · TASK-069.
