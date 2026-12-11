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
| TC-01 | AC1 — mọi route đúng chuẩn | regression | unit | cây route của router | duyệt mọi đoạn tĩnh | khớp kebab ASCII và thuộc tài nguyên OpenAPI ∪ {login, activate, me, new, system-status} | frontend/src/app/__tests__/paths.test.ts::every route segment is an English REST resource | todo |
| TC-02 | AC1 — test bắt được tên tiếng Việt | negative | unit | — | kiểm hàm kiểm với `nhan-su`, `Employees`, `ho_so` | bị từ chối | frontend/src/app/__tests__/paths.test.ts::refuses Vietnamese or non-kebab segments | todo |
| TC-03 | AC2 — URL mới mở đúng trang | positive | component | đăng nhập, quyền đủ | mở `/employees`, `/units`, `/roles`, `/accounts`, `/me`, `/system-status` | đúng tiêu đề trang + breadcrumb | frontend/src/app/__tests__/router.test.tsx::opens every page at its English URL | todo |
| TC-04 | AC2 — URL cũ là 404 | negative | component | đăng nhập | mở `/nhan-su` | trang 404 | frontend/src/app/__tests__/router.test.tsx::an old Vietnamese URL shows the not-found page | todo |
| TC-05 | AC3 — link thư mời | positive | integration | backend + Mailpit giả | mời tài khoản | thư có `/activate?token=` | backend/src/test/java/vn/hrmpig/identity/AccountIntegrationTest.java::invitedAccountActivatesOnceAndLogsIn | todo |
| TC-06 | AC4 — đăng nhập một lần sau 401 | regression | component | msw: `/auth/me` 401 tới khi đăng nhập | mở `/` → bị đưa tới `/login` → đăng nhập 1 lần | trang chủ hiện; 1 POST login | frontend/src/features/identity/__tests__/LoginPage.test.tsx::one login after a 401 goes straight to the home page | todo |
| TC-07 | AC4 — đăng nhập một lần sau đăng xuất | regression | component | đã đăng nhập | đăng xuất → đăng nhập 1 lần | trang chủ hiện | frontend/src/features/identity/__tests__/LoginPage.test.tsx::one login after logging out goes straight to the home page | todo |
| TC-08 | AC5 — mở rộng: chỉ nhóm của trang hiện tại | positive | component | thanh bên mở rộng | mở `/` rồi `/accounts` | ở `/`: Trang chủ chọn, 0 nhóm mở; ở `/accounts`: chỉ "Phân quyền" mở | frontend/src/app/__tests__/layout.test.tsx::opens only the group of the current page | todo |
| TC-09 | AC6 — thu gọn: không popup | negative | component + e2e | thanh bên thu gọn | vào app, đổi trang | không có popup menu con | frontend/e2e/layout.spec.ts::the collapsed menu opens no sub-menu by itself | todo |
| TC-10 | AC7 — thả vào chỗ cũ | negative | component | cây có 2 phòng cùng cha | thả phòng A cạnh phòng B (cùng cha) | thông báo hướng dẫn; 0 POST move; không hộp thoại | frontend/src/features/organization/__tests__/organization.test.tsx::explains a drop that changes nothing | todo |
| TC-11 | AC8 — kéo bằng chuột thật | positive | e2e | Chromium, API giả | kéo "Kế toán" lên "Kinh doanh" → Chuyển | hàng đích tô nền khi rê; hỏi; 1 POST move với parentId Kinh doanh | frontend/e2e/org-tree.spec.ts::drags a unit onto another with the mouse | todo |
| TC-12 | AC9 — luật và tài liệu | positive | manual | — | đọc `frontend.md`, `backend.md`, README, `employee.md`, `ui-design-system.md` | có luật URL; không còn URL tiếng Việt | manual: tài liệu, kiểm khi review | todo |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
