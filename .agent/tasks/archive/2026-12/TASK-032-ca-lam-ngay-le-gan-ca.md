---
id: TASK-032
title: Ca làm, ngày nghỉ tuần, ngày lễ, gán ca + Chính sách phép năm và quỹ phép
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G3
change: 
depends_on: [TASK-017, TASK-028]
assignee:
branch: feature/TASK-032-ca-lam-ngay-nghi-tuan-ngay-le-gan-ca-chi
worktree:
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-12 10:13
started: 2026-12-12
done: 2026-12-13
---
# TASK-032 — Ca làm, ngày nghỉ tuần, ngày lễ, gán ca + Chính sách phép năm và quỹ phép
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ 150 changed lines, one obvious approach) · M (one vertical slice: 150–350, budget 500) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS and shows the plan; a human runs
     `kit-task plan-ok` (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
<!-- In your own words: the problem, who is affected, expected outcome. Link the source: issue / request / doc / plugin spec
     (set `change:` when using a spec plugin). Write a line "Source: <issue / request, who, date>" if no doc id applies.
     Facts beat guesses: what you READ or MEASURED (code paths, API responses, row counts, current behaviour) with where it came
     from — a data source: profile it first (kit-da / kit-analysis). Never invent ids — kit-trace checks them. -->
Xây dựng nền tảng cấu hình thời gian làm việc (`attendance`: ca làm, ngày nghỉ hằng tuần, ngày lễ theo năm, gán ca cho đơn vị/nhân viên — US-19, UC-11, BR-14, BR-15, FR-29, FR-32) và module phép năm (`leave`: chính sách phép năm theo công ty, tính quỹ phép thâm niên + cộng dồn theo tháng, hết hạn phép tồn, điều chỉnh thủ công có lý do — US-18, UC-11, BR-13, FR-24, FR-25), thay thế `DefaultLeaveBalance` tạm của `TASK-028`.

Source:
- US-19 (`docs/ba/stories/US-19-ca-lam-ngay-nghi-tuan-ngay-le-va-gan-ca.md`), US-18 (`docs/ba/stories/US-18-chinh-sach-phep-nam-va-quy-phep.md`), UC-11 (`docs/ba/use-cases/UC-11-cau-hinh-ca-lam-lich-lam-viec-va-chinh-sach-phep.md`), `docs/ba/REQUIREMENTS.md` (BR-13, BR-14, BR-15, BR-21, FR-24, FR-25, FR-29, FR-32), `docs/plan/ROADMAP.md` (gộp TASK-033 vào TASK-032, giai đoạn M1).

Hiện trạng đã đo từ codebase:
- **Ranh giới module (`.agent/rules/project/modules.md`):** `leave` (`vn.hrmpig.leave`, sở hữu `lv_policy`, `lv_balance`, `lv_adjustment`) đứng trước `attendance` (`vn.hrmpig.attendance`, sở hữu `att_shift`, `att_shift_assignment`, `att_holiday`); cả hai chưa có thư mục code ở backend và frontend. Bảng `modules.md` hiện chưa liệt kê `identity` trong cột `May depend on` của `leave` và `attendance`, cần bổ sung trong cùng PR để dùng `IdentityFacade`/`CallerAccess` kiểm quyền theo công ty.
- **Tích hợp trừ phép với `workflow`:** `vn.hrmpig.workflow.LeaveBalancePort` (`remaining`, `deduct`) đang được cài tạm bởi `DefaultLeaveBalance` trên bảng `wf_leave_balance` (mặc định cứng 12.0 ngày/năm). Các test tích hợp `RequestSubmitIntegrationTest` và `RequestDecisionIntegrationTest` (qua `RequestWorld`) đang gọi `LeaveBalancePort` trong `@SpringBootTest`.
- **Ngày nghỉ hằng tuần (`org_company.weekly_days_off`):** Cột `weekly_days_off smallint[]` (ISO 1=Thứ Hai..7=Chủ Nhật, mặc định `{6, 7}`) đã có sẵn trên `org_company` (`Company.java`), nhưng `PUT /api/v1/companies/{id}` hiện yêu cầu `ROLE_SYSTEM_ADMIN` (`OrganizationPermissions.MANAGE`), nên HR công ty chưa sửa được nếu không mở hàm qua `OrganizationFacade`.
- **Hồ sơ nhân sự (`Employee.java`, `EmployeeFacade.java`):** `emp_employee` đã có `hire_date` (`LocalDate`, không null), `unit_id`, `account_id`, `status`, nhưng `EmployeeProfile` hiện mới trả `(id, companyId, unitId, fullName, accountId, managerId, working)` — chưa có `code` và `hireDate` để tính thâm niên / hiển thị bảng quỹ phép. `OrganizationFacade.unitAncestry(unitId)` đã trả chuỗi đơn vị từ lá lên gốc.
- **Phân quyền (`Feature.java`, `RoleTemplate.java`):** `Feature.ATTENDANCE` đã có sẵn; `ADMIN` và `HR` có đủ `VIEW/CREATE/UPDATE/DELETE/APPROVE` (`RoleScope.COMPANY`), `MANAGER` có `ATTENDANCE:VIEW` (`RoleScope.UNIT`), `EMPLOYEE` có `ATTENDANCE:VIEW` và `ATTENDANCE:CREATE` (`RoleScope.SELF`, phục vụ chấm công web ở US-20).

## 2. Clarifications
<!-- Walk EVERY item BEFORE designing and tick it: when the answer is known (from docs or the human), or when it does not apply —
     then tick it too and add "n/a: <why>" after it (e.g. "- [x] Integrations — n/a: no external calls"). An unticked box blocks verify. Add task-specific items as needed;
     removing a standard one only warns.
     Unknown + blocking → ask the human one round and stop until answered; open another round when they say "add more" or an answer
     raises a new unknown (.agent/rules/core/questions.md), continuing the numbering and never re-asking an answered row. Unknown + low-risk → "ASSUMPTION: …" line;
     only a human turns it into "CONFIRMED: <answer> (who, date)" — finish is blocked while any ASSUMPTION is open here or in checked plugin docs. -->
- [x] Actor & permission — cấu hình ca, nghỉ tuần, ngày lễ, gán ca, chính sách phép và điều chỉnh quỹ phép yêu cầu quyền `ATTENDANCE:UPDATE` (và `ATTENDANCE:DELETE` khi xoá) trên công ty đang thao tác (`CallerAccess.can`, chỉ HR/Quản trị có); xem lịch và quỹ phép yêu cầu `ATTENDANCE:VIEW` lọc theo `DataScope` (`CallerAccess.reaches`: HR thấy toàn công ty, Quản lý thấy đơn vị, Nhân viên chỉ thấy quỹ phép của chính mình — BR-02, BR-21, Q4)
- [x] Data & validation — ca (`att_shift`): tên duy nhất không phân biệt hoa thường theo công ty, `startTime != endTime` (UC-11 E1), nghỉ giữa ca `0..480` phút và `< thời lượng ca`, dung sai muộn/sớm `0..120` phút (US-19); ngày nghỉ tuần (`org_company.weekly_days_off`): `1..7` phần tử phân biệt thuộc `{1..7}` (ISO 1=Thứ Hai..7=Chủ Nhật); ngày lễ (`att_holiday`): `(company_id, holiday_date)` duy nhất, tên không rỗng; gán ca (`att_shift_assignment`): đúng một trong `unitId` hoặc `employeeId`, `toDate == null || toDate >= fromDate`, không chồng ngày cùng đối tượng (AC3); chính sách phép (`lv_policy`): `baseDays >= 0`, `seniorityBonusDays >= 0`, `seniorityStepYears >= 1`, bội số `0.5` ngày, `carryOverExpiryMonth`/`carryOverExpiryDay` là ngày-tháng hợp lệ (mặc định `31/03`); điều chỉnh phép (`lv_adjustment`): `deltaDays != 0` bội số `0.5`, `reason` bắt buộc không rỗng (AC6)
- [x] Edge cases — cộng dồn phép theo tháng làm tròn bậc `0.5` ngày, vào làm ngày `<= 15` tính tháng đó, kiểm hạn mức gửi đơn theo số phép còn lại thực tế (Q1); nghỉ phép trước hạn tồn ưu tiên trừ phép tồn năm trước, sau hạn phần phép tồn chưa dùng tự về `0` (Q2); giải ca theo thứ tự Nhân viên > Đơn vị trực tiếp > Đơn vị cha gần nhất và biên ca đêm `min(4h, khoảng_nghỉ / 2)` không chồng giữa 2 ngày liên tiếp (Q3); hai thao tác sửa chính sách/ca đồng thời kiểm `@Version` trả 409; xoá ca đang được gán trả 409; trừ phép khoá dòng `PESSIMISTIC_WRITE` trên `lv_balance`
- [x] Errors — RFC 9457 `ProblemDetail`: 400 Bean Validation (thiếu lý do điều chỉnh hoặc sai miền giá trị), 403 khi không có quyền trên công ty, 404 khi đối tượng không thuộc công ty/phạm vi, 409 khi `version` cũ hoặc xoá ca đang được gán (`ATT_SHIFT_IN_USE`) / trùng tên ca / trùng ngày lễ, 422 cho vi phạm nghiệp vụ (`ATT_SHIFT_ZERO_DURATION`, `ATT_SHIFT_BREAK_TOO_LONG`, `ATT_SHIFT_ASSIGNMENT_OVERLAP`, `LV_INVALID_HALF_DAY_STEP`, `LV_INVALID_EXPIRY_DATE`)
- [x] Numbers — ≤ 5.000 nhân viên/công ty; danh sách ca và ngày lễ theo năm nhỏ (≤ 100 dòng, trả list theo công ty/năm); danh sách gán ca và bảng quỹ phép phân trang `size ≤ 100`
- [x] State — chính sách phép 1 bản ghi/công ty (tự trả mặc định 12 ngày, +1 mỗi 5 năm, cộng dồn tháng = `true`, hạn tồn 31/03 nếu công ty chưa lưu cấu hình riêng); quỹ phép tính động phần được hưởng + hiệu lực phép tồn theo `Clock` (`Asia/Ho_Chi_Minh`) kết hợp `lv_balance` (`carried_over`, `carried_over_used`, `used`, `adjusted`) và lịch sử bất biến `lv_adjustment`
- [x] Integrations — không gọi hệ thống ngoài; `leave` cài đặt `vn.hrmpig.workflow.LeaveBalancePort` (`@Primary`, `DefaultLeaveBalance` gắn `@ConditionalOnMissingBean`) để `workflow` kiểm và trừ phép khi gửi/duyệt đơn `ANNUAL_LEAVE`; `attendance` đọc/cập nhật `weekly_days_off` qua `OrganizationFacade` và đọc cây đơn vị/nhân sự qua `OrganizationFacade` + `EmployeeFacade`
- [x] Scope — thuộc TASK-032: cấu hình ca, ngày nghỉ tuần, ngày lễ, gán ca + hàm thuần xác định ca hiệu lực/ngày công của lượt chấm/công chuẩn tháng (AC1–AC3, AC7) và chính sách phép + quỹ phép + điều chỉnh thủ công + tích hợp `LeaveBalancePort` (AC4–AC6) + UI + DevSeed. Ngoài phạm vi: chấm công web/nhập file máy chấm công (TASK-034), lập & chốt bảng công tháng + nhập số dư đầu kỳ Excel (TASK-036)

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Cộng dồn phép theo tháng & chặn gửi đơn (AC4, BR-13): (a) Đề xuất — khi bật cộng dồn tháng, số phép được hưởng tính đến tháng `M` = `làm_tròn_0.5(quỹ_năm × số_tháng_làm_tính_đến_M / 12)` (vào làm ngày ≤ 15 được tính tháng đó; tháng 12 đạt đủ quỹ năm), và gửi đơn nghỉ phép năm kiểm theo số phép còn lại thực tế tại thời điểm nghỉ; tắt cộng dồn thì cấp đủ ngay từ đầu năm theo số tháng làm trong năm. (b) Cho phép gửi đơn ứng trước tối đa bằng cả quỹ năm dù đang đầu năm. | 1a — Cộng dồn theo tháng làm tròn bậc 0.5 ngày (vào làm ≤ ngày 15 tính tháng đó, tháng 12 đủ quỹ năm) và kiểm hạn mức gửi đơn theo số phép còn lại thực tế. | Tùng Nguyễn, 2026-12-12 |
| 2 | Phép tồn năm trước & hết hạn sau hạn cấu hình (AC5, BR-13): (a) Đề xuất — khi duyệt đơn phép năm trước hạn (vd. ≤ 31/03), trừ vào `phép tồn năm trước` trước rồi mới trừ phép năm nay; từ ngày sau hạn (vd. 01/04), phần phép tồn chưa dùng tự hết hiệu lực (= 0 khi tính còn lại và khi hiển thị). (b) Trừ phép năm nay trước, phép tồn trừ sau. | 2a — Ưu tiên trừ phép tồn năm trước khi còn hạn; sang ngày sau hạn (vd. 01/04) phần phép tồn chưa dùng hết tự động về 0. | Tùng Nguyễn, 2026-12-12 |
| 3 | Kế thừa gán ca theo đơn vị & biên ca qua đêm (AC1, AC2, BR-14): (a) Đề xuất — (1) xác định ca của nhân viên ngày `D` theo thứ tự ưu tiên: Gán riêng nhân viên > Đơn vị trực tiếp > Đơn vị cha gần nhất trên cây `unitAncestry`; (2) lượt chấm thuộc ngày bắt đầu ca `D` nếu nằm trong `[bắt_đầu_ca − biên, kết_thúc_ca + biên]` với `biên = min(4 giờ, khoảng_nghỉ_giữa_2_ca / 2)` (không bao giờ chồng giữa 2 ngày liên tiếp). (b) Gán ca đơn vị không kế thừa xuống đơn vị con. | 3a — Gán ca kế thừa theo cây đơn vị (Nhân viên > Đơn vị trực tiếp > Đơn vị cha gần nhất); ca qua đêm gán lượt chấm theo cửa sổ ± biên `min(4h, khoảng_nghỉ / 2)`. | Tùng Nguyễn, 2026-12-12 |
| 4 | Phân quyền cấu hình & xem quỹ phép (BR-02, BR-21): (a) Đề xuất — dùng quyền sẵn có `ATTENDANCE:UPDATE` (và `DELETE` khi xoá) cho cấu hình ca, nghỉ tuần, ngày lễ, gán ca, chính sách phép, điều chỉnh phép (chỉ HR và Quản trị có); dùng `ATTENDANCE:VIEW` lọc theo `DataScope` cho xem lịch và quỹ phép (HR thấy toàn công ty, Quản lý thấy đơn vị, Nhân viên chỉ thấy quỹ phép của chính mình). (b) Thêm `Feature` mới riêng cho phép năm vào ma trận vai trò. | 4a — Dùng `ATTENDANCE:UPDATE`/`DELETE` cho cấu hình của HR và `ATTENDANCE:VIEW` + `DataScope` cho xem lịch/quỹ phép. | Tùng Nguyễn, 2026-12-12 |

## Acceptance criteria
<!-- Behaviour, written BEFORE the code: Given … When … Then … (Vietnamese: Cho … Khi … Thì …) — verify checks When + Then.
     Not evidence ("ran OK locally") — that goes in §7. Copied from the story / spec scenarios. Ticked only when a test proves it. -->
- [x] AC1 — Given ca "Đêm" 22:00–06:00 When nhân viên chấm vào 21:58 ngày 05/03 và ra 06:03 ngày 06/03 Then cả hai lượt thuộc ngày công 05/03
- [x] AC2 — Given phòng Kho gán ca "Hành chính" và nhân viên X ở phòng Kho được gán riêng ca "Đêm" từ 01/03 When tính công ngày 02/03 của X Then dùng ca "Đêm"
- [x] AC3 — Given X đã gán ca "Đêm" 01/03–31/03 When tôi gán thêm cho X ca "Hành chính" 15/03–20/03 Then hệ thống báo chồng ngày (negative)
- [x] AC4 — Given chính sách mặc định 12 ngày, +1 ngày mỗi 5 năm When nhân viên có thâm niên 6 năm Then quỹ phép năm là 13 ngày, cộng dồn theo tháng
- [x] AC5 — Given hạn dùng phép tồn là 31/03 When sang ngày 01/04 Then phép tồn năm trước của mọi nhân viên về 0
- [x] AC6 — Given tôi điều chỉnh quỹ phép thủ công When tôi lưu mà không nhập lý do Then hệ thống không cho lưu (negative)
- [x] AC7 — Given công ty cấu hình nghỉ Thứ Bảy và Chủ Nhật cùng danh sách ngày lễ theo năm When tính công chuẩn tháng (BR-15) Then công chuẩn bằng tổng ngày trong tháng trừ ngày nghỉ tuần và ngày lễ không trùng ngày nghỉ tuần

## Out of scope
- Chấm công trên web (IP/GPS) và nhập file máy chấm công (`TASK-034`, US-20, US-21).
- Lập, chốt, mở khoá bảng công tháng và nhập Excel số dư đầu kỳ hợp đồng/quỹ phép (`TASK-036`, US-22, US-53).

## 3. Solution
<!-- The plan the human approves (kit-task plan-ok). Every sub-section is filled for a feature/fix/refactor of size M — verify checks each
     one; size S and docs/chore/… tasks need Approach only. Write it here, not as a pointer: a line "see docs/x" is a reading list, not a plan. Project-wide decision → kit-adr. -->
### Approach
1. **Cập nhật biên module & mở rộng Facade nền (`.agent/rules/project/modules.md`):**
   - Bổ sung `identity` vào cột `May depend on` của `leave` (`shared, organization, identity, employee, workflow`) và `attendance` (`shared, audit, organization, identity, employee, workflow, leave`) — giữ nguyên thứ tự DAG không chu trình.
   - `EmployeeFacade`: thêm DTO `EmployeeSummary(id, companyId, unitId, code, fullName, hireDate, accountId, working)` cùng `activeEmployees(UUID companyId)` và `summary(UUID employeeId)` (giữ nguyên `EmployeeProfile` để không ảnh hưởng 26 caller hiện có).
   - `OrganizationFacade`: thêm `weeklyDaysOff(UUID companyId)` và `updateWeeklyDaysOff(UUID companyId, List<Integer> daysOff)` để HR công ty cấu hình ngày nghỉ tuần mà không cần `ROLE_SYSTEM_ADMIN`.
2. **Module `leave` (`vn.hrmpig.leave`, US-18, BR-13):**
   - Migration `V202612121000__leave_policy_and_balances.sql`:
     - `lv_policy` (`company_id` unique, `base_days` default `12.0`, `seniority_bonus_days` default `1.0`, `seniority_step_years` default `5`, `accrue_monthly` default `true`, `carry_over_expiry_month` default `3`, `carry_over_expiry_day` default `31`, RLS `app_company_visible`).
     - `lv_balance` (`(employee_id, year)` unique, `carried_over`, `carried_over_used`, `adjusted`, `used`, RLS `app_company_visible`; chép dữ liệu đã có từ `wf_leave_balance` nếu có).
     - `lv_adjustment` (lịch sử điều chỉnh append-only: `balance_id`, `employee_id`, `year`, `delta_days`, `reason` not blank, RLS `app_company_visible`).
   - Class tính toán thuần `LeaveCalculator` (`leave/internal/service/`):
     - Thâm niên `S = max(0, Period.between(hireDate, asOf).getYears())`; `annualQuota = baseDays + floor(S / seniorityStepYears) * seniorityBonusDays`.
     - Số tháng làm được tính trong năm: vào làm trước năm → từ tháng 1; vào làm trong năm ngày `<= 15` → từ tháng vào làm, ngày `> 15` → từ tháng kế tiếp. Nếu `accrueMonthly = true`, tính đến tháng hiện tại của `Clock` (`Asia/Ho_Chi_Minh`) và làm tròn bậc `0.5` ngày (`AC4`); nếu `false`, cấp đủ cho các tháng làm trong năm.
     - Phép tồn: khi `today <= expiryDate(year)`, phép tồn khả dụng = `carried_over - carried_over_used`, khi trừ phép ưu tiên tăng `carried_over_used` trước rồi mới tăng `used` (Q2); khi `today > expiryDate(year)` (`01/04`, `AC5`), phần phép tồn chưa dùng hết về `0` (`availableCarryOver = 0`, `remaining = entitled + adjusted - used`).
   - `LeaveBalancePortAdapter` (`@Primary` cài `LeaveBalancePort`, còn `DefaultLeaveBalance` trong `workflow` thêm `@ConditionalOnMissingBean(LeaveBalancePort.class)`): `workflow` tự động dùng chính sách phép thật khi gửi và duyệt đơn `ANNUAL_LEAVE`.
   - API REST: `GET/PUT /api/v1/companies/{companyId}/leave-policy`, `GET /api/v1/companies/{companyId}/leave-balances?year=&q=&page=&size=`, `GET/POST /api/v1/companies/{companyId}/leave-balances/{employeeId}/adjustments`.
3. **Module `attendance` (`vn.hrmpig.attendance`, US-19, BR-14, BR-15):**
   - Migration `V202612121030__attendance_schedules.sql`:
     - `att_shift` (`name` unique `lower(name)` theo `company_id`, `start_time time`, `end_time time`, `break_minutes int`, `late_grace_minutes int`, `early_leave_grace_minutes int`, RLS).
     - `att_holiday` (`(company_id, holiday_date)` unique, `name`, RLS).
     - `att_shift_assignment` (`shift_id` FK `att_shift`, `target_type` `UNIT | EMPLOYEE`, `unit_id`, `employee_id`, `from_date`, `to_date` nullable, check đúng 1 đối tượng, RLS).
   - Class tính toán thuần trong `attendance/internal/service/schedule/` (mở cho `AttendanceFacade` để `TASK-034`/`TASK-036` gọi lại):
     - `ShiftScheduleResolver`: (1) giải ca hiệu lực của `(employeeId, unitAncestry, date)` theo ưu tiên `EMPLOYEE > UNIT trực tiếp > UNIT cha gần nhất` (`AC2`); (2) gán `Instant`/`LocalDateTime` lượt chấm về ngày công `D` của ca với cửa sổ `[D+start − margin, endDateTime + margin]`, `margin = min(4h, (24h − duration)/2)` — ca đêm `22:00–06:00` gán cả `05/03 21:58` và `06/03 06:03` về ngày công `05/03` (`AC1`).
     - `WorkCalendarCalculator`: tính số ngày công chuẩn của `(YearMonth, weeklyDaysOff, holidays)` (`BR-15`, `AC7`).
   - Kiểm chồng ngày gán ca (`AC3`): khoá dòng công ty (`OrganizationFacade` / kiểm trong transaction kèm unique/overlap query `fromDate <= coalesce(other.toDate, 9999-12-31) && coalesce(toDate, 9999-12-31) >= other.fromDate`) cho cùng `employee_id` hoặc cùng `unit_id` → trả `422 ATT_SHIFT_ASSIGNMENT_OVERLAP`.
   - API REST: `GET/POST /api/v1/companies/{companyId}/shifts`, `PUT/DELETE /api/v1/shifts/{id}`, `GET/PUT /api/v1/companies/{companyId}/work-schedule`, `GET/POST /api/v1/companies/{companyId}/holidays`, `PUT/DELETE /api/v1/holidays/{id}`, `GET/POST /api/v1/companies/{companyId}/shift-assignments`, `PUT/DELETE /api/v1/shift-assignments/{id}`.
4. **Frontend (`features/attendance`, `features/leave`) & DevSeed:**
   - Thêm `/shifts` (3 tab: *Ca làm*, *Lịch nghỉ & ngày lễ*, *Gán ca*) và `/leave-balances` (bảng *Quỹ phép*, xem/tạo *Điều chỉnh quỹ phép* có bắt buộc lý do, và khung *Chính sách phép năm* cho HR) vào nhóm menu mới `Chấm công & phép` trong `app/navigation.ts`.
   - Seed dữ liệu mẫu (`LeaveDevSeed`, `AttendanceDevSeed`): ca Hành chính `08:00–17:00`, ca Đêm `22:00–06:00`, ngày lễ năm hiện tại, gán ca Hành chính cho đơn vị mẫu, chính sách phép mặc định 12 ngày.

### Alternatives considered
- **Lưu cứng cột `entitled` trong DB và chỉ cập nhật bằng cron job tháng:** Từ chối cho bước tính đọc vì nếu container dev/staging tắt qua thời điểm `00:30` ngày 1 hoặc qua `01/04`, giá trị lưu cứng sẽ lệch thời gian thực và khó test với `Clock` giả. Tính động `entitled` và hạn phép tồn từ `lv_policy` + `hireDate` + `Clock` ngay khi đọc/kiểm hạn mức đảm bảo chính xác tức thời ở mọi mốc `01/04` (`AC5`), không phụ thuộc lịch cron có lỡ nhịp hay không.
- **Thêm nhóm quyền `Feature.LEAVE` mới vào ma trận vai trò:** Từ chối theo Q4a vì `UC-11` đã quy định tiền điều kiện là quyền cấu hình chấm công của HR và `RoleTemplate` đã phân tách rõ `ATTENDANCE:UPDATE/DELETE` (chỉ HR/Admin) với `ATTENDANCE:VIEW` (mọi vai trò theo `DataScope`).

### Touches
- Quy tắc & hợp đồng: `.agent/rules/project/modules.md`, `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`.
- Backend mở rộng nhẹ: `EmployeeFacade`, `EmployeeSummary`, `EmployeeFacadeImpl`, `EmployeeRepository`, `OrganizationFacade`, `OrganizationFacadeImpl`, `DefaultLeaveBalance` (`@ConditionalOnMissingBean`), `RequestWorld` (test helper).
- Backend module mới `vn.hrmpig.leave`: `package-info.java`, `LeaveFacade`, migration `V202612121000__leave_policy_and_balances.sql`, entities (`LeavePolicy`, `LeaveBalanceRecord`, `LeaveAdjustment`), repositories, `LeaveCalculator`, `LeavePolicyService`, `LeaveBalanceService`, `LeaveBalancePortAdapter`, `LeaveDevSeed`, `LeaveController`.
- Backend module mới `vn.hrmpig.attendance`: `package-info.java`, `AttendanceFacade`, migration `V202612121030__attendance_schedules.sql`, entities (`Shift`, `Holiday`, `ShiftAssignment`), repositories, `schedule/ShiftScheduleResolver`, `schedule/WorkCalendarCalculator`, `ShiftService`, `WorkScheduleService`, `ShiftAssignmentService`, `AttendanceFacadeImpl`, `AttendanceDevSeed`, `AttendanceScheduleController`.
- Frontend: `shared/paths.ts`, `app/router.tsx`, `app/navigation.ts`, `shared/i18n/{vi,en}.ts`, `features/attendance/**`, `features/leave/**`.
- Tài liệu sống & QA: `docs/qa/TASK-032.md`, `docs/modules/leave.md`, `docs/modules/attendance.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`.

### Risks
- **Thay thế `DefaultLeaveBalance` làm gãy test tích hợp của `workflow` (`RequestSubmitIntegrationTest`, `RequestDecisionIntegrationTest`):** Các test này dùng `RequestWorld.setBalance` ghi thẳng bảng `wf_leave_balance` cũ. Khắc phục: cập nhật `RequestWorld` ghi/đọc `lv_balance` và chạy lại toàn bộ suite `vn.hrmpig.workflow.*` ngay ở Slice 1.
- **Tạo song song hai gán ca chồng ngày cho cùng nhân viên/đơn vị:** Khắc phục: khoá dòng đối tượng/công ty khi ghi gán ca và thêm PostgreSQL GiST exclusion constraint (`btree_gist` hoặc kiểm dưới khoá bi quan công ty như `UnitService` của `TASK-013`). Dùng khoá bi quan dòng công ty (`CompanyRepository` / `SELECT … FOR UPDATE` hoặc khoá theo đối tượng) không cần cài thêm extension `btree_gist` cho `hrm_app` và tuần tự hoá tuyệt đối trong công ty.
- **Độ lớn diff (gộp 2 module `leave` + `attendance`):** Ngân sách `size_loc_m = 6000`; chia 5 slice nhỏ có checkpoint để mỗi bước ≤ `checkpoint_max_loc` và kiểm soát bằng `kit-task size`.

### Slices
1. **Slice 1 — Backend module `leave` & tích hợp `LeaveBalancePort` (AC4, AC5, AC6):** Cập nhật `modules.md`, `EmployeeFacade` (`EmployeeSummary`), migration `lv_*`, `LeaveCalculator` (unit test ≥ 90% nhánh), services + controller + `LeaveBalancePortAdapter`, cập nhật `RequestWorld`, chạy `LeaveIntegrationTest` + `workflow` tests. Checkpoint.
2. **Slice 2 — Backend module `attendance` (AC1, AC2, AC3, AC7):** Mở rộng `OrganizationFacade` (`weeklyDaysOff`), migration `att_*`, `ShiftScheduleResolver` & `WorkCalendarCalculator` (unit test ≥ 90% nhánh), CRUD ca/lịch/ngày lễ/gán ca chặn chồng ngày, `AttendanceScheduleIntegrationTest`. Checkpoint.
3. **Slice 3 — OpenAPI 3.1 & sinh type client:** Cập nhật `docs/api/openapi.yaml`, chạy `kit-ci api` (`Spectral` + `oasdiff` với `develop`) và `kit-run apigen`. Checkpoint.
4. **Slice 4 — Frontend `features/attendance` & `features/leave`:** Thêm `/shifts` và `/leave-balances`, menu `Chấm công & phép`, i18n `vi`/`en`, chống double-submit, đủ 4 trạng thái UI và Vitest tests (`attendance.test.tsx`, `leave.test.tsx`, `paths.test.ts`, `layout.test.tsx`). Checkpoint.
5. **Slice 5 — DevSeed, tài liệu sống & nghiệm thu:** `LeaveDevSeed` + `AttendanceDevSeed` + `DevSeedIntegrationTest`, tạo `docs/modules/leave.md` & `docs/modules/attendance.md`, cập nhật `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `docs/qa/TASK-032.md`, review chéo `kit-review` và `kit-task finish`.

## 4. Test plan
<!-- Link docs/qa/TASK-032.md (create: .agent/scripts/kit-new testplan TASK-032) — part of the plan the human approves (size S: before verify).
     Tests are written and seen failing BEFORE the code. -->
- Kế hoạch kiểm thử chi tiết: `docs/qa/TASK-032.md` (bao phủ AC1–AC7, biên thâm niên/cộng dồn tháng/hết hạn phép tồn 31/03→01/04, ca qua đêm, kế thừa cây đơn vị, chống chồng ngày gán ca, bắt buộc lý do điều chỉnh, phân quyền & chống lọt dữ liệu chéo công ty RLS, và Vitest UI).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Viết test đỏ + cài đặt Slice 1 (`leave` backend + `LeaveBalancePort` + `LeaveCalculatorTest` + `LeaveIntegrationTest`), kiểm `workflow` tests vẫn xanh → checkpoint.
2. Viết test đỏ + cài đặt Slice 2 (`attendance` backend + `ShiftScheduleResolverTest` + `WorkCalendarCalculatorTest` + `AttendanceScheduleIntegrationTest`) → checkpoint.
3. Cập nhật `docs/api/openapi.yaml`, kiểm `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api` và chạy `kit-run apigen` → checkpoint.
4. Viết Vitest tests + cài đặt Slice 4 (`features/attendance`, `features/leave`, routing, menu, i18n) → checkpoint.
5. Bổ sung `LeaveDevSeed` + `AttendanceDevSeed`, cập nhật living docs (`docs/modules/leave.md`, `docs/modules/attendance.md`, `docs/architecture/data-model.md`, `docs/ba/RTM.md`, `docs/qa/TASK-032.md`), chạy `kit-review` và `kit-task finish`.

## 7. Result
<!-- Filled before finish: what changed (behaviour, files), how it was verified (tests, commands), living docs updated
     (docs/architecture, README, or active plugin docs such as openspec/specs or docs/api), follow-ups created as new tasks.
     A feature that needs no doc change says so explicitly: "Docs: none — <why>". -->
Hoàn thành đầy đủ 2 module mới (`leave` và `attendance` — phần ca làm, lịch nghỉ, ngày lễ, gán ca) cùng giao diện và dữ liệu mẫu:
- **Backend (`vn.hrmpig.leave`, `vn.hrmpig.attendance`):** Migration `V202612121000__leave_policy_and_balances.sql` (`lv_policy`, `lv_balance`, `lv_adjustment`) và `V202612121030__attendance_schedules.sql` (`att_shift`, `att_holiday`, `att_shift_assignment` với GiST exclusion chống chồng ngày) đều bật RLS; `LeaveCalculator` tính thâm niên, cộng dồn 0.5 ngày/tháng, ưu tiên trừ phép tồn trước hạn và xoá phép tồn về 0 sau hạn; `LeaveBalancePortAdapter` (`@Primary`) thay `DefaultLeaveBalance` tạm cho `workflow`; `ShiftScheduleResolver` & `WorkCalendarCalculator` giải ca theo ưu tiên Nhân viên > Đơn vị > Đơn vị cha, gán lượt chấm ca qua đêm và tính công chuẩn tháng; mở rộng `EmployeeFacade` (`EmployeeSummary`) và `OrganizationFacade` (`weeklyDaysOff`, `lockCompany`); `AttendanceDevSeed` + `LeavePolicyService` seed dữ liệu mẫu.
- **API & Frontend:** Cập nhật `docs/api/openapi.yaml` + sinh lại `schema.d.ts`; thêm `/shifts` (3 tab: Ca làm, Lịch nghỉ & ngày lễ, Gán ca) và `/leave-balances` (Chính sách phép, Quỹ phép, Điều chỉnh thủ công kèm lý do và lịch sử) trong menu `Chấm công & phép`, i18n `vi`/`en`, chặn double-submit bằng `useRef` đồng bộ.
- **Xác minh:** `LeaveCalculatorTest`, `ShiftScheduleResolverTest`, `WorkCalendarCalculatorTest`, `LeaveIntegrationTest`, `AttendanceScheduleIntegrationTest`, `DevSeedIntegrationTest`, toàn bộ test `workflow`, `ModularityTest`, `ArchitectureTest`, `kit-ci api` (`Spectral` + `oasdiff`), `attendance.test.tsx`, `leave.test.tsx`, `layout.test.tsx`, `paths.test.ts`, và toàn bộ `kit-run check` đều xanh.

| Doc | Change |
|---|---|
| Module docs | `docs/modules/leave.md`, `docs/modules/attendance.md` |
| Data model | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Traceability | `docs/ba/RTM.md`, `docs/qa/TASK-032.md` |
| Rules | `.agent/rules/project/modules.md` |

## Risks / rollback notes

## Progress log
- 2026-12-12 14:34 — finished, PR to develop
- 2026-12-12 14:30 — finished, PR to develop
- 2026-12-12 14:26 — checkpoint cp-8: Record TASK-032 sharded code review
- 2026-12-12 14:26 — Review: BLOCKER 0 · MAJOR 0 · MINOR 6 (4 fixed: LeaveBalanceService companyId filter, AdjustHistory ErrorAlert, ScheduleTab Tooltip, AssignmentsTab unit name; 2 deferred) — by sharded code-reviewer [code 8f0cd2c0cae8]
- 2026-12-12 14:25 — checkpoint cp-7: Remove unused useEffect in AdjustModal
- 2026-12-12 14:24 — checkpoint cp-6: Fix review MINORs/NITs (company filter, AdjustHistory error alert, Tooltip, unit name, module index)
- 2026-12-12 14:22 — checkpoint cp-5: Slice 5: DevSeed, module docs, data model, RTM, and QA test plan
- 2026-12-12 14:18 — checkpoint cp-4: Slice 4: attendance and leave frontend pages and tests
- 2026-12-12 10:35 — checkpoint cp-3: Slice 3: OpenAPI 3.1 contract and generated client types for leave and attendance
- 2026-12-12 10:33 — checkpoint cp-2: Slice 2: attendance shifts, weekly days off, holidays, shift assignments, and calculators
- 2026-12-12 10:26 — checkpoint cp-1: Slice 1: leave module policy, balances, manual adjustments, and LeaveBalancePort
- 2026-12-12 10:13 — Plan approved by Tùng Nguyễn
- 2026-12-12 09:44 — started on feature/TASK-032-ca-lam-ngay-nghi-tuan-ngay-le-gan-ca-chi (base: develop @ d211880)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
