---
task: TASK-034
title: Chấm công trên web (IP/GPS) + Nhập file máy chấm công
change: 
updated: 2026-12-12
---
# Test cases — TASK-034 Chấm công trên web (IP/GPS) + Nhập file máy chấm công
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
| TC-01 | AC1 — Given tôi ở mạng văn phòng chi nhánh Hà Nội When tôi bấm Chấm công lúc 07:58 Then hệ thống ghi lượt 07:58 và hiển thị "Đã chấm công 07:58" | positive | integration | Nhân viên thuộc đơn vị có cấu hình CIDR khớp IP request (hoặc GPS trong bán kính) và ca Hành chính | `POST /attendance/punches` kèm IP/GPS hợp lệ; test UI bấm nút "Chấm công" | 201 trả về lượt chấm nguồn `WEB`, UI hiển thị "Đã chấm công HH:mm" và cập nhật danh sách lượt hôm nay | `backend/src/test/java/vn/hrmpig/attendance/AttendancePunchIntegrationTest.java::webPunchWithinAllowedCidrAndGpsAndInheritanceAndMyCalendar`, `frontend/src/features/attendance/__tests__/attendance-punch.test.tsx::records a web punch and displays the punched time and calendar (AC1, AC3)` | pass |
| TC-02 | AC1/BR-18 — Given nhân viên ở trong bán kính GPS cấu hình (IP ngoài mạng) When bấm Chấm công Then hệ thống ghi lượt thành công | positive | unit + integration | Đơn vị cấu hình `latitude`, `longitude`, `radiusMeters` | `LocationMatcher.matches` + `POST /attendance/punches` với toạ độ trong bán kính | Trả về 201 và lưu toạ độ lượt chấm | `backend/src/test/java/vn/hrmpig/attendance/internal/service/punch/LocationMatcherTest.java::matchesGpsWithinRadius`, `backend/src/test/java/vn/hrmpig/attendance/AttendancePunchIntegrationTest.java::webPunchWithinAllowedCidrAndGpsAndInheritanceAndMyCalendar` | pass |
| TC-03 | AC2 — Given tôi ở ngoài vùng cho phép When tôi bấm Chấm công Then hệ thống từ chối và hiển thị nút "Gửi đơn giải trình" (negative) | negative | integration + ui | Đơn vị ngoài IP CIDR và ngoài bán kính GPS, hoặc chưa cấu hình vùng | `POST /attendance/punches` với IP/GPS ngoài vùng | 422 `ATT_OUTSIDE_ALLOWED_AREA`; UI hiển thị thông báo lỗi kèm nút "Gửi đơn giải trình" điều hướng tới `/requests` | `backend/src/test/java/vn/hrmpig/attendance/AttendancePunchIntegrationTest.java::webPunchWithinAllowedCidrAndGpsAndInheritanceAndMyCalendar`, `frontend/src/features/attendance/__tests__/attendance-punch.test.tsx::shows explanation request button when outside allowed IP/GPS area (AC2)` | pass |
| TC-04 | AC3 — Given tôi đã chấm công trong tháng When tôi mở "Công của tôi" Then thấy lượt chấm và công từng ngày của mình | positive | integration + ui | Nhân viên có các lượt vào/ra, ngày thiếu lượt ra, ngày đi muộn vượt dung sai | `GET /attendance/my-calendar?month=YYYY-MM` và mở trang `/my-attendance` | Ngày đủ vào & ra = 1 công + phút đi muộn/về sớm; ngày thiếu lượt = 0 công; hiển thị đủ các lượt chấm | `backend/src/test/java/vn/hrmpig/attendance/AttendancePunchIntegrationTest.java::webPunchWithinAllowedCidrAndGpsAndInheritanceAndMyCalendar`, `frontend/src/features/attendance/__tests__/attendance-punch.test.tsx::records a web punch and displays the punched time and calendar (AC1, AC3)` | pass |
| TC-05 | AC4 — Given đã khai báo cột "Mã CC" và "Thời gian" When tôi tải file 3.000 dòng hợp lệ Then hệ thống ghi 3.000 lượt chấm và báo kết quả | positive | integration | Có mẫu khai báo cột + 30 nhân viên × 100 lượt trong file `.xlsx`/`.csv` | `POST /companies/{companyId}/attendance-imports` với file 3.000 dòng | 200 trả về `insertedCount=3000`, `skippedDuplicates=0`, `errorCount=0` | `backend/src/test/java/vn/hrmpig/attendance/AttendanceImportIntegrationTest.java::imports3000ValidRowsFromXlsxAndSkipsDuplicatesOnReimport` | pass |
| TC-06 | AC5 — Given file có 10 dòng mã chấm công không khớp nhân viên When tôi tải lên Then các dòng khớp vẫn được ghi và 10 dòng hiện trong danh sách lỗi (negative) | negative | integration + ui | File có 5 dòng hợp lệ + 10 dòng mã lạ (và test fallback `attendance_code` → `code`) | Upload file qua API & UI trang `/attendance-imports` | `insertedCount=5`, `errorCount=10`, danh sách lỗi ghi rõ số dòng & mã chấm công; UI hiện bảng lỗi | `backend/src/test/java/vn/hrmpig/attendance/AttendanceImportIntegrationTest.java::recordsValidRowsFromCsvWithFallbackCodeAndReturns10UnmatchedErrors`, `frontend/src/features/attendance/__tests__/attendance-punch.test.tsx::uploads a timekeeper file and displays summary and error rows (AC4, AC5)` | pass |
| TC-07 | AC6 — Given file chứa lượt đã nhập trước đó When tôi tải lại Then không tạo lượt trùng | idempotency | integration | File đã được import ở lần 1 | Upload lại chính file đó lần 2 | `insertedCount=0`, `skippedDuplicates=N`, tổng số dòng trong `att_punch` không đổi | `backend/src/test/java/vn/hrmpig/attendance/AttendanceImportIntegrationTest.java::imports3000ValidRowsFromXlsxAndSkipsDuplicatesOnReimport` | pass |
| TC-08 | Boundary — Cấu hình vùng chấm công kế thừa từ đơn vị cha, CIDR không hợp lệ hoặc bán kính ngoài `[10, 10000]` | boundary | unit + integration | Đơn vị con không có cấu hình riêng, đơn vị cha có cấu hình | Test resolver kế thừa + gửi CIDR sai / bán kính 0 hoặc 10001 | Kế thừa đúng từ cha gần nhất; cấu hình sai bị từ chối 400 | `backend/src/test/java/vn/hrmpig/attendance/internal/service/punch/LocationMatcherTest.java::rejectsInvalidCidrAndOutOfRangeRadius`, `backend/src/test/java/vn/hrmpig/attendance/AttendancePunchIntegrationTest.java::webPunchWithinAllowedCidrAndGpsAndInheritanceAndMyCalendar` | pass |
| TC-09 | Security — Chưa đăng nhập (401), thiếu quyền `ATTENDANCE:UPDATE` (403), hoặc thao tác chéo công ty | security | integration | 2 công ty A và B tách biệt | Gọi API cấu hình/import công ty B bằng quyền công ty A | Bị chặn 401/403/404 theo RLS và `AttendanceGuard` | `backend/src/test/java/vn/hrmpig/attendance/AttendancePunchIntegrationTest.java::enforcesCompanyAuthorizationAndTenantIsolation` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Khoảng bán kính `10..10000` m, toạ độ `-90..90` / `-180..180`, file 3.000 dòng + giới hạn 20 MB, cắt khoảng trắng mã chấm công.
- [x] **Validation (Negative):** CIDR sai định dạng, file không phải `.xlsx`/`.csv`, cột khai báo không tồn tại trong file, ngày giờ sai format.
- [x] **Security & Authorization:** 401 khi chưa đăng nhập, 403 khi thiếu `ATTENDANCE:UPDATE`/`VIEW`, RLS cô lập dữ liệu giữa công ty A và B.
- [x] **State & Business Rules:** Chưa cấu hình vùng chấm công ở chi nhánh thì từ chối chấm web (`ATT_OUTSIDE_ALLOWED_AREA`); ca qua đêm gán đúng `work_date` qua `AttendanceFacade.resolvePunchWorkDate`.
- [x] **Concurrency & Idempotency:** Unique constraint `(company_id, employee_id, punched_at)` + `ON CONFLICT DO NOTHING` chống trùng khi nhập lại file hoặc bấm trùng giây.
- [x] **External Failures:** N/A — không gọi dịch vụ ngoài (chấm công web & đọc file xử lý nội bộ).

## Run
`.agent/scripts/kit-run testcov` (bao gồm `AttendancePunchIntegrationTest`, `AttendanceImportIntegrationTest`, `LocationMatcherTest`, `attendance-punch.test.tsx`).
