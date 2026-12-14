# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-14 · **By:** agent

## Now
- Đã merge vào `develop` (`8346381`): `TASK-021` (#35: nhập Excel + hợp đồng lao động), `TASK-059` (#34: plan M2), `TASK-060` (#36: tài sản, tem QR, người giữ), `TASK-018` (#37: trường tuỳ chỉnh, điều chuyển, kiêm nhiệm), `TASK-062` (#38: rà soát form, TipTap, dữ liệu mẫu), `TASK-061` (#39: tạm ứng mua sắm → tạo tài sản).
- 5 task đã `done` và chuyển vào `.agent/tasks/archive/2026-12/`; worktree `HRM-TASK-061`, `HRM-TASK-062` đã dọn.
- `TASK-060`: code đã merge (#36, qua đủ gate) nhưng task file trên develop còn `in-progress` (commit "ready for review" `be7d710` làm sau khi merge). PR docs đóng nó bị gate `kit-ci task-gates` chặn (diff chỉ có docs) → chờ người quyết (merge PR riêng bằng admin hoặc để nguyên). Không phải việc đang làm dở.

## Next up (ordered)
1. Task P1 sẵn sàng (`kit-board --ready`): `TASK-023` (đổi mật khẩu, phiên, tự khoá khi nghỉ), `TASK-036` (bảng công tháng + dữ liệu đầu kỳ), `TASK-044` (hạ tầng prod), rồi `TASK-045` (kiểm tra bảo mật/hiệu năng trước go-live M1).
2. Task P2: `TASK-030` (uỷ quyền duyệt + thông báo nội bộ), `TASK-042` (danh bạ + sơ đồ tổ chức), `TASK-058` (ngày nghỉ việc), `TASK-025` (nhật ký truy cập + báo cáo).

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-14 19:53; edits inside are overwritten) -->
- none open
<!-- kit:questions:end -->
- Đóng `TASK-060` (task file `in-progress` dù code đã merge #36): merge PR đóng task bằng admin, hay để nguyên?
- File mẫu máy chấm công (`TASK-034`) · danh sách cột dữ liệu hiện có (`TASK-043`)
- Bộ số liệu lương đối chiếu + mẫu file chi lương ngân hàng (trước khi lập kế hoạch lương)

## Watch out
- Chạy `.agent/scripts/kit-run testcov` trước khi `kit-task finish` **và sau mỗi lần gộp develop vào nhánh task**: CI chạy `mvn verify` (Failsafe `*IntegrationTest` + JaCoCo 70%) + `c8` 70%, khác với `kit-task verify` (`mvn test`).
- Dữ liệu mẫu (`*DevSeed`) do nhiều task cùng thêm: assertion trong `DevSeedIntegrationTest` đếm theo phạm vi seed (lọc `template_code`…), không đếm cả bảng.
- Mỗi `*IntegrationTest` dùng `AtomicLong SEQ` và `employeeCodePrefix` riêng; giữ `IntegrationTestSupport` `max_connections=300` / `maximum-pool-size=5`.
- Worktree từ phiên mở ở repo chính: dùng `git -C /abs/path/HRM-TASK-NNN …` (hook đọc nhánh theo `-C`, không theo `cd`).
- Quyền: kiểm theo công ty (`CallerAccess`/`RoleGuard`). Đổi OpenAPI → `kit-run apigen` và commit. Ghi chú định dạng → `HtmlSanitizer` (TASK-062).
- Plan → người chạy `kit-task plan-ok`; AC có "When … Then …" trên dòng đầu. Commit subject ≤ 100 ký tự.
