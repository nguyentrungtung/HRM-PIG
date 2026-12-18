---
title: Module leave
category: reference         # tutorial | how-to | reference | explanation (Diataxis)
status: approved
owner: TASK-032
updated: 2026-12-18
---
# Module leave

## Purpose and scope
Quản lý chính sách phép năm theo công ty, tính quỹ phép theo thâm niên và cộng dồn tháng, theo dõi phép tồn năm trước và lịch sử điều chỉnh quỹ phép thủ công (US-18, UC-11, BR-13, FR-24, FR-25; hoàn thành ở `TASK-032`). Nhập số dư quỹ phép đầu kỳ từ Excel sẽ bổ sung ở `TASK-036`.

## Where it lives
| Part | Location |
|---|---|
| Code | `backend/src/main/java/vn/hrmpig/leave/` |
| UI | `frontend/src/features/leave/` (`/leave-balances`) |
| Migrations | `backend/src/main/resources/db/migration/V202612121000__leave_policy_and_balances.sql`, `V202612161010__leave_opening_unique.sql` |
| Tests | `LeaveCalculatorTest`, `LeaveIntegrationTest`, `frontend/src/features/leave/__tests__/leave.test.tsx` |

## Data
- `lv_policy`: chính sách phép năm duy nhất theo công ty (`company_id` unique, `base_days`, `seniority_bonus_days`, `seniority_step_years`, `accrue_monthly`, `carry_over_expiry_month`, `carry_over_expiry_day`), khoá lạc quan `@Version`.
- `lv_balance`: sổ quỹ phép từng nhân viên theo năm `(employee_id, year)` unique, lưu `carried_over`, `carried_over_used`, `adjusted`, `used`. Khi trừ phép hoặc điều chỉnh thủ công, khoá dòng bằng `PESSIMISTIC_WRITE` (sau `pg_advisory_xact_lock` theo `(employee_id, year)` khi mở sổ lần đầu).
- `lv_adjustment`: lịch sử điều chỉnh quỹ phép bất biến (append-only, `delta_days <> 0`, `reason` bắt buộc). Chỉ mục duy nhất một phần `uq_lv_adjustment_opening` trên `(employee_id, year) where reason = 'Số dư đầu kỳ'` (`V202612161010__leave_opening_unique.sql`, `TASK-067`); `LeaveOpeningImportService` sắp xếp dòng ghi theo `(employeeId, year)`, giữ khoá sổ và bắt `DataIntegrityViolationException` để trả 422 lỗi dòng như khi kiểm tra tuần tự.
- Cả 3 bảng bật RLS theo `app_company_visible(group_id, company_id)`; chi tiết cột ở [data-model.md](../architecture/data-model.md).

## API and permissions
- Đặc tả OpenAPI 3.1: tag `leave` trong [openapi.yaml](../api/openapi.yaml):
  - `GET /companies/{companyId}/leave-policy`, `PUT /companies/{companyId}/leave-policy`
  - `GET /companies/{companyId}/leave-balances` (`?year=&q=&page=&size=`)
  - `GET/POST /companies/{companyId}/leave-balances/{employeeId}/adjustments`
- Phân quyền (`LeaveGuard`):
  - Xem chính sách / bảng quỹ phép / lịch sử điều chỉnh: `ATTENDANCE:VIEW`, lọc danh sách theo `CallerAccess.reaches(companyId, unitId, accountId)` (Nhân viên chỉ thấy của chính mình — BR-21, Quản lý thấy đơn vị, HR thấy toàn công ty).
  - Sửa chính sách / điều chỉnh quỹ phép: `ATTENDANCE:UPDATE` (chỉ HR và Quản trị có trong `RoleTemplate`).

## Events and integrations
- `LeavePolicyService` lắng nghe `CompanyCreated` (cùng transaction) và chạy `ApplicationRunner` khi khởi động để bảo đảm mọi công ty đều có chính sách phép mặc định (`12` ngày, `+1` mỗi `5` năm, cộng dồn tháng, hạn tồn `31/03`). Đọc chính sách (`get`, `specFor`) dùng cache Redis `CacheNames.LEAVE_TYPES` (TTL 1h, `LeavePolicyCache`, `TASK-093`) sau khi kiểm tra khả năng thấy công ty theo RLS và evict tại `update` / `ensureDefault`.
- `LeaveBalancePortAdapter` (`@Primary`) cài đặt `LeaveFacade` và `vn.hrmpig.workflow.LeaveBalancePort`, thay thế `DefaultLeaveBalance` tạm của `TASK-028` để module `workflow` kiểm tra số phép còn lại khi gửi đơn và trừ phép khi duyệt xong đơn `ANNUAL_LEAVE`.
- Đọc thông tin nhân sự (`EmployeeSummary`, `hireDate`) qua `EmployeeFacade` và công ty qua `OrganizationFacade`.

## Business rules as decided
- **Thâm niên & cộng dồn tháng (`TASK-032 Q1`, BR-13):** Quỹ năm = `baseDays + floor(năm_thâm_niên / seniorityStepYears) * seniorityBonusDays`. Khi bật `accrueMonthly`: số ngày được hưởng đến tháng `M` = `làm_tròn_0.5(quỹ_năm × số_tháng_làm_đến_M / 12)` (nhân viên vào làm ngày `<= 15` tính tháng đó, `> 15` tính từ tháng sau; tháng 12 đủ quỹ năm). Gửi đơn `ANNUAL_LEAVE` kiểm tra theo số phép còn lại thực tế tại thời điểm hiện tại.
- **Thứ tự trừ phép & hết hạn phép tồn (`TASK-032 Q2`, BR-13):** Trước hạn cấu hình (mặc định `<= 31/03`), duyệt đơn phép năm ưu tiên trừ vào `carried_over` (`carried_over_used`) trước rồi mới trừ vào `used` của năm hiện tại. Sau ngày hết hạn (`>= 01/04`), phần phép tồn chưa dùng tự hết hiệu lực (`carriedOver = 0` khi hiển thị và tính `remaining`).
- **Đơn vị & lý do điều chỉnh:** Mọi thông số ngày nghỉ và điều chỉnh phải là bội số của `0.5` ngày; điều chỉnh thủ công bắt buộc có lý do (`reason` không rỗng).

## Sources
- [US-18](../ba/stories/US-18-chinh-sach-phep-nam-va-quy-phep.md), [UC-11](../ba/use-cases/UC-11-cau-hinh-ca-lam-lich-lam-viec-va-chinh-sach-phep.md), [REQUIREMENTS.md](../ba/REQUIREMENTS.md) (`BR-13`, `BR-21`, `FR-24`, `FR-25`).
