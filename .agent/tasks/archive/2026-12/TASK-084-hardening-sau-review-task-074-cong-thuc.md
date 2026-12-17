---
id: TASK-084
title: Hardening sau review TASK-074: công thức AST, chạy thử, BH thuế và cô lập cache UI
status: done
type: fix
priority: P1
tags: [payroll,security,ui]
size: M
template: 4
goal_ref: G4
change: 
depends_on: []
assignee:
branch: fix/TASK-084-hardening-sau-review-task-074-cong-thuc
worktree: ../HRM-TASK-084
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 22:01
started: 2026-12-16
done: 2026-12-17
---
# TASK-084 — Hardening sau review TASK-074: công thức AST, chạy thử, BH thuế và cô lập cache UI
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
Source: PR #66 (`https://github.com/nguyentrungtung/HRM-PIG/pull/66`, `TASK-074` — `US-30`, `US-31`, `US-32`, `BR-26`, `BR-27`, `BR-28`, `ADR-0007`), `docs/qa/TASK-074.md`, `docs/modules/payroll.md`.

Rà soát 14 góp ý CodeRabbit trên PR #66 (`11 Major`, `3 Minor`) và đối chiếu trực tiếp với mã nguồn hiện tại trên `develop` (`b5e4b73`):
1. **Đọc lịch sử bảng công không khớp rule khi tính (`TimesheetSummaryReader.java:42-44`, `MonthTotals.java:62,75-77`):** `TimesheetSummaryReader.read` luôn lấy `rules.ruleOf(companyId)` hiện tại thay vì snapshot lúc chốt (`TimesheetVersionStore` trong `att_timesheet_version`), và `MonthTotals.of` tạo mảng `counts[rule.lateBuckets().size() + 1]` rồi ghi trực tiếp `counts[day.lateBucket()]++`. Nếu HR thu hẹp `lateBuckets` hoặc đổi `fixedStandardDays` / `holidaySymbol` sau khi chốt tháng, việc đọc `employeeMonthSummary` cho lương có thể ném `ArrayIndexOutOfBoundsException` hoặc làm lệch số công chuẩn/OT lịch sử.
2. **Bỏ qua trần BHYT riêng (`DryRunService.java:221-235`, `SystemVariables.java:160-166`, `PayrollDevSeed.java:124-128`):** UI và bảng `INSURANCE` lưu 3 mức trần riêng (`BHXH`, `BHYT`, `BHTN`), nhưng `applyInsuranceVar` bỏ qua `capAmount` của `BHYT` và chỉ xuất biến `tran_bhxh_bhyt` từ `BHXH`, khiến công thức BHYT mặc định tính sai nếu trần BHYT khác trần BHXH.
3. **Thiếu bảng `INSURANCE` / `FAMILY_DEDUCTION` bị gán 0 thay vì báo lỗi (`DryRunService.java:205-215,246-250`):** Khi không có bảng hiệu lực và không có `variableOverrides`, vòng lặp gán mặc định `0` (`DEFAULT`) thay vì trả `422 PAYROLL_TAX_TABLE_MISSING` như đặc tả tại `docs/qa/TASK-074.md` dòng 38.
4. **Chưa chặn bùng nổ độ lớn `BigDecimal` (CWE-400, `FormulaEvaluator.java:108`):** `MUL` gọi `left.multiply(right)` không giới hạn số chữ số/độ chính xác trung gian, cho phép người dùng có `PAYROLL:VIEW` gửi chuỗi `a1=a0*a0`, ..., `a40=a39*a39` qua `dry-run` tạo số hàng triệu chữ số làm quá tải heap/CPU.
5. **Chuẩn hoá mã bảo hiểm không đồng nhất (`TaxCalculator.java:43`, `TaxTableService.java:180-185`):** `validateInsurance` gọi `.strip()` để kiểm `"BHXH"|"BHYT"|"BHTN"` nhưng vẫn serialize chuỗi gốc (vd `" BHXH "`) vào JSONB, khiến `DryRunService` switch không khớp.
6. **Tham số `month` sai định dạng trả 500 (`TaxTableController.java:45`):** `YearMonth.parse(month)` ném `DateTimeParseException` trước khi vào service (vd `month=2026-13`), rơi vào handler chung trả `500 INTERNAL_ERROR` thay vì `400 VALIDATION_FAILED`.
7. **Phần tử `null` trong `items` gây NPE 500 (`SaveFormulaSetRequest.java:12`, `DryRunRequest.java:17`):** Khai báo `List<@Valid FormulaItemRequest>` thiếu `@NotNull` nên `{"items":[null]}` vượt qua Bean Validation và gây `NullPointerException`.
8. **Offset AST lệch chuỗi biểu thức đã lưu (`FormulaSetValidator.java:118-126`):** `parser.parse(spec.expression())` tính `start/end` trên chuỗi gốc (vd `"  1"` → `2..3`) nhưng lưu `spec.expression().strip()` (`"1"`).
9. **Rò rỉ cache React Query qua phiên đăng nhập (CWE-524, `usePayroll.ts:33-45`, `RequireAuth.tsx:18-23`, `useAuth.ts:44-65`, `FormulaSetsPage.tsx:500-532`):** Khi hết phiên (401), `RequireAuth` chỉ xoá `identityKeys.me()`; `useLogin` không gọi `queryClient.clear()`; các `payrollKeys` không gắn `accountId` và `FormulaSetsPage` không kiểm `PAYROLL:VIEW` — nên người dùng B đăng nhập cùng trình duyệt có thể thấy tạm dữ liệu cache lương của A.
10. **Form cũ bị giữ lại trong `FormulaItemModal` (`FormulaItemModal.tsx:93,120-128`):** `Form.useForm()` khởi tạo ở component cha `FormulaItemModal` (không unmount khi đóng), nên mở sửa khoản B sau khoản A hoặc bấm Thêm mới vẫn giữ giá trị cũ trong store.
11. **Chuyển công ty không reset `OvertimeRatesTab` (`OvertimeRatesTab.tsx:106`):** `OvertimeForm` dùng `key={query.data.version ?? 'init'}` thiếu `companyId`, nên 2 công ty cùng `version` sẽ giữ input công ty A rồi ghi đè sang công ty B.
12. **Người chỉ có `PAYROLL:VIEW` không chọn được nhân viên ở `FormulaDryRunPage` (`FormulaDryRunPage.tsx:195-200`):** `EmployeeSelect` gọi `GET /employees` (đòi `EMPLOYEES:VIEW`).
13. **Mất kiểm tra version gốc & nháp tràn giữa các công ty (`FormulaSetsPage.tsx:345,505`):** (a) `saveVersion` lấy `expectedVersionNumber` từ `activeQuery.data?.versionNumber` hiện tại thay vì version tại thời điểm bắt đầu sửa nháp, nên background refetch làm bỏ qua 409 conflict; (b) đổi công ty không reset nháp, modal, lịch sử.
14. **Sai tên method facade trong tài liệu (`docs/modules/payroll.md:37`):** Ghi `PayrollFacade.effectiveTables` thay vì `effectiveTaxTables(companyId, month)`.

## 2. Clarifications
- [x] Actor & permission — `PAYROLL:VIEW` xem công thức, chạy thử (`DryRunService` kiểm thêm `caller.reaches` trên nhân viên), tra bảng BH/thuế/OT và tìm nhân viên chạy thử qua endpoint mới `/companies/{companyId}/payroll-employees` (không cần `EMPLOYEES:VIEW`); `PAYROLL:CREATE`/`UPDATE`/`DELETE` quản lý công thức và bảng cấu hình; thiếu quyền trả 403, chưa đăng nhập trả 401.
- [x] Data & validation — Mã BH (`BHXH`/`BHYT`/`BHTN`) chuẩn hoá `.strip()` trước kiểm tra và lưu; `month` trong `GET /payroll-tax-tables/effective` kiểm `YYYY-MM` và bắt `DateTimeParseException` → 400 `VALIDATION_FAILED`; `items` trong `SaveFormulaSetRequest` và `DryRunRequest` dùng `List<@NotNull @Valid FormulaItemRequest>`; `FormulaSetValidator` parse trên `spec.expression()` và giữ nguyên `spec.expression()` để khớp 100% offset lỗi; bổ sung biến hệ thống `tran_bhyt` cho trần BHYT và giữ nguyên `tran_bhxh_bhyt` cho tương thích ngược.
- [x] Edge cases — Bảng công `CLOSED` đọc tổng hợp từ snapshot lúc chốt (`att_timesheet_version`), bảng `DRAFT` hoặc chưa chốt vẫn bảo vệ `lateBucket` nằm ngoài biên mảng `counts`; chạy thử công thức có tham chiếu biến BH hoặc giảm trừ khi thiếu bảng hiệu lực và không có `variableOverrides` trả `422 PAYROLL_TAX_TABLE_MISSING`, còn công thức không tham chiếu hoặc có override tay vẫn chạy; phép nhân AST vượt ngưỡng `300` chữ số nguyên bị từ chối trước khi nhân với `422 PAYROLL_FORMULA_OVERFLOW`.
- [x] Errors — Mọi lỗi trả chuẩn RFC 9457: `400 VALIDATION_FAILED` (`month=2026-13`, `items:[null]`), `422 PAYROLL_TAX_TABLE_MISSING` (thiếu bảng BH/giảm trừ/thuế khi công thức dùng), `422 PAYROLL_FORMULA_OVERFLOW` (tràn độ lớn số học AST), `409 COMMON_CONFLICT` (lưu nháp công thức dựa trên version nền đã cũ khi có phiên bản mới lưu ở nền).
- [x] Numbers — Giới hạn số học trung gian trong `FormulaEvaluator`: độ dài phần nguyên tối đa `300` chữ số (bảo toàn các biểu thức ngẫu nhiên độ sâu 5 trong `FormulaPropertyTest` tới ~256 chữ số nhưng chặn triệt để bom bình phương hàng triệu chữ số) và scale phép nhân giới hạn `<= 8` (làm tròn `HALF_UP` nếu tích hai số thập phân vượt scale 8); tra cứu nhân viên chạy thử giới hạn tối đa `20` kết quả mỗi lần tìm giống `EmployeeSelect`.
- [x] State — Xoá toàn bộ React Query cache (`queryClient.clear()`) khi gặp 401 ở `RequireAuth` và khi đăng nhập tài khoản mới ở `useLogin`, đồng thời gắn `accountId` vào `payrollKeys` và kiểm `PAYROLL:VIEW` trên `FormulaSetsPage` / `FormulaDryRunPage` / `TaxTablesPage`; khi đổi công ty làm việc, reset toàn bộ nháp công thức, `baseVersionNumber`, modal sửa khoản, drawer lịch sử và key form `OvertimeRatesTab`; `FormulaItemModal` tự reset/tạo form theo từng lần mở item; `useFormulaDraft` giữ nguyên `baseVersionNumber` của phiên bản lúc bắt đầu sửa nháp cho tới khi lưu hoặc huỷ nháp.
- [x] Integrations — `AttendanceFacade.employeeMonthSummary` giữ nguyên chữ ký public giữa `attendance` và `payroll`; `PayrollFacade.effectiveTaxTables(companyId, month)` giữ nguyên chữ ký và cập nhật đúng tên trong `docs/modules/payroll.md`; frontend sinh lại client type từ `docs/api/openapi.yaml` qua `kit-run apigen`.
- [x] Scope — Không thay đổi bảng DB / không thêm migration mới, không sửa chức năng khoá công/tính công chính của `TASK-036`, không triển khai hồ sơ lương nhân viên (`TASK-075`) hay kỳ lương (`TASK-076`).

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Có cần giữ biến `tran_bhxh_bhyt` khi tách trần BHYT (`tran_bhyt`) để công thức đã lưu không bị lỗi? | Giữ nguyên `tran_bhxh_bhyt` (lấy từ trần BHXH) để tương thích ngược, bổ sung biến `tran_bhyt` (lấy từ trần BHYT) và cập nhật `PayrollDevSeed` dùng `tran_bhyt` cho `bhyt_nld`. | Đã thống nhất theo plan §2, 2026-12-16 |
| 2 | Đọc lịch sử bảng công đã chốt và bảo vệ `MonthTotals` cho `DRAFT` mà không cần thêm migration DB? | Tái sử dụng cột `snapshot` trong `att_timesheet_version` (đã có sẵn cho bảng công `CLOSED`) trong `TimesheetSummaryReader`, và bảo vệ biên chỉ số `lateBucket` trong `MonthTotals.of` khi đọc `DRAFT`. | Đã thống nhất theo plan §2, 2026-12-16 |

## Acceptance criteria
- [x] AC1 — Given bảng công tháng đã chốt (`CLOSED`) hoặc đang nháp (`DRAFT`) có dữ liệu `lateBucket` theo cấu hình cũ, When HR đổi cấu hình `lateBuckets`, `fixedStandardDays` hoặc ký hiệu ngày lễ rồi gọi `AttendanceFacade.employeeMonthSummary`, Then không ném lỗi vượt chỉ số mảng và tháng đã chốt trả về đúng tổng hợp đã lưu ở snapshot lúc chốt.
- [x] AC2 — Given bảng bảo hiểm hiệu lực có trần `BHXH = 40.000.000`, `BHYT = 20.000.000` và `luong_dong_bh = 30.000.000`, When chạy thử công thức dùng `tran_bhyt` và công thức cũ dùng `tran_bhxh_bhyt`, Then khoản BHYT dùng trần `20.000.000` (`300.000` với `1.5%`) trong khi công thức dùng `tran_bhxh_bhyt` vẫn chạy bình thường với trần BHXH.
- [x] AC3 — Given tháng chạy thử chưa có bảng `INSURANCE` hoặc `FAMILY_DEDUCTION` hiệu lực và không có `variableOverrides` cho biến cấu hình đó, When chạy thử công thức có tham chiếu biến bảo hiểm hoặc giảm trừ gia cảnh, Then API trả `422 PAYROLL_TAX_TABLE_MISSING`; khi có `variableOverrides` hoặc công thức không dùng biến thiếu thì chạy thử thành công.
- [x] AC4 — Given công thức có chuỗi phép nhân tạo giá trị trung gian vượt quá `300` chữ số phần nguyên, When chạy thử, Then `FormulaEvaluator` từ chối trước phép nhân với `422 PAYROLL_FORMULA_OVERFLOW` thay vì cấp phát `BigDecimal` quá cỡ.
- [x] AC5 — Given request gửi mã bảo hiểm có khoảng trắng (`" BHXH "`), hoặc `month=2026-13`, hoặc `items: [null]`, hoặc biểu thức có khoảng trắng đầu (`"  1"`), When gọi các API payroll tương ứng, Then mã BH được chuẩn hoá trước khi lưu, `month=2026-13` và `items:[null]` trả `400 VALIDATION_FAILED`, và biểu thức lưu giữ đúng offset AST.
- [x] AC6 — Given tài khoản A đã tải dữ liệu lương rồi hết phiên (`401`) và tài khoản B (không có `PAYROLL:VIEW`) đăng nhập trên cùng trình duyệt, When B truy cập trang lương, Then cache phiên cũ đã bị xoá và không hiển thị dữ liệu của A.
- [x] AC7 — Given người dùng mở sửa khoản lương A trong `FormulaItemModal`, đóng modal rồi mở sửa khoản B (hoặc bấm Thêm khoản lương), When modal hiển thị, Then giá trị trong form khớp đúng khoản B (hoặc rỗng cho Thêm mới), không bị dính dữ liệu của A.
- [x] AC8 — Given người dùng đang sửa nháp bảng công thức ở phiên bản 1 (hoặc mở tab hệ số OT của công ty A), When có phiên bản 2 lưu ở nền hoặc người dùng chuyển sang công ty B, Then thao tác lưu vẫn gửi `expectedVersionNumber = 1` để backend từ chối `409`, và chuyển công ty reset hoàn toàn nháp công thức, modal, lịch sử và form OT.
- [x] AC9 — Given người dùng chỉ có quyền `PAYROLL:VIEW` (không có `EMPLOYEES:VIEW`), When mở trang Chạy thử công thức, Then ô chọn nhân viên tìm và chọn được nhân viên trong phạm vi dữ liệu qua `GET /companies/{companyId}/payroll-employees` và chạy thử thành công; `docs/modules/payroll.md` ghi đúng tên phương thức `PayrollFacade.effectiveTaxTables(companyId, month)`.

## Out of scope
- Không bổ sung bảng DB hoặc file Flyway migration mới.
- Không thay đổi màn hình hay quy trình tính/chốt công (`TASK-036`), hồ sơ lương (`TASK-075`) và kỳ lương (`TASK-076`).

## 3. Solution
### Approach
1. **Lịch sử bảng công (`attendance`):**
   - Trong `TimesheetSummaryReader`: với bảng công `CLOSED`, đọc snapshot phiên bản chốt mới nhất từ `TimesheetVersionStore` (lấy `standardUnits`, `workUnits`, `paidUnits`, `absenceUnits`, `holidayUnits`, `unpaidUnits`, `lateMinutes`, `earlyMinutes` từ `Totals` đã lưu và tính OT theo `legend` ngày lễ trên chính snapshot). Với `DRAFT`, đọc `days` và truyền `rule` vào `MonthTotals.of`.
   - Trong `MonthTotals.of`: kiểm tra `day.lateBucket() >= 0 && day.lateBucket() < counts.length` để không bao giờ ném `ArrayIndexOutOfBoundsException`.
2. **AST, Validation & DryRun (`payroll` backend):**
   - `SystemVariables`: thêm biến `tran_bhyt` (`Group.CONFIG`, `ValueKind.MONEY`, `"Mức lương trần đóng BHYT"`). Cập nhật `PayrollDevSeed` dùng `tran_bhyt` trong công thức `bhyt_nld`.
   - `DryRunService`: ánh xạ `"BHYT"` → `ty_le_bhyt_nld` và `tran_bhyt = item.capAmount()` (giữ `"BHXH"` → `tran_bhxh_bhyt`). Trước khi đánh giá, duyệt AST các khoản trong `validated.items()`: nếu công thức tham chiếu biến `INSURANCE` mà `tables.insuranceRow() == null` và không có `MANUAL` override tương ứng, hoặc tham chiếu biến `FAMILY_DEDUCTION` mà `tables.deductionRow() == null` và không có `MANUAL` override → ném `BusinessException(PayrollErrorCode.TAX_TABLE_MISSING, ...)`.
   - `FormulaEvaluator`: thêm `PayrollErrorCode.FORMULA_OVERFLOW` (`422`); trước phép `MUL`, nếu cả hai toán hạng khác `0` và tổng chữ số nguyên `(left.precision() - left.scale()) + (right.precision() - right.scale()) > 300` (`MAX_INTEGER_DIGITS = 300`, giữ tương thích `FormulaPropertyTest` với cây ngẫu nhiên độ sâu 5 tới ~256 chữ số) → ném `PAYROLL_FORMULA_OVERFLOW`; sau phép nhân giữ scale tối đa `8` (`HALF_UP`).
   - `FormulaSetValidator`: giữ nguyên `spec.expression()` trong `ValidatedItem` để khớp `startOffset`/`endOffset` của AST.
   - `TaxCalculator` & `TaxTableService`: `validateInsurance` trả về `InsurancePayload` đã chuẩn hoá (`code.strip()`), `TaxTableService` lưu payload đã chuẩn hoá.
   - `TaxTableController`: kiểm tra `month` định dạng `YYYY-MM` và bắt `DateTimeParseException` ném `BusinessException(CommonErrorCode.VALIDATION_FAILED, ...)`.
   - `SaveFormulaSetRequest` & `DryRunRequest`: dùng `List<@NotNull @Valid FormulaItemRequest>`.
3. **API tra cứu nhân viên cho chạy thử lương (`OpenAPI` + `payroll` backend):**
   - Thêm `GET /companies/{companyId}/payroll-employees?q=...` (quyền `PAYROLL:VIEW`, lọc nhân viên `ACTIVE` của công ty theo `caller.reaches(companyId, unitId, accountId)`, trả tối đa 20 `PayrollEmployeeOption(id, code, fullName)` từ `EmployeeFacade.activeEmployees(companyId)`).
   - Chạy `.agent/scripts/kit-run apigen` cập nhật `frontend/src/shared/api/schema.d.ts`.
4. **Cô lập cache phiên & sửa lỗi state UI (`frontend`):**
   - `RequireAuth.tsx` (khi nhận 401) & `useAuth.ts` (`useLogin`): gọi `queryClient.clear()` xoá sạch cache phiên cũ; `usePayroll.ts`: gắn `accountId` từ `useMe()` vào toàn bộ `payrollKeys`; `FormulaSetsPage`, `FormulaDryRunPage`, `TaxTablesPage`: kiểm `PAYROLL:VIEW` trước khi tải/hiển thị dữ liệu.
   - `FormulaItemModal.tsx`: đưa `Form.useForm()` vào trong `FormulaItemForm` (mount lại theo `key` mới mỗi lần mở modal/item khác) để form store luôn sạch.
   - `OvertimeRatesTab.tsx`: đổi key của `OvertimeForm` thành `` `${companyId}-${query.data.version ?? 'init'}` ``.
   - `FormulaSetsPage.tsx`: tách phần nội dung theo `key={companyId}` để đổi công ty tự động reset nháp, modal, drawer lịch sử và note; lưu `baseVersionNumber` ngay khi sửa nháp đầu tiên và truyền vào `expectedVersionNumber` khi lưu.
   - `FormulaDryRunPage.tsx`: dùng `PayrollEmployeeSelect` gọi `GET /companies/{companyId}/payroll-employees`.
   - `docs/modules/payroll.md`: sửa `PayrollFacade.effectiveTables` → `PayrollFacade.effectiveTaxTables(companyId, month)`, cập nhật mô tả `tran_bhyt` và `/payroll-employees`.

### Alternatives considered
- **Thêm cột `rule_snapshot` vào `att_timesheet` vs tái sử dụng `att_timesheet_version.snapshot`:** Thêm cột mới đòi hỏi migration DB và không áp dụng được cho bảng công đã chốt từ trước. Tái sử dụng `att_timesheet_version.snapshot` không cần migration và giữ nguyên số liệu đã chốt.
- **Nới quyền `GET /employees` cho `PAYROLL:VIEW` vs thêm `GET /companies/{companyId}/payroll-employees`:** Mở rộng `/employees` làm lộ thông tin hồ sơ nhân sự nhạy cảm ngoài phạm vi cần thiết; endpoint riêng chỉ trả `id, code, fullName` tuân thủ đặc quyền tối thiểu.

### Touches
- `backend/src/main/java/vn/hrmpig/attendance/internal/service/timesheet/{TimesheetSummaryReader.java,MonthTotals.java}`
- `backend/src/main/java/vn/hrmpig/payroll/internal/service/{PayrollErrorCode.java,DryRunService.java,TaxTableService.java,PayrollDevSeed.java,PayrollEmployeeLookupService.java}`
- `backend/src/main/java/vn/hrmpig/payroll/internal/service/formula/{SystemVariables.java,FormulaEvaluator.java,FormulaSetValidator.java}`
- `backend/src/main/java/vn/hrmpig/payroll/internal/service/tax/TaxCalculator.java`
- `backend/src/main/java/vn/hrmpig/payroll/internal/dto/{SaveFormulaSetRequest.java,DryRunRequest.java,PayrollEmployeeOption.java}`
- `backend/src/main/java/vn/hrmpig/payroll/internal/controller/{TaxTableController.java,FormulaSetController.java}`
- `docs/api/openapi.yaml` + `frontend/src/shared/api/schema.d.ts` (qua `kit-run apigen`)
- `frontend/src/features/identity/{components/RequireAuth.tsx,api/useAuth.ts}`
- `frontend/src/features/payroll/{api/usePayroll.ts,api/errors.ts,components/FormulaItemModal.tsx,components/OvertimeRatesTab.tsx,components/PayrollEmployeeSelect.tsx,pages/FormulaSetsPage.tsx,pages/FormulaDryRunPage.tsx,pages/TaxTablesPage.tsx}`
- `frontend/src/shared/i18n/{vi.ts,en.ts}`
- `docs/modules/payroll.md`, `.agent/memory/LESSONS.md`, `docs/qa/TASK-084.md`

### Risks
- **Thay đổi `PayrollDevSeed` (`tran_bhyt`) & kiểm thiếu bảng `INSURANCE`/`FAMILY_DEDUCTION` ở `DryRunService`:** Test cũ chạy thử khi chưa seed bảng BH/giảm trừ có thể chuyển sang `422 PAYROLL_TAX_TABLE_MISSING` nếu công thức tham chiếu biến cấu hình. *Giảm nhẹ:* kiểm tra & cập nhật test theo đúng đặc tả `TASK-074`, chạy trọn bộ `kit-run testcov`.
- **`queryClient.clear()` trên `RequireAuth` / `useLogin`:** Có thể ảnh hưởng test unit auth hiện có nếu kỳ vọng cache khác giữ nguyên. *Giảm nhẹ:* chạy toàn bộ `frontend` Vitest suite sau Slice 4.

### Slices
1. **Slice 1 — Attendance historical read & `MonthTotals` guard:** Cập nhật `TimesheetSummaryReader` và `MonthTotals`, viết test fail→pass.
2. **Slice 2 — Payroll AST bounds/offsets, validation & `DryRunService` BHYT/missing-table:** Cập nhật `SystemVariables`, `PayrollErrorCode`, `FormulaEvaluator`, `FormulaSetValidator`, `TaxCalculator`, `TaxTableService`, `TaxTableController`, `SaveFormulaSetRequest`, `DryRunRequest`, `DryRunService`, `PayrollDevSeed`, viết unit/IT tests fail→pass.
3. **Slice 3 — Payroll-scoped employee lookup API (`OpenAPI` + backend + `apigen`):** Thêm `GET /companies/{companyId}/payroll-employees`, `kit-run apigen`, viết IT test phân quyền & phạm vi dữ liệu.
4. **Slice 4 — Frontend cache isolation, modal/company/version state & `PayrollEmployeeSelect` + docs:** Cập nhật frontend auth/payroll/i18n + `docs/modules/payroll.md`, viết Vitest tests và chạy `kit-run check` + `kit-run testcov`.

## 4. Test plan
Xem chi tiết bộ test case TDD cho AC1–AC9 tại [docs/qa/TASK-084.md](../../docs/qa/TASK-084.md).
Viết test fail (red) trước cho từng lát cắt rồi mới triển khai mã sửa để chuyển xanh (green).

## 5. Implementation steps
1. **Slice 1 — Attendance historical read & `MonthTotals` guard:** Cập nhật `TimesheetSummaryReader` đọc snapshot đã chốt từ `TimesheetVersionStore` khi `CLOSED` và bảo vệ chỉ số `lateBucket` trong `MonthTotals.of`; thêm `MonthTotalsTest` và `TimesheetSummaryReaderTest` (checkpoint `cp-2`).
2. **Slice 2 — Payroll AST bounds/offsets, validation & `DryRunService` BHYT/missing-table:** Bổ sung `tran_bhyt`, `PAYROLL_FORMULA_OVERFLOW` (`MAX_INTEGER_DIGITS = 300`, `MAX_MUL_SCALE = 8`), giữ nguyên offset biểu thức trong `FormulaSetValidator`, chuẩn hoá mã BH ở `TaxCalculator`/`TaxTableService`, kiểm `month` ở `TaxTableController`, thêm `@NotNull` trong `SaveFormulaSetRequest`/`DryRunRequest`, kiểm thiếu bảng `INSURANCE`/`FAMILY_DEDUCTION` trong `DryRunService` (checkpoint `cp-3`).
3. **Slice 3 — Payroll-scoped employee lookup API (`OpenAPI` + backend + `apigen`):** Thêm `GET /companies/{companyId}/payroll-employees` và `PayrollEmployeeOption` vào `docs/api/openapi.yaml`, chạy `kit-ci api && kit-run apigen`, cài đặt `PayrollEmployeeLookupService`, `FormulaSetController`, `PayrollEmployeeLookupServiceTest` và `PayrollIntegrationTest`.
4. **Slice 4 — Frontend cache isolation, modal/company/version state & `PayrollEmployeeSelect` + docs:** Cô lập cache ở `RequireAuth` (`removeQueries` trừ `identity.me` + `setQueryData(me, null)`), `useLogin` (`queryClient.clear()`), gắn `accountId` vào `payrollKeys`, kiểm `PAYROLL:VIEW` trên cả 3 trang lương, cô lập form modal trong `FormulaItemModal`, sửa key công ty+version ở `OvertimeRatesTab`, giữ `baseVersionNumber` & reset theo `key={companyId}` ở `FormulaSetsPage` / `FormulaDryRunPage` / `TaxTablesPage`, tạo `PayrollEmployeeSelect`, cập nhật `docs/modules/payroll.md` và Vitest specs (checkpoint `cp-4`).

## 7. Result
- Đã khắc phục toàn bộ 14 góp ý CodeRabbit của PR #66 (`TASK-074`) mà không bổ sung Flyway migration:
  - **Attendance (`TimesheetSummaryReader`, `MonthTotals`):** Tháng `CLOSED` đọc từ snapshot phiên bản chốt gần nhất trong `att_timesheet_version` và dùng `legend` của snapshot; `MonthTotals.of` chặn `lateBucket` ngoài biên mảng rule hiện tại.
  - **Payroll backend (`FormulaEvaluator`, `FormulaSetValidator`, `DryRunService`, `TaxCalculator`, `TaxTableService`, `TaxTableController`, `SystemVariables`, `PayrollDevSeed`, `SaveFormulaSetRequest`, `DryRunRequest`, `PayrollErrorCode`):** Tách `tran_bhyt` cho `BHYT` (giữ `tran_bhxh_bhyt` cho `BHXH`), từ chối thiếu bảng `INSURANCE`/`FAMILY_DEDUCTION` khi công thức dùng mà không có override (`422 PAYROLL_TAX_TABLE_MISSING`), giới hạn phép nhân AST tối đa `300` chữ số phần nguyên (`422 PAYROLL_FORMULA_OVERFLOW`) và scale `8`, giữ nguyên biểu thức khớp AST offset, chuẩn hoá `.strip()` mã BH khi lưu, bắt lỗi `month` định dạng `YYYY-MM` trả `400 VALIDATION_FAILED`, thêm `@NotNull` cho phần tử `items`, thêm endpoint `GET /companies/{companyId}/payroll-employees` theo quyền `PAYROLL:VIEW` và phạm vi `CallerAccess.reaches`.
  - **Frontend (`RequireAuth`, `useAuth`, `usePayroll`, `errors`, `vi.ts`, `en.ts`, `FormulaItemModal`, `OvertimeRatesTab`, `PayrollEmployeeSelect`, `FormulaSetsPage`, `FormulaDryRunPage`, `TaxTablesPage`, `e2e/payroll.spec.ts`):** Xoá cache phiên cũ khi gặp `401`/đăng nhập mới, tách cache `payrollKeys` theo `accountId`, kiểm `PAYROLL:VIEW` trước khi gọi API trên các trang lương, reset form modal/nháp/OT khi đóng mở hoặc đổi công ty, giữ `baseVersionNumber` của nháp cho kiểm tra 409, chuyển chọn nhân viên chạy thử sang `/payroll-employees`.
- **Kiểm thử đã chạy sau chỉnh sửa cuối:**
  - `.agent/scripts/kit-ci api` -> pass (Spectral lint 0 warn/error, `schema.d.ts` đồng bộ).
  - `.agent/scripts/kit-run testcov` -> backend `mvn verify`: 254 unit tests + 327 integration tests (0 fail/error/skip), JaCoCo `check` đạt (>= 70%); frontend Vitest + `c8`: 54/54 test files (270/270 tests) pass, coverage đạt (>= 70%).

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/payroll.md` |
| Data model (migrations → data-model doc) | n/a — không thêm/sửa bảng DB hay migration mới |
| API contract | `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` |
| Security / personal data | n/a — không thay đổi dữ liệu cá nhân lưu trữ hay trust boundary; chỉ bổ sung endpoint tra cứu `id, code, fullName` lọc đúng `PAYROLL:VIEW` + `CallerAccess.reaches` và cô lập cache React Query |
| Glossary (`docs/GLOSSARY.md`) | n/a — không phát sinh thuật ngữ domain mới |
| Architecture / module boundaries | n/a — giữ nguyên biên module (`AttendanceFacade`, `EmployeeFacade`, `PayrollFacade`) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — xử lý hardening kỹ thuật trong phạm vi `US-30`, `US-31`, `US-32` đã ánh xạ |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — giữ nguyên mô hình AST [ADR-0007](../../docs/adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md) |

## Risks / rollback notes
- Nếu phát sinh lỗi ở bất kỳ phần sửa nào trong `TASK-084`, có thể revert nguyên PR này trên `develop` vì không có thay đổi schema/migration DB.

## Progress log
- 2026-12-17 09:16 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after develop sync (TASK-085/#72, TASK-071/#70) [code 12b88ee9526e]
- 2026-12-17 00:39 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after UTC timezone fix in retention tests [code 800774e1f9cc]
- 2026-12-17 00:21 — Review: BLOCKER 0 · MAJOR 0 — refreshed review after develop sync (TASK-077/#68, TASK-073/#67) [code 26403b5a0f9a]
- 2026-12-16 23:54 — finished, PR to develop
- 2026-12-16 23:48 — checkpoint cp-8: review: self-review recorded
- 2026-12-16 23:48 — Review: BLOCKER 0 · MAJOR 0 — self-review of TASK-084 hardening fixes [code 373894360f45]
- 2026-12-16 23:36 — checkpoint cp-7: Slice 3+4: payroll-employees API, frontend cache isolation, UI fixes and docs
- 2026-12-16 23:30 — finished, PR to develop
- 2026-12-16 23:25 — checkpoint cp-6: docs: update QA results, task summary and lessons
- 2026-12-16 23:25 — Review: BLOCKER 0 · MAJOR 0 — self-review of TASK-084 hardening fixes [code 373894360f45]
- 2026-12-16 23:24 — checkpoint cp-5: docs: update QA results, task summary and lessons
- 2026-12-16 23:23 — checkpoint cp-4: Slice 3+4: payroll-employees API, frontend cache isolation, UI fixes and docs
- 2026-12-16 22:18 — checkpoint cp-3: Slice 2: AST overflow guard, offsets, validation and DryRun BHYT/missing-table
- 2026-12-16 22:13 — checkpoint cp-2: Slice 1: TimesheetSummaryReader snapshot and MonthTotals guard
- 2026-12-16 22:01 — Plan approved by Tùng Nguyễn
- 2026-12-16 21:49 — checkpoint cp-1: plan §1-§4 va docs/qa/TASK-084.md
- 2026-12-16 21:47 — started in worktree ../HRM-TASK-084 on fix/TASK-084-hardening-sau-review-task-074-cong-thuc (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
