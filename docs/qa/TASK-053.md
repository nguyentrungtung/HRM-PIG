---
task: TASK-053
title: Thanh tải trang luôn chạy khi đổi trang và chống bấm lặp nút gửi
change: 
updated: 2026-12-11
---
# Test cases — TASK-053 Thanh tải trang luôn chạy khi đổi trang và chống bấm lặp nút gửi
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
| TC-01 | AC1 — đổi trang thì thanh hiện ngay | positive | unit | router 2 trang, chunk tức thì | bấm link sang trang B | `progressbar` "Đang tải trang" có ngay (không chờ 200 ms) | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows the bar as soon as the page changes | todo |
| TC-02 | AC2 — chờ dữ liệu đầu tiên | positive | unit | trang B có truy vấn trả lời sau 800 ms | sang trang B | ở 500 ms thanh vẫn còn; dữ liệu về → thanh tắt | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::keeps the bar until the new page has its first data | todo |
| TC-03 | AC2 — truy vấn lỗi | negative | unit | truy vấn trang B lỗi (không thử lại) | sang trang B | thanh tắt khi truy vấn lỗi, không treo | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::stops the bar when the first data fails | todo |
| TC-04 | AC3 — tối thiểu 300 ms | boundary | unit | trang B không có truy vấn | sang trang B | ở 200 ms còn thanh; sau 300 ms tắt | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows the bar for at least 300 ms | todo |
| TC-05 | AC4 — lần mở app đầu tiên | negative | unit | render trang A lần đầu | — | không có thanh | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows nothing on the first page | todo |
| TC-06 | AC4 — tải lại nền / đổi query string | negative | unit | trang A đã có dữ liệu | refetch truy vấn; đổi `?q=` | không có thanh | frontend/src/shared/ui/__tests__/navigation-progress.test.tsx::shows nothing for a background refetch or a query string change | todo |
| TC-07 | AC1 — trình duyệt thật: thanh hiện và chạy | positive | e2e | Chromium, API giả, chunk không bị giữ | bấm menu sang trang khác | thanh xuất hiện, `animation-name` = `nav-progress` | frontend/e2e/feedback.spec.ts::the page-change bar moves | todo |
| TC-08 | AC5 — giảm chuyển động | a11y | e2e | `reducedMotion: 'reduce'` | đổi trang | `animation-name` = `none` | frontend/e2e/feedback.spec.ts::the page-change bar stands still when the OS asks for reduced motion | todo |
| TC-09 | AC6 — mở khoá: nút bận, 1 request | resilience | component | msw: POST unlock chậm 300 ms | bấm "Mở khoá" 2 lần | nút ở trạng thái loading; chỉ 1 POST; toast sau khi xong | frontend/src/features/access/__tests__/access.test.tsx::keeps the unlock button busy and sends once | todo |
| TC-10 | AC6 — gửi lại thư: chỉ nút dòng đó bận | resilience | component | 2 tài khoản PENDING, POST invite chậm | bấm "Gửi lại thư mời" dòng 1 | nút dòng 1 bận; nút dòng 2 vẫn bật; 1 POST | frontend/src/features/access/__tests__/access.test.tsx::keeps only the clicked resend button busy | todo |
| TC-11 | AC7 — luật được ghi | positive | manual | — | đọc `frontend.md` §1 | có luật "Chống bấm lặp" và câu NavigationProgress mới | manual: luật là tài liệu, kiểm khi review | todo |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** tối thiểu 300 ms (TC-04); dữ liệu về sau 800 ms (TC-02).
- [ ] **Validation (Negative):** n/a — không có dữ liệu nhập.
- [ ] **Security & Authorization:** n/a — không đổi quyền; nút ẩn theo quyền như cũ.
- [ ] **State & Business Rules:** thanh không hiện ở lần đầu, refetch, đổi query string (TC-05, TC-06).
- [ ] **Concurrency & Idempotency:** bấm 2 lần chỉ 1 request (TC-09); chỉ nút dòng được bấm bận (TC-10).
- [ ] **External Failures:** truy vấn lỗi → thanh tắt (TC-03).

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`cd frontend && npx vitest run src/shared/ui src/features/access` · `npx playwright test e2e/feedback.spec.ts` (chạy ở máy, không chạy trong CI)
