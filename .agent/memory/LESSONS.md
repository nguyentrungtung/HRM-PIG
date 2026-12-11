# Lessons learned (append-only, one line each, newest last)
<!-- 
Format: - YYYY-MM-DD [topic] what went wrong → what to do instead
Standard topic tags:
  [auth] [database] [api] [security] [performance] [docker] [ci] [test] [frontend] [data] [architecture]

Query by topic:
  .agent/scripts/kit-context --topic <topic>
-->
- 2026-12-09 [auth] Đếm số lần đăng nhập sai bị mất khi đăng nhập song song (TASK-012) → cập nhật bộ đếm dưới khoá dòng (`SELECT … FOR UPDATE`), có test đồng thời.
- 2026-12-09 [security] Spring Boot tự sinh mật khẩu user mặc định và in ra log (TASK-012) → loại `UserDetailsServiceAutoConfiguration`; rà log khởi động khi thêm security.
- 2026-12-09 [database] Hai lệnh chuyển đơn vị chéo nhau chạy song song tạo vòng trong cây (TASK-013) → khoá dòng công ty trước khi đổi cha, test đồng thời thật.
- 2026-12-10 [frontend] Form sửa cũ ghi đè thay đổi mới (TASK-049) → gửi `version`, 409 thì đóng form cũ và tải lại; lỗi lưu hiện ngay, không chờ tải lại danh sách.
- 2026-12-10 [security] Kiểm quyền bằng tập quyền gộp của mọi công ty → người có quyền ở công ty A thao tác được ở công ty B (TASK-015 BLOCKER) → luôn kiểm theo công ty (`RoleGuard.check*`, `CallerAccess.can(companyId, …)`).
- 2026-12-10 [security] Token kích hoạt nằm trong sự kiện outbox, lưu thô ở `event_publication` (TASK-015) → sự kiện chỉ mang id; bí mật sinh trong listener.
- 2026-12-10 [security] Vai trò phạm vi GROUP mang quyền sang công ty không được giao (TASK-017 BLOCKER) → phạm vi dữ liệu và quyền là hai trục riêng; test chéo công ty cho mỗi endpoint.
- 2026-12-10 [security] Sửa email hồ sơ làm chuyển liên kết tài khoản → chiếm hồ sơ (TASK-017 BLOCKER) → liên kết chỉ khi hồ sơ chưa liên kết, không bao giờ di chuyển bởi một lần sửa.
- 2026-12-10 [security] Người chỉ thấy dạng che (`****1234`) vẫn sửa được trường nhạy cảm, ghi đè STK mù (TASK-017 MAJOR) → sửa hồ sơ cần quyền xem nhạy cảm.
- 2026-12-10 [architecture] Qua 6 task tính năng, docs sống theo module, daily, LESSONS gần như trống: gate living docs qua chỉ nhờ README/openapi; bỏ OpenSpec (ADR-0019) mà không có gì thay specs → mỗi task điền bảng "Docs impact" ở §7 và cập nhật `docs/modules/<module>.md` (luật `.agent/rules/project/documentation.md`).
- 2026-12-10 [auth] Đăng nhập dev qua http "thành công" nhưng không giữ phiên: cookie phiên có cờ Secure (TASK-050) → dev đặt `APP_COOKIE_SECURE=false`; seed dữ liệu mẫu dùng chính cờ này làm chốt thứ hai chống bật nhầm ở staging/prod.
- 2026-12-10 [test] `kit-task plan-ok` chỉ đọc dòng đầu của mỗi AC → "When … Then …" phải nằm trên dòng đầu (TASK-050).
- 2026-12-11 [frontend] Đăng nhập lần 1 "không vào": `invalidateQueries` không tải lại query không ai theo dõi (`me` ở trang đăng nhập) → `RequireAuth` đọc `null` cũ (TASK-056) → sau một thao tác đổi phiên, tải lại và ghi cache (`queryClient.query`, `staleTime: 0`) trước khi điều hướng.
- 2026-12-11 [frontend] Ant Tree quyết "thả vào trong / cạnh" theo độ lệch chuột **ngang**, không theo vị trí trên hàng; thả không đổi gì thì im lặng → người dùng tưởng kéo-thả hỏng (TASK-056) → tự tính vùng thả theo chiều cao con trỏ và đọc lúc thả từ sự kiện `drop` gốc (`onDropCapture`; `onDrop` của Ant bỏ qua nửa trên hàng ngay dưới đơn vị đang kéo), báo khi không đổi, test bằng Playwright chuột thật (thêm một lần rê nhỏ cuối cùng: Chromium báo vị trí kéo ở lần rê sau). Style Ant không nằm trong `@layer` → CSS ghi đè đặt ngoài layer.
- 2026-12-11 [api] Đổi thẳng schema/xoá endpoint cũ trong `docs/api/openapi.yaml` làm đỏ gate CI `oasdiff` (TASK-057) → tiến hoá hợp đồng theo Expand → Migrate → Deprecate: thêm sub-resource/trường mới (`/companies/{companyId}/accounts`, `companies[].permissions`), giữ endpoint/trường cũ với `deprecated: true` + `x-sunset` (tầng service vẫn chặn luật nghiệp vụ mới ở mọi lối vào) và chạy `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api` trước khi mở PR.
