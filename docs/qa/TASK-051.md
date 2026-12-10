---
task: TASK-051
title: Master layout frontend (sidebar, header, breadcrumb, footer) + Swagger UI
change: 
updated: 2026-12-10
---
# Test cases — TASK-051 Master layout frontend (sidebar, header, breadcrumb, footer) + Swagger UI
<!-- 
Written BEFORE writing code (TDD Red-to-Green, kit-testcases).
Tiêu chuẩn Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix):
- TC-01: Happy Path (Positive functional execution)
- TC-02: Boundary & Limits (BVA: min, max, empty, null, unicode)
- TC-03: Negative & Validation (Missing fields, invalid format, conflict 409)
- TC-04: Security & Access Control (Auth 401/403, IDOR/BOLA, token expiry)
- TC-05: State Transition & Business Rules (Invalid state transition, business rule violations)
- TC-06: Resilience & Concurrency (Idempotency, duplicate requests, timeouts)

Mỗi AC phải có ít nhất 1 dòng; mỗi dòng phải trỏ tới file test thật ("path/to/file::test_name") hoặc ghi "manual" kèm lý do.
-->

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — layout đủ phần ở desktop | positive | component | me có EMPLOYEES:VIEW, viewport 1280 px | mở `/nhan-su` | có `complementary` (sidebar) chứa menu nhóm, mục "Danh sách nhân sự" được chọn và nhóm "Nhân sự" mở; có `banner`, breadcrumb, `main`, `contentinfo` | frontend/src/app/__tests__/layout.test.tsx::shows sidebar, header, breadcrumb, content and footer on desktop | pass |
| TC-02 | AC2 — thu gọn và nhớ trạng thái | positive | component | viewport 1280 px, localStorage trống | bấm "Thu gọn menu"; render lại | sidebar thu gọn, nút đổi thành "Mở rộng menu"; localStorage `layout:sider-collapsed`=true; render lại vẫn thu gọn | frontend/src/app/__tests__/layout.test.tsx::collapses the sidebar and remembers it | pass |
| TC-03 | AC2 — giá trị localStorage lạ | boundary | unit | localStorage `layout:sider-collapsed`="abc" | mở ứng dụng ở 1280 px | sidebar mở rộng | frontend/src/app/__tests__/layout.test.tsx::treats an unknown stored value as expanded | pass |
| TC-04 | AC3 — tablet thu gọn mặc định | boundary | component | viewport 639 / 640 / 800 / 1023 / 1024 px, localStorage trống | mở `/` | 639: nút "Mở menu" (mobile); 640–1023: thu gọn; 1024: mở rộng | frontend/src/app/__tests__/layout.test.tsx::at %i px the menu is %s | pass |
| TC-05 | AC4 — mobile dùng Drawer | positive | component | viewport 360 px | bấm "Mở menu", chọn "Hồ sơ của tôi" | không có sidebar; Drawer (`dialog`) mở với menu; sau khi chọn: URL `/ho-so-cua-toi`, Drawer đóng | frontend/src/app/__tests__/layout.test.tsx::opens the menu in a drawer on mobile and closes it after navigating | pass |
| TC-06 | AC5 — breadcrumb nhiều cấp | positive | component | viewport 1280 px | mở `/nhan-su/<id>` | breadcrumb "Trang chủ / Nhân sự / Hồ sơ nhân viên"; "Trang chủ" → `/`, "Nhân sự" → `/nhan-su`; cấp cuối `aria-current="page"` | frontend/src/app/__tests__/layout.test.tsx::builds the breadcrumb from the matched routes | pass |
| TC-07 | AC5 — breadcrumb ở 404 và `/nhan-su/moi` | negative | component | — | mở `/khong-ton-tai`, `/nhan-su/moi` | "Trang chủ / Không tìm thấy trang"; `/nhan-su/moi` khớp trang tạo mới (không phải `:id`) | frontend/src/app/__tests__/layout.test.tsx::shows a not-found crumb and keeps static routes before params | pass |
| TC-08 | AC6 — menu theo quyền | security | unit | me không quyền; me có USERS:VIEW; quản trị hệ thống | `visibleMenu(me)` | không quyền: chỉ Trang chủ + Cá nhân, không còn nhóm rỗng; USERS:VIEW: thêm nhóm Phân quyền; quản trị: mọi mục kể cả "Trạng thái hệ thống" | frontend/src/app/__tests__/layout.test.tsx::filters menu items by authority and drops empty groups | pass |
| TC-09 | AC6 — đang tải `/me` | boundary | component | `/auth/me` chậm | mở `/` | layout (và menu) chỉ hiện sau khi có phiên — `RequireAuth` hiện Skeleton trước, nên không bao giờ hiện mục cần quyền rồi mới ẩn | frontend/src/app/__tests__/layout.test.tsx::shows no menu before the session is known | pass |
| TC-10 | AC7 — menu tài khoản và đăng xuất | positive | component | đã đăng nhập | mở menu tài khoản, bấm "Đăng xuất" | thấy email, "Hồ sơ của tôi", "Đăng xuất"; sau khi bấm về `/dang-nhap` | frontend/src/features/identity/__tests__/LoginPage.test.tsx::logs out and returns to the login page | pass |
| TC-11 | AC8 — footer | positive | component | — | mở `/` | `contentinfo` chứa "© <năm hiện tại> HRM-PIG" và "v<version>" từ package.json | frontend/src/app/__tests__/layout.test.tsx::shows year and app version in the footer | pass |
| TC-12 | AC9 — toast dùng chung | positive | component | MSW trả 200 khi lưu | lưu tài khoản / hồ sơ | toast thành công hiện; grep không còn `message.` trong `src/features` | frontend/src/shared/ui/__tests__/use-notify.test.tsx::shows a translated success toast | pass |
| TC-13 | AC10 — nút icon có nhãn + tooltip | positive | component | viewport 1280 px và 360 px | rê chuột vào nút thu gọn / ☰ | mọi `button` không có chữ có `aria-label`; tooltip hiện cùng nội dung | frontend/src/app/__tests__/layout.test.tsx::gives every icon-only button a label and tooltip | pass |
| TC-14 | AC11 — Swagger UI dev | positive | manual | `kit-run up` (dev) | mở `http://127.0.0.1:8082` | hiện tài liệu HRM-PIG từ openapi.yaml, không có "Try it out"; `kit-compose --env staging config` / `--env prod config` không có swagger-ui | manual: container bên ngoài, kiểm bằng trình duyệt và kit-compose config | pass (manual 2026-12-10: 30 thao tác, 0 nút Try it out; staging/prod không có service) |
| TC-15 | AC12 — trợ năng | security | e2e | me giả bằng `page.route`, viewport 1280 px và 360 px (mở Drawer) | quét axe WCAG 2.1 AA | 0 vi phạm | frontend/e2e/layout.spec.ts::layout has no WCAG 2.1 AA violations on desktop | pass |
| TC-16 | AC2 — tên mục khi menu thu gọn | positive | component | localStorage thu gọn, viewport 1280 px | rê chuột vào icon Trang chủ | tooltip "Trang chủ" | frontend/src/app/__tests__/layout.test.tsx::names a collapsed menu item on hover | pass |
| TC-17 | AC4 — Drawer đóng khi đổi route kiểu khác (Back) | negative | component | viewport 360 px, Drawer mở | điều hướng bằng router (như Back) | Drawer đóng; nút "Mở menu" có `aria-expanded` | frontend/src/app/__tests__/layout.test.tsx::closes the drawer when the route changes some other way (Back) | pass |
| TC-18 | AC7 — menu tài khoản trong layout | positive | component | đã đăng nhập | mở menu tài khoản | thấy "Hồ sơ của tôi", "Đăng xuất" trong menu tài khoản | frontend/src/app/__tests__/layout.test.tsx::opens the account menu with my profile and logout | pass |
| TC-19 | AC12 — trợ năng ở 360 px | security | e2e | viewport 360 px | quét axe trước và sau khi mở Drawer; đo cuộn ngang | 0 vi phạm, không cuộn ngang | frontend/e2e/layout.spec.ts::layout has no WCAG 2.1 AA violations on a 360 px screen | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** độ rộng 360 / 639 / 640 / 1023 / 1024 px (TC-04, TC-05), giá trị localStorage lạ (TC-03).
- [x] **Validation (Negative):** route không tồn tại, route tĩnh trước route tham số (TC-07).
- [x] **Security & Authorization:** menu chỉ ẩn theo quyền, backend vẫn kiểm (TC-08); chưa đăng nhập → `/dang-nhap` giữ nguyên (RequireAuth.test.tsx).
- [x] **State & Business Rules:** thu gọn ↔ mở rộng, Drawer đóng khi đổi route (TC-02, TC-05).
- [x] **Concurrency & Idempotency:** n/a — không có thao tác ghi.
- [x] **External Failures:** `/me` chậm (TC-09); lỗi tải chunk vẫn do RouteError (route-error.test.tsx).

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd frontend && npx vitest run src/app src/shared src/features` · `cd frontend && npx playwright test e2e/layout.spec.ts` · TC-14 bằng tay.
