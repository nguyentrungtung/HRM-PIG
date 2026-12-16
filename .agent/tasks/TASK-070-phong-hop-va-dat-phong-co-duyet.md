---
id: TASK-070
title: Phòng họp và đặt phòng có duyệt
status: in-progress
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G5
change: 
depends_on: [TASK-069]
assignee:
branch: feature/TASK-070-phong-hop-va-dat-phong-co-duyet
worktree: ../HRM-TASK-070
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 23:29
started: 2026-12-16
done:
---
# TASK-070 — Phòng họp và đặt phòng có duyệt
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
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Mở rộng module `calendar` (M2, E9) thêm danh mục phòng họp (`cal_room`) và đặt phòng họp (`cal_booking`) chống đặt trùng bằng PostgreSQL exclusion constraint (`EXCLUDE USING gist`), bước thời gian 15 phút, gợi ý khung giờ trống, mời người tham dự hiện lên lịch, và luồng duyệt cho phòng đặc biệt qua `WorkflowFacade`.

Đọc/đo được (2026-12-16, nhánh từ `develop` `c6896d5`):
- `calendar` (TASK-069) có `cal_event` + `cal_attendee` (RLS `app_company_visible`), feed `CalendarFeedService.list(companyId, from, to, layers)` theo `EventSourceType`, nhắc qua `CalendarReminderScheduler` → `EventReminderDue` → `notification`. Sự kiện `COMPANY` + `audience_type = TARGETED` (đích `EMPLOYEE`) hiện trên lịch người được mời và được nhắc.
- `WorkflowFacade.submitSystemRequest(companyId, submitterAccountId, templateCode, systemValues)` + `cancelSystemRequest` + `requestInfo` (lý do từ chối); kết quả phát `RequestDecided` (`APPROVED|REJECTED|CANCELLED|REVOKED|STEP_APPROVED`). Mẫu đã có: `advance` (`AdvanceService`, `AdvanceWorkflowListener`, loại `ADVANCE_PURCHASE`, `systemOnly()`).
- Loại đơn mẫu được tạo tự động cho mọi công ty lúc khởi động (`RequestTypeTemplateService.ensureTemplates`), bước mặc định `DIRECT_MANAGER`; ràng buộc CHECK `wf_request_type.template_code` liệt kê cứng các mẫu (`V202612141710`).
- `WorkflowNotificationListener` đã báo người duyệt khi `RequestSubmitted` và báo người gửi kèm `Lý do:` khi `REJECTED` → AC4/AC6 dùng lại, không viết thông báo mới.
- Extension `btree_gist` đã bật ở `V202612091100__shared_baseline.sql`.
- Nhánh song song đụng cùng chỗ: `TASK-071` (PR #70) thêm mẫu `OUTGOING_LETTER` (sửa `RequestTypeTemplate`, CHECK `template_code` ở `V202612162010`, `WorkflowFacade`), `TASK-073` (PR #67) sửa `IdentityPermissions`, cả hai sửa `docs/api/openapi.yaml` và `frontend/src/app/router.tsx`. Cả 3 PR mở đều đang conflict với `develop`.

Source: US-40 (`docs/ba/stories/US-40-dat-phong-hop.md`), US-41 (`docs/ba/stories/US-41-phong-hop-can-duyet.md`), UC-24 (`docs/ba/use-cases/UC-24-dat-phong-hop.md`), BR-33, BR-36, BR-10, BR-11, FR-50, FR-51 (`docs/ba/REQUIREMENTS.md`); `docs/architecture/SOLUTION.md` (§7b); `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — dùng lại nhóm quyền `CALENDAR` (Q2): danh mục phòng `CALENDAR:CREATE/UPDATE/DELETE` (HR, Admin); xem lưới phòng và đặt phòng: mọi tài khoản hợp lệ trong công ty có hồ sơ nhân viên (như feed lịch). Sửa/huỷ lượt đặt: người đặt; huỷ mọi lượt: `CALENDAR:DELETE`. Không đủ quyền → 403 `COMMON_FORBIDDEN`; khác công ty → 404.
- [x] Data & validation — phòng: tên (bắt buộc, ≤ 120, duy nhất trong công ty không phân biệt hoa thường), sức chứa (1–1000), thiết bị (≤ 500), vị trí/chi nhánh (≤ 200), cần duyệt (bool), đang dùng (bool). Lượt đặt: phòng, tiêu đề (≤ 200), mô tả (≤ 2000), từ–đến, người mời (≤ 100 nhân viên cùng công ty). Giờ theo `Asia/Ho_Chi_Minh`, phút ∈ {0,15,30,45}, giây = 0 (BR-33); kết thúc > bắt đầu, cùng ngày; bắt đầu ≥ hiện tại; bắt đầu ≤ hôm nay + 90 ngày (BR-33). Phòng ngừng dùng → không đặt mới.
- [x] Edge cases — đặt đồng thời giao nhau: exclusion constraint DB chỉ cho 1 thành công (SQLState `23P01` → 409). Khoảng nửa mở `[start, end)`: 09:00–10:00 và 10:00–11:00 không trùng. Lượt `PENDING` giữ chỗ (BR-33). Sức chứa < số người mời: chỉ cảnh báo ở FE, không chặn. Listener `RequestDecided` idempotent (bỏ qua khi lượt đặt không còn `PENDING`).
- [x] Errors — 400 `CAL_BOOKING_INVALID_SLOT` (không theo bước 15 phút / ngoài 90 ngày / quá khứ / khác ngày), 409 `CAL_BOOKING_CONFLICT` + danh sách `suggestions` (tối đa 3 khung trống cùng thời lượng), 409 `CAL_ROOM_INACTIVE`, 409 `CAL_ROOM_NAME_TAKEN`, 409 `CAL_BOOKING_NOT_EDITABLE` (đã huỷ/từ chối/đã qua), 404 `CAL_ROOM_NOT_FOUND` / `CAL_BOOKING_NOT_FOUND`; RFC 9457 như các module khác.
- [x] Numbers — ~100 người dùng, vài chục phòng; lưới 1 ngày × mọi phòng, khung 07:00–20:00 bước 15 phút; gợi ý tìm trong ngày đó, khung làm việc 07:00–20:00, tối đa 3 gợi ý gần giờ yêu cầu nhất. Nhắc mặc định 15 phút (BR-36).
- [x] State — lượt đặt: `PENDING` (chờ duyệt, giữ chỗ) → `CONFIRMED` | `REJECTED` | `CANCELLED`; `CONFIRMED` → `CANCELLED`; sửa giờ/phòng của lượt phòng cần duyệt → huỷ yêu cầu cũ, về `PENDING` đi duyệt lại (Q3). Chỉ `PENDING`/`CONFIRMED` chiếm chỗ.
- [x] Integrations — `calendar` gọi `WorkflowFacade` (mẫu hệ thống mới `MEETING_ROOM_BOOKING`, `systemOnly`), nghe `RequestDecided` qua `@ApplicationModuleListener` (như `advance`). Thông báo người duyệt/người đặt do `notification` sẵn có. Workflow lỗi khi gửi → rollback cả lượt đặt (cùng transaction).
- [x] Scope — xem "Out of scope"; thêm: không đặt lặp lại, không đặt qua đêm/nhiều ngày, không thêm nhóm quyền mới.

| # | Question | Answer | Who / date |
|---|---|---|---|
| Q1 | Ai duyệt lượt đặt phòng cần duyệt? | Luồng của loại đơn hệ thống "Đặt phòng họp" (mặc định quản lý trực tiếp, HR cấu hình được như mọi loại đơn) | Tùng Nguyễn, 2026-12-16 |
| Q2 | Nhóm quyền? | Dùng lại `CALENDAR` (danh mục phòng = CREATE/UPDATE/DELETE; đặt = mọi nhân viên) | Tùng Nguyễn, 2026-12-16 |
| Q3 | Đổi giờ/huỷ (UC-24 A2)? | Người đặt sửa giờ/phòng/người mời và huỷ; phòng cần duyệt đổi giờ/phòng thì đi duyệt lại; `CALENDAR:DELETE` huỷ mọi lượt | Tùng Nguyễn, 2026-12-16 |
| Q4 | Lượt chờ duyệt có hiện trên lịch người được mời? | Không — chỉ khi đã xác nhận; lúc chờ chỉ người đặt thấy, lưới phòng tô "giữ chỗ" | Tùng Nguyễn, 2026-12-16 |

- CONFIRMED: lưới phòng hiện tiêu đề + tên người đặt của mọi lượt `PENDING`/`CONFIRMED` cho mọi người trong công ty (lịch phòng là thông tin chung). (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: người đặt phải có hồ sơ nhân viên trong công ty (luồng duyệt cần người gửi là nhân viên; tài khoản không gắn hồ sơ như `admin@hrm.local` không đặt được). (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: một lượt đặt nằm trong một ngày; gợi ý giờ trống tìm trong khung 07:00–20:00 của ngày đó. (Tùng Nguyễn, 2026-12-17)

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given phòng "Họp 1" trống 09:00–10:00 When tôi đặt 09:00–10:00 và mời A, B Then lượt đặt được xác nhận và A, B thấy sự kiện trên lịch
- [x] AC2 — Given phòng "Họp 1" đã đặt 09:00–10:00 When tôi đặt 09:30–10:30 Then hệ thống từ chối và gợi ý 10:00–11:00 (negative)
- [x] AC3 — Given tôi đặt 09:10–09:40 When lưu Then hệ thống yêu cầu theo bước 15 phút (negative)
- [x] AC4 — Given phòng "VIP" có cờ cần duyệt When nhân viên đặt 14:00–15:00 Then lượt đặt ở Chờ duyệt, giữ chỗ, và người duyệt nhận thông báo
- [x] AC5 — Given lượt đặt đang chờ duyệt giữ 14:00–15:00 When người khác đặt 14:30–15:30 Then bị từ chối vì trùng (negative)
- [x] AC6 — Given người duyệt từ chối When xử lý Then khung giờ được giải phóng và người đặt nhận lý do
- [x] AC7 — Given lượt đặt đã xác nhận của tôi When tôi đổi giờ sang khung trống hoặc huỷ Then lịch người tham dự cập nhật theo (sự kiện dời giờ / biến mất) và khung cũ được giải phóng (UC-24 A2, Q3)
- [x] AC8 — Given tôi đặt ngày quá hôm nay + 90 ngày hoặc giờ đã qua When lưu Then hệ thống từ chối (negative, BR-33)
- [x] AC9 — Given hai người cùng lúc đặt "Họp 1" với khung giao nhau When cả hai lưu đồng thời Then chỉ một lượt thành công, lượt kia nhận lỗi trùng (concurrency, BR-33)
- [x] AC10 — Given tài khoản không có `CALENDAR:CREATE` When tạo/sửa phòng Then bị từ chối 403; Given HR When tạo phòng trùng tên Then 409 (security/negative)

## Out of scope
- Sự kiện lịch công ty/cá nhân và sự kiện tự động (thuộc `TASK-069`).
- Đặt xe công, quản lý thiết bị phòng họp chi tiết dạng tài sản (thuộc giai đoạn sau / `asset`).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
**DB** (`V202612162300__calendar_meeting_rooms.sql`, sau dải version của TASK-071/073):
- `cal_room` (id, group_id, company_id, name, capacity, equipment, location, requires_approval, active, audit, `version`), unique `(company_id, lower(name))`, RLS `app_company_visible`.
- `cal_booking` (id, group_id, company_id, room_id → cal_room, title, description, booker_account_id, booker_employee_id, start_at, end_at, status `PENDING|CONFIRMED|REJECTED|CANCELLED`, request_id, event_id → cal_event `on delete set null`, rejection_reason, audit, `version`), check `end_at > start_at`, **`exclude using gist (room_id with =, tstzrange(start_at, end_at, '[)') with &&) where (status in ('PENDING','CONFIRMED'))`** (BR-33, SOLUTION §7b), index `(company_id, start_at)`, `(request_id)`, RLS.
- `cal_booking_attendee` (booking_id, employee_id, unique), RLS.
- `cal_event.booking_id` (nullable, unique) để biết sự kiện sinh từ lượt đặt.
- `V202612162310__workflow_add_meeting_room_template.sql`: định nghĩa lại CHECK `template_code` thêm `MEETING_ROOM_BOOKING` **và giữ cả `OUTGOING_LETTER`** (của TASK-071) để thứ tự merge nào cũng không làm mất giá trị của nhánh kia.

**Workflow**: thêm `RequestTypeTemplate.MEETING_ROOM_BOOKING("Đặt phòng họp", room/title/slot TEXT)`, `systemOnly()`; `ensureTemplates` tự tạo cho mọi công ty lúc khởi động. Không sửa `WorkflowFacade`.

**Backend `calendar/internal`**:
- `MeetingRoomService` + `MeetingRoomController`: CRUD phòng (`CALENDAR:CREATE/UPDATE/DELETE`), xoá = ngừng dùng nếu đã có lượt đặt.
- `BookingSlotRules` (thuần, unit test): kiểm bước 15 phút, cùng ngày, quá khứ, 90 ngày; `FreeSlotFinder` (thuần): từ các lượt đang chiếm chỗ của phòng trong ngày, sinh khung cùng thời lượng bước 15 phút trong 07:00–20:00, không trong quá khứ, sắp theo khoảng cách tới giờ yêu cầu (bằng nhau → khung sau trước), lấy 3.
- `RoomBookingService`: tạo/sửa/huỷ; insert + `flush`, bắt `DataIntegrityViolationException` SQLState `23P01` → `CAL_BOOKING_CONFLICT` kèm `suggestions` (đặt trong `properties` của ProblemDetail). Phòng thường → `CONFIRMED` ngay và tạo `cal_event` COMPANY/TARGETED (đích EMPLOYEE = người mời + người đặt, `location` = tên phòng, nhắc 15 phút, `booking_id`). Phòng cần duyệt → `PENDING`, gọi `workflow.submitSystemRequest(...)`; `approvedImmediately` → xác nhận luôn.
- `RoomBookingWorkflowListener` (`@ApplicationModuleListener RequestDecided`, mẫu `AdvanceWorkflowListener`): tìm lượt đặt theo `request_id`; `APPROVED` → `CONFIRMED` + tạo sự kiện; `REJECTED` → `REJECTED` + lý do từ `requestInfo` (giải phóng chỗ vì constraint chỉ áp `PENDING/CONFIRMED`); `CANCELLED/REVOKED` → `CANCELLED` + xoá sự kiện.
- Sửa/huỷ: huỷ yêu cầu workflow đang mở (`cancelSystemRequest`), xoá/cập nhật sự kiện liên kết. `CalendarEventService` chặn sửa/xoá trực tiếp sự kiện có `booking_id` (409 `CAL_EVENT_MANAGED_BY_BOOKING`). Feed gắn `sourceType = MEETING` (giá trị mới của `EventSourceType`) cho sự kiện có `booking_id`, `referenceId` = booking id.
- Endpoint (contract-first trong `docs/api/openapi.yaml`, rồi `kit-run apigen`):
  `GET/POST /api/v1/companies/{companyId}/meeting-rooms`, `PUT/DELETE /api/v1/meeting-rooms/{id}`;
  `GET /api/v1/companies/{companyId}/meeting-rooms/schedule?date=` (phòng + lượt đặt chiếm chỗ trong ngày);
  `GET /api/v1/companies/{companyId}/room-bookings/mine`, `POST /api/v1/companies/{companyId}/room-bookings`, `GET/PUT /api/v1/room-bookings/{id}`, `POST /api/v1/room-bookings/{id}/cancel`.

**Frontend `features/calendar`**: trang `/meeting-rooms` (mục điều hướng "Phòng họp"): lưới ngày phòng × ô 15 phút 07:00–20:00 (đã đặt tô màu, chờ duyệt tô sọc "giữ chỗ"), bấm ô trống → modal đặt (tiêu đề, phòng, từ–đến bước 15', người mời, mô tả); lỗi trùng hiện nút gợi ý giờ trống; tab "Lượt đặt của tôi" (trạng thái, lý do từ chối, sửa/huỷ); tab "Danh mục phòng" khi có `CALENDAR:CREATE`. Lớp "Họp" trên `/calendar`. Chuỗi i18n vi/en.

**DevSeed**: thêm 2 phòng (1 phòng cần duyệt) vào `CalendarDevSeed`.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- Kiểm trùng bằng `SELECT … FOR UPDATE` / khoá ứng dụng: thua — hai lượt đặt đồng thời vẫn có thể lọt nếu không khoá cả phòng; exclusion constraint là quyết định có sẵn ở SOLUTION §7b, DB đảm bảo O(log n).
- Feed + bộ nhắc riêng cho lượt đặt (không sinh `cal_event`): thua — nhân đôi logic hiển thị/nhắc/ phạm vi người thấy; sinh `cal_event` TARGETED dùng lại toàn bộ feed + `CalendarReminderScheduler` + `notification` của TASK-069.
- Người duyệt theo từng phòng / nhóm quyền `MEETING_ROOMS` mới: người dùng chọn phương án luồng loại đơn + dùng lại `CALENDAR` (Q1, Q2) — ít đụng `workflow`/`identity`, tránh conflict với TASK-071/073.

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
- Mới: `calendar/internal/{entity,repository,service,controller,dto}` cho room/booking; migration `V202612162300`, `V202612162310`; `frontend/src/features/calendar/{pages/MeetingRoomsPage,components/*Room*,api/useMeetingRoomApi}`; test BE/FE/e2e; `docs/qa/TASK-070.md`.
- Sửa: `workflow/internal/entity/RequestTypeTemplate.java` (thêm mẫu; **conflict nhỏ chắc chắn với TASK-071** ở cùng enum + `systemOnly()` — giải quyết bằng gộp cả hai); `calendar` `CalendarEvent` (+`bookingId`), `CalendarEventService`, `CalendarFeedService`, `EventSourceType`, `CalendarErrorCode`, `CalendarDevSeed`; `docs/api/openapi.yaml` + `frontend/src/shared/api/schema.d.ts` (sinh); `frontend/src/app/{router.tsx,navigation.ts}`; i18n; `docs/modules/calendar.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `.agent/rules/project/modules.md` (calendar → workflow đã có).
- Phụ thuộc vào: `notification` (đã nghe `RequestSubmitted`/`RequestDecided`/`EventReminderDue`) — không đổi.

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- Thứ tự merge với TASK-071: cả hai định nghĩa lại CHECK `template_code`; migration của mình có version cao hơn và chứa cả `OUTGOING_LETTER` → DB mới chạy đúng mọi thứ tự. Nếu TASK-071 merge sau, DB dev đã chạy `V202612162310` sẽ thấy `V202612162010` "ignored" → nhánh merge sau phải đổi version (ghi vào handoff/LESSONS). Phát hiện: CI `mvn verify` (Flyway validate).
- Conflict văn bản `openapi.yaml`, `router.tsx`, `navigation.ts`, `RequestTypeTemplate.java`: thêm khối mới ở vị trí riêng, sync `develop` trước `finish`.
- Lỗi `23P01` trong transaction làm transaction rollback-only: bắt ở `saveAndFlush` rồi tính gợi ý trong transaction đọc mới (`REQUIRES_NEW`/đọc ngoài) — test tích hợp AC2 + test đồng thời phát hiện.
- Listener `RequestDecided` chạy cho mọi loại đơn: lọc theo `request_id` có trong `cal_booking`, không làm gì nếu không thấy.
- Rollback: `kit-task rollback`; migration chỉ thêm bảng/cột/giá trị CHECK.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
1. Contract: `openapi.yaml` (room, booking, schedule, `MEETING` layer, lỗi) + `apigen`; migration 2 file; test repository exclusion constraint (đồng thời) đỏ → xanh.
2. Danh mục phòng: entity/repo/service/controller + test tích hợp quyền/validate.
3. Quy tắc thuần `BookingSlotRules` + `FreeSlotFinder` + unit test bảng ví dụ (AC2 gợi ý, AC3).
4. Đặt phòng thường: tạo/sửa/huỷ, sinh `cal_event`, feed `MEETING`, chặn sửa sự kiện liên kết + test tích hợp AC1–AC3.
5. Phòng cần duyệt: mẫu workflow + listener + test tích hợp AC4–AC6 (thông báo, giữ chỗ, giải phóng, lý do).
6. Frontend: API hooks, trang Phòng họp (lưới, modal đặt + gợi ý, lượt của tôi, danh mục phòng), nav/router/i18n + Vitest.
7. E2E `meeting-rooms.spec.ts`, DevSeed, docs (module, data-model, RTM), `testcov`.

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->

## 4. Test plan
<!-- Link docs/qa/TASK-070.md (create: .agent/scripts/kit-new testplan TASK-070) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
[docs/qa/TASK-070.md](../../docs/qa/TASK-070.md)

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Contract OpenAPI (phòng, lượt đặt, lịch phòng, lớp `MEETING`, `BookingConflictProblem`) + `apigen`; migration `V202612162300`, `V202612162310`; `BookingSlotRules` + `FreeSlotFinder` (unit test thấy đỏ trước) — cp-1.
2. Entity/repository, `MeetingRoomService`, `RoomBookingService`, `RoomBookingEventSync`, `RoomBookingWorkflowListener`, `MeetingRoomController`; chặn sửa sự kiện liên kết; feed `MEETING`; mẫu `MEETING_ROOM_BOOKING` — 23 test tích hợp xanh — cp-2.
3. Frontend `/meeting-rooms` (lưới, modal đặt + gợi ý, lượt của tôi, danh mục phòng), nav/router/i18n, lớp Họp trên `/calendar`, `meetingRooms.test.tsx` — cp-3.
4. E2E `meeting-rooms.spec.ts`, DevSeed 2 phòng, tài liệu (module, data-model, RTM).

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
*### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/calendar.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | n/a — không thêm dữ liệu cá nhân mới (chỉ tên người đặt/người mời đã có trong danh bạ); quyền dùng lại `CALENDAR` |
| Glossary (`docs/GLOSSARY.md`) | n/a — "phòng họp", "đặt phòng" đã là từ phổ thông, không thêm thuật ngữ miền |
| Architecture / module boundaries | n/a — `calendar → workflow` qua `WorkflowFacade` + `RequestDecided` đã có trong `.agent/rules/project/modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — exclusion constraint đã chốt ở SOLUTION §7b; không có quyết định mới cấp dự án |

st` (11, gồm đặt đồng thời), `RoomBookingApprovalIntegrationTest` (6); hồi quy calendar/workflow/advance/kiến trúc 167 test (sửa `RequestTypeIntegrationTest` vì thêm mẫu mới); FE Vitest `src/features/calendar` + `src/app` 58/58 (sửa `layout.test.tsx` vì thêm mục menu); Playwright `meeting-rooms.spec.ts` + `calendar.spec.ts` xanh. `layout.spec.ts` có 3 ca đỏ cả khi bỏ mục menu mới (lỗi sẵn có/không ổn định của môi trường, không do task này). `kit-run testcov`: xem Progress log.
**Review (code-reviewer, 2026-12-17):** 2 MAJOR đã sửa: ẩn loại đơn hệ thống `MEETING_ROOM_BOOKING` khỏi "Tạo đơn" (TC-18), thêm giá trị vào enum `RequestTypeTemplate` của OpenAPI rồi chạy `apigen`. Các MINOR đã sửa: ngừng dùng phòng thì huỷ lượt sắp tới kèm đơn và sự kiện lịch (TC-14); khoá company trước khi kiểm tra trùng tên phòng; bổ sung test 403, giờ đã qua, chuyển phòng (TC-15, TC-16); FE khoá ô/ngày đã qua, cảnh báo sức chứa khi mở form sửa, cho `CALENDAR:DELETE` huỷ lượt trên lưới, báo lỗi ở tab "Lượt của tôi", ngày mặc định theo giờ VN (TC-17).
**Chấp nhận, không sửa:** (a) khi đua ghi rơi vào nhánh dự phòng 23P01, phản hồi 409 không kèm gợi ý; lần thử lại sẽ qua kiểm tra trước và có gợi ý. (b) Listener duyệt có thể gặp optimistic lock nếu người đặt sửa đúng lúc duyệt; sự kiện chưa xong sẽ được phát lại khi khởi động (`republish-outstanding-events-on-restart: true`). (c) Sửa chỉ tiêu đề lượt đang chờ duyệt không cập nhật tiêu đề đơn.
**Follow-up:** không tạo task mới.


### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | |
| Data model (migrations → data-model doc) | |
| API contract | |
| Security / personal data | |
| Glossary (`docs/GLOSSARY.md`) | |
| Architecture / module boundaries | |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | |
| ADR | |

## Risks / rollback notes

## Progress log
- 2026-12-17 00:15 — Review: BLOCKER 0 · MAJOR 2 fixed (system-only type leak, OpenAPI enum drift) · MINOR 7 fixed, 3 accepted (see §7) · NIT 1 fixed [code 2ce17e6c4573]
- 2026-12-17 00:14 — checkpoint cp-4: sửa theo review: ẩn loại đơn hệ thống, enum OpenAPI, huỷ lượt khi ngừng phòng, khoá ô đã qua, HR huỷ trên lưới, e2e/seed/tài liệu
- 2026-12-16 23:54 — checkpoint cp-3: frontend phòng họp: lưới phòng, đặt + gợi ý giờ trống, lượt của tôi, danh mục phòng, lớp Họp
- 2026-12-16 23:40 — checkpoint cp-2: backend phòng họp: danh mục, đặt phòng, chống trùng, gợi ý, duyệt qua workflow, lớp MEETING
- 2026-12-16 23:33 — checkpoint cp-1: contract OpenAPI, migrations, quy tắc bước 15 phút và gợi ý giờ trống
- 2026-12-16 23:29 — Plan approved by Tùng Nguyễn
- 2026-12-16 23:17 — started in worktree ../HRM-TASK-070 on feature/TASK-070-phong-hop-va-dat-phong-co-duyet (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
