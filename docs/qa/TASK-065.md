---
task: TASK-065
title: Báo lỗi tạm ứng rõ ràng, ô nhập tiền VND dùng chung, chọn khoảng ngày
change: 
updated: 2026-12-15
---
# Test cases — TASK-065 Báo lỗi tạm ứng rõ ràng, ô nhập tiền VND dùng chung, chọn khoảng ngày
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
| TC-01 | AC1 — Given người dùng không phải nhân viên đang làm việc của công ty When gửi đề nghị tạm ứng và backend trả `ADVANCE_INVALID_EMPLOYEE` Then form hiện "Tài khoản của bạn chưa gắn với hồ sơ nhân viên đang làm việc tại công ty này nên không thể đề nghị tạm ứng"; các mã `ADVANCE_*` còn lại cũng có câu riêng | positive | unit + component | Backend trả 422 `ADVANCE_INVALID_EMPLOYEE` | Mở "Đề nghị tạm ứng", nhập 100000 + mục đích, Gửi | Hiện câu "Tài khoản của bạn chưa gắn với hồ sơ nhân viên…"; 11 mã `ADVANCE_*` đều có câu riêng; mã lạ → câu chung | frontend/src/features/advance/__tests__/errors.test.ts::advanceErrorKey (TASK-065); frontend/src/features/advance/__tests__/advance.test.tsx::explains a refusal for a non-employee and labels the cancel button (TASK-065) | pass |
| TC-02 | AC2 — Given modal bất kỳ của module tạm ứng When mở ra Then nút huỷ hiện "Huỷ" thay vì khoá `common.actions.cancel` | positive | component | Quyền ADVANCES:CREATE | Mở modal tạo tạm ứng | Nút "Huỷ" | frontend/src/features/advance/__tests__/advance.test.tsx::explains a refusal for a non-employee and labels the cancel button (TASK-065) | pass |
| TC-03 | AC3 — Given ô nhập tiền dùng chung `MoneyInput` When nhập 1500000 Then ô hiện `1.500.000` kèm hậu tố ₫ và giá trị form là số 1500000; When dán "1.500.000 ₫" Then giá trị là 1500000 | positive / boundary | unit + component | — | Gõ 1500000; dán "2.000.000 ₫"; parse "", "abc", "1,500,000" | Hiện 1.500.000 + ₫, form nhận 1500000 / 2000000; rỗng → null; MAX_VND là safe integer | frontend/src/shared/ui/__tests__/money-input.test.tsx::MoneyInput (TASK-065); frontend/src/shared/ui/__tests__/money-input.test.tsx::money helpers (TASK-065) | pass |
| TC-04 | AC4 — Given các ô tiền ở tạo tạm ứng, chi tiền, dòng quyết toán, tạo tài sản từ dòng và form tài sản When hiển thị Then đều dùng `MoneyInput` và vẫn bị chặn khi để trống hoặc nhỏ hơn mức tối thiểu | negative | component | Form có rule required + min | Gửi khi trống; gõ 500 với min 1000 | Báo bắt buộc / tối thiểu, không gửi; 5 ô tiền dùng MoneyInput (kiểm bằng tay trên trình duyệt: 12.500.000 ₫) | frontend/src/shared/ui/__tests__/money-input.test.tsx::still validates required and minimum; frontend/src/features/advance/__tests__/advance.test.tsx::explains a refusal for a non-employee and labels the cancel button (TASK-065) | pass |
| TC-05 | AC5 — Given form hợp đồng When chọn khoảng ngày bằng một RangePicker Then gửi `startDate`/`endDate` đúng `yyyy-MM-dd`; hợp đồng không thời hạn thì khoá ô ngày kết thúc và gửi `endDate: null` | positive / negative | component | Nhân viên có hợp đồng sắp hết hạn | Chỉ nhập ngày đầu → Lưu; kết thúc = bắt đầu → Lưu; sửa kết thúc 14/06/2027 → Lưu; loại không xác định thời hạn | Báo cần ngày kết thúc; báo phải sau ngày bắt đầu; gửi 2026-06-15/2027-06-14; không thời hạn khoá ô kết thúc, gửi endDate null | frontend/src/features/employee/__tests__/contracts.test.tsx::validates the end date and shows the status; frontend/src/features/employee/__tests__/contracts.test.tsx::sends an indefinite contract without an end date (TASK-065 AC5) | pass |
| TC-06 | AC6 — Given form thêm kiêm nhiệm When chọn khoảng ngày (ngày kết thúc để trống được) bằng RangePicker Then gửi đúng `startDate`/`endDate`; form điều chuyển vẫn chỉ có một ngày hiệu lực | positive / boundary | component | Nhân viên có vị trí chính | Kiêm nhiệm 01/03/2027–31/12/2027; kiêm nhiệm chỉ có ngày đầu; điều chuyển | Gửi đúng startDate/endDate; endDate null khi để trống; điều chuyển vẫn một ô ngày hiệu lực | frontend/src/features/employee/__tests__/assignments.test.tsx::adds a concurrent post with one range picker (TASK-065 AC6); frontend/src/features/employee/__tests__/assignments.test.tsx::leaves the end of a concurrent post open (TASK-065 AC6); frontend/src/features/employee/__tests__/assignments.test.tsx::transfers an employee and shows the history | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** rỗng, chuỗi không có số, dấu phân cách lạ, MAX_VND (TC-03); dưới mức tối thiểu (TC-04).
- [x] **Validation (Negative):** thiếu tiền / thiếu ngày bắt đầu / ngày kết thúc không sau ngày bắt đầu (TC-04, TC-05).
- [x] **Security & Authorization:** n/a — không đổi quyền; 403 vẫn map về câu "không có quyền" như cũ.
- [x] **State & Business Rules:** người không phải nhân viên bị từ chối với câu rõ ràng (TC-01); huỷ sau khi chi có câu riêng (`ADVANCE_CANNOT_CANCEL`).
- [x] **Concurrency & Idempotency:** n/a — không đổi luồng gửi; `COMMON_CONFLICT` vẫn map như cũ.
- [x] **External Failures:** lỗi mạng / mã lạ rơi về câu chung (TC-01).

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd frontend && npx vitest run src/shared/ui/__tests__/money-input.test.tsx src/features/advance src/features/employee/__tests__/contracts.test.tsx src/features/employee/__tests__/assignments.test.tsx` (hoặc `.agent/scripts/kit-run test`)
