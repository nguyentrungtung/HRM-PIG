# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-17 · **By:** agent

## Now
- `develop` (`cbc2a14`) đã merge xong toàn bộ feature M1, M2 Wave 1–2 (`TASK-069`–`075`, `077`, `078`, `084`, `085`), và trọn gói Wave 1 UX/SSE/Hiệu năng/Seed/CI-Fix ngày 2026-12-17: **PR #74** (`TASK-075` hồ sơ lương & đầu kỳ), **PR #75** (`TASK-089` tối ưu FE -89,7% entry bundle), **PR #80** (`TASK-090` sửa 2 flake CI phòng họp), **PR #78** (`TASK-082` dev seed + `NotificationDevSeed`), **PR #76** (`TASK-086` Calendar UX), **PR #77** (`TASK-087` Home Dashboard ECharts 6 + chuỗi 6 tháng + `ADR-0025`), **PR #79** (`TASK-088` Notification SSE + Redis Pub/Sub + `ADR-0024`), **PR #81** (`TASK-091` `parallel_test_jobs: 2`).
- Chỉ còn 1 worktree mở: `../HRM-TASK-045` (`cp-1`, chờ người dùng duyệt `plan-ok` + 4 assumption).
- `TASK-063` còn TC-10 chưa chạy thủ công (upload 199 MB, theo dõi RAM bằng `docker stats`). Stack dev dùng `compose/.env.dev`, khoá S3 qua `deploy/garage/init-garage.sh`, tài khoản thử `admin.pig@hrm.local` / `hr.pig@hrm.local` / `nhanvien.pig@hrm.local` (`admin@hrm.local` không gắn hồ sơ NV).

## Next up (ordered)
1. Người dùng nghiệm thu local (`./deploy/dev-rebuild.sh --reset-data`) cho chuông SSE, Lịch UX, Biểu đồ Home Dashboard và bộ seed mới.
2. Chạy Wave 2 refactor (2 task song song tận dụng `parallel_test_jobs: 2`): (a) Backend Runtime Perf, TX Safety & vá 4 test flake nhẹ (`FileUploadPipeline`, tách SMTP khỏi TX, Hibernate batching, nối Redis cache, 3 index Flyway `>= V202612171100`, `@SchedulerLock`, `failed.resubmit` + `LoginPage.test.tsx:118`); (b) Backend Hygiene, xoá `MapStruct` (cập nhật `ADR-0010`) & tách Hot-Service / Large Page (`RoomBookingService`, `AssetService`, `EmployeeFacadeImpl`, `DocumentLibraryPage`, `OutgoingLetterDetailPage`, `SettlementSection`).
3. Chốt `TASK-045` (duyệt 4 assumption + `plan-ok`), rồi `TASK-076` (kỳ lương/phiếu lương sau khi nhận bộ đối chiếu `NFR-08` & mẫu ngân hàng) và `TASK-079` (chốt release M2).

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-17 18:50; edits inside are overwritten) -->
- **Confirm assumption** · TASK-045 — Do chưa có VPS staging thật có DNS công cộng (`docs/platform/PLATFORM.md` Q11), `AC1` (`kit-sec-scan dast`) và `AC2` (`kit-run perf`) sẽ chạy trên stack staging cục bộ…
- **Confirm assumption** · TASK-045 — `perf/smoke.js` cài mặc định `PERF_MODE=nfr02` chạy đúng tải `NFR-02` (5.000 lượt chấm công trong 15 phút = `334 req/phút`, `p95 < 1 s`, lỗi < 1%)…
- **Confirm assumption** · TASK-045 — Giữ nguyên `.github/workflows/ci.yml` theo `AGENTS.md §3` (không tự sửa CI gates); ghi nhận trong `THREAT-MODEL.md` (`T-17`, `SEC-19`) rằng CI đang dùng `trivy`/`semgrep`/SBOM…
- **Confirm assumption** · TASK-045 — Trong `TASK-045`, ngoài các bản vá `SEC-14` (`WorkbookGuard` + `MAX_ROWS` cho nhập chấm công, `ExcelExports.safeCellValue` cho xuất bảng công)…
<!-- kit:questions:end -->
- `TASK-045` chờ duyệt `plan-ok` + 4 assumption: (1) chạy DAST/k6 trên stack staging Docker cục bộ; (2) nghiệm thu `AC2` bằng `PERF_MODE=burst` (5.000 lượt/100s) hay chạy đủ 15 phút `nfr02`; (3) giữ `ci.yml` (`trivy`/`semgrep`/SBOM) + quyết định ghim SHA action `@v4`; (4) gộp vá đồng thời `WebPunchService` & thông báo `200 MB` trong `GlobalExceptionHandler`.
- Bộ số liệu lương đối chiếu (`NFR-08`) + mẫu file chi lương ngân hàng (cần trước `TASK-076`, `TASK-079`).
- File mẫu máy chấm công (`TASK-034`) · danh sách cột dữ liệu hiện có (`TASK-043`).

## Watch out
- Chạy `.agent/scripts/kit-run testcov` trước `kit-task finish` & sau khi sync `develop` (CI chạy `mvn verify` + JaCoCo 70% + `c8` 70%); `parallel_test_jobs: 2` cho phép chạy song song tối đa 2 worktree local.
- Trần Flyway hiện tại `V202612171000` → mọi migration mới phải `>= V202612171100`.
- Không gọi `reset(mail)` / `doNothing().when(mail).send(...)` trong `@BeforeEach` (race với `@ApplicationModuleListener`); `*DevSeed` & `*IntegrationTest` giữ `AtomicLong SEQ` và `employeeCodePrefix` riêng.
- Bảng có `EXCLUDE USING GIST` (`cal_booking`, `wf_delegation`, `att_shift_assignment`): khoá hàng cha (`FOR UPDATE`, theo thứ tự UUID) trước kiểm trùng & `saveAndFlush` chống deadlock `40P01`.
- Merge PR task bằng **merge commit** (không squash) để `kit-task` tự đóng/archive; đổi OpenAPI → `kit-run apigen`; plan → người chạy `kit-task plan-ok`; commit subject ≤ 100 ký tự.
