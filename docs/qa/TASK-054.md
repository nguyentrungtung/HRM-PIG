---
task: TASK-054
title: Nâng agent-kit lên 0.27 và thêm module obsidian
change: 
updated: 2026-12-11
---
# Test cases — TASK-054 Nâng agent-kit lên 0.27 và thêm module obsidian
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
| TC-01 | AC1 — Given HRM ở kit 0.25 When chạy `kit upgrade` + `kit add obsidian` Then `kit.lock` ghi 0.27.0, có module obsidian và không còn file `*.kit-new` | positive | manual | HRM kit 0.25.0 | `grep kit_version .agent/kit.lock`; `grep modules .agent/kit.lock`; `git ls-files -o --exclude-standard \| grep kit-new` | 0.27.0; có obsidian; không có kit-new | manual — kiểm tra cài đặt công cụ, không có code ứng dụng | pass |
| TC-02 | AC2 — Given task mới tạo sau nâng cấp When `kit-task new` Then task có `template: 4` và bảng `### Docs impact` (thêm dòng BA của HRM) | positive | manual | sau nâng cấp | `grep template: .agent/tasks/_TEMPLATE.md`; đếm dòng bảng Docs impact | `template: 4`, bảng 9 dòng có BA | manual — template của công cụ | pass |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
Các lệnh ở cột Steps; thêm `.agent/scripts/kit-run check`.
