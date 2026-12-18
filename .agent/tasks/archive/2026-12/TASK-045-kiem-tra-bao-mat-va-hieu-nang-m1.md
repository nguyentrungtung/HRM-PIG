---
id: TASK-045
title: Kiểm tra bảo mật và hiệu năng trước go-live M1
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G6
change: 
depends_on: [TASK-025, TASK-030, TASK-036, TASK-040, TASK-044]
assignee:
branch: feature/TASK-045-kiem-tra-bao-mat-va-hieu-nang-truoc-go-l
worktree: ../HRM-TASK-045
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-17 22:47
started: 2026-12-17
done: 2026-12-18
---
# TASK-045 — Kiểm tra bảo mật và hiệu năng trước go-live M1
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ 150 changed lines, one obvious approach) · M (one vertical slice: 150–350, budget 500) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS and shows the plan; a human runs
     `kit-task plan-ok` (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
Kiểm tra bảo mật toàn diện (OWASP ASVS L2 theo `ADR-0014`, rà soát `SEC-01`…`SEC-20`, quét DAST OWASP ZAP) và đo kiểm hiệu năng cao điểm chấm công (`NFR-02`: 5.000 lượt/15 phút, `p95 < 1 s`, tỉ lệ lỗi `< 1%`) trước khi đưa mốc M1 lên vận hành thật. Người chịu ảnh hưởng là toàn bộ nhân sự, HR, quản trị và đội vận hành khi mở hệ thống ra Internet qua HTTPS.

Source: `docs/plan/ROADMAP.md` (TASK-008, 2026-12-09); `docs/security/THREAT-MODEL.md` (`SEC-01`…`SEC-20`, `R-01`…`R-05`); `docs/security/PII-REGISTER.md`; `docs/ba/REQUIREMENTS.md` (`NFR-01`, `NFR-02`, `NFR-03`, `NFR-04`, `BR-18`, `BR-22`, `BR-39`…`BR-43`); `docs/platform/PLATFORM.md` (`R-05`, `R-06`); `docs/architecture/SOLUTION.md`; `ADR-0003`, `ADR-0004`, `ADR-0006`, `ADR-0011`, `ADR-0013`, `ADR-0014`, `ADR-0015`, `ADR-0016`, `ADR-0023`.

### Hiện trạng đã đọc và đo trực tiếp trên nhánh cơ sở (`origin/develop` @ `61df99d`)

1. **Đối chiếu thực tế `SEC-01`…`SEC-20` giữa `docs/security/THREAT-MODEL.md` và mã nguồn/test hiện có:**
   - **Đã triển khai & có test tự động nhưng `THREAT-MODEL.md` đang ghi cũ (`planned`/`partial`):**
     - `SEC-01`, `SEC-03` (`T-01`): `LoginService.java`, `PasswordHashingConfig.java` (Argon2id 19456 KiB), `PasswordPolicy.java` (~10.000 MK phổ biến SecLists) — đã test trong `AuthIntegrationTest`, `LoginServiceTest`, `PasswordPolicyTest`, `PasswordChangeIntegrationTest`.
     - `SEC-04`, `SEC-05` (`T-02`, `T-03`): Cookie `SESSION` `HttpOnly; SameSite=Lax; Secure` (`application.yml` L70–76), đổi session id khi login/đổi MK (`AuthController.java` L94–96, L154), CSRF cookie-to-header (`SecurityConfig.java` L46) — đã test trong `AuthIntegrationTest`, `SessionManagementIntegrationTest`.
     - `SEC-07`, `SEC-08`, `SEC-09` (`T-04`, `T-05`): RLS + `TenantAwareDataSource` + `CallerAccess` + `RoleGuard` — đã test trong `TenantIsolationIntegrationTest`, `AccessIntegrationTest`, `AccountIntegrationTest`, `EmployeeIntegrationTest`, `DocumentIntegrationTest`, `DocumentLibraryIntegrationTest`, `AttendancePunchIntegrationTest`, `RequestDecisionIntegrationTest`, `AuditLogQueryIntegrationTest`, `HeadcountReportIntegrationTest`.
     - `SEC-10`, `SEC-12` (`T-06`): `FieldCipher` (AES-256-GCM) + `BlindIndex` (HMAC) + che `****1234` + audit xuất báo cáo — đã test trong `FieldCipherTest`, `EmployeeIntegrationTest`, `AuditLogQueryIntegrationTest`, `HeadcountReportIntegrationTest`.
     - `SEC-13` (`T-07`, `T-08` đang ghi `planned` cũ!): Đã triển khai đủ trong `TASK-038`/`040`/`063` — `FileValidator`, `MagicBytesDetector`, `ZipContentDetector`, `ClamAvScanner` (`zINSTREAM` 64 KB fail-closed, `CLAMD_CONF_StreamMaxLength: 210M`), `UploadSteps` (streaming ≤ 200 MB), `GarageS3Storage` (UUID key, presign 300s), `DocumentController` (`Content-Disposition: attachment` trừ previewable) — đã test trong `FileValidatorTest`, `ClamAvScannerTest`, `GarageS3StorageTest`, `DocumentIntegrationTest`, `DocumentLibraryIntegrationTest`.
     - `SEC-15` (`T-10`): `audit_log` chỉ thêm (`revoke update, delete, truncate on audit_log from hrm_app` ở `V202612101900__audit_log.sql`) + `ip_address` — đã test trong `AuditLogIntegrationTest`, `AuditLogQueryIntegrationTest`, `ClientIpFilterTest`.
     - `SEC-16` (`T-13`): `compose/compose.{staging,prod}.yaml` chỉ mở `traefik` 80/443, dữ liệu ở mạng `internal: true`; chạy trực tiếp `bash deploy/check-ports.sh` trả `SEC-16 ports OK`; `TenantIsolationIntegrationTest::applicationIsNotTheTableOwner` xác nhận `hrm_app` không phải chủ bảng.
     - `SEC-18` (`T-15`): Đã merge từ `TASK-073` — `PseudonymizationIntegrationTest`, `ReidentificationIntegrationTest`, `DocumentRetentionIntegrationTest`, `PunchLocationPurgeIntegrationTest`, `ReidCipherTest`.
     - `SEC-20` (`T-19` đang ghi `planned` cũ!): Đã triển khai trong `TASK-023` + `TASK-078` + `AdminSeeder` + runbook `deploy-va-rollback-prod.md §3.5` — đã test trong `LoginAlertIntegrationTest`, `PasswordChangeIntegrationTest` (`changePasswordSendsAlertEmail`, `mailFailureDoesNotBlockPasswordChange`), `SessionManagementIntegrationTest`, `AdminSeederTest`.
     - `T-16` (link mời 1 lần 32 byte SHA-256 trong `OneTimeTokens.java`, test `AccountIntegrationTest`) và `T-18` (chấm công IP/GPS trong `WebPunchService.java`, test `AttendancePunchIntegrationTest`, `LocationMatcherTest`) cũng đang bị ghi `planned` cũ.
   - **Lỗ hổng / thiếu kiểm thử thực sự cần xử lý trong `TASK-045`:**
     - `SEC-14` (`T-09` — 3 lỗ hổng đo được trực tiếp):
       1. `backend/src/main/java/vn/hrmpig/attendance/internal/service/punch/TimekeeperFileParser.java` L50 mở `new XSSFWorkbook(input)` trực tiếp **không gọi `WorkbookGuard.inflatesWithin(...)`** và cả `TimekeeperFileParser` lẫn `TimekeeperCsvParser` **không giới hạn số dòng** (`ExcelImports` và `WiseEyeMatrixParser` đã có `WorkbookGuard`, `EmployeeSheetParser` có `checkInflatedSize` + `MAX_ROWS=5000`).
       2. Chưa có unit test payload **XXE** (`<!DOCTYPE ... <!ENTITY xxe SYSTEM ...>`) chứng minh POI 5.4.1 trong `ExcelImports`, `EmployeeSheetParser`, `TimekeeperFileParser` từ chối/không giải external entity.
       3. `TimesheetExporter.java` L279, `ExcelSheets.java` L65–66 (`errorReport`), và `ImportWorkbooks.java` L74–75 (`errorReport`) ghi chuỗi ra Excel trực tiếp bằng `setCellValue(...)` **không gọi `ExcelExports.safeCellValue(...)`** (nguy cơ formula injection nếu họ tên/đơn vị/thông báo lỗi bắt đầu bằng `= + - @ \t \r`).
     - `SEC-02` (`T-01`, `T-12`): `deploy/traefik/dynamic.yml` đã cấu hình đủ `rate-limit-login` (10/p), `rate-limit-activate` (5/p), `rate-limit-files` (30/p), nhưng `deploy/test-prod-stack.sh` mới test `429` cho `/login` (TC-05) và `/activate` (TC-08), **chưa test `429` cho tuyến tài liệu `/documents`**. Phần "quên mật khẩu 3/giờ/tài khoản" chưa áp dụng vì endpoint quên mật khẩu chưa triển khai ở M1 (`docs/modules/identity.md` L17).
     - `SEC-05`, `SEC-06`, `SEC-11` (`T-02`, `T-06`): Traefik đã đặt đầy đủ header bảo mật và đã test ở `deploy/test-prod-stack.sh` (TC-02, TC-07); `CacheNames.java` chỉ có 4 cache phi-PII (`org-unit-tree`, `role-permissions`, `company-settings`, `leave-types`), chỉ `AccessService.java` dùng `@Cacheable`; quét lệnh `LOG.*`/`log.*` trong `identity/`, `employee/`, `document/`, `audit/` không thấy ghi PII/mật khẩu/token. Tuy nhiên **chưa có integration test backend** khẳng định `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control: no-store` trên `/api/v1/employees/{id}/sensitive` và từ chối wildcard CORS. Ngoài ra `GlobalExceptionHandler.java` L121 vẫn ghi chuỗi cũ `"File exceeds 20 MB limit"` (lệch với `BR-22` = 200 MB).
     - `SEC-19` (`T-17`): `cd.yml` đã ghim SHA toàn bộ action + build provenance/SBOM + Trivy image `HIGH,CRITICAL`; `ci.yml` chạy Semgrep + Trivy fs `HIGH,CRITICAL` + `kit-sec-scan sbom`; đo trực tiếp `cd frontend && npm audit --audit-level=high --omit=dev` trả `found 0 vulnerabilities`. Còn 2 sai lệch với câu chữ `SEC-19` trong `ci.yml`: các action `actions/checkout@v4`, `setup-java@v4`, `setup-node@v4`, `upload-artifact@v4` chưa ghim commit SHA, và CI dùng Trivy fs thay cho OWASP dependency-check Maven + `npm audit`. Do `AGENTS.md §3` cấm tự ý sửa CI gates, mục này đề xuất người dùng quyết định ở §2.
   - **Mục hoãn có lý do / thuộc M2 (`TASK-079`) / rủi ro đã chấp nhận:**
     - `SEC-17` (`T-14` đang ghi `planned` cũ): Đã chốt tại `docs/platform/PLATFORM.md` Q7, §7, §10 (`R-06`, Tùng Nguyễn, 2026-12-09) — không xây script backup mức ứng dụng, dùng snapshot hằng ngày của nhà cung cấp VPS + bản sao offline 3 khoá mã hoá + diễn tập khôi phục trước go-live (`deploy-va-rollback-prod.md §3.2`).
     - `R-01` (MFA) & `T-11` (công thức/kỳ lương): Đã giao cho mốc M2 (`TASK-076`, `TASK-079`).
     - `R-02` (không quản lý consent) & `R-03` (lưu vĩnh viễn + bút danh hoá): Cần pháp chế/DPO xác nhận trước go-live M1 (ngoài phạm vi code).

2. **Hiện trạng endpoint chấm công & kịch bản hiệu năng (`AC2`, `NFR-02`):**
   - `perf/smoke.js` hiện là khung mẫu gọi `GET ${BASE}/health` (`5 VUs × 30s`) — **sai đường dẫn** vì `HealthController.java` phục vụ `GET /api/v1/health`.
   - Endpoint chấm công web thực tế (`AttendancePunchController.java`, `WebPunchService.java`): `GET /api/v1/auth/csrf` → `POST /api/v1/auth/login` (cấp cookie `SESSION`, header `X-XSRF-TOKEN`) → `POST /api/v1/attendance/punches` với body `{"latitude": 21.028511, "longitude": 105.804817}` → `201 Created`.
   - Trong dữ liệu seed dev (`OrganizationDevSeed`, `EmployeeDevSeed`, `AttendanceDevSeed`), có **6 tài khoản** thuộc `managedUnit` có sẵn `AttendanceLocation` (`127.0.0.1/32`, `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16` và GPS `21.028511, 105.804817` bán kính 200 m): `hr.pig@hrm.local`, `quanly.pig@hrm.local`, `nhanvien.pig@hrm.local`, `hr.feed@hrm.local`, `quanly.feed@hrm.local`, `nhanvien.feed@hrm.local` (≤ 6 lần login trong `setup()`, không chạm ngưỡng `rate-limit-login` = 10/phút/IP của Traefik).
   - **Lỗi đồng thời phát hiện ở `WebPunchService.java` L98–109:** `att_punch` có ràng buộc `uq_att_punch_emp_time (company_id, employee_id, punched_at)` với `punched_at` cắt xuống giây. Khi cùng 1 nhân viên gửi 2 request trong cùng 1 giây, `punches.saveAndFlush(entity)` ném `DataIntegrityViolationException` bên trong `@Transactional`, làm PostgreSQL chuyển transaction sang trạng thái `aborted` → câu truy vấn fallback ở L101–108 bị lỗi `500` thay vì trả idempotent. Cần sửa để chịu tải cao điểm `NFR-02` và bấm đúp của người dùng.

3. **Hiện trạng công cụ cục bộ (đo ngày 2026-12-17):**
   - `docker`: `28.4.0` đang chạy (0 container đang mở); `gitleaks`: `/opt/homebrew/bin/gitleaks`.
   - `k6`, `syft`, `trivy`, `zap.sh`: chưa cài native → `kit-run perf` fallback sang `grafana/k6:0.57.0` qua Docker, `kit-sec-scan sbom` fallback sang `anchore/syft:v1.18.1`, `kit-sec-scan dast` chạy `ghcr.io/zaproxy/zaproxy:stable`.
   - `.agent/scripts/kit-sec-scan` L26 tự thay `localhost`/`127.0.0.1` → `host.docker.internal`, do đó stack staging cục bộ cho DAST cần `APP_DOMAIN=host.docker.internal` để khớp router rule của Traefik.
   - `.agent/project.yaml` L51 (`cmd_perf`) hiện chỉ truyền `-e BASE_URL` vào container `grafana/k6` — cần bổ sung chuyển tiếp biến cấu hình không nhạy cảm (`PERF_MODE`, `PERF_USERS`, `PERF_PASSWORD`, `PERF_INSECURE_SKIP_TLS`) để không hardcode mật khẩu trong `perf/smoke.js`.

## 2. Clarifications
- [x] Actor & permission — Người vận hành/QA/Dev chạy script DAST (`kit-sec-scan dast`), k6 (`kit-run perf`), `deploy/test-prod-stack.sh`; tài khoản dùng trong k6 là tài khoản nhân viên/HR/quản lý có liên kết hồ sơ ở đơn vị đã cấu hình `AttendanceLocation` (chấm công `POST /api/v1/attendance/punches` chỉ yêu cầu đã đăng nhập + hồ sơ liên kết + trong vùng IP/GPS theo `US-20`, `BR-18`); endpoint nhạy cảm kiểm tra quyền `SENSITIVE:VIEW` (`BR-03`).
- [x] Data & validation — Dữ liệu thử k6 và DAST hoàn toàn là dữ liệu tổng hợp (synthetic/seed dev, tuân thủ `.agent/rules/security/data-protection.md`), không dùng dữ liệu thật. File nhập chấm công `.xlsx` bị giới hạn kích thước giải nén `WorkbookGuard.MAX_INFLATED_BYTES` (40 MB) và số dòng `MAX_ROWS` (50.000 dòng cho máy chấm công — đủ ~1.000 nhân viên × 50 lượt/tháng, đồng thời chặn DoS bộ nhớ; file CSV tương tự); file upload tối đa 200 MB (`BR-22`).
- [x] Edge cases — Hai yêu cầu `POST /api/v1/attendance/punches` của cùng nhân viên trong cùng 1 giây phải idempotent (không `500`); file `.xlsx` chứa zip bomb hoặc `DOCTYPE/ENTITY` XXE phải bị từ chối sạch; ô xuất Excel có chuỗi bắt đầu bằng `=`, `+`, `-`, `@`, `\t`, `\r` phải được thoát bằng dấu `'`; gọi API từ `Origin: https://evil.example` không được trả `Access-Control-Allow-Origin: *`.
- [x] Errors — File chấm công độc hại/quá dòng/XXE trả RFC 9457 `422 ATT_INVALID_IMPORT_FILE`; chấm công ngoài vùng IP/GPS trả `422 ATT_OUTSIDE_ALLOWED_AREA`; vượt rate limit Traefik trả `429 Too Many Requests`; quá dung lượng multipart trả `400 DOC_FILE_TOO_LARGE` (thông báo 200 MB); `perf/smoke.js` thiếu `PERF_PASSWORD` dừng sớm với thông báo hướng dẫn rõ ràng, không gửi mật khẩu rỗng hàng loạt làm khoá tài khoản.
- [x] Numbers — Theo `NFR-02`: 5.000 lượt chấm công trong 15 phút (`334 req/phút ≈ 5,56 req/s`), `p(95) < 1000 ms`, tỉ lệ lỗi `< 1%`; rate limit `SEC-02`: login 10/phút/IP, activate 5/phút/IP, tài liệu 30/phút/IP; giải nén workbook tối đa 40 MB (`WorkbookGuard.MAX_INFLATED_BYTES`); giới hạn dòng nhập chấm công 50.000 dòng/file; upload tối đa 200 MB (`BR-22`).
- [x] State — Không thêm trạng thái nghiệp vụ mới; cập nhật trạng thái kiểm soát bảo mật trong `docs/security/THREAT-MODEL.md` phản ánh đúng thực tế M1 (`implemented` / `partial` / hoãn có lý do).
- [x] Integrations — Traefik v3 (`deploy/traefik/dynamic.yml`) làm reverse proxy HTTPS/headers/rate-limit trước `frontend` và `backend`; container `ghcr.io/zaproxy/zaproxy:stable` (DAST), `anchore/syft:v1.18.1` (SBOM), `grafana/k6:0.57.0` (k6) chạy cục bộ qua Docker nhắm vào stack nội bộ, tuyệt đối không trỏ ra production hoặc dịch vụ bên thứ ba.
- [x] Scope — Chỉ rà soát, vá lỗ hổng bảo mật/đồng thời phát hiện được và đo tải cho mốc M1 (`AC1`–`AC5`). Không bao gồm nghiệp vụ/đối chiếu lương M2 (`TASK-075`, `TASK-076`, `TASK-079`), không triển khai VPS production thật, không thêm MFA (`R-01`), không làm tính năng quên mật khẩu qua email, không thay đổi CI workflow `.github/workflows/ci.yml` khi chưa có xác nhận người dùng.

| # | Question | Answer | Who / date |
|---|---|---|---|

- CONFIRMED: Do chưa có VPS staging thật có DNS công cộng (`docs/platform/PLATFORM.md` Q11), `AC1` (`kit-sec-scan dast`) và `AC2` (`kit-run perf`) sẽ chạy và nghiệm thu trên stack staging cục bộ cô lập bằng Docker Compose (`compose.yaml` + `compose/compose.staging.yaml`, dữ liệu seed giả, `APP_DOMAIN=host.docker.internal`), và ghi rõ bước chạy lặp lại trên VPS staging thật (nếu thuê) là hạng mục thủ công trước go-live. (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: `perf/smoke.js` cài mặc định `PERF_MODE=nfr02` chạy đúng tải `NFR-02` (5.000 lượt chấm công trong 15 phút = `334 req/phút`, `p95 < 1 s`, lỗi `< 1%`), kèm `PERF_MODE=burst` (5.000 lượt nén trong 100 giây ở `50 req/s` — gấp ~9 lần tải `NFR-02`) và `PERF_MODE=smoke` (`5 req/s × 30s`). Trong lần xác minh của `TASK-045`, chạy `PERF_MODE=burst` (5.000 lượt thật ở tải gấp 9 lần) làm bằng chứng thực thi cho `AC2`. (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: Giữ nguyên `.github/workflows/ci.yml` theo `AGENTS.md §3` (không tự sửa CI gates); ghi nhận trong `THREAT-MODEL.md` (`T-17`, `SEC-19`) rằng CI đang dùng `trivy fs` (`HIGH,CRITICAL`) + `semgrep` + CycloneDX SBOM thay cho OWASP dependency-check Maven (cần NVD API key), bổ sung bằng chứng chạy `npm audit` cục bộ (0 lỗ hổng), và ghi chú tuỳ chọn mở chore riêng để ghim commit SHA các action `@v4` trong `ci.yml`. (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: Trong `TASK-045`, ngoài các bản vá `SEC-14` (`WorkbookGuard` + `MAX_ROWS` cho nhập chấm công, `ExcelExports.safeCellValue` cho xuất bảng công/báo cáo lỗi, test XXE), sửa luôn lỗi đồng thời trùng giây ở `WebPunchService` (tránh `500` PostgreSQL aborted transaction dưới tải `AC2`) và chuỗi thông báo cũ `20 MB` → `200 MB` trong `GlobalExceptionHandler` (`BR-22`). (Tùng Nguyễn, 2026-12-17)

## Acceptance criteria
- [x] AC1 — Given bản staging M1 (stack Traefik HTTPS cục bộ hoặc VPS staging) When chạy `kit-sec-scan dast` Then không có cảnh báo High chưa xử lý
- [x] AC2 — Given k6 (`perf/smoke.js`) với 5.000 lượt chấm công/15 phút When chạy `kit-run perf` Then p95 < 1 s, lỗi < 1% (NFR-02)
- [x] AC3 — Given danh sách SEC-01…SEC-20 When rà soát Then mọi mục áp dụng cho M1 có test tự động chứng minh hoặc ghi rõ lý do hoãn trong `docs/security/THREAT-MODEL.md`
- [x] AC4 — Given tệp nhập chấm công `.xlsx`/`.csv` là zip bomb, chứa XXE hoặc vượt giới hạn dòng, hoặc dữ liệu xuất bảng công / báo cáo lỗi Excel bắt đầu bằng `= + - @ \t \r` When nhập hoặc xuất Excel Then hệ thống từ chối tệp độc hại (`422`) không giải entity ngoài và thoát công thức mọi ô chuỗi khi xuất (`SEC-14`)
- [x] AC5 — Given một nhân viên gửi hai yêu cầu `POST /api/v1/attendance/punches` trong cùng một giây When xử lý đồng thời Then không phát sinh lỗi `500` và chỉ lưu một bản ghi hợp lệ (`NFR-02`)

## Out of scope
- Tính lương, hồ sơ lương, nhập dữ liệu đầu kỳ lương/tài sản và đối chiếu 100% số liệu lương `NFR-08` (thuộc `TASK-075`, `TASK-076`, `TASK-079`).
- Rà soát bảo mật/hiệu năng riêng cho các module M2 và đánh giá lại MFA `R-01` (thuộc `TASK-079`).
- Tính năng quên mật khẩu / đặt lại mật khẩu qua email (chưa triển khai ở M1 theo `docs/modules/identity.md`; phần rate limit 3/giờ/tài khoản của `SEC-02` hoãn theo tính năng này).
- Triển khai thực tế lên VPS production, cấp DNS/Let's Encrypt, bật snapshot VPS, ký xác nhận pháp lý `R-02`/`R-03` (các đầu việc vận hành & pháp chế của con người theo `docs/platform/runbooks/deploy-va-rollback-prod.md §3`).
- Sửa đổi CI gates trong `.github/workflows/ci.yml` (chỉ đề xuất theo `AGENTS.md §3`).

## 3. Solution
### Approach
Thực hiện theo trình tự TDD (viết test đỏ trước, vá mã tối thiểu xanh sau, chạy kiểm thử bảo mật & hiệu năng thực tế trên stack Docker cô lập, cuối cùng cập nhật tài liệu sống `THREAT-MODEL.md`):

1. **Vá các hở thực đo được ở `SEC-14` (Excel import/export) & `GlobalExceptionHandler` (`SEC-11`/`BR-22`):**
   - Trong `TimekeeperFileParser.java`: đọc toàn bộ byte có giới hạn (`MAX_FILE_BYTES`), kiểm tra `WorkbookGuard.inflatesWithin(bytes, WorkbookGuard.MAX_INFLATED_BYTES)` trước khi mở `new XSSFWorkbook(new ByteArrayInputStream(bytes))`, và chặn số dòng dữ liệu vượt `MAX_ROWS` (`50_000`) với `BusinessException(AttendanceErrorCode.INVALID_IMPORT_FILE, ...)`.
   - Trong `TimekeeperCsvParser.java`: đọc theo dòng có giới hạn tối đa `MAX_ROWS` (`50_000`) thay vì `reader.lines().toList()` không biên (tránh OOM khi file CSV hàng trăm nghìn dòng).
   - Trong `TimesheetExporter.java` L279, `ExcelSheets.java` L65–66 (`errorReport`), và `ImportWorkbooks.java` L74–75 (`errorReport`): bọc giá trị chuỗi bằng `ExcelExports.safeCellValue(...)` (tái sử dụng tiện ích có sẵn từ `TASK-025`) để thoát `= + - @ \t \r`.
   - Trong `GlobalExceptionHandler.java` L121: đổi thông báo `MaxUploadSizeExceededException` từ `"File exceeds 20 MB limit"` sang `"File exceeds 200 MB limit"` khớp `BR-22` (`ADR-0023`).
   - Bổ sung unit test XXE (`<!DOCTYPE ... <!ENTITY xxe SYSTEM "file:///...">`), zip bomb, giới hạn dòng và formula escape trong `TimekeeperFileParserTest` (mới), `TimesheetExporterTest` (mới), `ExcelImportsSafetyTest`, và `EmployeeSheetParserTest`.

2. **Vá lỗi đồng thời trùng giây ở `WebPunchService.java` (`AC2`, `AC5`, `NFR-02`):**
   - Thay `punches.saveAndFlush(entity)` + `catch DataIntegrityViolationException` bên trong cùng PostgreSQL transaction (vốn làm transaction bị `aborted` và gây `500` khi gọi fallback `findBy...`) bằng thao tác chèn idempotent an toàn trên PostgreSQL: dùng `JdbcTemplate` thực thi `INSERT INTO att_punch (...) VALUES (...) ON CONFLICT (company_id, employee_id, punched_at) DO NOTHING` rồi trả lại bản ghi đã lưu hoặc bản ghi hiện có cho `(company_id, employee_id, punched_at)`. Giữ nguyên toàn bộ kiểm tra quyền, `LocationMatcher`, `periodLock`, và `PunchResponse` như hiện tại.
   - Bổ sung integration test `sameSecondDoublePunchIsIdempotentWithoutServerError` trong `AttendancePunchIntegrationTest`.

3. **Bổ sung kiểm chứng `SEC-02`, `SEC-05`, `SEC-06`, `SEC-11` và chạy DAST (`AC1`):**
   - Tạo `SecurityHeadersIntegrationTest.java` kiểm tra trực tiếp lớp backend: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control: no-store` trên `/api/v1/employees/{id}/sensitive`, không trả wildcard CORS với `Origin: https://evil.example`, và khẳng định `CacheNames` không khai báo cache dữ liệu nhạy cảm.
   - Mở rộng `deploy/test-prod-stack.sh` thêm hàm `check_documents_rate_limit` kiểm chứng `rate-limit-files` (30 req/phút/IP → trả `429`) trên tuyến `/api/v1/documents/...`, chạy đầy đủ `deploy/check-ports.sh` và `deploy/test-prod-stack.sh`.
   - Dựng stack staging cục bộ cô lập qua Traefik HTTPS (`APP_DOMAIN=host.docker.internal` khớp rewrite của `.agent/scripts/kit-sec-scan`), chạy `.agent/scripts/kit-sec-scan dast https://localhost:18443/`. Nếu ZAP baseline báo cảnh báo `High` (hoặc `Medium` thực sự liên quan cấu hình header ở `frontend/nginx.conf` / `deploy/traefik/dynamic.yml`), xử lý dứt điểm và quét lại đến khi 0 cảnh báo `High`.

4. **Xây dựng và chạy kịch bản hiệu năng k6 cho `NFR-02` (`AC2`):**
   - Viết lại `perf/smoke.js` cho hệ thống thật:
     - `setup()`: dùng pool 6 tài khoản mẫu (`hr.pig`, `quanly.pig`, `nhanvien.pig`, `hr.feed`, `quanly.feed`, `nhanvien.feed`, ghi đè được qua `PERF_USERS`), đọc `PERF_PASSWORD` từ biến môi trường (dừng sớm nếu trống), gọi `GET /api/v1/auth/csrf` → `POST /api/v1/auth/login` để lấy cặp `(SESSION, XSRF-TOKEN)` cho từng tài khoản (≤ 6 lần login, không chạm `rate-limit-login` 10/phút/IP).
     - `default` / scenario `attendance_checkin`: xoay vòng 6 phiên tài khoản theo `VU`/`iter`, gửi `POST /api/v1/attendance/punches` kèm `X-XSRF-TOKEN` và toạ độ GPS hợp lệ `{"latitude": 21.028511, "longitude": 105.804817}`, định kỳ gọi kèm `GET /api/v1/health`.
     - Hỗ trợ `PERF_MODE`: `nfr02` (mặc định: `constant-arrival-rate` `334/1m` trong `15m` ≈ 5.010 lượt/15 phút), `burst` (`50/1s` trong `100s` = 5.000 lượt nén gấp 9×), `smoke` (`5/1s` trong `30s`).
     - Khai báo `thresholds`: `http_req_failed: ['rate<0.01']`, `http_req_duration: ['p(95)<1000']`, `http_req_duration{name:punch}: ['p(95)<1000']`, `checks: ['rate>0.99']`.
     - Hỗ trợ `insecureSkipTLSVerify: __ENV.PERF_INSECURE_SKIP_TLS === 'true'` khi chạy qua Traefik local self-signed TLS.
   - Cập nhật dòng `cmd_perf` trong `.agent/project.yaml` để nhánh Docker fallback chuyển tiếp đủ biến `-e BASE_URL -e PERF_MODE -e PERF_USERS -e PERF_PASSWORD -e PERF_INSECURE_SKIP_TLS` vào `grafana/k6:0.57.0`.
   - Chạy thực tế `kit-run perf` trên stack cục bộ cô lập và lưu số liệu đo thật (`total reqs`, `p50/p95/p99`, `error rate`) vào §7 Result.

5. **Kiểm tra chuỗi cung ứng (`SEC-19`) & cập nhật tài liệu sống `docs/security/THREAT-MODEL.md` (`AC3`):**
   - Chạy `.agent/scripts/kit-secrets-scan --all`, `.agent/scripts/kit-sec-scan sbom`, `cd frontend && npm audit --audit-level=high --omit=dev`.
   - Cập nhật bảng `STRIDE` (`T-01`…`T-21`) và bảng `Security requirements` (`SEC-01`…`SEC-20`) trong `docs/security/THREAT-MODEL.md` với trạng thái thực tế, dẫn chứng tên test/script cụ thể cho từng mục M1 và ghi rõ lý do hoãn các mục ngoài M1 (`quên MK`, `SEC-17`/`R-06`, `R-01` MFA, `T-11` M2). Ghi rõ hạng mục con người cần ký trước go-live (`R-02`, `R-03`, đóng/ký `R-05`).

### Alternatives considered
1. **Dùng `TransactionTemplate(REQUIRES_NEW)` trong `WebPunchService` thay vì native `INSERT ... ON CONFLICT DO NOTHING`:**
   - Bị loại vì mỗi lần trùng giây phải mở kết nối JDBC thứ hai từ pool (`maximum-pool-size=5` ở môi trường test/dev, dễ gây cạn pool dưới tải đồng thời cao `NFR-02`) và vẫn tạo lỗi `ERROR: duplicate key` rác trong log PostgreSQL. `INSERT ... ON CONFLICT (company_id, employee_id, punched_at) DO NOTHING` dùng đúng 1 transaction, không gây lỗi log DB và nhất quán với `AttendanceImportService.java` L54 đã dùng sẵn trong cùng module.
2. **Dùng 1 tài khoản duy nhất (hoặc tạo mới 5.000 tài khoản qua API) trong `perf/smoke.js`:**
   - 1 tài khoản duy nhất không phản ánh nhiều người dùng đồng thời và 100% request trong cùng giây đều đụng unique constraint `uq_att_punch_emp_time`. Ngược lại, tạo 5.000 tài khoản mới và đăng nhập 5.000 lần sẽ đụng `rate-limit-login` (10/phút/IP) và chậm do Argon2id (19 MiB/hash × 5.000). Dùng pool 6 tài khoản có sẵn từ `DevSeed` (ghi đè được qua `PERF_USERS` cho staging) vừa nằm dưới ngưỡng login rate limit Traefik, vừa đảm bảo mỗi tài khoản chỉ gửi < 1 req/s ở mức `NFR-02` (5,56 req/s ÷ 6 ≈ 0,93 req/s/tài khoản) mà vẫn cho phép test nén `burst` 50 req/s nhờ `WebPunchService` idempotent.
3. **Bổ sung bộ rate-limit trong bộ nhớ Spring Boot thay cho Traefik ở `SEC-02`:**
   - Bị loại vì Traefik đã là điểm vào duy nhất ở staging/prod (`compose/compose.{staging,prod}.yaml`, `ADR-0014`, `TASK-044`), bảo vệ trước khi request tới JVM và đã có sẵn `rate-limit-login`, `rate-limit-activate`, `rate-limit-files`. Chỉ khi làm tính năng quên mật khẩu (giới hạn theo tài khoản 3/giờ/tài khoản ở giai đoạn sau) mới cần bộ đếm Redis phía backend.
4. **Sửa trực tiếp `.github/workflows/ci.yml` để ghim SHA và thêm OWASP dependency-check Maven:**
   - Bị loại trong phạm vi tự thực hiện của task vì vi phạm `AGENTS.md §3` ("Do not edit guardrails: ... CI gates. Propose changes instead") và OWASP dependency-check cần NVD API key trên GitHub Actions. Thay vào đó đề xuất tường minh trong §2 để người dùng phê duyệt hoặc mở chore riêng.

### Touches
Không đụng chạm bất kỳ file nào của `TASK-075` (`payroll`, `asset`, `EmployeePage.tsx`, `docs/ba/RTM.md`):
- **Backend — `attendance` (`SEC-14`, `AC2`/`AC5`):**
  - `backend/src/main/java/vn/hrmpig/attendance/internal/service/punch/TimekeeperFileParser.java` (`WorkbookGuard.inflatesWithin` + `MAX_ROWS`)
  - `backend/src/main/java/vn/hrmpig/attendance/internal/service/punch/TimekeeperCsvParser.java` (giới hạn dòng `MAX_ROWS` đọc tuần tự)
  - `backend/src/main/java/vn/hrmpig/attendance/internal/service/timesheet/TimesheetExporter.java` (dùng `ExcelExports.safeCellValue`)
  - `backend/src/main/java/vn/hrmpig/attendance/internal/service/punch/WebPunchService.java` (chèn `att_punch` idempotent `ON CONFLICT DO NOTHING`)
  - `backend/src/main/java/vn/hrmpig/attendance/internal/repository/AttendancePunchRepository.java` (truy vấn tra bản ghi trùng giây theo chỉ mục duy nhất)
- **Backend — `shared` & `employee` (`SEC-14`, `BR-22`):**
  - `backend/src/main/java/vn/hrmpig/shared/excel/WorkbookGuard.java` (chuyển sang Commons Compress `ZipFile` đọc Central Directory + kiểm CRC32 từng entry, fail-closed)
  - `backend/src/main/java/vn/hrmpig/shared/excel/ExcelSheets.java` (`errorReport` dùng `ExcelExports.safeCellValue`)
  - `backend/src/main/java/vn/hrmpig/employee/internal/service/importing/ImportWorkbooks.java` (`errorReport` uỷ thác sang `ExcelSheets.errorReport` — thoát công thức và loại trùng lặp)
  - `backend/src/main/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandler.java` (sửa chuỗi thông báo `20 MB` → `200 MB`)
- **Tests tự động:**
  - `backend/src/test/java/vn/hrmpig/support/ExcelSecurityFixtures.java` *(mới — helper dùng chung cho zip bomb, XXE, corrupted CRC ZIP)*
  - `backend/src/test/java/vn/hrmpig/attendance/internal/service/punch/TimekeeperFileParserTest.java` *(mới)*
  - `backend/src/test/java/vn/hrmpig/attendance/internal/service/timesheet/TimesheetExporterTest.java` *(mới)*
  - `backend/src/test/java/vn/hrmpig/identity/SecurityHeadersIntegrationTest.java` *(mới — kế thừa `AbstractApiIntegrationTest`)*
  - `backend/src/test/java/vn/hrmpig/shared/excel/ExcelImportsSafetyTest.java`
  - `backend/src/test/java/vn/hrmpig/employee/internal/service/importing/EmployeeSheetParserTest.java`
  - `backend/src/test/java/vn/hrmpig/attendance/AttendancePunchIntegrationTest.java`
  - `backend/src/test/java/vn/hrmpig/attendance/AttendanceImportIntegrationTest.java`
  - `backend/src/test/java/vn/hrmpig/shared/internal/web/GlobalExceptionHandlerTest.java`
- **Hiệu năng, hạ tầng kiểm thử & cấu hình lệnh:**
  - `perf/smoke.js`
  - `deploy/test-prod-stack.sh` (bổ sung `check_documents_rate_limit`)
  - `frontend/nginx.conf` *(chỉ chỉnh nếu ZAP baseline phát hiện cảnh báo thiếu header cần vá)*
  - `.agent/project.yaml` (mở rộng biến `-e PERF_*` và `--add-host=host.docker.internal:host-gateway` trên `cmd_perf`)
  - `.agent/scripts/kit-sec-scan` (thêm `--add-host=host.docker.internal:host-gateway` cho Docker ZAP để phân giải `host.docker.internal` trên môi trường dùng DNS tuỳ chỉnh)
- **Tài liệu sống & QA:**
  - `docs/security/THREAT-MODEL.md`
  - `docs/qa/TASK-045.md`
- **Không đổi schema DB, không đổi OpenAPI contract, không thêm thư viện mới.**

### Risks
- **Rủi ro 1 — `kit-sec-scan dast` trên Docker macOS gặp chứng chỉ tự ký hoặc lệch `Host` Traefik:** Phát hiện ngay khi chạy bước DAST; giảm thiểu bằng cách dựng stack staging cục bộ với `APP_DOMAIN=host.docker.internal` (khớp rewrite của `kit-sec-scan` L26) và kiểm tra mã thoát + file `.agent/local/zap-baseline.html`. Không chạm stack dev hay prod thật.
- **Rủi ro 2 — `cmd_perf` với `--network host` trên Docker Desktop macOS không tới được `127.0.0.1`:** Giảm thiểu bằng cách dùng `BASE_URL=http://host.docker.internal:<port>` khi chạy qua container `grafana/k6` và ghi rõ hướng dẫn ở đầu `perf/smoke.js` + `docs/qa/TASK-045.md`.
- **Rủi ro 3 — `TimesheetExporter` thoát công thức làm thay đổi giá trị chuỗi có dấu `-` ở đầu (nếu có):** Ký hiệu chấm công hợp lệ (`X`, `P`, `L`, `X/2`, `P/X`) và họ tên tiếng Việt không bắt đầu bằng `-`, còn giá trị số đã ghi qua `setCellValue(double)` (không đi qua hàm `cell(..., String)`). Kiểm tra bằng toàn bộ bộ test `TimesheetIntegrationTest` và `TimesheetExporterTest` để đảm bảo không hồi quy.
- **Rủi ro 4 — `WebPunchService` dùng `JdbcTemplate` native `INSERT` bỏ qua JPA `@Entity` lifecycle hoặc RLS:** Vì `TenantAwareDataSource` gắn `app.company_id` trên chính connection của transaction hiện tại, `JdbcTemplate` dùng chung `DataSource` vẫn chịu RLS; cần điền đủ cột (`id`, `group_id`, `company_id`, `employee_id`, `punched_at`, `work_date`, `source`, `client_ip`, `latitude`, `longitude`, `created_at`, `created_by`) và kiểm bằng toàn bộ `AttendancePunchIntegrationTest` + `PunchLocationPurgeIntegrationTest`.
- **Rủi ro 5 — Hạng mục ngoài code trước go-live (`R-02`, `R-03`, `TASK-063` TC-10 upload 199 MB, VPS snapshot `R-06`):** Không thể thay bằng unit test; giảm thiểu bằng việc ghi rõ vào checklist go-live trong `THREAT-MODEL.md` và báo cáo kết quả cho người duyệt. Rollback toàn bộ thay đổi code của task rất đơn giản bằng `kit-task rollback` (không có migration DB hay thay đổi API).

### Slices
1. **Slice 1 — Test đỏ & vá `SEC-14` + `GlobalExceptionHandler` (~220 LOC):** Viết test đỏ cho `TimekeeperFileParserTest`, `TimesheetExporterTest`, XXE & errorReport ở `ExcelImportsSafetyTest` và `EmployeeSheetParserTest`, `GlobalExceptionHandlerTest` → triển khai `WorkbookGuard` + `MAX_ROWS`, `ExcelExports.safeCellValue`, sửa chuỗi `200 MB` → `kit-run check` xanh → checkpoint.
2. **Slice 2 — Test đỏ & vá `WebPunchService` trùng giây + `SecurityHeadersIntegrationTest` (~180 LOC):** Viết test đỏ `sameSecondDoublePunchIsIdempotentWithoutServerError` và `SecurityHeadersIntegrationTest` (`nosniff`, `X-Frame-Options`, `no-store`, chống wildcard CORS, `CacheNames`) → sửa `WebPunchService` idempotent bằng `ON CONFLICT DO NOTHING` → `kit-run check` xanh → checkpoint.
3. **Slice 3 — Kịch bản k6 `perf/smoke.js`, `deploy/test-prod-stack.sh` (`rate-limit-files`) & chạy thực tế DAST + k6 + SBOM (~220 LOC):** Cập nhật `perf/smoke.js`, `.agent/project.yaml` (`cmd_perf`), `deploy/test-prod-stack.sh`; chạy thực tế `deploy/check-ports.sh`, `deploy/test-prod-stack.sh`, `kit-sec-scan sbom`, `npm audit`, `kit-secrets-scan --all`, `kit-sec-scan dast` (vá header nếu ZAP báo High), và `kit-run perf` → ghi số liệu đo thực tế → checkpoint.
4. **Slice 4 — Cập nhật `docs/security/THREAT-MODEL.md`, hoàn thiện `docs/qa/TASK-045.md`, `kit-run testcov`, review & `kit-task verify` (~120 LOC docs):** Cập nhật đầy đủ bảng `STRIDE` & `SEC-01`…`SEC-20`, đánh dấu AC, chạy `kit-run testcov`, `kit-run docs`, `kit-review` / `kit-security` và `kit-task verify`.

## 4. Test plan
- Kế hoạch kiểm thử chi tiết (Core 6 + ánh xạ `AC1`–`AC5`, `TC-01`–`TC-11`): [docs/qa/TASK-045.md](../../docs/qa/TASK-045.md)

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. **Slice 1 (`kit/TASK-045/cp-3`):** Viết 5 nhóm test đỏ TDD (`TimekeeperFileParserTest`, `TimesheetExporterTest`, `ExcelImportsSafetyTest`, `EmployeeSheetParserTest`, `GlobalExceptionHandlerTest`), xác nhận thất bại đúng lý do, sau đó bổ sung `WorkbookGuard.inflatesWithin` + `MAX_ROWS=50_000` (`.xlsx`/`.csv`), `ExcelExports.safeCellValue` cho `TimesheetExporter`/`ExcelSheets.errorReport`/`ImportWorkbooks.errorReport`, sửa thông báo `20 MB` → `200 MB` trong `GlobalExceptionHandler`. Xanh toàn bộ test, Spotless, Checkstyle, PMD, ArchUnit.
2. **Slice 2 (`kit/TASK-045/cp-4`):** Viết test đỏ `AttendancePunchIntegrationTest::sameSecondDoublePunchIsIdempotentWithoutServerError` (tái hiện chính xác `HTTP 500` aborted transaction) và `SecurityHeadersIntegrationTest` (`GET /api/v1/employees/{id}`, `GET /api/v1/auth/me`, chống wildcard CORS, `CacheNames` phi-PII). Chuyển `WebPunchService` sang `INSERT INTO att_punch ... ON CONFLICT (company_id, employee_id, punched_at) DO NOTHING` qua `JdbcTemplate` + tra lại qua `AttendancePunchRepository.findByCompanyIdAndEmployeeIdAndPunchedAt`. Xanh toàn bộ test + lint.
3. **Slice 3 (`kit/TASK-045/cp-5`):** Hoàn thiện `perf/smoke.js` (`nfr02` / `burst` / `smoke`, fail-fast thiếu `PERF_PASSWORD`, preflight warmup, `summaryTrendStats` gồm `p(99)`), cập nhật `cmd_perf` và `kit-sec-scan` (`--add-host=host.docker.internal:host-gateway`), bổ sung `check_documents_rate_limit` trong `deploy/test-prod-stack.sh`. Chạy thực tế `deploy/check-ports.sh`, `deploy/test-prod-stack.sh`, `kit-secrets-scan --all`, `npm audit`, `kit-sec-scan sbom`, OWASP ZAP DAST (stack staging HTTPS cô lập) và k6 `PERF_MODE=burst` (5.001 lượt / 100s trên sizing prod).
4. **Slice 4:** Cập nhật tài liệu sống `docs/security/THREAT-MODEL.md` (`T-01`…`T-21`, `SEC-01`…`SEC-20`, `R-05`/`R-06`, bảng kết quả M1) và `docs/qa/TASK-045.md`, chạy `kit-run testcov`, `kit-run docs`, `kit-run trace`, `kit-run ops`, review hai trục bảo mật & mã nguồn, rồi `kit-task verify` và `kit-task finish`.

## 7. Result
### Thay đổi chính
- **Bảo mật nhập/xuất Excel (`SEC-14`) & thông báo dung lượng (`BR-22`):**
  - `TimekeeperFileParser.java`: kiểm giới hạn byte đọc (20 MB), kiểm zip bomb/CRC qua `WorkbookGuard.inflatesWithin(..., 40 MB)` (fail-closed bằng Commons Compress `ZipFile` + kiểm CRC32 từng entry) và giới hạn 50.000 dòng dữ liệu; trả HTTP `422 ATT_INVALID_IMPORT_FILE` cho tệp độc hại/quá dòng/XXE (giữ `400` cho kiểm định dạng Wise Eye và giới hạn 20 MB); `TimekeeperCsvParser.java` đọc luồng từng dòng có giới hạn 50.000 dòng dữ liệu (trần 200.000 dòng vật lý chống DoS dòng trắng).
  - `TimesheetExporter.java`, `ExcelSheets.java`, `ImportWorkbooks.java` (uỷ thác `errorReport` sang `ExcelSheets.errorReport`): thoát formula injection (`= + - @ \t \r`) bằng `ExcelExports.safeCellValue(...)`.
  - `GlobalExceptionHandler.java`: cập nhật thông báo `MaxUploadSizeExceededException` thành `"File exceeds 200 MB limit"` (`DOC_FILE_TOO_LARGE`).
- **Đồng thời chấm công web (`NFR-02`, `AC5`):**
  - `WebPunchService.java` + `AttendancePunchRepository.java`: chèn idempotent bằng `INSERT INTO att_punch (...) VALUES (...) ON CONFLICT (company_id, employee_id, punched_at) DO NOTHING` (giữ nguyên RLS qua `TenantAwareDataSource`) và đọc lại bản ghi hiện có khi trùng giây, loại bỏ hoàn toàn lỗi `500` PostgreSQL aborted transaction.
- **Kịch bản kiểm thử bảo mật, edge & hiệu năng (`AC1`, `AC2`, `AC3`):**
  - `perf/smoke.js`: hỗ trợ `PERF_MODE=nfr02` (mặc định: 334/phút × 15 phút), `burst` (50/giây × 100 giây = 5.000 lượt), `smoke` (5/giây × 30 giây), fail-fast khi thiếu `PERF_PASSWORD`, dùng pool 6 tài khoản seed, ngưỡng `http_req_failed < 0.01`, `p(95) < 1000 ms`, `http_reqs{name:punch}` tối thiểu (`count>=5000` cho `nfr02`/`burst`, `count>=140` cho `smoke`), `checks > 0.99`.
  - `deploy/test-prod-stack.sh`: bổ sung `check_documents_rate_limit` xác minh `429` trên `/api/v1/documents/**` (`rate-limit-files` 30 req/phút/IP).
  - `.agent/project.yaml` (`cmd_perf`) & `.agent/scripts/kit-sec-scan`: thêm `--add-host=host.docker.internal:host-gateway` và chuyển tiếp `PERF_*` cho container Docker.
  - Test tự động mới/mở rộng: `ExcelSecurityFixtures`, `TimekeeperFileParserTest`, `TimesheetExporterTest`, `SecurityHeadersIntegrationTest`, `ExcelImportsSafetyTest`, `EmployeeSheetParserTest`, `AttendancePunchIntegrationTest`, `AttendanceImportIntegrationTest`, `GlobalExceptionHandlerTest`.

### Kết quả đo thực tế (2026-12-17 / 2026-12-18)
- **DAST OWASP ZAP Baseline (`kit-sec-scan dast https://localhost:18443/` trên stack staging HTTPS cục bộ, `APP_COOKIE_SECURE=true`):** `High: 0`, `Medium: 1` (`10055` CSP `style-src 'unsafe-inline'` cho Ant Design; `script-src 'self'` không inline), `Low: 4` (3× `90004` COEP/COOP/CORP + 1× `2` Private IP Disclosure false positive từ placeholder `192.168.1.0`), `Informational: 5`, `PASS: 61`, `FAIL: 0`.
- **Hiệu năng k6 (`kit-run perf` qua Traefik HTTPS):**
  - `PERF_MODE=burst` (50 req/s × 100s, sizing prod `compose.prod.yaml` `2 vCPU / 2 GB` backend): `5.001` lượt chấm công hoàn tất (`0` dropped), `5.140` tổng HTTP reqs, `http_req_failed = 0,00%` (0/5.140), `checks = 100,00%` (10.122/10.122), `p(50) = 15,36 ms` (`punch: 15,45 ms`), `p(95) = 120,68 ms` (`punch: 121,24 ms`), `p(99) = 252,78 ms`, `max = 427,45 ms`.
  - `PERF_MODE=smoke` (5 req/s × 30s, sizing staging `compose.staging.yaml` `1 vCPU / 1 GB`): `0,00%` lỗi (0/175), `punch p(50) = 44,16 ms`, `p(95) = 62,42 ms`, `p(99) = 115,95 ms`.
- **Biên mạng & chuỗi cung ứng:** `deploy/check-ports.sh` (`SEC-16 ports OK`), `IMAGE_TAG=task045 bash deploy/test-prod-stack.sh` (9/9 PASS), `kit-secrets-scan --all` (`0 leaks`), `cd frontend && npm audit --audit-level=high --omit=dev` (`0 vulnerabilities`), `kit-sec-scan sbom` (183 thành phần, 0 copyleft mạnh).
- **Kiểm thử tự động, trùng lặp & độ phủ (`kit-run check`, `kit-run dup`, `kit-run testcov`, `kit-run docs`, `kit-run trace`, `kit-run ops`):** Backend `mvn verify` **298/298 unit + 401/401 integration = 699/699 test xanh** (JaCoCo `90,98%` Line · `90,35%` Instruction · `71,85%` Branch); Frontend **74/74 file, 433/433 test xanh** (`c8` 100% Stmts/Branch/Funcs/Lines); `kit-run dup` **2,93%** (426 clones, ngưỡng `< 3%`, giảm từ `3,01%`); `kit-run docs` 104/104 sơ đồ xanh; `kit-run trace` 0 lỗi; `kit-run ops` 8/8 kiểm tra xanh.
- **Tài liệu sống đã cập nhật:** `docs/security/THREAT-MODEL.md` (cập nhật toàn bộ `T-01`…`T-21`, `SEC-01`…`SEC-20`, `R-05`/`R-06`, bảng tổng kết nghiệm thu M1), `docs/qa/TASK-045.md` (`TC-01`…`TC-11` toàn bộ `pass`). Không thay đổi schema DB hay OpenAPI contract.

## Risks / rollback notes
- **Rollback:** Không có Flyway migration và không đổi hợp đồng OpenAPI; rollback toàn bộ thay đổi code sạch sẽ qua `git revert` / `kit-task rollback`.
- **Hạng mục thủ công con người trước go-live M1:** (1) pháp chế/DPO xác nhận `R-02` & `R-03`, người phụ trách ký đóng `R-05`; (2) kích hoạt snapshot hằng ngày VPS + sao lưu offline 3 khoá mã hoá + diễn tập khôi phục (`R-06`, `docs/platform/runbooks/deploy-va-rollback-prod.md §3.2`); (3) nếu thuê VPS staging có DNS công cộng, chạy lặp `kit-sec-scan dast` và `kit-run perf` trên VPS đó; (4) thực hiện `TASK-063` TC-10 (upload 199 MB, theo dõi `docker stats`); (5) tuỳ chọn mở chore riêng ghim commit SHA các action `@v4` trong `.github/workflows/ci.yml`.
- **Lưu ý vận hành Redis:** `compose.{staging,prod}.yaml` đặt `--maxmemory 256mb --maxmemory-policy allkeys-lru` dùng chung session + 4 cache phi-PII; cần theo dõi mức sử dụng RAM Redis (`used_memory`) khi nhân sự vượt 1.000 người để tránh đẩy phiên sớm.

## Progress log
- 2026-12-18 00:58 — checkpoint cp-9: Record refreshed PR #83 review
- 2026-12-18 00:58 — Review: BLOCKER 0 · MAJOR 2 fixed (WorkbookGuard fail-closed Commons Compress ZipFile + CRC32, perf/smoke.js min punch volume threshold) · MINOR 2 fixed (kit-run dup 3.01%->2.93%, hostile timekeeper HTTP 422 ATT_INVALID_IMPORT_FILE) — PR #83 CI + CodeRabbit addressed [code 90e00b52ca20]
- 2026-12-18 00:58 — checkpoint cp-8: Address PR #83 CI dup and CodeRabbit review fixes
- 2026-12-18 00:09 — finished, PR to develop
- 2026-12-18 00:04 — checkpoint cp-7: Record code and security review
- 2026-12-18 00:04 — Review: BLOCKER 0 · MAJOR 1 fixed (SecurityHeadersIntegrationTest SEQ collision -> 996B) · MINOR 2 fixed (TimekeeperCsvParser headerIdx<0 guard, perf/smoke.js csrf 204 + host-gateway) — code + security checklist passed [code 3454af5af4ed]
- 2026-12-18 00:03 — checkpoint cp-6: Slice 4: THREAT-MODEL, QA, LESSONS, review fixes and testcov green
- 2026-12-17 23:46 — checkpoint cp-5: Slice 3: k6 NFR-02 script, documents 429 check, DAST and burst verified
- 2026-12-17 23:00 — checkpoint cp-4: Slice 2: idempotent WebPunchService and SecurityHeadersIntegrationTest
- 2026-12-17 22:55 — checkpoint cp-3: Slice 1: SEC-14 Excel hardening and 200 MB upload limit message
- 2026-12-17 22:54 — checkpoint cp-3: Slice 1: SEC-14 Excel hardening and 200 MB upload limit message
- 2026-12-17 22:47 — checkpoint cp-2: sync origin/develop, confirm 4 assumptions and plan-ok
- 2026-12-17 22:47 — Plan approved by Tùng Nguyễn
- 2026-12-17 10:12 — checkpoint cp-1: plan §1-§4 + docs/qa/TASK-045.md
- 2026-12-17 10:03 — started in worktree ../HRM-TASK-045 on feature/TASK-045-kiem-tra-bao-mat-va-hieu-nang-truoc-go-l (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
