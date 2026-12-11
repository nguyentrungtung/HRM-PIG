---
task: TASK-056
title: URL tiếng Anh chuẩn REST, sửa đăng nhập lần đầu, menu mở đúng nhóm, phản hồi kéo-thả cây
change: 
updated: 2026-12-11
---
# Test cases — TASK-056 URL tiếng Anh chuẩn REST, sửa đăng nhập lần đầu, menu mở đúng nhóm, phản hồi kéo-thả cây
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
| TC-01 | AC1 — mọi route đúng chuẩn | regression | unit | cây route của router | duyệt mọi đoạn tĩnh | khớp kebab ASCII và thuộc tài nguyên OpenAPI ∪ {login, activate, me, new, edit, system-status} | frontend/src/app/__tests__/paths.test.ts::every route segment is an English REST resource | pass |
| TC-02 | AC1 — test bắt được tên tiếng Việt | negative | unit | — | kiểm hàm kiểm với `nhan-su`, `Employees`, `ho_so` | bị từ chối | frontend/src/app/__tests__/paths.test.ts::refuses Vietnamese or non-kebab segments | pass |
| TC-03 | AC2 — URL mới mở đúng trang | positive | component | đăng nhập, quyền đủ | mở `/employees`, `/units`, `/roles`, `/accounts`, `/me`, `/system-status` | URL khớp đúng route của trang, breadcrumb của route đúng (trang render ở test của từng feature) | frontend/src/app/__tests__/router.test.tsx::opens every page at its English URL | pass |
| TC-04 | AC2 — URL cũ là 404 | negative | component | đăng nhập | mở `/nhan-su` | trang 404 | frontend/src/app/__tests__/router.test.tsx::an old Vietnamese URL shows the not-found page | pass |
| TC-05 | AC3 — link thư mời | positive | integration | backend + Mailpit giả | mời tài khoản | thư có `/activate?token=` | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::invitedAccountActivatesOnceAndLogsIn | pass |
| TC-06 | AC4 — đăng nhập một lần sau 401 | regression | component | msw: `/auth/me` 401 tới khi đăng nhập | mở `/` → bị đưa tới `/login` → đăng nhập 1 lần | trang chủ hiện; 1 POST login | frontend/src/features/identity/__tests__/LoginPage.test.tsx::one login after a 401 goes straight to the home page | pass |
| TC-07 | AC4 — đăng nhập một lần sau đăng xuất | regression | component | đã đăng nhập | đăng xuất → đăng nhập 1 lần | trang chủ hiện | frontend/src/features/identity/__tests__/LoginPage.test.tsx::one login after logging out goes straight to the home page | pass |
| TC-08 | AC5 — mở rộng: chỉ nhóm của trang hiện tại | positive | component | thanh bên mở rộng | mở `/` rồi `/accounts` | ở `/`: Trang chủ chọn, 0 nhóm mở; ở `/accounts`: chỉ "Phân quyền" mở | frontend/src/app/__tests__/layout.test.tsx::opens only the group of the current page | pass |
| TC-09 | AC6 — thu gọn: không popup | negative | component + e2e | thanh bên thu gọn | vào app, đổi trang; rê chuột lên nhóm "Phân quyền" rồi rời đi | không popup nào tự hiện; rê lên nhóm thì popup của nhóm đó hiện, rời đi thì ẩn | frontend/e2e/layout.spec.ts::the collapsed menu opens no sub-menu by itself | pass |
| TC-10 | AC7 — thả vào chỗ cũ | negative | component | cây có 2 phòng cùng cha | thả phòng A cạnh phòng B (cùng cha) | thông báo hướng dẫn; 0 POST move; không hộp thoại | frontend/src/features/organization/__tests__/organization.test.tsx::explains a drop that changes nothing | pass |
| TC-11 | AC8 — kéo bằng chuột thật | positive | e2e | Chromium, API giả | kéo "Kế toán" lên "Kinh doanh" → Chuyển | hàng đích tô nền khi rê; hỏi; 1 POST move với parentId Kinh doanh | frontend/e2e/org-tree.spec.ts::drags a unit onto another with the mouse | pass |
| TC-12 | AC9 — luật và tài liệu | positive | manual | — | đọc `frontend.md`, `backend.md`, README, `employee.md`, `ui-design-system.md` | có luật URL; không còn URL tiếng Việt | manual: tài liệu, kiểm khi review | manual |
| TC-13 | AC2 — trang ngoài khung | positive | component | chưa đăng nhập | mở `/login`, `/activate` | URL khớp route cấp cao nhất, ngoài khung app (không nằm dưới layout có menu) | frontend/src/app/__tests__/router.test.tsx::outside the app frame | pass |
| TC-14 | AC6 — thu gọn (component) | negative | component | thanh bên thu gọn | vào `/accounts` | không có menu con nào mở | frontend/src/app/__tests__/layout.test.tsx::the collapsed menu opens no sub-menu by itself | pass |
| TC-15 | AC7 — vùng thả theo chiều cao | boundary | unit | hàng cao 40 px | con trỏ ở 5, 9, 10, 20, 30, 31, 35 px từ mép trên; hàng cao 0 | mép trên = trước, giữa = vào trong, mép dưới = sau; cao 0 = vào trong | frontend/src/features/organization/__tests__/organization.test.tsx::decides the drop zone by the pointer height only | pass |
| TC-16 | AC7 — thả vào chỗ cũ bằng chuột thật | negative | e2e | Chromium, API giả | kéo một phòng xuống mép giữa hai phòng cùng cha | thông báo hướng dẫn; 0 POST move | frontend/e2e/org-tree.spec.ts::explains a drop that leaves the unit where it is | pass |
| TC-17 | AC4 — đăng nhập được nhận nhưng không giữ phiên | negative | component | `POST /auth/login` 204, `/auth/me` vẫn 401 (cookie bị bỏ) | đăng nhập | thông báo "Không đăng nhập được"; ở lại `/login` | frontend/src/features/identity/__tests__/LoginPage.test.tsx::says so when the login is accepted but no session is kept | pass |
| TC-18 | AC4 — không tải được tài khoản sau đăng nhập | error | component | `/auth/me` 500 sau 204 | đăng nhập | thông báo "Không đăng nhập được" ngay (không thử lại); ở lại `/login` | frontend/src/features/identity/__tests__/LoginPage.test.tsx::says so when the account cannot be loaded after the login | pass |
| TC-19 | AC8 — kéo xuống hàng ngay dưới | regression | e2e | Chromium, API giả | kéo "Kinh doanh" xuống 40 % chiều cao hàng "Kế toán" | hàng tô "vào trong"; thả → hỏi chuyển vào "Kế toán" | frontend/e2e/org-tree.spec.ts::drags a unit down onto the next row | pass |
| TC-20 | AC8 — mép trên = cùng cấp | positive | e2e | Chromium, API giả; nhánh "Hồ Chí Minh" có "Nhân sự" | kéo "Kế toán" lên mép trên hàng "Nhân sự" → Chuyển | vạch trên hàng; 1 POST move với parentId Hồ Chí Minh | frontend/e2e/org-tree.spec.ts::a drop on the top edge of a row puts the unit next to it | pass |
| TC-21 | AC8 — rời cây | negative | e2e | Chromium, API giả | rê lên một hàng rồi ra ngoài cây, thả | không hàng nào còn tô; 0 POST move | frontend/e2e/org-tree.spec.ts::the highlight goes away when the pointer leaves the tree | pass |
| TC-22 | AC8 — mép dưới của đơn vị đang mở có con | boundary | e2e | Chromium, API giả | kéo "Kế toán" tới 90 % chiều cao hàng "Hồ Chí Minh" (đang mở) | tô "vào trong"; hỏi chuyển vào "Hồ Chí Minh" | frontend/e2e/org-tree.spec.ts::the bottom edge of an open parent means into it | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** vùng thả ở đúng 25 % / 75 % chiều cao và hàng cao 0 (TC-15).
- [x] **Validation (Negative):** đoạn URL tiếng Việt, chữ hoa, `_` bị test từ chối (TC-02); URL cũ ra 404 (TC-04).
- [x] **Security & Authorization:** đăng nhập sau 401 (TC-06); quyền của API không đổi — chỉ đổi đường dẫn trang.
- [x] **State & Business Rules:** thả vào chính nó hoặc nhánh con bị chặn (test có sẵn của TASK-053); thả không đổi gì → thông báo (TC-10, TC-16).
- [x] **Concurrency & Idempotency:** n/a — không thêm thao tác ghi mới.
- [x] **External Failures:** n/a — không gọi dịch vụ mới; lỗi chuyển đơn vị giữ nguyên test của TASK-053.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
- `cd frontend && npx vitest run` — TC-01…04, 06…08, 10, 13…15, 17, 18.
- `cd frontend && npx playwright test` — TC-09, 11, 16, 19…22.
- `cd backend && mvn -B -q -Dtest=AccountIntegrationTest test` — TC-05.
