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
| TC-01 | AC1 — Given người dùng không phải nhân viên đang làm việc của công ty When gửi đề nghị tạm ứng và backend trả `ADVANCE_INVALID_EMPLOYEE` Then form hiện "Tài khoản của bạn chưa gắn với hồ sơ nhân viên đang làm việc tại công ty này nên không thể đề nghị tạm ứng"; các mã `ADVANCE_*` còn lại cũng có câu riêng | positive | unit | | | | | todo |
| TC-02 | AC2 — Given modal bất kỳ của module tạm ứng When mở ra Then nút huỷ hiện "Huỷ" thay vì khoá `common.actions.cancel` | positive | unit | | | | | todo |
| TC-03 | AC3 — Given ô nhập tiền dùng chung `MoneyInput` When nhập 1500000 Then ô hiện `1.500.000` kèm hậu tố ₫ và giá trị form là số 1500000; When dán "1.500.000 ₫" Then giá trị là 1500000 | positive | unit | | | | | todo |
| TC-04 | AC4 — Given các ô tiền ở tạo tạm ứng, chi tiền, dòng quyết toán, tạo tài sản từ dòng và form tài sản When hiển thị Then đều dùng `MoneyInput` và vẫn bị chặn khi để trống hoặc nhỏ hơn mức tối thiểu | positive | unit | | | | | todo |
| TC-05 | AC5 — Given form hợp đồng When chọn khoảng ngày bằng một RangePicker Then gửi `startDate`/`endDate` đúng `yyyy-MM-dd`; hợp đồng không thời hạn thì khoá ô ngày kết thúc và gửi `endDate: null` | positive | unit | | | | | todo |
| TC-06 | AC6 — Given form thêm kiêm nhiệm When chọn khoảng ngày (ngày kết thúc để trống được) bằng RangePicker Then gửi đúng `startDate`/`endDate`; form điều chuyển vẫn chỉ có một ngày hiệu lực | positive | unit | | | | | todo |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
