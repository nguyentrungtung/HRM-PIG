---
title: Module attendance
category: reference         # tutorial | how-to | reference | explanation (Diataxis)
status: approved
owner: TASK-032
updated: 2026-12-12
---
# Module attendance

## Purpose and scope
Quản lý cấu hình ca làm, ngày nghỉ hằng tuần của công ty, danh sách ngày lễ theo năm và gán ca cho đơn vị/nhân viên theo khoảng ngày hiệu lực, cùng các hàm tính thuần giải ca hiệu lực, ngày công của ca qua đêm và công chuẩn tháng (US-19, UC-11, BR-14, BR-15, FR-29, FR-32; hoàn thành phần cấu hình ở `TASK-032`). Chấm công web/file (`TASK-034`) và bảng công tháng/chốt kỳ (`TASK-036`) sẽ bổ sung ở các task kế tiếp.

## Where it lives
| Part | Location |
|---|---|
| Code | `backend/src/main/java/vn/hrmpig/attendance/` |
| UI | `frontend/src/features/attendance/` (`/shifts`) |
| Migrations | `backend/src/main/resources/db/migration/V202612121030__attendance_schedules.sql` |
| Tests | `ShiftScheduleResolverTest`, `WorkCalendarCalculatorTest`, `AttendanceScheduleIntegrationTest`, `frontend/src/features/attendance/__tests__/attendance.test.tsx` |

## Data
- `att_shift`: ca làm theo công ty (`(company_id, lower(name))` unique, `start_time <> end_time`, `break_minutes 0..720`, `late_grace_minutes` và `early_leave_grace_minutes 0..120`, khoá lạc quan `@Version`). Không cho xoá ca đang có bản ghi trong `att_shift_assignment` (`409 ATT_SHIFT_IN_USE`).
- `att_holiday`: ngày lễ theo công ty (`(company_id, holiday_date)` unique).
- `att_shift_assignment`: gán ca cho `UNIT` hoặc `EMPLOYEE` trên đoạn `[from_date, to_date]` (`to_date` null = vô thời hạn), bảo vệ không chồng ngày ở cả tầng ứng dụng (dưới khoá dòng công ty) và DB (PostgreSQL GiST `EXCLUDE USING gist` trên `unit_id`/`employee_id` và `daterange`).
- Ngày nghỉ hằng tuần lưu tại `org_company.weekly_days_off` (`smallint[]` ISO `1..7`).
- Cả 3 bảng `att_*` bật RLS theo `app_company_visible(group_id, company_id)`; chi tiết ở [data-model.md](../architecture/data-model.md).

## API and permissions
- Đặc tả OpenAPI 3.1: tag `attendance` trong [openapi.yaml](../api/openapi.yaml):
  - `GET/POST /companies/{companyId}/shifts`, `PUT/DELETE /shifts/{id}`
  - `GET/PUT /companies/{companyId}/work-schedule`
  - `GET/POST /companies/{companyId}/holidays`, `PUT/DELETE /holidays/{id}`
  - `GET/POST /companies/{companyId}/shift-assignments`, `PUT/DELETE /shift-assignments/{id}`
- Phân quyền (`AttendanceGuard`): xem `ATTENDANCE:VIEW`, tạo/sửa `ATTENDANCE:UPDATE`, xoá `ATTENDANCE:DELETE` trên công ty đang làm việc (`CallerAccess.can`).

## Events and integrations
- `AttendanceFacade` cung cấp `resolveShift`, `resolvePunchWorkDate` và `standardWorkdays` cho các module sau (`TASK-034`, `TASK-036`, `payroll`).
- Đọc/cập nhật `weeklyDaysOff`, khoá dòng công ty (`lockCompany`) và truy vấn chuỗi đơn vị cha (`unitAncestry`) qua `OrganizationFacade`; đọc thông tin nhân viên qua `EmployeeFacade`.
- `AttendanceDevSeed` (`@DevSeedOnly`, `order = 45`) seed 2 ca mẫu ("Hành chính" `08:00–17:00`, "Đêm" `22:00–06:00`), 2 ngày lễ và gán ca Hành chính cho đơn vị mẫu.

## Business rules as decided
- **Kế thừa và ưu tiên gán ca (`TASK-032 Q3`, BR-14):** Ca hiệu lực ngày `D` của nhân viên xác định theo thứ tự: **Gán riêng nhân viên > Đơn vị trực tiếp > Đơn vị cha gần nhất** trên cây `unitAncestry`.
- **Cửa sổ ca qua đêm (`TASK-032 Q3`, BR-14):** Ca có `endTime < startTime` thuộc về ngày bắt đầu ca. Lượt chấm thuộc ngày công `D` khi nằm trong `[bắt_đầu_ca − biên, kết_thúc_ca + biên]` với `biên = min(4 giờ, (24 giờ − thời_lượng_ca) / 2)` nên không chồng giữa hai ngày liên tiếp.
- **Công chuẩn tháng (BR-15):** Tổng ngày trong tháng trừ ngày nghỉ hằng tuần và ngày lễ không trùng ngày nghỉ hằng tuần (không trừ kép).

## Sources
- [US-19](../ba/stories/US-19-ca-lam-ngay-nghi-tuan-ngay-le-va-gan-ca.md), [UC-11](../ba/use-cases/UC-11-cau-hinh-ca-lam-lich-lam-viec-va-chinh-sach-phep.md), [REQUIREMENTS.md](../ba/REQUIREMENTS.md) (`BR-14`, `BR-15`, `FR-29`, `FR-32`).
