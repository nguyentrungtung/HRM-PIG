---
id: TASK-025
title: Xem và tra cứu nhật ký truy cập + Báo cáo nhân sự hợp nhất
status: done
type: feature
priority: P2
tags: [ui]
size: M
template: 3
goal_ref: G6
change: 
depends_on: [TASK-017, TASK-021]
assignee:
branch: feature/TASK-025-xem-va-tra-cuu-nhat-ky-truy-cap-bao-cao
worktree: ../HRM-TASK-025
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-16 11:38
started: 2026-12-16
done: 2026-12-16
---
# TASK-025 — Xem và tra cứu nhật ký truy cập + Báo cáo nhân sự hợp nhất
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish. -->

## 1. Understand
Xây dựng hai chức năng đọc và xuất báo cáo trong module `reporting` (cùng hoàn thiện ghi nhật ký thay đổi phân quyền/tài khoản `SEC-09` và thu thập IP `SEC-15`):
1. **Xem và tra cứu nhật ký truy cập (US-51):** cho phép Quản trị và Kiểm toán tra cứu các lượt xem/thay đổi dữ liệu nhạy cảm và thay đổi vai trò/quyền (`SEC-09`) theo người thao tác (gồm cả tác nhân `"Hệ thống (tự động)"`), loại đối tượng, hồ sơ, hành động, khoảng thời gian (≤ 12 tháng theo giờ Việt Nam `Asia/Ho_Chi_Minh`), hiển thị IP người gọi (T-10 / `SEC-15`), tên trường tiếng Việt, xuất Excel chống formula injection (`SEC-14`), và tự ghi nhật ký mọi lượt xem/xuất (hỗ trợ `company_id IS NULL` cho lượt xem/xuất toàn tập đoàn).
2. **Báo cáo nhân sự hợp nhất (US-23):** cho phép xem và xuất Excel 2 sheet biến động nhân sự theo tháng (`đầu kỳ, vào, nghỉ, cuối kỳ`, `tỉ lệ nghỉ việc (%)`), số hợp đồng sắp hết hạn (≤ 30 ngày, BR-06) và cơ cấu theo loại hợp đồng (kèm cột `Chưa có HĐ` để khớp tổng 100% với `Cuối kỳ`), kèm chi tiết từng đơn vị tính theo đơn vị chính tại cuối kỳ báo cáo; có dòng **Tổng tập đoàn** khi người dùng có phạm vi toàn tập đoàn (`GROUP` / `SYSTEM_ADMIN`) và chỉ hiện dữ liệu trong phạm vi khi thuộc công ty đơn lẻ (không lộ dòng tổng tập đoàn).

Source:
- `docs/ba/stories/US-51-xem-nhat-ky-truy-cap.md`, `docs/ba/use-cases/UC-31-tra-cuu-nhat-ky-truy-cap.md`
- `docs/ba/stories/US-23-bao-cao-nhan-su-hop-nhat.md`, `docs/ba/use-cases/UC-15-xem-bao-cao-nhan-su-hop-nhat.md`
- `docs/ba/REQUIREMENTS.md` (FR-12, FR-31, FR-63, BR-01, BR-02, BR-06, BR-20, BR-42, NFR-01, NFR-04, NFR-05)
- `docs/security/THREAT-MODEL.md` (T-05, T-06, T-09, T-10, T-19, SEC-09, SEC-12, SEC-14, SEC-15), `docs/security/PII-REGISTER.md`
- `docs/architecture/data-model.md`, `docs/plan/ROADMAP.md` (TASK-008, 2026-12-09).

Sự thật đã đọc/đo trên worktree `HRM-TASK-025` (2026-12-16):
- **`audit_log` (`V202612101900__audit_log.sql`)**: bảng append-only (`revoke update, delete, truncate on audit_log from hrm_app`), bật RLS `p_audit_log_tenant`, nhưng **chưa có cột `ip_address`** (`T-10` giao cho `TASK-025`), cột `company_id` đang `NOT NULL` (sẽ vướng khi Kiểm toán `GROUP` ghi self-audit `VIEW`/`EXPORT` toàn tập đoàn không gắn 1 công ty), và constraint `action` mới chỉ cho `('VIEW_SENSITIVE', 'CREATE', 'UPDATE')`. `AuditFacade` hiện chỉ có `record(AuditEntry)`; `AuditFacadeImpl` tự tạo `Clock.systemUTC()`.
- **Ghi nhật ký trong `identity` (`SEC-09`)**: kiểm tra toàn bộ `backend/src/main/java/vn/hrmpig/identity/` hiện **chưa có lệnh `audit.record(...)` nào**, dù `identity` đã được phép phụ thuộc `audit` trong `.agent/rules/project/modules.md` (`RoleService`, `RoleAssigner`, `AccountService` cần ghi nhật ký khi sửa/xoá/gán vai trò, khoá/mở tài khoản, thu hồi phiên).
- **Ranh giới Spring Modulith (`.agent/rules/project/modules.md` & `docs/architecture/data-model.md:37`)**: `audit` ở tầng 2 (`allowedDependencies = "shared"`), hầu hết các module đều phụ thuộc `audit` → **không được** đặt controller gọi `identity`/`employee` trong `audit`. Module `reporting` nằm ở tầng đáy của DAG (chưa có thư mục trên đĩa) — `data-model.md:37` đã chỉ định `reporting` đọc `audit_log` qua `audit`. Cần cập nhật `modules.md` bổ sung `audit` vào cột `May depend on` của `reporting`.
- **Phân quyền & `RoleScope.GROUP` (`identity`)**: `Feature` hiện chưa có nhóm quyền cho nhật ký (`HR` và `MANAGER` mẫu đã có `REPORTS:VIEW`, trái BR-42). `SessionTenantResolver` bật `TenantContext.wholeGroup(groupId)` khi có vai trò `GROUP`, nhưng `CallerAccess.can(companyId, feature, action)` chỉ tra map công ty được gán trực tiếp → cần bổ sung `groupAuthorities` trên `AccountAccess`/`CallerAccess` (`hasGroupAuthority(Feature, Action)`).
- **Thu thập IP (`application.yml`)**: `server.forward-headers-strategy: framework` đã bật sẵn, nên `HttpServletRequest.getRemoteAddr()` lấy đúng IP sau proxy. Đặt `ClientIpFilter` trong `shared` giúp `AuditFacadeImpl.record(...)` tự động ghi `ip_address` cho toàn bộ các module đang gọi `AuditFacade`.
- **Tiện ích Excel**: `shared/excel/ExcelImports.java` đang được `TASK-067` chỉnh sửa song song → `TASK-025` không đụng `ExcelImports.java`, tạo riêng `shared/excel/ExcelExports.java` (chống formula injection `SEC-14`) dùng cùng `ExcelSheets.download(...)`.

## 2. Clarifications
- [x] Actor & permission — **Nhật ký truy cập**: chỉ vai trò có `AUDIT_LOGS:VIEW` (Quản trị và Kiểm toán, BR-42); nhân viên thường/HR/Quản lý không có quyền nhận 403 (AC2). **Báo cáo hợp nhất**: vai trò có `REPORTS:VIEW`; `SYSTEM_ADMIN` hoặc `hasGroupAuthority(REPORTS, VIEW)` xem toàn tập đoàn kèm dòng Tổng tập đoàn (AC4); phạm vi `COMPANY`/`UNIT` chỉ xem công ty đang làm việc (trong phạm vi dữ liệu) và **không có dòng tổng tập đoàn** (AC5). Chưa đăng nhập → 401.
- [x] Data & validation — Tra cứu nhật ký lọc theo `companyId` (tuỳ chọn khi scope `GROUP`), `actorId` (hoặc tác nhân `"SYSTEM"`), `entityType` (`EMPLOYEE`, `CONTRACT`, `ASSIGNMENT`, `DOCUMENT`, `TIMESHEET`, `TIMESHEET_DAY`, `ROLE`, `ACCOUNT`, `AUDIT_LOG`, `HEADCOUNT_REPORT`), `entityId` (khi lọc hồ sơ nhân sự X sẽ tra kèm bản ghi `EMPLOYEE` + `CONTRACT` + `ASSIGNMENT` gắn với X), `action`, `from`–`to` (`from <= to`, tối đa 12 tháng quy đổi theo `Asia/Ho_Chi_Minh`), phân trang `size <= 100`. Báo cáo hợp nhất nhận `month` dạng `YYYY-MM` (`YearMonth`), tính `opening + joined - left == closing`, `tỉ lệ nghỉ việc (%)`, `expiringContracts` (≤ 30 ngày, BR-06), cơ cấu `ContractType` (`PROBATION`, `FIXED_TERM`, `INDEFINITE`) kèm cột `Chưa có HĐ`, và drill-down theo đơn vị chính tại cuối kỳ báo cáo (`emp_assignment` `PRIMARY`, fallback `emp_employee.unit_id`).
- [x] Edge cases — Khoảng ngày > 12 tháng hoặc `from > to` → 422; `month` sai định dạng → 400; ô chuỗi Excel bắt đầu bằng `=`, `+`, `-`, `@`, `\t`, `\r` thêm tiền tố `'` (`SEC-14`); job nền không qua HTTP có `actor_id = null`, `ip_address = null` (hiển thị `"Hệ thống (tự động)"`, IP `"—"`); bản ghi self-audit `VIEW` ghi **sau** truy vấn để không tự xuất hiện trong trang vừa lọc; lượt xem/xuất toàn tập đoàn ghi `company_id = NULL` (chỉ caller `all_companies = true` mới đọc được qua RLS); công ty đã ngừng hoạt động nhưng có số liệu trong kỳ cũ vẫn hiện ở báo cáo hợp nhất.
- [x] Errors — 401 chưa đăng nhập; 403 thiếu quyền hoặc truy vấn công ty ngoài phạm vi; 422 `REPORTING_DATE_RANGE_TOO_WIDE` (> 12 tháng), `REPORTING_INVALID_DATE_RANGE` (`from > to`), `REPORTING_EXPORT_TOO_LARGE` (> 10.000 dòng xuất).
- [x] Numbers — Trang nhật ký mặc định 20, tối đa 100; khoảng ngày lọc nhật ký tối đa 12 tháng; giới hạn xuất Excel nhật ký 10.000 dòng; bổ sung index `ix_audit_log_actor` & `ix_audit_log_group_occurred` để đạt p95 < 1s (`NFR-01`); lưu trữ nhật ký ≥ 2 năm (`NFR-04`); bảng/bộ lọc responsive dùng được ở màn ≥ 360 px (`NFR-05`).
- [x] State — `audit_log` bất biến append-only (giữ nguyên `revoke update, delete, truncate`, không có endpoint sửa/xoá); báo cáo nhân sự chỉ đọc tại thời điểm xem.
- [x] Integrations — Module `reporting` gọi `AuditFacade`, `OrganizationFacade`, `EmployeeFacade`, `IdentityFacade`; `identity` gọi `AuditFacade` cho `SEC-09`; không gọi hệ thống ngoài.
- [x] Scope — Xem mục Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|

CONFIRMED: Thêm `Feature.AUDIT_LOGS` (hành động `VIEW`) vào `identity/Feature.java` và backfill quyền `AUDIT_LOGS:VIEW` cho các vai trò mẫu `ADMIN` hiện có (giữ đúng 4 vai trò mẫu theo BR-02; Quản trị tạo vai trò "Kiểm toán" chỉ tích `AUDIT_LOGS:VIEW` với phạm vi `COMPANY` hoặc `GROUP`). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Mở rộng `AuditAction` (và CHECK constraint của bảng `audit_log`) thêm `DELETE`, `VIEW` (khi tra cứu nhật ký) và `EXPORT` (khi xuất Excel nhật ký hoặc báo cáo hợp nhất); cột `fields` chỉ ghi tên tham số lọc đã dùng (không ghi giá trị nhạy cảm), và bản ghi `VIEW`/`EXPORT` được ghi sau khi truy vấn xong. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Người dùng có `REPORTS:VIEW` với phạm vi `UNIT` (như vai trò mẫu Quản lý) khi mở Báo cáo hợp nhất chỉ thấy số liệu nhân sự thuộc phạm vi đơn vị của mình trong công ty hiện tại và không có dòng tổng tập đoàn (đúng FR-12 và BR-02). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Chỉ số "HĐ sắp hết hạn" (≤ 30 ngày, BR-06) và "Cơ cấu loại HĐ" cho kỳ `MM/YYYY` được tính tại mốc `asOf = min(hôm nay, ngày cuối tháng M)` với kỳ quá khứ/hiện tại (và ngày cuối tháng M với kỳ tương lai), giúp tháng hiện tại khớp đúng màn hình Hợp đồng sắp hết hạn. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Xuất Excel nhật ký giới hạn tối đa 10.000 dòng mỗi lần tải đồng bộ (vượt ngưỡng trả `422 REPORTING_EXPORT_TOO_LARGE` yêu cầu thu hẹp bộ lọc) để bảo vệ RAM và độ trễ `NFR-01`. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Cập nhật `.agent/rules/project/modules.md` bổ sung `audit` vào cột `May depend on` của module `reporting` (khớp `docs/architecture/data-model.md:37` và giữ nguyên DAG). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Cho phép `audit_log.company_id` nhận `NULL` đối với thao tác phạm vi toàn tập đoàn (`VIEW`/`EXPORT` toàn tập đoàn hoặc thao tác vai trò/tài khoản không gắn 1 công ty), và cập nhật policy RLS `p_audit_log_tenant` cho phép `app.all_companies = 'true'` đọc bản ghi `company_id IS NULL` (người phạm vi công ty đơn lẻ không thấy); trên UI hiện `"Toàn tập đoàn"`. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Biên ngày lọc `from`/`to` của Nhật ký truy cập quy đổi theo giờ Việt Nam (`Asia/Ho_Chi_Minh`: `[from 00:00:00+07, to 23:59:59.999+07]`); giao diện và file Excel hiển thị thời điểm theo giờ VN (`dd/MM/yyyy HH:mm:ss`). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Nhật ký truy cập hỗ trợ lọc theo `Loại đối tượng`, khi lọc theo Hồ sơ nhân sự X sẽ tra kèm bản ghi `EMPLOYEE` + `CONTRACT` + `ASSIGNMENT` của X; ánh xạ tên trường kỹ thuật sang tiếng Việt trên UI/Excel (`nationalId` → `CCCD`, `bankAccount` → `Số tài khoản`, `taxCode` → `Mã số thuế`, `socialInsuranceNo` → `Số BHXH`…); hỗ trợ lọc/hiển thị tác nhân `"Hệ thống (tự động)"` (`actor_id IS NULL`, `IP = "—"`). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Bổ sung ghi nhật ký `SEC-09` trong module `identity`: `RoleService` (tạo/sửa/xoá vai trò), `RoleAssigner` (gán/đổi vai trò) và `AccountService` (khoá/mở tài khoản, thu hồi phiên) gọi `AuditFacade.record(...)`. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Báo cáo nhân sự hợp nhất bổ sung cột `Chưa có HĐ` (`closing - tổng 3 loại HĐ`) và cột `Tỉ lệ nghỉ việc (%)` (`left / ((opening + closing) / 2) × 100`); drill-down đơn vị tính nhân viên theo đơn vị chính hiệu lực tại cuối kỳ báo cáo (`emp_assignment` `PRIMARY`, fallback `emp_employee.unit_id`); giữ hiển thị công ty đã ngừng hoạt động nếu có số liệu trong kỳ cũ; quy ước biên ngày hiển thị qua tooltip; file Excel báo cáo gồm 2 sheet (`Tổng hợp theo công ty` + `Chi tiết theo đơn vị`). Cả 2 màn hình dùng bảng `scroll={{ x: 'max-content' }}` và bộ lọc xếp gọn dùng được ở màn ≥ 360 px (`NFR-05`). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Cập nhật `docs/security/PII-REGISTER.md` (dòng `audit_log` bổ sung lưu IP) và `docs/security/THREAT-MODEL.md` (`T-05`, `T-06`, `T-09`, `T-10`, `T-19`). (Tùng Nguyễn, 2026-12-16)

## Acceptance criteria
- [x] AC1 — Given HR A đã xem CCCD của X ngày 05/03 When tôi lọc theo hồ sơ X tháng 3 Then thấy bản ghi "A — xem CCCD — 05/03" kèm IP
- [x] AC2 — Given tôi là nhân viên thường When mở "Nhật ký truy cập" Then hệ thống từ chối (negative)
- [x] AC3 — Given tôi xuất kết quả lọc ra Excel When tải xong Then việc xuất được ghi vào nhật ký
- [x] AC4 — Given tôi có phạm vi toàn tập đoàn When tôi mở báo cáo hợp nhất tháng 3 Then thấy số nhân sự đầu kỳ, vào, nghỉ, cuối kỳ của từng công ty và dòng tổng
- [x] AC5 — Given tôi chỉ có phạm vi công ty A When tôi mở báo cáo hợp nhất Then chỉ thấy số liệu công ty A, không có dòng tổng tập đoàn (negative)
- [x] AC6 — Given khoảng thời gian lọc nhật ký dài hơn 12 tháng When tôi gửi yêu cầu tra cứu hoặc xuất Excel Then hệ thống từ chối 422 `REPORTING_DATE_RANGE_TOO_WIDE` (UC-31 E1)
- [x] AC7 — Given tôi là người có quyền tra cứu nhật ký với phạm vi công ty A When tôi mở danh sách nhật ký Then hệ thống chỉ trả bản ghi của công ty A và ghi nhận lượt tra cứu đó vào `audit_log` (BR-42)
- [x] AC8 — Given tôi mở báo cáo hợp nhất tháng 3 When tôi xem chi tiết đơn vị của một công ty hoặc bấm Xuất Excel Then thấy số liệu theo đơn vị + cơ cấu loại hợp đồng + HĐ sắp hết hạn, tệp Excel thoát ký tự công thức (`=`, `+`, `-`, `@`) và lượt xuất được ghi vào `audit_log` (UC-15, SEC-12, SEC-14)
- [x] AC9 — Given Quản trị tạo/sửa vai trò hoặc gán quyền trong công ty A, và một lượt truy cập diễn ra lúc 02:00 giờ Việt Nam ngày 05/03 When Kiểm toán lọc nhật ký ngày 05/03 Then thấy cả bản ghi thay đổi vai trò/quyền (SEC-09) lẫn bản ghi lúc 02:00 giờ VN (không bị sót do lệch UTC+7), kèm tên trường tiếng Việt
- [x] AC10 — Given một công ty có nhân viên điều chuyển đơn vị ở tháng 4 và 2 nhân viên cuối tháng 3 chưa có hợp đồng When mở báo cáo hợp nhất tháng 3 và xuất Excel Then bảng có cột "Chưa có HĐ" khớp tổng với "Cuối kỳ", có "Tỉ lệ nghỉ việc (%)", drill-down tháng 3 tính nhân viên theo đơn vị tại cuối tháng 3, và file Excel có đủ 2 sheet (Tổng hợp công ty + Chi tiết đơn vị)

## Out of scope
- Bảng tổng quan HR (`US-48`, thuộc backlog M2).
- Gửi báo cáo hợp nhất tự động theo lịch qua email.
- Phân vùng hoặc nén/lưu trữ lạnh `audit_log` sau 2 năm.
- Chỉnh sửa `backend/src/main/java/vn/hrmpig/shared/excel/ExcelImports.java` (đang xử lý ở `TASK-067`).

## 3. Solution
### Approach
1. **Database migrations (`V202612161200__audit_log_ip_and_actions.sql`, `V202612161210__iam_add_audit_logs_permission.sql`):**
   - Thêm `ip_address varchar(45)` vào `audit_log`, mở nullable cho `company_id` (`alter table audit_log alter column company_id drop not null`), cập nhật policy RLS `p_audit_log_tenant` cho phép `app.all_companies = 'true'` đọc dòng `company_id IS NULL` (và giữ chặn với phạm vi công ty đơn lẻ), mở rộng `audit_log_action_check` gồm `'VIEW_SENSITIVE', 'CREATE', 'UPDATE', 'DELETE', 'VIEW', 'EXPORT'`, thêm index `ix_audit_log_actor (company_id, actor_id, occurred_at desc)` và `ix_audit_log_group_occurred (group_id, occurred_at desc)`. Giữ nguyên quyền chỉ-chèn cho `hrm_app`.
   - Backfill quyền `('AUDIT_LOGS', 'VIEW')` vào `iam_role_permission` cho các vai trò mẫu `ADMIN` hiện có.
2. **`shared` & `audit` (`ClientIpFilter`, `ExcelExports`, mở rộng `AuditFacade`):**
   - `ClientIp` + `ClientIpFilter` (`Ordered.HIGHEST_PRECEDENCE + 1`): lưu `request.getRemoteAddr()` vào ThreadLocal và dọn ở `finally`.
   - `ExcelExports`: hàm dựng workbook POI + `safeCellValue` thoát tiền tố `=`, `+`, `-`, `@`, `\t`, `\r` bằng `'` (`SEC-14`), tái sử dụng `ExcelSheets.download(...)`.
   - `audit`: giữ `allowedDependencies = "shared"`; inject `Clock` và lấy `ClientIp.current()` trong `AuditFacadeImpl.record(...)`; cho phép `AuditEntry.companyId` null với thao tác toàn tập đoàn; thêm `AuditAction.DELETE`, `VIEW`, `EXPORT`; mở rộng `AuditLogRepository` với `JpaSpecificationExecutor<AuditLogEntry>` (không có update/delete); thêm `AuditFacade.search(AuditLogFilter, Pageable)` và `listForExport(AuditLogFilter, int)` (hỗ trợ lọc `entityIds` theo tập ID liên quan và tác nhân hệ thống `actorId == null`) trả DTO `AuditLogRecord`.
3. **Facade `identity`, `organization`, `employee` + `SEC-09` audit:**
   - `identity`: thêm `Feature.AUDIT_LOGS`, thêm `groupAuthorities` và `CallerAccess.hasGroupAuthority(Feature, Action)` trong `AccountAccess`/`AccessService`/`IdentityFacadeImpl`; bổ sung `AuditFacade.record(...)` trong `RoleService` (tạo/sửa/xoá vai trò), `RoleAssigner` (gán/đổi vai trò), `AccountService` (khoá/mở tài khoản, thu hồi phiên).
   - `organization`: thêm `OrganizationFacade.companies()` (`CompanySummary`) và `units(UUID companyId)` (`UnitSummary`).
   - `employee`: thêm `EmployeeFacade.headcountStats(Collection<UUID> companyIds, LocalDate start, LocalDate end, LocalDate asOf)`, `unitHeadcountStats(UUID companyId, LocalDate start, LocalDate end, LocalDate asOf)` (tính đơn vị chính tại `end` qua `emp_assignment` `PRIMARY` fallback `emp_employee.unit_id`), `employeeLabels(Collection<UUID>)`, và `employeeRelatedTargets(UUID employeeId)` (trả tập ID của `EMPLOYEE`, `CONTRACT`, `ASSIGNMENT` gắn với nhân viên X).
4. **Module mới `vn.hrmpig.reporting` (`ReportingGuard`, `AuditLogQueryService`, `HeadcountReportService`):**
   - `package-info.java`: `@ApplicationModule(allowedDependencies = {"shared", "audit", "organization", "identity", "employee"})`; thêm `ReportingFacade` ở gốc module để pass `ArchitectureTest`.
   - `AuditLogController` (`GET /audit-logs`, `GET /audit-logs/export`): kiểm `AUDIT_LOGS:VIEW` qua `ReportingGuard`, quy đổi biên `from`/`to` theo `Asia/Ho_Chi_Minh` (`≤ 12 tháng`, `from <= to`), khi lọc theo hồ sơ X mở rộng điều kiện khớp cả `CONTRACT`/`ASSIGNMENT` của X, ánh xạ nhãn trường tiếng Việt và thời gian giờ VN (`dd/MM/yyyy HH:mm:ss`), giới hạn xuất 10.000 dòng, rồi ghi `AuditAction.VIEW`/`EXPORT` bằng giao dịch `REQUIRES_NEW` (với `companyId` là công ty đang lọc hoặc `null` nếu lọc toàn tập đoàn).
   - `HeadcountReportController` (`GET /reports/headcount`, `GET /reports/headcount/export`, `GET /reports/headcount/companies/{companyId}/units`): kiểm `REPORTS:VIEW` qua `ReportingGuard`; khi có quyền `GROUP` / `SYSTEM_ADMIN` thì đọc toàn tập đoàn (`TenantContext.wholeGroup` + `REQUIRES_NEW`) và tính `groupTotal`, còn phạm vi `COMPANY`/`UNIT` chỉ trả số liệu trong phạm vi (`groupTotal = null`); tính thêm `turnoverRatePct`, `noContractCount` (`closing - tổng 3 loại HĐ`), giữ công ty đã ngừng hoạt động nếu có số liệu kỳ cũ; xuất Excel gồm 2 sheet (`Tổng hợp theo công ty` và `Chi tiết theo đơn vị`) và ghi `AuditAction.EXPORT`.
5. **OpenAPI & Frontend (`docs/api/openapi.yaml`, `frontend/src/features/reporting/`):**
   - Cập nhật `docs/api/openapi.yaml` + chạy `kit-run apigen`.
   - Tạo `features/reporting/` với `AuditLogsPage` (`/audit-logs`, đủ bộ lọc gồm `Loại đối tượng`, `Hệ thống`, hiển thị `"Toàn tập đoàn"`, tên trường tiếng Việt, phân trang server, cột IP, nút Xuất Excel) và `HeadcountReportPage` (`/reports/headcount`, chọn tháng `MM/YYYY`, bảng tổng hợp kèm `Chưa có HĐ` + `Tỉ lệ nghỉ việc (%)` + tooltip quy ước biên ngày + mở rộng chi tiết đơn vị + dòng Tổng tập đoàn chỉ hiện khi `groupTotal != null`, nút Xuất Excel 2 sheet), responsive bảng/bộ lọc ở ≥ 360 px (`NFR-05`).
   - Cập nhật `paths.ts`, `router.tsx`, `navigation.ts`, `features/access/api/useAccess.ts`, `shared/i18n/{vi,en}.ts`, `layout.test.tsx`, `router.test.tsx`.

### Alternatives considered
- Đặt `AuditLogController` trực tiếp trong module `audit`: loại vì `audit` nằm ở tầng 2 DAG (`identity`, `employee`, `organization` đều phụ thuộc `audit`), nên gọi `IdentityFacade`/`EmployeeFacade` từ `audit` sẽ gây phụ thuộc vòng và làm đỏ `ModularityTest`.
- Giữ `audit_log.company_id NOT NULL` và lấy bừa công ty đầu tiên của người kiểm toán khi lọc toàn tập đoàn: loại vì làm sai lệch ngữ nghĩa nhật ký (xem toàn tập đoàn lại ghi như chỉ xem công ty A) và hỏng hiển thị.
- Không bổ sung `SEC-09` ở `identity` trong `TASK-025`: loại vì màn Nhật ký truy cập sẽ thiếu phần cốt lõi nhất là *"ai đã cấp quyền xem dữ liệu nhạy cảm"*, không đạt kiểm tra tuân thủ `T-05`/`T-19`/`SEC-09`.

### Touches
- Migrations: `V202612161200__audit_log_ip_and_actions.sql`, `V202612161210__iam_add_audit_logs_permission.sql`
- Backend `shared`: `ClientIp.java` (mới), `ClientIpFilter.java` (mới), `ExcelExports.java` (mới)
- Backend `audit`: `AuditAction.java`, `AuditEntry.java`, `AuditFacade.java`, `AuditLogFilter.java` (mới), `AuditLogRecord.java` (mới), `AuditLogEntry.java`, `AuditLogRepository.java`, `AuditFacadeImpl.java`
- Backend `identity`: `Feature.java`, `CallerAccess.java`, `AccountAccess.java`, `AccessService.java`, `IdentityFacadeImpl.java`, `RoleService.java`, `RoleAssigner.java`, `AccountService.java`
- Backend `organization`: `CompanySummary.java` (mới), `UnitSummary.java` (mới), `OrganizationFacade.java`, `OrganizationFacadeImpl.java`
- Backend `employee`: `EmployeeLabel.java` (mới), `CompanyHeadcountStats.java` (mới), `UnitHeadcountStats.java` (mới), `EmployeeFacade.java`, `EmployeeFacadeImpl.java`, `EmployeeRepository.java`, `ContractRepository.java`, `AssignmentRepository.java`
- Backend `reporting` (mới): `package-info.java`, `ReportingFacade.java`, `ReportingFacadeImpl.java`, `ReportingErrorCode.java`, `ReportingGuard.java`, `AuditFieldLabels.java`, `AuditLogQueryService.java`, `AuditLogExcelWriter.java`, `AuditLogController.java`, `HeadcountReportService.java`, `HeadcountExcelWriter.java`, `HeadcountReportController.java`, các DTO trong `internal/dto/`
- Backend tests: `AuditLogIntegrationTest.java`, `ExcelExportsTest.java`, `HeadcountCalculatorTest.java`, `AuditLogQueryServiceTest.java`, `AuditLogQueryIntegrationTest.java` (`SEQ = 992_000_000_000L`, prefix `AUD1`/`AUD2`), `HeadcountReportIntegrationTest.java` (`SEQ = 993_000_000_000L`, prefix `RPT1`/`RPT2`)
- OpenAPI & Frontend: `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts`, `frontend/src/features/reporting/*` (mới), `shared/paths.ts`, `app/router.tsx`, `app/navigation.ts`, `features/access/api/useAccess.ts`, `shared/i18n/{vi,en}.ts`, `app/__tests__/{layout,router}.test.tsx`
- Docs: `.agent/rules/project/modules.md`, `docs/modules/audit.md`, `docs/modules/reporting.md` (mới), `docs/modules/README.md`, `docs/architecture/data-model.md`, `docs/security/THREAT-MODEL.md`, `docs/security/PII-REGISTER.md`, `docs/ba/RTM.md`, `docs/qa/TASK-025.md`.

### Risks
- Cho phép `audit_log.company_id` NULL có thể làm rò bản ghi toàn tập đoàn cho người dùng chỉ có quyền `COMPANY` nếu RLS viết sai → viết điều kiện RLS chặt `company_id is null and coalesce(current_setting('app.all_companies', true), 'false') = 'true'` và kiểm chứng trực tiếp bằng `AuditLogQueryIntegrationTest`.
- `CallerAccess.can` không kiểm được công ty B khi người dùng chỉ gán vai trò `GROUP` ở công ty A → giải quyết bằng `groupAuthorities` và test IT đúng kịch bản.
- Self-auditing `VIEW` lồng vào kết quả hoặc lỗi `readOnly` TX → tách giao dịch `REQUIRES_NEW` sau khi đọc xong.
- Xung đột nhẹ file vỏ (`openapi.yaml`, `router.tsx`, `navigation.ts`, `paths.ts`, `OrganizationFacade.java`, `AssignmentRepository.java`, `PII-REGISTER.md`, `modules.md`) với `TASK-042` chạy song song → kéo `origin/develop`, chạy `kit-run apigen` và `kit-run testcov` trước khi push.

### Slices
1. Migrations (`ip_address`, `company_id` nullable + RLS, actions, indexes, `AUDIT_LOGS:VIEW`) + `shared` (`ClientIpFilter`, `ExcelExports`) + mở rộng `audit` (`AuditFacade.search/listForExport`, IP, `Clock`) + `AuditLogIntegrationTest` & `ExcelExportsTest` → checkpoint.
2. OpenAPI (`/audit-logs*`, `/reports/headcount*`, `Feature.AUDIT_LOGS`) + `kit-run apigen` + `identity` `groupAuthorities` & `SEC-09` audit + `organization`/`employee` facade read methods (bao gồm `PRIMARY` assignment cuối kỳ & related entity IDs) → checkpoint.
3. Backend `reporting` Nhật ký truy cập (`AuditLogController`/`QueryService`/`ExcelWriter` với múi giờ VN, nhãn tiếng Việt, lọc hồ sơ/tác nhân hệ thống) + `AuditLogQueryIntegrationTest` (AC1–AC3, AC6–AC7, AC9) → checkpoint.
4. Backend `reporting` Báo cáo nhân sự hợp nhất (`HeadcountReportController`/`Service`/`ExcelWriter` 2 sheet, `Chưa có HĐ`, `Tỉ lệ nghỉ việc`) + `HeadcountReportIntegrationTest` (AC4–AC5, AC8, AC10) + `ModularityTest`/`ArchitectureTest` → checkpoint.
5. Frontend `AuditLogsPage` + `HeadcountReportPage` (responsive ≥ 360 px) + navigation/router/access/i18n + Vitest tests + living docs (`modules.md`, `docs/modules/*`, `data-model.md`, `THREAT-MODEL.md`, `PII-REGISTER.md`, `RTM.md`) + `kit-run testcov` + review → finish.

## 4. Test plan
docs/qa/TASK-025.md

## 5. Implementation steps
1. **Slice 1 (`kit/TASK-025/cp-1`):** Thêm migrations `V202612161200__audit_log_ip_and_actions.sql` (`ip_address`, `company_id` nullable + RLS `p_audit_log_tenant`, action check mở rộng, 2 index mới) và `V202612161210__iam_add_audit_logs_permission.sql` (backfill `AUDIT_LOGS:VIEW` cho `ADMIN`); dựng `ClientIp`/`ClientIpFilter` và `ExcelExports` (thoát ký tự công thức `SEC-14`) trong `shared`; mở rộng `AuditFacade`/`AuditFacadeImpl` (`Clock`, IP, nullable `companyId`, `search`, `listForExport`). Kiểm thử xanh: `AuditLogIntegrationTest`, `ClientIpFilterTest`, `ExcelExportsTest`.
2. **Slice 2 (`kit/TASK-025/cp-2`):** Cập nhật `docs/api/openapi.yaml` + chạy `kit-run apigen`; thêm `Feature.AUDIT_LOGS`, `groupAuthorities` (`CallerAccess.hasGroupAuthority`), và ghi nhật ký `SEC-09` (`IdentityAudit`) trong `RoleService`, `RoleAssigner`, `AccountService`; mở rộng `OrganizationFacade` (`companies`, `units`) và `EmployeeFacade` (`headcountStats`, `unitHeadcountStats` theo `PRIMARY` assignment tại cuối kỳ fallback `emp_employee.unit_id`, `employeeLabels`, `employeeRelatedTargets`). Kiểm thử xanh: `HeadcountCalculatorTest`, `CallerAccessTest`, `AccessIntegrationTest`.
3. **Slice 3 (`kit/TASK-025/cp-3`):** Dựng module `vn.hrmpig.reporting` (`ReportingFacade`, `ReportingGuard`, `AuditLogController`, `AuditLogQueryService`, `AuditLogExcelWriter`, `AuditFieldLabels`) với biên ngày giờ `Asia/Ho_Chi_Minh`, giới hạn ≤ 12 tháng / ≤ 10.000 dòng, ánh xạ nhãn trường tiếng Việt, tác nhân `"SYSTEM"`, và self-audit `VIEW`/`EXPORT` (`REQUIRES_NEW` sau khi đọc). Kiểm thử xanh: `AuditLogQueryServiceTest`, `AuditLogQueryIntegrationTest`.
4. **Slice 4 (`kit/TASK-025/cp-4`):** Thêm `V202612161220__org_company_allow_inactive_status.sql`, hoàn thiện `HeadcountReportController`, `HeadcountReportService`, `HeadcountExcelWriter` (tính `GROUP` total vs `COMPANY`/`UNIT`, `Chưa có HĐ`, `Tỉ lệ nghỉ việc (%)`, công ty ngừng hoạt động còn lịch sử, Excel 2 sheet + `EXPORT` audit). Kiểm thử xanh: `HeadcountReportIntegrationTest`, `ModularityTest`, `ArchitectureTest`.
5. **Slice 5 (`kit/TASK-025/cp-5`):** Xây dựng `frontend/src/features/reporting/` (`AuditLogsPage`, `HeadcountReportPage`, filter/table responsive ≥ 360 px), `paths.ts`, `router.tsx`, `navigation.ts`, `useAccess.ts`, `i18n/{vi,en}.ts`, Vitest tests (`AuditLogsPage.test.tsx`, `HeadcountReportPage.test.tsx`, `layout.test.tsx`, `router.test.tsx`), cập nhật tài liệu sống và chạy `kit-run testcov` + review + `kit-task verify`.

## 7. Result
- **Thay đổi hành vi & mã nguồn:**
  - DB & Shared: `audit_log` bổ sung `ip_address varchar(45)`, mở nullable `company_id` + RLS `p_audit_log_tenant` cho `app.all_companies = 'true'`, hành động `VIEW`/`DELETE`/`EXPORT`, backfill `AUDIT_LOGS:VIEW`, chuẩn hoá `org_company.status` `('ACTIVE','INACTIVE')`. `ClientIpFilter` ghi nhận IP; `ExcelExports` thoát ký tự đầu công thức (`= + - @ \t \r`). Không chỉnh sửa `ExcelImports.java`.
  - Identity / Organization / Employee: `CallerAccess.hasGroupAuthority`, `IdentityAudit` (`SEC-09` trên role, role-assignment, khoá/mở tài khoản, thu hồi phiên), `OrganizationFacade.companies/units`, `EmployeeFacade.headcountStats/unitHeadcountStats` (ưu tiên `emp_assignment` `PRIMARY` tại cuối kỳ fallback `emp_employee.unit_id`), `employeeLabels`, `employeeRelatedTargets`.
  - Module `reporting` (BE & FE): `AuditLogController` & `AuditLogQueryService` (`/api/v1/audit-logs`, `/export`), `HeadcountReportController` & `HeadcountReportService` (`/api/v1/reports/headcount`, `/export`, `/companies/{companyId}/units`), giao diện `/audit-logs` và `/reports/headcount` responsive ≥ 360 px.
- **Xác minh:**
  - `.agent/scripts/kit-run testcov`: Surefire `207/207` pass (gồm `ModularityTest`, `ArchitectureTest`, `AuditLogQueryServiceTest`, `HeadcountCalculatorTest`, `ExcelExportsTest`, `ClientIpFilterTest`, `CallerAccessTest`), Failsafe `262/262` pass (gồm `AuditLogIntegrationTest` 4, `AccessIntegrationTest` 14, `AuditLogQueryIntegrationTest` 6, `HeadcountReportIntegrationTest` 4), JaCoCo `coverage.min = 0.70` đạt; Frontend Vitest `44/44` files (`235/235` tests) pass, `c8 --lines 70` đạt.
  - `.agent/scripts/kit-task review`: `BLOCKER 0 · MAJOR 0 · MINOR 0`.
  - `.agent/scripts/kit-task verify`: chạy xác nhận trước khi bàn giao.
- **Docs impact:** cập nhật `.agent/rules/project/modules.md` (thêm `audit` vào phụ thuộc của `reporting`), `docs/modules/audit.md`, `docs/modules/reporting.md` (mới), `docs/modules/README.md`, `docs/architecture/data-model.md`, `docs/security/THREAT-MODEL.md` (`T-05, T-06, T-09, T-10, T-19`), `docs/security/PII-REGISTER.md`, `docs/ba/RTM.md` (`FR-12, FR-31, FR-63`), `docs/api/openapi.yaml`, `docs/qa/TASK-025.md`.
- **Follow-ups:** không.

## Risks / rollback notes

## Progress log
- 2026-12-16 15:49 — finished, PR to develop
- 2026-12-16 15:45 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — post-develop sync & testcov verified [code 8dbc190215aa]
- 2026-12-16 13:23 — checkpoint cp-7: Update QA test plan references
- 2026-12-16 13:20 — checkpoint cp-6: Final docs, review record, and QA verification
- 2026-12-16 13:11 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — self-review code & security against kit/TASK-025/base [code ef39550e4bfa]
- 2026-12-16 13:08 — checkpoint cp-5: Slice 5: frontend reporting pages, Vitest tests, living docs
- 2026-12-16 12:47 — checkpoint cp-4: Slice 4: consolidated headcount report, unit drill-down, 2-sheet Excel export
- 2026-12-16 12:36 — checkpoint cp-3: Slice 3: reporting audit log search, export, VN timezone, self-audit
- 2026-12-16 12:22 — checkpoint cp-2: Slice 2: OpenAPI, identity groupAuthorities & SEC-09, organization/employee facades
- 2026-12-16 12:03 — checkpoint cp-1: Slice 1: migrations, ClientIpFilter, ExcelExports, AuditFacade search
- 2026-12-16 11:38 — Plan approved by Tùng Nguyễn
- 2026-12-16 11:05 — started in worktree ../HRM-TASK-025 on feature/TASK-025-xem-va-tra-cuu-nhat-ky-truy-cap-bao-cao (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
