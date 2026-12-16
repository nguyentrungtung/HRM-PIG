---
task: TASK-084
title: Hardening sau review TASK-074: công thức AST, chạy thử, BH thuế và cô lập cache UI
change: 
updated: 2026-12-16
---
# Test cases — TASK-084 Hardening sau review TASK-074: công thức AST, chạy thử, BH thuế và cô lập cache UI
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
| TC-01 | AC1 — Given bảng công `CLOSED` hoặc `DRAFT` có `lateBucket` theo rule cũ When đổi `lateBuckets` / `fixedStandardDays` / ký hiệu lễ rồi gọi `employeeMonthSummary` Then không lỗi mảng và tháng `CLOSED` giữ nguyên số liệu snapshot | positive + regression | unit + integration | Bảng công `CLOSED` lưu snapshot trong `att_timesheet_version` và bảng `DRAFT` có ngày `lateBucket=3`, sau đó cập nhật `AttendanceRule` còn 1 bucket | Gọi `TimesheetSummaryReader.read` và `MonthTotals.of` | Không ném `ArrayIndexOutOfBoundsException`; tháng `CLOSED` trả đúng tổng hợp từ snapshot | `backend/src/test/java/vn/hrmpig/workflow/TimesheetIntegrationTest.java` (to be added) | todo |
| TC-02 | AC2 — Given `BHXH` cap 40M, `BHYT` cap 20M, `luong_dong_bh = 30M` When chạy thử công thức dùng `tran_bhyt` và công thức dùng `tran_bhxh_bhyt` Then BHYT tính theo trần 20M (`300.000` với `1.5%`) và công thức `tran_bhxh_bhyt` vẫn tương thích | positive | unit + integration | Bảng `INSURANCE` có `BHXH` cap 40M, `BHYT` (1.5%) cap 20M | Gọi `DryRunService.dryRun` cho `min(luong_dong_bh, tran_bhyt) * ty_le_bhyt_nld` và `min(luong_dong_bh, tran_bhxh_bhyt) * ty_le_bhxh_nld` | Khoản BHYT trả `300000`, khoản BHXH vẫn giữ tương thích | `backend/src/test/java/vn/hrmpig/payroll/internal/service/DryRunServiceTest.java` (to be added) | todo |
| TC-03 | AC3 — Given tháng chưa có bảng `INSURANCE` hoặc `FAMILY_DEDUCTION` hiệu lực When chạy thử công thức dùng biến BH/giảm trừ (không override) vs có `variableOverrides` hoặc không dùng biến đó Then báo `422 PAYROLL_TAX_TABLE_MISSING` nếu thiếu, thành công nếu có override hoặc không tham chiếu | negative + positive | unit + integration | Tháng chưa có `INSURANCE` hoặc `FAMILY_DEDUCTION` | Gọi `DryRunService.dryRun` cho 3 trường hợp | Trường hợp thiếu cấu hình trả 422 `PAYROLL_TAX_TABLE_MISSING`; có override hoặc không tham chiếu chạy 200 | `backend/src/test/java/vn/hrmpig/payroll/internal/service/DryRunServiceTest.java` (to be added) | todo |
| TC-04 | AC4 — Given chuỗi phép nhân bình phương nhiều bước vượt ngưỡng 24 chữ số phần nguyên When chạy thử Then `FormulaEvaluator` chặn trước khi nhân với `422 PAYROLL_FORMULA_OVERFLOW` | boundary + security | unit | Chuỗi `a0=1000000000`, `a1=a0*a0`, `a2=a1*a1` | Gọi `FormulaEvaluator.evaluate` | Ném `BusinessException(PAYROLL_FORMULA_OVERFLOW)` trước phép nhân quá cỡ | `backend/src/test/java/vn/hrmpig/payroll/internal/service/formula/FormulaEvaluatorTest.java` (to be added) | todo |
| TC-05 | AC5 — Given `" BHXH "` có khoảng trắng, `month=2026-13`, `items:[null]`, hoặc biểu thức `"  1"` When gọi API payroll Then `"BHXH"` lưu sạch không khoảng trắng, `month=2026-13` và `items:[null]` trả `400 VALIDATION_FAILED`, `"  1"` giữ nguyên offset AST | negative + boundary | unit + integration | Request với các input biên trên | Gọi `TaxCalculator`, `TaxTableController`, `SaveFormulaSetRequest`, `DryRunRequest`, `FormulaSetValidator` | Chuẩn hoá `"BHXH"`, 400 cho input lỗi, offset khớp chuỗi biểu thức | `backend/src/test/java/vn/hrmpig/payroll/PayrollIntegrationTest.java` (to be added) | todo |
| TC-06 | AC6 — Given user A xem dữ liệu lương rồi hết phiên (401) và user B (không có `PAYROLL:VIEW`) đăng nhập lại trên cùng trình duyệt When B vào trang lương Then không thấy dữ liệu cache của A | security | component | QueryClient đang giữ cache `payrollKeys` của user A | Kích hoạt `onUnauthorized` (401) hoặc `useLogin` với user B, render `FormulaSetsPage` | `queryClient.clear()` xoá sạch cache; B không thấy công thức của A | `frontend/src/features/payroll/__tests__/payroll.test.tsx` (to be added) | todo |
| TC-07 | AC7 — Given mở sửa khoản A trong `FormulaItemModal` rồi đóng và mở sửa khoản B (hoặc Thêm mới) When mở modal Then form chứa đúng dữ liệu của B hoặc rỗng cho Thêm mới | state | component | `FormulaItemModal` với danh sách 2 khoản A, B | Mở A -> đóng -> mở B -> đóng -> mở Thêm mới | Không còn dữ liệu của A sót lại trong form | `frontend/src/features/payroll/__tests__/payroll.test.tsx` (to be added) | todo |
| TC-08 | AC8 (part 1) — Given đang sửa nháp ở phiên bản 1 và có phiên bản 2 lưu ở nền (refetch cập nhật `activeQuery`) When bấm Lưu phiên bản mới Then vẫn gửi `expectedVersionNumber=1` và bị backend từ chối 409 | concurrency + state | component | `FormulaSetsPage` tải v1, sửa 1 khoản, refetch trả v2 | Bấm Lưu phiên bản mới | Payload gửi `expectedVersionNumber: 1` | `frontend/src/features/payroll/__tests__/payroll.test.tsx` (to be added) | todo |
| TC-09 | AC8 (part 2) — Given đang sửa nháp công thức hoặc hệ số OT ở công ty A When chuyển sang công ty B (cùng `version`) Then nháp công thức, modal, lịch sử và form OT được reset theo công ty B | state | component | Chuyển `workingCompany` từ A sang B | Chỉnh nháp ở A / OT ở A -> đổi công ty sang B | Nháp công thức và form OT hiển thị dữ liệu của B | `frontend/src/features/payroll/__tests__/tax-tables.test.tsx` (to be added) | todo |
| TC-10 | AC9 — Given tài khoản chỉ có `PAYROLL:VIEW` (không có `EMPLOYEES:VIEW`) trong phạm vi đơn vị U When tìm nhân viên trên `FormulaDryRunPage` Then gọi `/companies/{id}/payroll-employees`, chỉ thấy nhân viên trong đơn vị U và chạy thử thành công | security + positive | integration + component | Tài khoản có `PAYROLL:VIEW` giới hạn đơn vị U, không có `EMPLOYEES:VIEW` | Gọi `GET /companies/{id}/payroll-employees?q=...` và chọn trên `FormulaDryRunPage` | Trả 200 đúng nhân viên thuộc U; nhân viên ngoài U không xuất hiện | `backend/src/test/java/vn/hrmpig/payroll/PayrollIntegrationTest.java` (to be added) | todo |
| TC-11 | AC9 (docs) — Kiểm tài liệu `docs/modules/payroll.md` | positive | manual | Đọc `docs/modules/payroll.md` và `PayrollFacade.java` | Đối chiếu tên method `effectiveTaxTables(companyId, month)` | Khớp chính xác tên method và tham số | `docs/modules/payroll.md` | todo |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Khoảng trắng đầu/cuối ở mã BH (`" BHXH "`) và biểu thức (`"  1"`), độ lớn phép nhân AST (`<= 24` chữ số nguyên được phép, `> 24` trả `PAYROLL_FORMULA_OVERFLOW`), `lateBucket` vượt số lượng bucket hiện hành trong `MonthTotals.of`, tối đa 20 nhân viên ở `/payroll-employees`.
- [x] **Validation (Negative):** `month=2026-13` trả `400 VALIDATION_FAILED`, `{"items":[null]}` ở `SaveFormulaSetRequest` và `DryRunRequest` trả `400 VALIDATION_FAILED`.
- [x] **Security & Authorization:** CWE-400 chặn DoS `BigDecimal` tại endpoint chỉ đòi `PAYROLL:VIEW`; CWE-524 xoá cache React Query khi 401/đăng nhập mới và kiểm `PAYROLL:VIEW` trên UI; `/payroll-employees` đòi `PAYROLL:VIEW` và lọc theo `caller.reaches(...)` (không đòi `EMPLOYEES:VIEW`).
- [x] **State & Business Rules:** Tháng `CLOSED` đọc từ `att_timesheet_version.snapshot`; thiếu bảng `INSURANCE` / `FAMILY_DEDUCTION` (không override) trả `422 PAYROLL_TAX_TABLE_MISSING`; chuyển công ty reset nháp công thức, modal, lịch sử và form OT; `FormulaItemModal` không giữ form state cũ giữa các lần mở.
- [x] **Concurrency & Idempotency:** Lưu nháp `FormulaSetsPage` gửi đúng `baseVersionNumber` gốc lúc bắt đầu sửa để backend kiểm xung đột `409` dù query nền vừa refetch phiên bản mới hơn.
- [x] **External Failures:** N/A — toàn bộ xử lý nội bộ module `attendance`, `payroll` và state frontend; không gọi dịch vụ ngoài.

## Run
`env -C /Users/tungnt/Desktop/Project/HRM-TASK-084 .agent/scripts/kit-run testcov`
