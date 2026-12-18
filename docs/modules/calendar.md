---
title: Module calendar — lịch, phòng họp và đặt phòng
category: reference
status: active
owner: backend
updated: 2026-12-17
---
# Module calendar — lịch, phòng họp và đặt phòng

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Lịch hợp nhất theo công ty gồm sự kiện công ty (`COMPANY`), sự kiện cá nhân (`PERSONAL`), lặp lại (`NONE|DAILY|WEEKLY|MONTHLY|YEARLY`), nhắc sự kiện qua thông báo trong ứng dụng + email qua outbox Spring Modulith + ShedLock trên Redis, và 5 nguồn sự kiện tự động (`LEAVE`, `HOLIDAY`, `BIRTHDAY`, `CONTRACT_EXPIRY`, `DOCUMENT_EXPIRY` — US-44, US-45, UC-27, BR-36, TASK-069). Phòng họp và đặt phòng có duyệt (US-40, US-41, UC-24, BR-33, TASK-070): danh mục phòng, lưới phòng theo ngày bước 15 phút, chống đặt trùng bằng exclusion constraint, gợi ý giờ trống, mời người tham dự (hiện trên lịch + nhắc khi đã xác nhận), phòng cần duyệt đi luồng loại đơn hệ thống `MEETING_ROOM_BOOKING`. Chưa làm: ngoại lệ một buổi đơn lẻ trong chuỗi lặp (`recurrence exception`), xuất/nhúng ICS bên ngoài.

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/calendar/` (`CalendarFacade`, `EventReminderDue`, `internal/{controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/calendar/` (`/calendar`: `CalendarPage`, `CalendarGrid`, `CalendarTimeGrid`, `OccurrenceButton`, `EventFormModal`, `EventDetailDrawer`, `LayerToggleBar`, `useCalendarDrag`, `calendarUtils` — dùng chung `useUnits` từ `organization`; `/meeting-rooms`: `MeetingRoomsPage`, `RoomScheduleGrid`, `RoomBookingModal`, `MyRoomBookings`, `MeetingRoomCatalog`) |
| Migration | `V202612161600__calendar_module.sql`, `V202612161610__iam_add_calendar_permission.sql`, `V202612161620__notification_add_event_reminder_kind.sql`, `V202612162300__calendar_meeting_rooms.sql`, `V202612162310__workflow_add_meeting_room_template.sql` |
| Tests | `RecurrenceExpanderTest`, `BirthdayMatcherTest`, `CalendarRepositoryIntegrationTest`, `CalendarEventIntegrationTest`, `CalendarFeedIntegrationTest`, `CalendarReminderIntegrationTest`, `calendarUtils.test.ts`, `calendar.test.tsx`, `e2e/calendar.spec.ts`; phòng họp: `BookingSlotRulesTest`, `FreeSlotFinderTest`, `MeetingRoomIntegrationTest`, `RoomBookingIntegrationTest`, `RoomBookingApprovalIntegrationTest`, `meetingRooms.test.tsx`, `e2e/meeting-rooms.spec.ts`; ca kiểm thử [TASK-069](../qa/TASK-069.md), [TASK-070](../qa/TASK-070.md), [TASK-086](../qa/TASK-086.md) |

## Dữ liệu
- `cal_event`: sự kiện theo công ty (`scope`: `COMPANY|PERSONAL`, `owner_account_id`, `audience_type`: `COMPANY|TARGETED|SELF`, `recurrence_rule`, `recurrence_until`, `remind_minutes_before`, `last_reminded_occurrence_at`, `@Version`) + RLS `app_company_visible`.
- `cal_attendee`: đối tượng mời khi `audience_type = TARGETED` (`target_type`: `UNIT|EMPLOYEE`, `target_id`), RLS qua `cal_event` cha.
- `cal_event.booking_id`: sự kiện là bản hiển thị của một lượt đặt phòng (lớp `MEETING`), chỉ sửa/xoá qua lượt đặt.
- `cal_room`: phòng họp theo công ty (tên duy nhất không phân biệt hoa thường, sức chứa, thiết bị, vị trí, `requires_approval`, `active`).
- `cal_booking`: lượt đặt (`PENDING` giữ chỗ khi chờ duyệt, `CONFIRMED`, `REJECTED` + `rejection_reason`, `CANCELLED`; `request_id` của luồng duyệt; `event_id` sự kiện lịch) + **exclusion constraint** `ex_cal_booking_room_overlap` trên `[start_at, end_at)` của lượt `PENDING|CONFIRMED` cùng phòng.
- `cal_booking_attendee`: nhân viên được mời.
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

### Giao diện lịch & tương tác trực tiếp (TASK-086)
- **Highlight ngày hôm nay:** Tính theo múi giờ `Asia/Ho_Chi_Minh` (`vnTodayKey`), nổi bật bằng `bg-primary-bg`, `ring-2 ring-inset ring-primary`, nhãn ngày `bg-primary text-on-primary`, huy hiệu `"Hôm nay"` và `aria-current="date"` trên cả 3 chế độ Tháng/Tuần/Ngày (kể cả kỳ lịch trống: lưới vẫn hiển thị cùng dòng trạng thái trống không chặn thao tác).
- **Lưới khung giờ Tuần/Ngày (`CalendarTimeGrid`):** Cả chế độ Tuần và Ngày đều có dải cả ngày / nhiều ngày và 24 hàng giờ (`00:00–23:00`, tự cuộn tới `07:00`). Click ô ngày (Tháng), ô khung giờ hoặc dải cả ngày (Tuần/Ngày) — hoặc nút bàn phím cùng cấp — mở `EventFormModal` điền sẵn ngày/giờ (`draftSlot`) mà không đổi `anchor`; click pill sự kiện mở ngăn chi tiết và click `+N sự kiện` chuyển sang chế độ Ngày mà không bật modal tạo mới.
- **Kéo-thả đổi lịch (HTML5 DnD):** Chỉ cho phép kéo `PERSONAL_EVENT` (chính chủ) và `COMPANY_EVENT` khi người dùng có quyền `CALENDAR:UPDATE` (ngăn chi tiết đồng thời tách nút Sửa theo `CALENDAR:UPDATE` và Xoá theo `CALENDAR:DELETE`). Các lớp chỉ đọc (`MEETING`, `LEAVE`, `HOLIDAY`, `BIRTHDAY`, `CONTRACT_EXPIRY`, `DOCUMENT_EXPIRY`) không kéo-thả được (`MEETING` hiển thị tooltip chỉ dẫn sửa tại `/meeting-rooms`). Thả cùng vị trí báo `notify.info`; thả sang vị trí mới luôn xác nhận qua `useConfirm({ tone: 'primary' })`, tải chi tiết mới nhất lấy `version` rồi gọi `PUT /calendar/events/{id}` (với sự kiện lặp sẽ cảnh báo và dời toàn bộ chuỗi gồm `startAt`, `endAt`, `recurrenceUntil`).

### Phòng họp & đặt phòng (TASK-070)
- `GET/POST /api/v1/companies/{companyId}/meeting-rooms` (xem: `CALENDAR:VIEW`; thêm: `CALENDAR:CREATE`), `PUT/DELETE /api/v1/meeting-rooms/{id}` (`CALENDAR:UPDATE/DELETE`; xoá phòng đã có lượt đặt = ngừng dùng).
- `GET /api/v1/companies/{companyId}/meeting-rooms/schedule?date=`: phòng đang dùng + lượt `PENDING|CONFIRMED` trong ngày (tiêu đề + tên người đặt hiện cho mọi người trong công ty).
- `POST /api/v1/companies/{companyId}/room-bookings`, `GET/PUT /api/v1/room-bookings/{id}`, `POST /api/v1/room-bookings/{id}/cancel`, `GET …/room-bookings/mine`. Người đặt phải có hồ sơ nhân viên trong công ty; sửa: chỉ người đặt; huỷ: người đặt hoặc `CALENDAR:DELETE`; xem: người đặt, người được mời, `CALENDAR:DELETE`.
- Quy tắc giờ (`BookingSlotRules`): bước 15 phút theo giờ VN, trong một ngày, chưa bắt đầu, ngày bắt đầu ≤ hôm nay + 90 → ngược lại `400 CAL_BOOKING_INVALID_SLOT`.
- Trùng giờ: trước kiểm trùng và `saveAndFlush`, `RoomBookingSlotGuard` (được `RoomBookingService` gọi) khoá hàng `cal_room` (`MeetingRoomRepository.lockById` `PESSIMISTIC_WRITE`, sắp xếp theo thứ tự `UUID` khi đổi phòng — `TASK-090`) để tránh deadlock GiST `40P01`; kiểm trước bằng truy vấn → `409 CAL_BOOKING_CONFLICT` kèm `suggestions` (≤ 3 khung trống cùng thời lượng trong 07:00–20:00, gần giờ yêu cầu nhất — `FreeSlotFinder`); exclusion constraint (`23P01`) giữ làm lớp phòng thủ DB → `409` không kèm gợi ý.
- Phòng thường → `CONFIRMED` ngay và `RoomBookingEventSync` tạo sự kiện `COMPANY`/`TARGETED` (người mời + người đặt, `location` = tên phòng, nhắc 15 phút). Phòng `requires_approval` → `PENDING`, `RoomBookingApprovalFlow` gọi `WorkflowFacade.submitSystemRequest(…, "MEETING_ROOM_BOOKING", {room, title, slot})`; `RoomBookingWorkflowListener` nghe `RequestDecided` và gọi `RoomBookingApprovalFlow.handleWorkflowDecision`: `APPROVED` → xác nhận + tạo sự kiện, `REJECTED` → giải phóng chỗ + lưu lý do, `CANCELLED/REVOKED` → huỷ. Các truy vấn đọc (`get`, `mine`, `schedule`) tách sang `RoomBookingQueryService` và `RoomBookingViewMapper` (`TASK-094`). Thông báo người duyệt / lý do từ chối do `notification` sẵn có.
- Đổi giờ/phòng của lượt ở phòng cần duyệt → huỷ yêu cầu đang mở (bằng tài khoản người đặt) và gửi duyệt lại; chuyển sang phòng thường → xác nhận luôn.

## Nhắc sự kiện & Liên quan module khác
- `CalendarReminderScheduler` chạy mỗi phút theo `app.calendar.reminder-cron` (bảo vệ bằng `@SchedulerLock` trên Redis qua `SchedulerLockConfig`), tính các lần xuất hiện đến hạn nhắc `[start - remindMinutesBefore, start]` chưa gửi và cập nhật `last_reminded_occurrence_at` rồi phát `EventReminderDue`.
- `notification` (`CalendarNotificationListener`) lắng nghe `EventReminderDue`, lưu thông báo `NotificationKind.EVENT_REMINDER` và đẩy email qua outbox Spring Modulith.
- Phụ thuộc module (`.agent/rules/project/modules.md`): `shared`, `organization`, `identity`, `employee`, `workflow`, `attendance`, `document`.
- `CalendarDevSeed` (`@DevSeedOnly`) tạo sự kiện công ty lặp hằng tuần và sự kiện cá nhân mẫu cho môi trường dev.

## Điểm dễ sai
- Mọi tính toán ngày/tháng, ranh giới 29/02 (`BirthdayMatcher`) và chuỗi lặp `MONTHLY`/`YEARLY` cuối tháng (`RecurrenceExpander`) chạy theo múi giờ `Asia/Ho_Chi_Minh`.
- Lỗi exclusion constraint làm hỏng transaction: không truy vấn tiếp sau `saveAndFlush` lỗi — gợi ý giờ trống được tính ở bước kiểm trước.
- Ràng buộc CHECK `wf_request_type.template_code` liệt kê cứng mọi mẫu: thêm mẫu mới phải giữ đủ các giá trị của nhánh khác (vd. `OUTGOING_LETTER`).
- Với sự kiện `PERSONAL`, không dùng `CallerAccess.reaches(...)` vì HR/Admin có `DataScope.COMPANY` vẫn không được xem lịch cá nhân của nhân viên khác.
- Cờ `editable` trên `CalendarOccurrenceResponse` / `CalendarEventDetailResponse` của backend phản ánh `CALENDAR:UPDATE || CALENDAR:DELETE`; phía frontend phải kiểm thêm `CALENDAR:UPDATE` cho `COMPANY_EVENT` trước khi cho phép kéo-thả hoặc mở form sửa.
- Truyền `Boolean allDay` dạng boxed trên DTO Jackson 3 để tránh lỗi `400` khi thiếu trường hoặc `null`.

## Nguồn
US-44, US-45, UC-27, FR-54, FR-55, BR-36 · US-40, US-41, UC-24, FR-50, FR-51, BR-33 (`docs/ba/`) · TASK-069, TASK-070, TASK-086, TASK-090, TASK-094.
