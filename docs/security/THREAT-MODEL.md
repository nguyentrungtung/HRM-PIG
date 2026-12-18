---
title: Threat model
status: active
owner: kit-appsec (TASK-005, verified TASK-045)
updated: 2026-12-17
asvs_level: L2
---
# Threat model
<!-- kit-appsec. Living document: update when a trust boundary, asset, integration or personal-data flow changes. -->

## Clarifications Q&A
<!-- Question rounds: .agent/rules/core/questions.md — questions_per_round closed questions with a recommended
     answer each. Write a question down WHEN YOU ASK IT, not when it is answered: kit-questions reads this table,
     so the next session sees what is still owed. Later rounds continue the numbering (7, 8, …), fill the Round
     column, and never re-ask an answered row.
     No human available → "ASSUMPTION: <recommended>"; only a human rewrites it as "CONFIRMED: <answer> (who, date)". -->
| # | Round | Question (options) | Recommended | Answer | Who / date |
|---|---|---|---|---|---|
| 1 | 1 | Người dùng & nơi lưu dữ liệu: a) chỉ VN, dữ liệu tại VN, SMTP trong nước · b) có EU (GDPR) · c) dịch vụ nước ngoài → hồ sơ chuyển dữ liệu xuyên biên giới | a | CONFIRMED (người dùng, 2026-12-09): a — người dùng VN, file trong MinIO container; máy chủ đặt ở đâu cũng được (đặt ngoài VN → chuyển dữ liệu xuyên biên giới, rủi ro R-04) | Tùng Nguyễn, 2026-12-09 |
| 2 | 1 | MFA: a) TOTP bắt buộc cho quản trị/HR/lương · b) không MFA bản đầu · c) bắt buộc mọi người | a | CONFIRMED (người dùng, 2026-12-09): b — không MFA ở bản đầu (rủi ro R-01) | Tùng Nguyễn, 2026-12-09 |
| 3 | 1 | Mật khẩu: a) NIST 800-63B (≥ 10 ký tự, chặn mật khẩu lộ, không ép đổi) · b) truyền thống (8 ký tự, đủ loại, đổi 90 ngày) | a | CONFIRMED (người dùng, 2026-12-09): a | Tùng Nguyễn, 2026-12-09 |
| 4 | 1 | Thời hạn lưu sau nghỉ việc: a) 10 năm rồi ẩn danh, scan CCCD 2 năm · b) vĩnh viễn · c) pháp chế quy định | a | CONFIRMED (người dùng, 2026-12-09): a nhưng lưu vĩnh viễn; tới hạn thì bút danh hoá, có mã bí mật để quản trị tra lại (ADR-0015, rủi ro R-03) | Tùng Nguyễn, 2026-12-09 |
| 5 | 1 | Cơ sở xử lý & sự đồng ý: a) hợp đồng + nghĩa vụ pháp lý, lưu văn bản đồng ý cho dữ liệu ngoài mức cần · b) không quản lý đồng ý trong hệ thống | a | CONFIRMED (người dùng, 2026-12-09): b — không quản lý sự đồng ý trong hệ thống (rủi ro R-02) | Tùng Nguyễn, 2026-12-09 |
| 6 | 1 | Truy cập & file: a) mở Internet qua HTTPS + rate limit + ClamAV · b) chỉ nội bộ/VPN, không quét · c) nội bộ/VPN + ClamAV | a | CONFIRMED (người dùng, 2026-12-09): a — mở Internet, HTTPS qua Traefik (HTTP thường chỉ ở máy dev, ADR-0014), ClamAV | Tùng Nguyễn, 2026-12-09 |

## Scope & assets
| Asset | Sensitivity | Where |
|---|---|---|
| Dữ liệu nhạy cảm nhân viên: CCCD, lương, STK, MST, số BHXH | Cao (Luật 91/2025) | PostgreSQL, mã hoá trường AES-256-GCM (ADR-0013) |
| Giấy tờ số hoá: scan CCCD, hợp đồng có lương, bằng cấp | Cao | Garage (đường dẫn ký hạn 5 phút, ADR-0006) |
| Hồ sơ nhân sự cơ bản, cây tổ chức, danh bạ | Trung bình | PostgreSQL |
| Tài khoản, mật khẩu băm, phiên | Cao | PostgreSQL (Argon2id), Redis (phiên) |
| Bảng mã tái định danh (bút danh hoá) | Rất cao | PostgreSQL `emp_reidentification`, mã hoá khoá riêng (ADR-0015) |
| Khoá: AES trường, HMAC, tái định danh, (RSA JWT khi bật) | Rất cao | biến môi trường/secret do người vận hành cấp |
| Bản sao lưu DB, Garage | Cao | vùng sao lưu (kit-devops) |
| Tài sản công ty, ảnh tài sản (`doc_attachment`), tem QR | Thấp (QR chỉ chứa URL `/assets/{id}`, mở cần đăng nhập + `ASSETS:VIEW` hoặc là người giữ; ảnh qua kiểm magic bytes + ClamAV, TASK-060) | PostgreSQL, Garage |
| Nhật ký truy cập `audit_log` | Cao (bằng chứng pháp lý) | PostgreSQL, chỉ thêm, ≥ 2 năm (BR-20) |

## Data-flow diagram (trust boundaries)
```mermaid
flowchart LR
  subgraph internet[Internet — không tin cậy]
    user([Người dùng / trình duyệt])
    att([File máy chấm công / Excel])
  end
  subgraph edge[Biên — TLS, rate limit]
    traefik[Traefik HTTPS]
  end
  subgraph app[Vùng ứng dụng — mạng Docker nội bộ]
    web[frontend tĩnh]
    api[backend Spring Modulith]
    clam[ClamAV]
  end
  subgraph data[Vùng dữ liệu — không mở cổng ra ngoài]
    db[(PostgreSQL + RLS)]
    redis[(Redis)]
    garage[(Garage)]
  end
  smtp[[SMTP]]
  bak[(Sao lưu)]
  user -- HTTPS --> traefik --> web
  traefik -- /api --> api
  att -. tải lên qua UI .-> traefik
  api -- quét file --> clam
  api --> db
  api --> redis
  api --> garage
  user -- link ký hạn 5 phút /api/v1/.../content --> traefik
  traefik -- /api (hoặc /files khi bật S3_PUBLIC_ENDPOINT) --> api
  api -- TLS --> smtp
  db --> bak
  garage --> bak
```
Điểm vào: đăng nhập/quên mật khẩu, mọi API `/api/v1`, tải file lên, link tải file ký hạn, link trong email, job nền (không có điểm vào ngoài).

## STRIDE
| ID | Element / flow | Threat (S/T/R/I/D/E) | Likelihood | Impact | Risk | Control | Status / owner |
|---|---|---|---|---|---|---|---|
| T-01 | đăng nhập | S: dò mật khẩu, credential stuffing | H | H | High | SEC-01, SEC-02, SEC-03 (khoá 15 phút, rate limit, chặn mật khẩu lộ); MFA chưa có → R-01 | implemented (M1 — TASK-012, TASK-023, TASK-044, TASK-045): khoá 15 phút sau 5 lần sai + lỗi chung + băm giả Argon2id (`AuthIntegrationTest`, `LoginServiceTest`); chặn ~10.000 MK phổ biến (`PasswordPolicyTest`, `PasswordChangeIntegrationTest`); rate limit Traefik `/login` 10/phút/IP & `/activate` 5/phút/IP (`deploy/test-prod-stack.sh` TC-05, TC-08). Quên mật khẩu chưa triển khai ở M1; MFA hoãn sang M2 (`R-01`) |
| T-02 | phiên | S: chiếm phiên (XSS, mạng hở, session fixation) | M | H | High | SEC-04, SEC-05, SEC-06 | implemented (TASK-012, TASK-023, TASK-044, TASK-045): cookie `SESSION` `HttpOnly; SameSite=Lax; Secure`, đổi id khi đăng nhập/đổi MK, hết hạn 30 phút (`AuthIntegrationTest`, `SessionManagementIntegrationTest`); quản lý/thu hồi từng phiên & đổi MK huỷ phiên khác (API chỉ lộ handle SHA-256); header bảo mật Traefik + backend (`deploy/test-prod-stack.sh` TC-02, `SecurityHeadersIntegrationTest`) |
| T-20 | người đã nghỉ việc | S/E: dùng tài khoản/phiên cũ sau ngày làm việc cuối | M | H | High | BR-41: chặn từ 00:00 giờ VN ngày hôm sau ở đăng nhập và mỗi request, job 00:05 khoá + xoá phiên; báo "không còn hiệu lực" chỉ khi mật khẩu đúng | implemented (TASK-023): `AccountDeactivationIntegrationTest`, `EmployeeLeavingIntegrationTest` |
| T-21 | email cảnh báo thiết bị lạ | I/D: lộ thông tin qua email, spam cảnh báo | L | L | Low | chỉ gửi sau đăng nhập đúng mật khẩu từ thiết bị mới, không gửi lần đầu; email chỉ có thời điểm, IP, trình duyệt; cookie thiết bị lưu băm | implemented (TASK-023): `LoginAlertIntegrationTest` |
| T-03 | API thay đổi dữ liệu | T: CSRF | M | M | Medium | SEC-05 | implemented (TASK-012, TASK-045): cookie-to-header (`XSRF-TOKEN` / `X-XSRF-TOKEN`), POST thiếu token → 403 (`AuthIntegrationTest`), không bật wildcard CORS (`SecurityHeadersIntegrationTest`, `deploy/test-prod-stack.sh` TC-07) |
| T-04 | API theo id | I/E: IDOR — xem hồ sơ/phiếu lương người khác, công ty khác | H | H | High | SEC-07, SEC-08 (kiểm quyền từng đối tượng + phạm vi + RLS) | implemented (M1 — TASK-013, TASK-015, TASK-017, TASK-034, TASK-038, TASK-040): Hibernate filter + PostgreSQL RLS (`TenantIsolationIntegrationTest`), kiểm quyền + phạm vi đơn vị từng đối tượng ở mọi module M1 (`AccessIntegrationTest`, `AccountIntegrationTest`, `EmployeeIntegrationTest`, `DocumentIntegrationTest`, `DocumentLibraryIntegrationTest`, `AttendancePunchIntegrationTest`, `RequestDecisionIntegrationTest`, `AuditLogQueryIntegrationTest`, `HeadcountReportIntegrationTest`). Phiếu lương M2 rà tiếp ở `TASK-076`/`TASK-079` |
| T-05 | vai trò | E: người dùng tự nâng quyền / HR công ty A sửa công ty B | M | H | High | SEC-08, SEC-09 | implemented (TASK-015, TASK-017, TASK-025): chống leo thang theo từng công ty (`RoleGuard`), vai trò phạm vi GROUP không mang quyền sang công ty khác, thay đổi vai trò/gán vai trò/thu hồi phiên ghi nhật ký `audit_log` (`AccessIntegrationTest`, `AccountIntegrationTest`) |
| T-06 | trường nhạy cảm | I: lộ CCCD/lương qua API, log, export, cache | M | H | High | SEC-10, SEC-11, SEC-12 | implemented (M1 — TASK-017, TASK-025, TASK-045): AES-256-GCM + HMAC kiểm trùng (`FieldCipherTest`), che `****1234` khi không có `SENSITIVE:VIEW`, sửa cần quyền xem nhạy cảm (`EmployeeIntegrationTest`); xuất báo cáo/bảng công/nhật ký kiểm quyền + ghi `audit_log` (`AuditLogQueryIntegrationTest`, `HeadcountReportIntegrationTest`, `TimesheetIntegrationTest`); `Cache-Control: no-store` trên phản hồi nhạy cảm & `CacheNames` chỉ gồm 4 cache phi-PII (`SecurityHeadersIntegrationTest`, `CacheConfigTest`) |
| T-07 | tải file lên | T: mã độc, file giả đuôi, file quá lớn | M | H | High | SEC-13 | implemented (TASK-038, TASK-040, TASK-063, TASK-045): kiểm whitelist magic bytes/ZIP OOXML-ODF/TXT-CSV (`FileValidatorTest`), luồng ≤ 200 MB (`GlobalExceptionHandlerTest::maxUploadSizeUses200MbLimit`), quét ClamAV `zINSTREAM` fail-closed `CLAMD_CONF_StreamMaxLength: 210M` (`ClamAvScannerTest`), `DocumentIntegrationTest`, `DocumentLibraryIntegrationTest` |
| T-08 | link tải file | I: chia sẻ/đoán link | L | H | Medium | đường dẫn ký hạn 5 phút sau kiểm quyền (ADR-0006), tên object là UUID | implemented (TASK-038, TASK-040, TASK-044): object key UUID trên Garage S3, presign 300s (`GarageS3StorageTest`), `Content-Disposition: attachment` trừ PDF/ảnh xem trước với CSP `frame-ancestors 'self'` (`DocumentIntegrationTest`, `deploy/test-prod-stack.sh` TC-07) |
| T-09 | nhập Excel | T: công thức Excel độc (CSV/formula injection) khi xuất lại; XXE | M | M | Medium | SEC-14 | implemented (TASK-021, TASK-025, TASK-036, TASK-045): chặn zip bomb (`WorkbookGuard.inflatesWithin` 40 MB + `EmployeeSheetParser` 64/160 MB), giới hạn số dòng (`ExcelImports`/`EmployeeSheetParser` 5.000 dòng, `TimekeeperFileParser`/`TimekeeperCsvParser` 50.000 dòng), POI 5.4.1 chặn XXE `disallow-doctype-decl`, thoát công thức `= + - @ \t \r` ở mọi luồng xuất `ExcelExports`, `TimesheetExporter`, `ExcelSheets.errorReport`, `ImportWorkbooks.errorReport` (`ExcelExportsTest`, `ExcelImportsSafetyTest`, `EmployeeSheetParserTest`, `TimekeeperFileParserTest`, `TimesheetExporterTest`, `WiseEyeMatrixParserTest`) |
| T-10 | nhật ký | R: chối bỏ thao tác xem/sửa dữ liệu nhạy cảm | M | M | Medium | SEC-15 (`audit_log` chỉ thêm, ≥ 2 năm) | implemented (TASK-017, TASK-025): ghi xem/tạo/sửa/xoá/tra cứu/xuất kèm `ip_address` (`ClientIpFilterTest`), tự ghi nhật ký xem/xuất nhật ký (`REQUIRES_NEW`), DB thu hồi `UPDATE`/`DELETE`/`TRUNCATE` với `hrm_app` (`AuditLogIntegrationTest`, `AuditLogQueryIntegrationTest`) |
| T-11 | công thức lương | T: sửa công thức để thay đổi lương | L | H | Medium | công thức có phiên bản + phê duyệt + nhật ký (ADR-0007, BR-26…BR-28) | deferred to M2 (`TASK-076`, `TASK-079`) — lõi công thức & dry-run đã có test (`PayrollIntegrationTest`, `FormulaEvaluatorTest`, `FormulaValidatorTest`); chốt đối chiếu kỳ lương và kiểm toán bảo mật M2 tại `TASK-076`/`TASK-079` |
| T-12 | API công khai | D: dồn yêu cầu, file lớn, nhập file lớn | M | M | Medium | SEC-02, giới hạn kích thước, job nền (ADR-0005) | implemented (M1 — TASK-044, TASK-063, TASK-045): Traefik rate limit `/login` (10/p), `/activate` (5/p), `/documents` & `/library-documents` (30/p) (`deploy/test-prod-stack.sh` TC-05, TC-08, TC-09); giới hạn upload 200 MB dạng luồng + giới hạn workbook 40 MB / 50.000 dòng (`TimekeeperFileParserTest`, `GlobalExceptionHandlerTest`); chịu tải chấm công 5.000 lượt (`perf/smoke.js`, `AttendancePunchIntegrationTest`) |
| T-13 | DB/Redis/Garage | I/T: truy cập trực tiếp từ Internet | L | H | Medium | SEC-16 (không publish cổng, mật khẩu dịch vụ, mạng nội bộ) | implemented (TASK-044, TASK-045): chỉ `traefik` mở 80/443; `postgres`/`redis`/`garage` cô lập trên mạng `internal: true`, Redis bật `--requirepass` + AOF + `--maxmemory 256mb --maxmemory-policy allkeys-lru` (lưu ý theo dõi RAM Redis khi tải tăng để tránh đẩy sớm phiên), kiểm cổng tự động bằng `deploy/check-ports.sh` và `deploy/test-prod-stack.sh` TC-04; `hrm_app` không phải chủ bảng (`TenantIsolationIntegrationTest::applicationIsNotTheTableOwner`) |
| T-14 | sao lưu | I: lộ bản sao lưu | L | H | Medium | SEC-17 (mã hoá backup, khoá riêng) | deferred by decision (`R-06`, `docs/platform/PLATFORM.md` Q7, §7, §10 — Tùng Nguyễn, 2026-12-09): không xây script backup mức ứng dụng; dùng snapshot hằng ngày của nhà cung cấp VPS + bản sao offline 3 khoá mã hoá (`APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY`) + diễn tập khôi phục trước go-live (`docs/platform/runbooks/deploy-va-rollback-prod.md §3.2`) |
| T-15 | bảng tái định danh | I: tra danh tính người đã nghỉ | L | H | Medium | SEC-18 (ADR-0015) | implemented (TASK-073): `emp_reidentification` mã hoá AES-256-GCM bằng khoá riêng `APP_REID_KEY` + xoay `key_version`, chặn `SYSTEM_ADMIN` giữ `PRIVACY:VIEW` hoặc gọi `/reidentify`, bắt buộc lý do ≥ 10 ký tự ghi `audit_log`, trả `Cache-Control: no-store` và tự xoá trên UI sau 5 phút không export (`PseudonymizationIntegrationTest`, `ReidentificationIntegrationTest`, `DocumentRetentionIntegrationTest`, `PunchLocationPurgeIntegrationTest`, `ReidCipherTest`) |
| T-16 | link email (đặt lại mật khẩu, mời) | S: dùng lại/đoán token | L | H | Medium | token một lần 32 byte, lưu SHA-256, 30 phút (ADR-0013) | implemented (M1 lời mời kích hoạt — TASK-015): `OneTimeTokens` 32 byte ngẫu nhiên, lưu SHA-256, dùng 1 lần (`AccountIntegrationTest`); phần đặt lại/quên mật khẩu hoãn vì chưa triển khai ở M1 (`docs/modules/identity.md`) |
| T-17 | chuỗi cung ứng | T: thư viện/ảnh Docker độc | M | H | High | SEC-19 | implemented (M1 — TASK-044, TASK-045): `cd.yml` ghim commit SHA toàn bộ action + provenance/SBOM + Trivy image `HIGH,CRITICAL`; `ci.yml` chạy Semgrep + Trivy fs `HIGH,CRITICAL` + CycloneDX SBOM (thay OWASP dependency-check Maven cần NVD API key); cục bộ `npm audit --audit-level=high --omit=dev` = 0 vuln, `kit-sec-scan sbom` = 183 thành phần (0 copyleft mạnh), `kit-secrets-scan --all` = 0 rò rỉ. Tuỳ chọn mở chore riêng ghim commit SHA cho 4 action `@v4` trong `ci.yml` |
| T-18 | chấm công web | S: chấm công hộ, giả vị trí GPS/IP | M | M | Medium | kiểm vùng IP/GPS phía máy chủ (US-20), ghi IP + thiết bị; giả GPS không chặn được hoàn toàn → báo cáo bất thường | implemented (TASK-034, TASK-045): `WebPunchService` kiểm CIDR/GPS phía máy chủ, kế thừa đơn vị cha, lưu `client_ip`/toạ độ & idempotent trùng giây (`AttendancePunchIntegrationTest`, `LocationMatcherTest`), tự xoá IP/GPS sau 12 tháng chốt công (`PunchLocationPurgeIntegrationTest`) |
| T-19 | quản trị hệ thống | E: tài khoản quản trị bị lộ | M | H | High | SEC-20 (ít tài khoản quản trị, mật khẩu mạnh, nhật ký); MFA → R-01 | implemented (TASK-012, TASK-023, TASK-078): tạo 1 quản trị đầu tiên (`AdminSeederTest`), cảnh báo email thiết bị lạ (`LoginAlertIntegrationTest`), cảnh báo email khi đổi mật khẩu (`PasswordChangeIntegrationTest`), xem/thu hồi phiên (`SessionManagementIntegrationTest`), quy trình vận hành (`docs/platform/runbooks/deploy-va-rollback-prod.md §3.5`); MFA → `R-01` (M2) |

## Security requirements (ASVS L2 — ADR-0014)
Bảng đối chiếu trạng thái thực tế M1 (`TASK-045`, 2026-12-17): mọi mục áp dụng cho M1 đều có kiểm thử tự động chứng minh hoặc ghi rõ lý do hoãn.
| ID | Requirement | ASVS | Áp vào | Trạng thái & bằng chứng kiểm chứng (M1) |
|---|---|---|---|---|
| SEC-01 | 5 lần sai liên tiếp → khoá đăng nhập 15 phút; thông báo lỗi không tiết lộ tài khoản có tồn tại | V6 | FR-16, US-10 | **implemented** — `AuthIntegrationTest`, `LoginServiceTest` |
| SEC-02 | Rate limit: đăng nhập 10/phút/IP, kích hoạt 5/phút/IP, quên mật khẩu 3/giờ/tài khoản, tải/tải lên tài liệu 30/phút/IP → 429 | V2/V6 | Traefik (`deploy/traefik/dynamic.yml`, TASK-044) + backend | **implemented (M1) / partial (quên MK hoãn)** — `/login`, `/activate`, `/documents` trả `429` kiểm chứng qua `deploy/test-prod-stack.sh` (`TC-05`, `TC-08`, `TC-09`); nhánh quên mật khẩu 3/giờ/tài khoản hoãn vì endpoint quên mật khẩu chưa triển khai ở M1 (`docs/modules/identity.md`) |
| SEC-03 | Mật khẩu NIST: 10–128 ký tự, chặn danh sách mật khẩu phổ biến/lộ, không ép đổi định kỳ; Argon2id | V6 | US-09, US-10 | **implemented** — `PasswordPolicyTest`, `PasswordChangeIntegrationTest`, `AuthIntegrationTest` |
| SEC-04 | Cookie phiên `HttpOnly; Secure; SameSite=Lax`, đổi id khi đăng nhập, hết hạn 30 phút không hoạt động, đăng xuất xoá phiên | V7 | ADR-0004 | **implemented** — `AuthIntegrationTest`, `SessionManagementIntegrationTest`, `deploy/test-prod-stack.sh` |
| SEC-05 | CSRF token cookie-to-header cho mọi request thay đổi; CORS chỉ origin của frontend | V3 | ADR-0004 | **implemented** — `AuthIntegrationTest`, `SecurityHeadersIntegrationTest`, `deploy/test-prod-stack.sh` (`TC-07`) |
| SEC-06 | CSP chặn inline script, X-Content-Type-Options, Referrer-Policy, frame-ancestors 'none' (riêng `/content` dùng `'self'`), HSTS, TLS 1.2+ | V3 | Traefik (`deploy/traefik/dynamic.yml`, TASK-044) | **implemented** — `deploy/test-prod-stack.sh` (`TC-02`, `TC-07`), `SecurityHeadersIntegrationTest`, OWASP ZAP DAST (0 High, 61 PASS) |
| SEC-07 | Mọi truy cập theo id kiểm quyền đối tượng + phạm vi đơn vị (BR-01…BR-03) ở service; test IDOR cho mỗi endpoint có id | V8 | mọi module | **implemented (M1)** — `AccessIntegrationTest`, `AccountIntegrationTest`, `EmployeeIntegrationTest`, `DocumentIntegrationTest`, `DocumentLibraryIntegrationTest`, `AttendancePunchIntegrationTest`, `RequestDecisionIntegrationTest`, `AuditLogQueryIntegrationTest`, `HeadcountReportIntegrationTest` |
| SEC-08 | Tách dữ liệu theo công ty: `companyId` từ phiên, RLS lớp hai; test chống lọt dữ liệu mỗi repository | V8 | ADR-0003 | **implemented** — `TenantIsolationIntegrationTest`, `OrganizationApiIntegrationTest`, `EmployeeIntegrationTest`, `DocumentIntegrationTest`, `AttendancePunchIntegrationTest` |
| SEC-09 | Thay đổi vai trò/quyền chỉ quản trị; người dùng không gán quyền cao hơn quyền mình có; ghi nhật ký | V8 | US-08 | **implemented** — `AccessIntegrationTest`, `AccountIntegrationTest`, `AuditLogQueryIntegrationTest` |
| SEC-10 | Trường nhạy cảm mã hoá AES-256-GCM; API trả dạng che (`***1234`) trừ khi có quyền "Xem dữ liệu nhạy cảm" và gọi endpoint hiện rõ | V11/V14 | BR-03, FR-14 | **implemented** — `FieldCipherTest`, `EmployeeIntegrationTest` (`GET /api/v1/employees/{id}`, `GET /api/v1/employees/me`) |
| SEC-11 | Không ghi PII, lương, token, mật khẩu vào log/URL/thông báo lỗi; không cache dữ liệu nhạy cảm (ADR-0011) | V16 | backend.md §7 | **implemented** — `SecurityHeadersIntegrationTest` (`Cache-Control: no-store`, `CacheNames` chỉ 4 cache phi-PII), `CacheConfigTest`, `GlobalExceptionHandlerTest` (không lộ stack trace/secret) |
| SEC-12 | Xuất Excel/PDF chứa dữ liệu nhạy cảm chỉ với quyền tương ứng, ghi nhật ký | V8/V16 | US-23 | **implemented** — `HeadcountReportIntegrationTest`, `AuditLogQueryIntegrationTest`, `TimesheetIntegrationTest` |
| SEC-13 | File: whitelist loại theo nội dung (magic bytes, cấu trúc ZIP cho OOXML/ODF, TXT/CSV không byte điều khiển), ≤ 200 MB xử lý dạng luồng (ADR-0023), quét ClamAV trước khi lưu chính thức, tên object UUID, tải về `Content-Disposition: attachment` trừ PDF/ảnh xem trước | V5 | BR-22, US-24 | **implemented** — `FileValidatorTest`, `ClamAvScannerTest`, `GarageS3StorageTest`, `DocumentIntegrationTest`, `DocumentLibraryIntegrationTest`, `GlobalExceptionHandlerTest::maxUploadSizeUses200MbLimit` |
| SEC-14 | Nhập Excel: tắt XXE/external entity (POI an toàn), giới hạn dòng/kích thước; khi xuất, ô bắt đầu bằng `= + - @` được thoát | V5 | US-06, US-21 | **implemented** — `TimekeeperFileParserTest`, `TimesheetExporterTest`, `ExcelImportsSafetyTest`, `EmployeeSheetParserTest`, `ExcelExportsTest`, `WiseEyeMatrixParserTest` |
| SEC-15 | `audit_log` chỉ thêm (không UPDATE/DELETE với user ứng dụng), lưu ≥ 2 năm, có ai/lúc nào/đối tượng/trường/hành động/IP | V16 | BR-20, NFR-04 | **implemented** — `AuditLogIntegrationTest`, `AuditLogQueryIntegrationTest`, `ClientIpFilterTest` |
| SEC-16 | PostgreSQL, Redis (có mật khẩu + AOF, `256mb allkeys-lru`), Garage không publish cổng ra Internet (`internal: true`); user DB của ứng dụng không phải superuser (RLS có hiệu lực) | V13 | kit-devops (`compose/compose.prod.yaml`, `deploy/check-ports.sh`, TASK-044) | **implemented** — `deploy/check-ports.sh`, `deploy/test-prod-stack.sh` (`TC-04`), `TenantIsolationIntegrationTest::applicationIsNotTheTableOwner` |
| SEC-17 | Bản sao lưu mã hoá, khoá lưu tách khỏi máy chủ; thử khôi phục định kỳ | V14 | kit-devops | **deferred (`R-06`)** — Đã chốt tại `docs/platform/PLATFORM.md` Q7, §7, §10 (Tùng Nguyễn, 2026-12-09): dùng snapshot hằng ngày của nhà cung cấp VPS + sao lưu offline 3 khoá mã hoá + diễn tập khôi phục trước go-live (`deploy-va-rollback-prod.md §3.2`) |
| SEC-18 | Bút danh hoá sau N năm nghỉ việc (mặc định 10, cấu hình 1..100); tra lại danh tính chỉ quyền `PRIVACY:VIEW` (không phải `SYSTEM_ADMIN`), nhập lý do ≥ 10 ký tự, ghi nhật ký; giấy tờ không bắt buộc > 2 năm chỉ Data Admin xem; xoá IP/GPS chấm công > 12 tháng sau chốt kỳ công | V8/V14 | ADR-0015 (TASK-073) | **implemented** — `PseudonymizationIntegrationTest`, `ReidentificationIntegrationTest`, `DocumentRetentionIntegrationTest`, `PunchLocationPurgeIntegrationTest`, `ReidCipherTest` |
| SEC-19 | SBOM mỗi bản build, OWASP dependency-check (CVSS ≥ 7 chặn build), `npm audit`, trivy quét ảnh; phiên bản thư viện/action/ảnh ghim cố định; giấy phép không copyleft mạnh | V15 | CI | **implemented (CI dùng Trivy fs + Semgrep + SBOM)** — `ci.yml` (Semgrep + Trivy fs `HIGH,CRITICAL` + CycloneDX SBOM thay OWASP dependency-check cần NVD API key), `cd.yml` (ghim SHA toàn bộ action + Trivy image `HIGH,CRITICAL`); cục bộ `npm audit` = 0 high/critical, `kit-sec-scan sbom` = 183 thành phần (0 copyleft mạnh), `kit-secrets-scan --all` = 0 rò rỉ. Tuỳ chọn chore riêng ghim SHA 4 action `@v4` ở `ci.yml` |
| SEC-20 | Thông báo email khi đăng nhập từ thiết bị/IP mới và khi đổi mật khẩu; quản trị xem danh sách phiên và thu hồi | V6/V7 | US-09, US-10, US-49 | **implemented** — `LoginAlertIntegrationTest`, `PasswordChangeIntegrationTest`, `SessionManagementIntegrationTest`, `AdminSeederTest` |

## Abuse cases
- Nhân viên đổi `employeeId` trong URL phiếu lương để xem lương đồng nghiệp → 403/404, ghi nhật ký (SEC-07).
- HR công ty A gọi API với id hồ sơ công ty B → không thấy (RLS + lọc), test chống lọt (SEC-08).
- HR sửa email hồ sơ thành email tài khoản người khác để chiếm liên kết → liên kết chỉ gắn khi hồ sơ chưa liên kết, không bao giờ chuyển (TASK-017).
- Người chỉ thấy dạng che sửa hồ sơ để ghi đè số tài khoản nhận lương → sửa cần quyền xem nhạy cảm, 403 (TASK-017).
- Người đã nghỉ việc giữ phiên mở trên máy cá nhân để tiếp tục xem dữ liệu → hết ngày làm việc cuối mọi request 401, job xoá phiên (T-20, TASK-023).
- Kẻ chiếm được mật khẩu đăng nhập từ trình duyệt lạ → chủ tài khoản nhận email cảnh báo, tự đăng xuất phiên lạ và đổi mật khẩu (T-21, TASK-023).
- Kẻ tấn công thử hàng loạt email/mật khẩu bị lộ ở nơi khác → rate limit + khoá + chặn mật khẩu lộ (SEC-01…SEC-03).
- Tải file `.pdf` thực chất là file thực thi/macro → magic bytes + ClamAV từ chối (SEC-13).
- Người có quyền sửa công thức lương tăng lương cho mình → công thức cần phê duyệt, có phiên bản và nhật ký (T-11).
- Lộ file backup DB → trường nhạy cảm và bảng tái định danh vẫn mã hoá, khoá không nằm trong backup (SEC-10, SEC-17, SEC-18).

## Accepted risks (named human + date required)
| ID | Risk | Why accepted | Who | Date | Review by |
|---|---|---|---|---|---|
| R-01 | Không có MFA: lộ mật khẩu tài khoản quản trị/HR/lương = lộ dữ liệu cả công ty | Giảm phạm vi bản đầu (câu 2b); bù bằng SEC-01…SEC-03, SEC-20 | Tùng Nguyễn | 2026-12-09 | Trước go-live M2 |
| R-02 | Không quản lý sự đồng ý xử lý dữ liệu cá nhân trong hệ thống | Câu 5b; cơ sở xử lý dựa trên hợp đồng lao động + nghĩa vụ pháp lý — **pháp chế/DPO phải xác nhận**, đồng ý (nếu cần) quản lý ngoài hệ thống | Tùng Nguyễn | 2026-12-09 | Trước go-live M1 |
| R-03 | Lưu vĩnh viễn (chỉ bút danh hoá) có thể trái nguyên tắc lưu trong thời gian cần thiết | Câu 4; ADR-0015 — **pháp chế xác nhận** | Tùng Nguyễn | 2026-12-09 | Trước go-live M1 |
| R-04 | Máy chủ có thể đặt ngoài VN → chuyển dữ liệu cá nhân xuyên biên giới | Câu 1 "host ở đâu cũng được"; nếu ngoài VN phải lập hồ sơ đánh giá tác động chuyển dữ liệu | Tùng Nguyễn | 2026-12-09 | Khi chọn nơi host (kit-devops) |
| R-05 | Stored XSS qua ô ghi chú / mô tả định dạng (HTML) | Backend lọc whitelist qua `HtmlSanitizer` (OWASP Java HTML Sanitizer, chỉ cho phép thẻ cơ bản + `rel=noopener`), frontend hiển thị qua TipTap schema (`RichTextView`), không dùng `dangerouslySetInnerHTML` (`HtmlSanitizerTest`) | Agent (cần người dùng ký đóng trước go-live M1) | 2026-12-14 | Trước go-live M1 |
| R-06 | Không có script sao lưu mức ứng dụng (`SEC-17`); dựa vào snapshot hằng ngày của nhà cung cấp VPS | Đã chốt tại `docs/platform/PLATFORM.md` Q7, §7, §10; kết hợp sao lưu offline 3 khoá mã hoá (`APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY`) và diễn tập khôi phục trước go-live (`deploy-va-rollback-prod.md §3.2`) | Tùng Nguyễn | 2026-12-09 | Trước go-live M1 |

## Kết quả nghiệm thu bảo mật & hiệu năng M1 (TASK-045, 2026-12-17)
- **DAST OWASP ZAP Baseline (`kit-sec-scan dast` trên stack staging Traefik HTTPS cục bộ, `APP_COOKIE_SECURE=true`):** `0 High` (`FAIL: 0`), `1 Medium` (`10055` CSP `style-src 'unsafe-inline'` bắt buộc cho Ant Design CSS-in-JS; `script-src 'self'` chặn inline script), `4 Low` (3× `90004` COEP/COOP/CORP + 1× `2` Private IP Disclosure false positive từ chuỗi mẫu nhập CIDR `192.168.1.0` trong bundle UI), `5 Informational`, `61 PASS`.
- **Hiệu năng chấm công cao điểm (`NFR-02`, `perf/smoke.js`, `kit-run perf` qua Traefik HTTPS):**
  - `PERF_MODE=burst` (5.001 lượt chấm công nén trong 100 giây = `50 req/s`, gấp ~9× `NFR-02`, trên cấu hình sizing prod `compose.prod.yaml` `2 vCPU / 2 GB` backend): `5.140` tổng HTTP requests, `0` dropped iterations, `http_req_failed = 0,00%` (0/5.140), `checks = 100,00%` (10.122/10.122), `p(50) = 15,36 ms` (`punch: 15,45 ms`), `p(95) = 120,68 ms` (`punch: 121,24 ms`, đạt xa ngưỡng `< 1000 ms`), `p(99) = 252,78 ms`, `max = 427,45 ms`.
  - `PERF_MODE=smoke` (`5 req/s × 30 s`, tương đương tải `NFR-02` `5,56 req/s`) trên sizing staging nhỏ (`compose.staging.yaml` `1 vCPU / 1 GB`): `0,00%` lỗi (0/175), `punch p(50) = 44,16 ms`, `p(95) = 62,42 ms`, `p(99) = 115,95 ms` (ở mức burst 9× `50 req/s` trên `1 vCPU`, tỉ lệ lỗi vẫn `0,00%` nhưng CPU bị nghẽn làm `p(95) = 2,39 s` — khẳng định cấu hình prod `2 vCPU / 2 GB` trong `docs/platform/sizing.md` là cần thiết cho biên an toàn cao điểm).
- **Biên mạng, chuỗi cung ứng & bí mật:** `deploy/check-ports.sh` (`SEC-16 ports OK`); `deploy/test-prod-stack.sh` (9/9 kiểm thử xanh gồm `429` cho `/login`, `/activate`, `/documents`, `404` cho `/actuator/**`, header bảo mật, rolling deploy zero-5xx); `kit-secrets-scan --all` (`0 leaks` / 17,70 MB); `npm audit --audit-level=high --omit=dev` (`0 vulnerabilities`); `kit-sec-scan sbom` (183 thành phần, 0 giấy phép copyleft mạnh: 133 MIT, 2 Apache-2.0, 1 0BSD, 1 BSD-3-Clause).
- **Đầu việc thủ công con người trước go-live M1:** (1) pháp chế/DPO xác nhận `R-02` và `R-03`; (2) ký đóng `R-05`; (3) bật snapshot VPS + lưu offline 3 khoá mã hoá + diễn tập khôi phục (`R-06`, `deploy-va-rollback-prod.md §3.2`); (4) chạy lại `kit-sec-scan dast` và `kit-run perf` trên VPS staging/prod có DNS thật nếu thuê VPS staging riêng; (5) chạy thủ công `TASK-063` TC-10 (upload 199 MB, theo dõi `docker stats`); (6) tuỳ chọn mở chore riêng ghim commit SHA các action `@v4` trong `.github/workflows/ci.yml`.
