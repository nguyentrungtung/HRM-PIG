---
task: TASK-046
title: Mô hình lỗi RFC 9457, BaseEntity, cache bật/tắt và test tích hợp (tách từ TASK-009)
change: 
updated: 2026-12-09
---
# Test cases — TASK-046 Mô hình lỗi RFC 9457, BaseEntity, cache bật/tắt và test tích hợp (tách từ TASK-009)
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
| TC-01 | AC1 — lỗi nghiệp vụ → problem+json | negative | unit | controller test ném `BusinessException(CommonErrorCode.X)` | gọi endpoint kèm header `X-Correlation-Id: abc` | status theo ErrorCode, `application/problem+json`, có `code`, `correlationId=abc`, không có `trace`/`exception` | `backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java::businessExceptionBecomesProblem` | pass |
| TC-02 | AC1 — lỗi validation → 400 có danh sách trường | negative | unit | request record có `@NotBlank` | gửi body thiếu trường | 400, `errors[0].field` đúng tên trường | `backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java::validationErrorListsFields` | pass |
| TC-03 | AC1 — lỗi không lường trước → 500 không lộ chi tiết | negative | unit | controller ném `RuntimeException("secret")` | gọi | 500, `detail` không chứa "secret", có `correlationId` | `backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java::unexpectedErrorHidesDetails` | pass |
| TC-04 | AC1 — không có header thì tự sinh correlationId | boundary | unit | không gửi `X-Correlation-Id` | gọi endpoint lỗi | `correlationId` là UUID, header phản hồi có cùng giá trị | `backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java::generatesCorrelationIdWhenMissing` | pass |
| TC-05 | AC2 — tắt cache toàn bộ | positive | unit | `app.cache.enabled=false` | `ApplicationContextRunner` nạp `CacheConfig` | bean `CacheManager` là `NoOpCacheManager` | `backend/src/test/java/vn/hrmpig/shared/cache/CacheConfigTest.java::disabledUsesNoOp` | pass |
| TC-06 | AC2 — bật cache dùng TTL từng cache | positive | unit | `enabled=true`, `specs.org-unit-tree.ttl=30m`, `default-ttl=10m` | nạp `CacheConfig` | `RedisCacheManager`; cấu hình `org-unit-tree` TTL 30m, cache khác 10m | `backend/src/test/java/vn/hrmpig/shared/cache/CacheConfigTest.java::enabledAppliesPerCacheTtl` | pass |
| TC-07 | AC2 — tắt riêng một cache | boundary | unit | `specs.leave-types.enabled=false` | lấy cache `leave-types` | không ghi Redis (no-op cache) | `backend/src/test/java/vn/hrmpig/shared/cache/CacheConfigTest.java::perCacheDisableIsNoOp` | pass |
| TC-08 | AC3 — ứng dụng khởi động thật với PostgreSQL + Redis | positive | integration | Testcontainers PostgreSQL 16, Redis 7 | khởi động context, Flyway chạy baseline, gọi health qua HTTP | 200; `flyway_schema_history` có V…__shared_baseline | `backend/src/test/java/vn/hrmpig/ApplicationIntegrationTest.java::startsAndServesHealth` | pass |
| TC-09 | AC1 — `PageResponse` chép đúng trang Spring Data, size tối đa 100 | positive | unit | `PageImpl` 2 phần tử, trang 1, size 2, tổng 5 | `PageResponse.from(page)` | content, page=1, size=2, totalElements=5, totalPages=3; `MAX_SIZE`=100 | `backend/src/test/java/vn/hrmpig/shared/PageResponseTest.java::mapsSpringPage` | pass |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (unit) · `cd backend && mvn -B verify` (thêm `*IntegrationTest` Testcontainers, JaCoCo ≥ 70%). Nguồn: chuyển từ docs/qa/TASK-009.md TC-04…TC-11.
