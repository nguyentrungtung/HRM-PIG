# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-10 · **By:** agent

## Now
- Đã merge: TASK-012 (đăng nhập), TASK-013 (tổ chức + RLS), TASK-049, TASK-015 (#16: vai trò, quyền + phạm vi dữ liệu theo
  công ty, tài khoản, email kích hoạt qua outbox Spring Modulith, trang Vai trò/Tài khoản/`/kich-hoat`).
- Đang mở: TASK-017 trên `feature/TASK-017-ho-so-nhan-su-co-ban-ma-hoa-truong-nhay` — mới `kit-task start`, chưa có plan (§1–§3).
- Ngân sách size M = 2000 dòng; người dùng muốn giữ một task cho cùng một khái niệm của module (không đề xuất tách).

## Next up (ordered)
1. TASK-017 Hồ sơ nhân sự + nhân viên xem hồ sơ mình — gồm AC7 (lọc danh sách theo `DataScope`) và AC8 (liên kết tài khoản ↔
   nhân viên theo email) chuyển từ TASK-015. Dùng `RoleGuard`/`AccountAccess.authoritiesIn(companyId)` làm mẫu kiểm quyền theo công ty.
2. TASK-044 Hạ tầng prod (compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook).
3. TASK-023 Đổi/quên mật khẩu, quản lý phiên — kèm quyết định: người không phải quản trị có được thêm tài khoản đã có
   (công ty khác) vào công ty mình không (ghi ở TASK-015 §7).

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-10 17:31; edits inside are overwritten) -->
- none open
<!-- kit:questions:end -->
- File mẫu máy chấm công (TASK-035) · danh sách cột dữ liệu hiện có (TASK-021, TASK-043)
- Bộ số liệu lương đối chiếu + mẫu file chi lương ngân hàng (trước khi lập kế hoạch M2)

## Watch out
- Quyền: kiểm theo công ty (`RoleGuard.checkManages/checkGrantable/checkCovers`), không dùng tập quyền gộp của mọi công ty.
- RLS đặt khi lấy connection: đọc toàn tập đoàn phải chạy transaction mới (`REQUIRES_NEW`, như `AccessService.load`).
- Sự kiện outbox không chứa bí mật (token sinh trong listener). Đổi OpenAPI → chạy `kit-run apigen` và commit (CI kiểm).
- Luật code: `.agent/rules/project/backend.md`, `frontend.md`. Plan → người chạy `kit-task plan-ok`.
- Commit subject ≤ 100 ký tự. Hook chặn lệnh shell chứa tên file biến môi trường → dùng Edit/Write.
