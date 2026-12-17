---
id: TASK-082
title: Bổ sung dữ liệu mẫu dev: ca làm, xếp ca, chấm công, hợp đồng, đơn từ, thông báo
status: done
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G2
change: 
depends_on: []
assignee:
branch: feature/TASK-082-bo-sung-du-lieu-mau-dev-ca-lam-xep-ca-ch
worktree: ../HRM-TASK-082
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-17 11:47
started: 2026-12-17
done: 2026-12-17
---
# TASK-082 — Bổ sung dữ liệu mẫu dev: ca làm, xếp ca, chấm công, hợp đồng, đơn từ, thông báo
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish.
     size: S (≤ size_loc_s changed lines, one obvious approach) · M (one vertical slice, ≤ size_loc_m) · L (too big: kit-plan splits it
     into M tasks — kit-task start refuses L). The Stop hook counts changed lines and stops a task that outgrows its size.
     Plan gate (M): §1–§3, the ACs and docs/qa/<id>.md are written, then the agent STOPS, shows the plan and asks
     "Approve this plan?"; on the human's yes it runs `kit-task plan-ok --by <name>` and the human Allows it (writes plan_approved). Editing code before that asks the human (Claude Code hook); verify fails without it.
     `kit-task verify` / `finish` refuse until: §1 links a source, the §2 checklist is fully ticked and every question answered,
     every §3 sub-section is filled (S: Approach only), every AC says When … Then …, is ticked and tested, no `ASSUMPTION:` is left
     unconfirmed, ids resolve (kit-trace), (feature) a spec / living doc changed with the code, and a code review is recorded. -->

## 1. Understand
Source: backlog `TASK-082` trong `.agent/memory/STATE.md` (tạo ngày 2026-12-16 sau khi merge M1 gồm `TASK-030`, `TASK-036`), tiếp nối khung dữ liệu mẫu dev của `TASK-050` và `TASK-062`; liên quan `US-15`, `US-16`, `US-17`, `US-18`, `US-19`, `US-20`, `US-21`, `US-22`, `BR-06`, `BR-09`, `BR-12`, `BR-14`, `BR-19` và tài liệu sống `docs/modules/notification.md`, `docs/modules/attendance.md`, `docs/modules/workflow.md`.

### Khảo sát hiện trạng thực tế trên `develop` (đã đọc toàn bộ 14 lớp `DevSeedStep` và `DevSeedIntegrationTest`)
Cơ chế seed dev (`DevSeedRunner`, `@DevSeedOnly`) chạy một giao dịch duy nhất dưới quyền `ROLE_SYSTEM_ADMIN` khi `APP_SEED_DEMO=true`, `APP_COOKIE_SECURE=false` và DB chưa có công ty. Hiện đã có 14 bước seed theo thứ tự `order()`: `OrganizationDevSeed (10)` → `IdentityDevSeed (20)` → `EmployeeDevSeed (30)` → `LeaveDevSeed (35)` → `UnitHeadDevSeed (40)` → `AttendanceDevSeed (45)` → `AssetDevSeed (55)` · `DocumentDevSeed (55)` → `AdvanceDevSeed (60)` · `OnboardingDevSeed (60)` · `PayrollDevSeed (60)` · `RequestDevSeed (60)` → `CorrespondenceDevSeed (70)` → `CalendarDevSeed (85)`.

Đối chiếu đủ 6 hạng mục trong tiêu đề `TASK-082`:

| Hạng mục | Hiện trạng đã seed trên `develop` | Khoảng trống thực sự |
|---|---|---|
| 1. **Ca làm** (`att_shift`, `att_holiday`, `att_location`, `att_import_mapping`) | `AttendanceDevSeed` (`order = 45`, `TASK-032`/`TASK-034`/`TASK-062`) đã seed đủ cho mỗi công ty (`PIG`, `FEED`): 2 ca (`Hành chính` 08:00–17:00 có `officeWeek()`, `Đêm` 22:00–06:00), 2 ngày lễ (`01/01`, `30/04`), 1 vùng chấm công (`att_location` CIDR nội bộ + GPS mẫu), 1 mẫu cột nhập máy chấm công (`Máy chấm công chuẩn (ZKTeco)`). `DevSeedIntegrationTest.seededShiftsAndHolidaysExist` assert cứng `att_shift = 2`, `att_holiday = 2`. | Không có khoảng trống chặn trải nghiệm dev. |
| 2. **Xếp ca** (`att_shift_assignment`) | `AttendanceDevSeed` đã seed 1 phân ca đơn vị `UNIT` (ca `Hành chính` cho `managedUnit`: `HN-KD` kế thừa xuống `HN-KD-MB`, `BN-SX` của `FEED`) từ `LocalDate.of(year, 1, 1)`. `DevSeedIntegrationTest` assert cứng `att_shift_assignment = 1`. | **Lỗi biên đầu năm:** `fromDate = LocalDate.of(year, 1, 1)` lệch với cửa sổ chấm công `today.minusMonths(2)` — nếu khởi động dev vào tháng 1–2 thì tháng liền trước không có ca hiệu lực. (Chưa có gán ca riêng cấp `EMPLOYEE`, nhưng giữ nguyên 1 phân ca đơn vị để không phá assertion hiện có.) |
| 3. **Chấm công** (`att_punch`, `att_timesheet`, `att_timesheet_day`) | `AttendanceDevSeed` đã seed lượt chấm công (`att_punch`) 2 tháng gần nhất (`today - 2 months` → `today - 1 day`) cho toàn bộ nhân sự đang làm thuộc `managedUnit` với đủ 4 tình huống: đúng giờ, đi muộn (`08:30`), về sớm (`16:15`), thiếu check-out. | **Chưa seed bảng công tháng (`att_timesheet`, `att_timesheet_day` — `TASK-036`, `US-22`).** Mở `/timesheets` hoặc `/my-timesheet` ngay sau khi dựng dev nhận `404 TIMESHEET_NOT_FOUND` cho đến khi HR bấm tính lại thủ công. |
| 4. **Hợp đồng** (`emp_contract`) | `EmployeeDevSeed` (`order = 30`, `TASK-050`) đã seed 20 hợp đồng/công ty (`HD-<CODE>-001..020`) qua `ContractService.add`: `INDEFINITE` (chẵn), `FIXED_TERM` 1 năm (lẻ), và mỗi người thứ 5 (`4` HĐ/công ty) hết hạn sau 20 ngày để cấp dữ liệu cho danh sách "Sắp hết hạn", lịch tự động và bảng tổng quan HR; kèm 1 điều chuyển, 1 kiêm nhiệm, 1 trường tuỳ chỉnh (`Size áo`). | Chỉ thiếu loại `ContractType.PROBATION` (1/3 giá trị `BR-06`) — không chặn trải nghiệm dev; giữ nguyên để không làm lệch phân bổ dữ liệu của báo cáo/dashboard hiện có. |
| 5. **Đơn từ** (`wf_request_type`, `wf_request`, `wf_delegation`) | `RequestTypeTemplateService` tự tạo đủ 10 loại đơn (7 chuẩn `BR-09` + 3 hệ thống). `RequestDevSeed` (`order = 60`, `TASK-062`) đã seed 4 đơn `ANNUAL_LEAVE` đủ 4 trạng thái (`PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`); `AdvanceDevSeed` (`TASK-061`) seed thêm 3 đơn `ADVANCE_PURCHASE` (`PENDING`). | **Chưa seed uỷ quyền duyệt (`wf_delegation` — `TASK-030`, `US-15`)** nên màn hình `/delegations` trống ở cả `quanly` lẫn `hr`. Ngoài ra, `RequestDevSeed` đang dùng `LocalDate.now()` thay vì `Clock` với múi giờ `Asia/Ho_Chi_Minh` (dễ lệch ngày trên CI UTC — bài học `TASK-085`). |
| 6. **Thông báo** (`ntf_announcement`, `ntf_notification`) | **Chưa có `NotificationDevSeed`.** `ntf_announcement` có **0 dòng** ở cả `PIG` và `FEED` (`/announcements` trống hoàn toàn). `ntf_notification` chỉ có vài thông báo workflow phát sinh bất đồng bộ sau commit cho `quanly`/`nhanvien`; không có thông báo loại `ANNOUNCEMENT`, không có mẫu cho `admin`/`hr`, và không có dữ liệu tỉ lệ đọc (`readCount`). | **Khoảng trống lớn nhất:** thiếu hoàn toàn `NotificationDevSeed` (`order = 90`) cho module `notification` (`TASK-030`, `US-16`, `US-17`, `BR-19`). |

**Mục tiêu kỳ vọng:** Lấp đúng các khoảng trống thực tế đã đo được (`NotificationDevSeed` cho thông báo nội bộ & chuông thông báo; bảng công tháng `DRAFT` liền trước + sửa mốc `fromDate` trong `AttendanceDevSeed`; uỷ quyền duyệt sắp tới + `Clock` VN trong `RequestDevSeed`), giữ an toàn tuyệt đối cho môi trường staging/prod (`@DevSeedOnly`), không đụng `payroll` (`TASK-075`) hay `asset`, và không phá bất kỳ `*IntegrationTest` hiện có nào.

## 2. Clarifications
- [x] Actor & permission — `DevSeedRunner` chạy toàn bộ `DevSeedStep` lúc khởi động dev dưới tài khoản quản trị hệ thống (`ROLE_SYSTEM_ADMIN`, ngữ cảnh `TenantContext.wholeGroup`). `TimesheetService.recompute` qua `AttendanceGuard.checkTimesheetUpdate` (hợp lệ với `systemAdmin`). Thông báo mẫu ghi nhận tác giả thật của công ty (`hr.<company>` cho thông báo công ty, `quanly.<company>` cho thông báo đơn vị), tương tự cách làm của `AssetDevSeed`, `CalendarDevSeed`, `CorrespondenceDevSeed`.
- [x] Data & validation — Tất cả dữ liệu tuân ràng buộc DB & nghiệp vụ hiện hành: tiêu đề thông báo ≤ 200 ký tự, nội dung HTML lọc qua `HtmlSanitizer.clean`, `ntf_notification` dùng `NotificationService.truncate` (tiêu đề ≤ 200, nội dung ≤ 500), ràng buộc `ck_ntf_announcement_target` (`COMPANY` → `target_unit_id null`, `UNIT` → `target_unit_id != null`), `wf_delegation` thoả `to_date >= from_date`, `delegator <> delegate` và GiST không chồng ngày (`BR-12`), bảng công tháng đi qua `TimesheetService.recompute` nên tuân đầy đủ luật công chuẩn/đi muộn/về sớm (`TASK-036`).
- [x] Edge cases — (1) Chạy lại khi DB đã có công ty: `DevSeedRunner` bỏ qua toàn bộ; đồng thời `NotificationDevSeed` kiểm `announcements.findByCompanyIdOrderByPublishedAtDesc(companyId, PageRequest.of(0, 1)).isEmpty()` và `RequestDevSeed` kiểm `delegations.existsOverlap(...)` để idempotent ngay cả khi gọi trực tiếp. (2) Thiếu `APP_SEED_PASSWORD` (`TASK-050` AC5): `IdentityDevSeed` bỏ qua tạo tài khoản nên `accountId == null` → `NotificationDevSeed` và phần uỷ quyền của `RequestDevSeed` kiểm `accountId == null` và bỏ qua công ty an toàn, không làm rollback các bước khác. (3) Khởi động dev vào tháng 1–2: `ShiftAssignment.fromDate` đặt `LocalDate.of(today.minusMonths(2).getYear(), 1, 1)` nên tháng liền trước luôn có phân ca hiệu lực. (4) Lỗi giữa chừng: rollback toàn bộ trong một transaction `REQUIRES_NEW` của `DevSeedRunner`.
- [x] Errors — Không có người dùng cuối tương tác trực tiếp với seeder; lỗi trong bất kỳ bước nào được `DevSeedRunner` ghi log `ERROR`, rollback toàn bộ transaction và không chặn ứng dụng khởi động (`TASK-050` AC7).
- [x] Numbers — Khối lượng bổ sung rất nhẹ: mỗi công ty demo thêm 2 `ntf_announcement` + 7 `ntf_notification` (4 `COMPANY` + 3 `UNIT`, do `EmployeeDevSeed` xếp `hr`, `quanly`, `nhanvien` cùng `managedUnit` còn `admin` ở đơn vị cha), 1 `att_timesheet` (`DRAFT`, ~20 NV × ~30 ngày ≈ 600 dòng `att_timesheet_day` batch upsert), 1 `wf_delegation`. Thời gian bổ sung ước tính < 0.5 giây, giữ tổng thời gian seed dev < 15 giây (`TASK-050`).
- [x] State — `ntf_announcement` đã xuất bản (`publishedAt = now - 2d / now - 1d`), `ntf_notification` có cả mục đã đọc (`readAt != null`) và chưa đọc (`readAt = null`) kèm `emailSentAt = publishedAt`; `att_timesheet` trạng thái `DRAFT` (chưa chốt nên không khoá kỳ, không trừ phép); `wf_delegation` trạng thái `ACTIVE` với khoảng ngày tương lai (`today + 14` → `today + 17`) nên chưa kích hoạt chuyển hướng các đơn `PENDING` hiện tại.
- [x] Integrations — Không gọi dịch vụ ngoài. `NotificationDevSeed` không phát sự kiện outbox `NotificationEmailRequested` (tránh gửi email giả hàng loạt vào Mailpit và tránh race bất đồng bộ `NotificationEmailListener` trong Testcontainers), không đính kèm tệp S3/ClamAV. `TimesheetService.recompute` dùng dữ liệu nội bộ trong cùng transaction `DevSeedRunner`.
- [x] Scope — Chỉ bổ sung phần dữ liệu mẫu còn thiếu trong `notification`, `attendance`, `workflow` (thuần backend `@DevSeedOnly` + test + docs sống); loại trừ rõ ràng `payroll` (`TASK-075`), `asset`, frontend, migration DB, OpenAPI và mọi dữ liệu staging/prod (xem mục Out of scope).

CONFIRMED: Giữ nguyên số lượng ca làm (`2`), ngày lễ (`2`), phân ca đơn vị (`1`), hợp đồng (`20`/công ty gồm `4` HĐ sắp hết hạn) và `4` đơn `ANNUAL_LEAVE` hiện có ở `AttendanceDevSeed`, `EmployeeDevSeed`, `RequestDevSeed` (không thêm hợp đồng `PROBATION`, phân ca cá nhân `EMPLOYEE`, hay loại đơn khác ngoài phép năm) để không làm đổi các assertion đếm sẵn và tránh phình phạm vi không cần thiết. (Tùng Nguyễn, 2026-12-17)
CONFIRMED: `NotificationDevSeed` lưu trực tiếp `Announcement` và `Notification` qua repository với `emailSentAt = publishedAt` (không phát sự kiện outbox email và không đính kèm tệp S3/ClamAV) nhằm tránh ngập Mailpit lúc khởi động dev và tránh race bất đồng bộ / lệ thuộc Garage trong test tích hợp. (Tùng Nguyễn, 2026-12-17)
CONFIRMED: `AttendanceDevSeed` chỉ lập **1 bảng công tháng nháp (`DRAFT`) của tháng liền trước** (`YearMonth.now(VN_ZONE).minusMonths(1)`) — không chốt `CLOSED` — để có trọn tháng chấm công mà không khoá kỳ hay trừ quỹ phép mẫu của `LeaveDevSeed`. (Tùng Nguyễn, 2026-12-17)

| # | Question | Answer | Who / date |
|---|---|---|---|

## Acceptance criteria
- [x] AC1 — Given DB trống, `APP_SEED_DEMO=true` và `APP_SEED_PASSWORD` hợp lệ When `DevSeedRunner` chạy Then mỗi công ty demo (`PIG`, `FEED`) có 2 `ntf_announcement` (1 `COMPANY` do `hr` đăng gửi 4 tài khoản đang làm với 2 đã đọc / 2 chưa đọc; 1 `UNIT` nhắm `managedUnit` do `quanly` đăng gửi các tài khoản đang làm thuộc cây đơn vị `managedUnit` — 3 tài khoản trong `PIG`/`FEED`: `hr`, `quanly`, `nhanvien`, loại `admin` ở đơn vị cha — với 1 đã đọc / 2 chưa đọc), nội dung HTML đã lọc `HtmlSanitizer`, và toàn bộ `ntf_notification` mẫu có `email_sent_at != null` (không phát sự kiện outbox email).
- [x] AC2 — Given dữ liệu mẫu đã seed như AC1 When gọi API `/announcements` và `/notifications` bằng tài khoản demo của công ty (`hr`, `quanly`, `nhanvien`, `admin`) Then `hr` thấy đủ 2 thông báo kèm `readCount` (`2` và `1`), `nhanvien` thấy cả 2 thông báo cùng thông báo `ANNOUNCEMENT` chưa đọc ở chuông, còn `admin` không có dòng `ntf_notification` của thông báo `UNIT`.
- [x] AC3 — Given DB trống và `APP_SEED_DEMO=true` When `DevSeedRunner` chạy Then mỗi công ty demo có 1 `att_timesheet` trạng thái `DRAFT` cho tháng liền trước (`YearMonth.now(VN_ZONE).minusMonths(1)`) với `att_timesheet_day` tính từ `att_punch`, `att_shift_assignment.from_date` bao phủ cửa sổ 2 tháng chấm công ngay cả trong tháng 1–2, và số lượng `att_shift` (`2`), `att_holiday` (`2`), `att_shift_assignment` (`1`) giữ nguyên.
- [x] AC4 — Given DB trống và `APP_SEED_DEMO=true` When `DevSeedRunner` chạy Then mỗi công ty demo có 1 `wf_delegation` trạng thái `ACTIVE` sắp tới (`from_date = today + 14`, `to_date = today + 17` theo `Asia/Ho_Chi_Minh`, `quanly` uỷ quyền cho `hr`), hiển thị ở `/delegations` của cả `quanly` và `hr`, và không làm đổi số đơn `PENDING` chờ `quanly` (`4` đơn/công ty).
- [x] AC5 — Given DB đã có công ty, hoặc gọi lặp `NotificationDevSeed`/`RequestDevSeed`, hoặc thiếu `APP_SEED_PASSWORD`, hoặc `APP_SEED_DEMO=false` When khởi động lại hoặc chạy seed Then không tạo dữ liệu trùng (idempotent), bỏ qua an toàn khi thiếu tài khoản demo (`accountId == null`), và không nạp bean `NotificationDevSeed` khi tắt cờ (`@DevSeedOnly`).
- [x] AC6 — Given thay đổi seed hoàn tất When chạy `ModularityTest`, `DevSeedIntegrationTest`, `DevSeedDisabledIntegrationTest` và `kit-run testcov` Then toàn bộ kiểm thử kiến trúc và tích hợp xanh, mọi assertion mới đều lọc trong phạm vi công ty demo (`PIG`, `FEED`) và không đụng module `payroll` hay `asset`.

## Out of scope
- Không sửa `PayrollDevSeed`, module `payroll` (`TASK-075`), hay `AssetDevSeed` / module `asset` (tránh chồng chéo công việc song song).
- Không seed dữ liệu ở staging/prod (`@DevSeedOnly` yêu cầu `app.seed.demo=true` và `server.servlet.session.cookie.secure=false`).
- Không tải tệp đính kèm S3/ClamAV cho thông báo nội bộ mẫu và không bắn email outbox thật khi seed dev.
- Không thay đổi schema DB (migration), hợp đồng OpenAPI (`docs/api/openapi.yaml`), giao diện frontend, hay bổ sung lệnh xoá/seed lại DB.

## 3. Solution
### Approach
Tận dụng đúng kiến trúc `DevSeedStep` theo từng module (`docs/modules/shared.md`, `TASK-050`) — mỗi module chỉ chạm bảng/dịch vụ của chính mình, giữ nguyên đồ thị phụ thuộc DAG trong `.agent/rules/project/modules.md` (không cần migration, không đổi OpenAPI, không sửa production service):

1. **Thêm `NotificationDevSeed` (`order = 90`, `@Component`, `@DevSeedOnly`)** tại `backend/src/main/java/vn/hrmpig/notification/internal/service/NotificationDevSeed.java`:
   - Tiêm 5 dependency: `AnnouncementRepository`, `NotificationRepository`, `OrganizationFacade`, `EmployeeFacade`, `Clock` (≤ 5 tham số, đạt chuẩn PMD).
   - Đặt `order = 90` (cuối chuỗi `DevSeedStep`, sau `CalendarDevSeed = 85`, khớp vị trí đáy DAG của module `notification`).
   - Với mỗi `company` trong `context.companyCodes()`:
     - Kiểm tra idempotency: nếu `!announcements.findByCompanyIdOrderByPublishedAtDesc(companyId, PageRequest.of(0, 1)).isEmpty()` → `continue`.
     - Tra `hr` và `manager` (`DevSeedContext.MANAGER_PREFIX`) qua `employees.profile(context.accountHolder(company, prefix))`. Nếu thiếu `hr`/`manager` hoặc `accountId() == null` → `continue` (an toàn khi thiếu `APP_SEED_PASSWORD`).
     - Lấy danh sách nhân sự đang làm hợp lệ qua `employees.activeEmployees(companyId)` theo đúng tiêu chí của `AnnouncementTargetResolver` (`accountId != null && working && (leavingOn == null || !leavingOn.isBefore(today))`).
     - **Thông báo 1 (`COMPANY`):** tác giả `hr`, `publishedAt = now - 2 days`, nội dung HTML đã lọc qua `HtmlSanitizer.clean(...)`, gửi toàn bộ tài khoản hợp lệ của công ty (`4` người); lưu `Announcement` và các `Notification` (`NotificationKind.ANNOUNCEMENT`, `link = "/announcements/" + id`, `announcementId = id`, `emailSentAt = publishedAt`), đánh dấu `readAt = now - 1 day` cho `hr` và `manager` (`2/4` đã đọc), để `admin` và `staff` chưa đọc.
     - **Thông báo 2 (`UNIT`):** nhắm `unitId = context.managedUnit(company)`, tên đơn vị lấy từ `organization.unitNames(List.of(unitId))`, tập người nhận lọc theo `organization.unitSubtree(unitId)` (trong `PIG`/`FEED` gồm `hr`, `quanly`, `nhanvien` = `3` người, loại `admin` ở đơn vị cha), tác giả `manager`, `publishedAt = now - 1 day`, nội dung lọc `HtmlSanitizer.clean(...)`; lưu `Announcement` và `Notification` (`emailSentAt = publishedAt`), đánh dấu `readAt = publishedAt` cho `manager` (`1` đã đọc), để phần còn lại chưa đọc.
2. **Mở rộng `AttendanceDevSeed` (`order = 45`)** tại `backend/src/main/java/vn/hrmpig/attendance/internal/service/AttendanceDevSeed.java`:
   - Tiêm thêm `TimesheetService` (cùng module `vn.hrmpig.attendance`, nội bộ `internal.service.timesheet`).
   - Đổi `ShiftAssignment.fromDate` từ `LocalDate.of(year, 1, 1)` sang `LocalDate.of(today.minusMonths(2).getYear(), 1, 1)` để khớp cửa sổ 2 tháng chấm công ngay cả khi dev chạy vào tháng 1–2.
   - Đổi `punches.saveAll(batch)` thành `punches.saveAllAndFlush(batch)` rồi gọi `timesheetService.recompute(companyId, YearMonth.from(today).minusMonths(1))` để tính 1 bảng công tháng `DRAFT` cho tháng liền trước (đủ trọn tháng chấm công, không khoá kỳ, không trừ phép).
3. **Mở rộng `RequestDevSeed` (`order = 60`)** tại `backend/src/main/java/vn/hrmpig/workflow/internal/service/RequestDevSeed.java`:
   - Tiêm thêm `OrganizationFacade`, `DelegationRepository`, `Clock` (đặt `@SuppressWarnings("PMD.ExcessiveParameterList")` cho constructor 7 tham số theo quy ước sẵn có).
   - Thay `LocalDate.now()` bằng `LocalDate.now(clock.withZone(VN_ZONE))` (`Asia/Ho_Chi_Minh`, đồng nhất với `TASK-085`).
   - Sau khi seed 4 đơn `ANNUAL_LEAVE` (có guard `staff.accountId() == null || manager.accountId() == null`), seed thêm 1 `Delegation` sắp tới (`quanly` → `hr`, `fromDate = today.plusDays(14)`, `toDate = today.plusDays(17)`, `ACTIVE`) nếu `hr != null && hr.accountId() != null` và `!delegations.existsOverlap(companyId, manager.accountId(), fromDate, toDate)`.
4. **Kiểm thử & tài liệu sống:**
   - Thêm unit test `NotificationDevSeedTest` (chứng minh AC1, AC5 — idempotency, thiếu tài khoản, lọc nhân viên nghỉ việc, `order = 90`).
   - Mở rộng `DevSeedIntegrationTest` (chứng minh AC1–AC6 — lọc chặt theo công ty `PIG`/`FEED` theo bài học `LESSONS.md` 2026-12-14, bổ sung các bảng mới vào `totals()` của `skipsWhenCompaniesExist`).
   - Cập nhật tài liệu sống: `docs/modules/notification.md`, `docs/modules/attendance.md`, `docs/modules/workflow.md`, `docs/modules/shared.md`.

**Ước lượng quy mô:** ~300–350 LOC (gồm cả unit + integration test và docs sống) — gọn trong ngân sách `size M` và triển khai rất nhanh sau khi kế hoạch được duyệt.

### Alternatives considered
- **Gọi trực tiếp `AnnouncementService.publish(...)` trong `NotificationDevSeed`:** Bị loại vì 3 lý do: (1) `AnnouncementService.publish` lấy tác giả từ `guard.caller()` — trong `DevSeedRunner` là `admin@hrm.local` (không có hồ sơ nhân viên) nên tác giả hiển thị thành email thay vì HR/Quản lý của công ty; (2) gọi `createAndQueueEmails` phát hàng loạt sự kiện `NotificationEmailRequested` ra outbox, vừa làm ngập Mailpit khi dựng dev vừa tạo bất đồng bộ sau commit dễ gây race/nhiễu trong `DevSeedIntegrationTest`; (3) không cho đặt mốc `publishedAt` lệch nhau và trạng thái đã đọc mẫu (`readCount > 0`) để minh hoạ màn hình quản trị thông báo.
- **Seed bảng công tháng đã chốt (`CLOSED`) hoặc tháng hiện tại:** Bị loại vì chốt tháng (`CLOSED`) sẽ khoá kỳ và trừ phép năm (ảnh hưởng quỹ phép mẫu của `LeaveDevSeed`), còn tháng hiện tại có thể mới có 0 ngày chấm công nếu dev khởi động vào ngày mùng 1 đầu tháng; tháng liền trước ở trạng thái `DRAFT` luôn có trọn 1 tháng chấm công mà vẫn an toàn.
- **Seed uỷ quyền duyệt đang hiệu lực ngay hôm nay (`fromDate <= today <= toDate`):** Bị loại vì sẽ chuyển hướng các đơn `PENDING` hiện tại từ `quanly` sang `hr`, phá vỡ kịch bản demo "quản lý duyệt đơn nhân viên phòng mình" và phá assertion `seededRequestWaitsForManager` của `DevSeedIntegrationTest`. Uỷ quyền sắp tới (`today + 14`..`today + 17`) vừa có dữ liệu thật trên `/delegations` của cả `quanly` và `hr`, vừa không làm lệch luồng duyệt hôm nay.
- **Chèn SQL cố định qua Flyway `R__seed`:** Bị loại theo quyết định `TASK-050` — bỏ qua `HtmlSanitizer`, kiểm tra nghiệp vụ `TimesheetService`, và mang rủi ro chạy nhầm trên staging/prod.

### Touches
- **Backend — mới:**
  - `backend/src/main/java/vn/hrmpig/notification/internal/service/NotificationDevSeed.java` (bảng `ntf_announcement`, `ntf_notification`)
  - `backend/src/test/java/vn/hrmpig/notification/internal/service/NotificationDevSeedTest.java`
  - `backend/src/test/java/vn/hrmpig/attendance/internal/service/AttendanceDevSeedTest.java`
  - `backend/src/test/java/vn/hrmpig/workflow/internal/service/RequestDevSeedTest.java`
- **Backend — sửa:**
  - `backend/src/main/java/vn/hrmpig/attendance/internal/service/AttendanceDevSeed.java` (bảng `att_shift_assignment`, `att_timesheet`, `att_timesheet_day`)
  - `backend/src/main/java/vn/hrmpig/workflow/internal/service/RequestDevSeed.java` (bảng `wf_delegation`, múi giờ `Clock`)
  - `backend/src/test/java/vn/hrmpig/identity/internal/service/DevSeedIntegrationTest.java`
- **Docs sống:**
  - `docs/modules/notification.md`, `docs/modules/attendance.md`, `docs/modules/workflow.md`, `docs/modules/shared.md`, `docs/qa/TASK-082.md`
- **Phụ thuộc bị ảnh hưởng:** Không đổi Public API (`*Facade`), không đổi ranh giới module trong `.agent/rules/project/modules.md`, không đụng `payroll` (`TASK-075`), `asset`, migration, OpenAPI hay frontend.

### Risks
- **Xung đột ngữ nghĩa với `*IntegrationTest` khác trên Postgres Testcontainer dùng chung (bài học `LESSONS.md` 2026-12-14 & 2026-12-16):**
  - *Phát hiện & phòng ngừa:* Toàn bộ assertion mới trong `DevSeedIntegrationTest` chỉ đếm trong phạm vi `company_id in ('PIG', 'FEED')` và lọc đúng `kind = 'ANNOUNCEMENT'` / tháng `prevMonth`. Đã rà soát `AnnouncementIntegrationTest`, `NotificationIntegrationTest`, `TimesheetIntegrationTest`, `PunchLocationPurgeIntegrationTest`, `DelegationIntegrationTest`: mọi test khác đều tạo công ty mới cô lập theo `company_id` và không bật `app.seed.demo=true`. Chạy đầy đủ `.agent/scripts/kit-run testcov` để xác nhận.
- **Deadlock `HikariPool` hoặc race bất đồng bộ từ `@ApplicationModuleListener` (`LESSONS.md` 2026-12-16):**
  - *Phát hiện & phòng ngừa:* `NotificationDevSeed` không phát `NotificationEmailRequested` ra outbox (đặt sẵn `emailSentAt = publishedAt`), và `TimesheetService.recompute` chạy đồng bộ trên giao dịch hiện có của `DevSeedRunner` cho tháng liền trước (không trùng tháng của các đơn nghỉ phép tương lai trong `RequestDevSeed`).
- **Lệch múi giờ UTC (CI) vs `Asia/Ho_Chi_Minh` (`TASK-085`):**
  - *Phát hiện & phòng ngừa:* Tất cả phép tính ngày/tháng trong `NotificationDevSeed`, `AttendanceDevSeed`, `RequestDevSeed` và test đều neo rõ `ZoneId.of("Asia/Ho_Chi_Minh")` với `Clock`.
- **Vi phạm PMD `ExcessiveParameterList` / `CyclomaticComplexity` (`LESSONS.md` 2026-12-13):**
  - *Phát hiện & phòng ngừa:* Chạy `.agent/scripts/kit-run format_check lint` trước mỗi checkpoint; tách helper nhỏ trong `NotificationDevSeed`.
- **Rollback:** Không có migration DB nên rollback tức thì bằng `kit-task rollback` hoặc tắt cờ `APP_SEED_DEMO=false`.

### Slices
1. **Slice 1 (~170 LOC): `NotificationDevSeed` + `NotificationDevSeedTest` (TDD Red → Green cho AC1, AC5)** — viết `NotificationDevSeedTest` (red), cài đặt `NotificationDevSeed` (`order = 90`, `@DevSeedOnly`), xác minh `NotificationDevSeedTest` + `ModularityTest` + `kit-run format_check lint` xanh → checkpoint.
2. **Slice 2 (~140 LOC): Mở rộng `AttendanceDevSeed` (bảng công tháng `DRAFT` liền trước + `fromDate` đầu năm), `RequestDevSeed` (uỷ quyền sắp tới + `Clock` VN) và `DevSeedIntegrationTest` (TDD Red → Green cho AC1–AC6)** — bổ sung test tích hợp ở `DevSeedIntegrationTest` (red), cập nhật `AttendanceDevSeed` và `RequestDevSeed` (green), xác minh `DevSeedIntegrationTest`, `DevSeedDisabledIntegrationTest`, `kit-run check` → checkpoint.
3. **Slice 3 (~40 LOC): Tài liệu sống, đối soát QA, rà soát code & `kit-run testcov`** — cập nhật `docs/modules/{notification,attendance,workflow,shared}.md`, đánh dấu `pass` trên `docs/qa/TASK-082.md`, chạy `kit-review` + `kit-run testcov` + `kit-task verify` → checkpoint.

## 4. Test plan
Xem ma trận ca kiểm thử chi tiết (TC-01…TC-10) tại [docs/qa/TASK-082.md](../../docs/qa/TASK-082.md). Các bài test (`NotificationDevSeedTest`, `AttendanceDevSeedTest`, `RequestDevSeedTest` và bổ sung trong `DevSeedIntegrationTest`) được viết theo quy trình TDD Red → Green.

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Slice 1: Viết `NotificationDevSeedTest` (red) → cài đặt `NotificationDevSeed` (`order = 90`, `@DevSeedOnly`) → chạy `NotificationDevSeedTest`, `ModularityTest`, `kit-run format_check lint` → `kit-task checkpoint`.
2. Slice 2: Bổ sung ca kiểm thử vào `DevSeedIntegrationTest` (red) → cập nhật `AttendanceDevSeed` (`fromDate` + `TimesheetService.recompute` tháng liền trước `DRAFT`) và `RequestDevSeed` (`Clock` VN + 1 `wf_delegation` sắp tới) → chạy `kit-run check` + `DevSeedIntegrationTest` + `DevSeedDisabledIntegrationTest` → `kit-task checkpoint`.
3. Slice 3: Cập nhật `docs/modules/{notification,attendance,workflow,shared}.md` và `docs/qa/TASK-082.md`, thực hiện `kit-review`, chạy `kit-run testcov` và `kit-task verify` → `kit-task checkpoint`.

## 7. Result
- **Thay đổi hành vi & mã nguồn:**
  - Thêm `NotificationDevSeed` (`order = 90`, `@DevSeedOnly`) tạo 2 thông báo nội bộ (`COMPANY` tác giả `hr` gửi 4 tài khoản đang làm, 2 đã đọc / 2 chưa đọc; `UNIT` nhắm `managedUnit` tác giả `quanly` gửi các tài khoản thuộc `unitSubtree(managedUnit)` — 3 tài khoản `hr`, `quanly`, `nhanvien` trong `PIG`/`FEED`, loại `admin` ở đơn vị cha — 1 đã đọc / 2 chưa đọc), lọc HTML qua `HtmlSanitizer.clean`, lưu trực tiếp `ntf_notification` loại `ANNOUNCEMENT` với `emailSentAt = publishedAt` (không bắn email outbox, không lệ thuộc S3/ClamAV), idempotent và bỏ qua an toàn khi thiếu tài khoản demo.
  - Mở rộng `AttendanceDevSeed`: đặt `ShiftAssignment.fromDate = LocalDate.of(today.minusMonths(2).getYear(), 1, 1)` (bao phủ cửa sổ 2 tháng chấm công ngay cả trong tháng 1–2), dùng `punches.saveAllAndFlush(batch)` rồi gọi `TimesheetService.recompute(companyId, prevMonth)` để tạo 1 bảng công tháng nháp (`DRAFT`) cho tháng liền trước (giữ nguyên `att_shift = 2`, `att_holiday = 2`, `att_shift_assignment = 1`).
  - Mở rộng `RequestDevSeed`: chuyển ngày từ `LocalDate.now()` sang `LocalDate.now(clock.withZone(Asia/Ho_Chi_Minh))`, thêm guard `accountId == null`, và seed thêm 1 `wf_delegation` `ACTIVE` sắp tới (`today + 14`..`today + 17`, `quanly` → `hr`) có kiểm `existsOverlap` nên không làm đổi 4 đơn `PENDING` đang chờ `quanly`.
  - Bổ sung kiểm thử: `NotificationDevSeedTest`, `AttendanceDevSeedTest`, `RequestDevSeedTest` và 3 kịch bản tích hợp + cập nhật `totals()` trong `DevSeedIntegrationTest` (lọc chặt theo `PIG`/`FEED` và `kind = 'ANNOUNCEMENT'`).
- **Xác minh:**
  - Unit & kiến trúc: `mvn -B test -Dtest='NotificationDevSeedTest,AttendanceDevSeedTest,RequestDevSeedTest,DevSeedRunnerTest,ModularityTest'` — xanh.
  - Tích hợp seed: `mvn -B test -Dtest='DevSeedIntegrationTest,DevSeedDisabledIntegrationTest'` — xanh (12/12 + 1/1).
  - Chất lượng & coverage toàn dự án: `.agent/scripts/kit-run format_check lint typecheck arch specs trace secrets docs` và `.agent/scripts/kit-run testcov` — xanh.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/notification.md`, `docs/modules/attendance.md`, `docs/modules/workflow.md`, `docs/modules/shared.md` |
| Data model (migrations → data-model doc) | n/a — không thêm/sửa migration hay lược đồ bảng |
| API contract | n/a — không thay đổi endpoint, schema hay mã lỗi trong `docs/api/openapi.yaml` |
| Security / personal data | n/a — chỉ dùng cơ chế `@DevSeedOnly` sẵn có trên dữ liệu mẫu dev, không thay đổi phân quyền hay trường dữ liệu cá nhân |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ nghiệp vụ mới |
| Architecture / module boundaries | n/a — không thêm module, cổng hay phụ thuộc chéo mới (`ModularityTest` xanh) |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | n/a — không thay đổi phạm vi hay đặc tả FR/US/BR, chỉ bổ sung dữ liệu mẫu môi trường dev |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | n/a — rà soát độc lập của verifier không có BLOCKER/MAJOR (`BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 1`) |
| ADR | n/a — tuân thủ kiến trúc `DevSeedStep` hiện hành, không phát sinh quyết định kiến trúc mới |

## Risks / rollback notes
- Không có migration DB, không đổi OpenAPI, không đụng module `payroll`/`asset` hay frontend.
- Tất cả bean seed gắn `@DevSeedOnly` (yêu cầu đồng thời `APP_SEED_DEMO=true` và `APP_COOKIE_SECURE=false`), không bao giờ nạp ở staging/prod (`DevSeedDisabledIntegrationTest` xác nhận).
- Rollback tức thì bằng `git revert` / tắt `APP_SEED_DEMO=false`.

## Progress log
- 2026-12-17 15:19 — checkpoint cp-7: sync develop (PR #80 TASK-090) and refresh review
- 2026-12-17 15:19 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 1 (all 13 TASK-082 files verified; clean merge of origin/develop PR #80 TASK-090, zero TASK-082 code changes) — by verifier [code 9947f6905972]
- 2026-12-17 14:19 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 1 (all 13 TASK-082 files verified; clean merge of origin/develop PR #75 TASK-089, zero TASK-082 code changes) — by verifier [code 70eb8c9073ea]
- 2026-12-17 14:19 — finished, PR to develop
- 2026-12-17 12:27 — checkpoint cp-6: review: verifier LGTM (BLOCKER 0, MAJOR 0, MINOR 0, NIT 1 fixed)
- 2026-12-17 12:27 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 · NIT 1 (all 13 files verified: NotificationDevSeed, AttendanceDevSeed, RequestDevSeed, tests, living docs) — by verifier [code 0ab33751af93]
- 2026-12-17 12:24 — checkpoint cp-5: Slice 3: living docs, QA pass, TASK-082 result
- 2026-12-17 12:13 — checkpoint cp-4: Slice 2: AttendanceDevSeed, RequestDevSeed + IT
- 2026-12-17 11:57 — checkpoint cp-3: Slice 1: NotificationDevSeed + unit tests
- 2026-12-17 11:47 — checkpoint cp-2: plan-ok: confirm 3 assumptions + approve TASK-082
- 2026-12-17 11:47 — Plan approved by Tùng Nguyễn
- 2026-12-17 10:11 — checkpoint cp-1: plan §1-§4 + docs/qa/TASK-082.md
- 2026-12-17 10:03 — started in worktree ../HRM-TASK-082 on feature/TASK-082-bo-sung-du-lieu-mau-dev-ca-lam-xep-ca-ch (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
