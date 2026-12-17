---
id: TASK-090
title: Sửa 2 lỗi flake CI phòng họp: deadlock GiST cal_booking (40P01) và race Mockito reset(mail)
status: done
type: bugfix
priority: P1
tags: []
size: S
template: 4
goal_ref: G5
change: 
depends_on: []
assignee:
branch: bugfix/TASK-090-sua-2-loi-flake-ci-phong-hop-deadlock-gi
worktree: ../HRM-TASK-090
issue:
created: 2026-12-17
plan_approved:
started: 2026-12-17
done: 2026-12-17
---
# TASK-090 — Sửa 2 lỗi flake CI phòng họp: deadlock GiST cal_booking (40P01) và race Mockito reset(mail)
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
Trên nhánh `develop` sau khi merge `TASK-070` (đặt phòng họp, mục tiêu `G5`), job CI `quality` trên GitHub Actions bị flake ngẫu nhiên bởi 2 lỗi độc lập ở module phòng họp (làm fail oan PR không liên quan như PR #75 của `TASK-089`):
1. **Deadlock GiST `40P01` khi đặt phòng trùng giờ đồng thời (`RoomBookingService.java:116,440`):**
   - Trong `RoomBookingIntegrationTest.concurrentOverlapOnlyOneWins`, 2 request song song đặt cùng phòng ở khung giờ giao nhau (`14:00–15:00` và `14:30–15:30`) cùng vượt qua `ensureFree` rồi cùng `INSERT INTO cal_booking`.
   - PostgreSQL chèn tuple vào chỉ mục GiST của ràng buộc `ex_cal_booking_room_overlap` trước rồi mới kiểm xung đột trên tuple chưa commit của giao dịch kia → 2 giao dịch chờ nhau chéo và PostgreSQL huỷ 1 giao dịch bằng `SQLState 40P01` (`deadlock detected while checking exclusion constraint on tuple ... in relation "cal_booking"`).
   - Spring ánh xạ `40P01` sang `CannotAcquireLockException`, không khớp nhánh `catch (DataIntegrityViolationException e)` (`23P01`) trong `flushGuarded` → API trả HTTP `500` thay vì `409 CAL_BOOKING_CONFLICT` (`expected [201, 409]`, thực tế `[500, 201]`).
   - Cùng nguy cơ tồn tại trong `RoomBookingService.update()` khi 2 giao dịch đồng thời dời lịch vào cùng phòng hoặc tráo phòng chéo nhau (`R1 → R2` và `R2 → R1`).
2. **Race Mockito `UnfinishedStubbingException` trên `@MockitoBean JavaMailSender mail` (`RoomBookingTestBase.java:75-77` và các `*IntegrationTest` cùng mẫu):**
   - Trong `RoomBookingApprovalIntegrationTest`, listener bất đồng bộ `@ApplicationModuleListener` (`NotificationEmailListener`) chạy trên luồng nền gọi `mail.send(message)` sau khi test trước vừa kết thúc.
   - Đúng lúc đó `@BeforeEach` (`RoomBookingTestBase.setUpCompany:75-77`) gọi `reset(mail, scanner, storage)` và `doNothing().when(mail).send(any(SimpleMailMessage.class))` trên luồng JUnit. Vì `doNothing().when(mail)` ghi `DoAnswerStyleStubbing` trực tiếp lên thực thể mock `mail`, luồng nền `NotificationEmailListener` gọi `mail.send(...)` xen vào giữa `.when(mail)` và `.send(any(...))` đã tiêu thụ mất trạng thái stubbing → luồng test văng `UnfinishedStubbingException`.
   - Rà soát `backend/src/test` thấy cùng mẫu `reset(mail, ...)` / `doNothing().when(mail).send(...)` dư thừa trong `@BeforeEach` (phương thức `void` trên mock Mockito vốn đã no-op và `@MockitoBean` mặc định `MockReset.AFTER` đã tự reset sau mỗi test) ở tổng cộng 11 file integration test: `RoomBookingTestBase`, `CalendarEventIntegrationTest`, `CalendarFeedIntegrationTest`, `CalendarReminderIntegrationTest`, `CorrespondenceIncomingIntegrationTest`, `CorrespondenceOutgoingIntegrationTest`, `NotificationIntegrationTest`, `AnnouncementIntegrationTest`, `AdvanceIntegrationTest`, `PayrollIntegrationTest`, `AbstractApiIntegrationTest`.

Source: GitHub Actions run `49990201723` trên PR #75 (`job/154092154474` và `job/154097277334`, 2026-12-17), báo cáo `ci-watcher` (#56, #59) và kết quả rà soát codebase (#62).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — n/a: không thay đổi phân quyền; `RoomBookingService` vẫn dùng `CalendarGuard` + RLS của `cal_room` và `cal_booking` như `TASK-070`
- [x] Data & validation — giữ nguyên schema, ràng buộc `ex_cal_booking_room_overlap`, thứ tự kiểm tra phòng/khung giờ/người tham dự; chỉ thêm khoá hàng `SELECT ... FOR UPDATE` (`LockModeType.PESSIMISTIC_WRITE`) trên `cal_room` qua `MeetingRoomRepository.lockById`
- [x] Edge cases — xử lý 3 kịch bản đồng thời: (1) 2+ request `create` trùng giờ cùng phòng, (2) 2 request `update` dời vào khung giờ giao nhau cùng phòng, (3) 2 request `update` tráo phòng chéo `R1 ↔ R2` (khoá 2 phòng theo thứ tự `UUID.compareTo` xác định để tránh deadlock AB/BA); giữ nguyên `flushGuarded` bắt `23P01` làm lớp phòng thủ DB
- [x] Errors — xung đột đặt phòng đồng thời trả nhất quán HTTP `409` với mã `CAL_BOOKING_CONFLICT` và danh sách `suggestions`, không bao giờ trả `500` do `40P01`
- [x] Numbers — khoá chỉ giữ trong phạm vi 1 giao dịch ngắn trên từng hàng `cal_room` nên không chặn giao dịch ở phòng khác; giữ nguyên cấu hình `@MockitoBean` mặc định để không phá cache Spring `ApplicationContext` và không tăng kết nối Hikari (`maximum-pool-size=5`)
- [x] State — n/a: không thay đổi máy trạng thái `PENDING`/`CONFIRMED`/`REJECTED`/`CANCELLED` của `RoomBooking`
- [x] Integrations — `NotificationEmailListener` vẫn chạy bất đồng bộ qua Spring Modulith; các test không cần tự `reset(mail)` hay `doNothing().when(mail).send(...)` trong `@BeforeEach` vì mock `void` mặc định đã no-op và `MockReset.AFTER` tự reset sau mỗi test
- [x] Scope — chỉ sửa `MeetingRoomRepository`, `RoomBookingService`, `RoomBookingIntegrationTest`, 11 file test có race `@BeforeEach` trên `mail` (gồm `RoomBookingTestBase`, 3 calendar IT, 2 correspondence IT, 2 notification IT, `AdvanceIntegrationTest`, `PayrollIntegrationTest`, `AbstractApiIntegrationTest`), cùng `LESSONS.md` và `docs/qa/TASK-090.md`; không chạm `docs/modules/calendar.md`, frontend, `openapi.yaml`, migrations, production code của `notification/` hay `reporting/`

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given một phòng họp đang hoạt động và nhiều yêu cầu đặt phòng đồng thời cho khung giờ giao nhau When chạy `RoomBookingService.create` song song nhiều lượt trên cùng phòng Then đúng 1 yêu cầu thành công (`201`), các yêu cầu trùng giờ còn lại trả `409 CAL_BOOKING_CONFLICT` kèm gợi ý khung giờ trống (`suggestions`) và không xảy ra lỗi `500` / deadlock `40P01`
- [x] AC2 — Given 2 lịch đặt phòng đang tồn tại When cập nhật đồng thời dời vào khung giờ giao nhau cùng phòng hoặc tráo phòng chéo nhau (`R1 ↔ R2`) Then hệ thống tuần tự hoá bằng khoá hàng `cal_room` theo thứ tự UUID xác định, không xảy ra deadlock `40P01` hay HTTP `500` (trùng giờ trả `[200, 409]`, tráo phòng không trùng giờ trả `[200, 200]`)
- [x] AC3 — Given các integration test dùng `@MockitoBean JavaMailSender mail` trong khi `NotificationEmailListener` gửi email bất đồng bộ trên luồng nền When chạy lặp lại `RoomBookingApprovalIntegrationTest` và tất cả 11 file integration test cùng mẫu `@BeforeEach` Then không gọi `reset(mail)` hay `doNothing().when(mail).send(...)` dư thừa trong `@BeforeEach`, không văng `UnfinishedStubbingException` và toàn bộ test pass ổn định

## Out of scope
- Không sửa `docs/modules/calendar.md` (thuộc phạm vi `TASK-086`), không sửa frontend, `docs/api/openapi.yaml`, Flyway migration, production code của `notification/` hay `reporting/`.
- Không thay đổi hợp đồng API hay ngữ nghĩa nghiệp vụ đặt phòng họp của `TASK-070`.

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
<!-- how, step by step; reuse found (code intelligence / grep); data / API / schema changes -->
1. **Tuần tự hoá ghi đặt phòng theo từng phòng bằng `PESSIMISTIC_WRITE` trên `cal_room`:**
   - Thêm `MeetingRoomRepository.lockById(UUID id)` với `@Lock(LockModeType.PESSIMISTIC_WRITE)` + `@Query("select r from MeetingRoom r where r.id = :id")` (cùng mẫu chuẩn của `CompanyRepository.lockById`).
   - Trong `RoomBookingService.create`: thay `bookableRoom(...)` bằng `lockBookableRoom(companyId, request.roomId())` để khoá hàng `cal_room` (`SELECT ... FOR UPDATE`) trước `ensureFree` và `flushGuarded`. Khi 2 giao dịch đặt cùng phòng chạy song song, giao dịch sau đợi giao dịch trước commit rồi mới chạy `ensureFree` → thấy ngay lịch đã lưu và trả `409 CAL_BOOKING_CONFLICT` có `suggestions`, tránh hẳn cuộc đua chèn đồng thời vào chỉ mục GiST gây deadlock `40P01`.
   - Trong `RoomBookingService.update`: thêm `lockTargetRoom(companyId, currentRoomId, targetRoomId)` khoá hàng `cal_room` trước `ensureFree` và `flushGuarded`; khi đổi sang phòng khác (`!currentRoomId.equals(targetRoomId)`), khoá cả 2 phòng theo thứ tự `UUID.compareTo` tăng dần để loại bỏ deadlock AB/BA khi 2 lịch tráo phòng chéo nhau.
   - Trong `RoomBookingService.cancelUpcomingInRoom(UUID roomId)`: gọi `rooms.lockById(roomId)` trước khi quét và huỷ các lịch sắp tới để đồng bộ an toàn với luồng `create`/`update` khi phòng bị vô hiệu hoá.
   - Giữ nguyên `flushGuarded` bắt `23P01` làm lớp phòng thủ cấp DB; không đổi thứ tự lock với `MeetingRoomService` (`org_company` → `cal_room` → `cal_booking`, còn `RoomBookingService` chỉ khoá `cal_room` → `cal_booking`, không khoá `org_company`).
2. **Loại bỏ race Mockito `doNothing().when(mail).send(...)` / `reset(mail)` trong `@BeforeEach`:**
   - Trong `RoomBookingTestBase.setUpCompany`: đổi `reset(mail, scanner, storage)` → `reset(scanner, storage)` và bỏ dòng dư `doNothing().when(mail).send(any(SimpleMailMessage.class))` (phương thức `void` của mock Mockito mặc định đã no-op và `@MockitoBean` với `MockReset.AFTER` đã tự reset sau mỗi test; giữ nguyên `@MockitoBean JavaMailSender mail` để bảo toàn cache Spring `ApplicationContext`).
   - Áp dụng cùng sửa sạch `@BeforeEach` cho đủ 11 file integration test cùng mẫu: `RoomBookingTestBase`, `CalendarEventIntegrationTest`, `CalendarFeedIntegrationTest`, `CalendarReminderIntegrationTest`, `CorrespondenceIncomingIntegrationTest`, `CorrespondenceOutgoingIntegrationTest`, `NotificationIntegrationTest`, `AnnouncementIntegrationTest`, `AdvanceIntegrationTest`, `PayrollIntegrationTest`, `AbstractApiIntegrationTest`.
3. **Tăng cường kiểm thử đồng thời:**
   - Củng cố `RoomBookingIntegrationTest.concurrentOverlapOnlyOneWins` (dùng 2 barrier `ready` + `go`, chạy 5 vòng liên tiếp và kiểm tra cả mã `CAL_BOOKING_CONFLICT` + `suggestions`).
   - Bổ sung `concurrentMoveToSameSlotOnlyOneWins` (2 `PUT` trùng khung giờ cùng phòng) và `concurrentCrossRoomSwapDoesNotDeadlock` (2 `PUT` tráo phòng chéo `R1 ↔ R2`).

### Alternatives considered
<!-- at least one real option and why it lost; "none — <why only one way exists>" when that is the truth -->
- Dùng `pg_advisory_xact_lock(hashtextextended('cal_room:' || roomId, 0))` trong `RoomBookingRepository`: vẫn tránh được GiST deadlock nhưng tốn thêm 1 truy vấn SQL riêng trước `findById`, không khoá trực tiếp hàng `cal_room` để đồng bộ với luồng vô hiệu hoá phòng trong `MeetingRoomService.update/delete`, trong khi `MeetingRoomRepository.lockById` vừa tải entity vừa khoá trong 1 lệnh `SELECT ... FOR UPDATE` đúng mẫu `CompanyRepository.lockById`.
- Bắt thêm `CannotAcquireLockException` (`40P01`) trong `flushGuarded` rồi trả `409`: không đủ an toàn vì giao dịch PostgreSQL đã ở trạng thái `aborted` sau deadlock và không thể phân biệt chắc chắn nguyên nhân deadlock khác, đồng thời vẫn để PostgreSQL tốn ~1 giây (`deadlock_timeout`) trước khi phát hiện deadlock.

### Touches
<!-- files / modules / tables / endpoints / jobs this changes, and who else depends on them -->
- `backend/src/main/java/vn/hrmpig/calendar/internal/repository/MeetingRoomRepository.java`
- `backend/src/main/java/vn/hrmpig/calendar/internal/service/RoomBookingService.java`
- `backend/src/test/java/vn/hrmpig/calendar/RoomBookingTestBase.java`
- `backend/src/test/java/vn/hrmpig/calendar/RoomBookingIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/calendar/CalendarEventIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/calendar/CalendarFeedIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/calendar/CalendarReminderIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/correspondence/CorrespondenceIncomingIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/correspondence/CorrespondenceOutgoingIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/notification/NotificationIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/notification/AnnouncementIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/advance/AdvanceIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/payroll/PayrollIntegrationTest.java`
- `backend/src/test/java/vn/hrmpig/support/AbstractApiIntegrationTest.java`
- `.agent/memory/LESSONS.md`, `docs/qa/TASK-090.md`, `.agent/tasks/TASK-090-*.md`

### Risks
<!-- what can break (prod data, other sources, performance, rollout order) and how it is detected or rolled back -->
- Khoá hàng `cal_room` kéo dài toàn bộ giao dịch `create`/`update` (gồm cả `workflow.submitSystemRequest` nếu phòng cần duyệt): chỉ tuần tự hoá ghi trên cùng 1 phòng họp (lưu lượng thực tế rất thấp), không ảnh hưởng đọc (`schedule`, `mine`, `get`) hay các phòng khác; thứ tự khoá `cal_room` → `cal_booking` khớp `MeetingRoomService` (`org_company` → `cal_room` → `cal_booking`) và khoá 2 phòng theo thứ tự `UUID` xác định nên không tạo deadlock mới.
- Rollback đơn giản bằng revert 1 commit/PR vì không thay đổi schema hay API.

### Slices
<!-- the order of green, checkpointed steps (each ≤ checkpoint_max_loc lines). More than one task's worth → size L: split it. -->
1. Viết test đồng thời tăng cường (AC1, AC2) + sửa `MeetingRoomRepository`/`RoomBookingService` + sửa race `@BeforeEach` trên `mail` ở `RoomBookingTestBase` và 10 sibling test (tổng 11 file) → chạy targeted ITs nhiều vòng + `format_check`/`lint`/`arch`.
2. Đưa qua `@verifier` review, ghi kết quả review + `LESSONS.md`, chạy full `testcov` + `kit-task verify` + `kit-task finish`.

## 4. Test plan
<!-- Link docs/qa/TASK-090.md (create: .agent/scripts/kit-new testplan TASK-090) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
Xem bộ ca kiểm thử tại `docs/qa/TASK-090.md`.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Củng cố `RoomBookingIntegrationTest` với test đồng thời (create nhiều vòng, update trùng giờ, update tráo phòng chéo) và kiểm tra tái hiện lỗi trước khi sửa.
2. Thêm `MeetingRoomRepository.lockById` (`PESSIMISTIC_WRITE`) và dùng khoá phòng trong `RoomBookingService.create`, `update`, `cancelUpcomingInRoom`.
3. Gỡ `reset(mail)` và `doNothing().when(mail).send(...)` dư thừa trong `@BeforeEach` tại đủ 11 file `*IntegrationTest`/`*TestBase`.
4. Chạy lặp lại `RoomBookingIntegrationTest`, `RoomBookingApprovalIntegrationTest`, `MeetingRoomIntegrationTest` và các sibling IT đã sửa, sau đó kiểm tra tĩnh, review, `testcov`, `kit-task verify` và `kit-task finish`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), follow-ups created as new tasks.
     Docs impact (template 4, feature/fix/refactor): walk the diff against every row. Write the file(s) you changed in this branch,
     or "n/a — <why>". kit-task verify fails on an empty row, on a named file this branch did not change, and on a review that
     found a BLOCKER/MAJOR while .agent/memory/LESSONS.md did not change. Size S may leave the whole table blank. -->
- **Fix 1 — Chống deadlock GiST `40P01` khi ghi `cal_booking` đồng thời:**
  - Thêm `MeetingRoomRepository.lockById` (`@Lock(LockModeType.PESSIMISTIC_WRITE)`, `SELECT ... FOR UPDATE`).
  - Cập nhật `RoomBookingService.create`, `update` (khoá 2 phòng theo thứ tự `UUID.compareTo` khi đổi phòng để tránh deadlock AB/BA) và `cancelUpcomingInRoom` để tuần tự hoá theo từng hàng `cal_room` trước `ensureFree` và `flushGuarded`; giữ nguyên `flushGuarded` (`23P01`) làm lớp phòng thủ DB.
- **Fix 2 — Chống race Mockito `UnfinishedStubbingException` trên `@MockitoBean JavaMailSender mail`:**
  - Gỡ `mail` khỏi `reset(...)` và xoá `doNothing().when(mail).send(any(SimpleMailMessage.class))` dư thừa trong `@BeforeEach` tại đủ 11 file `*IntegrationTest`/`*TestBase` (`RoomBookingTestBase`, `CalendarEventIntegrationTest`, `CalendarFeedIntegrationTest`, `CalendarReminderIntegrationTest`, `CorrespondenceIncomingIntegrationTest`, `CorrespondenceOutgoingIntegrationTest`, `NotificationIntegrationTest`, `AnnouncementIntegrationTest`, `AdvanceIntegrationTest`, `PayrollIntegrationTest`, `AbstractApiIntegrationTest`), giữ nguyên `@MockitoBean` để bảo toàn cache Spring `ApplicationContext`.
- **Kiểm thử & tài liệu:**
  - Tăng cường `RoomBookingIntegrationTest`: `concurrentOverlapOnlyOneWins` (5 vòng có kiểm `CAL_BOOKING_CONFLICT` + `suggestions`), `concurrentMoveToSameSlotOnlyOneWins`, `concurrentCrossRoomSwapDoesNotDeadlock` (3 vòng); kèm timeout tường minh `ready.await(10s)` / `future.get(30s)`.
  - Cập nhật `docs/qa/TASK-090.md` và bổ sung 2 bài học `[db/concurrency]` và `[test/mockito]` vào `.agent/memory/LESSONS.md`.
  - Xác minh: `format_check`, `lint`, `arch`, `kit-trace` (0 lỗi), 29/29 test (`RoomBookingIntegrationTest`, `RoomBookingApprovalIntegrationTest`, `MeetingRoomIntegrationTest`), stress 3 lượt (33/33), full `.agent/scripts/kit-run testcov` (275/275 BE unit + 390/390 BE IT + JaCoCo ≥ 70% + 67/67 FE test files / 403/403 tests + c8 ≥ 70%), đồng bộ sạch `origin/develop` (`482afd3b`) và `.agent/scripts/kit-task verify`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | n/a — chỉ thêm khoá đồng thời nội bộ `FOR UPDATE`, không đổi hành vi/API (tránh xung đột `docs/modules/calendar.md` của `TASK-086`) |
| Data model (migrations → data-model doc) | n/a — không thay đổi schema hay migration |
| API contract | n/a — không thay đổi endpoint hay payload |
| Security / personal data | n/a — giữ nguyên RLS trên `cal_room`/`cal_booking` và `CalendarGuard` |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ mới |
| Architecture / module boundaries | n/a — không thay đổi ranh giới module |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — bugfix ổn định đồng thời cho `US-40`, `US-41`, `BR-33` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — dùng mẫu `PESSIMISTIC_WRITE` sẵn có của `CompanyRepository.lockById` |

## Risks / rollback notes
- Thứ tự khoá không chu trình: `MeetingRoomService` (`org_company` → `cal_room` → `cal_booking`), `RoomBookingService` (`cal_room` theo thứ tự `UUID` tăng dần → `cal_booking`, không khoá `org_company`).
- Rollback an toàn bằng revert PR vì không thay đổi schema hay hợp đồng API.

## Progress log
- 2026-12-17 14:55 — finished, PR to develop
- 2026-12-17 14:30 — checkpoint cp-3: record testcov results and sync origin/develop
- 2026-12-17 14:29 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 2 fixed + origin/develop (482afd3b) merge synced (0 code delta) — by verifier [code 08ef0fc474e2]
- 2026-12-17 14:08 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 2 fixed (future.get timeout, Slice 1 wording) — by verifier [code 21b45218250c]
- 2026-12-17 14:08 — checkpoint cp-2: add timeouts in concurrency test helper and fill Result
- 2026-12-17 14:04 — checkpoint cp-1: lock cal_room on writes and fix mail mock BeforeEach race
- 2026-12-17 13:40 — started in worktree ../HRM-TASK-090 on bugfix/TASK-090-sua-2-loi-flake-ci-phong-hop-deadlock-gi (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-17 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
