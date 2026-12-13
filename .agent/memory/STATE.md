# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-11 · **By:** agent

## Now
- Đã merge: TASK-012, 013, 049, 015, 017, TASK-050 (#19: seed dữ liệu mẫu dev), TASK-051 (#18: master layout — sidebar, header,
  breadcrumb, footer, `IconButton`, `useNotify`, Swagger UI ở cổng 8082). Container dev đã build lại từ `develop` (0c0f873).
- Đã merge TASK-052 (#20, #21): `useConfirm`, toast sau lưu/xoá, `NavigationProgress`, tooltip; container build lại @ 479fb23.
- Đã merge TASK-053 (#22: thanh tải, kéo-thả cây, sáng/tối) và TASK-054 (#23: agent-kit 0.27).
- Đang review: TASK-056 (worktree `../HRM-TASK-056`) — URL trang tiếng Anh chuẩn REST (`shared/paths.ts`, test chặn, luật
  `frontend.md`/`backend.md`), đăng nhập một lần là vào, menu chỉ mở nhóm của trang hiện tại, kéo-thả cây theo chiều cao con trỏ.
- Người dùng muốn giữ một task cho cùng một khái niệm của module (không đề xuất tách); `size_loc_m` = 6000.

## Next up (ordered)
1. Merge PR TASK-056 → `kit-task merged TASK-056`, cleanup, `kit-run up` (build lại từ `develop`), xem bằng mắt.
2. TASK-018 (trường tuỳ chỉnh, điều chuyển — có quá trình công tác cho FR-06) hoặc TASK-021 (nhập Excel, hợp đồng).
   Quyền: dùng `CallerAccess` (`can`/`reaches`) — quyền theo từng công ty, kể cả vai trò GROUP. Module mới có dữ liệu mẫu →
   thêm một `DevSeedStep` (`@DevSeedOnly`, kiểm request bằng `DevSeedValidation`).
3. TASK-044 Hạ tầng prod (compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook) — giữ `APP_SEED_DEMO=false`.
3b. M2 tài sản & tạm ứng (kit-plan TASK-059, 2026-12-13): TASK-060 tài sản (chạy song song TASK-021 được) → TASK-061 tạm ứng
   mua sắm. Cần người dùng quyết ADR-0022 (`kit-adr accept|reject`) và các ASSUMPTION trong hai task trước khi plan-ok.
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
- Đổi OpenAPI → `kit-run apigen` và commit. Biến mới trong `compose/.env.dev.example` → thêm cả vào staging/prod (CI env parity).
- Seed chỉ chạy khi DB chưa có công ty: DB dev hiện đã có dữ liệu nên backend ghi "Demo data skipped".
- Frontend: trang mới = đường dẫn tiếng Anh trong `shared/paths.ts` + route + `handle.crumb` + mục trong `app/navigation.ts`; toast chỉ qua `useNotify`; nút chỉ có icon
  dùng `IconButton` (`.agent/rules/project/frontend.md`). Test trang lazy đầu tiên chờ `FIRST_LOAD` (CI chậm).
- Plan → người chạy `kit-task plan-ok`; AC có "When … Then …" trên dòng đầu. Commit subject ≤ 100 ký tự.
  Hook chặn lệnh shell chứa tên file `.env*` → dùng Edit/Write.
