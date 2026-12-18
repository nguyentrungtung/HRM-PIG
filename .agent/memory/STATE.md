# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-18 · **By:** agent

## Now
- **Hoàn thành 100% phạm vi lập trình và nghiệm thu M1 + M2 của HRM-PIG** (trừ `US-38` kiểm kê tài sản để giai đoạn 2 theo quyết định ngày 2026-12-13).
- `develop` (`8a22eab`) đã merge xong M1, M2, Wave 1 (`TASK-082`–`091`), `TASK-045` (**PR #83**), `TASK-076` (**PR #84**), Wave 2B `TASK-094` (**PR #85**, `ADR-0026`), và Wave 2A `TASK-093` (**PR #86**, Flyway `V202612171200`).
- **TASK-079** (task cuối cùng của dự án — kiểm tra bảo mật, hiệu năng 5.000 NV, đối chiếu `NFR-08`, hoàn tất `THREAT-MODEL.md` & `RTM.md`) đã xong toàn bộ AC1–AC4 và mở PR chờ CI & merge vào `develop`:
  - `NFR-08`: 18/18 ca chuẩn luật VN + luồng E2E DB/Excel/PDF/reopen khớp 100% tới 1 VND.
  - Hiệu năng lương 5.000 NV (`jobs:payroll` trên PostgreSQL 16 + RLS + AES-256-GCM + Redis 7): **`2,97 s`** (`2.966 ms` < 5 phút), `POST 202` `153 ms`, `PATCH` inline delta O(1) `696 ms`.
  - Bảo mật M2: ZAP DAST **`0 High`** (`61 PASS`), `gitleaks` `0 leaks`, `npm audit` `0 vuln`, SBOM `185` / Maven `206` thành phần (`openpdf@3.0.5` `MPL-2.0`, `0` copyleft mạnh), `check-ports` OK, 78/78 bảng RLS + 7/7 `pay_*` `FORCE RLS`, vá `T-11` audit / `SEC-18` `CryptoKeySeparationValidator` / `SEC-07` `OnboardingGuard`.

## Next up (ordered)
1. Merge PR `TASK-079` vào `develop` bằng merge commit sau khi CI xanh.
2. Thực hiện đầu việc thủ công go-live VPS của con người (`docs/platform/runbooks/deploy-va-rollback-prod.md`): (a) pháp chế/DPO xác nhận `R-02`, `R-03` và bản chụp lịch sử `pay_payslip` sau 10 năm; (b) bật snapshot VPS + lưu offline 3 khoá mã hoá tách biệt + diễn tập khôi phục (`R-06`); (c) chạy lại `kit-sec-scan dast` trên VPS thật và theo dõi `TASK-063` TC-10 (upload 199 MB, `docker stats`); (d) xem lại `R-01` (MFA) trước `30/06/2027`.
3. Giai đoạn 2 (sau go-live, khi có nhu cầu): `US-38` kiểm kê tài sản, quên mật khẩu tự phục vụ, TOTP MFA (`R-01`), và tuỳ chọn ghim commit SHA cho 4 action `@v4` trong `.github/workflows/ci.yml`.

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-18; edits inside are overwritten) -->
<!-- kit:questions:end -->
- Không còn câu hỏi mở chặn release M1 + M2 (`R-01` gia hạn tới `30/06/2027`, `R-05` đã ký đóng bởi Tùng Nguyễn ngày 2026-12-18).

## Watch out
- Trần Flyway hiện tại `V202612171200` → mọi migration tương lai phải `>= V202612180900`.
- `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY` (và `APP_REID_PREVIOUS_KEYS`) bắt buộc đôi một khác nhau (`CryptoKeySeparationValidator` fail-fast lúc khởi động).
- Không gọi `reset(mail)` trong `@BeforeEach`; bảng GiST (`cal_booking`, `wf_delegation`, `att_shift_assignment`) khoá hàng cha `FOR UPDATE` theo thứ tự UUID.
- Merge PR bằng **merge commit** (không squash); commit subject ≤ 100 ký tự; `kit-run dup` ≤ 3,00%, JaCoCo & Vitest `c8` ≥ 70%.
