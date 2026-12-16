---
id: TASK-069
title: Lịch công ty, cá nhân và sự kiện tự động
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G8
change: 
depends_on: []
assignee:
branch: feature/TASK-069-lich-cong-ty-ca-nhan-va-su-kien-tu-dong
worktree: ../HRM-TASK-069
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 17:19
started: 2026-12-16
done: 2026-12-16
---
# TASK-069 — Lịch công ty, cá nhân và sự kiện tự động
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
Dựng module `calendar` (M2, E10) — hiện thư mục `backend/src/main/java/vn/hrmpig/calendar/` và `frontend/src/features/calendar/` chưa tồn tại trên đĩa — để phục vụ lịch công ty (HR tạo, mời toàn công ty/đơn vị/nhân viên), lịch cá nhân/nhắc việc riêng tư, sự kiện lặp (hằng ngày/tuần/tháng/năm), sự kiện tự động theo BR-36 (nghỉ phép đã duyệt, ngày lễ, sinh nhật không lộ năm sinh, hạn hợp đồng và giấy tờ cho HR), và job nhắc lịch `EventReminderDue` (`@Scheduled` + ShedLock) đẩy qua `notification`.

Hiện trạng code đã kiểm tra trong worktree:
- `identity`: `Feature.java` và `RoleTemplate.java` chưa có nhóm quyền `CALENDAR`; chưa có migration cấp quyền cho vai trò mẫu (`ADMIN`, `HR`, `MANAGER`, `EMPLOYEE`).
- `organization`: `OrganizationFacade` đã có sẵn `groupId()`, `companyVisible(...)`, `unitCompanyId(...)`, `unitNames(...)`, `unitSubtree(...)`.
- `employee`: `EmployeeFacade` đã có `profile(...)`, `profileByAccount(...)`, `activeEmployees(...)` (kèm `EmployeeSummary` không có ngày sinh/managerId); `EmployeeRepository` và `ContractRepository` đã lưu `dateOfBirth` và `findEndingBetween(companyId, from, to)` nhưng chưa mở API qua `EmployeeFacade` để lấy sinh nhật (chỉ tháng/ngày) hoặc hợp đồng sắp hết hạn trong khoảng ngày.
- `attendance`: `WorkScheduleService` và `HolidayRepository` đã quản lý `att_holiday`, nhưng `AttendanceFacade` hiện chỉ có `resolveShift`, `resolvePunchWorkDate`, `standardWorkdays`, chưa mở query danh sách ngày lễ.
- `workflow`: `WorkflowFacade.approvedRequests(companyId, from, to)` (`ApprovedRequestReader`) đã trả về các đơn duyệt (`ANNUAL_LEAVE`, `UNPAID_LEAVE`, `STATUTORY_LEAVE`, …).
- `document`: `DocumentExpiryService` đọc giấy tờ sắp hết hạn theo công ty, nhưng `DocumentFacade` chưa mở API khoảng ngày cho `calendar`, và `.agent/rules/project/modules.md` hiện cho `calendar` phụ thuộc `shared, organization, identity, employee, workflow, attendance` (chưa liệt kê `document`).
- `notification`: `V202612161410__notification_module.sql` và `NotificationKind.java` hiện giới hạn `kind` trong `('REQUEST_ASSIGNED', 'REQUEST_REMINDER', 'REQUEST_APPROVED', 'REQUEST_REJECTED', 'ANNOUNCEMENT')`; `notification/package-info.java` chưa liệt kê `"calendar"` trong `allowedDependencies`; `NotificationService.createAndQueueEmails(...)` + `NotificationEmailListener` (`NotificationEmailRequested` qua outbox) đã sẵn sàng tái sử dụng.
- `shared` & `backend/pom.xml`: `RedisKeys.LOCK_PREFIX = "lock:"` đã khai báo cho ShedLock (ADR-0005), nhưng `pom.xml` chưa có thư viện `shedlock-spring` / `shedlock-provider-redis-spring` (các job hiện tại như `ApprovalReminderScheduler` đang dùng `@Scheduled` + `FOR UPDATE SKIP LOCKED`).
- `frontend`: `paths.ts`, `navigation.ts`, `router.tsx`, `features/access/api/useAccess.ts` và `docs/api/openapi.yaml` chưa có route/tài nguyên `calendar` hay `Feature.CALENDAR`.

Source: US-44 (`docs/ba/stories/US-44-lich-cong-ty-va-nhac-su-kien.md`), US-45 (`docs/ba/stories/US-45-lich-ca-nhan-va-su-kien-tu-dong.md`), UC-27 (`docs/ba/use-cases/UC-27-lich-va-nhac-nho.md`), BR-36, FR-54, FR-55 (`docs/ba/REQUIREMENTS.md`); `docs/architecture/SOLUTION.md` (§7c); `docs/architecture/data-model.md`; `docs/architecture/ui-design-system.md`; `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — `Feature.CALENDAR`: `ADMIN` đủ quyền (`VIEW/CREATE/UPDATE/DELETE/APPROVE`), `HR` có `VIEW/CREATE/UPDATE/DELETE`, `MANAGER` và `EMPLOYEE` có `VIEW`. Chỉ tài khoản có `CALENDAR:CREATE/UPDATE/DELETE` trong công ty mới tạo/sửa/xoá sự kiện `COMPANY` (nhân viên thường bị `403`, đáp ứng AC3). Mọi người dùng có `CALENDAR:VIEW` trong công ty được tạo/sửa/xoá sự kiện `PERSONAL` của chính mình (`owner_account_id = caller.accountId()`), không ai khác kể cả HR/Admin xem hoặc sửa được sự kiện `PERSONAL` của người khác (trả `404` khi truy cập trực tiếp). Sự kiện tự động: ngày nghỉ phép đã duyệt chỉ bản thân và quản lý thấy (`caller.reaches` hoặc `managerId == callerEmployeeId`); ngày lễ và sinh nhật mọi nhân viên trong công ty thấy; hạn hợp đồng (`EMPLOYEES:UPDATE` + `reaches`) và hạn giấy tờ (`DOCUMENTS:UPDATE` + `reaches`) chỉ HR thấy (BR-36).
- [x] Data & validation — `cal_event`: `id` (UUIDv7), `group_id`, `company_id`, `scope` (`COMPANY` | `PERSONAL`), `owner_account_id`, `title` (bắt buộc, `1..200` ký tự sau trim), `description` (`≤ 2000`, lọc XSS nếu có HTML hoặc lưu text thuần chuẩn hoá), `location` (`≤ 200`), `start_at` (`timestamptz`, bắt buộc), `end_at` (`timestamptz`, bắt buộc, `end_at >= start_at` để hỗ trợ nhắc việc mốc giờ như 16:00), `all_day` (boolean, mặc định `false`), `recurrence_rule` (`NONE` | `DAILY` | `WEEKLY` | `MONTHLY` | `YEARLY`, mặc định `NONE`), `recurrence_until` (`date`, tuỳ chọn, phải `>= startDate` theo `Asia/Ho_Chi_Minh`), `remind_minutes_before` (integer nullable, `0..10080`, mặc định UI/API `15` khi tạo mới trừ khi chọn không nhắc = `null`), `audience_type` (`SELF` | `COMPANY` | `TARGETED`), `last_reminded_occurrence_at` (`timestamptz` nullable), `version`. `cal_attendee`: `id`, `group_id`, `company_id`, `event_id` (FK `on delete cascade`), `target_type` (`UNIT` | `EMPLOYEE`), `target_id` (`org_unit.id` hoặc `emp_employee.id` thuộc đúng `company_id`); sự kiện `PERSONAL` cấm có `cal_attendee` (`audience_type = 'SELF'`); sự kiện `COMPANY` với `audience_type = 'TARGETED'` bắt buộc có ít nhất 1 mục tiêu thuộc công ty. Sinh nhật tuyệt đối không trả `dateOfBirth`/`year` ra DTO hay API response (chỉ trả ngày/tháng và tên nhân viên).
- [x] Edge cases — Sự kiện lặp `MONTHLY` ngày 31 vào tháng 28/30 ngày → co về ngày cuối tháng (hoặc `YEARLY` 29/02 vào năm không nhuận → 28/02, nhất quán cả sinh nhật 29/02). Khoảng truy vấn lịch `[from, to]` qua giao thừa (28/12–03/01) vẫn khớp sinh nhật đúng tháng/ngày. Sự kiện lặp nhiều lần nhắc đúng từng occurrence (`last_reminded_occurrence_at` tiến dần theo `occurrence_start`), không nhắc các occurrence đã kết thúc (`occEnd <= now`); tạo sự kiện bắt đầu sau 10 phút với nhắc trước 15 phút vẫn nhắc ngay một lần vì `occEnd > now`. Nhân viên không có `accountId` hoặc đã nghỉ việc (`leavingOn < today` / `INACTIVE`) bị bỏ qua khi giải danh sách nhận nhắc. Chạy `CalendarReminderScheduler` đồng thời trên nhiều instance hoặc chạy lại nhiều lần không gửi nhắc trùng nhờ ShedLock + `SELECT ... FOR UPDATE SKIP LOCKED` + `last_reminded_occurrence_at`. Sửa `start_at` hoặc `remind_minutes_before` của sự kiện chưa tới giờ nhắc sẽ đặt lại `last_reminded_occurrence_at` nếu occurrence sắp tới chưa qua giờ nhắc mới.
- [x] Errors — `400 Bad Request` (`VALIDATION_FAILED` + field errors RFC 9457) khi thiếu `title`, `end_at < start_at`, `recurrence_until < startDate`, `remind_minutes_before` ngoài `[0, 10080]`, hoặc `to < from` / khoảng truy vấn > 93 ngày; `401` khi chưa đăng nhập; `403` (`FORBIDDEN`) khi nhân viên không có `CALENDAR:CREATE/UPDATE/DELETE` thao tác sự kiện `COMPANY`; `404` (`NOT_FOUND`) khi khác công ty (RLS), không có `eventId`, hoặc truy cập sự kiện `PERSONAL` của người khác; `409` (`CONFLICT`) khi `@Version` xung đột lúc sửa (`StaleEdits`); `422` (`CAL_INVALID_AUDIENCE`) khi `COMPANY TARGETED` rỗng người mời hoặc đơn vị/nhân viên mời không thuộc công ty hoặc `PERSONAL` gửi kèm danh sách mời.
- [x] Numbers — Khoảng xem lịch Ngày/Tuần/Tháng giới hạn tối đa `93` ngày mỗi request `GET /companies/{companyId}/calendar/events` để mở rộng lặp và tổng hợp liên module trong bộ nhớ dưới p95 < 1 s (NFR-01); job `CalendarReminderScheduler` chạy mỗi 1 phút (`0 * * * * *`, `Asia/Ho_Chi_Minh`), ShedLock giữ tối đa 50 giây (`lockAtMostFor = "PT50S"`), xử lý mỗi sự kiện trong transaction riêng (`TransactionTemplate REQUIRES_NEW`) và mở rộng tối đa 7 ngày tới (`10080` phút) để tìm occurrence sắp nhắc. Sinh nhật/lễ/phép/hợp đồng/giấy tờ truy vấn theo lô theo `companyId` + `[from, to]` (không N+1).
- [x] State — Sự kiện tạo ra ở trạng thái hoạt động ngay, không qua luồng phê duyệt (khác đặt phòng họp ở `TASK-070`); cho phép tạo, cập nhật (`@Version`) và xoá (hard delete + cascade `cal_attendee`). Trạng thái nhắc theo dõi qua `last_reminded_occurrence_at` (null → `occurrence_start` gần nhất đã phát `EventReminderDue`).
- [x] Integrations — `calendar` gọi đồng bộ qua Facade: `OrganizationFacade` (công ty, cây đơn vị), `EmployeeFacade` (hồ sơ/quản lý, nhân viên active, sinh nhật không năm sinh, hợp đồng sắp hết hạn), `WorkflowFacade.approvedRequests` (đơn nghỉ phép đã duyệt), `AttendanceFacade` (danh sách ngày lễ `att_holiday`), `DocumentFacade` (giấy tờ sắp hết hạn — cần bổ sung `document` vào `calendar` trong `modules.md`). Gửi nhắc bất đồng bộ qua Spring Modulith outbox event `EventReminderDue` sang `notification` (`CalendarNotificationListener` → `NotificationService.createAndQueueEmails` → outbox `NotificationEmailRequested` → SMTP; nếu SMTP lỗi, thông báo in-app vẫn hiển thị ngay và `OutboxRetryConfig` tự gửi lại email).
- [x] Scope — Chỉ gồm lịch công ty/cá nhân, lặp sự kiện, sự kiện tự động BR-36 và nhắc lịch `EventReminderDue`; **không** bao gồm quản lý phòng họp & đặt phòng (`TASK-070`) và đồng bộ lịch ngoài Google/Outlook (`PROJECT.md`).

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Có bổ sung phụ thuộc `calendar -> document` trong `.agent/rules/project/modules.md` để lấy sự kiện tự động "hạn giấy tờ" (BR-36, FR-55) không? | CONFIRMED: Đồng ý bổ sung `document` vào `May depend on` của `calendar` trong `.agent/rules/project/modules.md` (giữ nguyên DAG) để hiển thị hạn giấy tờ theo `FR-55`/`BR-36`. | Tùng Nguyễn, 2026-12-16 |
| 2 | Job nhắc lịch mỗi phút có thêm `shedlock-spring` + `shedlock-provider-redis-spring` (dùng `RedisKeys.LOCK_PREFIX`) theo `SOLUTION.md` §7c không? | CONFIRMED: Đồng ý thêm `net.javacrumbs.shedlock:shedlock-spring` và `shedlock-provider-redis-spring` vào `backend/pom.xml` kết hợp khoá DB `FOR UPDATE SKIP LOCKED` + `last_reminded_occurrence_at`. | Tùng Nguyễn, 2026-12-16 |
| 3 | Phân quyền `Feature.CALENDAR` trên 4 vai trò mẫu (`ADMIN`, `HR`, `MANAGER`, `EMPLOYEE`) chia theo quyền `COMPANY` vs `PERSONAL` thế nào? | CONFIRMED: `ADMIN` đủ 5 action; `HR` có `VIEW/CREATE/UPDATE/DELETE`; `MANAGER` & `EMPLOYEE` có `VIEW` (đủ xem lịch và tự tạo/sửa/xoá sự kiện `PERSONAL`, bị `403` khi tạo sự kiện `COMPANY`). | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given tôi tạo sự kiện "Đào tạo PCCC" 14:00 ngày 15/03 mời phòng Kho, nhắc trước 30 phút When tới 13:30 ngày 15/03 Then nhân viên phòng Kho nhận nhắc qua email và trong ứng dụng
- [x] AC2 — Given sự kiện "Giao ban" lặp hằng tuần thứ Hai When xem lịch tháng Then mọi thứ Hai có "Giao ban"
- [x] AC3 — Given tôi là nhân viên không có quyền When tạo sự kiện công ty Then hệ thống không cho (negative)
- [x] AC4 — Given đơn nghỉ phép 10–11/03 của tôi đã duyệt When tôi mở lịch tháng 3 Then thấy "Nghỉ phép" ngày 10 và 11
- [x] AC5 — Given tôi tạo nhắc việc cá nhân "Nộp báo cáo" 16:00 When đồng nghiệp xem lịch Then không thấy nhắc việc của tôi (negative)
- [x] AC6 — Given hôm nay là sinh nhật đồng nghiệp A cùng công ty When tôi mở lịch Then thấy "Sinh nhật A" mà không thấy năm sinh

## Out of scope
- Quản lý phòng họp và đặt phòng họp (thuộc `TASK-070`).
- Đồng bộ Google Calendar / Outlook Calendar (non-goal giai đoạn 2 trong `PROJECT.md`).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
Xây dựng lát cắt dọc hoàn chỉnh cho module `calendar` (backend Spring Modulith + PostgreSQL/Flyway + ShedLock/Outbox + frontend React/Ant Design/Tailwind) qua 6 bước nối tiếp:
1. **Phân quyền & Schema DB (`identity` + `calendar`)**:
   - Bổ sung `Feature.CALENDAR` và cập nhật `RoleTemplate` (`ADMIN` toàn quyền; `HR` `VIEW/CREATE/UPDATE/DELETE`; `MANAGER` & `EMPLOYEE` `VIEW`) + migration backfill `iam_role_permission`.
   - Tạo module `vn.hrmpig.calendar` theo chuẩn `ADR-0010`: `package-info.java` (`allowedDependencies = {"shared", "organization", "identity", "employee", "document", "workflow", "attendance"}`), `CalendarFacade` (public interface cho `notification` / module khác nếu cần, mở rộng thêm ở `TASK-070`), `EventReminderDue` (public domain event), `internal/{controller,service,repository,entity,dto}`.
   - Migration `cal_event` và `cal_attendee` với khoá UUIDv7 (`ADR-0008`), `group_id`/`company_id` + RLS `app_company_visible(group_id, company_id)` (`ADR-0003`), index `(company_id, scope, start_at)`, `(company_id, owner_account_id, start_at)` và `(company_id, target_type, target_id)`.
2. **Logic lặp sự kiện & CRUD có kiểm soát phạm vi (`calendar/internal/service`)**:
   - Tách class thuần `RecurrenceExpander` (không phụ thuộc Spring/JPA, unit test độc lập) để mở rộng các occurrence của sự kiện `NONE | DAILY | WEEKLY | MONTHLY | YEARLY` trong cửa sổ `[from, to]` theo múi giờ `Asia/Ho_Chi_Minh` (xử lý ngày cuối tháng 29/30/31 và 29/02).
   - `CalendarEventService`: tạo/cập nhật/xoá/xem chi tiết sự kiện. Sự kiện `COMPANY` yêu cầu `CALENDAR:CREATE/UPDATE/DELETE`; đối tượng mời (`COMPANY` toàn công ty hoặc `TARGETED` danh sách `unitIds`/`employeeIds`) được kiểm hợp lệ qua `OrganizationFacade` và `EmployeeFacade`. Sự kiện `PERSONAL` chỉ yêu cầu `CALENDAR:VIEW` trong công ty, ép `ownerAccountId = caller.accountId()` và `audienceType = SELF`; mọi truy vấn/sửa/xoá sự kiện `PERSONAL` của người khác đều từ chối (`404`). Hỗ trợ `@Version` (`409` khi xung đột).
3. **Tổng hợp lịch & Sự kiện tự động liên module (BR-36, FR-55)**:
   - Mở rộng tối giản các Facade nguồn (đều đứng trước `calendar` trong DAG):
     - `AttendanceFacade.holidays(companyId, from, to)` trả về `HolidayItem(id, date, name, kind)`.
     - `EmployeeFacade.activeBirthdays(companyId)` trả về `BirthdayItem(employeeId, fullName, month, day)` (tuyệt đối không có `year`/`dateOfBirth` để bảo vệ riêng tư); `EmployeeFacade.contractsEndingBetween(companyId, from, to)` trả về `ExpiringContractItem`; `EmployeeFacade.activeProfiles(companyId)` trả về danh sách hồ sơ active kèm `managerId`/`unitId`/`accountId` để lọc phạm vi quản lý không bị N+1.
     - `DocumentFacade.documentsExpiringBetween(companyId, from, to)` trả về `ExpiringDocumentItem` (ẩn tên file nếu `sensitive = true` và người gọi thiếu `SENSITIVE:VIEW`).
   - `CalendarFeedService` hợp nhất sự kiện vào mô hình chung `CalendarOccurrenceResponse` phân biệt bởi `sourceType` (`COMPANY_EVENT`, `PERSONAL_EVENT`, `LEAVE`, `HOLIDAY`, `BIRTHDAY`, `CONTRACT_EXPIRY`, `DOCUMENT_EXPIRY`), `editable` (`true` cho `COMPANY` nếu có `CALENDAR:UPDATE/DELETE`, hoặc `PERSONAL` của chính mình; `false` cho sự kiện tự động), lọc theo tham số `layers` và quyền xem:
     - `COMPANY_EVENT`: thấy nếu là HR/Admin có quyền quản lý lịch công ty (`CALENDAR:CREATE/UPDATE/DELETE`) hoặc `audienceType == COMPANY` hoặc `callerEmployee` thuộc `unitSubtree` / `employeeIds` trong `cal_attendee`.
     - `PERSONAL_EVENT`: chỉ `ownerAccountId.equals(caller.accountId())`.
     - `LEAVE`: lấy `WorkflowFacade.approvedRequests(companyId, from, to)` lọc `ANNUAL_LEAVE`, `UNPAID_LEAVE`, `STATUTORY_LEAVE`, chỉ giữ đơn mà `caller` là chủ đơn, quản lý trực tiếp (`managerId == callerEmployeeId`), hoặc nằm trong `caller.reaches(companyId, emp.unitId(), emp.accountId())`.
     - `HOLIDAY` & `BIRTHDAY`: mọi thành viên công ty thấy; sinh nhật chỉ phát `title = "Sinh nhật " + fullName`, `month`, `day`, không có năm sinh.
     - `CONTRACT_EXPIRY` & `DOCUMENT_EXPIRY`: chỉ trả về khi caller có quyền HR tương ứng (`EMPLOYEES:UPDATE` cho hợp đồng, `DOCUMENTS:UPDATE` cho giấy tờ) và `caller.reaches(...)`.
4. **Job nhắc lịch (`EventReminderDue`), ShedLock & Tích hợp `notification`**:
   - Bổ sung `shedlock-spring` + `shedlock-provider-redis-spring` vào `backend/pom.xml` (cấu hình trong `shared/internal/config/SchedulerLockConfig` dùng `RedisKeys.LOCK_PREFIX`).
   - `CalendarReminderScheduler` chạy mỗi phút (`@Scheduled(cron = "${app.calendar.reminder-cron:0 * * * * *}", zone = "Asia/Ho_Chi_Minh")` + `@SchedulerLock(name = "calendar:event-reminder", lockAtMostFor = "PT50S", lockAtLeastFor = "PT10S")`). Với mỗi sự kiện có `remind_minutes_before IS NOT NULL`, mở rộng occurrence tiếp theo (kể từ sau `last_reminded_occurrence_at` hoặc trong cửa sổ `[now, now + 7 ngày]`): khi `occStart - remindMinutes <= now && occEnd > now`, khoá dòng `FOR UPDATE SKIP LOCKED`, cập nhật `last_reminded_occurrence_at = occStart`, giải danh sách `recipientAccountIds` đang active (`COMPANY` toàn công ty, `TARGETED` theo unit subtree + employeeIds, `PERSONAL` chỉ `ownerAccountId`), và phát `EventReminderDue`.
   - Trong `notification`: thêm `'EVENT_REMINDER'` vào `NotificationKind` + migration nới `CHECK` trên `ntf_notification.kind`; thêm `"calendar"` vào `notification/package-info.java`; tạo `CalendarNotificationListener` (`@ApplicationModuleListener`) gọi `NotificationService.createAndQueueEmails(...)` với link `/calendar?date=<yyyy-MM-dd>&eventId=<id>` để tạo thông báo trong ứng dụng và đẩy `NotificationEmailRequested` qua outbox/SMTP.
   - Bổ sung `CalendarDevSeed` (`DevSeedStep` order 85, `@DevSeedOnly`) tạo dữ liệu mẫu lịch công ty, sự kiện lặp thứ Hai, sự kiện mời đơn vị và nhắc việc cá nhân.
5. **Contract-first API & Frontend (`openapi.yaml` → `apigen` → `features/calendar`)**:
   - Khai báo API `/companies/{companyId}/calendar/events` (GET feed, POST create) và `/calendar/events/{id}` (GET detail, PUT update, DELETE) trong `docs/api/openapi.yaml`, kiểm bằng `kit-run api`, sinh client qua `kit-run apigen`.
   - Thêm `paths.calendar = '/calendar'`, mục menu trong `navigation.ts` (nhóm Hành chính, `authority: 'CALENDAR:VIEW'`), lazy route trong `router.tsx`, `CALENDAR` trong `features/access/api/useAccess.ts` và key `i18n` `vi`/`en`.
   - Xây `CalendarPage` theo `ui-design-system.md`: thanh chuyển chế độ **Ngày | Tuần | Tháng**, nút Hôm nay / điều hướng khoảng ngày, bộ lọc lớp (`Công ty`, `Cá nhân`, `Phép`, `Lễ`, `Sinh nhật`, và `Hạn hợp đồng` / `Hạn giấy tờ` theo quyền HR), `EventFormModal` (`react-hook-form` + `zod`), `EventDetailDrawer` + `useConfirm` khi xoá, đủ 4 trạng thái Loading / Empty / Error / Success, hỗ trợ light/dark mode và mobile ≥ 360 px.

### Alternatives considered
- **Mở rộng danh sách `accountId` của đơn vị vào `cal_attendee` ngay lúc tạo sự kiện thay vì lưu `(UNIT | EMPLOYEE)`**: Bị loại vì khi có nhân viên mới vào phòng Kho sau ngày tạo sự kiện hoặc nhân viên chuyển đơn vị trước ngày diễn ra, danh sách người nhận bị cũ và HR khi mở form sửa không thấy lại "đơn vị đã mời". Lưu `target_type` (`UNIT` / `EMPLOYEE`) + giải động khi xem và khi nhắc giống `AnnouncementTargetResolver` sạch và chính xác hơn.
- **Tạo sẵn bảng `cal_event_occurrence` cho mọi lần lặp thay vì mở rộng động trong cửa sổ `[from, to]`**: Bị loại vì sự kiện lặp không có ngày kết thúc (`recurrence_until = null`, như giao ban thứ Hai hằng tuần) không thể sinh vô hạn dòng trong DB; mở rộng động theo cửa sổ tối đa 93 ngày bằng `RecurrenceExpander` kết hợp `last_reminded_occurrence_at` cho job nhắc đơn giản và không phình bảng.
- **Đọc trực tiếp bảng `att_holiday` / `emp_contract` / `doc_file` bằng SQL trong `calendar` hoặc để `notification` tự đọc `cal_event`**: Bị loại vì vi phạm ranh giới Spring Modulith (`modules.md`, ADR-0010); mọi đọc dữ liệu chéo module phải đi qua `XxxFacade` và truyền thông báo qua `EventReminderDue`.
- **Chỉ dùng `@Scheduled` + `FOR UPDATE SKIP LOCKED` mà không thêm ShedLock**: Bị loại vì `SOLUTION.md` §7c và `RedisKeys.LOCK_PREFIX` đã chỉ rõ job nhắc lịch dùng `@Scheduled` + ShedLock; dùng cả ShedLock (Redis) lẫn `FOR UPDATE SKIP LOCKED` + `last_reminded_occurrence_at` giúp chống quét trùng giữa các instance và vẫn an toàn khi chạy test không có Redis.

### Touches
- **Rules & Docs / Contracts**:
  - `.agent/rules/project/modules.md` (thêm `document` vào `May depend on` của `calendar`)
  - `docs/api/openapi.yaml` (endpoints `/companies/{companyId}/calendar/events`, `/calendar/events/{id}`, schemas, `Feature.CALENDAR`, `NotificationKind.EVENT_REMINDER`)
  - `docs/qa/TASK-069.md` (kế hoạch kiểm thử)
  - Living docs ở bước Document (§7): `docs/modules/calendar.md`, `docs/modules/notification.md`, `docs/modules/identity.md`, `docs/architecture/data-model.md`, `docs/architecture/SOLUTION.md`, `docs/ba/RTM.md`
- **Backend (`backend/`)**:
  - `pom.xml` (thêm `net.javacrumbs.shedlock:shedlock-spring` và `shedlock-provider-redis-spring` — cần cho job định kỳ đa instance theo `SOLUTION.md` §7c / `ADR-0005`)
  - `shared/internal/config/SchedulerLockConfig.java` (`@EnableSchedulerLock` + `RedisLockProvider` dùng `RedisKeys.LOCK_PREFIX`)
  - `identity/`: `Feature.java`, `RoleTemplate.java`, `V202612161610__iam_add_calendar_permission.sql`
  - `attendance/`: `AttendanceFacade.java`, `HolidayItem.java`, `AttendanceFacadeImpl.java`, `WorkScheduleService.java`
  - `employee/`: `EmployeeFacade.java`, `BirthdayItem.java`, `ExpiringContractItem.java`, `EmployeeFacadeImpl.java`, `EmployeeRepository.java`
  - `document/`: `DocumentFacade.java`, `ExpiringDocumentItem.java`, `DocumentFacadeImpl.java`, `DocumentExpiryService.java`
  - `calendar/`: `V202612161600__calendar_module.sql`, `package-info.java`, `CalendarFacade.java`, `EventReminderDue.java`, `internal/{controller,service,repository,entity,dto}/*` (gồm `RecurrenceExpander`, `CalendarEventService`, `CalendarFeedService`, `CalendarReminderScheduler`, `CalendarDevSeed`)
  - `notification/`: `V202612161620__notification_add_event_reminder_kind.sql`, `package-info.java`, `NotificationKind.java`, `CalendarNotificationListener.java`
  - `application.yml` (thêm `app.calendar.reminder-cron: ${CALENDAR_REMINDER_CRON:0 * * * * *}`)
- **Frontend (`frontend/`)**:
  - `src/shared/api/schema.d.ts` (sinh từ `kit-run apigen`)
  - `src/shared/paths.ts`, `src/app/navigation.ts`, `src/app/router.tsx`, `src/shared/i18n/{vi,en}.ts`, `src/features/access/api/useAccess.ts`
  - `src/features/calendar/{index.ts,api/*,components/*,pages/CalendarPage.tsx,__tests__/calendar.test.tsx}`
  - `e2e/calendar.spec.ts`

### Risks
- **Rò rỉ dữ liệu riêng tư / nhạy cảm (nhắc việc cá nhân, năm sinh, giấy tờ nhạy cảm)**: Nếu thiếu lọc `ownerAccountId` trên sự kiện `PERSONAL` hoặc lỡ trả `dateOfBirth` trong DTO sinh nhật thì vi phạm AC5/AC6. *Giảm thiểu*: DTO `BirthdayItem` không chứa trường `year`/`dateOfBirth`; `PERSONAL` ép `ownerAccountId = caller.accountId()` ở service; test tích hợp kiểm tra chéo tài khoản và cross-company RLS bắt buộc.
- **Lặp sự kiện & múi giờ (`Asia/Ho_Chi_Minh` vs UTC)**: Lưu `timestamptz` (UTC) nhưng lặp `DAILY/WEEKLY/MONTHLY/YEARLY` phải giữ đúng giờ địa phương `Asia/Ho_Chi_Minh` và không rơi vào vòng lặp vô hạn khi `start_at` có khoảng thời gian bằng 0 hoặc `recurrence_until` xa. *Giảm thiểu*: `RecurrenceExpander` quy đổi sang `ZonedDateTime(Asia/Ho_Chi_Minh)` khi cộng ngày/tháng/năm, kẹp cửa sổ truy vấn ≤ 93 ngày, và có unit test BVA (29/02, ngày 31, giao thừa).
- **Gửi nhắc trùng hoặc bỏ sót khi restart / nhiều instance**: *Giảm thiểu*: Kết hợp ShedLock trên Redis + `SELECT ... FOR UPDATE SKIP LOCKED` + cập nhật `last_reminded_occurrence_at` trong transaction trước khi phát `EventReminderDue` qua outbox Spring Modulith; nếu SMTP lỗi, `NotificationService` đã lưu in-app và `OutboxRetryConfig` tự gửi lại email.
- **Va chạm ranh giới module (Spring Modulith / ArchUnit)**: Thay đổi `modules.md` hoặc thêm `NotificationKind` cần khớp migration và `ModularityTest`. *Giảm thiểu*: Chạy `kit-run arch` và test tích hợp toàn module ngay ở Slice 1, 3, 4.

### Slices
1. **Slice 1 (~440 LOC): Phân quyền `CALENDAR`, schema `cal_event`/`cal_attendee` & TDD test nền tảng** — cập nhật `modules.md`, `Feature.CALENDAR` + `RoleTemplate` + migration IAM, migration `cal_event`/`cal_attendee` (RLS), khung module `calendar`, và viết trước unit/repository test (`RecurrenceExpanderTest`, `CalendarRepositoryIntegrationTest`).
2. **Slice 2 (~450 LOC): CRUD sự kiện công ty/cá nhân, lặp sự kiện & kiểm soát quyền** — `RecurrenceExpander`, `CalendarEventService`, `CalendarController` (tạo/sửa/xoá/chi tiết), validation + optimistic locking `@Version`, và test AC2, AC3, AC5 + boundary/security.
3. **Slice 3 (~460 LOC): Sự kiện tự động liên module (Phép, Lễ, Sinh nhật, Hợp đồng, Giấy tờ) & Feed lịch** — mở rộng `AttendanceFacade`, `EmployeeFacade`, `DocumentFacade`, dựng `CalendarFeedService` + endpoint `GET /companies/{companyId}/calendar/events`, và test tích hợp AC4, AC6, HR expiry + `ModularityTest`/`ArchitectureTest`.
4. **Slice 4 (~430 LOC): Job nhắc lịch `EventReminderDue`, ShedLock, tích hợp `notification` & `CalendarDevSeed`** — thêm ShedLock (`pom.xml` + `SchedulerLockConfig`), `CalendarReminderScheduler`, mở rộng `NotificationKind.EVENT_REMINDER` + migration + `CalendarNotificationListener`, `CalendarDevSeed`, và test AC1 + idempotency + retry SMTP (`CalendarReminderIntegrationTest`).
5. **Slice 5 (~380 LOC): Hợp đồng `openapi.yaml`, `kit-run apigen` & hạ tầng frontend** — cập nhật `openapi.yaml`, chạy `kit-run api` + `kit-run apigen`, nối `paths.ts`, `navigation.ts`, `router.tsx`, `useAccess.ts`, `i18n`, và `features/calendar/api/*`.
6. **Slice 6 (~480 LOC): Giao diện `CalendarPage` (Ngày/Tuần/Tháng, bộ lọc lớp, form/drawer), test Vitest, E2E Playwright + axe & Living docs** — dựng UI đầy đủ 4 trạng thái & responsive/dark mode, test `calendar.test.tsx`, `calendar.spec.ts`, và cập nhật tài liệu sống (`docs/modules/*`, `data-model.md`, `SOLUTION.md`, `RTM.md`).

## 4. Test plan
Xem đầy đủ bộ test case TDD tại [docs/qa/TASK-069.md](docs/qa/TASK-069.md) (bao phủ toàn bộ AC1–AC6, biên BVA lặp/múi giờ/thời lượng, validation 400/422, phân quyền 403/404, RLS liên công ty, idempotency ShedLock/outbox nhắc lịch, UI Vitest 4 trạng thái & E2E Playwright + axe). Test được viết và xác nhận FAIL (Red) trước khi viết code triển khai ở từng lát cắt.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1: Cập nhật `.agent/rules/project/modules.md`, thêm `Feature.CALENDAR` + `RoleTemplate` + migration IAM, tạo schema `cal_event`/`cal_attendee` (RLS) và viết trước `RecurrenceExpanderTest` + `CalendarRepositoryIntegrationTest` → `kit-run check` + `kit-task checkpoint`.
2. Slice 2: Triển khai `RecurrenceExpander`, `CalendarEventService`, CRUD endpoints sự kiện `COMPANY`/`PERSONAL` + test AC2, AC3, AC5, BVA, 403/404/409 → `kit-run check` + `kit-task checkpoint`.
3. Slice 3: Mở rộng `AttendanceFacade`, `EmployeeFacade`, `DocumentFacade`, triển khai `CalendarFeedService` tổng hợp lịch + test AC4, AC6, HR expiry & `ModularityTest` → `kit-run check` + `kit-task checkpoint`.
4. Slice 4: Cấu hình ShedLock (`pom.xml` + `SchedulerLockConfig`), `CalendarReminderScheduler` phát `EventReminderDue`, mở rộng `notification` (`NotificationKind.EVENT_REMINDER` + `CalendarNotificationListener`), `CalendarDevSeed` + test AC1 & idempotency/retry → `kit-run check` + `kit-task checkpoint`.
5. Slice 5: Cập nhật `docs/api/openapi.yaml`, chạy `kit-run api` & `kit-run apigen`, cập nhật `paths.ts`, `navigation.ts`, `router.tsx`, `useAccess.ts`, `i18n`, và `features/calendar/api/*` → `kit-run check` + `kit-task checkpoint`.
6. Slice 6: Triển khai `CalendarPage` (Ngày/Tuần/Tháng, bộ lọc lớp, form/drawer, 4 trạng thái), test Vitest + E2E Playwright + axe, và cập nhật living docs (`docs/modules/*`, `data-model.md`, `SOLUTION.md`, `RTM.md`) → `kit-run check` + `kit-task checkpoint`.

## 7. Result
- **Phân quyền & Schema DB (`V202612161600`..`V202612161620`):** Bổ sung `Feature.CALENDAR` vào `RoleTemplate` (`ADMIN` đủ 5 action, `HR` `VIEW/CREATE/UPDATE/DELETE`, `MANAGER`/`EMPLOYEE` `VIEW`) và backfill `iam_role_permission`; tạo bảng `cal_event`, `cal_attendee` bật RLS `app_company_visible`; thêm `NotificationKind.EVENT_REMINDER`.
- **Module `calendar` & Liên module:** Triển khai `CalendarEventService`, `RecurrenceExpander` (`NONE|DAILY|WEEKLY|MONTHLY|YEARLY`), `CalendarFeedService` + `CalendarAutoEventProvider` (hợp nhất nghỉ phép theo `DataScope`, ngày lễ qua `AttendanceFacade.holidaysBetween`, sinh nhật không năm sinh qua `EmployeeFacade.activeBirthdays`, hợp đồng & giấy tờ sắp hết hạn chỉ hiển thị cho HR), `CalendarReminderScheduler` (`@SchedulerLock` Redis + `FOR UPDATE SKIP LOCKED`) phát `EventReminderDue` sang `CalendarNotificationListener` (`notification`), và `CalendarDevSeed`.
- **API & Frontend (`/calendar`):** Cập nhật `docs/api/openapi.yaml` + tái sinh `frontend/src/shared/api/schema.d.ts`, thêm menu & route `/calendar`, `CalendarPage` với chế độ Tháng/Tuần/Ngày, thanh lọc lớp hiển thị có phân quyền, form tạo/sửa (`EventFormModal`) kèm khoá double-submit đồng bộ và `EventDetailDrawer` xác nhận xoá qua `useConfirm`.
- **Kiểm thử sau lần sửa cuối:** `kit-run testcov` xanh (`backend` 220 unit + 305 integration tests, JaCoCo 91.3% instructions / 91.7% lines; `frontend` 50 files / 255 tests, c8 ≥ 70%); Playwright `e2e/calendar.spec.ts` + `@axe-core/playwright` (sáng/tối) 1/1 pass với 0 vi phạm WCAG 2.1 AA; `kit-run api`, `kit-run arch`, `kit-run check` xanh.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/calendar.md`, `docs/modules/README.md`, `docs/modules/attendance.md`, `docs/modules/employee.md`, `docs/modules/document.md`, `docs/modules/identity.md`, `docs/modules/notification.md`, `docs/qa/TASK-069.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` |
| Security / personal data | n/a — `BirthdayItem` chỉ trả ngày–tháng (không lộ năm sinh/`dateOfBirth`), sự kiện `PERSONAL` chỉ chính `owner_account_id` xem/sửa/xoá và bảng mới dùng `app_company_visible` RLS hiện có |
| Glossary (`docs/GLOSSARY.md`) | n/a — tái sử dụng thuật ngữ miền sẵn có (công ty, đơn vị, sự kiện, nhắc lịch, nghỉ phép) |
| Architecture / module boundaries | `.agent/rules/project/modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — tái sử dụng ShedLock + Redis theo `ADR-0005` và `SOLUTION.md` §7c |

## Risks / rollback notes
- Nếu cần hoàn tác: revert PR trước khi chạy migration; hoặc chạy SQL xoá bảng `cal_attendee`, `cal_event`, xoá bản ghi `CALENDAR` trong `iam_role_permission`, và xoá `EVENT_REMINDER` khỏi `ntf_notification` (nếu không còn dữ liệu lịch cần giữ).
- Nếu một lần nhắc trùng giờ bảo trì SMTP, thông báo trong ứng dụng vẫn có sẵn ngay và outbox Spring Modulith tự thử gửi lại email khi SMTP hồi phục.

## Progress log
- 2026-12-16 — merged in PR #64 (merge commit 44e48d7); closed and archived
- 2026-12-16 20:27 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after develop merge (TASK-072) and CalendarReminderIntegrationTest isolation fix [code 3ff2a94899e0]
- 2026-12-16 19:39 — finished, PR to develop
- 2026-12-16 19:30 — checkpoint cp-10: daily report 2026-12-16
- 2026-12-16 19:23 — checkpoint cp-9: result: review, QA pass va docs impact
- 2026-12-16 19:23 — Review: BLOCKER 0 · MAJOR 2 fixed (double-submit form lock + WCAG AA Tag contrast) — self-review [code 336bd68df9d9]
- 2026-12-16 19:16 — checkpoint cp-8: docs: living docs va fix layout.test + isolated prefixes
- 2026-12-16 18:59 — checkpoint cp-7: slice 6: giao dien CalendarPage, unit test Vitest va E2E Playwright + axe
- 2026-12-16 17:51 — checkpoint cp-6: slice 5: OpenAPI calendar, apigen client va ha tang route/i18n/api frontend
- 2026-12-16 17:46 — checkpoint cp-5: slice 4: ShedLock, CalendarReminderScheduler, notification EVENT_REMINDER va CalendarDevSeed
- 2026-12-16 17:43 — checkpoint cp-4: slice 3: su kien tu dong lien module va CalendarFeedService
- 2026-12-16 17:32 — checkpoint cp-3: slice 2: CRUD su kien cong ty/ca nhan, RecurrenceExpander va phan quyen
- 2026-12-16 17:25 — checkpoint cp-2: slice 1: quyen CALENDAR, schema cal_event/cal_attendee va test RLS
- 2026-12-16 17:19 — Plan approved by Tùng Nguyễn
- 2026-12-16 16:50 — checkpoint cp-1: plan §1-§4 va docs/qa/TASK-069.md
- 2026-12-16 15:47 — started in worktree ../HRM-TASK-069 on feature/TASK-069-lich-cong-ty-ca-nhan-va-su-kien-tu-dong (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
