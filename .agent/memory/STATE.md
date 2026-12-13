# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-12 · **By:** agent

## Now
- Đã merge vào `develop` (`7a35172`): `TASK-032` (nghỉ phép, ca làm, ngày nghỉ tuần/lễ), `TASK-038` (#30: tài liệu nhân sự MinIO/ClamAV, nhắc hết hạn), `TASK-040` (#31: kho tài liệu công ty, cây thư mục, phân quyền kế thừa, phiên bản, thùng rác 30 ngày), `TASK-034` (#32: chấm công web IP/GPS + nhập file máy chấm công) + sửa giới hạn `max_connections=300` và Hikari pool test (`IntegrationTestSupport`).
- Không có task đang mở; worktree `HRM-TASK-040` và nhánh feature đã dọn sạch.

## Next up (ordered)
1. Chọn 1 task P1 từ `kit-board --ready`: `TASK-021` (nhập Excel + hợp đồng lao động), `TASK-023` (đổi/quên mật khẩu, phiên, tự khoá khi nghỉ), hoặc `TASK-044` (hạ tầng prod).
2. Task P2 sẵn sàng: `TASK-018` (trường tuỳ chỉnh + điều chuyển), `TASK-030` (uỷ quyền duyệt + thông báo nội bộ), `TASK-042` (danh bạ + sơ đồ tổ chức), `TASK-058` (ngày nghỉ việc).

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-12 21:34; edits inside are overwritten) -->
- none open
<!-- kit:questions:end -->
- File mẫu máy chấm công (`TASK-034`) · danh sách cột dữ liệu hiện có (`TASK-021`, `TASK-043`)
- Bộ số liệu lương đối chiếu + mẫu file chi lương ngân hàng (trước khi lập kế hoạch M2)

## Watch out
- Chạy `.agent/scripts/kit-run testcov` trước khi `kit-task finish`: CI chạy `mvn verify` (Failsafe `*IntegrationTest` + JaCoCo 70%) + `c8` 70%, khác với `kit-task verify` (`mvn test`).
- Mỗi `*IntegrationTest` dùng `AtomicLong SEQ` và `employeeCodePrefix` riêng; giữ `IntegrationTestSupport` `max_connections=300` / `maximum-pool-size=5`.
- Quyền: kiểm theo công ty (`CallerAccess`/`RoleGuard`), không dùng tập quyền gộp. Đổi OpenAPI → `kit-run apigen` và commit.
- Plan → người chạy `kit-task plan-ok`; AC có "When … Then …" trên dòng đầu. Commit subject ≤ 100 ký tự.
