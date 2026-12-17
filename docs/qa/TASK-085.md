---
task: TASK-085
title: Sửa lệch múi giờ UTC/VN trong test giữ tài liệu và bút danh hoá
change: 
updated: 2026-12-17
---
# Test cases — TASK-085 Sửa lệch múi giờ UTC/VN trong test giữ tài liệu và bút danh hoá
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
| TC-01 | AC1 — Giữ ranh giới 2 năm theo giờ VN khi JVM chạy ở UTC | boundary | integration | JVM `TZ=UTC`, `empY.leaving_on = todayVn.minusYears(2)` | Chạy `restrictsNonMandatoryDocumentsAfterTwoYearsToDataAdmin` trong `TZ=UTC` | HR gọi `/api/v1/documents/{id}/download-url` trả về HTTP 200 | `backend/src/test/java/vn/hrmpig/document/DocumentRetentionIntegrationTest.java::restrictsNonMandatoryDocumentsAfterTwoYearsToDataAdmin` | pass |
| TC-02 | AC2 — Giữ ranh giới 10 năm / 5 năm bút danh hoá theo giờ VN khi JVM chạy ở UTC | boundary | integration | JVM `TZ=UTC`, `exactEmp` mốc 10 năm và `boundaryB` mốc 5 năm theo `todayVn` | Chạy `respectsCompanyRetentionBoundaryAndIsIdempotent` trong `TZ=UTC` | `exactEmp` và `boundaryB` có `pseudonym == null`; `pastB` được gán `PSN-...` idempotent | `backend/src/test/java/vn/hrmpig/employee/PseudonymizationIntegrationTest.java::respectsCompanyRetentionBoundaryAndIsIdempotent` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Kiểm tra ranh giới đúng 2 năm / 5 năm / 10 năm khi lệch ngày giữa `UTC` và `Asia/Ho_Chi_Minh`.
- [x] **Validation (Negative):** n/a — không thay đổi validation đầu vào.
- [x] **Security & Authorization:** Kiểm tra lại HR/Admin vẫn bị 403 cho giấy tờ quá hạn > 2 năm và Data Admin vẫn xem được 200.
- [x] **State & Business Rules:** Nhân viên đủ điều kiện vẫn được bút danh hoá; ranh giới đúng ngày không bị bút danh hoá sớm.
- [x] **Concurrency & Idempotency:** Kiểm tra `pseudonymizeDue(todayVn)` chạy lần 2 trả về `0`.
- [x] **External Failures:** n/a — không thay đổi tích hợp ngoài.

## Run
`cd backend && TZ=UTC mvn -B -Dtest=NO_UNIT -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=DocumentRetentionIntegrationTest,PseudonymizationIntegrationTest verify -Djacoco.skip=true`
`.agent/scripts/kit-run check`

## Execution
- Date: 2026-12-17 — TC-01, TC-02 pass dưới `TZ=UTC` và toàn bộ `kit-run check` pass.
