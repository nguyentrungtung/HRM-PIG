---
task: TASK-075
title: Lương: hồ sơ lương và nhập dữ liệu đầu kỳ
change: 
updated: 2026-12-17
---
# Test cases — TASK-075 Lương: hồ sơ lương và nhập dữ liệu đầu kỳ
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
| TC-01 | AC1 — Mức lương theo ngày hiệu lực | positive | integration + unit | NV X có lương cơ bản 10.000.000 từ 01/01 và 12.000.000 từ 01/04 | GET salaries & `PayrollFacade.effectiveSalary` cho tháng 3 và tháng 4; chạy thử công thức tháng 4 không override tay | Tháng 3 trả `10.000.000`; tháng 4 trả `12.000.000`; `DryRunService` dùng `12.000.000` nguồn `SALARY` | `backend/src/test/java/vn/hrmpig/payroll/EmployeeSalaryIntegrationTest.java` | todo |
| TC-02 | AC1/AC2 — Tạo, sửa, xoá mốc lương & trường mã hoá trong DB | positive / boundary | integration | NV X thuộc công ty A; HR có `PAYROLL:*` + `SENSITIVE:VIEW` | POST tạo mốc, PUT sửa phụ cấp/người phụ thuộc (`0..50`), DELETE mốc; kiểm raw DB `bytea` | Lưu mã hoá ciphertext (không chứa plaintext); CRUD hợp lệ; `0` VND và `0` người phụ thuộc hợp lệ | `backend/src/test/java/vn/hrmpig/payroll/EmployeeSalaryIntegrationTest.java` | todo |
| TC-03 | AC2 — Chặn truy cập khi thiếu `SENSITIVE:VIEW` hoặc sai phạm vi/công ty | security | integration | Quản lý có `PAYROLL:VIEW` nhưng KHÔNG có `SENSITIVE:VIEW`; HR công ty B | Gọi GET/POST/PUT/DELETE salaries, chạy thử `DryRunService`, và POST import lương bằng Quản lý; HR công ty B gọi NV công ty A | Quản lý nhận `403`; `DryRunService` không lộ số liệu hồ sơ lương; HR công ty B nhận `404` (RLS) | `backend/src/test/java/vn/hrmpig/payroll/EmployeeSalaryIntegrationTest.java` | todo |
| TC-04 | AC3 — Ghi nhật ký truy cập & thao tác dữ liệu nhạy cảm (`audit_log`) | positive | integration | HR có `PAYROLL:*` + `SENSITIVE:VIEW` | Mở danh sách/chi tiết lương NV X, tạo mới, cập nhật, xoá, và nhập Excel lương | `audit_log` có đủ bản ghi `VIEW_SENSITIVE`, `CREATE`, `UPDATE`, `DELETE` với tên trường, không chứa giá trị tiền | `backend/src/test/java/vn/hrmpig/payroll/EmployeeSalaryIntegrationTest.java` | todo |
| TC-05 | AC4 — Nhập đầu kỳ lương idempotent theo `(company_id, employee_id, effective_from)` | positive / idempotency | integration | 3 NV đang làm việc; file Excel hợp lệ theo template | POST import lần 1; sửa mức lương của 1 dòng cùng `effective_from` và POST import lần 2 | Lần 1 tạo 3 bản ghi; lần 2 cập nhật đúng bản ghi trùng khoá, tổng số bản ghi không tăng trùng và có `audit_log` | `backend/src/test/java/vn/hrmpig/payroll/SalaryOpeningImportIntegrationTest.java` | todo |
| TC-06 | AC6 — Nhập đầu kỳ lương lỗi 1 dòng rollback toàn bộ (all-or-nothing) | negative | integration | File Excel lương 5 dòng: dòng 3 sai mã NV hoặc lương âm | POST `/employee-salaries/opening-imports` | Trả `422 COMMON_IMPORT_ROWS_INVALID` chỉ rõ dòng 3; DB không ghi bất kỳ dòng nào trong 4 dòng hợp lệ | `backend/src/test/java/vn/hrmpig/payroll/SalaryOpeningImportIntegrationTest.java` | todo |
| TC-07 | AC5 — Nhập đầu kỳ tài sản 50 dòng gắn người giữ theo mã NV + idempotency | positive / idempotency | integration | 50 NV hợp lệ, loại tài sản `LT`; file Excel 50 dòng | POST `/assets/opening-imports` lần 1; POST lại nguyên file lần 2 | Lần 1 tạo 50 `ast_asset` trạng thái `IN_USE` + 50 `ast_asset_event(ASSIGNED)`; lần 2 không tạo tài sản trùng và không sinh thêm event thừa | `backend/src/test/java/vn/hrmpig/asset/AssetOpeningImportIntegrationTest.java` | todo |
| TC-08 | AC6 — Nhập đầu kỳ tài sản lỗi 1 dòng rollback toàn bộ & kiểm quyền `ASSETS:CREATE` | negative / security | integration | File 10 dòng có 1 dòng sai mã NV hoặc thiếu ngày cấp hoặc sai mã loại; user thiếu `ASSETS:CREATE` | POST `/assets/opening-imports` | Trả `422 COMMON_IMPORT_ROWS_INVALID`, 0 tài sản được tạo; user thiếu quyền trả `403` | `backend/src/test/java/vn/hrmpig/asset/AssetOpeningImportIntegrationTest.java` | todo |
| TC-09 | Boundary & Validation — Ngày hiệu lực trùng khi CRUD (409), giá trị âm, file > 10MB / sai header | boundary / negative | unit + integration | Dữ liệu mẫu | POST trùng `effectiveFrom` qua CRUD; số âm; file rỗng/thiếu cột bắt buộc | CRUD trùng trả `409 PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS`; validation trả `422`; file lỗi trả `422 COMMON_IMPORT_FILE_INVALID` | `backend/src/test/java/vn/hrmpig/payroll/SalaryOpeningImportIntegrationTest.java` | todo |
| TC-10 | AC2 — Frontend tab Lương ẩn khi thiếu `SENSITIVE:VIEW` hoặc `PAYROLL:VIEW` | security | component | MSW với user Quản lý (không `SENSITIVE:VIEW`) và HR (đủ quyền) | Render `EmployeePage` cho Quản lý và cho HR | Với Quản lý: tab "Lương" không hiện và không có request GET `/salaries`; với HR: tab hiện, đủ 4 trạng thái Empty/Loading/Error/Success | `frontend/src/features/payroll/__tests__/employeeSalary.test.tsx` | todo |
| TC-11 | AC4/AC5/AC6 — Frontend panel nhập đầu kỳ lương & tài sản | positive / negative | component | MSW giả lập tải template, import thành công và 422 lỗi dòng | Render `EmployeeImportPage` (hoặc panel đầu kỳ), kiểm ẩn panel lương nếu thiếu `SENSITIVE:VIEW` | Hiển thị số dòng thành công hoặc bảng lỗi + tải file lỗi | `frontend/src/features/employee/__tests__/openingImports.test.tsx` | todo |
| TC-12 | E2E — Tạo/xem mốc lương trên tab Lương & chạy nhập đầu kỳ | positive | e2e | Stack dev + seed | Đăng nhập HR, mở hồ sơ nhân viên → tab Lương → thêm mốc lương mới; mở trang Nhập dữ liệu | Mốc lương mới hiển thị đúng thứ tự hiệu lực | `frontend/e2e/payroll-salary.spec.ts` | todo |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Lương và phụ cấp `0` VND, `0` người phụ thuộc, giới hạn file 10 MB / 5.000 dòng, chuỗi cắt khoảng trắng.
- [x] **Validation (Negative):** Thiếu trường bắt buộc, giá trị âm, ngày sai định dạng `dd/mm/yyyy`, trùng `effectiveFrom` (409), thiếu cột header Excel.
- [x] **Security & Authorization:** 401 chưa đăng nhập, 403 thiếu `PAYROLL:*` / `SENSITIVE:VIEW` / `ASSETS:CREATE` hoặc ngoài phạm vi `CallerAccess.reaches`, 404 khác công ty (RLS), `DryRunService` không lộ lương thật khi thiếu `SENSITIVE:VIEW`.
- [x] **State & Business Rules:** All-or-nothing rollback khi có bất kỳ dòng lỗi (`BR-08`, `BR-44`), tài sản có người giữ bắt buộc ngày cấp và chuyển `IN_USE`, không có người giữ ở `IN_STOCK`.
- [x] **Concurrency & Idempotency:** Nhập lại file Excel cùng khoá cập nhật idempotent không tạo trùng bản ghi hay sự kiện lịch sử thừa (`AC4`, `AC5`).
- [x] **External Failures:** Lỗi đọc file Excel hỏng / zip bomb (`WorkbookGuard`), lỗi mạng/422 trên UI hiển thị thông báo rõ ràng.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (BE: `mvn -Dtest='*EmployeeSalary*,*OpeningImport*' test`; FE: `npx vitest run src/features/payroll src/features/employee`) · `.agent/scripts/kit-run testcov`
