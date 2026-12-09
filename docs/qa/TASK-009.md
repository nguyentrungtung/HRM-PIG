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
| TC-01 | AC1 — ranh giới module Spring Modulith | positive | unit | ứng dụng có module `shared` (open) | `ApplicationModules.of(HrmApplication.class).verify()` | không vi phạm | `backend/src/test/java/vn/hrmpig/ModularityTest.java::verifiesModuleStructure` | pass |
| TC-02 | AC1 — luật phân lớp & hạ tầng (ADR-0010/0011/0013) | positive | unit | classpath `vn.hrmpig` | ArchUnit: controller→service→repository, `*Facade` là interface ở gốc module, không field injection, không `System.out`, Redis chỉ trong `shared.cache`/`shared.redis`, `javax.crypto` chỉ trong `shared.crypto`/`identity` | mọi luật pass (9 `@ArchTest` trong cùng file) | backend/src/test/java/vn/hrmpig/ArchitectureTest.java::controllersAreNotUsedByOtherCode | pass |
| TC-03 | AC2 — health đúng hợp đồng | positive | unit | — | `GET /api/v1/health` | 200, `{"status":"ok"}`, `Content-Type: application/json` | `backend/src/test/java/vn/hrmpig/shared/internal/controller/HealthControllerTest.java::returnsOk` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** thiếu header correlation (TC-08), tắt riêng một cache (TC-11).
- [x] **Validation (Negative):** TC-06.
- [x] **Security & Authorization:** n/a ở task này (chưa có Spring Security — TASK-012); TC-07 không lộ chi tiết lỗi (SEC-11).
- [x] **State & Business Rules:** n/a — chưa có nghiệp vụ.
- [x] **Concurrency & Idempotency:** n/a — `@Version` trong BaseEntity được dùng từ task có entity đầu tiên.
- [x] **External Failures:** TC-07 (lỗi bất ngờ → 500 an toàn).

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` (unit + ArchUnit + Modulith). Ca lỗi, cache, tích hợp: docs/qa/TASK-046.md.
