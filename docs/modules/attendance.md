---
title: Module attendance
category: reference         # tutorial | how-to | reference | explanation (Diataxis)
status: approved
owner: TASK-034
updated: 2026-12-18
---
# Module attendance

## Purpose and scope
Quản lý cấu hình ca làm, ngày nghỉ hằng tuần, ngày lễ, gán ca (`TASK-032`), vùng chấm công IP/GPS theo đơn vị/chi nhánh, chấm công trên web + lịch "Công của tôi" và nhập file máy chấm công `.xlsx`/`.csv` theo mẫu khai báo cột (`TASK-034`; US-19, US-20, US-21, BR-14, BR-15, BR-16, BR-18). Bảng công tháng/chốt kỳ (`TASK-036`) sẽ bổ sung ở task kế tiếp.

## Where it lives
| Part | Location |
|---|---|
| Code | `backend/src/main/java/vn/hrmpig/attendance/` |
| UI | `frontend/src/features/attendance/` (`/shifts`, `/my-attendance`, `/attendance-imports`) |
| Migrations | `V202612121030__attendance_schedules.sql`, `V202612122200__attendance_punches_and_import.sql`, `V202612162110__document_mandatory_and_attendance_location_purge.sql` |
| Tests | `ShiftScheduleResolverTest`, `WorkCalendarCalculatorTest`, `LocationMatcherTest`, `AttendanceDevSeedTest`, `AttendanceScheduleIntegrationTest`, `AttendancePunchIntegrationTest`, `AttendanceImportIntegrationTest`, `PunchLocationPurgeIntegrationTest`, `DevSeedIntegrationTest`, `attendance.test.tsx`, `attendance-punch.test.tsx`; ca kiểm thử [TASK-082](../qa/TASK-082.md) |

## Data
- `att_shift`: ca làm theo công ty `(company_id, lower(name))` unique, `start_time <> end_time`, `break_minutes 0..720`, `late_grace_minutes` và `early_leave_grace_minutes 0..120`, khoá lạc quan `@Version`. Không cho xoá ca đang có bản ghi trong `att_shift_assignment` (`409 ATT_SHIFT_IN_USE`).
- `att_holiday`: ngày lễ theo công ty (`(company_id, holiday_date)` unique).
- `att_shift_assignment`: gán ca cho `UNIT` hoặc `EMPLOYEE` trên `[from_date, to_date]` (`to_date` null = vô thời hạn), bảo vệ không chồng ngày ở cả tầng ứng dụng (dưới khoá dòng công ty) và DB (PostgreSQL GiST `EXCLUDE USING gist` trên `unit_id`/`employee_id` và `daterange`).
- `att_location`: cấu hình vùng chấm công theo đơn vị/chi nhánh (`unit_id` unique, `allowed_cidrs text[]`, `latitude`, `longitude`, `radius_meters 10..10000`).
- `att_import_mapping`: mẫu khai báo cột file máy chấm công theo công ty (`(company_id, lower(name))` unique, `time_mode` `SINGLE` | `SPLIT`, `header_row >= 1`).
- `att_import_batch`: nhật ký các lần nhập file máy chấm công (`total_rows`, `inserted_count`, `skipped_duplicates`, `error_count`).
- `att_punch`: lượt chấm công (`employee_id`, `punched_at`, `work_date`, `source` `WEB` | `FILE`, `client_ip`, `latitude`, `longitude`, `import_batch_id`), unique `(company_id, employee_id, punched_at)` chống trùng lượt.
- Ngày nghỉ hằng tuần lưu tại `org_company.weekly_days_off` (`smallint[]` ISO `1..7`).
- Tất cả các bảng `att_*` bật RLS theo `app_company_visible(group_id, company_id)`; chi tiết ở [data-model.md](../architecture/data-model.md).

## API and permissions
- Đặc tả OpenAPI 3.1: tag `attendance` trong [openapi.yaml](../api/openapi.yaml):
  - `GET/POST /companies/{companyId}/shifts`, `PUT/DELETE /shifts/{id}`
  - `GET/PUT /companies/{companyId}/work-schedule`
  - `GET/POST /companies/{companyId}/holidays`, `PUT/DELETE /holidays/{id}`
  - `GET/POST /companies/{companyId}/shift-assignments`, `PUT/DELETE /shift-assignments/{id}`
  - `GET /companies/{companyId}/attendance-locations`, `PUT /companies/{companyId}/attendance-locations/{unitId}`, `DELETE /attendance-locations/{id}`
  - `POST /attendance/punches`, `GET /attendance/my-calendar`
  - `GET/POST /companies/{companyId}/attendance-import-mappings`, `PUT/DELETE /attendance-import-mappings/{id}`
  - `GET/POST /companies/{companyId}/attendance-imports`
- Phân quyền (`AttendanceGuard`): xem `ATTENDANCE:VIEW`, tạo/sửa `ATTENDANCE:UPDATE`, xoá `ATTENDANCE:DELETE` trên công ty đang làm việc (`CallerAccess.can`). Chấm công web (`POST /attendance/punches`) và xem lịch "Công của tôi" (`GET /attendance/my-calendar`) dành cho mọi nhân viên đã liên kết hồ sơ (`EmployeeFacade.profileByAccount`).

## Events and integrations
- `AttendanceFacade` cung cấp `resolveShift`, `resolvePunchWorkDate`, `standardWorkdays`, `holidays` (TASK-069 cho module `calendar`), `employeeMonthSummary` (`EmployeeTimesheetSummary` — TASK-074 cho `payroll`), `closedMonthHeader(companyId, month)` (`ClosedMonthHeader` chỉ đọc tiêu đề `att_timesheet` đã chốt không parse JSONB ảnh chụp — TASK-079 cho `PayrollRunService.create`/`recalculate`), và `closedMonthSummaries(companyId, month)` (`ClosedMonthTimesheet` đọc 1 lần toàn bộ ảnh chụp nhân viên từ `TimesheetVersionStore` khi bảng công tháng ở `CLOSED` và có phiên bản chốt — TASK-076 cho `payroll`).
- Đọc/cập nhật `weeklyDaysOff`, khoá dòng công ty (`lockCompany`) và truy vấn chuỗi đơn vị cha (`unitAncestry`) qua `OrganizationFacade`; đọc thông tin nhân viên qua `EmployeeFacade`.
- `AttendanceDevSeed` (`@DevSeedOnly`, `order = 45`) seed 2 ca mẫu ("Hành chính" `08:00–17:00`, "Đêm" `22:00–06:00`), 2 ngày lễ, gán ca Hành chính cho đơn vị mẫu với `fromDate = LocalDate.of(today.minusMonths(2).getYear(), 1, 1)` (bao phủ cửa sổ chấm công 2 tháng cả khi chạy vào tháng 1–2), 1 `AttendanceLocation` mặc định (mạng nội bộ + GPS mẫu), 1 mẫu cột `Máy chấm công chuẩn (ZKTeco)`, 2 tháng lượt chấm công (`att_punch`, flush trước khi tính công) và 1 bảng công tháng nháp (`DRAFT`) của tháng liền trước (`YearMonth.from(today).minusMonths(1)`) qua `TimesheetService.recompute` (`TASK-082`).

## Business rules as decided
- **Kế thừa và ưu tiên gán ca (`TASK-032 Q3`, BR-14):** Ca hiệu lực ngày `D` của nhân viên xác định theo thứ tự: **Gán riêng nhân viên > Đơn vị trực tiếp > Đơn vị cha gần nhất** trên cây `unitAncestry`.
- **Cửa sổ ca qua đêm (`TASK-032 Q3`, BR-14):** Ca có `endTime < startTime` thuộc về ngày bắt đầu ca. Lượt chấm thuộc ngày công `D` khi nằm trong `[bắt_đầu_ca − biên, kết_thúc_ca + biên]` với `biên = min(4 giờ, (24 giờ − thời_lượng_ca) / 2)` nên không chồng giữa hai ngày liên tiếp.
- **Công chuẩn tháng (BR-15):** Tổng ngày trong tháng trừ ngày nghỉ hằng tuần và ngày lễ không trùng ngày nghỉ hằng tuần (không trừ kép).
- **Vùng chấm công web (`TASK-034 Q2/Q3`, BR-18):** Kế thừa từ đơn vị trực tiếp lên đơn vị cha gần nhất có `att_location`; nếu chưa cấu hình thì mặc định từ chối (`422 ATT_OUTSIDE_ALLOWED_AREA`). Chỉ cần thoả **IP thuộc CIDR HOẶC GPS nằm trong bán kính**.
- **Ghép mã chấm công (`TASK-034 Q1`, US-21):** Khớp `emp_employee.attendance_code` (không phân biệt hoa/thường); nếu trống thì fallback theo `emp_employee.code`. Nhập hàng loạt theo lô 500 dòng với `ON CONFLICT DO NOTHING`.
- **Kiểm cột ngày Wise Eye (`TASK-067`):** `WiseEyeLayout` đối chiếu số lượng và dãy số ngày ở hàng tiêu đề `"Mã nhân viên"` với từng ngày của kỳ `"Từ ngày … đến ngày …"`; thiếu/thừa/sai thứ tự bị từ chối cả tệp (`ATT_INVALID_IMPORT_FILE`).
- **Bảng công tháng (`TASK-067`):** `TimesheetService.openDraft` lấy `pg_advisory_xact_lock` theo `(companyId, month)` trước khi tìm/tạo để tránh xung đột khi tính lần đầu đồng thời; bảng công `CLOSED` giữ toàn bộ dòng nhân viên có ngày công đã lưu (`TimesheetViews`), không lọc mất khi hồ sơ bị sửa ngày vào làm/nghỉ việc về sau; `TimesheetService`, `TimesheetCloser`, `TimesheetDayEditor` dùng chung bean `Clock`.
- **Xoá IP & toạ độ chấm công cũ (`TASK-073`, `FR-65`, `BR-43`):** Job `PunchLocationPurgeScheduler` chạy lúc `03:30` ngày 1 hằng tháng (giờ VN, `app.attendance.punch-location-purge-cron`) qua `TransactionTemplate` + `pg_advisory_xact_lock` trong `TenantContext.wholeGroup`. Với mọi kỳ công `att_timesheet` trạng thái `CLOSED` có `closed_at < now - 12 months`, job xoá `client_ip`, `latitude`, `longitude` về `null` trên `att_punch` trong tháng công tương ứng (giữ nguyên `punched_at`, `work_date`, `source`) và ghi `AuditLog` (`UPDATE`, actor `system`) theo từng công ty có bản ghi bị xoá vị trí. Kỳ `DRAFT` hoặc mới chốt ≤ 12 tháng được giữ nguyên.

## Sources
- [US-19](../ba/stories/US-19-ca-lam-ngay-nghi-tuan-ngay-le-va-gan-ca.md), [US-20](../ba/stories/US-20-cham-cong-tren-web.md), [US-21](../ba/stories/US-21-nhap-file-may-cham-cong.md), [UC-11](../ba/use-cases/UC-11-cau-hinh-ca-lam-lich-lam-viec-va-chinh-sach-phep.md), [REQUIREMENTS.md](../ba/REQUIREMENTS.md) (`BR-14`, `BR-15`, `BR-16`, `BR-18`, `FR-26`, `FR-27`, `FR-28`, `FR-29`, `FR-32`).
