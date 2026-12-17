---
title: "Module payroll"
category: reference
status: approved
owner: TASK-074
updated: 2026-12-16
---
# Module payroll

## Purpose and scope
Cấu hình bộ công thức tính lương phiên bản hoá trên cây AST JSON, kiểm tra biến/vòng lặp/chạy thử chỉ-đọc cho từng nhân viên theo tháng, và quản lý bảng tỷ lệ bảo hiểm, biểu thuế TNCN luỹ tiến, mức giảm trừ gia cảnh theo ngày hiệu lực cùng hệ số làm thêm giờ (`TASK-074`; `US-30`, `US-31`, `US-32`, `UC-19`, `BR-26`, `BR-27`, `BR-28`). Thiết lập lương cá nhân (`TASK-075`) và lập kỳ lương / tính hàng loạt / phiếu lương (`TASK-076`, `TASK-077`) thực hiện ở các task tiếp theo.

## Where it lives
| Part | Location |
|---|---|
| Code | `backend/src/main/java/vn/hrmpig/payroll/` |
| UI | `frontend/src/features/payroll/` (`/payroll-formula-sets`, `/payroll-formula-sets/dry-run`, `/payroll-tax-tables`) |
| Migrations | `V202612161700__payroll_formula_and_tax.sql` |
| Tests | `FormulaParserTest`, `FormulaValidatorTest`, `FormulaEvaluatorTest`, `FormulaPropertyTest`, `TaxCalculatorTest`, `FormulaSetServiceTest`, `DryRunServiceTest`, `PayrollEmployeeLookupServiceTest`, `PayrollIntegrationTest`, `PayrollRepositoryIntegrationTest`, `MonthTotalsTest`, `TimesheetSummaryReaderTest`, `payroll.test.tsx`, `tax-tables.test.tsx`, `e2e/payroll.spec.ts` |

## Data
- `pay_formula_set`: phiên bản bảng công thức theo công ty (`(company_id, version_number)` unique; partial unique index một bản ghi `active = true` mỗi công ty). Cột `items` kiểu `jsonb` lưu danh sách khoản lương (`code`, `name`, `kind`, `displayOrder`, `expression`, `ast` JSON theo [ADR-0007](../adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md)). Bất biến sau khi lưu; lưu mới hoặc khôi phục tạo phiên bản tiếp theo dưới khoá dòng công ty.
- `pay_tax_table`: bảng cấu hình theo công ty, loại (`INSURANCE`, `PIT_BRACKET`, `FAMILY_DEDUCTION`) và ngày hiệu lực `(company_id, table_type, effective_from)` unique, `payload jsonb`, khoá lạc quan `@Version`.
- `pay_overtime_rate`: hệ số làm thêm giờ tách riêng theo công ty (`weekday_rate`, `weekly_off_rate`, `holiday_rate`, giới hạn `100..1000`%, mặc định `150/200/300`% nếu chưa cấu hình), khoá lạc quan `@Version`.
- Tất cả các bảng `pay_*` bật RLS theo `app_company_visible(group_id, company_id)`; chi tiết tại [data-model.md](../architecture/data-model.md).

## API and permissions
- Đặc tả OpenAPI 3.1: tag `payroll` trong [openapi.yaml](../api/openapi.yaml):
  - `GET /companies/{companyId}/payroll-variables`, `GET /companies/{companyId}/payroll-employees?q=...` (giới hạn 20 NV active theo phạm vi người gọi)
  - `GET /companies/{companyId}/payroll-formula-sets`, `GET /.../active`, `POST /...`, `POST /payroll-formula-sets/{id}/restore`
  - `POST /companies/{companyId}/payroll-formula-sets/dry-run` (chỉ đọc, `readOnly = true`)
  - `GET/POST /companies/{companyId}/payroll-tax-tables`, `GET /.../effective?month=YYYY-MM`, `PUT/DELETE /payroll-tax-tables/{id}`
  - `GET/PUT /companies/{companyId}/payroll-overtime-rates`
- Phân quyền (`PayrollGuard`): `PAYROLL:VIEW` cho tra cứu/chạy thử, `PAYROLL:CREATE` cho tạo mốc bảng BH/thuế/giảm trừ mới, `PAYROLL:UPDATE` cho lưu/khôi phục công thức, cập nhật bảng BH/thuế/giảm trừ và hệ số OT, `PAYROLL:DELETE` cho xoá bảng BH/thuế. Khi tìm nhân viên (`/payroll-employees`) hoặc chạy thử công thức cho một nhân viên, kiểm tra phạm vi dữ liệu qua `CallerAccess.reaches(companyId, employee.unitId(), employee.accountId())`.

## Events and integrations
- `PayrollFacade` cung cấp `effectiveTaxTables(companyId, month)` và `overtimeRates(companyId)` cho các module khác.
- Đọc công chuẩn (`standardWorkdays`) và tổng hợp công tháng nhân viên (`employeeMonthSummary`, trả `EmployeeTimesheetSummary`) qua `AttendanceFacade`; đọc thông tin nhân viên qua `EmployeeFacade`; khoá dòng công ty qua `OrganizationFacade.lockCompany`.
- `PayrollDevSeed` (`@DevSeedOnly`, `order = 60`) seed bộ công thức mẫu v1 (lương theo công, phụ cấp, OT, BHXH/BHYT/BHTN, thuế TNCN dùng `pit(...)`), 3 bảng hiệu lực (`INSURANCE`, `PIT_BRACKET`, `FAMILY_DEDUCTION`) và hệ số OT mặc định `150/200/300`.

## Business rules as decided
- **Ngôn ngữ công thức AST (BR-26, [ADR-0007](../adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md)):** Chỉ cho phép `+ - * /`, một ngôi `-`, so sánh trong điều kiện `if(cond, a, b)`, và hàm `min`, `max`, `round(x[, scale])`, `pit(thu_nhap_tinh_thue)`. Phép chia trung gian giữ scale 4 (`BigDecimal`), phép nhân cắt scale ở 8 và chặn vượt quá `300` chữ số phần nguyên (`422 PAYROLL_FORMULA_OVERFLOW`), kết quả mỗi khoản làm tròn đồng (`HALF_UP`). Biến trần bảo hiểm tách riêng `tran_bhxh_bhyt` (`BHXH`) và `tran_bhyt` (`BHYT`). Chu trình được phát hiện bằng DFS 3 màu và thứ tự tính xác định bằng Kahn topological sort.
- **Hàm `pit(...)` (TASK-074 Q1):** Đọc trực tiếp biểu thuế `PIT_BRACKET` hiệu lực tại tháng cần tính thay vì hard-code bậc thuế trong công thức.
- **Hệ số OT tách khỏi chấm công (TASK-074 Q2, BR-27):** Lưu tại `pay_overtime_rate` dưới quyền `PAYROLL:UPDATE`, mặc định `150% / 200% / 300%` (Điều 98 BLLĐ 2019).
- **Biểu thuế TNCN luỹ tiến (TASK-074 Q3, AC7):** Bậc đầu phải bắt đầu từ `0`, các bậc sau nối tiếp khít `next.fromAmount == prev.toAmount` (chặn cả chồng khoảng lẫn khoảng hở), chỉ bậc cao nhất có `toAmount = null`.
- **Chạy thử trước khi có bảng lương cá nhân (`US-31`):** Vì `pay_employee_salary` (`TASK-075`) chưa triển khai, biến lương gốc cho phép nhập tay qua `variableOverrides`; biến công lấy từ `AttendanceFacade.employeeMonthSummary` nếu tháng đã lập bảng công, hoặc fallback `cong_chuan = standardWorkdays` và `0` khi chưa có bảng công.

## Sources
- [US-30](../ba/stories/US-30-cau-hinh-khoan-luong-va-cong-thuc.md), [US-31](../ba/stories/US-31-chay-thu-cong-thuc-luong.md), [US-32](../ba/stories/US-32-bang-bao-hiem-va-thue-tncn-theo-ngay-hieu-luc.md), [UC-19](../ba/use-cases/UC-19-cau-hinh-cong-thuc-luong.md), [REQUIREMENTS.md](../ba/REQUIREMENTS.md) (`BR-26`, `BR-27`, `BR-28`), [ADR-0007](../adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md).
