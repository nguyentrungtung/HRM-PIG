---
task: TASK-052
title: Thành phần UX dùng chung — hộp thoại xác nhận, toast, tooltip, thanh tiến trình chuyển trang
change: 
updated: 2026-12-11
---
# Test cases — TASK-052 Thành phần UX dùng chung — hộp thoại xác nhận, toast, tooltip, thanh tiến trình chuyển trang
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
| TC-01 | AC1 — hộp thoại xác nhận đúng dạng | positive | unit | hook trong AntApp | gọi `confirm({title, description, confirmText})` | `dialog` có tiêu đề, mô tả, nút xác nhận `danger`, focus ở "Huỷ"; `onConfirm` chưa được gọi | frontend/src/shared/ui/__tests__/use-confirm.test.tsx::opens a dialog with a red confirm button and focus on cancel | pass |
| TC-02 | AC2 — Huỷ không làm gì | negative | unit | hộp thoại đang mở | bấm "Huỷ" | hộp thoại đóng; `onConfirm` không được gọi | frontend/src/shared/ui/__tests__/use-confirm.test.tsx::does nothing when cancelled | pass |
| TC-03 | AC2 — Esc không làm gì | negative | unit | hộp thoại đang mở | nhấn Esc | hộp thoại đóng; `onConfirm` không được gọi | frontend/src/shared/ui/__tests__/use-confirm.test.tsx::does nothing when escape is pressed | pass |
| TC-04 | AC3 — đang chạy và chặn bấm lần hai | resilience | unit | `onConfirm` trả promise chưa xong | bấm xác nhận hai lần | nút xác nhận ở trạng thái loading; `onConfirm` gọi đúng 1 lần; promise xong → hộp thoại đóng | frontend/src/shared/ui/__tests__/use-confirm.test.tsx::keeps the confirm button busy until the action settles | pass |
| TC-05 | AC3 — hành động lỗi | negative | unit | `onConfirm` reject | bấm xác nhận | hộp thoại đóng, không có lỗi chưa bắt | frontend/src/shared/ui/__tests__/use-confirm.test.tsx::closes the dialog when the action fails | pass |
| TC-06 | AC1, AC3 — xoá vai trò | positive | component | msw: DELETE role 204 | bấm Xoá ở dòng vai trò → xác nhận | trước xác nhận chưa có DELETE; sau: 1 DELETE, toast "Đã xoá vai trò …" | frontend/src/features/access/__tests__/access.test.tsx::asks before deleting a role and shows a toast after | pass |
| TC-07 | AC3 — xoá vai trò bị từ chối | negative | component | msw: DELETE role 409 | bấm Xoá → xác nhận | hộp thoại đóng, không có toast thành công, `ErrorAlert` hiện lý do | frontend/src/features/access/__tests__/access.test.tsx::shows the error and no toast when deleting a role fails | pass |
| TC-08 | AC1, AC3 — xoá đơn vị | positive | component | msw: DELETE unit 204 | chọn đơn vị, bấm Xoá → xác nhận | 1 DELETE sau xác nhận; toast "Đã xoá đơn vị …" | frontend/src/features/organization/__tests__/organization.test.tsx::asks before deleting a unit and shows a toast after | pass |
| TC-09 | AC1, AC2 — khoá tài khoản | state | component | tài khoản ACTIVE | bấm Khoá → Huỷ; bấm Khoá → xác nhận | Huỷ: không có POST /lock; xác nhận: 1 POST /lock, toast | frontend/src/features/access/__tests__/access.test.tsx::asks before locking an account | pass |
| TC-10 | AC4 — mở khoá không hỏi | state | component | tài khoản DISABLED | bấm Mở khoá | POST /unlock gửi ngay, không có `dialog`; toast | frontend/src/features/access/__tests__/access.test.tsx::unlocks without asking | pass |
| TC-11 | AC5 — toast khi lưu công ty | positive | component | msw: POST/PUT company OK | tạo, rồi sửa công ty | mỗi lần lưu một toast thành công | frontend/src/features/organization/__tests__/organization.test.tsx::shows a toast after saving a company | pass |
| TC-12 | AC5 — toast khi thêm/sửa/di chuyển đơn vị | positive | component | msw OK | thêm, sửa, di chuyển đơn vị | mỗi thao tác một toast thành công | frontend/src/features/organization/__tests__/organization.test.tsx::shows a toast after each unit change | pass |
| TC-13 | AC5 — toast khi tạo/sao chép vai trò | positive | component | msw OK | tạo, sao chép vai trò | mỗi thao tác một toast thành công | frontend/src/features/access/__tests__/access.test.tsx::shows a toast after saving a role | pass |
| TC-14 | AC5 — lỗi kiểm tra dữ liệu khi lưu không có toast | negative | component | msw: POST role 422 COMMON_VALIDATION | lưu vai trò | không có toast thành công; lỗi hiện trong hộp thoại (409 COMMON_CONFLICT thì đóng hộp thoại, lỗi hiện ở trang — TC-07 cùng đường hiển thị) | frontend/src/features/access/__tests__/access.test.tsx::shows no toast when saving a role fails | pass |
| TC-15 | AC6 — thanh hiện khi tải chậm | positive | component | route lazy chờ 400 ms | điều hướng tới route đó | ở 100 ms chưa có thanh; sau 200 ms có `progressbar` "Đang tải trang"; tải xong → biến mất | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows the bar while a slow page loads | pass |
| TC-16 | AC6 — không nhấp nháy khi tải nhanh | boundary | component | route lazy xong ngay | điều hướng | không lúc nào có `progressbar` | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows nothing for a fast navigation | pass |
| TC-17 | AC7 — thanh tiến trình đứng yên khi giảm chuyển động | a11y | e2e | Chromium, `emulateMedia({ reducedMotion: 'reduce' })` | chuyển sang trang có chunk bị giữ 1,5 s | `animation-name` của thanh = `none` | frontend/e2e/feedback.spec.ts::the page-change bar stands still when the OS asks for reduced motion | pass |
| TC-18 | AC8 — tooltip dòng quản trị hệ thống | positive | component | danh sách có tài khoản systemAdmin | focus ô thao tác của dòng đó | `tooltip` "Không thể thao tác trên tài khoản quản trị hệ thống" | frontend/src/features/access/__tests__/access.test.tsx::explains why the system admin row has no actions | pass |
| TC-19 | AC7 — Ant tắt hiệu ứng khi giảm chuyển động | a11y | unit | — | `buildTheme(tokens, true)` | token `motion` = false (mặc định true) | frontend/src/shared/ui/__tests__/theme.test.ts::turns animations off when the OS asks for reduced motion | pass |
| TC-20 | AC5 — toast khi tạo tài khoản | positive | component | msw: POST /accounts 201 | tạo tài khoản trong luồng vai trò + tài khoản | toast "Đã tạo tài khoản" | frontend/src/features/access/__tests__/access.test.tsx::manages roles and accounts | pass |
| TC-21 | AC1–AC3 — hành trình xoá có xác nhận + axe | positive | e2e | Chromium, API giả | Xoá → Esc → Xoá → xác nhận | Esc không gửi DELETE; xác nhận gửi 1 DELETE, toast; axe WCAG 2.1 AA sạch cho trang và hộp thoại | frontend/e2e/feedback.spec.ts::a role is deleted only after confirming, with a toast after | pass |
| TC-22 | AC6 — thanh chạy hiệu ứng khi không giảm chuyển động | positive | e2e | Chromium, `reducedMotion: 'no-preference'` | chuyển sang trang chậm | `animation-name` = `nav-progress` | frontend/e2e/feedback.spec.ts::the page-change bar moves | pass |
| TC-23 | AC2 — rời trang khi hộp thoại đang mở | state | unit | hộp thoại đang mở | trang mở nó bị gỡ (Back) | hộp thoại đóng, không gửi gì | frontend/src/shared/ui/__tests__/use-confirm.test.tsx::closes the dialog when the page that opened it goes away | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** ngưỡng 200 ms: ở 100 ms chưa có thanh, trước khi trang 600 ms tới thì có (TC-15); trang nhanh không có thanh (TC-16).
- [x] **Validation (Negative):** n/a — không có trường nhập mới.
- [x] **Security & Authorization:** n/a — không đổi quyền; nút vẫn ẩn/hiện như cũ, backend vẫn kiểm.
- [x] **State & Business Rules:** khoá cần xác nhận, mở khoá không (TC-09, TC-10).
- [x] **Concurrency & Idempotency:** bấm xác nhận hai lần chỉ gửi một request (TC-04).
- [x] **External Failures:** server trả lỗi → không có toast thành công, lỗi hiện ở trang (TC-05, TC-07, TC-14).

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
Kết quả 2026-12-11: 16 file, 73 test frontend pass (`npx vitest run`); 6 test Playwright pass (`npx playwright test`, chạy ở máy — không chạy trong CI, TASK-012 Q3).
`cd frontend && npx playwright test e2e/feedback.spec.ts`
`cd frontend && npx vitest run src/shared/ui src/features/organization src/features/access`
