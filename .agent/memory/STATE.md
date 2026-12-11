# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-11 · **By:** agent

## Now
- Đã merge: TASK-012, TASK-013, TASK-049, TASK-015, TASK-017 (#17: hồ sơ nhân sự, mã hoá trường nhạy cảm, nhật ký).
- Đang review: TASK-050 (PR #19, nhánh `chore/TASK-050-seed-du-lieu-mau-cho-moi-truong-dev`) — seed dữ liệu mẫu dev
  (2 công ty, 8 đơn vị, 40 nhân viên, 8 tài khoản), đã kiểm trên DB dev. Chờ CI xanh và người merge → `kit-task merged TASK-050`.
- TASK-051 (master layout frontend + Swagger UI) ở trạng thái review trên nhánh riêng (phiên khác).
- Người dùng muốn giữ một task cho cùng một khái niệm của module (không đề xuất tách); `size_loc_m` = 6000.

## Next up (ordered)
1. Merge PR #19, `kit-task merged TASK-050`; `kit-task merged TASK-017` nếu chưa lưu trữ.
2. TASK-018 (trường tuỳ chỉnh, điều chuyển — có quá trình công tác cho FR-06) hoặc TASK-021 (nhập Excel, hợp đồng).
   Quyền: dùng `CallerAccess` (`can`/`reaches`) — quyền theo từng công ty, kể cả vai trò GROUP. Module mới có dữ liệu mẫu →
   thêm một `DevSeedStep` (`@DevSeedOnly`, kiểm request bằng `DevSeedValidation`).
3. TASK-044 Hạ tầng prod (compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook) — giữ `APP_SEED_DEMO=false`.
4. TASK-023 Đổi/quên mật khẩu, quản lý phiên — kèm quyết định: người không phải quản trị có được thêm tài khoản đã có
   (công ty khác) vào công ty mình không (ghi ở TASK-015 §7).

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-11 09:05; edits inside are overwritten) -->
- none open
<!-- kit:questions:end -->
- File mẫu máy chấm công (TASK-035) · danh sách cột dữ liệu hiện có (TASK-021, TASK-043)
- Bộ số liệu lương đối chiếu + mẫu file chi lương ngân hàng (trước khi lập kế hoạch M2)

## Watch out
- Quyền: kiểm theo công ty (`RoleGuard.checkManages/checkGrantable/checkCovers`), không dùng tập quyền gộp của mọi công ty.
- RLS đặt khi lấy connection: đọc toàn tập đoàn phải chạy transaction mới (`REQUIRES_NEW`, như `AccessService.load`).
- Sự kiện outbox không chứa bí mật (token sinh trong listener). Đổi OpenAPI → chạy `kit-run apigen` và commit (CI kiểm).
- Dev chạy http: cần `APP_COOKIE_SECURE=false` trong `compose/.env.dev` (người đặt), nếu không đăng nhập không giữ phiên.
- Test tích hợp (`*IntegrationTest`) chỉ chạy ở `mvn verify` và dùng chung một DB không dọn → giới hạn dữ liệu theo mã riêng.
- Luật code: `.agent/rules/project/backend.md`, `frontend.md`. Plan → người chạy `kit-task plan-ok`; AC phải có
  "When … Then …" trên **dòng đầu**. Commit subject ≤ 100 ký tự. Hook chặn lệnh shell chứa tên file `.env*` → dùng Edit/Write.
