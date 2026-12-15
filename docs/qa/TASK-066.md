---
task: TASK-066
title: Xoá ngày kết thúc khi đổi hợp đồng sang không xác định thời hạn
change: 
updated: 2026-12-15
---
# Test cases — TASK-066 Xoá ngày kết thúc khi đổi hợp đồng sang không xác định thời hạn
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
| TC-01 | AC1 — Cho hợp đồng có ngày kết thúc, When người dùng đổi loại sang "Không xác định thời hạn" Then ô "Đến ngày" bị khoá và trống, và hợp đồng lưu với `endDate: null`. | positive | component | Form thêm hợp đồng đã chọn khoảng 01/07/2026 – 30/06/2027 | Đổi loại sang Không xác định thời hạn → Lưu | Ô Đến ngày khoá và trống, ô Từ ngày giữ 01/07/2026; gửi `endDate: null` | frontend/src/features/employee/__tests__/contracts.test.tsx::clears the end date when the contract becomes indefinite (TASK-066 AC1) | pass |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd frontend && npx vitest run src/features/employee/__tests__/contracts.test.tsx`
