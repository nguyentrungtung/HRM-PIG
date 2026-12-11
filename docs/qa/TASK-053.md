---
task: TASK-053
title: Thanh tải trang, chống bấm lặp, kéo-thả cây tổ chức, chế độ sáng/tối và màu menu
change: 
updated: 2026-12-11
---
# Test cases — TASK-053 Thanh tải trang, chống bấm lặp, kéo-thả cây tổ chức, chế độ sáng/tối và màu menu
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
| TC-01 | AC1 — đổi trang thì thanh hiện ngay | positive | unit | router 2 trang, chunk tức thì | bấm link sang trang B | `progressbar` "Đang tải trang" có ngay (không chờ 200 ms) | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows the bar as soon as the page changes | pass |
| TC-02 | AC2 — chờ dữ liệu đầu tiên | positive | unit | trang B có truy vấn trả lời sau 800 ms | sang trang B | ở 500 ms thanh vẫn còn; dữ liệu về → thanh tắt | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::keeps the bar until the new page has its first data | pass |
| TC-03 | AC2 — truy vấn lỗi | negative | unit | truy vấn trang B lỗi (không thử lại) | sang trang B | thanh tắt khi truy vấn lỗi, không treo | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::stops the bar when the first data fails | pass |
| TC-04 | AC3 — tối thiểu 300 ms | boundary | unit | đồng hồ giả; trang B không có truy vấn | sang trang B | ở 290 ms còn thanh; ở 310 ms tắt | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows the bar for at least 300 ms | pass |
| TC-05 | AC4 — lần mở app đầu tiên | negative | unit | render trang A lần đầu | — | không có thanh | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows nothing on the first page | pass |
| TC-06 | AC4 — tải lại nền / đổi query string | negative | unit | trang A đã có dữ liệu | refetch truy vấn; đổi `?q=` | không có thanh | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows nothing for a background refetch or a query string change | pass |
| TC-07 | AC1 — trình duyệt thật: thanh hiện và chạy | positive | e2e | Chromium, API giả, chunk không bị giữ | bấm menu sang trang khác | thanh xuất hiện, `animation-name` = `nav-progress` | frontend/e2e/feedback.spec.ts::the page-change bar moves | pass |
| TC-08 | AC5 — giảm chuyển động | a11y | e2e | `reducedMotion: 'reduce'` | đổi trang | `animation-name` = `none` | frontend/e2e/feedback.spec.ts::the page-change bar stands still when the OS asks for reduced motion | pass |
| TC-09 | AC6 — mở khoá: nút bận, 1 request | resilience | component | msw: POST unlock bị giữ tới khi test thả | bấm "Mở khoá" 2 lần | nút ở trạng thái loading; chỉ 1 POST; toast sau khi xong | frontend/src/features/access/__tests__/access.test.tsx::keeps the unlock button busy and sends once | pass |
| TC-10 | AC6 — gửi lại thư: chỉ nút dòng đó bận | resilience | component | 2 tài khoản PENDING, POST invite bị giữ tới khi test thả | bấm "Gửi lại thư mời" dòng 1 | nút dòng 1 bận; nút dòng 2 vẫn bật; 1 POST | frontend/src/features/access/__tests__/access.test.tsx::keeps only the clicked resend button busy | pass |
| TC-11 | AC7 — luật được ghi | positive | manual | — | đọc `frontend.md` §1 | có luật "Chống bấm lặp" và câu NavigationProgress mới | manual: luật là tài liệu, kiểm khi review | pass (manual 2026-12-11: `frontend.md` §1 "Page loading", "No double submits", §2 "Light and dark mode") |
| TC-12 | AC8 — kéo-thả có hỏi, xác nhận thì chuyển | positive | component | msw: POST move 200; quyền sửa | thả "Phòng Kế toán" lên "Phòng Kinh doanh" → xác nhận | hộp thoại "Chuyển … vào …?"; 1 POST move với parentId mới; toast "Đã chuyển …" | frontend/src/features/organization/__tests__/organization.test.tsx::moves a unit by drag and drop after confirming | pass |
| TC-13 | AC8 — huỷ thì không gửi | negative | component | như TC-12 | thả → Huỷ | 0 POST; cây giữ nguyên | frontend/src/features/organization/__tests__/organization.test.tsx::does not move a unit when the drop is cancelled | pass |
| TC-14 | AC8 — thả giữa = cùng cấp | positive | unit | cây 2 cấp | thả vào khe giữa hai con của A | parentId mới = A | frontend/src/features/organization/__tests__/organization.test.tsx::a drop between two units makes a sibling | pass |
| TC-15 | AC9 — không thả vào chính nó/nhánh con | negative | unit | cây 3 cấp | `dropParent` với đích là chính nó/nhánh con hoặc chỗ cũ | undefined (không có nơi chuyển hợp lệ) | frontend/src/features/organization/__tests__/organization.test.tsx::refuses a drop into the unit itself or its sub-units | pass |
| TC-16 | AC9 — server trả 422 | negative | component | msw: move 422 ORG_UNIT_INVALID_PARENT | thả → xác nhận | lỗi hiện ở trang, không toast | frontend/src/features/organization/__tests__/organization.test.tsx::shows the error and no toast when a drop is refused | pass |
| TC-18 | AC10 — nút "+" thêm con đúng đơn vị | positive | component | msw: POST unit 201 | bấm "+" ở "Phòng Kinh doanh" → nhập → lưu | POST với parentId = Phòng Kinh doanh; toast | frontend/src/features/organization/__tests__/organization.test.tsx::adds a sub-unit from the plus button on a row | pass |
| TC-19 | AC11 — bỏ link trùng breadcrumb | regression | component | hồ sơ nhân viên | mở trang | không có link "Danh sách nhân sự" trong phần đầu trang; breadcrumb "Nhân sự" có | frontend/src/features/employee/__tests__/employee.test.tsx::the profile header has no back link beside the breadcrumb | pass |
| TC-20 | AC12 — theo OS lần đầu | positive | unit | localStorage trống, OS tối | mở app | chế độ tối; `<html>` có `color-scheme: dark` | frontend/src/app/__tests__/color-mode.test.tsx::follows the OS colour scheme until the user chooses | pass |
| TC-21 | AC12 — nút đổi và nhớ | positive | unit | OS sáng | bấm nút đổi → render lại app | chế độ tối ngay; localStorage `layout:color-mode` = dark; lần sau vẫn tối; nút có `aria-pressed` | frontend/src/app/__tests__/color-mode.test.tsx::the header button switches and remembers the colour mode | pass |
| TC-22 | AC13 — axe ở chế độ tối | a11y | e2e | Chromium, `colorScheme: 'dark'`, API giả | mở trang chính | không vi phạm WCAG 2.1 AA | frontend/e2e/layout.spec.ts::the frame passes axe in dark mode | pass |
| TC-23 | AC14 — mục menu chọn rõ | a11y | unit + e2e | theme sáng và tối | buildTheme | Menu itemSelectedBg #1F6FEB, itemSelectedColor #FFFFFF ở cả hai | frontend/src/shared/ui/__tests__/theme.test.ts::the selected menu item is white on primary in both modes | pass |
| TC-24 | AC14 — vạch trái ở mục chọn | a11y | e2e | Chromium | mở trang Tổ chức | mục "Tổ chức" có nền #1F6FEB, chữ trắng, vạch trái 3 px; axe sạch | frontend/e2e/layout.spec.ts::the selected menu item stands out | pass |
| TC-25 | AC13 — trang có bảng + hộp thoại ở chế độ tối | a11y | e2e | Chromium, `colorScheme: 'dark'`, API giả | mở Vai trò, bấm Xoá | axe WCAG 2.1 AA sạch cho trang và hộp thoại (nút đỏ chữ tối 5,2:1) | frontend/e2e/feedback.spec.ts::a page with a table and a dialog passes axe in dark mode | pass |
| TC-26 | AC12 — theme tối dùng thuật toán tối + token tối | positive | unit | — | `buildTheme(darkTokens, { dark: true })` | `algorithm` = `darkAlgorithm`; nền surface #161B22 | frontend/src/shared/ui/__tests__/theme.test.ts::uses the dark algorithm and dark tokens in dark mode | pass |
| TC-27 | AC12 — trình duyệt chặn localStorage | resilience | unit | `getItem`/`setItem` ném lỗi, OS tối | mở app, bấm nút đổi | app vẫn chạy, theo OS; nút vẫn đổi chế độ (tới khi tải lại) | frontend/src/app/__tests__/color-mode.test.tsx::keeps working when the browser blocks storage | pass |
| TC-28 | AC3 — đích mới khi trang cũ còn tải | boundary | unit | đồng hồ giả; trang B tải 600 ms | sang B, ở 400 ms bấm sang C (tức thì) | thanh còn 290 ms sau khi C hiện; tắt ở 310 ms | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::restarts the minimum for a new page picked while another still loads | pass |
| TC-29 | AC2 — truy vấn của trang đã rời không giữ thanh | negative | unit | đồng hồ giả; trang B có truy vấn không bao giờ trả | sang B rồi sang C | thanh tắt sau 300 ms tối thiểu, không chờ truy vấn của B | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::does not wait for data a page left behind | pass |
| TC-30 | AC10 — nút "+" bằng bàn phím | a11y | component | quyền sửa | focus "+" ở "Kinh doanh", nhấn ↓ rồi Space | hộp thoại "Thêm đơn vị dưới …" mở; cây không nuốt phím | frontend/src/features/organization/__tests__/organization.test.tsx::opens the add dialog from the plus button with the keyboard | pass |
| TC-31 | AC13 — số trang đang chọn, tab đang chọn đọc được | a11y | unit | theme sáng và tối | buildTheme | Pagination/Tabs dùng màu link; tương phản với surface ≥ 4,5:1 ở cả hai | frontend/src/shared/ui/__tests__/theme.test.ts::the active page number and the selected tab are readable text in both modes | pass |
| TC-32 | AC9 — thả vào nhánh con trên trang | negative | component | msw: đếm POST move | thả "Hà Nội" vào con "Kinh doanh", rồi một lần thả hợp lệ | chỉ có hộp thoại của lần thả hợp lệ; 0 POST move | frontend/src/features/organization/__tests__/organization.test.tsx::asks nothing and sends nothing for a drop into a sub-unit | pass |
## Edge & negative cases checklist
- [x] **Boundaries (BVA):** tối thiểu 300 ms (TC-04, TC-28 — đồng hồ giả); dữ liệu về sau 800 ms (TC-02).
- [x] **Validation (Negative):** n/a — không có dữ liệu nhập.
- [x] **Security & Authorization:** n/a — trang Tổ chức chỉ dành cho quản trị hệ thống, không có vai trò chỉ xem (task §2 Q9); backend vẫn kiểm quyền.
- [x] **State & Business Rules:** thanh không hiện ở lần đầu, refetch, đổi query string (TC-05, TC-06); không thả vào nhánh con (TC-15, TC-32).
- [x] **Concurrency & Idempotency:** bấm 2 lần chỉ 1 request (TC-09); chỉ nút dòng được bấm bận (TC-10).
- [x] **External Failures:** truy vấn lỗi → thanh tắt (TC-03); truy vấn treo của trang đã rời không giữ thanh (TC-29); move 422 → lỗi, không toast (TC-16).

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd frontend && npx vitest run src/shared/ui src/app src/features/access src/features/organization src/features/employee` · `npx playwright test` (chạy ở máy, không chạy trong CI)
Kết quả 2026-12-11 (sau góp ý PR #22): `npx vitest run` 17 file, 96 test pass; `npx playwright test` 9 test pass.
