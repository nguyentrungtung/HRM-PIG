---
task: TASK-050
title: Seed dữ liệu mẫu cho môi trường dev
change: 
updated: 2026-12-10
---
# Test cases — TASK-050 Seed dữ liệu mẫu cho môi trường dev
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
| TC-01 | AC1 — seed đủ công ty, đơn vị, vai trò, hồ sơ, tài khoản | positive | integration | DB trống + quản trị hệ thống; `app.seed.demo=true`, `app.seed.password` 23 ký tự | khởi động ứng dụng | 2 công ty; mỗi công ty 4 vai trò mẫu và cây đơn vị sâu 2–3 cấp; ~40 hồ sơ, mã NV `PIG00001…`/`FED00001…`; 8 tài khoản ACTIVE | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java::seedsDemoDataOnEmptyDatabase | pass |
| TC-02 | AC1 — tài khoản mẫu đăng nhập được, đúng phạm vi (PIG và FEED; hồ sơ của quản lý nằm trong đơn vị mình quản lý) | positive | integration | sau TC-01 | đăng nhập `quanly.pig@hrm.local` bằng mật khẩu seed, gọi danh sách nhân viên | 204 khi đăng nhập; chỉ thấy hồ sơ trong phòng được gán (phạm vi UNIT) | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java::seededManagerLogsInAndSeesOwnUnit | pass |
| TC-03 | AC2 — trường nhạy cảm được mã hoá, có nhật ký, có liên kết tài khoản | security | integration | sau TC-01 | đọc thẳng cột CCCD/STK trong `emp_employee`, đếm `audit_log`, xem `account_id` của hồ sơ trùng email tài khoản mẫu | không cột nào chứa CCCD dạng 12 số rõ; số dòng nhật ký CREATE = số hồ sơ; 8 hồ sơ có `account_id` | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java::seededSensitiveFieldsAreEncryptedAuditedAndLinked | pass |
| TC-04 | AC3 — đã có công ty thì không seed thêm | regression | integration | DB đã có 1 công ty; cờ bật | chạy `DevSeedRunner.run` lần nữa | số công ty, đơn vị, tài khoản, hồ sơ không đổi | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java::skipsWhenCompaniesExist | pass |
| TC-05 | AC4 — cờ tắt thì không có bean seed | negative | integration | `app.seed.demo` không đặt | khởi động context | không có bean `DevSeedRunner` nào và không có `DevSeedStep` nào | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedDisabledIntegrationTest.java::noSeedWithoutFlag | pass |
| TC-06 | AC5 — thiếu hoặc sai độ dài mật khẩu seed | boundary | unit | cờ bật; `app.seed.password` rỗng / 9 ký tự / 129 ký tự | khởi động ứng dụng | có công ty, đơn vị, hồ sơ; 0 tài khoản mẫu; log WARN nêu `APP_SEED_PASSWORD` | backend/src/test/java/vn/hrmpig/identity/internal/service/IdentityDevSeedTest.java::noAccountsWithoutUsablePassword, ::noAccountsWithTooLongPassword (unit: rỗng, khoảng trắng, 9 và 129 ký tự) | pass |
| TC-07 | AC6 — chưa có quản trị hệ thống | negative | unit | không có tài khoản nào; cờ bật | chạy `DevSeedRunner.run` | không seed; log WARN; không ném lỗi | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedRunnerTest.java::skipsWithoutSystemAdmin (unit: DB test dùng chung luôn có quản trị; chỉ quản trị ACTIVE mới được dùng) | pass |
| TC-08 | AC7 — một bước lỗi thì rollback toàn bộ | error | integration + unit | cờ bật; bước thử tạo một công ty mã ngẫu nhiên, bước sau ném lỗi (unit: bước lỗi giữa hai bước, bước sau không chạy — `DevSeedRunnerTest::failingStepIsLoggedAndDoesNotStopStartup`) | chạy `DevSeedRunner.run` | công ty thử không còn trong DB; `seed` trả false, log ERROR, không ném lỗi | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java::rollsBackWhenStepFails | pass |
| TC-09 | AC1 — bộ sinh dữ liệu đúng định dạng và lặp lại được | boundary | unit | `DemoPeople` với `Random(42)` | sinh 40 người hai lần | mọi CCCD 12 số và không trùng; SĐT 10 số bắt đầu 0; ngày sinh < ngày vào làm; người phụ thuộc ≤ 20, học vấn ≤ 10; hai lần ra giống hệt | backend/src/test/java/vn/hrmpig/employee/internal/devseed/DemoPeopleTest.java::generatesValidRepeatablePeople | pass |
| TC-10 | Ranh giới module | regression | unit | — | `ApplicationModules.verify()` | không có phụ thuộc mới ngoài DAG trong modules.md | backend/src/test/java/vn/hrmpig/ModularityTest.java (có sẵn) | pass |
| TC-11 | AC4 — chặn thứ hai: nơi cookie Secure (staging/prod) không seed | security | unit | `app.seed.demo=true` với cookie secure `true` / không đặt; và cờ tắt | đánh giá `DevSeedEnabled` | chỉ bật khi cờ `true` **và** cookie secure `false`; log ERROR một lần khi từ chối | backend/src/test/java/vn/hrmpig/shared/devseed/DevSeedEnabledTest.java | pass |
| TC-12 | AC7 — lỗi đọc DB/Redis lúc khởi động không làm sập ứng dụng | error | unit | `companyIds()` hoặc `AccessService.load` ném lỗi | `run` / `seed` | không ném lỗi, không bước nào chạy, SecurityContext được trả lại | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedRunnerTest.java::unreadableCompaniesAreLoggedAndDoNotStopStartup, ::unreadableAccessIsLoggedAndDoesNotStopStartup | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** độ dài mật khẩu seed 9 / 10 / 128 / 129 ký tự (TC-06); giới hạn người phụ thuộc/học vấn (TC-09).
- [x] **Validation (Negative):** dữ liệu sinh ra phải qua được validation BR-07 của service (TC-01, TC-09); CCCD không trùng (TC-09).
- [x] **Security & Authorization:** cờ tắt mặc định (TC-05); trường nhạy cảm mã hoá + nhật ký (TC-03); tài khoản mẫu đúng phạm vi (TC-02).
- [x] **State & Business Rules:** tài khoản ACTIVE, hồ sơ đang làm việc, mã NV theo tiền tố (TC-01).
- [x] **Concurrency & Idempotency:** khởi động lại không nhân đôi dữ liệu (TC-04).
- [x] **External Failures:** lỗi giữa chừng → rollback, ứng dụng vẫn lên (TC-08); không có hệ thống ngoài.

## Run
`.agent/scripts/kit-run test` (hoặc chỉ các lớp trên: `cd backend && mvn -q test -Dtest='DevSeed*,IdentityDevSeedTest,DemoPeopleTest,ModularityTest,ArchitectureTest'`).
