---
task: TASK-062
title: Ra soat form nhap lieu, trinh soan thao TipTap va bo sung du lieu mau
change: 
updated: 2026-12-14
---
# Test cases — TASK-062 Ra soat form nhap lieu, trinh soan thao TipTap va bo sung du lieu mau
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
| TC-01 | AC1 — trường DATE/DATE_RANGE của đơn dùng DatePicker/RangePicker | positive | component | loại đơn có trường DATE, DATE_RANGE | chọn ngày, chọn khoảng ngày, gửi | body gửi `2026-12-01` và `2026-12-01/2026-12-03` | frontend/src/features/workflow/__tests__/requests.test.tsx | todo |
| TC-02 | AC2 — form ca/phân ca/lịch/tài sản không còn input date/time thô | positive | component | mở từng form | kiểm tra ô ngày/giờ | là picker của antd; phân ca có 1 RangePicker | frontend/src/features/attendance/__tests__/attendance.test.tsx; frontend/src/features/asset/__tests__/asset.test.tsx | todo |
| TC-03 | AC3 — ngày kết thúc trước ngày bắt đầu | negative | unit + component | `endNotBefore` | kết thúc < bắt đầu; bằng nhau; sau | lỗi hiện dưới ô, không gọi API; bằng/sau thì hợp lệ | frontend/src/shared/ui/__tests__/formRules.test.ts; frontend/src/features/employee/__tests__/contracts.test.tsx | todo |
| TC-04 | AC4 — ô bắt buộc có dấu *, có tooltip, lỗi hiện trước khi gửi | negative | component | form hợp đồng, tài sản, tài khoản | bỏ trống ô bắt buộc, nhập email/điện thoại sai, vượt độ dài | dấu * hiện; tooltip (?) hiện; lỗi đúng chữ i18n, không gọi API | frontend/src/shared/ui/__tests__/formRules.test.ts; frontend/src/features/access/__tests__/access.test.tsx | todo |
| TC-05 | AC5 — trình soạn thảo lưu và hiện lại định dạng | positive | component | ghi chú hợp đồng | gõ chữ đậm + danh sách, lưu, mở lại | HTML gửi lên có `<strong>`, `<ul>`; xem lại hiện đúng; HTML rỗng → không gửi | frontend/src/shared/ui/__tests__/RichTextEditor.test.tsx | todo |
| TC-06 | AC6 — lọc HTML độc ở backend | security | unit + integration | — | `<script>`, `<img onerror>`, `<a href="javascript:">`, thẻ hợp lệ | phần độc bị bỏ, thẻ cho phép giữ nguyên, liên kết có `rel=noopener` | backend/src/test/java/vn/hrmpig/shared/text/HtmlSanitizerTest.java; backend/src/test/java/vn/hrmpig/employee/ContractIntegrationTest.java | todo |
| TC-07 | AC6 — giới hạn độ dài HTML | boundary | integration | — | HTML 5000 và 5001 ký tự | 5000 lưu được; 5001 bị từ chối 400/422 | backend/src/test/java/vn/hrmpig/workflow/RequestSubmitIntegrationTest.java | todo |
| TC-08 | AC7 — seed tạo đủ dữ liệu mẫu mới | positive | integration | DB trống, seed bật | chạy seed | có quỹ phép, chấm công 2 tháng, đơn 4 trạng thái, thư mục + tài liệu | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java | todo |
| TC-09 | AC8 — seed không chạy lại khi đã có dữ liệu | resilience | integration | đã seed 1 lần | chạy seed lần 2 | số bản ghi không đổi | backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java | todo |
| TC-10 | AC2/AC4 — rà thủ công toàn bộ form trên app chạy thật | regression | manual | container dev | mở từng form ở mọi module | không còn ô sai kiểu, dấu * và tooltip đúng | manual — rà giao diện, không tự động hoá hết được | todo |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
`.agent/scripts/kit-run testcov` (backend `mvn verify` + frontend `c8 npm test`).
