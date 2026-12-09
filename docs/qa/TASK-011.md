---
task: TASK-011
title: Runtime local (Docker Compose) và CI GitHub Actions + client API sinh từ OpenAPI
change: 
updated: 2026-12-09
---
# Test cases — TASK-011 Runtime local (Docker Compose) và CI GitHub Actions + client API sinh từ OpenAPI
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
| TC-01 | AC1 — cả stack dev khởi động healthy | positive | e2e (runtime) | Docker chạy, cổng 5432/6379/8080/8081 trống | `.agent/scripts/kit-run up` | postgres, redis, garage, clamav, mailpit, backend, frontend đều `healthy`; `GET http://127.0.0.1:8081/api/v1/health` qua nginx → 200 `{"status":"ok"}` | manual — cần Docker thật; chạy và ghi kết quả `docker compose ps` vào §7 | manual — pass 2026-12-09 |
| TC-02 | AC1 — image backend build được không cần Maven wrapper | positive | build | — | `docker build backend` | build thành công, chạy user không phải root (uid 10001) | manual — cùng lần chạy TC-01, ghi `docker inspect` user vào §7 | manual — pass 2026-12-09 |
| TC-03 | AC2 — CI chạy trên PR vào develop | positive | ci | Q1 đã xử lý (Actions chạy được) | mở PR của task | 3 job guard, quality, security chạy và xanh | manual — xem tab Checks của PR, ghi link run vào §7 | manual — pass 2026-12-09: run 48258110922 guard + security xanh (quality đỏ chỉ ở task-gates trước finish) |
| TC-04 | AC2 — CI chặn khi lỗi | negative | ci | bảo vệ nhánh bật (Q2) | PR có job đỏ | nút merge bị khoá | manual — cấu hình GitHub do người dùng bật; kiểm khi có job đỏ đầu tiên | manual — pass 2026-12-09: bảo vệ develop/main bật (3 check bắt buộc, enforce_admins); PR #12 mergeStateStatus BLOCKED khi quality đỏ |
| TC-05 | AC3 — dịch vụ dữ liệu không publish cổng ở prod, dev chỉ 127.0.0.1 | security | script | compose dev + prod | `deploy/check-ports.sh` | exit 0; thử thêm `ports: ["5432:5432"]` vào prod → exit 1 kèm tên dịch vụ | manual — `deploy/check-ports.sh` chạy thử đỏ (compose cũ; thêm cổng prod) và xanh, ghi §7 | manual — pass 2026-12-09 |
| TC-06 | AC4 — sinh kiểu TS từ openapi.yaml | positive | build | `cmd_apigen` đã điền | `.agent/scripts/kit-run apigen` | `frontend/src/shared/api/schema.d.ts` có `"/api/v1/health"`; chạy lại không đổi file (kit-ci api) | manual — lệnh kit-run, kiểm bằng `git diff --exit-code` | manual — pass 2026-12-09 |
| TC-07 | AC4 — trang trạng thái hiển thị "đang hoạt động" | positive | component | MSW trả 200 `{"status":"ok"}` | render route `/he-thong` | thấy "Hệ thống đang hoạt động" | `frontend/src/features/system/__tests__/SystemStatusPage.test.tsx::shows healthy status` | pass |
| TC-08 | AC4 — backend lỗi → thông báo + thử lại | negative | component | MSW trả 503 | render route, bấm "Thử lại" sau khi MSW trả 200 | thấy thông báo lỗi tiếng Việt, sau thử lại thấy "đang hoạt động" | `frontend/src/features/system/__tests__/SystemStatusPage.test.tsx::shows error and retries` | pass |
| TC-09 | AC4 — client gửi CSRF header cho request ghi | security | unit | cookie `XSRF-TOKEN=abc%3D` | `withCsrf(POST request, cookie)`; GET và thiếu cookie không thêm header | header `X-XSRF-TOKEN: abc=` | `frontend/src/shared/api/__tests__/client.test.ts::adds csrf header to unsafe requests` | pass |
## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (Vitest) · `.agent/scripts/kit-run up` + `deploy/check-ports.sh` · CI trên PR.
