# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-15 · **By:** agent

## Now
- `develop` đã có #42 (TASK-063 upload), #43, #44 (ADR-0023 accepted). TASK-063: còn chờ người kiểm tay TC-01/02/10 (cần `S3_*` trong `.env`).
- `TASK-023` (đổi mật khẩu, phiên, cảnh báo thiết bị lạ, tự khoá khi nghỉ việc; gộp TASK-024, TASK-058) xong 8/8 slice, PR #45 →
  `develop`. Sau deploy: người dùng có thể phải đăng nhập lại một lần (kho phiên indexed + namespace `hrm:session` mới có hiệu lực).
- `size_exclude_regex` có thêm `common-passwords.txt` (người sửa `.agent/project.yaml`, 2026-12-15).

## Next up (ordered)
1. Task P1 sẵn sàng (`kit-board --ready`): `TASK-036` (bảng công tháng + dữ liệu đầu kỳ), `TASK-044` (hạ tầng prod), rồi `TASK-045` (kiểm tra bảo mật/hiệu năng trước go-live M1).
2. Lập task sau TASK-023: email báo khi đổi mật khẩu (SEC-20); đặt hạn khoá cho tài khoản gắn vào hồ sơ đã ghi nhận nghỉ việc.
3. Task P2: `TASK-030` (uỷ quyền duyệt + thông báo nội bộ), `TASK-042` (danh bạ + sơ đồ tổ chức), `TASK-025` (nhật ký truy cập + báo cáo).

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-14 19:53; edits inside are overwritten) -->
- none open
<!-- kit:questions:end -->
- File mẫu máy chấm công (`TASK-034`) · danh sách cột dữ liệu hiện có (`TASK-043`)
- Bộ số liệu lương đối chiếu + mẫu file chi lương ngân hàng (trước khi lập kế hoạch lương)

## Watch out
- Chạy `.agent/scripts/kit-run testcov` trước khi `kit-task finish` **và sau mỗi lần gộp develop vào nhánh task**: CI chạy `mvn verify` (Failsafe `*IntegrationTest` + JaCoCo 70%) + `c8` 70%, khác với `kit-task verify` (`mvn test`).
- Dữ liệu mẫu (`*DevSeed`) do nhiều task cùng thêm: assertion trong `DevSeedIntegrationTest` đếm theo phạm vi seed (lọc `template_code`…), không đếm cả bảng.
- Mỗi `*IntegrationTest` dùng `AtomicLong SEQ` và `employeeCodePrefix` riêng; giữ `IntegrationTestSupport` `max_connections=300` / `maximum-pool-size=5`.
- Worktree từ phiên mở ở repo chính: dùng `git -C /abs/path/HRM-TASK-NNN …` (hook đọc nhánh theo `-C`, không theo `cd`).
- Quyền: kiểm theo công ty (`CallerAccess`/`RoleGuard`). Đổi OpenAPI → `kit-run apigen` và commit. Ghi chú định dạng → `HtmlSanitizer` (TASK-062).
- Plan → người chạy `kit-task plan-ok`; AC có "When … Then …" trên dòng đầu. Commit subject ≤ 100 ký tự.
