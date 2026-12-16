---
id: TASK-074
title: Lương: công thức AST, chạy thử và BH thuế
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G4
change: 
depends_on: []
assignee:
branch: feature/TASK-074-luong-cong-thuc-ast-chay-thu-va-bh-thue
worktree: ../HRM-TASK-074
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 17:20
started: 2026-12-16
done: 2026-12-16
---
# TASK-074 — Lương: công thức AST, chạy thử và BH thuế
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
Dựng nền tảng module `payroll` (M2, E7) theo ranh giới đã khai báo ở `.agent/rules/project/modules.md` (`shared`, `audit`, `organization`, `identity`, `employee`, `workflow`, `attendance`):
1. **Bộ máy công thức lương trên cây AST JSON (`pay_formula_set`, ADR-0007):** tự viết lexer, parser biểu thức sang cây AST lưu dạng `jsonb` có phiên bản, kiểm tra biến/khoản hợp lệ kèm vị trí lỗi, phát hiện tham chiếu vòng bằng DFS + sắp xếp thứ tự đánh giá bằng thuật toán Kahn, và tính toán bằng `BigDecimal` (scale 4 trung gian, làm tròn `round` hoặc tới đồng `HALF_UP`).
2. **Chạy thử công thức (`US-31`):** cho HR chọn nhân viên, tháng và chạy thử bảng công thức đang dùng hoặc bản nháp chưa lưu; hiển thị giá trị từng khoản cùng các biến đầu vào và nguồn dữ liệu, hoàn toàn chỉ đọc (`readOnly = true`), không sinh kỳ lương hay phiếu lương.
3. **Cấu hình hệ số làm thêm giờ (`BR-27`, `pay_overtime_rate`):** mặc định 150% ngày thường / 200% ngày nghỉ hằng tuần / 300% ngày lễ theo Bộ luật Lao động 2019, cấu hình theo công ty.
4. **Bảng bảo hiểm, mức trần, biểu thuế TNCN luỹ tiến và giảm trừ gia cảnh theo ngày hiệu lực (`US-32`, `BR-28`, `pay_tax_table`):** không viết cứng số liệu luật trong code; kiểm chồng bậc biểu thuế khi lưu; tra bảng hiệu lực tại tháng của kỳ lương.

Khảo sát hiện trạng trên mã nguồn:
- `backend/src/main/java/vn/hrmpig/payroll/` chưa tồn tại trên đĩa (module mới đầu tiên của phần Lương).
- `backend/src/main/java/vn/hrmpig/identity/Feature.java` đã có sẵn `Feature.PAYROLL`; `RoleTemplate.java` đã gán đủ quyền `PAYROLL` (`VIEW, CREATE, UPDATE, DELETE, APPROVE`) cho `ADMIN` và `HR`, không gán cho `MANAGER` và `EMPLOYEE`.
- `backend/src/main/java/vn/hrmpig/workflow/internal/service/ApproverResolver.java` (`Conditions`) chỉ hỗ trợ so sánh đơn 1 trường (`ConditionOperator`) cho tuyến duyệt, không có parser biểu thức hay cây JSON AST → `payroll` tự dựng bộ máy AST chuẩn theo `ADR-0007`.
- `backend/src/main/java/vn/hrmpig/attendance/AttendanceFacade.java` hiện mới có `resolveShift`, `resolvePunchWorkDate`, `standardWorkdays(companyId, month)`; dữ liệu công tháng đã nằm ở `att_timesheet` + `att_timesheet_day` (`TimesheetService`, `TimesheetViews`, `MonthTotals`) và `att_rule` (`AttendanceRule`) đã có cấu hình `ot_rate_*` phục vụ tính `overtimeWeightedHours` trong bảng công.
- `backend/src/main/java/vn/hrmpig/employee/EmployeeFacade.java` cung cấp `summary(employeeId)` và `activeEmployees(companyId)`; `OrganizationFacade.java` cung cấp `groupId()`, `lockCompany(companyId)`.
- `backend/src/main/java/vn/hrmpig/shared/`: `CompanyScopedEntity` (`BaseEntity` + `groupId` + `companyId` + `@Version` + Hibernate `@Filter`), `BusinessException(ErrorCode, detail, properties)` và `GlobalExceptionHandler` hỗ trợ trả RFC 9457 kèm thuộc tính JSON tùy biến (`startOffset`, `endOffset`, `cycle`, `itemCode`), `DevSeedStep`.
- `frontend/src/shared/ui/`: đã có `MoneyInput.tsx`, `money.ts` (`formatVnd`), `EmployeeSelect.tsx`, `useNotify.ts`, `useConfirm.ts`; `frontend/src/shared/paths.ts` + `app/__tests__/paths.test.ts` ép mọi segment URL phải khớp resource trong `docs/api/openapi.yaml` hoặc `UI_WORDS`.

Source: US-30 (`docs/ba/stories/US-30-cau-hinh-khoan-luong-va-cong-thuc.md`), US-31 (`docs/ba/stories/US-31-chay-thu-cong-thuc-luong.md`), US-32 (`docs/ba/stories/US-32-bang-bao-hiem-va-thue-tncn-theo-ngay-hieu-luc.md`), UC-19 (`docs/ba/use-cases/UC-19-cau-hinh-cong-thuc-luong.md`), BR-26, BR-27, BR-28, FR-40, FR-41, FR-42 (`docs/ba/REQUIREMENTS.md`); ADR-0007 (`docs/adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md`); `docs/architecture/SOLUTION.md` (§7b), `docs/architecture/data-model.md`, `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

## 2. Clarifications
- [x] Actor & permission — Ai được xem/sửa: người dùng đã đăng nhập có quyền theo công ty trên `Feature.PAYROLL` (`RoleTemplate.ADMIN`, `RoleTemplate.HR` mặc định có đủ quyền). `PAYROLL:VIEW` xem công thức/bảng BH-thuế/OT và chạy thử (khi chạy thử nhân viên X, kiểm tra thêm `CallerAccess.reaches(companyId, emp.unitId(), emp.accountId())` theo `BR-02`); `PAYROLL:UPDATE` lưu phiên bản công thức mới, khôi phục phiên bản cũ, cập nhật hệ số OT, sửa bảng BH/thuế; `PAYROLL:CREATE` tạo bảng BH/thuế mới; `PAYROLL:DELETE` xoá bảng BH/thuế. Thiếu quyền → `403`, chưa đăng nhập → `401`, sai công ty → `404` qua RLS.
- [x] Data & validation —
  - `pay_formula_set`: danh sách khoản theo thứ tự hiển thị (`1..N`). Mỗi khoản gồm: `code` (`^[a-z][a-z0-9_]{1,49}$`, duy nhất trong bảng, không trùng tên biến hệ thống hay từ khoá hàm `min/max/round/if/pit/and/or`), `name` (bắt buộc, `1..150` ký tự), `kind` (`TAXABLE_INCOME | NON_TAXABLE_INCOME | DEDUCTION`), `displayOrder` (`>= 1`), `expression` (`1..1000` ký tự, parse thành `ast` JSON).
  - Phép toán & hàm cho phép trong AST (`BR-26`, `ADR-0007`): `+`, `-` (hai ngôi/một ngôi), `*`, `/`, ngoặc `(...)`, `min(a, b, ...)`, `max(a, b, ...)`, `round(x)` / `round(x, scale)` (`scale` nguyên `0..4`, mặc định `0`), `if(cond, a, b)` (điều kiện hỗ trợ `>`, `>=`, `<`, `<=`, `=`, `==`, `!=`, `<>`, `&&`/`and`, `||`/`or`), và hàm tra biểu thuế luỹ tiến `pit(thu_nhap_tinh_thue)`.
  - Hệ thống biến cho phép khi cấu hình & chạy thử (`SystemVariables`):
    - Nhóm hồ sơ lương (từ `pay_employee_salary` ở `TASK-075`; trong `TASK-074` nhận qua `variableOverrides` trên màn hình chạy thử hoặc mặc định `0` nếu bỏ trống): `luong_co_ban`, `luong_dong_bh`, `phu_cap`, `phu_cap_khong_chiu_thue`, `so_nguoi_phu_thuoc`, `thuong`, `khau_tru_khac`.
    - Nhóm công & làm thêm giờ (tự nạp từ `AttendanceFacade.employeeMonthSummary` nếu kỳ đã lập bảng công; nếu chưa lập bảng công thì `cong_chuan = AttendanceFacade.standardWorkdays(companyId, month)` và các biến còn lại mặc định `0`; người dùng có thể nhập/ghi đè tay trong `variableOverrides` khi chạy thử `US-31`): `cong_chuan`, `cong_thuc_te`, `cong_huong_luong`, `cong_phep`, `cong_le`, `cong_khong_luong`, `so_phut_di_muon`, `so_phut_ve_som`, `gio_lam_them_ngay_thuong`, `gio_lam_them_ngay_nghi`, `gio_lam_them_ngay_le`.
    - Nhóm cấu hình hiệu lực tại tháng chạy thử (nạp từ `pay_overtime_rate` và `pay_tax_table` có hiệu lực tại tháng; cho phép xem/ghi đè trong chạy thử): `he_so_ot_ngay_thuong`, `he_so_ot_ngay_nghi`, `he_so_ot_ngay_le`, `ty_le_bhxh_nld`, `ty_le_bhyt_nld`, `ty_le_bhtn_nld`, `tran_bhxh_bhyt`, `tran_bhtn`, `giam_tru_ban_than`, `giam_tru_phu_thuoc`.
  - `pay_tax_table`: `tableType` (`INSURANCE | PIT_BRACKET | FAMILY_DEDUCTION`), `effectiveFrom` (`LocalDate`, duy nhất theo `(company_id, table_type, effective_from)`). `INSURANCE`: tỷ lệ `0..100` (%), mức trần `>= 0` (VND) cho BHXH, BHYT, BHTN. `PIT_BRACKET`: bậc tăng dần không chồng nhau (`next.fromAmount >= prev.toAmount`, tiếp giáp `==` hợp lệ, chồng `<` báo lỗi; không hở khoảng `>`), bậc đầu bắt đầu từ `0`, chỉ bậc cuối được phép `toAmount = null`, thuế suất `0..100` (%). `FAMILY_DEDUCTION`: `selfDeduction >= 0`, `dependentDeduction >= 0`.
  - `pay_overtime_rate`: `weekdayRate` (mặc định 150), `weeklyOffRate` (mặc định 200), `holidayRate` (mặc định 300), giới hạn `100..1000` (%).
- [x] Edge cases — Biểu thức rỗng/vượt 1000 ký tự, độ sâu ngoặc > 32, > 100 khoản/bảng; tự tham chiếu `A = A + 1` hoặc vòng nhiều bước `A -> B -> C -> A`; chia cho 0 khi đánh giá (trừ nhánh không chọn của `if` do short-circuit); bảng công thức chưa có phiên bản nào (EmptyState); tháng chạy thử chưa có bảng công hoặc công ty chưa có bảng BH/thuế (chỉ đòi bảng BH/thuế khi công thức thực sự tham chiếu `pit(...)` hoặc biến BH/thuế); đồng thời 2 HR lưu phiên bản công thức hoặc sửa cùng bảng thuế/OT.
- [x] Errors — RFC 9457 `application/problem+json` kèm `PayrollErrorCode`:
  - `422 PAYROLL_FORMULA_SYNTAX_ERROR` (kèm `itemCode`, `startOffset`, `endOffset`)
  - `422 PAYROLL_FORMULA_UNKNOWN_FUNCTION` (kèm `itemCode`, `function`, `startOffset`, `endOffset`)
  - `422 PAYROLL_FORMULA_UNKNOWN_VARIABLE` (kèm `itemCode`, `variable`, `startOffset`, `endOffset` — AC3)
  - `422 PAYROLL_FORMULA_CYCLE` (kèm `cycle: [...]` — AC2)
  - `422 PAYROLL_FORMULA_DUPLICATE_CODE` / `PAYROLL_FORMULA_RESERVED_CODE`
  - `422 PAYROLL_DIVISION_BY_ZERO` (kèm `itemCode`)
  - `422 PAYROLL_TAX_BRACKET_OVERLAP` / `PAYROLL_TAX_BRACKET_GAP` / `PAYROLL_TAX_BRACKET_INVALID` (AC7)
  - `422 PAYROLL_TAX_TABLE_MISSING` (kèm `tableType`, `month`)
  - `409 COMMON_CONFLICT` / `PAYROLL_TAX_TABLE_DUPLICATE_DATE` (stale version hoặc trùng ngày hiệu lực)
  - `404 COMMON_NOT_FOUND` (phiên bản/bảng thuế không tồn tại hoặc thuộc công ty khác).
- [x] Numbers — Mỗi công ty có 1–50 khoản lương, độ sâu AST ≤ 32, chạy thử 1 nhân viên < 50 ms; trang lịch sử phiên bản phân trang `Pageable` (`size <= 100`); tiền lưu `BigDecimal` VND scale 0 (`numeric(18,0)`), tính trung gian scale 4 `RoundingMode.HALF_UP` (ADR-0007).
- [x] State — `pay_formula_set` là bất biến theo phiên bản (`active = true` duy nhất mỗi công ty; lưu mới hoặc khôi phục tạo `versionNumber = max + 1` và hạ bản cũ xuống `active = false`). `pay_tax_table` tra theo tháng `M`: bản ghi có `effective_from <= M.atEndOfMonth()` với `effective_from` lớn nhất (AC6). Chạy thử hoàn toàn không có trạng thái lưu trữ (`readOnly = true`, AC5).
- [x] Integrations — `payroll` gọi `OrganizationFacade` (`groupId()`, `lockCompany`), `EmployeeFacade` (`summary(employeeId)`), `AttendanceFacade` (`standardWorkdays`, `employeeMonthSummary`), `CurrentAccess` / `CurrentTenant`. Không tạo bảng hay ghi dữ liệu sang module khác. Cung cấp `PayrollFacade` cho `TASK-075` và `TASK-076` (lấy công thức active, đánh giá bảng công thức, tra bảng BH/thuế/giảm trừ và hệ số OT hiệu lực theo tháng).
- [x] Scope — Không làm hồ sơ lương nhân viên `pay_employee_salary` và nhập Excel đầu kỳ (`TASK-075`), không làm kỳ lương/duyệt-chốt/xuất file ngân hàng/phiếu lương (`TASK-076`). Bảng công thức không ghi đè `att_rule` của `attendance`; `payroll` quản lý cấu hình OT `pay_overtime_rate` riêng theo `PAYROLL:UPDATE`.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Kiểu bộ máy công thức lương (tree vs SpEL) | Bộ máy tự viết: parse biểu thức chữ sang cây AST JSON, kiểm tra biến/vòng DFS + Kahn, tính `BigDecimal` scale 4 | Tùng Nguyễn, 2026-12-08 (ADR-0007) |
| 2 | Cách tính chạy thử khi `pay_employee_salary` chưa có ở `TASK-074` | Nạp biến công từ `AttendanceFacade` (nếu có bảng công) + mặc định `cong_chuan = standardWorkdays`, kết hợp `variableOverrides` nhập tay trên UI cho các biến lương (`luong_co_ban`, `luong_dong_bh`, `phu_cap`, `so_nguoi_phu_thuoc`…) | Theo `TASK-074` & `TASK-075` (`ROADMAP.md`, 2026-12-16) |
| 3 | Hỗ trợ hàm tích hợp `pit(thu_nhap_tinh_thue)` trong công thức ngoài `+ − × ÷ min max round if` | CONFIRMED: đồng ý hỗ trợ thêm `pit(thu_nhap_tinh_thue)` đọc biểu thuế `PIT_BRACKET` hiệu lực tại tháng (`US-32`) | Tùng Nguyễn, 2026-12-16 |
| 4 | Tách `pay_overtime_rate` riêng trong `payroll` thay vì sửa chung `att_rule` | CONFIRMED: đồng ý tách `pay_overtime_rate` trong `payroll` dưới quyền `PAYROLL:UPDATE` (mặc định 150/200/300%) | Tùng Nguyễn, 2026-12-16 |
| 5 | Chặn khoảng hở biểu thuế TNCN và yêu cầu bậc đầu từ `0` | CONFIRMED: đồng ý chặn cả khoảng hở (`next.from > prev.to`) và yêu cầu bậc đầu từ `0`, ngoài chặn chồng bậc (`AC7`) | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
- [x] AC1 — Given biến "luong_co_ban", "cong_thuc_te", "cong_chuan" When tôi tạo khoản "Lương theo công" = luong_co_ban / cong_chuan * cong_thuc_te và lưu Then bảng công thức có phiên bản mới chứa khoản đó
- [x] AC2 — Given khoản A = B + 1 và khoản B = A * 2 When tôi lưu Then hệ thống báo tham chiếu vòng giữa A và B và không lưu (negative)
- [x] AC3 — Given tôi dùng biến "thuong_tet" chưa tồn tại When tôi lưu Then hệ thống báo biến không tồn tại tại vị trí lỗi (negative)
- [x] AC4 — Given nhân viên X có lương cơ bản 10.000.000, công chuẩn 23, công thực tế 20 When tôi chạy thử khoản "Lương theo công" Then kết quả hiển thị 8.695.652 kèm các biến đầu vào
- [x] AC5 — Given kết quả chạy thử When tôi rời màn hình Then không có kỳ lương hay phiếu lương nào được tạo (negative)
- [x] AC6 — Given bảng giảm trừ gia cảnh hiệu lực từ 01/01 và một bảng mới hiệu lực từ 01/07 When lập kỳ lương tháng 6 và tháng 7 Then tháng 6 dùng bảng cũ, tháng 7 dùng bảng mới
- [x] AC7 — Given tôi nhập biểu thuế có hai bậc chồng khoảng thu nhập When lưu Then hệ thống báo bậc chồng nhau (negative)

## Out of scope
- Hồ sơ thông tin lương nhân viên và nhập Excel dữ liệu đầu kỳ (thuộc `TASK-075`).
- Lập, duyệt, chốt kỳ lương, xuất file ngân hàng và xem phiếu lương (thuộc `TASK-076`).

## 3. Solution
### Approach
1. **Lược đồ DB (`V202612161700__payroll_formula_and_tax.sql`):**
   - `pay_formula_set`: `id uuid PK`, `group_id uuid`, `company_id uuid`, `version_number int not null`, `active boolean not null`, `schema_version int not null default 1`, `note varchar(500)`, `created_by_name varchar(200)`, `items jsonb not null`, cột audit/version của `BaseEntity`. Ràng buộc: `unique (company_id, version_number)` và partial unique `uq_pay_formula_set_active on (company_id) where active = true`.
   - `pay_tax_table`: `id uuid PK`, `group_id uuid`, `company_id uuid`, `table_type varchar(30) check in ('INSURANCE','PIT_BRACKET','FAMILY_DEDUCTION')`, `effective_from date not null`, `note varchar(500)`, `payload jsonb not null`, cột audit/version. Ràng buộc `unique (company_id, table_type, effective_from)`, index `(company_id, table_type, effective_from desc)`.
   - `pay_overtime_rate`: `id uuid PK`, `group_id uuid`, `company_id uuid`, `weekday_rate int not null default 150 check (100..1000)`, `weekly_off_rate int not null default 200 check (100..1000)`, `holiday_rate int not null default 300 check (100..1000)`, `unique (company_id)`, cột audit/version.
   - Bật `ENABLE ROW LEVEL SECURITY` + `FORCE ROW LEVEL SECURITY` dùng `app_company_visible(group_id, company_id)` trên cả 3 bảng `pay_*`.

2. **Bộ máy công thức AST thuần (`vn.hrmpig.payroll.internal.service.formula`):**
   - `SystemVariables`: danh sách hằng bất biến các biến hệ thống được phép (`code`, `label`, `group`, `unit`, `valueKind`).
   - `FormulaLexer` + `FormulaParser`: parser đệ quy xuống (recursive descent) tạo `FormulaNode` sealed interface (`NumberNode`, `VariableNode`, `UnaryNegNode`, `BinaryNode`, `CompareNode`, `LogicalNode`, `CallNode`), giữ `[startOffset, endOffset]` cho từng node để báo lỗi chính xác ký tự (AC3). Giới hạn `expression <= 1000` ký tự, độ sâu AST `<= 32`.
   - `FormulaSetValidator`: kiểm mã duy nhất & không đụng biến hệ thống/từ khoá, kiểm biến tham chiếu (biến hệ thống hoặc mã khoản trong cùng bảng), chạy **DFS 3 màu** phát hiện mọi vòng tham chiếu (tự tham chiếu / vòng chéo) trả đúng danh sách `cycle` (AC2), rồi chạy **Kahn topological sort** (ưu tiên `displayOrder` khi cùng bậc vào = 0) để ra thứ tự đánh giá tiền định `evaluationOrder`.
   - `FormulaEvaluator`: đánh giá theo `evaluationOrder` bằng `BigDecimal` (`scale = 4, RoundingMode.HALF_UP` cho phép chia trung gian; `if` đánh giá ngắn mạch theo điều kiện; `round(x, scale)` làm tròn `HALF_UP`; `pit(x)` gọi `TaxCalculator`; bắt chia cho 0 thành `BusinessException`). Giá trị mỗi khoản lưu trung gian ở scale 4 cho khoản sau dùng lại, và trả `amount = raw.setScale(0, RoundingMode.HALF_UP)` (đáp ứng `10.000.000 / 23 * 20 = 8.695.652` ở AC4).

3. **Máy tính bảo hiểm / thuế / OT và `AttendanceFacade`:**
   - `TaxCalculator` (pure class trong `payroll/internal/service/tax/`): kiểm tra hợp lệ `INSURANCE`, `FAMILY_DEDUCTION`, `PIT_BRACKET` (bắt buộc bậc đầu từ `0`, các bậc sắp xếp tăng dần, không chồng `next.from < prev.to` → `PAYROLL_TAX_BRACKET_OVERLAP`, không hở `next.from > prev.to` → `PAYROLL_TAX_BRACKET_GAP`, chỉ bậc cuối `to == null`), tính thuế TNCN luỹ tiến từng phần theo từng bậc bằng `BigDecimal`.
   - Mở rộng `AttendanceFacade` (đã là dependency hợp lệ của `payroll` trong `modules.md`): thêm `Optional<EmployeeTimesheetSummary> employeeMonthSummary(UUID companyId, UUID employeeId, YearMonth month)` đọc `att_timesheet` + `att_timesheet_day` của nhân viên trong tháng, phân tách `overtimeWeekdayHours`, `overtimeWeeklyOffHours`, `overtimeHolidayHours` theo loại ngày (lễ / nghỉ tuần / ngày thường) như `TimesheetViews.totals`.
   - `PayrollFacade` + `PayrollFacadeImpl` (giao tiếp sang `TASK-075`/`TASK-076`): tra bảng BH/thuế hiệu lực tại tháng (`effective_from <= month.atEndOfMonth()`), lấy hệ số OT hiệu lực, lấy bảng công thức active và đánh giá bảng công thức cho một nhân viên.
   - `PayrollDevSeed` (`@DevSeedOnly`, `order = 60`): seed 1 bảng công thức mẫu, 3 bảng BH/thuế/giảm trừ hiệu lực đầu năm và hệ số OT mặc định cho công ty demo.

4. **API contract & Controllers (`vn.hrmpig.payroll.internal.controller`):**
   - `/companies/{companyId}/payroll-variables` (`GET`, `PAYROLL:VIEW`)
   - `/companies/{companyId}/payroll-formula-sets` (`GET` danh sách phiên bản phân trang, `POST` lưu phiên bản mới)
   - `/companies/{companyId}/payroll-formula-sets/active` (`GET`)
   - `/companies/{companyId}/payroll-formula-sets/{formulaSetId}` (`GET`, `POST .../restore`)
   - `/companies/{companyId}/payroll-formula-sets/dry-run` (`POST`, `@Transactional(readOnly = true)`)
   - `/companies/{companyId}/payroll-tax-tables` (`GET`, `POST`), `/companies/{companyId}/payroll-tax-tables/effective` (`GET ?month=YYYY-MM`), `/companies/{companyId}/payroll-tax-tables/{tableId}` (`PUT`, `DELETE`)
   - `/companies/{companyId}/payroll-overtime-rates` (`GET`, `PUT`)

5. **Frontend (`frontend/src/features/payroll/`):**
   - URL trong `shared/paths.ts` khớp 100% resource OpenAPI: `/payroll-formula-sets`, `/payroll-formula-sets/dry-run`, `/payroll-tax-tables`.
   - `FormulaSetsPage`: bảng khoản lương (thêm/sửa/xoá/đổi thứ tự bằng nút bấm và kéo-thả WCAG 2.5.7), `FormulaEditor` gợi ý biến & hàm, highlight chính xác `[startOffset, endOffset]` khi lỗi cú pháp/biến, Drawer lịch sử phiên bản & khôi phục.
   - `FormulaDryRunPage`: chọn nhân viên (`EmployeeSelect`), tháng, chỉnh/nhập biến đầu vào (`MoneyInput` cho tiền, `InputNumber` cho công/giờ/số người phụ thuộc) kèm nhãn nguồn dữ liệu (`Bảng công` / `Nhập tay` / `Cấu hình`), bảng kết quả từng khoản + biến đã dùng, banner cảnh báo không lưu dữ liệu.
   - `TaxTablesPage`: 4 tab (`Bảo hiểm & mức trần`, `Biểu thuế TNCN`, `Giảm trừ gia cảnh`, `Hệ số làm thêm giờ`) + bộ tra nhanh "Bảng hiệu lực tại tháng" để kiểm chứng trực quan theo `US-32`.

### Alternatives considered
- **SpEL / JEXL so với bộ máy AST tự viết:** Loại SpEL/JEXL vì có nguy cơ gọi class Java tuỳ ý khi công thức do HR nhập, khó tách lỗi theo vị trí ký tự và giải thích biến đầu vào từng bước — theo `ADR-0007`, tự viết parser + cây JSON AST an toàn tuyệt đối và kiểm thử được bằng bảng/thuộc tính.
- **Tách bảng `pay_formula_item` quan hệ so với lưu `items jsonb` trong `pay_formula_set`:** Chọn `items jsonb` ngay trong `pay_formula_set` (kèm `schema_version`) theo `docs/architecture/data-model.md` §Decisions ("bảng công thức lương: `jsonb` có `schema_version`") và pattern `@ColumnTransformer(write = "?::jsonb")` + `JsonMapper` đã chạy ổn ở `AttendanceRule.java` — mỗi phiên bản công thức bất biến tự chứa toàn bộ khoản và cây AST, đọc 1 query không N+1, snapshot sang `pay_run` ở `TASK-076` đơn giản và không lo trôi dữ liệu.
- **Sửa chung `att_rule` cho hệ số OT so với `pay_overtime_rate` trong `payroll`:** `att_rule` thuộc module `attendance` (quyền `ATTENDANCE:UPDATE`); `modules.md` cấm module khác ghi bảng của `attendance` và `backend.md §1` hạn chế ghi chéo qua facade. Tạo `pay_overtime_rate` riêng trong `payroll` (mặc định 150/200/300%, quyền `PAYROLL:UPDATE`) giữ toàn vẹn ranh giới module và quyền riêng giữa Chấm công và Lương, đồng thời vẫn đọc công/giờ OT theo loại ngày từ `AttendanceFacade`.

### Touches
- **Backend — `attendance` (public read extension):**
  - `backend/src/main/java/vn/hrmpig/attendance/AttendanceFacade.java`
  - `backend/src/main/java/vn/hrmpig/attendance/EmployeeTimesheetSummary.java` (mới)
  - `backend/src/main/java/vn/hrmpig/attendance/internal/service/AttendanceFacadeImpl.java`
  - `backend/src/main/java/vn/hrmpig/attendance/internal/service/timesheet/TimesheetService.java` (hoặc helper đọc summary 1 nhân viên theo tháng)
- **Backend — `payroll` (module mới):**
  - `backend/src/main/resources/db/migration/V202612161700__payroll_formula_and_tax.sql`
  - `backend/src/main/java/vn/hrmpig/payroll/{package-info.java,PayrollFacade.java,*}`
  - `backend/src/main/java/vn/hrmpig/payroll/internal/{entity,repository,dto,mapper,controller,service}/**`
  - `backend/src/main/java/vn/hrmpig/payroll/internal/service/formula/{SystemVariables,FormulaLexer,FormulaParser,FormulaNode,FormulaSetValidator,FormulaEvaluator}.java`
  - `backend/src/main/java/vn/hrmpig/payroll/internal/service/tax/TaxCalculator.java`
  - `backend/src/test/java/vn/hrmpig/payroll/**`
- **API & Frontend:**
  - `docs/api/openapi.yaml` + `frontend/src/shared/api/schema.d.ts` (sinh qua `kit-run apigen`)
  - `frontend/src/shared/paths.ts`, `frontend/src/app/{navigation.ts,router.tsx}`, `frontend/src/shared/i18n/{vi.ts,en.ts}`
  - `frontend/src/features/payroll/{index.ts,api/*,components/*,pages/*,__tests__/*}`
  - `frontend/e2e/payroll.spec.ts` (hoặc file e2e tương ứng cấu trúc `frontend/e2e`)
- **Docs (bước 7 khi implement):** `docs/modules/payroll.md`, `docs/architecture/data-model.md`, `docs/architecture/ui-design-system.md` (cập nhật trạng thái `FormulaEditor` từ planned → built), `docs/ba/RTM.md`.

### Risks
- **Độ chính xác làm tròn `BigDecimal` khi nhiều khoản tham chiếu chéo (`NFR-08`):** Nếu làm tròn về scale 0 ngay ở khoản trung gian (vd đơn giá ngày `luong_co_ban / cong_chuan`), kết quả khoản sau bị sai lệch vài đồng. *Giảm nhẹ:* giữ trung gian `scale = 4, HALF_UP` trong `EvaluationContext` cho các khoản tham chiếu sau trừ khi công thức gọi tường minh `round(...)`; chỉ làm tròn đồng (`scale = 0, HALF_UP`) ở đầu ra cuối mỗi khoản, và kiểm bằng bộ test bảng + đối chiếu AC4 (`10.000.000 / 23 * 20 = 8.695.652`).
- **Tấn công DoS qua biểu thức lồng sâu hoặc công thức quá dài:** *Giảm nhẹ:* chặn ngay ở parser (`expression <= 1000` ký tự, token `<= 256`, độ sâu đệ quy `<= 32`, tối đa `100` khoản/bảng), không bao giờ dùng regex backtracking phức tạp hay reflection.
- **Lệch cấu trúc `openapi.yaml` hoặc route vi phạm `paths.test.ts`:** *Giảm nhẹ:* cập nhật `openapi.yaml` contract-first trước controller, chạy `kit-run api` (Spectral) + `kit-run apigen` + `paths.test.ts` ngay ở slice API/Frontend.
- **Vượt ngân sách checkpoint 500 LOC/lần:** *Giảm nhẹ:* chia thành 5 lát cắt nhỏ gọn (≤ 450 LOC/slice), kiểm tra `kit-run check` và checkpoint sau từng slice.

### Slices
1. **Slice 1 — Schema, khung module `payroll` và bộ máy AST thuần (`formula/`):** Migration `V202612161700__payroll_formula_and_tax.sql`, `package-info.java`, `PayrollErrorCode`, entities + repositories, `SystemVariables`, `FormulaLexer`, `FormulaParser`, `FormulaNode`, `FormulaSetValidator` (DFS + Kahn), `FormulaEvaluator`; viết & chạy fail→pass `FormulaParserTest`, `FormulaValidatorTest`, `FormulaEvaluatorTest`, `FormulaPropertyTest`.
2. **Slice 2 — Máy tính BH/thuế/OT, mở rộng `AttendanceFacade`, `PayrollFacade`, services & seed:** `TaxCalculator` + `TaxCalculatorTest`, `AttendanceFacade.employeeMonthSummary` + implementation trong `attendance`, `PayrollGuard`, `FormulaSetService`, `DryRunService`, `TaxTableService`, `OvertimeRateService`, `PayrollFacade` + `PayrollFacadeImpl`, `PayrollDevSeed`, kèm unit tests (`TaxCalculatorTest`, `FormulaSetServiceTest`, `DryRunServiceTest`), `ModularityTest`, `ArchitectureTest`.
3. **Slice 3 — OpenAPI contract, controllers & integration/RLS tests:** Cập nhật `docs/api/openapi.yaml` (`kit-run api`, `kit-run apigen`), DTOs & controllers (`FormulaSetController`, `TaxTableController`, `OvertimeRateController`), viết & chạy `PayrollRepositoryIT` (Testcontainers PostgreSQL + RLS cross-company), `*ControllerTest`, `PayrollIntegrationTest` (cover trọn AC1–AC7).
4. **Slice 4 — Frontend: Trình soạn công thức & Chạy thử (`FormulaSetsPage`, `FormulaDryRunPage`):** Thêm `paths.ts`, `navigation.ts`, `router.tsx`, `i18n/{vi,en}.ts`, `features/payroll/api/*`, `FormulaEditor` (gợi ý biến/hàm + highlight lỗi vị trí), `FormulaSetsPage` (lưu phiên bản, lịch sử, khôi phục), `FormulaDryRunPage` (chọn nhân viên/tháng, biến đầu vào & kết quả không lưu); test Vitest + MSW + `paths.test.ts`.
5. **Slice 5 — Frontend: Bảo hiểm/Thuế/OT (`TaxTablesPage`), E2E + axe & living docs:** `TaxTablesPage` (4 tab BH/thuế/giảm trừ/OT + tra cứu hiệu lực theo tháng), Vitest component tests, Playwright E2E + axe scan (light & dark mode) cho AC1–AC7, cập nhật living docs (`docs/modules/payroll.md`, `docs/architecture/data-model.md`, `docs/architecture/ui-design-system.md`, `docs/ba/RTM.md`).

## 4. Test plan
Xem chi tiết ca kiểm thử cho toàn bộ AC1–AC7, biên, bảo mật/RLS, đồng thời và test thuộc tính AST tại [docs/qa/TASK-074.md](../../docs/qa/TASK-074.md).

## 5. Implementation steps
1. Thực hiện **Slice 1**: viết migration `V202612161700__payroll_formula_and_tax.sql`, khung module `payroll`, bộ máy AST (`FormulaLexer`, `FormulaParser`, `FormulaSetValidator`, `FormulaEvaluator`) theo TDD (viết test fail trước rồi implement cho đến khi xanh), chạy `kit-run check` + checkpoint.
2. Thực hiện **Slice 2**: viết `TaxCalculator` + test, mở rộng `AttendanceFacade.employeeMonthSummary`, hoàn thiện các service, `PayrollGuard`, `PayrollFacade`, `PayrollDevSeed`, kiểm `ModularityTest` + `ArchitectureTest` + `kit-run check` + checkpoint.
3. Thực hiện **Slice 3**: cập nhật `docs/api/openapi.yaml` (`kit-run api`, `kit-run apigen`), cài controller + DTO, viết và chạy xanh `PayrollRepositoryIT` (RLS), `PayrollIntegrationTest` (AC1–AC7), `kit-run check` + checkpoint.
4. Thực hiện **Slice 4**: dựng điều hướng/i18n, `FormulaEditor`, `FormulaSetsPage`, `FormulaDryRunPage`, test Vitest/MSW + `paths.test.ts`, chạy `kit-run check` + checkpoint.
5. Thực hiện **Slice 5**: dựng `TaxTablesPage` (BH/thuế/giảm trừ/OT), test Vitest + Playwright E2E + quét axe sáng/tối, cập nhật tài liệu sống (`docs/modules/payroll.md`, `docs/architecture/data-model.md`, `docs/architecture/ui-design-system.md`, `docs/ba/RTM.md`), chạy `kit-task verify` + checkpoint.

## 7. Result
- **Thay đổi đã hoàn thành:**
  - Migration `V202612161700__payroll_formula_and_tax.sql`: tạo `pay_formula_set`, `pay_tax_table`, `pay_overtime_rate` kèm `ENABLE`/`FORCE ROW LEVEL SECURITY` (`app_company_visible`).
  - Bộ máy công thức AST thuần (`vn.hrmpig.payroll.internal.service.formula`): `SystemVariables`, `FormulaLexer`, `FormulaParser`, `FormulaSetValidator` (DFS 3 màu chống vòng + Kahn topological sort), `FormulaEvaluator` (`BigDecimal` scale 4 trung gian, làm tròn đồng `HALF_UP`, short-circuit `if`, hỗ trợ `pit(...)`).
  - Máy tính BH/thuế/OT & tích hợp: `TaxCalculator` (kiểm chồng/hở khoảng biểu thuế TNCN, bậc đầu từ `0`, luỹ tiến), `AttendanceFacade.employeeMonthSummary` (`EmployeeTimesheetSummary`), `PayrollFacade` + `PayrollFacadeImpl`, `PayrollDevSeed`, controllers & OpenAPI (`docs/api/openapi.yaml` + `frontend/src/shared/api/schema.d.ts`).
  - Frontend (`frontend/src/features/payroll/`): `FormulaEditor` (nút toán tử/biến + highlight offset lỗi), `FormulaSetsPage` + `FormulaHistoryDrawer`, `FormulaDryRunPage` (chạy thử không ghi DB), `TaxTablesPage` (4 tab BH/thuế/giảm trừ/OT + tra cứu bảng hiệu lực theo tháng + phân quyền tách biệt `PAYROLL:CREATE`/`UPDATE`/`DELETE`), tinh chỉnh tương phản dark-mode (`theme.ts`) và flexbox responsive (`AppLayout.tsx`).
- **Kiểm chứng:**
  - `kit-run format_check`, `kit-run lint` (Checkstyle, PMD, ESLint 0 warnings), `kit-run typecheck`, `kit-run arch` (ArchUnit + dependency-cruiser), `kit-run api` (Spectral 0 warnings), `kit-run docs` (102/102 diagrams), `kit-trace` (0 errors) đều xanh.
  - `kit-run testcov` xanh: backend 299 integration tests qua Testcontainers pass, JaCoCo tổng 90.33% instruction / 90.77% line (`payroll` 82.38% line); frontend Vitest 51/51 files (258/258 tests) + `c8 >= 70%` pass.
  - Playwright E2E + Axe (`frontend/e2e/payroll.spec.ts`): 0 vi phạm WCAG 2.1 AA ở cả light & dark mode và không tràn ngang 360px.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/payroll.md`, `docs/modules/attendance.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` |
| Security / personal data | n/a — không bổ sung trường PII mới; toàn bộ bảng `pay_*` dùng RLS `app_company_visible` sẵn có |
| Glossary (`docs/GLOSSARY.md`) | n/a — không phát sinh thuật ngữ miền mới ngoài danh mục đã định nghĩa trong `docs/GLOSSARY.md` |
| Architecture / module boundaries | `docs/architecture/ui-design-system.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md`, `docs/qa/TASK-074.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — triển khai đúng theo `docs/adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md` |

## Risks / rollback notes

## Progress log
- 2026-12-16 — merged in PR #66 (merge commit b5e4b73); closed and archived
- 2026-12-16 21:12 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after develop sync (TASK-069/TASK-072) and migration V202612161700 rename [code 43eb5fc1e004]
- 2026-12-16 20:12 — finished, PR to develop
- 2026-12-16 20:08 — checkpoint cp-8: Fix TC-17..TC-19 test refs in docs/qa/TASK-074.md
- 2026-12-16 20:07 — Review: BLOCKER 0 · MAJOR 2 fixed (lockCompany on TaxTableService/OvertimeRateService; UI CREATE/UPDATE/DELETE split) — self-review [code ac28eb24335a]
- 2026-12-16 20:07 — checkpoint cp-7: Living docs, self-review fixes va TASK-074 Result
- 2026-12-16 19:44 — checkpoint cp-6: Slice 5: TaxTablesPage, OT config va E2E/axe
- 2026-12-16 19:25 — checkpoint cp-5: Slice 4: Frontend FormulaEditor, FormulaSetsPage va FormulaDryRunPage
- 2026-12-16 17:40 — checkpoint cp-4: Slice 3: OpenAPI, controllers va integration/RLS tests
- 2026-12-16 17:33 — checkpoint cp-3: Slice 2: TaxCalculator, AttendanceFacade, PayrollFacade va services
- 2026-12-16 17:25 — checkpoint cp-2: Slice 1: schema, payroll skeleton va AST engine
- 2026-12-16 17:20 — Plan approved by Tùng Nguyễn
- 2026-12-16 16:50 — checkpoint cp-1: plan §1-§4 va docs/qa/TASK-074.md
- 2026-12-16 15:47 — started in worktree ../HRM-TASK-074 on feature/TASK-074-luong-cong-thuc-ast-chay-thu-va-bh-thue (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
