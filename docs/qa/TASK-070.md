---
task: TASK-070
title: Phòng họp và đặt phòng có duyệt
change: 
updated: 2026-12-16
---
# Test cases — TASK-070 Phòng họp và đặt phòng có duyệt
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
| TC-01 | AC1 — đặt phòng trống + mời A, B → xác nhận, A, B thấy sự kiện | positive | integration | Phòng "Họp 1" thường; NV A, B | POST room-bookings 09:00–10:00 mời A, B; GET calendar/events bằng A, B | 201 `CONFIRMED`; feed A, B có mục `MEETING` 09:00–10:00, location "Họp 1" | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::confirmsFreeSlotAndShowsOnAttendeeCalendars` | pass |
| TC-02 | AC2 — trùng 09:30–10:30 → 409 + gợi ý 10:00–11:00 | negative | integration + unit | "Họp 1" đã đặt 09:00–10:00 | POST 09:30–10:30 | 409 `CAL_BOOKING_CONFLICT`, `suggestions[0]` = 10:00–11:00 | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::rejectsOverlapWithSuggestion`, `backend/src/test/java/vn/hrmpig/calendar/internal/service/FreeSlotFinderTest.java` | pass |
| TC-03 | AC3 — 09:10–09:40 → yêu cầu bước 15' | negative | unit + integration | — | POST 09:10–09:40 | 400 `CAL_BOOKING_INVALID_SLOT` | `backend/src/test/java/vn/hrmpig/calendar/internal/service/BookingSlotRulesTest.java`, `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::rejectsNonQuarterSlot` | pass |
| TC-04 | AC4 — phòng VIP → Chờ duyệt, giữ chỗ, người duyệt nhận thông báo | positive | integration | Phòng VIP `requiresApproval`; NV có quản lý trực tiếp | POST 14:00–15:00 | 201 `PENDING`, có `requestId`; quản lý có notification `REQUEST_SUBMITTED`; feed người mời không có mục | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingApprovalIntegrationTest.java::pendingHoldsSlotAndNotifiesApprover` | pass |
| TC-05 | AC5 — lượt chờ duyệt giữ chỗ → người khác đặt giao nhau bị từ chối | negative | integration | TC-04 | POST 14:30–15:30 bằng NV khác | 409 `CAL_BOOKING_CONFLICT` | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingApprovalIntegrationTest.java::pendingBlocksOverlap` | pass |
| TC-06 | AC6 — từ chối → giải phóng + lý do | positive | integration | TC-04 | Quản lý từ chối kèm lý do; đặt lại 14:00–15:00 | Lượt cũ `REJECTED` + `rejectionReason`; người đặt có notification chứa lý do; đặt lại 201. Duyệt (nhánh khác) → `CONFIRMED` + có sự kiện | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingApprovalIntegrationTest.java::rejectionFreesSlotWithReason`, `::approvalConfirmsAndCreatesEvent` | pass |
| TC-07 | AC7 — đổi giờ / huỷ | positive | integration | Lượt `CONFIRMED` 09:00–10:00 | PUT sang 11:00–12:00; POST cancel | Sự kiện dời giờ; sau huỷ feed mất mục, đặt khung cũ 201; VIP đổi giờ → `PENDING` + yêu cầu mới; người khác (không `CALENDAR:DELETE`) huỷ → 403 | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::rescheduleAndCancelUpdateCalendar`, `backend/src/test/java/vn/hrmpig/calendar/RoomBookingApprovalIntegrationTest.java::rescheduleReentersApproval` | pass |
| TC-08 | AC8 — quá 90 ngày / quá khứ | boundary | unit | Clock cố định | ngày +90 (ok), +91, giờ đã qua | +90 hợp lệ; +91, quá khứ → `CAL_BOOKING_INVALID_SLOT` | `backend/src/test/java/vn/hrmpig/calendar/internal/service/BookingSlotRulesTest.java` | pass |
| TC-09 | AC9 — đặt đồng thời giao nhau | concurrency | integration | "Họp 1" trống | 2 luồng POST giao nhau cùng lúc | đúng 1 × 201, 1 × 409 | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::concurrentOverlapOnlyOneWins` | pass |
| TC-10 | AC10 — quyền danh mục phòng + trùng tên | security | integration | NV thường, HR | NV POST/PUT meeting-rooms; HR POST tên trùng (khác hoa thường) | 403; 409 `CAL_ROOM_NAME_TAKEN`; công ty khác → 404 | `backend/src/test/java/vn/hrmpig/calendar/MeetingRoomIntegrationTest.java` | pass |
| TC-11 | Sửa trực tiếp sự kiện sinh từ lượt đặt | negative | integration | TC-01 | PUT /calendar/events/(eventId) bằng HR | 409 `CAL_EVENT_MANAGED_BY_BOOKING` | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java::linkedEventNotEditableDirectly` | pass |
| TC-12 | UI lưới + modal + gợi ý + danh mục phòng | positive | component | MSW | render trang, đặt, nhận 409 → bấm gợi ý | modal điền giờ gợi ý; tab danh mục ẩn khi thiếu quyền | `frontend/src/features/calendar/__tests__/meetingRooms.test.tsx` | pass |
| TC-13 | Luồng E2E đặt phòng | positive | e2e | stack dev + seed | đăng nhập, mở /meeting-rooms, đặt, thấy trên /calendar | lượt hiện trên lưới và lịch | `frontend/e2e/meeting-rooms.spec.ts` | pass |
| TC-14 | Ngừng dùng phòng huỷ lượt sắp tới | regression | integration | phòng có lượt CONFIRMED/PENDING ngày mai | xoá phòng đã dùng; PUT `active=false` phòng cần duyệt | lượt → CANCELLED, sự kiện lịch biến mất, đơn chờ duyệt → CANCELLED | `backend/src/test/java/vn/hrmpig/calendar/MeetingRoomIntegrationTest.java`, `backend/src/test/java/vn/hrmpig/calendar/RoomBookingApprovalIntegrationTest.java` | pass |
| TC-15 | Người khác không sửa/huỷ được; đặt giờ đã qua | security / negative | integration | NV A có lượt | NV B PUT + cancel; đặt hôm qua | 403 cả hai, lượt giữ nguyên; 400 `CAL_BOOKING_INVALID_SLOT` | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java` | pass |
| TC-16 | Chuyển lượt chờ duyệt sang phòng không cần duyệt | positive | integration | lượt PENDING phòng VIP | PUT sang phòng thường | CONFIRMED, đơn cũ CANCELLED, sự kiện xuất hiện | `backend/src/test/java/vn/hrmpig/calendar/RoomBookingApprovalIntegrationTest.java` | pass |
| TC-17 | HR huỷ lượt của người khác trên lưới; khoá ô đã qua; ngày theo giờ VN | positive / boundary | component + unit | MSW | bấm ô đã đặt → xác nhận; xem ngày đã qua | gọi cancel `b-1`; ô 19:45 hôm qua bị disabled; `vnToday`/`isBookableDay` đúng múi giờ | `frontend/src/features/calendar/__tests__/meetingRooms.test.tsx`, `frontend/src/features/calendar/__tests__/roomTime.test.ts` | pass |
| TC-18 | Loại đơn hệ thống không hiện ở "Tạo đơn" | regression | component | MSW trả kèm `ADVANCE_PURCHASE`, `MEETING_ROOM_BOOKING` | mở /requests/new | chỉ thấy loại đơn thường | `frontend/src/features/workflow/__tests__/requests.test.tsx` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [x] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (BE: `mvn -Dtest='*Room*,*Booking*,FreeSlotFinderTest' test`; FE: `npx vitest run src/features/calendar`) · `.agent/scripts/kit-run testcov`
