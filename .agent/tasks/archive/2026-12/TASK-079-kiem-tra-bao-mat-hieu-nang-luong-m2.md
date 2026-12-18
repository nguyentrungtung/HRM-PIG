---
id: TASK-079
title: Kiểm tra bảo mật, hiệu năng, lương M2
status: done
type: feature
priority: P1
tags: []
size: M
template: 4
goal_ref: G4
change: 
depends_on: [TASK-070, TASK-071, TASK-072, TASK-073, TASK-076, TASK-077, TASK-078, TASK-045]
assignee:
branch: feature/TASK-079-kiem-tra-bao-mat-hieu-nang-luong-m2
worktree: ../HRM-TASK-079
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-18 19:22
started: 2026-12-18
done: 2026-12-18
---
# TASK-079 — Kiểm tra bảo mật, hiệu năng, lương M2
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish. -->

## 1. Understand
### Vấn đề, đối tượng chịu ảnh hưởng và mục tiêu
`TASK-079` là tác vụ chốt nghiệm thu cuối cùng trước khi phát hành mốc M2 (và hoàn tất toàn bộ phạm vi M1 + M2 của dự án HRM-PIG). Toàn bộ các tính năng nghiệp vụ M1, M2 (`asset`, `advance`, `calendar`, `correspondence`, `onboarding`, `payroll`, `reporting`, `privacy/SEC-18`, `TASK-078`), `TASK-045` (bảo mật/hiệu năng M1) và Wave 2 refactor (`TASK-093`, `TASK-094`) đã merge vào `develop` (`8a22eab`). Trước khi phát hành M2 cho HR, kế toán lương, quản lý và nhân viên toàn tập đoàn, cần kiểm chứng có bằng chứng đo đạc thực tế trên 4 trụ cột:
1. **Độ chính xác tính lương 100% tới 1 VND (`NFR-08`, `AC1`):** Mở rộng bộ đối chiếu chuẩn luật Việt Nam và kiểm chứng xuyên suốt từ engine đến pipeline DB/worker/export/phiếu lương nhân viên.
2. **Hiệu năng lập/tính kỳ lương quy mô 5.000 nhân viên < 5 phút, 0 lỗi (`SOLUTION.md §2 Q4`, `AC2`):** Loại bỏ các điểm nghẽn đọc/giải mã thừa phát hiện trên đường nóng 5.000 NV và chứng minh bằng kiểm thử tích hợp quy mô thực tế 5.000 NV qua Redis Streams `jobs:payroll` + PostgreSQL 16 + RLS + AES-256-GCM.
3. **Rà soát bảo mật toàn diện các module M2 (`AC3`):** Kiểm tra `payroll`, `calendar`, `correspondence`, `onboarding`, `asset`, `advance`, `reporting`, `SEC-18` (`APP_REID_KEY`), vá các khe bảo mật phát hiện được, chạy `kit-sec-scan` (DAST + SBOM), `npm audit`, `kit-secrets-scan --all`, `deploy/check-ports.sh`, cập nhật quyết định rủi ro `R-01` (MFA) và đồng bộ `docs/security/THREAT-MODEL.md`, `docs/security/PII-REGISTER.md`.
4. **Hoàn thiện ma trận truy vết `docs/ba/RTM.md` (`AC4`):** Xoá toàn bộ ô trống / trạng thái cũ cho mọi yêu cầu M1 + M2 (73 FR, 55 US — trừ `FR-49`/`US-38` hoãn sang giai đoạn 2) và bổ sung bảng truy vết `NFR-01`…`NFR-08`, đồng thời đồng bộ `docs/plan/ROADMAP.md` và `.agent/memory/STATE.md`.

Source: `NFR-08` (`docs/ba/REQUIREMENTS.md`), `docs/ba/RTM.md`, `docs/architecture/SOLUTION.md` (§2 Q4, §7, §9), `docs/security/THREAT-MODEL.md` (`T-04`, `T-06`, `T-11`, `T-15`, `SEC-06`–`SEC-19`, `R-01`, `R-05`), `docs/security/PII-REGISTER.md`, `docs/plan/ROADMAP.md` (`TASK-068`, `TASK-079`, 2026-12-16).

### Hiện trạng đo đạc trực tiếp trong `/Users/tungnt/Desktop/Project/HRM-TASK-079`
- **AC1 (`NFR-08` — độ chính xác tính lương):**
  - `backend/src/test/resources/payroll/nfr08-reference-cases.json` hiện có **8 ca** chuẩn luật VN (BHXH 8% trần 46,8tr, BHYT 1,5% trần 46,8tr, BHTN 1% trần 99,2tr, giảm trừ 11tr/4,4tr, thuế TNCN 7 bậc, OT 150/200/300%), mới kiểm ở mức unit test `PayrollNfr08VerificationTest` gọi trực tiếp `PayrollCalculationEngine`.
  - Thiếu các ca biên quan trọng: biên chính xác bậc 1→2 (`5.000.000`), bậc 2→3 (`10.000.000`), bậc 4→5 (`32.000.000`), bậc 5→6 (`52.000.000`), bậc 6→7 (`80.000.000`); nhân viên vào làm giữa tháng / nửa ngày công (`10,5/22` gây làm tròn `HALF_UP` tới 1 VND); nghỉ không lương ≥ 14 ngày không đóng BH (`luong_dong_bh = 0`); nhiều người phụ thuộc (`3..5` NPT kéo thuế về `0`); kết hợp đầy đủ phụ cấp chịu thuế + không chịu thuế + thưởng + khấu trừ khác + OT cả 3 loại ngày; công hưởng lương `0` vẫn có thưởng; đổi bảng BH/thuế theo `effectiveFrom` (`BR-28`); và chưa có kiểm thử đối chiếu xuyên suốt full pipeline (`PayrollCalculationWorker` → `pay_payslip` AES-256-GCM → `PayrollExportService` Excel chi lương/tổng hợp → `MyPayslipService` chi tiết & PDF → đóng/mở lại/tính lại).
- **AC2 (Hiệu năng kỳ lương 5.000 NV < 5 phút trên `jobs:payroll`):**
  - Phần đã thiết kế tốt: `PayrollCalculationWorker` (`BATCH_SIZE = 500`) chạy từng lô 500 NV trong transaction riêng (giới hạn Hibernate 1st-level cache); `EmployeeSalaryRepository.findByCompanyIdAndEmployeeIdIn` truy vấn 1 lần/lô (10 truy vấn cho 5.000 NV, có index `ix_pay_employee_salary_lookup`); `BaseEntity` sinh UUIDv7 phía Java kết hợp `hibernate.jdbc.batch_size: 50`, `order_inserts: true`, `order_updates: true` (`application.yml:20-25`); `SpringRedisStreamQueue` không thu hồi sớm message đang chạy.
  - **4 điểm nghẽn thực tế phát hiện trong mã nguồn khi chạy 5.000 NV:**
    1. `PayrollCalculationWorker.finalizeRun` (`PayrollCalculationWorker.java:281-290`): gọi `payslips.findByPayRunIdOrderByEmployeeCodeAsc(target.runId())` để cộng 4 số tổng (`gross`, `insurance`, `pit`, `net`), làm tải lại toàn bộ **5.000 `Payslip`** và giải mã **5.000 × 9 cột = 45.000 trường AES-256-GCM** (kèm ~5.000 chuỗi `detail_payload` JSON) dù worker vừa tính xong từng lô; đồng thời gọi derived delete `payslips.deleteByPayRunIdAndEmployeeIdNotIn(runId, currentIds)` (Spring Data JPA `SELECT` rồi xoá từng entity với mệnh đề `NOT IN` 5.000 UUID) ngay cả khi không có phiếu thừa.
    2. `EmployeeRepository.findEmployedBetween` (`EmployeeRepository.java:120-125`, gọi từ `EmployeeLookupService.java:140`): `select e from Employee e` tải 5.000 entity `Employee` đầy đủ và giải mã **4 cột AES-256-GCM/NV = 20.000 lần giải mã** (`nationalId`, `taxCode`, `socialInsuranceNo`, `bankAccount`) dù `EmploymentSpan` không dùng bất kỳ cột mã hoá nào (trong khi `findHeadcountRows` và `findDashboardRows` ngay bên dưới ở dòng `139-154` đã dùng JPQL constructor projection không giải mã PII).
    3. `PayrollRunService.create` & `recalculate` (`PayrollRunService.java:174,203`): gọi `attendance.closedMonthSummaries(companyId, month)` giải tuần tự toàn bộ snapshot JSONB `att_timesheet_version` (5.000 NV × 31 ngày = ~155.000 ô ngày) ngay trên HTTP thread chỉ để đọc `timesheetId` và `versionNumber` rồi vứt bỏ toàn bộ 5.000 dòng, sau đó `PayrollCalculationWorker.claimRun` lại giải tuần tự lần hai.
    4. `PayslipAdjustmentService.updateInline` (`PayslipAdjustmentService.java:146-147`): mỗi lần HR sửa thưởng/khấu trừ cho 1 nhân viên lại gọi `payslips.findByPayRunIdOrderByEmployeeCodeAsc(runId)` tải & giải mã toàn bộ 5.000 `Payslip` (45.000 lần AES-GCM) chỉ để cộng lại 4 số tổng của `PayrollRun`.
- **AC3 (Rà soát bảo mật M2, `SEC-18`, `kit-sec-scan`, `R-01`):**
  - **RLS (`SEC-08`):** Đã kiểm toàn bộ **83 bảng** trong Flyway migration + `pg_class`/`pg_policies`: **78/78** bảng gắn công ty bật `ENABLE ROW LEVEL SECURITY` kèm ≥ 1 policy (trong đó 18 bảng gồm toàn bộ `7/7` bảng `pay_*` bật thêm `FORCE ROW LEVEL SECURITY`, và `hrm_app` không phải chủ bảng nên `ENABLE RLS` có hiệu lực bắt buộc); 5 bảng không bật đều là bảng không gắn công ty hợp lệ (`org_group`, `iam_account`, `iam_known_device`, `iam_one_time_token`, `event_publication`). Chưa có test tự động kiểm tra 100% bảng gắn công ty trên `pg_class`/`pg_policies` để chống hồi quy.
  - **Mã hoá & Header & Chống rò rỉ (`SEC-06`, `SEC-10`, `SEC-11`, `SEC-14`, `BR-03`, `BR-30`):** `pay_employee_salary` (6 cột `bytea`) và `pay_payslip` (9 cột `bytea`) dùng `EncryptedStringConverter` AES-256-GCM; mọi xuất Excel M2 (`PayrollExportService`, `HeadcountExcelWriter`, `AuditLogExcelWriter`) đều đi qua `ExcelExports.safeCellValue`; `PayrollNotificationListener` gửi `PAYSLIP_PUBLISHED` không chứa số tiền; `HtmlSanitizer` dùng trên `asset`/`notification`/`workflow`/`employee` và frontend không dùng `dangerouslySetInnerHTML`; `ReidentificationController` đặt `CacheControl.noStore()` và Spring Security mặc định gửi `Cache-Control: no-cache, no-store, max-age=0, must-revalidate` + `nosniff` + `X-Frame-Options: DENY` (sẽ xác minh bằng test tự động trên các endpoint lương JSON/PDF/XLSX và `/privacy/reidentify`).
  - **3 khe bảo mật M2 phát hiện khi rà soát mã nguồn:**
    1. **`T-11` thiếu `audit_log` cho cấu hình lương:** `FormulaSetService.java` (`saveNewVersion`, `restoreVersion`), `TaxTableService.java` (`create`, `update`, `delete`) và `OvertimeRateService.java` (`update`) không gọi `AuditFacade.record(...)` khi thay đổi công thức/bảng BH-thuế/hệ số OT dù `THREAT-MODEL.md` (`T-11`) yêu cầu có phiên bản + phê duyệt + nhật ký.
    2. **`SEC-18` thiếu kiểm tra tách biệt khoá khi khởi động:** `ReidCipher.java:40-51` kiểm tra định dạng 32 byte base64 cho `APP_REID_KEY` và `APP_REID_PREVIOUS_KEYS`, nhưng chưa chặn lúc khởi động nếu người vận hành cấu hình trùng `APP_REID_KEY == APP_FIELD_ENC_KEY` hoặc trùng `APP_FIELD_HMAC_KEY` (hoặc `APP_FIELD_ENC_KEY == APP_FIELD_HMAC_KEY`).
    3. **`SEC-07` fail-open trong `OnboardingGuard.reachesSubject` (`OnboardingGuard.java:95-100`):** trả `.orElse(true)` nếu `employees.profile(checklist.getEmployeeId())` rỗng (ví dụ nhân viên đã chuyển công ty), cho phép người quản lý phạm vi `UNIT` vượt phạm vi thay vì fail-closed chỉ cho HR toàn công ty.
  - **Đồng bộ tài liệu & chuỗi cung ứng (`SEC-19`, `ADR-0015`, `R-01`, `R-05`):**
    - `compose/compose.prod.yaml:176` đang chạy Redis `--maxmemory 384mb --maxmemory-policy volatile-lru` (`compose.staging.yaml:170` chạy `256mb volatile-lru`), trong khi `THREAT-MODEL.md:93,120` vẫn ghi `256mb allkeys-lru`.
    - `backend/pom.xml:150-160` đã thêm `com.github.librepdf:openpdf:3.0.5` và `openpdf-fonts-extra:3.0.5` (giấy phép kép `MPL-2.0 OR LGPL-3.0-or-later`; chọn `MPL-2.0` + phông Liberation `SIL OFL-1.1` → cần quét lại `kit-sec-scan sbom` và ghi rõ trong `THREAT-MODEL.md` `SEC-19`).
    - `PseudonymizationScheduler.java` bút danh hoá `emp_employee` + `emp_dependent`; `pay_payslip` lưu bản chụp `employee_name` và `bank_account` (mã hoá AES-256-GCM) vì `employee` không phụ thuộc `payroll` theo DAG (`.agent/rules/project/modules.md`) → ghi chú minh bạch trong `PII-REGISTER.md` / `THREAT-MODEL.md`.
    - `THREAT-MODEL.md` cần cập nhật trạng thái `T-04`, `T-06`, `T-11`, `SEC-07`, `SEC-08`, `SEC-10`, `SEC-11`, `SEC-12`, `SEC-14`, `SEC-18`, `SEC-19` cho M2, ghi kết quả quét M2 (`kit-sec-scan dast`, `sbom`, `npm audit`, `kit-secrets-scan --all`, `deploy/check-ports.sh`), chốt quyết định `R-01` (MFA — mốc rà soát *"Trước go-live M2"*) và đóng `R-05`.
- **AC4 (`docs/ba/RTM.md` M1 + M2):**
  - Đối chiếu bằng script giữa `docs/ba/REQUIREMENTS.md` và `docs/ba/RTM.md`: đủ **73/73 FR** (`FR-01`…`FR-73`) và **55/55 US** (`US-01`…`US-55`), trong đó `FR-49`/`US-38` đúng trạng thái `deferred (giai đoạn 2)`.
  - Phát hiện **7 dòng cũ/trống** trong `docs/ba/RTM.md`: `FR-13` (`US-02`/`TASK-017` và `US-08`/`TASK-015`), `FR-14` (`US-02`/`TASK-017`), `FR-15` (`US-09`/`TASK-015`), `FR-29` (`US-22`/`TASK-036`), `FR-30` (`US-22`/`TASK-036`) còn ghi `—` / `planned`; và `FR-34` (`US-24, US-27`/`TASK-063`) còn ghi `review`. Ngoài ra `FR-26`/`27`/`28` (`TASK-034`) chưa gắn link `[docs/qa/TASK-034.md](../qa/TASK-034.md) TC-01…TC-09`, `FR-16` còn ghi chú cũ `quên mật khẩu → TASK-023` (thực tế quên MK hoãn ngoài M1/M2 theo `docs/modules/identity.md`), và **chưa có bảng truy vết `NFR-01`…`NFR-08` (0/8 NFR)**.
  - `docs/plan/ROADMAP.md` và `.agent/memory/STATE.md` vẫn còn trạng thái cũ cho `TASK-045`, `TASK-076`, Wave 2 (`TASK-093`, `TASK-094`) và `TASK-079` → cần đồng bộ khi hoàn tất.

## 2. Clarifications
- [x] Actor & permission — Không mở endpoint hay vai trò mới; kiểm chứng lại phân quyền các module M2 (`PAYROLL:*` + `SENSITIVE:VIEW` toàn công ty, `/my-payslips` chỉ chủ sở hữu khi `CLOSED`, `PRIVACY:VIEW` cấm `SYSTEM_ADMIN`, `ONBOARDING:UPDATE` siết fail-closed cho phạm vi `UNIT`) theo `docs/modules/payroll.md`, `docs/modules/identity.md`, `docs/security/THREAT-MODEL.md`.
- [x] Data & validation — Giữ nguyên schema DB và OpenAPI (không thêm migration Flyway mới, không đổi hợp đồng REST); mở rộng dữ liệu fixture đối chiếu `nfr08-reference-cases.json` (8 → 18 ca) theo chuẩn luật VN đã xác nhận (Q1); kiểm tra tách biệt 3 khoá 32-byte `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY` (cùng `APP_REID_PREVIOUS_KEYS`) lúc khởi động ứng dụng.
- [x] Edge cases — Biên tính lương: 6 ranh giới bậc thuế (`5/10/18/32/52/80tr`), làm tròn 0,5 đồng (`HALF_UP`), vào làm giữa tháng / nửa ngày công, nghỉ không lương ≥ 14 ngày không đóng BH, vượt trần BHXH/BHYT (`46,8tr`) và BHTN (`99,2tr`), `0..5` người phụ thuộc, công `0` có thưởng, chuyển bảng thuế theo ngày hiệu lực, mở lại & tính lại; biên hiệu năng: 5.000 nhân viên + tính lại khi có nhân viên rời kỳ (xoá phiếu thừa bằng bulk JPQL); biên bảo mật: checklist có `employeeId` không thấy trong phạm vi `employees.profile()`, khoá mã hoá bị đặt trùng nhau, sửa thưởng inline giữ tổng `PayrollRun` khớp chính xác.
- [x] Errors — Không đổi mã lỗi API hiện hành; bổ sung lỗi fail-fast `IllegalStateException` lúc khởi động Spring khi phát hiện 2 trong 3 khoá (`APP_REID_KEY`, `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`) trùng byte gốc (không bao giờ in giá trị khoá ra log/thông báo lỗi); `OnboardingGuard` tiếp tục trả `403` (`AccessDeniedException`) khi người dùng phạm vi `UNIT` đụng checklist ngoài phạm vi.
- [x] Numbers — `NFR-08`: sai số `0 VND` (100% khớp từng khoản và thực lĩnh tới 1 VND); `Q4`: 5.000 nhân viên hoàn tất `< 5 phút` (`300.000 ms`) với `0` lỗi trên `jobs:payroll` theo lô `500` NV/transaction và `hibernate.jdbc.batch_size = 50`; `SEC-18`: 3 khoá 32 byte độc lập; `RTM`: 73/73 FR, 55/55 US (54 triển khai + `US-38` deferred), 8/8 NFR; `DAST`: 0 cảnh báo `High`.
- [x] State — Kiểm chứng lại chuyển trạng thái `PayrollRun` (`DRAFT → PENDING_APPROVAL → APPROVED → CLOSED → DRAFT` reopen kèm lý do → `CLOSED`) trong bài kiểm thử đối chiếu xuyên suốt `NFR-08`, đảm bảo số liệu phiếu lương và tổng kỳ khớp trước/sau đóng-mở-tính lại; mọi dòng `RTM.md` trong phạm vi ở trạng thái `done` (`FR-49`/`US-38` giữ `deferred`).
- [x] Integrations — Nội bộ giữa các module theo đúng DAG `.agent/rules/project/modules.md`: `payroll` gọi `AttendanceFacade.closedMonthHeader` (mới, công khai trên `attendance`) + `AttendanceFacade.closedMonthSummaries`, `EmployeeFacade.employedBetween`, `AuditFacade.record`; kiểm thử DAST/SBOM chạy trên Docker cục bộ (`ghcr.io/zaproxy/zaproxy:stable`, `anchore/syft:v1.18.1`, stack `compose.yaml` + `compose/compose.staging.yaml`) và không gọi dịch vụ ngoài hay production.
- [x] Scope — Không xây tính năng mới ngoài M2, không làm `US-38` (kiểm kê tài sản), không triển khai TOTP MFA trong `TASK-079`, không sửa `.github/workflows/ci.yml` (`AGENTS.md §3`), không deploy VPS production thật.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Bộ số liệu đối chiếu lương (`NFR-08`) dùng file thật từ HR hay bộ số liệu tổng hợp chuẩn luật Việt Nam? | Dùng bộ số liệu đối chiếu tổng hợp chuẩn luật Việt Nam hiện hành (BHXH 8% / BHYT 1,5% / BHTN 1%, giảm trừ gia cảnh, thuế TNCN luỹ tiến 7 bậc theo bảng hiệu lực — đã dựng ở `backend/src/test/resources/payroll/nfr08-reference-cases.json` của `TASK-076`, mở rộng thêm các ca biên: nhiều mức phụ cấp/thưởng/khấu trừ, làm thêm giờ ngày thường/nghỉ tuần/ngày lễ, nghỉ không lương/vào làm giữa tháng, vượt trần BHXH/BHYT/BHTN, 0..N người phụ thuộc, chốt/mở lại kỳ lương) để kiểm chứng khớp 100% tới 1 VND; giữ cấu trúc fixture để HR có thể cắm thêm file thật đối chiếu bổ sung. | Tùng Nguyễn, 2026-12-17 |

- CONFIRMED: R-01 (MFA trước go-live M2) & R-05: gia hạn chấp nhận rủi ro R-01 sang giai đoạn sau (mốc rà soát 30/06/2027) và ký đóng R-05 (Phương án A). (Tùng Nguyễn, 2026-12-18)
  - *Chi tiết Phương án A (đã chọn):* Gia hạn chấp nhận rủi ro `R-01` (hoãn TOTP MFA cho Quản trị/HR/Lương sang giai đoạn sau / trước mở rộng SaaS) dựa trên các lớp bù đã kiểm chứng đầy đủ (`SEC-01` khoá 15' sau 5 lần sai, `SEC-02` rate limit Traefik, `SEC-03` Argon2id + NIST + chặn ~10.000 MK lộ, `SEC-18` tách `SYSTEM_ADMIN` khỏi `PRIVACY:VIEW`, `SEC-20` email cảnh báo thiết bị lạ & đổi MK + quản lý/thu hồi phiên) và phạm vi sử dụng nội bộ tập đoàn; đồng thời ghi nhận Tùng Nguyễn ký đóng `R-05` (Stored XSS đã khoá bằng `HtmlSanitizer` + TipTap không dùng `dangerouslySetInnerHTML`).
- CONFIRMED: AC2 (5.000 NV trong `mvn verify`): chạy trực tiếp `PayrollScaleBenchmarkIntegrationTest` đủ 5.000 NV trong `mvn verify` nếu ≤ 45 giây; chỉ tham số hoá `-Dpayroll.scale.employees` nếu vượt 45 giây (vẫn đo và ghi kết quả đủ 5.000 NV làm bằng chứng). (Tùng Nguyễn, 2026-12-18)
- CONFIRMED: AC3 (DAST cục bộ & `openpdf:3.0.5` MPL-2.0): chạy ZAP DAST trên stack staging Docker cục bộ M2 và ghi nhận `openpdf` dùng nhánh MPL-2.0 (0 copyleft mạnh) trong `THREAT-MODEL.md` (`SEC-19`). (Tùng Nguyễn, 2026-12-18)
- CONFIRMED: Phạm vi chỉnh sửa đi kèm `TASK-079`: gộp 4 tối ưu 5.000 NV + 3 bản vá bảo mật M2 (`T-11`, `SEC-18`, `SEC-07`); không đổi schema/OpenAPI; phần bản chụp tên/STK lịch sử trên `pay_payslip` sau 10 năm bút danh hoá chỉ ghi minh bạch trong `PII-REGISTER.md` / `THREAT-MODEL.md`. (Tùng Nguyễn, 2026-12-18)

## Acceptance criteria
- [x] AC1 — Given bộ số liệu lương đối chiếu chuẩn luật Việt Nam mở rộng (18 ca gồm đủ 7 bậc thuế, 6 biên bậc, phụ cấp/thưởng/khấu trừ, OT 150%/200%/300%, nghỉ không lương/vào giữa tháng, vượt trần BHXH/BHYT/BHTN, 0..5 NPT, đổi bảng hiệu lực) When chạy bộ test đối chiếu mức unit (`PayrollCalculationEngine`) và mức tích hợp xuyên suốt (`jobs:payroll` → DB mã hoá → xuất Excel chi lương/tổng hợp → phiếu lương nhân viên & đóng/mở lại kỳ) Then 100% khoản của mọi nhân viên mẫu khớp chính xác tới đơn vị đồng (`NFR-08`)
- [x] AC2 — Given tập dữ liệu 5.000 nhân viên có hồ sơ lương và bảng công tháng đã chốt When lập kỳ lương và chạy job nền `jobs:payroll` trên PostgreSQL 16 + RLS + AES-256-GCM + Redis 7 Then 5.000 phiếu lương hoàn tất với `calcStatus = READY`, `0` lỗi, tổng tiền khớp chính xác 100% và thời gian xử lý đo được dưới 5 phút (`SOLUTION.md §2 Q4`)
- [x] AC3 — Given bản dựng đầy đủ các module M2 (`payroll`, `calendar`, `correspondence`, `onboarding`, `asset`, `advance`, `reporting`, `SEC-18`) When vá 3 điểm bảo mật phát hiện (`T-11` audit cấu hình lương, `SEC-18` chặn trùng `APP_REID_KEY`, `SEC-07` `OnboardingGuard` fail-closed), chạy kiểm thử bảo mật M2 (`M2SecurityAuditIntegrationTest`) và bộ quét `kit-sec-scan dast`, `kit-sec-scan sbom`, `npm audit`, `kit-secrets-scan --all`, `deploy/check-ports.sh` Then không còn cảnh báo High chưa xử lý, 100% bảng gắn công ty (78/78) bật `ENABLE RLS` + policy (`7/7` bảng `pay_*` bật thêm `FORCE RLS`), và `THREAT-MODEL.md` cập nhật đầy đủ `T-04`..`T-19`, `SEC-01`..`SEC-20`, `R-01`, `R-05`
- [x] AC4 — Given phạm vi M1 + M2 trong `docs/ba/REQUIREMENTS.md` (73 FR, 55 US trừ `US-38` deferred, 8 NFR) When rà soát và cập nhật `docs/ba/RTM.md` Then mọi dòng trong phạm vi đều có Task, liên kết Test case `pass` đã kiểm chứng trực tiếp và không còn dòng `planned`/`review`/ô trống (kèm bảng truy vết `NFR-01`…`NFR-08`)

## Out of scope
- Xây dựng tính năng nghiệp vụ mới ngoài phạm vi M2 hoặc `US-38` kiểm kê tài sản (đã hoãn sang giai đoạn 2).
- Triển khai TOTP MFA trong `TASK-079` (nếu người dùng chọn Phương án B cho `R-01`, sẽ lập task riêng).
- Sửa `.github/workflows/ci.yml` hoặc các tệp guardrail (`.agent/hooks/`, `.agent/githooks/`, `.claude/settings.json` — `AGENTS.md §3`).
- Thao tác triển khai thực tế lên VPS production hoặc cấu hình DNS/TLS ngoài máy cục bộ.

## 3. Solution
### Approach
Thực thi theo 4 mũi công việc tương ứng `AC1`–`AC4`, tuân thủ TDD (viết test đỏ trước cho từng bản vá/tối ưu rồi mới chỉnh code, không đổi DB schema hay OpenAPI):

1. **AC1 — Đối chiếu 100% `NFR-08` (unit + full pipeline integration):**
   - Mở rộng `backend/src/test/resources/payroll/nfr08-reference-cases.json` từ 8 lên **18 ca** chuẩn luật Việt Nam (giữ nguyên cấu trúc JSON để HR có thể nối thêm dòng thực tế không cần sửa code): bổ sung 6 biên chính xác bậc thuế (`5tr`, `10tr`, `18tr`, `32tr`, `52tr`, `80tr`), nhân viên vào giữa tháng `10,5/22` kiểm làm tròn `HALF_UP` tới 1 VND, nghỉ không lương ≥ 14 ngày không đóng BH (`insuranceSalary = 0`), `3` và `5` người phụ thuộc, nhân viên tổng hợp (phụ cấp chịu thuế + không chịu thuế + thưởng + khấu trừ khác + OT 150%/200%/300%), nhân viên `paidUnits = 0` nhưng có thưởng, và kiểm thử chuyển đổi bảng BH/thuế/giảm trừ theo `effectiveFrom` (`BR-28`).
   - Mở rộng `PayrollNfr08VerificationTest` để xác minh đầy đủ 18 ca (assert `>= 18` ca) + 1 test chuyển bảng hiệu lực `effectiveFrom` theo `BR-28`.
   - Thêm kiểm thử tích hợp cuối-đến-cuối trong `PayrollNfr08EndToEndIntegrationTest` (kế thừa `AbstractApiIntegrationTest`, dùng chung `PayrollRunTestWorld`): nạp một tập mẫu đại diện từ `nfr08-reference-cases.json` vào công ty thật, chốt bảng công, lập kỳ lương qua `POST /payroll-runs` (`jobs:payroll`), kiểm từng khoản giải mã từ `pay_payslip` trong DB, kiểm khớp tổng trong `PayrollExportService` (file Excel chi lương ngân hàng & bảng lương tổng hợp), kiểm `MyPayslipService` (chi tiết & PDF) và kiểm tính bất biến sau chuỗi `close → reopen → recalculate → submit → approve → close`.

2. **AC2 — Tối ưu đường nóng 5.000 NV & bài đo quy mô thực tế `< 5 phút`:**
   - **Tối ưu 1 (`AttendanceFacade` + `PayrollRunService`):** Thêm record công khai `ClosedMonthHeader(UUID timesheetId, int versionNumber, Instant closedAt)` và phương thức `Optional<ClosedMonthHeader> closedMonthHeader(UUID companyId, YearMonth month)` vào `AttendanceFacade` / `AttendanceFacadeImpl` / `TimesheetSummaryReader` (chỉ đọc 1 dòng `att_timesheet`, không giải tuần tự JSONB `att_timesheet_version.snapshot`). Đổi `PayrollRunService.requireClosedTimesheet` dùng `closedMonthHeader` để `POST /payroll-runs` và `POST /recalculate` trả `202 Accepted` tức thì.
   - **Tối ưu 2 (`EmployeeRepository` + `EmployeeLookupService`):** Thêm JPQL constructor projection `EmployeeSpanRow` trong `EmployeeRepository.findEmployedBetween` (tương tự `findHeadcountRows` / `findDashboardRows` ở dòng `139-154`) để bỏ tải & giải mã 4 cột AES-256-GCM × 5.000 NV = 20.000 phép giải mã thừa khi tạo `EmploymentSpan`.
   - **Tối ưu 3 (`PayrollCalculationWorker` + `PayslipRepository`):** Trong `PayrollCalculationWorker.runForTarget`, tích luỹ trực tiếp `RunTotals` (`gross`, `insurance`, `pit`, `net`) qua từng lô `processBatch` (500 NV/lô). Thay derived delete `deleteByPayRunIdAndEmployeeIdNotIn` / `deleteByPayRunId` bằng bulk JPQL `@Modifying` (`deleteAllByPayRunId`, `deleteStaleByPayRunId`), thêm `countByPayRunId` để bỏ qua bước xoá khi không có phiếu thừa, và ở `finalizeRun` ghi thẳng tổng tích luỹ thay vì gọi `findByPayRunIdOrderByEmployeeCodeAsc` (loại bỏ tải 5.000 entity + 45.000 phép giải mã AES-GCM thừa).
   - **Tối ưu 4 (`PayslipAdjustmentService` + `PayrollRun`):** Trong `updateInline`, lưu 4 giá trị cũ của `slip` trước khi gọi `slip.applyCalculation(...)`, sau đó cập nhật `PayrollRun` theo chênh lệch O(1) (`run.adjustTotals(dGross, dInsurance, dPit, dNet)`) thay vì tải lại toàn bộ 5.000 `Payslip`.
   - **Bài đo tích hợp quy mô 5.000 NV (`PayrollScaleBenchmarkIntegrationTest`):** Dùng Testcontainers PostgreSQL 16 + Redis 7 thật (không mock `PayrollCalculationWorker`, `FieldCipher`, `SpringRedisStreamQueue`), seed nhanh bằng JDBC batch 5.000 `emp_employee` + 5.000 `pay_employee_salary` (mã hoá thật qua `FieldCipher`) + 1 `att_timesheet` (`CLOSED`) & `att_timesheet_version` snapshot đủ 5.000 dòng, kích hoạt qua `POST /api/v1/companies/{id}/payroll-runs`, chờ `calcStatus == READY` trên `jobs:payroll`, đo đồng hồ wall-clock thực tế từng chặng, khẳng định: `totalEmployees == 5000`, `processedEmployees == 5000`, `calcError == null`, tổng `totalGross`/`totalInsurance`/`totalPit`/`totalNet` khớp chính xác 100% tổng tính toán lý thuyết của 5.000 NV, và thời gian tổng `< 300.000 ms` (< 5 phút); đồng thời chạy thử thêm 1 lần `PATCH` sửa thưởng inline trên kỳ 5.000 NV để chứng minh O(1) delta khớp tuyệt đối.

3. **AC3 — Vá 3 điểm bảo mật M2, kiểm thử bảo mật tự động & quét `kit-sec-scan`:**
   - **Vá `T-11` (audit cấu hình lương):** Tiêm `AuditFacade` vào `FormulaSetService`, `TaxTableService`, `OvertimeRateService`; ghi `AuditEntry` (`CREATE`/`UPDATE`/`DELETE`) kèm tên trường metadata (`versionNumber`, `sourceVersionNumber`, `tableType`, `effectiveFrom`, `weekdayRate`, `weeklyOffRate`, `holidayRate` — tuyệt đối không ghi dữ liệu cá nhân/số tiền lương cá nhân) vào `audit_log`; cập nhật `FormulaSetServiceTest` và bổ sung assertion trong `PayrollIntegrationTest` / `M2SecurityAuditIntegrationTest`.
   - **Vá `SEC-18` (tách biệt khoá `APP_REID_KEY`):** Thêm `@Component CryptoKeySeparationValidator` trong `vn.hrmpig.shared.crypto` kiểm tra tại thời điểm khởi động (dùng `MessageDigest.isEqual` trên mảng 32 byte đã giải mã) rằng `APP_REID_KEY` (và từng khoá trong `APP_REID_PREVIOUS_KEYS`) khác `APP_FIELD_ENC_KEY` và khác `APP_FIELD_HMAC_KEY`, đồng thời `APP_FIELD_ENC_KEY != APP_FIELD_HMAC_KEY`; nếu trùng ném `IllegalStateException` nêu tên biến môi trường (không in giá trị khoá). Viết `CryptoKeySeparationValidatorTest`.
   - **Vá `SEC-07` (`OnboardingGuard` fail-closed):** Đổi `OnboardingGuard.reachesSubject` từ `.orElse(true)` thành `.orElseGet(() -> caller.reaches(checklist.getCompanyId(), null, null))` (khi hồ sơ không đọc được trong phạm vi công ty, chỉ HR toàn công ty mới có quyền quản lý checklist, chặn người quản lý phạm vi `UNIT`). Viết `OnboardingGuardTest`.
   - **Kiểm thử bảo mật tổng hợp M2 (`M2SecurityAuditIntegrationTest`):**
     - Truy vấn `pg_class` / `pg_policies` khẳng định 100% bảng gắn công ty (78/78 bảng ngoài 5 bảng toàn cục `org_group`, `iam_account`, `iam_known_device`, `iam_one_time_token`, `event_publication`) đều bật `relrowsecurity = true` kèm ≥ 1 policy (và 7/7 bảng `pay_*` bật thêm `relforcerowsecurity = true`).
     - Kiểm header `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` trên các endpoint nhạy cảm M2: `/api/v1/companies/{id}/employees/{id}/salaries`, `/api/v1/companies/{id}/payroll-runs/{id}/payslips`, `/api/v1/companies/{id}/payroll-runs/{id}/export`, `/api/v1/companies/{id}/payroll-runs/{id}/bank-export`, `/api/v1/my-payslips`, `/api/v1/my-payslips/{id}/pdf`, `/api/v1/privacy/reidentify`.
     - Kiểm ghi nhận `audit_log` cho thao tác lưu/khôi phục công thức lương, tạo/sửa/xoá bảng BH-thuế, cập nhật hệ số OT (`T-11`).
     - Kiểm chống Excel formula injection (`=`, `+`, `-`, `@`) trên xuất chi lương ngân hàng & bảng tổng hợp (`PayrollExportService`).
   - **Quét bảo mật động/tĩnh/chuỗi cung ứng M2:**
     - Dựng stack staging Traefik HTTPS cục bộ cô lập (`compose.yaml` + `compose/compose.staging.yaml`, `APP_DOMAIN=host.docker.internal`, `APP_COOKIE_SECURE=true`, build từ nhánh `TASK-079` có đủ M2) → chạy `.agent/scripts/kit-sec-scan dast https://localhost:18443/`.
     - Chạy `.agent/scripts/kit-sec-scan sbom`, `(cd frontend && npm audit --audit-level=high --omit=dev)`, `.agent/scripts/kit-secrets-scan --all`, `bash deploy/check-ports.sh`.
   - **Cập nhật `docs/security/THREAT-MODEL.md` & `docs/security/PII-REGISTER.md`:**
     - Cập nhật trạng thái M2 cho `T-04`, `T-06`, `T-11`, `T-13`, `T-15`, `T-17` và `SEC-06`–`SEC-19` (đính chính cấu hình Redis `384mb volatile-lru` prod / `256mb volatile-lru` staging, ghi rõ giấy phép `MPL-2.0` cho `openpdf:3.0.5` + `SIL OFL-1.1` cho Liberation fonts, ghi kết quả thực đo M2 DAST/SBOM/secrets/ports/5.000 NV).
     - Cập nhật quyết định `R-01` (và đóng `R-05`) đúng theo lựa chọn người dùng xác nhận từ `ASSUMPTION`.
     - Ghi rõ lưu ý về `pay_payslip` snapshot sau 10 năm bút danh hoá trong `docs/security/PII-REGISTER.md`.

4. **AC4 — Hoàn thiện `docs/ba/RTM.md` & đồng bộ tài liệu sống M2:**
   - Cập nhật 7 dòng cũ (`FR-13`×2, `FR-14`, `FR-15`, `FR-29`, `FR-30`, `FR-34`), chuẩn hoá link `TASK-034` (`FR-26`–`28`), đính chính ghi chú `FR-16` (quên MK hoãn ngoài M1/M2), liên kết chéo `docs/qa/TASK-079.md` cho `FR-42`–`FR-46`, và bổ sung bảng truy vết `NFR-01`…`NFR-08` vào cuối `docs/ba/RTM.md`.
   - Cập nhật `docs/modules/payroll.md` (ghi nhận 4 tối ưu 5.000 NV, `audit_log` `T-11`, số đo thực tế `NFR-08` & 5.000 NV), `docs/plan/ROADMAP.md` (chốt trạng thái `done` cho `TASK-045`, `TASK-076`, Wave 2 `TASK-093`/`094`, `TASK-079`), và `.agent/memory/STATE.md`.

### Alternatives considered
1. **Đo 5.000 NV bằng unit benchmark giả lập (mock DB/Redis) thay vì Testcontainers thực tế:**
   - *Lý do loại:* Không đo được chi phí thực của PostgreSQL RLS, `EncryptedStringConverter` (AES-256-GCM trên 9 cột `bytea` × 5.000 dòng = 45.000 phép mã hoá), Hibernate JDBC batching, giải tuần tự JSONB `att_timesheet_version`, và vòng đọc/ack Redis Streams `jobs:payroll`. Chỉ kiểm thử tích hợp trên PostgreSQL 16 + Redis 7 thật mới chứng minh đáng tin cậy `Q4 < 5 phút`.
2. **Dùng JDBC batch thuần bỏ JPA cho `PayrollCalculationWorker`:**
   - *Lý do loại:* Phải lặp lại logic mã hoá `FieldCipher`, auditing (`created_at`/`updated_at`/`version`), và ràng buộc JPA entity của `Payslip`, tăng rủi ro sai lệch bảo mật hoặc lặp code (vi phạm `kit-run dup < 3%`). Trong khi `BaseEntity` đã dùng UUIDv7 phía Java và `application.yml` đã bật `hibernate.jdbc.batch_size: 50`, chỉ cần loại bỏ 4 truy vấn/giải mã thừa (`finalizeRun`, `findEmployedBetween`, `create/recalculate`, `updateInline`) là đã giảm mạnh thời gian và giữ nguyên 100% lớp bảo vệ JPA + RLS + `FieldCipher`.
3. **Phát sự kiện `EmployeePseudonymized` để xoá tên/STK trên `pay_payslip` lịch sử ngay trong `TASK-079`:**
   - *Lý do loại:* Đây là thay đổi hành vi miền mới (cần thiết kế bảng lưu vết/đối chiếu báo cáo kế toán thuế 10 năm theo Luật Kế toán 88/2015/QH13 và quyết định từ pháp chế/DPO); ngoài phạm vi rà soát/kiểm chứng của `TASK-079`. Ghi minh bạch vào `PII-REGISTER.md` để DPO quyết định là an toàn và đúng phạm vi.
4. **Tính tổng kỳ lương trực tiếp bằng `SUM(...)` SQL trên `pay_payslip`:**
   - *Lý do loại:* Toàn bộ cột tiền trên `pay_payslip` (`gross_amount`, `insurance_amount`, `pit_amount`, `net_amount`) đều mã hoá AES-256-GCM dạng `bytea` (`ADR-0013`) nên PostgreSQL không thể `SUM()` trong DB. Tích luỹ tổng theo lô trong `PayrollCalculationWorker` và cập nhật delta O(1) ở `PayslipAdjustmentService.updateInline` là cách duy nhất tránh giải mã lại 45.000 ô mà vẫn giữ mã hoá tại chỗ.

### Touches
- **Kiểm thử & fixture mới/mở rộng:**
  - `backend/src/test/resources/payroll/nfr08-reference-cases.json` (mở rộng 8 → 18 ca chuẩn luật VN)
  - `backend/src/test/java/vn/hrmpig/payroll/internal/service/PayrollNfr08VerificationTest.java` (mở rộng 18 ca + test chuyển bảng hiệu lực `BR-28`)
  - `backend/src/test/java/vn/hrmpig/payroll/PayrollNfr08EndToEndIntegrationTest.java` *(mới — đối chiếu `NFR-08` xuyên suốt worker → DB → Excel → PDF → reopen/recalculate)*
  - `backend/src/test/java/vn/hrmpig/payroll/PayrollScaleBenchmarkIntegrationTest.java` *(mới — benchmark 5.000 NV qua `jobs:payroll` trên Postgres + Redis thật)*
  - `backend/src/test/java/vn/hrmpig/shared/crypto/CryptoKeySeparationValidatorTest.java` *(mới — `SEC-18`)*
  - `backend/src/test/java/vn/hrmpig/onboarding/internal/service/OnboardingGuardTest.java` *(mới — `SEC-07` fail-closed)*
  - `backend/src/test/java/vn/hrmpig/payroll/M2SecurityAuditIntegrationTest.java` *(mới — kiểm `pg_class`/`pg_policies` RLS 78/78 + `pay_*` FORCE RLS, header `no-store` trên tuyến lương, audit `T-11`, chống Excel formula injection)*
  - `backend/src/test/java/vn/hrmpig/payroll/internal/service/FormulaSetServiceTest.java` (cập nhật constructor nhận `AuditFacade`)
- **Backend tối ưu hiệu năng (`AC2`) & vá bảo mật (`AC3`) — không đổi DB schema, không đổi OpenAPI:**
  - `backend/src/main/java/vn/hrmpig/attendance/ClosedMonthHeader.java` *(mới, public DTO cùng gói `ClosedMonthTimesheet`)*
  - `backend/src/main/java/vn/hrmpig/attendance/AttendanceFacade.java`, `AttendanceFacadeImpl.java`, `TimesheetSummaryReader.java` (thêm `closedMonthHeader`; caller duy nhất là `payroll`)
  - `backend/src/main/java/vn/hrmpig/employee/internal/repository/EmployeeRepository.java`, `EmployeeLookupService.java` (projection nhẹ `EmployeeSpanRow` cho `findEmployedBetween`; caller là `attendance`, `payroll`)
  - `backend/src/main/java/vn/hrmpig/payroll/internal/entity/PayrollRun.java` (thêm `adjustTotals` delta O(1))
  - `backend/src/main/java/vn/hrmpig/payroll/internal/repository/PayslipRepository.java` (thêm `countByPayRunId`, bulk `@Modifying` `deleteStaleByPayRunId` / `deleteAllByPayRunId`)
  - `backend/src/main/java/vn/hrmpig/payroll/internal/service/PayrollCalculationWorker.java`, `PayrollRunService.java`, `PayslipAdjustmentService.java`
  - `backend/src/main/java/vn/hrmpig/payroll/internal/service/FormulaSetService.java`, `TaxTableService.java`, `OvertimeRateService.java` (ghi `audit_log` `T-11`)
  - `backend/src/main/java/vn/hrmpig/shared/crypto/CryptoKeySeparationValidator.java` *(mới — `SEC-18` fail-fast khi trùng khoá)*
  - `backend/src/main/java/vn/hrmpig/onboarding/internal/service/OnboardingGuard.java` (`reachesSubject` fail-closed `SEC-07`)
- **Tài liệu sống & QA (`AC3`, `AC4`):**
  - `docs/qa/TASK-079.md`
  - `docs/security/THREAT-MODEL.md`, `docs/security/PII-REGISTER.md`
  - `docs/ba/RTM.md`
  - `docs/modules/payroll.md`, `docs/plan/ROADMAP.md`, `.agent/memory/STATE.md`

### Risks
- **Rủi ro 1 — Sai lệch tổng `PayrollRun` khi tối ưu tích luỹ lô hoặc delta O(1):** Nếu có nhân viên bị loại ra khỏi kỳ lúc `recalculate` hoặc có thao tác đồng thời, tổng tích luỹ có thể lệch với tổng phiếu lương thực tế trong DB. *Phát hiện & phòng ngừa:* `runForTarget` khoá `PayrollRun` `FOR UPDATE` theo từng lô và kiểm `calcGeneration`, chỉ cộng đúng các nhân viên trong `claim.spans()` được ghi, xoá mọi `employee_id` ngoài `claim.spans()` trước `finishCalculation`; `updateInline` khoá `PayrollRun` `FOR UPDATE` và dùng `@Version` trên `Payslip`; kiểm chứng trong cả `PayrollRunIntegrationTest`, `PayrollNfr08EndToEndIntegrationTest` và `PayrollScaleBenchmarkIntegrationTest` (so sánh tổng `PayrollRun` với tổng giải mã từng `Payslip`).
- **Rủi ro 2 — `CryptoKeySeparationValidator` làm lỗi khởi động môi trường dev/test cũ nếu dùng chung khoá:** *Phát hiện & phòng ngừa:* Đã kiểm tra trực tiếp `compose/compose.dev.yaml` (3 khoá dev khác nhau: `field-encryption-key-01`, `field-hmac-key-01`, `reid-encryption-key-001`), `IntegrationTestSupport.java` (`randomKey()` × 3 độc lập), `deploy/test-prod-stack.sh` (`ENC_KEY`/`HMAC_KEY`/`REID_KEY` độc lập). Nếu môi trường local của người dùng đặt trùng khoá thì fail-fast là hành vi bảo mật mong muốn theo `SEC-18`.
- **Rủi ro 3 — Thời gian hoặc bộ nhớ khi chạy bài đo 5.000 NV trong `mvn verify` / CI:** *Phát hiện & phòng ngừa:* Seed dữ liệu bằng JDBC batch (không gọi 5.000 lượt HTTP `POST /employees`), chạy trên JVM heap mặc định của Maven, đo thời gian thực chạy từng bước để chắc chắn không làm chậm CI quá mức hoặc gây OOM; lưu ý chọn dải `AtomicLong SEQ` không trùng (`996_000_000_000L` / `997_000_000_000L`) và `employeeCodePrefix` riêng theo `LESSONS.md`.
- **Rủi ro 4 — Trùng lặp code test vượt trần `kit-run dup` (3,00%):** *Phát hiện & phòng ngừa:* Tái sử dụng `PayrollRunTestWorld` và `AbstractApiIntegrationTest` (không sao chép boilerplate HTTP/setup), luôn chạy `.agent/scripts/kit-run dup` trước `kit-task finish`.
- **Rủi ro 5 — Hoàn tác (rollback):** Không có migration Flyway nên hoàn tác hoàn toàn qua `kit-task rollback` hoặc `git revert` PR mà không ảnh hưởng dữ liệu DB.

### Slices
1. **Slice 1 — Kế hoạch & test plan (`cp-1`, bước hiện tại):** Hoàn thiện `§1–§4` và `docs/qa/TASK-079.md`, chạy `kit-run trace`, `kit-task plan-check`, checkpoint `cp-1` và dừng chờ người dùng duyệt `plan-ok` + xác nhận 4 `ASSUMPTION`.
2. **Slice 2 — Viết test đỏ trước (`AC1`, `AC2`, `AC3`):** Mở rộng `nfr08-reference-cases.json` (18 ca) + `PayrollNfr08VerificationTest` + `PayrollNfr08EndToEndIntegrationTest`, thêm `CryptoKeySeparationValidatorTest`, `OnboardingGuardTest`, `M2SecurityAuditIntegrationTest` (kiểm thất bại đúng lý do ở `T-11`, `SEC-18`, `SEC-07`), checkpoint `cp-2`.
3. **Slice 3 — Thực hiện 3 bản vá bảo mật M2 (`AC3`):** Thêm `audit_log` cho `FormulaSetService`/`TaxTableService`/`OvertimeRateService`, thêm `CryptoKeySeparationValidator`, sửa `OnboardingGuard.reachesSubject` fail-closed; chạy `kit-run check` xanh, checkpoint `cp-3`.
4. **Slice 4 — Thực hiện 4 tối ưu đường nóng 5.000 NV & bài đo thực tế (`AC2`):** Triển khai `ClosedMonthHeader`, `EmployeeSpanRow`, tích luỹ `RunTotals` + bulk delete trong `PayrollCalculationWorker`, delta O(1) trong `PayslipAdjustmentService`, viết & chạy `PayrollScaleBenchmarkIntegrationTest` (đo thời gian thực 5.000 NV < 5 phút, 0 lỗi); chạy `kit-run check` xanh, checkpoint `cp-4`.
5. **Slice 5 — Quét bảo mật M2 (`kit-sec-scan`) & cập nhật tài liệu sống (`AC3`, `AC4`):** Chạy `kit-sec-scan dast` trên stack staging cục bộ đủ M2, `kit-sec-scan sbom`, `npm audit`, `kit-secrets-scan --all`, `deploy/check-ports.sh`; cập nhật `docs/security/THREAT-MODEL.md`, `docs/security/PII-REGISTER.md`, `docs/ba/RTM.md`, `docs/modules/payroll.md`, `docs/plan/ROADMAP.md`, `.agent/memory/STATE.md`, `docs/qa/TASK-079.md`; chạy `kit-run testcov`, `kit-run dup`, `kit-run docs`, `kit-run trace`, code review (`kit-review`), `kit-task verify` và `kit-task finish`.

## 4. Test plan
Chi tiết toàn bộ 12 ca kiểm thử (phủ đầy đủ `AC1`–`AC4` và Bộ 6 Ca Kiểm Thử Core 6) nằm tại [docs/qa/TASK-079.md](../../docs/qa/TASK-079.md):
- `AC1` (`NFR-08`): `TC-01` (18 ca đối chiếu chuẩn luật VN tới 1 VND ở mức unit + chuyển bảng theo `effectiveFrom`), `TC-02` (đối chiếu xuyên suốt end-to-end qua `jobs:payroll` → DB mã hoá → Excel chi lương/tổng hợp → PDF & đóng/mở lại kỳ).
- `AC2` (5.000 NV < 5 phút): `TC-03` (benchmark tích hợp thực tế 5.000 NV qua `jobs:payroll` + Redis 7 + PostgreSQL 16 + RLS + AES-256-GCM), `TC-04` (sửa thưởng inline delta O(1) & tính lại xoá phiếu thừa khi nhân viên rời kỳ).
- `AC3` (bảo mật M2): `TC-05` (`T-11` audit cấu hình công thức/thuế/OT), `TC-06` (`SEC-18` fail-fast khi trùng khoá `APP_REID_KEY`/`APP_FIELD_*`), `TC-07` (`SEC-07` `OnboardingGuard` fail-closed), `TC-08` (tự động kiểm `pg_class`/`pg_policies` 78/78 bảng gắn công ty bật `ENABLE RLS` + policy và 7/7 bảng `pay_*` bật `FORCE RLS` + header `no-store`/`nosniff`/`DENY` trên các tuyến lương & thoát công thức Excel), `TC-09` (quét động OWASP ZAP `kit-sec-scan dast` trên stack staging cục bộ M2: 0 High), `TC-10` (quét chuỗi cung ứng `kit-sec-scan sbom` kiểm giấy phép `openpdf:3.0.5` MPL-2.0, `npm audit`, `kit-secrets-scan --all`, `deploy/check-ports.sh`), `TC-11` (rà soát & cập nhật `THREAT-MODEL.md`, `PII-REGISTER.md`, quyết định `R-01` & đóng `R-05`).
- `AC4` (`RTM.md`): `TC-12` (kiểm chứng tự động 73/73 FR, 55/55 US trừ `US-38` deferred, 8/8 NFR, 0 dòng `planned`/`review`/ô trống, `kit-run trace` & `kit-run docs` xanh).

## 5. Implementation steps
1. (Sau `plan-ok`) Viết bộ test đỏ cho `AC1` (`nfr08-reference-cases.json` 18 ca, `PayrollNfr08VerificationTest`, `PayrollNfr08EndToEndIntegrationTest`) và `AC3` (`CryptoKeySeparationValidatorTest`, `OnboardingGuardTest`, `M2SecurityAuditIntegrationTest`) → checkpoint.
2. Triển khai 3 bản vá bảo mật M2 (`T-11` audit, `SEC-18` `CryptoKeySeparationValidator`, `SEC-07` `OnboardingGuard`) → `kit-run check` xanh → checkpoint.
3. Triển khai 4 tối ưu đường nóng 5.000 NV (`ClosedMonthHeader`, `EmployeeSpanRow`, tích luỹ `RunTotals` + bulk delete, delta O(1) `updateInline`) + viết & chạy `PayrollScaleBenchmarkIntegrationTest` (5.000 NV < 5 phút, 0 lỗi) → `kit-run check` xanh → checkpoint.
4. Chạy bộ quét bảo mật M2 (`kit-sec-scan dast` trên stack staging cục bộ M2, `kit-sec-scan sbom`, `npm audit`, `kit-secrets-scan --all`, `deploy/check-ports.sh`) và cập nhật `THREAT-MODEL.md`, `PII-REGISTER.md`, `RTM.md`, `payroll.md`, `ROADMAP.md`, `STATE.md`, `docs/qa/TASK-079.md` → checkpoint.
5. Chạy đầy đủ `kit-run testcov`, `kit-run dup`, `kit-run docs`, `kit-run trace`, `kit-review`, `kit-task verify` và `kit-task finish`.

## 7. Result
- **AC1 (`NFR-08` — 100% độ chính xác tới 1 VND):** Mở rộng `nfr08-reference-cases.json` từ 8 → **18 ca** chuẩn luật Việt Nam (đủ 7 bậc TNCN, 6 biên bậc 5/10/18/32/52/80tr, `10,5/22` `HALF_UP`, nghỉ không lương ≥ 14 ngày không đóng BH, vượt trần BHXH/BHYT `46,8tr` & BHTN `99,2tr`, `0..5` NPT, OT 150/200/300%, phụ cấp/thưởng/khấu trừ khác, `paidUnits = 0` có thưởng) + test chuyển bảng hiệu lực `BR-28` (`PayrollNfr08VerificationTest`) + kiểm thử xuyên suốt `PayrollNfr08EndToEndIntegrationTest` (`jobs:payroll` → DB AES-256-GCM → Excel tổng hợp & chi lương → phiếu lương nhân viên & `%PDF-` → `reopen` → `recalculate` → `close`): **100% khớp tới 1 VND (sai số 0 VND)**.
- **AC2 (Hiệu năng kỳ lương 5.000 NV < 5 phút, `SOLUTION.md §2 Q4`):** Triển khai đủ 4 tối ưu đường nóng (`AttendanceFacade.closedMonthHeader` / `ClosedMonthHeader`, `EmployeeSpanRow` projection không giải mã 20.000 cột PII, tích luỹ `RunTotals` theo lô 500 NV + bulk JPQL `deleteAllByPayRunId` / `deleteStaleByPayRunId` / `countByPayRunId` bỏ giải mã lại 45.000 ô AES-GCM ở `finalizeRun`, và delta O(1) `PayrollRun.adjustTotals` ở `PayslipAdjustmentService.updateInline`). Thực đo `PayrollScaleBenchmarkIntegrationTest` (chạy trực tiếp 5.000 NV trong `mvn verify`, Testcontainers PostgreSQL 16 + RLS + AES-256-GCM + Redis 7 + snapshot bảng công 5.000 × 30 ngày):
  - `POST /payroll-runs` (`202 Accepted`): **`57 ms`** (warm JVM; `153 ms` cold).
  - Toàn chu kỳ tính 5.000 NV (`calcStatus = READY`, `totalEmployees = 5000`, `processedEmployees = 5000`, `calcError = null`, trước điều chỉnh `totalNet = 132.076.750.000 VND` khớp 100% lý thuyết): **`2.191 ms` (`2,19 s`)** (warm JVM; `2.966 ms` cold) — nhanh gấp **101×–137×** ngưỡng 5 phút (`300.000 ms`).
  - Điều chỉnh inline `PATCH` (`+1.000.000` thưởng → `totalNet = 132.077.700.000 VND`, `+950.000 VND` khớp 1 VND): **`696–748 ms`**; kiểm thêm `recalculate` xoá phiếu thừa (`3 → 2` phiếu) khớp tổng tuyệt đối.
- **AC3 (Bảo mật M2, `SEC-18`, `kit-sec-scan`, `R-01`, `R-05`):**
  - Vá 3 khe bảo mật M2 kèm test: `T-11` audit trên `FormulaSetService`/`TaxTableService`/`OvertimeRateService` (`M2SecurityAuditIntegrationTest`, `FormulaSetServiceTest`), `SEC-18` `CryptoKeySeparationValidator` fail-fast dùng `MessageDigest.isEqual` + xác thực nghiêm phiên bản `1..127` tránh rò khoá (`CryptoKeySeparationValidatorTest`), `SEC-07` `OnboardingGuard.reachesSubject` fail-closed cho `UNIT`/`SELF` (`OnboardingGuardTest`).
  - `M2SecurityAuditIntegrationTest`: `78/78` bảng gắn công ty bật `ENABLE RLS` + ≥ 1 policy (`7/7` `pay_*` bật thêm `FORCE RLS`), header `no-store`/`nosniff`/`DENY` trên các tuyến nhạy cảm M2, thoát công thức Excel `=`, `+` trên `export`/`bank-export`.
  - Quét bảo mật thực tế M2: OWASP ZAP DAST trên stack staging Traefik HTTPS cục bộ dựng từ mã M2 = **`0 High`** (`FAIL-NEW: 0`, `1 Medium` CSP `style-src 'unsafe-inline'` AntD, `4 Low`, `5 Info`, `61 PASS`, đã dọn sạch 0 container dư); `deploy/check-ports.sh` = `SEC-16 ports OK`; `kit-secrets-scan --all` = `0 leaks` (`18,17 MB`); `npm audit --audit-level=high --omit=dev` = `0 vulnerabilities`; `kit-sec-scan sbom` (`185` thành phần) + Maven CycloneDX (`206` thành phần, `0` copyleft mạnh; `openpdf@3.0.5` & `openpdf-fonts-extra@3.0.5` dùng nhánh `MPL-2.0`, Liberation `SIL OFL-1.1`).
  - Cập nhật `THREAT-MODEL.md` (`T-01`..`T-21`, `SEC-01`..`SEC-20`, Redis `384mb/256mb volatile-lru`, gia hạn `R-01` đến `30/06/2027` & ký đóng `R-05` bởi Tùng Nguyễn ngày 2026-12-18) và `PII-REGISTER.md` (minh bạch bản chụp `pay_payslip` 10 năm).
- **AC4 (`RTM.md` & tài liệu sống M2):** Cập nhật sạch 7 dòng cũ (`FR-13`×2, `FR-14`, `FR-15`, `FR-29`, `FR-30`, `FR-34`), chuẩn hoá `FR-26`–`28` (`TASK-034`), đính chính `FR-16`, liên kết `TASK-079` cho `FR-42`–`46`, bổ sung bảng `NFR-01`…`NFR-08` (73/73 FR, 55/55 US với `US-38` `deferred`, 8/8 NFR `done`, 0 ô trống/cũ). Đồng bộ `docs/modules/payroll.md`, `docs/modules/attendance.md`, `docs/plan/ROADMAP.md`, `.agent/memory/STATE.md` (28 dòng), `docs/qa/TASK-079.md` (12/12 TC `pass`).
- **Kiểm chứng tổng thể:** `kit-run testcov` xanh 100% (BE `340` unit + `425` IT = `765` tests, JaCoCo Line `91,20%` / Instruction `90,63%` / Branch `71,68%`; FE `76` files / `454` tests, `c8` 100%); `kit-run dup` ≤ 3,00%; `kit-run docs` (`104/104` sơ đồ OK); `kit-run trace` (`0` lỗi); `kit-run ops` (`8/8` kiểm tra OK); review độc lập tìm 2 MAJOR (`CryptoKeySeparationValidator` rò khoá nếu nhập ngược `key:1`, tên lớp/đường dẫn sai trong `THREAT-MODEL.md`/`PII-REGISTER.md`), 3 MINOR, 3 NIT — đã sửa sạch 100% và ghi bài học vào `LESSONS.md`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/payroll.md`, `docs/modules/attendance.md` |
| Data model (migrations → data-model doc) | n/a — không thay đổi schema DB hay thêm migration Flyway mới |
| API contract | n/a — không thay đổi đường dẫn, schema request/response hay mã lỗi trong `docs/api/openapi.yaml` |
| Security / personal data | `docs/security/THREAT-MODEL.md`, `docs/security/PII-REGISTER.md` |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm hay đổi thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | n/a — chỉ thêm `ClosedMonthHeader` / `AttendanceFacade.closedMonthHeader` theo đúng biên giới DAG hiện hành (`ModularityTest` & `ArchitectureTest` xanh) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md`, `docs/qa/TASK-079.md`, `docs/plan/ROADMAP.md`, `.agent/memory/STATE.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` (ghi 2 bài học từ 2 MAJOR phát hiện khi review & chạy Failsafe) |
| ADR | n/a — không phát sinh quyết định kiến trúc mới (tuân thủ `ADR-0003`, `ADR-0005`, `ADR-0007`, `ADR-0013`, `ADR-0014`, `ADR-0015`) |

## Risks / rollback notes
- **Hoàn tác (rollback):** Không có migration Flyway hay đổi hợp đồng API nên có thể revert nguyên PR bằng `git revert` (hoặc `kit-task rollback`) mà không ảnh hưởng dữ liệu DB.
- **Lưu ý vận hành khi bật `CryptoKeySeparationValidator`:** Mọi môi trường staging/prod bắt buộc cấu hình 3 khoá 32-byte base64 hoàn toàn độc lập cho `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY` (và `APP_REID_PREVIOUS_KEYS` đúng định dạng `<1..127>:<base64>`); nếu cấu hình trùng hoặc sai định dạng, backend chủ động fail-fast lúc khởi động mà không in giá trị khoá.
- **Đầu việc thủ công con người trước go-live VPS:** Pháp chế/DPO xác nhận `R-02`, `R-03` và bản chụp lịch sử `pay_payslip` sau 10 năm; bật snapshot VPS + sao lưu offline 3 khoá + diễn tập khôi phục (`R-06`); chạy lại `kit-sec-scan dast` trên VPS thật và theo dõi `TASK-063` TC-10 (`199 MB`); rà soát lại `R-01` (MFA) trước `30/06/2027`.

## Progress log
- 2026-12-18 20:23 — finished, PR to develop
- 2026-12-18 20:12 — checkpoint cp-9: docs(TASK-079): format manual test statuses in docs/qa/TASK-079.md
- 2026-12-18 20:11 — checkpoint cp-8: docs(TASK-079): record code and security review stamp
- 2026-12-18 20:11 — Review: BLOCKER 0 · MAJOR 2 fixed (CryptoKeySeparationValidator version check no-leak; verified THREAT-MODEL & PII-REGISTER refs) · MINOR 3 fixed · NIT 3 fixed [code af2cbf557c9e]
- 2026-12-18 20:11 — checkpoint cp-7: fix(TASK-079): address review findings, fill Result, Docs impact, LESSONS, daily
- 2026-12-18 19:58 — checkpoint cp-6: docs(TASK-079): update THREAT-MODEL, PII-REGISTER, RTM, modules, ROADMAP, STATE, QA
- 2026-12-18 19:42 — checkpoint cp-5: perf(TASK-079): optimize 5000-employee payroll hot path and add scale benchmark
- 2026-12-18 19:34 — checkpoint cp-4: sec(TASK-079): fix T-11 payroll audit, SEC-18 key separation, SEC-07 onboarding guard
- 2026-12-18 19:28 — checkpoint cp-3: test(TASK-079): expand NFR-08 to 18 cases and E2E pipeline check
- 2026-12-18 19:22 — checkpoint cp-2: confirm 4 assumptions (incl. R-01/R-05) and plan-ok
- 2026-12-18 19:22 — Plan approved by Tùng Nguyễn
- 2026-12-18 19:19 — checkpoint cp-1: plan §1-§4 + docs/qa/TASK-079.md
- 2026-12-18 14:18 — started in worktree ../HRM-TASK-079 on feature/TASK-079-kiem-tra-bao-mat-hieu-nang-luong-m2 (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
