---
task: TASK-090
title: Sửa 2 lỗi flake CI phòng họp: deadlock GiST cal_booking (40P01) và race Mockito reset(mail)
change: 
updated: 2026-12-17
---
# Test cases — TASK-090 Sửa 2 lỗi flake CI phòng họp: deadlock GiST cal_booking (40P01) và race Mockito reset(mail)
<!-- 
Written BEFORE writing code (TDD Red-to-Green, kit-testcases).
Tiêu chuẩn Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix):
- TC-01: Happy Path (Positive functional execution)
- TC-02: Boundary & Limits (BVA: min, max, empty, null, unicode)
- TC-03: Negative & Validation (Missing fields, invalid format, conflict 409)
- TC-04: Security & Access Control (Auth 401/403, IDOR/BOLA, token expiry)
- TC-05: State Transition & Business Rules (Invalid state transition, business rule violations)
- TC-06: Resilience & Concurrency (Idempotency, duplicate requests, timeouts)

Mỗi AC phải có ít nhất 1 dòng; mỗi dòng phải trỏ tới file test thật ("path/to/file::test_name") hoặc ghi "manual" kèm lý do.
-->

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — Tạo lịch đặt phòng đồng thời trùng giờ cùng phòng không deadlock `40P01` | concurrency | integration | 1 phòng họp `Họp 1` đang hoạt động, 2 tài khoản nhân viên đồng thời đặt cùng phòng qua 5 vòng khung giờ giao nhau (`08:00–09:00` vs `08:30–09:30`, …, `16:00–17:00` vs `16:30–17:30`) | Đồng bộ 2 luồng bằng `CountDownLatch` (`ready` + `go`) gọi `POST /api/v1/companies/{id}/room-bookings` song song | Mỗi vòng đúng 1 request trả `201` và 1 request trả `409` với `code = CAL_BOOKING_CONFLICT` và `suggestions` không rỗng; 0 lỗi `500` | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::concurrentOverlapOnlyOneWins` | pass |
| TC-02 | AC2 — Cập nhật đồng thời dời vào khung giờ giao nhau cùng phòng không deadlock `40P01` | concurrency | integration | 2 lịch đặt phòng hiện có ở `Họp 1` (`09:00–10:00` và `11:00–12:00`) | Đồng bộ 2 luồng gọi `PUT /api/v1/room-bookings/{id}` dời vào `14:00–15:00` và `14:30–15:30` cùng phòng | Đúng 1 request trả `200`, 1 request trả `409 CAL_BOOKING_CONFLICT` có `suggestions`; 0 lỗi `500` | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::concurrentMoveToSameSlotOnlyOneWins` | pass |
| TC-03 | AC2 — Cập nhật đồng thời tráo phòng chéo nhau (`R1 ↔ R2`) không deadlock AB/BA | concurrency | integration | 2 phòng `Họp 1`, `Họp 2`; lịch A ở `Họp 1`, lịch B ở `Họp 2` | Đồng bộ 2 luồng gọi `PUT /api/v1/room-bookings/{id}` chuyển A → `Họp 2` và B → `Họp 1` vào khung giờ trống `14:00–15:00` (3 vòng liên tiếp) | Cả 2 request đều trả `200` trong mọi vòng, không deadlock `40P01` | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::concurrentCrossRoomSwapDoesNotDeadlock` | pass |
| TC-04 | AC3 — Không xảy ra `UnfinishedStubbingException` khi `NotificationEmailListener` gửi mail bất đồng bộ song song với `@BeforeEach` | resilience | integration | Các test đặt phòng có duyệt phát sự kiện `NotificationEmailRequested` bất đồng bộ | Chạy toàn bộ `RoomBookingApprovalIntegrationTest`, `MeetingRoomIntegrationTest`, `RoomBookingIntegrationTest` và đủ 11 file `*IntegrationTest`/`*TestBase` đã gỡ `reset(mail)`/`doNothing().when(mail)` trong `@BeforeEach` | 100% test pass qua nhiều lượt chạy liên tiếp, không có `UnfinishedStubbingException` | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingApprovalIntegrationTest.java::pendingHoldsSlotAndNotifiesApprover` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Giữ nguyên các kiểm tra khung giờ 15 phút, quá khứ, > 90 ngày và khung giờ nối tiếp nhau (`rejectsNonQuarterSlot`, `rejectsSlotInThePast`, `rejectsMoreThanNinetyDaysAhead`, `rejectsOverlapWithSuggestion`).
- [x] **Validation (Negative):** Giữ nguyên kiểm tra phòng không tồn tại (`404 ROOM_NOT_FOUND`), phòng ngưng sử dụng (`ROOM_INACTIVE`), trùng khung giờ (`409 CAL_BOOKING_CONFLICT`).
- [x] **Security & Authorization:** Giữ nguyên kiểm tra cách ly công ty (RLS trên `cal_room` khi gọi `lockById`) và quyền chỉ người đặt mới sửa được (`otherStaffCannotChangeOrCancelBooking`, `otherCompanyCannotReadBooking`).
- [x] **State & Business Rules:** Khoá hàng `cal_room` bảo đảm nếu phòng bị vô hiệu hoá đồng thời, giao dịch đặt phòng đợi đọc trạng thái mới nhất; giữ nguyên vòng đời `PENDING`/`CONFIRMED`/`REJECTED`/`CANCELLED`.
- [x] **Concurrency & Idempotency:** Kiểm tra song song `create` trùng giờ (5 vòng), `update` trùng giờ cùng phòng, `update` tráo phòng chéo `R1 ↔ R2` (3 vòng) và kiểm tra race async `NotificationEmailListener` với `@BeforeEach`.
- [x] **External Failures:** Giữ nguyên cơ chế retry email qua outbox khi SMTP lỗi (`CalendarReminderIntegrationTest`) và lớp phòng thủ DB `ex_cal_booking_room_overlap` (`23P01`).

## Run
`cd backend && mvn -B test-compile failsafe:integration-test failsafe:verify -Dit.test='RoomBookingIntegrationTest,RoomBookingApprovalIntegrationTest,MeetingRoomIntegrationTest'`
`.agent/scripts/kit-run testcov`

## Execution
- Date: 2026-12-17 — TDD Red tái hiện race trước khi sửa (`concurrentOverlapOnlyOneWins`, `concurrentMoveToSameSlotOnlyOneWins` fail do cả 2 luồng vượt qua `ensureFree` và chạm ràng buộc GiST `flushGuarded` trả `suggestions=[]`). Sau khi khoá `cal_room` (`PESSIMISTIC_WRITE`) và gỡ `reset(mail)`/`doNothing().when(mail)` trong `@BeforeEach` ở 11 file IT: 29/29 test (`RoomBookingIntegrationTest`, `RoomBookingApprovalIntegrationTest`, `MeetingRoomIntegrationTest`) pass + stress 3 lượt liên tiếp (33/33) pass + full `.agent/scripts/kit-run testcov` pass (275/275 BE unit + 390/390 BE IT + JaCoCo ≥ 70% + 67/67 FE test files / 403/403 tests + c8 ≥ 70%), 0 deadlock `40P01`, 0 `UnfinishedStubbingException`.
