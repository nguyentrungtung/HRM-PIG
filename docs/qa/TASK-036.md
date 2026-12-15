---
task: TASK-036
title: Lập, chốt và mở khoá bảng công tháng + Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép
change: 
updated: 2026-12-15
---
# Test cases — TASK-036 Lập, chốt và mở khoá bảng công tháng + Nhập dữ liệu đầu kỳ: hợp đồng và quỹ phép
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
| TC-01 | AC1 — When tôi lập bảng công tháng 3/2027 có 31 ngày, 8 ngày nghỉ tuần, không ngày lễ Then công chuẩn tháng là 23 | positive | unit | Lịch T2–T6 (nghỉ T7, CN), tháng 3/2027 | standardWorkdays | 23 | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::standardDaysMarch2027 | todo |
| TC-02 | AC2 — When lập bảng công mà ngày 05/03 nhân viên X có giờ vào nhưng không có giờ ra và không có đơn giải trình Then ngày 05/03 của X là 0 công, ký hiệu `KR` và được đánh dấu "thiếu dữ liệu" | negative | unit | Ca 08:30–17:30, chỉ lượt 08:20 | DayEvaluator | 0 công, KR, missing=true | backend/src/test/java/vn/hrmpig/attendance/DayEvaluatorTest::onlyInPunchIsMissingOut | todo |
| TC-03 | AC3 — When tôi mở khoá bảng công tháng 3 đã chốt mà không nhập lý do Then hệ thống không cho mở khoá (negative) | negative | integration | Kỳ CLOSED | POST reopen lý do rỗng | 422, vẫn CLOSED | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::reopenRequiresReason | todo |
| TC-04 | AC4 — When nhân viên chấm công bổ sung hoặc gửi đơn cho ngày 05/03 thuộc bảng công tháng 3 đã chốt Then hệ thống từ chối (negative) | negative | integration | Kỳ 03/2027 CLOSED | web punch / nhập file / gửi đơn ngày 05/03 | 409 / bị từ chối | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::closedPeriodRejectsPunchAndRequest | todo |
| TC-05 | AC5 — When tôi tải file quỹ phép đầu kỳ hợp lệ 200 dòng cho 200 nhân viên đã có hồ sơ Then 200 quỹ phép được ghi với điều chỉnh "Số dư đầu kỳ" | positive | integration | 200 NV | file quỹ phép 200 dòng | 200 lv_adjustment 'Số dư đầu kỳ' | backend/src/test/java/vn/hrmpig/leave/OpeningLeaveImportIntegrationTest::imports200Balances | todo |
| TC-06 | AC6 — When tôi tải file hợp đồng có 1 dòng mã nhân viên không tồn tại Then không dòng nào được ghi và tôi nhận file lỗi chỉ đúng dòng đó (negative) | negative | integration | 1 mã NV sai | file hợp đồng | 0 dòng ghi, file lỗi đúng dòng | backend/src/test/java/vn/hrmpig/employee/OpeningContractImportIntegrationTest::allOrNothing | todo |
| TC-07 | AC7 — When tôi nhập file `T11.26.xlsx` bằng mẫu "Wise Eye On 39" Then mỗi giờ `HH:mm` ở dòng Vào/Ra thành một lượt chấm đúng ngày 11/2026 của nhân viên có mã chấm công tương ứng, `Off`/`V`/ô rỗng không tạo lượt chấm, dòng phòng ban và chú thích bị bỏ qua | positive | unit | Bản rút gọn T11.26.xlsx (mã giả) | WiseEyeMatrixParser | giờ→lượt chấm đúng ngày; Off/V/rỗng/dòng phòng ban bỏ | backend/src/test/java/vn/hrmpig/attendance/WiseEyeMatrixParserTest::parsesNovember | todo |
| TC-08 | AC8 — When tôi nhập một file Wise Eye tháng 31 ngày (`T10.26.xlsx`) Then đọc đủ 31 ngày và số liệu máy (ngày công, vào trễ lần/phút, ra sớm lần/phút) được lưu để đối chiếu | boundary | unit | Bản rút gọn T10.26.xlsx 31 ngày | parser | 31 ngày + số liệu máy đúng cột | backend/src/test/java/vn/hrmpig/attendance/WiseEyeMatrixParserTest::parses31DayMonthSummary | todo |
| TC-09 | AC9 — When tôi nhập lại cùng file lần hai Then không lượt chấm nào bị ghi trùng và lịch sử nhập ghi đúng số dòng trùng | positive | integration | Đã nhập 1 lần | nhập lại cùng file | inserted 0, skipped = tổng | backend/src/test/java/vn/hrmpig/attendance/WiseEyeImportIntegrationTest::reimportIsIdempotent | todo |
| TC-10 | AC10 —  When file Wise Eye có mã chấm công không gắn nhân viên nào Then dòng đó được báo lỗi kèm mã, các nhân viên khác vẫn được nhập | negative | integration | 1 mã không gắn NV | nhập | 1 lỗi kèm mã, NV khác vẫn ghi | backend/src/test/java/vn/hrmpig/attendance/WiseEyeImportIntegrationTest::unknownCodeReported | todo |
| TC-11 | AC11 —  When quy tắc có ngưỡng muộn `[10]`, ca 08:30–17:30, miễn 0 phút và nhân viên vào 08:35, 08:45, 08:39 trong ba ngày Then tổng hợp tháng: muộn < 10 phút 2 lần, muộn ≥ 10 phút 1 lần, tổng phút muộn 29 | boundary | unit | buckets [10], vào 08:35/08:45/08:39 | DayEvaluator + tổng tháng | <10: 2, ≥10: 1, 29 phút | backend/src/test/java/vn/hrmpig/attendance/DayEvaluatorTest::lateBuckets | todo |
| TC-12 | AC12 —  When ca kết thúc 17:30, nhân viên ra 17:10 một ngày và 18:00 ngày khác Then tổng phút về sớm 20 và tổng phút về muộn 30 | positive | unit | ra 17:10 và 18:00 | tổng | sớm 20, về muộn 30 | backend/src/test/java/vn/hrmpig/attendance/DayEvaluatorTest::earlyAndLateStay | todo |
| TC-13 | AC13 —  When nhân viên chỉ có một lượt chấm 17:42 trong ca 08:30–17:30 Then lượt đó được coi là giờ ra, ngày ký hiệu `KV` (thiếu giờ vào), 0 công, "thiếu dữ liệu" | boundary | unit | một lượt 17:42 | DayEvaluator | KV, 0 công, missing | backend/src/test/java/vn/hrmpig/attendance/DayEvaluatorTest::singleAfternoonPunchIsOut | todo |
| TC-14 | AC14 —  When ngày đó nhân viên có đơn Công tác (hoặc Nghỉ phép năm, Nghỉ chế độ "Ốm đau") đã duyệt và không có lượt chấm Then ngày ký hiệu `CT` (hoặc `P`, `Ô`), không tính vắng | positive | unit | đơn CT/P/Ô duyệt, không chấm | DayEvaluator | CT/P/Ô, không V | backend/src/test/java/vn/hrmpig/attendance/DayEvaluatorTest::approvedRequestsCoverDay | todo |
| TC-15 | AC15 —  When đơn giải trình cho ngày `KR` được duyệt (dù đơn mang nhãn "Vượt hạn mức") Then sau khi tính lại ngày đó đủ công; When đơn bị từ chối Then ngày giữ `KR` | state | integration | ngày KR + đơn giải trình vượt hạn mức | duyệt / từ chối rồi tính lại | X / KR | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::explanationFollowsFinalDecision | todo |
| TC-16 | AC16 —  When công ty đặt hạn mức 3 đơn "Đi muộn/về sớm"/tháng và nhân viên gửi đơn thứ 4 trong tháng Then đơn vẫn được tạo, mang nhãn "Vượt hạn mức (4/3)" mà người duyệt thấy trong danh sách và chi tiết đơn | positive | integration | hạn mức 3/tháng | gửi đơn thứ 4 | tạo được, quota 4/3 | backend/src/test/java/vn/hrmpig/workflow/RequestQuotaIntegrationTest::fourthRequestTaggedOverQuota | todo |
| TC-17 | AC17 —  When HR sửa tay ngày công mà không nhập lý do Then bị từ chối (negative); When có lý do Then giá trị sửa tay được giữ sau khi tính lại và ghi nhật ký | negative | integration | Kỳ DRAFT | sửa tay thiếu lý do; có lý do rồi tính lại | 422; giá trị giữ + audit | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::manualEditNeedsReasonAndSurvivesRecompute | todo |
| TC-18 | AC18 —  When HR tích "Áp dụng phép" cho một ngày `V` rồi chốt bảng công Then ngày thành `P`, quỹ phép năm của nhân viên giảm 1 ngày; When quỹ không đủ Then không cho tích (negative) | state | integration | ngày V, quỹ 5 / quỹ 0 | tích áp dụng phép, chốt | P, quỹ 4; quỹ 0 → 422 | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::applyLeaveDeductsOnClose | todo |
| TC-19 | AC19 —  When nhân viên xem bảng công tháng đã chốt Then chỉ thấy dòng của mình, kèm bảng chú thích ký hiệu; When xem kỳ chưa chốt Then thấy bản tạm có nhãn "Tạm tính" | security | integration | 2 NV, kỳ CLOSED / DRAFT | GET /me/timesheets | chỉ dòng mình + chú thích; nhãn Tạm tính | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::employeeSeesOnlyOwnRow | todo |
| TC-20 | AC20 —  When nhân viên vào làm ngày 16/11 Then các ngày 01–15/11 hiện "—", không tính vắng, công chuẩn cá nhân chỉ tính từ 16/11 | boundary | unit | vào làm 16/11 | DayEvaluator + công chuẩn | 01–15 '—', không V | backend/src/test/java/vn/hrmpig/attendance/DayEvaluatorTest::outsideEmploymentNotAbsent | todo |
| TC-21 | AC21 —  When HR bấm "Tính thử" với quy tắc ngưỡng muộn mới Then thấy kết quả tháng chọn theo quy tắc mới mà bảng tạm không đổi | positive | integration | Kỳ DRAFT | POST preview quy tắc mới | kết quả mới, bảng tạm không đổi | backend/src/test/java/vn/hrmpig/attendance/TimesheetServiceIntegrationTest::previewDoesNotPersist | todo |
| TC-22 | AC22 —  When tôi xuất Excel bảng công Then file có ô ký hiệu từng ngày, cột tổng hợp và phần chú thích ký hiệu ở cuối | positive | integration | Kỳ có dữ liệu | GET export.xlsx | ký hiệu ngày, cột tổng, chú thích | backend/src/test/java/vn/hrmpig/attendance/TimesheetExportTest::exportHasLegend | todo |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run test` rồi `.agent/scripts/kit-run testcov` (Failsafe `*IntegrationTest`).
Dữ liệu kiểm thử: bản rút gọn các file Wise Eye thật, **thay mã và tên nhân viên bằng giá trị giả** (không commit file gốc có tên người thật).
