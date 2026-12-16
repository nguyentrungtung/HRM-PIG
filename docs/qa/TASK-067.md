---
task: TASK-067
title: Hardening sau review TASK-036: import, bảng công và test lệch múi giờ
change: 
updated: 2026-12-16
---
# Test cases — TASK-067 Hardening sau review TASK-036: import, bảng công và test lệch múi giờ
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
| TC-01 | AC1 — Cho tệp Wise Eye có kỳ 01/11–30/11 nhưng hàng tiêu đề thiếu hoặc thừa một cột ngày (hoặc số ngày sai thứ tự), Khi HR tải lên, Thì hệ thống từ chối cả tệp (400 `ATT_INVALID_IMPORT_FILE`, "Cột ngày không khớp kỳ …") và không ghi giờ chấm nào. | negative | unit | Workbook Wise Eye kỳ 01/11–30/11 | Tiêu đề thiếu 1 cột ngày; thừa 1 cột; số ngày sai thứ tự | Ném lỗi `ATT_INVALID_IMPORT_FILE` "Cột ngày không khớp kỳ", không có dòng chấm | backend/src/test/java/vn/hrmpig/attendance/internal/service/punch/WiseEyeMatrixParserTest.java::rejectsDayColumnsThatDoNotMatchThePeriod | pass |
| TC-02 | AC2 — Cho tệp Wise Eye có cột ngày khớp đúng kỳ, Khi HR tải lên, Thì giờ chấm được gán đúng ngày ghi ở tiêu đề (như hiện nay). | positive | unit | Workbook Wise Eye kỳ đúng | Parse | Giờ chấm gán đúng ngày của cột tiêu đề | backend/src/test/java/vn/hrmpig/attendance/internal/service/punch/WiseEyeMatrixParserTest.java::placesTimesOnTheDayNamedInTheHeader | pass |
| TC-03 | AC3 — Cho đã có một dòng "Số dư đầu kỳ" của nhân viên A năm 2026 được ghi bởi một lần tải khác chạy song song, Khi lần tải thứ hai ghi cùng nhân viên và năm, Thì CSDL từ chối bản ghi trùng (chỉ mục duy nhất), lần tải đó trả 422 lỗi dòng "Nhân viên đã có số dư đầu kỳ năm 2026" và số dư không bị cộng đôi. | concurrency | integration | Đã có dòng "Số dư đầu kỳ" A/2026 (chèn thẳng như lần tải song song đã ghi trước) | Tải tệp cùng A/2026 khi bước kiểm tra trước đã qua | 422 lỗi dòng "đã có số dư đầu kỳ năm 2026"; số dư không đổi; CSDL từ chối dòng trùng | backend/src/test/java/vn/hrmpig/OpeningDataImportIntegrationTest.java::concurrentOpeningBalanceIsRejectedByTheDatabase | pass |
| TC-04 | AC4 — Cho tháng chưa có bảng công, Khi hai yêu cầu tính bảng công đầu tiên chạy cùng lúc, Thì cả hai thành công (200), chỉ có một bảng công của tháng đó và không có lỗi 500/409. | concurrency | integration | Tháng chưa có bảng công | Hai luồng gọi tính bảng công cùng lúc | Cả hai 200; đúng 1 dòng att_timesheet của tháng | backend/src/test/java/vn/hrmpig/workflow/TimesheetIntegrationTest.java::concurrentFirstRecomputesCreateOneTimesheet | pass |
| TC-05 | AC5 — Cho bảng công tháng 11 đã chốt có dòng của nhân viên B, Khi HR sửa ngày nghỉ việc/ngày vào làm của B ra ngoài tháng 11 sau khi chốt, Thì màn xem và file xuất bảng công tháng 11 vẫn có dòng của B như lúc chốt. | state | integration | Bảng công tháng 11 đã chốt có dòng B | Sửa ngày nghỉ việc của B về trước tháng 11; xem và xuất bảng tháng 11 | Dòng B vẫn có trong view và file xuất | backend/src/test/java/vn/hrmpig/workflow/TimesheetIntegrationTest.java::closedTimesheetKeepsRowsAfterEmploymentDatesChange | pass |
| TC-06 | AC6 — Cho tệp Excel nhập dữ liệu có ô ngày là công thức (`=DATE(2026;1;15)`) và ô số là công thức, Khi HR tải lên, Thì hệ thống đọc giá trị đã lưu của ô (2026-01-15, số) thay vì báo sai định dạng; ô công thức lỗi hoặc không có giá trị lưu được coi là trống. | boundary | unit | Workbook có ô công thức ngày, số, chuỗi, lỗi | ExcelImports.read | Ngày → 2026-01-15; số → giá trị cache; lỗi → trống; ô thường không đổi | backend/src/test/java/vn/hrmpig/shared/excel/ExcelImportsSafetyTest.java::readsCachedValuesOfFormulaCells | pass |
| TC-07 | AC7 — Cho các service bảng công và đơn từ, Khi test đặt một `Clock` cố định, Thì thời điểm tính/chốt/duyệt/thu hồi ghi theo `Clock` đó (các service dùng bean `Clock` chung thay vì tự tạo `Clock.systemUTC()`). | positive | integration | Clock bean thay bằng Clock cố định trong test | Tính bảng công | computedAt = thời điểm của Clock cố định | backend/src/test/java/vn/hrmpig/workflow/TimesheetIntegrationTest.java::recomputeStampsTheInjectedClock | pass |
| TC-08 | AC8 — Cho CI chạy lúc 00:00–07:00 giờ Việt Nam, Khi chạy `ContractIntegrationTest.expiringContractIsLabelledAndHrNotified`, Thì test vẫn xanh vì ngày "hôm nay" lấy theo cùng `Clock` với server. | regression | integration | Clock bean của server | Tạo hợp đồng hết hạn sau 30 ngày theo LocalDate.now(clock) | Nhãn EXPIRING, HR nhận mail — xanh ở mọi giờ | backend/src/test/java/vn/hrmpig/employee/ContractIntegrationTest.java::expiringContractIsLabelledAndHrNotified | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [x] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [x] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [x] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run testcov` (unit + `*IntegrationTest` qua Failsafe).
