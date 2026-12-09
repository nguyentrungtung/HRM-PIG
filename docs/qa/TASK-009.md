---
task: TASK-009
title: Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc)
change: 
updated: 2026-12-09
---
# Test cases — TASK-009 Khung backend Spring Modulith (shared, lỗi RFC 9457, health, test kiến trúc)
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
| TC-01 | AC1 — ranh giới module Spring Modulith | positive | unit | ứng dụng có module `shared` (open) | `ApplicationModules.of(HrmApplication.class).verify()` | không vi phạm | `backend/src/test/java/vn/hrmpig/ModularityTest.java::verifiesModuleStructure` | todo |
| TC-02 | AC1 — luật phân lớp & hạ tầng (ADR-0010/0011/0013) | positive | unit | classpath `vn.hrmpig` | ArchUnit: controller→service→repository, `*Facade` là interface ở gốc module, không field injection, không `System.out`, Redis chỉ trong `shared.cache`/`shared.redis`, `javax.crypto` chỉ trong `shared.crypto`/`identity` | mọi luật pass | `backend/src/test/java/vn/hrmpig/ArchitectureTest.java` (mỗi luật một `@ArchTest`) | todo |
| TC-03 | AC2 — health đúng hợp đồng | positive | unit | — | `GET /api/v1/health` | 200, `{"status":"ok"}`, `Content-Type: application/json` | `backend/src/test/java/vn/hrmpig/shared/internal/controller/HealthControllerTest.java::returnsOk` | todo |
| TC-04 | AC2 — ứng dụng khởi động thật với PostgreSQL + Redis | positive | integration | Testcontainers PostgreSQL 16, Redis 7 | khởi động context, Flyway chạy baseline, gọi health qua HTTP | 200; `flyway_schema_history` có V…__shared_baseline | `backend/src/test/java/vn/hrmpig/ApplicationIT.java::startsAndServesHealth` | todo |
| TC-05 | AC3 — lỗi nghiệp vụ → problem+json | negative | unit | controller test ném `BusinessException(CommonErrorCode.X)` | gọi endpoint kèm header `X-Correlation-Id: abc` | status theo ErrorCode, `application/problem+json`, có `code`, `correlationId=abc`, không có `trace`/`exception` | `backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java::businessExceptionBecomesProblem` | todo |
| TC-06 | AC3 — lỗi validation → 400 có danh sách trường | negative | unit | request record có `@NotBlank` | gửi body thiếu trường | 400, `errors[0].field` đúng tên trường | `…GlobalExceptionHandlerTest.java::validationErrorListsFields` | todo |
| TC-07 | AC3 — lỗi không lường trước → 500 không lộ chi tiết | negative | unit | controller ném `RuntimeException("secret")` | gọi | 500, `detail` không chứa "secret", có `correlationId` | `…GlobalExceptionHandlerTest.java::unexpectedErrorHidesDetails` | todo |
| TC-08 | AC3 — không có header thì tự sinh correlationId | boundary | unit | không gửi `X-Correlation-Id` | gọi endpoint lỗi | `correlationId` là UUID, header phản hồi có cùng giá trị | `…GlobalExceptionHandlerTest.java::generatesCorrelationIdWhenMissing` | todo |
| TC-09 | AC4 — tắt cache toàn bộ | positive | unit | `app.cache.enabled=false` | `ApplicationContextRunner` nạp `CacheConfig` | bean `CacheManager` là `NoOpCacheManager` | `backend/src/test/java/vn/hrmpig/shared/cache/CacheConfigTest.java::disabledUsesNoOp` | todo |
| TC-10 | AC4 — bật cache dùng TTL từng cache | positive | unit | `enabled=true`, `specs.org-unit-tree.ttl=30m`, `default-ttl=10m` | nạp `CacheConfig` | `RedisCacheManager`; cấu hình `org-unit-tree` TTL 30m, cache khác 10m | `…CacheConfigTest.java::enabledAppliesPerCacheTtl` | todo |
| TC-11 | AC4 — tắt riêng một cache | boundary | unit | `specs.leave-types.enabled=false` | lấy cache `leave-types` | không ghi Redis (no-op cache) | `…CacheConfigTest.java::perCacheDisableIsNoOp` | todo |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** thiếu header correlation (TC-08), tắt riêng một cache (TC-11).
- [x] **Validation (Negative):** TC-06.
- [x] **Security & Authorization:** n/a ở task này (chưa có Spring Security — TASK-012); TC-07 không lộ chi tiết lỗi (SEC-11).
- [x] **State & Business Rules:** n/a — chưa có nghiệp vụ.
- [x] **Concurrency & Idempotency:** n/a — `@Version` trong BaseEntity được dùng từ task có entity đầu tiên.
- [x] **External Failures:** TC-07 (lỗi bất ngờ → 500 an toàn).

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (unit + ArchUnit + Modulith) · `cd backend && mvn -B verify` (thêm `*IT` Testcontainers, JaCoCo ≥ 70%).
