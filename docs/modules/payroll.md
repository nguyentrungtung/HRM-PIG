---
title: "Module payroll"
category: reference
status: approved
owner: TASK-074, TASK-075
updated: 2026-12-17
---
# Module payroll

## Purpose and scope
Cấu hình bộ công thức tính lương phiên bản hoá trên cây AST JSON, kiểm tra biến/vòng lặp/chạy thử cho từng nhân viên theo tháng, quản lý bảng tỷ lệ bảo hiểm, biểu thuế TNCN luỹ tiến, mức giảm trừ gia cảnh theo ngày hiệu lực cùng hệ số làm thêm giờ (`TASK-074`; `US-30`, `US-31`, `US-32`, `UC-19`, `BR-26`, `BR-27`, `BR-28`), và quản lý hồ sơ lương theo ngày hiệu lực của từng nhân viên kèm mã hoá trường nhạy cảm, phân quyền `SENSITIVE:VIEW`, ghi nhật ký `audit_log` và nhập dữ liệu lương đầu kỳ từ Excel (`TASK-075`; `US-33`, `US-53`, `UC-33`, `BR-03`, `BR-44`). Lập kỳ lương / tính hàng loạt / phiếu lương (`TASK-076`) thực hiện ở task tiếp theo.

## Where it lives
| Part | Location |
|---|---|
| Code | `backend/src/main/java/vn/hrmpig/payroll/` |
| UI | `frontend/src/features/payroll/` (`/payroll-formula-sets`, `/payroll-formula-sets/dry-run`, `/payroll-tax-tables`, tab `EmployeeSalaryTab` trên hồ sơ nhân sự, panel nhập lương đầu kỳ trên `/employees/imports`) |
| Migrations | `V202612161700__payroll_formula_and_tax.sql`, `V202612171000__payroll_employee_salary.sql` |
| Tests | `FormulaParserTest`, `FormulaValidatorTest`, `FormulaEvaluatorTest`, `FormulaPropertyTest`, `TaxCalculatorTest`, `FormulaSetServiceTest`, `DryRunServiceTest`, `PayrollEmployeeLookupServiceTest`, `PayrollIntegrationTest`, `PayrollRepositoryIntegrationTest`, `EmployeeSalaryIntegrationTest`, `SalaryOpeningImportIntegrationTest`, `MonthTotalsTest`, `TimesheetSummaryReaderTest`, `payroll.test.tsx`, `tax-tables.test.tsx`, `employeeSalary.test.tsx`, `errors.test.ts`, `openingImports.test.tsx`, `e2e/payroll.spec.ts`, `e2e/payroll-salary.spec.ts` |

## Data
- `pay_formula_set`: phiên bản bảng công thức theo công ty (`(company_id, version_number)` unique; partial unique index một bản ghi `active = true` mỗi công ty). Cột `items` kiểu `jsonb` lưu danh sách khoản lương (`code`, `name`, `kind`, `displayOrder`, `expression`, `ast` JSON theo [ADR-0007](../adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md)). Bất biến sau khi lưu; lưu mới hoặc khôi phục tạo phiên bản tiếp theo dưới khoá dòng công ty.
- `pay_tax_table`: bảng cấu hình theo công ty, loại (`INSURANCE`, `PIT_BRACKET`, `FAMILY_DEDUCTION`) và ngày hiệu lực `(company_id, table_type, effective_from)` unique, `payload jsonb`, khoá lạc quan `@Version`.
- `pay_overtime_rate`: hệ số làm thêm giờ tách riêng theo công ty (`weekday_rate`, `weekly_off_rate`, `holiday_rate`, giới hạn `100..1000`%, mặc định `150/200/300`% nếu chưa cấu hình), khoá lạc quan `@Version`.
- `pay_employee_salary` (`TASK-075`): hồ sơ lương theo ngày hiệu lực của từng nhân viên, ràng buộc `UNIQUE (company_id, employee_id, effective_from)`, index `(company_id, employee_id, effective_from desc)`. Các cột nhạy cảm (`base_salary`, `insurance_salary`, `taxable_allowance`, `non_taxable_allowance`, `allowance_detail`, `bank_account`) lưu dạng `bytea` mã hoá AES-256-GCM qua `EncryptedStringConverter` / `FieldCipher` ([ADR-0013](../adr/0013-ma-hoa-du-lieu-nhay-cam-va-chi-muc-mu.md)); `dependents_count` (`0..50`), `bank_name`, `bank_branch`, `note`, `@Version`.
- Tất cả các bảng `pay_*` bật RLS theo `app_company_visible(group_id, company_id)`; chi tiết tại [data-model.md](../architecture/data-model.md).

## API and permissions
- Đặc tả OpenAPI 3.1: tag `payroll` trong [openapi.yaml](../api/openapi.yaml):
  - `GET /companies/{companyId}/payroll-variables`, `GET /companies/{companyId}/payroll-employees?q=...` (giới hạn 20 NV active theo phạm vi người gọi)
  - `GET /companies/{companyId}/payroll-formula-sets`, `GET /.../active`, `POST /...`, `POST /payroll-formula-sets/{id}/restore`
  - `POST /companies/{companyId}/payroll-formula-sets/dry-run` (không ghi bảng lương/phiếu lương; tự nạp biến `SALARY` từ `pay_employee_salary` và ghi `VIEW_SENSITIVE` chỉ khi người gọi có `SENSITIVE:VIEW`)
  - `GET/POST /companies/{companyId}/payroll-tax-tables`, `GET /.../effective?month=YYYY-MM`, `PUT/DELETE /payroll-tax-tables/{id}`
  - `GET/PUT /companies/{companyId}/payroll-overtime-rates`
  - `GET/POST /companies/{companyId}/employees/{employeeId}/salaries`, `PUT/DELETE /companies/{companyId}/employees/{employeeId}/salaries/{salaryId}` (`TASK-075`)
  - `GET /salary-opening-import-template`, `POST /companies/{companyId}/employee-salaries/opening-imports` (all-or-nothing, upsert idempotent theo `(company_id, employee_id, effective_from)`)
- Phân quyền (`PayrollGuard`): `PAYROLL:VIEW` cho tra cứu/chạy thử, `PAYROLL:CREATE` cho tạo mốc bảng BH/thuế/giảm trừ mới, `PAYROLL:UPDATE` cho lưu/khôi phục công thức, cập nhật bảng BH/thuế/giảm trừ và hệ số OT, `PAYROLL:DELETE` cho xoá bảng BH/thuế. Riêng hồ sơ lương & nhập lương đầu kỳ bắt buộc `PayrollGuard.requireSensitive(companyId, action)` (`PAYROLL:<action>` + `SENSITIVE:VIEW`) và `CallerAccess.reaches(companyId, employee.unitId(), employee.accountId())`; mọi thao tác xem/tạo/sửa/xoá/nhập đều ghi `audit_log` (`VIEW_SENSITIVE`, `CREATE`, `UPDATE`, `DELETE`) chỉ tên trường, không ghi giá trị số tiền hay số tài khoản (`BR-03`, `BR-20`). Trên giao diện hồ sơ nhân sự, tab "Lương" ẩn hoàn toàn và không gọi API nếu thiếu `PAYROLL:VIEW` hoặc `SENSITIVE:VIEW`.

## Events and integrations
- `PayrollFacade` cung cấp `effectiveTaxTables(companyId, month)`, `overtimeRates(companyId)`, `activeFormulaVersion(companyId)`, `evaluateFormulaSet(...)` và `effectiveSalary(companyId, employeeId, asOf)` (`EffectiveEmployeeSalary`) cho các module khác (`TASK-076`).
- Đọc công chuẩn (`standardWorkdays`) và tổng hợp công tháng nhân viên (`employeeMonthSummary`, trả `EmployeeTimesheetSummary`) qua `AttendanceFacade`; đọc thông tin nhân viên qua `EmployeeFacade`; ghi nhật ký nhạy cảm qua `AuditFacade`; khoá dòng công ty qua `OrganizationFacade.lockCompany`.
- `PayrollDevSeed` (`@DevSeedOnly`, `order = 60`) seed bộ công thức mẫu v1 (lương theo công, phụ cấp, OT, BHXH/BHYT/BHTN, thuế TNCN dùng `pit(...)`), 3 bảng hiệu lực (`INSURANCE`, `PIT_BRACKET`, `FAMILY_DEDUCTION`), hệ số OT mặc định `150/200/300`, và mốc lương mẫu cho nhân viên demo (`quanly`, `nhanvien`).

## Business rules as decided
- **Ngôn ngữ công thức AST (BR-26, [ADR-0007](../adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md)):** Chỉ cho phép `+ - * /`, một ngôi `-`, so sánh trong điều kiện `if(cond, a, b)`, và hàm `min`, `max`, `round(x[, scale])`, `pit(thu_nhap_tinh_thue)`. Phép chia trung gian giữ scale 4 (`BigDecimal`), phép nhân cắt scale ở 8 và chặn vượt quá `300` chữ số phần nguyên (`422 PAYROLL_FORMULA_OVERFLOW`), kết quả mỗi khoản làm tròn đồng (`HALF_UP`). Biến trần bảo hiểm tách riêng `tran_bhxh_bhyt` (`BHXH`) và `tran_bhyt` (`BHYT`). Chu trình được phát hiện bằng DFS 3 màu và thứ tự tính xác định bằng Kahn topological sort.
- **Hàm `pit(...)` (TASK-074 Q1):** Đọc trực tiếp biểu thuế `PIT_BRACKET` hiệu lực tại tháng cần tính thay vì hard-code bậc thuế trong công thức.
- **Hệ số OT tách khỏi chấm công (TASK-074 Q2, BR-27):** Lưu tại `pay_overtime_rate` dưới quyền `PAYROLL:UPDATE`, mặc định `150% / 200% / 300%` (Điều 98 BLLĐ 2019).
- **Biểu thuế TNCN luỹ tiến (TASK-074 Q3, AC7):** Bậc đầu phải bắt đầu từ `0`, các bậc sau nối tiếp khít `next.fromAmount == prev.toAmount` (chặn cả chồng khoảng lẫn khoảng hở), chỉ bậc cao nhất có `toAmount = null`.
- **Hồ sơ lương theo ngày hiệu lực & chạy thử (`US-31`, `US-33`, `BR-03`, `BR-28`):** Tra cứu mức lương áp dụng tại ngày `asOf` (hoặc cuối tháng `M`) lấy bản ghi mới nhất có `effective_from <= asOf`. Khi chạy thử công thức, `DryRunService` tự nạp `luong_co_ban`, `luong_dong_bh`, `phu_cap`, `phu_cap_khong_chiu_thue`, `so_nguoi_phu_thuoc` (nguồn `SALARY`) trước `variableOverrides` (`MANUAL`) **chỉ khi** người gọi có `SENSITIVE:VIEW` (nếu thiếu giữ `0` nguồn `DEFAULT` để tránh rò rỉ lương); biến công lấy từ `AttendanceFacade.employeeMonthSummary` hoặc fallback `cong_chuan = standardWorkdays`.
- **Nhập thông tin lương đầu kỳ (`US-53`, `BR-44`):** Dùng `ExcelImports` (≤ 10 MB, ≤ 5.000 dòng, `WorkbookGuard`, ngày `dd/mm/yyyy` `ResolverStyle.STRICT`), kiểm toàn bộ dòng trước khi ghi (all-or-nothing 422 `COMMON_IMPORT_ROWS_INVALID`), upsert idempotent theo `(company_id, employee_id, effective_from)` và ghi nhật ký `audit_log`.

## Sources
- [US-30](../ba/stories/US-30-cau-hinh-khoan-luong-va-cong-thuc.md), [US-31](../ba/stories/US-31-chay-thu-cong-thuc-luong.md), [US-32](../ba/stories/US-32-bang-bao-hiem-va-thue-tncn-theo-ngay-hieu-luc.md), [US-33](../ba/stories/US-33-thong-tin-luong-cua-nhan-vien.md), [US-53](../ba/stories/US-53-nhap-du-lieu-dau-ky.md), [UC-19](../ba/use-cases/UC-19-cau-hinh-cong-thuc-luong.md), [UC-33](../ba/use-cases/UC-33-nhap-du-lieu-dau-ky.md), [REQUIREMENTS.md](../ba/REQUIREMENTS.md) (`BR-03`, `BR-26`, `BR-27`, `BR-28`, `BR-44`), [ADR-0007](../adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md), [ADR-0013](../adr/0013-ma-hoa-du-lieu-nhay-cam-va-chi-muc-mu.md).
