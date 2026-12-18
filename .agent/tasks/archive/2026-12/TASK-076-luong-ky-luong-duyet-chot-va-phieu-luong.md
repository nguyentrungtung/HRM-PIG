---
id: TASK-076
title: Lương: kỳ lương, duyệt chốt và phiếu lương
status: done
type: feature
priority: P1
tags: [payroll, ui]
size: M
template: 4
goal_ref: G4
change: 
depends_on: [TASK-074, TASK-075, TASK-067]
assignee:
branch: feature/TASK-076-luong-ky-luong-duyet-chot-va-phieu-luong
worktree: ../HRM-TASK-076
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-17 23:02
started: 2026-12-17
done: 2026-12-18
---
# TASK-076 — Lương: kỳ lương, duyệt chốt và phiếu lương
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
Hoàn thiện luồng vận hành kỳ lương tháng (`pay_run`) và phiếu lương (`pay_payslip`) của module `payroll` trên nền bảng công tháng đã chốt (`att_timesheet`, `AttendanceFacade`), công thức lương phiên bản hoá + bảng BH/thuế theo ngày hiệu lực (`TASK-074`) và hồ sơ lương nhân viên đã mã hoá (`TASK-075`). HR lập kỳ lương theo công ty/tháng (chặn nếu bảng công chưa chốt), tính hàng loạt theo lô 500 nhân viên qua Redis Streams `jobs:payroll` (`ADR-0005`, `Q4` < 5 phút cho 5.000 NV), rà soát, nhập thưởng/khấu trừ khác trực tiếp hoặc qua Excel và tính lại, trình duyệt qua máy duyệt chung `WorkflowFacade` (`BR-10`, `BR-11`), chốt kỳ phát hành phiếu lương và gửi thông báo/email chỉ báo có phiếu lương tuyệt đối không chứa số tiền (`BR-30`), hỗ trợ mở lại kỳ đã chốt bắt buộc nhập lý do (`BR-29`), xuất file Excel chi lương ngân hàng theo mẫu cột linh hoạt + xuất bảng lương chi tiết (`UC-20`), và cho phép từng nhân viên tự xem chi tiết / tải PDF phiếu lương tiếng Việt của riêng mình các kỳ đã chốt (`UC-21`).

### Dữ kiện đo trực tiếp từ codebase (`/Users/tungnt/Desktop/Project/HRM-TASK-076`)
- **Module `payroll` hiện có (`backend/src/main/java/vn/hrmpig/payroll/`):**
  - Đã có 4 bảng: `pay_formula_set`, `pay_tax_table`, `pay_overtime_rate` (`V202612161700__payroll_formula_and_tax.sql`) và `pay_employee_salary` (`V202612171000__payroll_employee_salary.sql` — trần Flyway hiện tại là `V202612171000`, nên migration mới bắt buộc `>= V202612171100`).
  - `SystemVariables.java` đã định nghĩa sẵn 29 biến hệ thống gồm cả `thuong` và `khau_tru_khac`. `FormulaEvaluator.java`, `FormulaSetValidator.java`, `TaxCalculator.java`, `DryRunService.java`, `TaxTableService.java`, `OvertimeRateService.java` và `EmployeeSalaryService.java` sẵn sàng tái sử dụng.
  - `PayrollDevSeed.java` (`order = 60`) đã seed bộ công thức chuẩn (10 khoản: `luong_theo_cong`, `luong_lam_them`, `tong_thu_nhap`, `bhxh_nld`, `bhyt_nld`, `bhtn_nld`, `giam_tru_gia_canh`, `thu_nhap_tinh_thue`, `thue_tncn`, `thuc_linh`), bảng BHXH 8% (trần 46.800.000) / BHYT 1,5% (trần 46.800.000) / BHTN 1% (trần 99.200.000), giảm trừ 11.000.000 / 4.400.000, biểu thuế TNCN 7 bậc và 2 hồ sơ lương mẫu.
  - `PayrollErrorCode.java` hiện có 20 mã lỗi (map đủ trong `frontend/src/features/payroll/api/errors.ts` và kiểm tra bởi `errors.test.ts`).
  - `backend/pom.xml` hiện đã có `poi-ooxml:5.4.1`, `spring-boot-starter-data-redis`, `spring-modulith-starter-jpa` (Java 21, Spring Boot 4.2.0), **chưa có thư viện tạo PDF**.
- **Module `attendance` (`backend/src/main/java/vn/hrmpig/attendance/`):**
  - `AttendanceFacade.java` hiện mới có `employeeMonthSummary(companyId, employeeId, month)` (đọc từng NV) và `standardWorkdays(companyId, month)`.
  - `TimesheetSummaryReader.java` + `TimesheetVersionStore.java` đã lưu toàn bộ ảnh chụp JSON `TimesheetResponse` (chứa mọi `TimesheetRowResponse` của tháng) trong `att_timesheet_version` khi `att_timesheet.status == CLOSED && versions > 0`. Do đó có thể mở rộng `AttendanceFacade.closedMonthSummaries(companyId, month)` đọc toàn công ty trong **1 truy vấn duy nhất**.
- **Module `employee` (`backend/src/main/java/vn/hrmpig/employee/`):**
  - `EmployeeFacade.employedBetween(companyId, from, to)` trả về `List<EmploymentSpan>` (`id`, `unitId`, `accountId`, `code`, `fullName`, `hireDate`, `leavingOn`, `units`) bao gồm cả nhân viên nghỉ giữa tháng; `EmployeeFacade.profileByAccount(accountId)` xác định hồ sơ của người đăng nhập cho `/my-payslips`.
- **Module `workflow` (`backend/src/main/java/vn/hrmpig/workflow/`):**
  - `WorkflowFacade` đã cung cấp `hasConfiguredRoute`, `submitSystemRequest`, `cancelSystemRequest`, `requestInfo`, `notificationRequestInfo`.
  - `RequestTypeTemplate.java` đang có 10 mẫu đơn (`systemOnly() = true` cho `ADVANCE_PURCHASE`, `OUTGOING_LETTER`, `MEETING_ROOM_BOOKING`), đồng bộ tự động qua `RequestTypeTemplateService` (`ApplicationRunner` + `@EventListener(CompanyCreated)`). Ràng buộc CHECK `ck_wf_request_type_template_code` (`V202612162310__workflow_add_meeting_room_template.sql`) liệt kê cứng 10 mã mẫu → cần nới CHECK để thêm `PAYROLL_RUN`.
  - `RequestPolicies.checkPeriodOpen` kiểm khoá kỳ công khi đơn có trường `DATE`/`DATE_RANGE` → trường `month` của `PAYROLL_RUN` phải là `FieldType.TEXT` (cùng các trường `FieldType.NUMBER`: `employee_count`, `total_gross`, `total_net`) để vừa hỗ trợ điều kiện rẽ nhánh duyệt theo tổng quỹ lương vừa không bị chặn bởi `PeriodLockPort` do bảng công đã chốt.
- **Module `shared/redis` & kiểm thử (`backend/src/main/java/vn/hrmpig/shared/redis/`):**
  - `RedisKeys.JOBS_PREFIX = "jobs:"` đã tồn tại, nhưng `shared/redis` mới có `RedisPubSub` (`TASK-088`), **chưa có abstraction Redis Streams**.
  - `ArchitectureTest.redisOnlyInShared` cấm mọi module ngoài `shared.redis`/`shared.cache`/`identity` import `org.springframework.data.redis.*` → bộ Producer/Consumer Redis Streams phải đặt gọn trong `vn.hrmpig.shared.redis`.
  - `IntegrationTestSupport.java` khởi chạy cả PostgreSQL 16 (`max_connections=300`) và Redis 7 (`redis:7-alpine`) thật.
- **Module `notification` (`backend/src/main/java/vn/hrmpig/notification/`):**
  - `NotificationKind.java` và CHECK `ntf_notification_kind_check` (`V202612162020__correspondence_module.sql`) hiện có 8 loại → cần thêm `PAYSLIP_PUBLISHED`.
  - `WorkflowNotificationListener.java` đã tự động lắng nghe `RequestSubmitted` và `RequestDecided` (`STEP_APPROVED`, `APPROVED`, `REJECTED`) để gửi thông báo in-app + SSE + email cho người duyệt và người gửi đơn (`HR`).
  - `NotificationService.createAndQueueEmails` hiện phát 1 `NotificationEmailRequested` riêng cho từng `notificationId` — với 5.000 phiếu lương cần gom lô (`chunk` 100 ID/sự kiện) để tránh ngập `event_publication` và cạn `HikariPool(5)` (`LESSONS.md` 2026-12-16/17).
- **Quyền & Frontend (`RoleTemplate.java`, `frontend/src/features/payroll/`, `router.tsx`, `navigation.ts`):**
  - `RoleTemplate.ADMIN` và `RoleTemplate.HR` có đủ `PAYROLL:{VIEW,CREATE,UPDATE,DELETE,APPROVE}` + `SENSITIVE:VIEW`; `MANAGER` và `EMPLOYEE` không có `PAYROLL:*` hay `SENSITIVE:VIEW`.
  - `frontend/src/shared/paths.ts`, `router.tsx`, `navigation.ts` đã có `/payroll-formula-sets`, `/payroll-formula-sets/dry-run`, `/payroll-tax-tables`; `frontend/src/shared/api/schema.d.ts` được loại khỏi ngân sách LOC qua `.gitattributes` (`linguist-generated=true`).

Source: US-34 (`docs/ba/stories/US-34-lap-ky-luong-va-ra-soat.md`), US-35 (`docs/ba/stories/US-35-duyet-chot-ky-luong-va-xuat-file-chi-luong.md`), US-36 (`docs/ba/stories/US-36-nhan-vien-xem-phieu-luong.md`), UC-20 (`docs/ba/use-cases/UC-20-tinh-duyet-va-chot-ky-luong.md`), UC-21 (`docs/ba/use-cases/UC-21-xem-phieu-luong.md`), BR-01, BR-02, BR-03, BR-10, BR-11, BR-17, BR-19, BR-20, BR-26, BR-27, BR-28, BR-29, BR-30, FR-42, FR-43, FR-44, FR-45, FR-46, NFR-08 (`docs/ba/REQUIREMENTS.md`); `docs/architecture/SOLUTION.md` (§7, §7c); `docs/architecture/data-model.md`; `.agent/rules/project/modules.md`; `docs/plan/ROADMAP.md` (TASK-068, 2026-12-16).

## 2. Clarifications
- [x] Actor & permission — HR / Kế toán lương (phạm vi toàn công ty `wholeCompany`/`wholeGroup` + `SENSITIVE:VIEW`): `PAYROLL:VIEW` (xem kỳ lương, chi tiết phiếu lương, xuất bảng lương & file chi lương ngân hàng), `PAYROLL:CREATE` (lập kỳ lương, tạo/sửa/xoá mẫu cột chi lương ngân hàng), `PAYROLL:UPDATE` (sửa thưởng/khấu trừ, nhập Excel thưởng/khấu trừ, tính lại, trình duyệt, rút lại), `PAYROLL:APPROVE` (chốt kỳ lương, mở lại kỳ đã chốt). Người duyệt kỳ lương: tài khoản được giao bước trên đơn `PAYROLL_RUN` (`REQUESTS:APPROVE` qua `WorkflowFacade`). Nhân viên (không cần `PAYROLL:*` hay `SENSITIVE:VIEW`): chỉ cần đăng nhập và có hồ sơ nhân sự liên kết (`EmployeeFacade.profileByAccount`) để xem/tải PDF phiếu lương **đã chốt** của **chính mình** (`BR-30`, `UC-21`). Thiếu đăng nhập → `401`; thiếu quyền/phạm vi/IDOR phiếu người khác → `403` (`T-04`, `SEC-07`); khác công ty → `404` qua RLS (`SEC-08`).
- [x] Data & validation — `pay_run`: duy nhất `(company_id, month)` (`month` là ngày mùng 1 `YYYY-MM-01`), lưu `status` (`DRAFT`/`PENDING_APPROVAL`/`APPROVED`/`CLOSED`), `calc_status` (`PENDING`/`CALCULATING`/`READY`/`FAILED`), `calc_generation >= 1`, `timesheet_id`, `timesheet_version`, `formula_set_id`, `formula_version`, `insurance_table_id`, `pit_table_id`, `deduction_table_id`, `config_snapshot jsonb`, tổng hợp công ty `numeric(18,0)` (`total_gross`, `total_insurance`, `total_pit`, `total_net`), `workflow_request_id`, `last_rejection_reason`, `last_reopen_reason` (`1..500`, bắt buộc khi mở lại), `@Version`. `pay_payslip`: duy nhất `(pay_run_id, employee_id)`, mã hoá AES-256-GCM (`bytea`, `ADR-0013`) toàn bộ cột tiền/ngân hàng/chi tiết (`bonus_amount`, `other_deduction_amount`, `gross_amount`, `insurance_amount`, `taxable_income_amount`, `pit_amount`, `net_amount`, `bank_account`, `detail_payload`), giới hạn thưởng/khấu trừ khác `0..100.000.000.000` VND nguyên, `adjustment_note <= 500`. `pay_bank_export_template`: duy nhất `(company_id, lower(name))`, tối đa 1 mẫu `is_default = true`/công ty, `columns jsonb` (`1..15` cột theo allowlist `BankExportField`), `transfer_note_pattern <= 200`.
- [x] Edge cases — Bảng công tháng chưa tồn tại hoặc còn `DRAFT` → chặn lập kỳ & chặn tính lại (`422 PAYROLL_TIMESHEET_NOT_CLOSED`). Lập trùng kỳ cùng tháng → `409 PAYROLL_RUN_ALREADY_EXISTS` (khoá `organization.lockCompany`). Công ty có 0 nhân viên trong tháng → kỳ vẫn lập thành `READY` với `0` dòng nhưng chặn trình duyệt (`422 PAYROLL_RUN_EMPTY`). Nhân viên chưa có `pay_employee_salary` → tính với biến lương `0` và gắn cờ `missingSalaryProfile = true` để HR rà soát. Sửa thưởng/khấu trừ hoặc mở lại đồng thời → khoá dòng `FOR UPDATE` + kiểm tra `@Version` (`409 COMMON_CONFLICT`) + kiểm tra lại `status` sau khi giữ khoá (`LESSONS.md` 2026-12-16). Job `jobs:payroll` trùng hoặc nhận message của `calc_generation` cũ → bỏ qua idempotent; lỗi mạng/DB tạm thời thử lại tối đa 5 lần với giãn cách tăng dần, quá 5 lần đẩy `jobs:dead` và đánh dấu `calc_status = FAILED` kèm `calc_error`. Nhập Excel thưởng/khấu trừ: kiểm quyền trước `ExcelImports.read`, giới hạn 10 MB / 5.000 dòng / `WorkbookGuard`, all-or-nothing (`422 COMMON_IMPORT_ROWS_INVALID`). Số tài khoản ngân hàng bắt đầu bằng `0` (vd. `0011002233445`) xuất dạng ô chuỗi để Excel không cắt số `0`, và mọi ô chuỗi đi qua `ExcelExports.safeCellValue` (`SEC-14`).
- [x] Errors — RFC 9457 `application/problem+json` với mã lỗi mới trên `PayrollErrorCode` (đồng bộ `frontend/src/features/payroll/api/errors.ts` + `errors.test.ts`): `TIMESHEET_NOT_CLOSED` (422), `RUN_ALREADY_EXISTS` (409), `RUN_NOT_FOUND` (404), `RUN_INVALID_STATE` (422), `RUN_CALCULATING` (409), `RUN_NOT_READY` (422), `RUN_EMPTY` (422), `RUN_NOT_CLOSED` (422), `REOPEN_REASON_REQUIRED` (422), `APPROVAL_ROUTE_NOT_CONFIGURED` (422), `PAYSLIP_NOT_FOUND` (404), `BANK_TEMPLATE_NOT_FOUND` (404), `BANK_TEMPLATE_DUPLICATE_NAME` (409), `BANK_TEMPLATE_INVALID` (422); cùng mã dùng chung `COMMON_FORBIDDEN` (403), `COMMON_NOT_FOUND` (404), `COMMON_CONFLICT` (409), `COMMON_IMPORT_FILE_INVALID` / `COMMON_IMPORT_ROWS_INVALID` (422).
- [x] Numbers — Tối đa 5.000 nhân viên/kỳ/công ty; tính theo lô 500 NV/transaction qua Redis Streams `jobs:payroll`, mục tiêu `Q4 < 5 phút` (ước tính ~2–10 giây cho 5.000 NV). Phân trang danh sách phiếu lương trong kỳ tối đa `100` dòng/trang (`PageResponse.MAX_SIZE`), danh sách kỳ lương và phiếu lương cá nhân mới nhất trước. Retry worker tối đa `5` lần (`ADR-0005`), backoff cấu hình qua `app.redis.streams.*` (mặc định `2000ms` ở prod, `50ms` ở test). Nhập Excel thưởng/khấu trừ ≤ 10 MB, ≤ 5.000 dòng. Lưu trữ phiếu lương vĩnh viễn theo `ADR-0015` (chỉ bút danh hoá danh tính sau 10 năm nghỉ việc).
- [x] State — Vòng đời `pay_run.status`: `DRAFT` → `PENDING_APPROVAL` (HR bấm Trình duyệt qua `WorkflowFacade`, khi `calc_status == READY && total_employees > 0`) → `APPROVED` (`PayrollWorkflowListener` nhận `RequestDecided.APPROVED`) → `CLOSED` (HR bấm Chốt kỳ, phát `PayrollRunClosed`). Đường lùi: `PENDING_APPROVAL` → `DRAFT` (người duyệt từ chối `RequestDecided.REJECTED` kèm `last_rejection_reason`, hoặc HR bấm Rút lại gọi `cancelSystemRequest`); `CLOSED` → `DRAFT` (HR bấm Mở lại bắt buộc nhập `reason`, ghi `audit_log`). Trạng thái tính nền `calc_status`: `PENDING` → `CALCULATING` → `READY` | `FAILED` (chỉ chạy trong `DRAFT`).
- [x] Integrations — `payroll` gọi đồng bộ `AttendanceFacade.closedMonthSummaries(companyId, month)` (thêm mới vào `attendance`, đúng DAG `modules.md`), `EmployeeFacade.employedBetween` / `profileByAccount`, `WorkflowFacade.hasConfiguredRoute` / `submitSystemRequest` / `cancelSystemRequest` / `requestInfo`, `OrganizationFacade.lockCompany` / `groupId`, `AuditFacade.record`, và `RedisStreamQueue` trong `shared/redis`. `payroll` nghe sự kiện `RequestDecided` từ `workflow` qua `@ApplicationModuleListener` (`PayrollWorkflowListener`, dùng `TenantSessions.apply` không mở `REQUIRES_NEW` lồng nhau — `LESSONS.md` 2026-12-16) và phát sự kiện outbox `PayrollRunClosed` (chỉ mang `runId`, `companyId`, `month`, không chứa số tiền/PII) cho `notification` (`PayrollNotificationListener`, đã có sẵn mũi tên `notification → payroll` trong `modules.md`). Đẩy job vào `jobs:payroll` thực hiện trong `TransactionSynchronizationManager.afterCommit()` (`LESSONS.md` 2026-12-17). Nếu Redis tạm lỗi khi enqueue: `afterCommit` ghi log lỗi và HR có thể bấm "Tính lại" trên kỳ `DRAFT` mà không mất dữ liệu kỳ lương; nếu SMTP lỗi khi gửi thông báo phiếu lương: `ntf_notification` trong app vẫn hiện ngay và outbox Spring Modulith tự thử lại chỉ người chưa có `email_sent_at`.
- [x] Scope — Nằm trong task: lập/tính lại kỳ lương qua `jobs:payroll`, bảng rà soát lương, sửa/nhập Excel thưởng & khấu trừ khác, trình duyệt/rút lại/nhận kết quả duyệt từ `workflow`, chốt/mở lại kỳ lương, cấu hình mẫu cột ngân hàng & xuất Excel chi lương ngân hàng + xuất bảng lương chi tiết, nhân viên xem & tải PDF phiếu lương tiếng Việt, thông báo/email không chứa số tiền, kiểm chứng bộ đối chiếu `NFR-08`. Ngoài phạm vi: xem mục `Out of scope`.

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Mẫu file chi lương ngân hàng gồm những cột nào và có cần cấu hình linh hoạt theo ngân hàng không? | Dùng mẫu cột chuẩn (`Mã NV`, `Họ tên`, `Số TK`, `Ngân hàng`, `Chi nhánh`, `Thực lĩnh`, `Nội dung CK`) kèm cấu hình cột linh hoạt theo từng ngân hàng (lưu cấu hình mẫu cột ngân hàng để HR chọn khi xuất Excel chi lương). | Tùng Nguyễn / 2026-12-17 |
| 2 | Bộ số liệu đối chiếu để kiểm chứng `NFR-08` lấy từ nguồn nào? | Dùng bộ số liệu đối chiếu tổng hợp chuẩn luật Việt Nam hiện hành (BHXH 8%/BHYT 1,5%/BHTN 1%, giảm trừ bản thân / người phụ thuộc, thuế TNCN luỹ tiến 7 bậc theo bảng hiệu lực) để kiểm chứng khớp 100% tới đơn vị đồng; giữ cơ chế dễ dàng bổ sung file đối chiếu thật từ HR sau này. | Tùng Nguyễn / 2026-12-17 |

- CONFIRMED: Xuất PDF tiếng Việt dùng `openpdf:3.0.5` + `openpdf-fonts-extra:3.0.5` (Liberation Sans `IDENTITY_H`), sinh trực tiếp không lưu S3. (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: NV chưa có hồ sơ lương vẫn tạo `pay_payslip` với lương `0` và cờ `missingSalaryProfile=true` để HR bổ sung rồi Tính lại. (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: Chốt/mở lại kỳ lương cần `PAYROLL:APPROVE` + `SENSITIVE:VIEW` (toàn công ty); `PAYROLL_RUN` bắt buộc ≥ 1 bước duyệt hoạt động. (Tùng Nguyễn, 2026-12-17)
- CONFIRMED: `pay_run` chụp bất biến `timesheet_version`; không chặn mở lại bảng công, HR bấm Tính lại kỳ `DRAFT` để cập nhật. (Tùng Nguyễn, 2026-12-17)

## Acceptance criteria
- [x] AC1 — Given bảng công tháng 3 đã chốt When tôi lập kỳ lương tháng 3 Then mọi nhân viên của công ty có dòng lương tính theo bảng công thức hiện hành
- [x] AC2 — Given bảng công tháng 4 chưa chốt When tôi lập kỳ lương tháng 4 Then hệ thống báo phải chốt bảng công trước (negative)
- [x] AC3 — Given tôi nhập thưởng 1.000.000 cho X When bấm Tính lại Then thu nhập chịu thuế và thuế TNCN của X được tính lại
- [x] AC4 — Given kỳ lương ở Chờ duyệt When người duyệt cuối cùng duyệt Then kỳ ở Đã duyệt và HR được báo
- [x] AC5 — Given kỳ lương Đã duyệt When HR chốt Then kỳ khoá, phiếu lương phát hành và nút "Xuất file chi lương" bật
- [x] AC6 — Given kỳ lương đã chốt When HR mở lại không nhập lý do Then hệ thống không cho (negative)
- [x] AC7 — Given người duyệt từ chối kèm lý do When xử lý Then kỳ về Nháp và HR thấy lý do (negative)
- [x] AC8 — Given kỳ lương tháng 3 đã chốt When tôi mở Phiếu lương Then thấy chi tiết từng khoản, công, bảo hiểm, thuế, thực lĩnh tháng 3
- [x] AC9 — Given kỳ lương tháng 4 chưa chốt When tôi mở Phiếu lương Then không thấy tháng 4 (negative)
- [x] AC10 — Given kỳ lương chốt When hệ thống gửi email Then email chỉ báo đã có phiếu lương, không chứa số tiền (negative)

## Out of scope
- Nộp tự động tờ khai BHXH / thuế cho cơ quan nhà nước (non-goal trong `PROJECT.md`).
- Lương sản phẩm/doanh số (non-goal giai đoạn 2 trong `PROJECT.md`).
- Kết nối API chuyển khoản tự động trực tiếp với ngân hàng (HR xuất file Excel và tải tay lên cổng ngân hàng theo `BR-29`, `PII-REGISTER.md`).
- Đính kèm file PDF phiếu lương hoặc hiển thị con số tiền lương trong nội dung email thông báo (bị cấm bởi `BR-30`, `AC10`).

## 3. Solution
### Approach
Triển khai theo chiều dọc (full-stack vertical slices) trên đúng ranh giới module hiện có trong `.agent/rules/project/modules.md` và `ADR-0002`, `ADR-0003`, `ADR-0005`, `ADR-0007`, `ADR-0010`, `ADR-0011`, `ADR-0013`:

1. **Hạ tầng Redis Streams dùng chung (`vn.hrmpig.shared.redis`)**:
   - Thêm interface `RedisStreamQueue` (`enqueue`, `subscribe`, `StreamJob`, `StreamJobHandler`), cấu hình `RedisStreamProperties` (`app.redis.streams.*`), triển khai `SpringRedisStreamQueue` + `RedisStreamConfig` gọn trong `shared.redis` để tuân thủ `ArchitectureTest.redisOnlyInShared`.
   - Consumer group `hrm` tạo idempotent (`XGROUP CREATE ... MKSTREAM`), đọc `XREADGROUP`, `XACK` khi xong; lỗi tạm thời thử lại tối đa 5 lần với backoff luỹ thừa, quá 5 lần đẩy vào `jobs:dead` + gọi callback `onDeadLetter` để `pay_run` cập nhật `calc_status = FAILED`, và đóng vòng lặp sạch khi `@PreDestroy` / `ContextClosedEvent`.
2. **Mở rộng cổng chéo module tối thiểu (đúng DAG `modules.md`)**:
   - `attendance`: thêm record `ClosedMonthTimesheet` (`timesheetId`, `versionNumber`, `closedAt`, `standardWorkdays`, `Map<UUID, EmployeeTimesheetSummary> byEmployeeId`) và `AttendanceFacade.closedMonthSummaries(UUID companyId, YearMonth month)` đọc 1 lần từ ảnh chụp `TimesheetVersionStore` của bảng công `CLOSED` (trả `Optional.empty()` nếu bảng công chưa tồn tại hoặc còn `DRAFT`).
   - `workflow`: bổ sung `RequestTypeTemplate.PAYROLL_RUN("Duyệt kỳ lương", ...)` với `systemOnly() = true` và 4 trường hệ thống `month` (`TEXT`), `employee_count` (`NUMBER`), `total_gross` (`NUMBER`), `total_net` (`NUMBER`) — không dùng trường `DATE` để tránh `PeriodLockPort` chặn khi bảng công đã chốt; `RequestTypeTemplateService` tự bù loại đơn này cho các công ty có sẵn.
   - `payroll` public API: thêm sự kiện miền `PayrollRunClosed(UUID runId, UUID companyId, String month)` (chỉ ID và tháng, 0 PII/tiền) và `PayrollFacade.payslipRecipientAccountIds(UUID companyId, UUID runId)`.
   - `notification`: thêm `NotificationKind.PAYSLIP_PUBLISHED`, tạo `PayrollNotificationListener` nghe `PayrollRunClosed` tạo thông báo `"Phiếu lương tháng MM/YYYY đã phát hành"` dẫn tới `/my-payslips?month=YYYY-MM` tuyệt đối không có số tiền (`BR-30`, `AC10`), và gom lô `NotificationEmailRequested` theo chunk 100 ID trong `NotificationService` để gửi 5.000 người không làm kẹt `HikariPool(5)`.
3. **Lược đồ DB & mã hoá tại chỗ (`V202612171100__payroll_runs_and_payslips.sql`)**:
   - Nới CHECK `ck_wf_request_type_template_code` (+ `'PAYROLL_RUN'`) và `ntf_notification_kind_check` (+ `'PAYSLIP_PUBLISHED'`).
   - Tạo 3 bảng `pay_run`, `pay_payslip`, `pay_bank_export_template` với `group_id`, `company_id`, khoá chính UUIDv7 (`ADR-0008`), `@Version`, và `ENABLE/FORCE ROW LEVEL SECURITY` theo `app_company_visible(group_id, company_id)`.
   - Mọi cột tiền lương, số tài khoản và payload chi tiết trên `pay_payslip` lưu `bytea` mã hoá AES-256-GCM qua `EncryptedStringConverter` (`ADR-0013`).
4. **Động cơ tính lương, worker theo lô 500 NV & kiểm chứng `NFR-08`**:
   - `PayrollCalculationEngine` tái sử dụng trực tiếp `FormulaSetValidator`, `FormulaEvaluator`, `TaxCalculator`, `SystemVariables` để tính từng nhân viên từ ảnh chụp bảng công đã chốt + hồ sơ lương hiệu lực tại `month.atEndOfMonth()` + `thuong` / `khau_tru_khac` + bảng BH/thuế/OT hiệu lực; trích xuất nhất quán `gross`, `insurance`, `taxableIncome`, `pit`, `net` cùng danh sách đầy đủ từng khoản vào `detail_payload`.
   - `PayrollCalculationWorker` tiêu thụ `jobs:payroll`, xử lý lô 500 nhân viên/transaction, idempotent theo `(runId, calcGeneration)`, giữ nguyên `bonusAmount`/`otherDeductionAmount`/`adjustmentNote` đã nhập khi tính lại, và cập nhật `processed_employees` theo từng lô để UI hiển thị tiến độ trực tiếp.
   - `PayrollNfr08VerificationTest` nạp fixture JSON có cấu trúc `backend/src/test/resources/payroll/nfr08-reference-cases.json` kiểm chứng khớp 100% tới đơn vị đồng (1 VND) trên toàn bộ kịch bản luật VN hiện hành (BHXH 8%/BHYT 1,5%/BHTN 1% có áp trần, giảm trừ gia cảnh, thuế TNCN 7 bậc, OT 150/200/300%, nghỉ phép/không lương, thưởng/khấu trừ) và cho phép bổ sung file đối chiếu thật từ HR mà không phải sửa code test.
5. **Vòng đời kỳ lương, điều chỉnh thưởng/khấu trừ & phê duyệt**:
   - `PayrollRunService`: lập kỳ (`202 Accepted`, đẩy `jobs:payroll` trong `TransactionSynchronizationManager.afterCommit()`), tính lại toàn kỳ (`202 Accepted`), trình duyệt (`WorkflowFacade.submitSystemRequest` — chặn nếu chưa cấu hình tuyến duyệt hoặc tự duyệt ngay), rút lại (`WorkflowFacade.cancelSystemRequest`), chốt kỳ (`APPROVED → CLOSED`, phát `PayrollRunClosed`), mở lại (`CLOSED → DRAFT` bắt buộc `reason`).
   - `PayrollWorkflowListener` (`@ApplicationModuleListener` dùng `TenantSessions.apply`): nhận `RequestDecided` → khoá `pay_run` (`FOR UPDATE`), kiểm lại `status == PENDING_APPROVAL`, chuyển sang `APPROVED` (`AC4`) hoặc `DRAFT` + lưu `last_rejection_reason` (`AC7`).
   - `PayslipAdjustmentService`: sửa trực tiếp thưởng/khấu trừ khác của 1 nhân viên trong kỳ `DRAFT` và tính lại tức thì dòng lương + tổng kỳ (`AC3`); hỗ trợ tải mẫu & nhập Excel thưởng/khấu trừ khác (all-or-nothing qua `ExcelImports`, kiểm quyền trước khi đọc file).
6. **Xuất Excel ngân hàng linh hoạt, bảng lương chi tiết, PDF phiếu lương tiếng Việt & cổng tự phục vụ nhân viên**:
   - `BankExportTemplateService`: quản lý mẫu cột xuất chi lương ngân hàng theo công ty (mặc định 7 cột chuẩn: `Mã NV`, `Họ tên`, `Số TK`, `Ngân hàng`, `Chi nhánh`, `Thực lĩnh`, `Nội dung CK`; HR có thể tạo/sửa/xoá mẫu cho từng ngân hàng như VCB/TCB/BIDV với thứ tự cột, tiêu đề và mẫu nội dung CK).
   - `PayrollExportService`: xuất file Excel chi lương ngân hàng (chỉ cho phép khi `CLOSED` — `AC5`, `SEC-14` `safeCellValue`, giữ nguyên số `0` đầu của `Số TK`, ghi `AuditAction.EXPORT`) và xuất bảng lương chi tiết (`UC-20 A2`).
   - `PayslipPdfRenderer`: dùng `com.github.librepdf:openpdf:3.0.5` + `com.github.librepdf:openpdf-fonts-extra:3.0.5` (giấy phép LGPL-3.0/MPL-2.0 — **thư viện mới trong `backend/pom.xml`**, lý do: JDK chuẩn và `pom.xml` hiện không có thư viện xuất PDF, OpenPDF nhẹ, hỗ trợ bảng biểu `PdfPTable` gọn và phông Liberation Sans Unicode tiếng Việt qua `BaseFont.IDENTITY_H` + `Normalizer.Form.C`).
   - `MyPayslipService` & `MyPayslipController`: `/api/v1/my-payslips`, `/api/v1/my-payslips/{payslipId}`, `/api/v1/my-payslips/{payslipId}/pdf` — lọc cứng theo `employeeId` của chính người đăng nhập và `pay_run.status == CLOSED` (`AC8`, `AC9`, `BR-30`, `T-04`), ghi `audit_log` không lộ số tiền.
7. **Hợp đồng API & Frontend (`docs/api/openapi.yaml`, `frontend/src/features/payroll/`)**:
   - Cập nhật OpenAPI 3.1 contract-first, kiểm `kit-run api` (Spectral) + `oasdiff`, chạy `kit-run apigen` sinh `schema.d.ts`.
   - Thêm 3 trang lazy-loaded: `/payroll-runs` (`PayrollRunsPage`), `/payroll-runs/:id` (`PayrollRunDetailPage` với bảng rà soát, modal sửa/nhập Excel thưởng-khấu trừ, luồng duyệt, modal chốt/mở lại, modal xuất file ngân hàng + cấu hình mẫu ngân hàng), và `/my-payslips` (`MyPayslipsPage` dưới nhóm menu "Cá nhân" với bộ chọn kỳ, chi tiết khoản lương & nút "Tải PDF"). Tuân thủ đầy đủ 4 trạng thái UI, tương phản WCAG 2.1 AA, khoá double-click bằng `useRef` và kiểm Playwright + axe-core.

### Alternatives considered
1. **Tính lương đồng bộ trong HTTP request thay vì Redis Streams `jobs:payroll`**:
   - *Bị loại:* Với 5.000 nhân viên (`Q4`), request đồng bộ dễ vượt timeout proxy/Tomcat, chặn thread người dùng, không báo được tiến độ và trái `ADR-0005` / `SOLUTION.md §7`. Redis Streams chạy nền theo lô 500 NV đáp ứng `Q4 < 5 phút`, có retry 5× và `jobs:dead`.
2. **Dùng Apache PDFBox (`org.apache.pdfbox:pdfbox:3.0.8`) hoặc sinh PDF phía trình duyệt (`window.print` / `jsPDF`) thay vì OpenPDF 3.0.5**:
   - *Bị loại:* PDFBox là API đồ hoạ mức thấp phải tự tính toạ độ X/Y, căn lề, xuống dòng và ngắt trang cho bảng phiếu lương (~2–3× mã nguồn và dễ lỗi tràn dòng với tên khoản lương dài); sinh PDF phía trình duyệt không tạo file nhất quán trên mọi thiết bị/trình duyệt và bỏ qua kiểm soát tải/nhật ký `AuditAction.EXPORT` ở server. OpenPDF 3.0.5 (LGPL-3.0/MPL-2.0) + `openpdf-fonts-extra` gọn, hợp Java 21 và không cần commit file font `.ttf`.
3. **Lưu sẵn 5.000 file PDF phiếu lương vào Garage S3 khi chốt kỳ lương**:
   - *Bị loại:* Tốn thời gian chốt kỳ, phát sinh chi phí quét/lưu S3 và rác file khi HR mở lại kỳ rồi chốt lại; sinh PDF trực tiếp khi nhân viên bấm "Tải PDF" (~20 ms/phiếu) luôn nhất quán với phiên bản chốt hiện tại và kiểm tra quyền thời gian thực.
4. **Để cột tiền lương trên `pay_payslip` dạng `numeric(18,0)` không mã hoá để dễ `SUM()` trong SQL**:
   - *Bị loại:* Trái `BR-03`, `ADR-0013` và `docs/security/PII-REGISTER.md` (lương và phiếu lương là dữ liệu nhạy cảm mã hoá AES-256-GCM cấp trường). Tổng hợp công ty (`total_gross`, `total_insurance`, `total_pit`, `total_net`) đã tính sẵn trên `pay_run` trong lúc worker kết sổ lô, nên không cần `SUM()` cột tiền trên `pay_payslip`.
5. **Viết cứng một mẫu cột Excel ngân hàng duy nhất hoặc xuất CSV không cấu hình**:
   - *Bị loại:* Không đáp ứng yêu cầu đã chốt từ người dùng (Q1: mẫu chuẩn 7 cột kèm cấu hình cột linh hoạt theo từng ngân hàng) và CSV dễ bị Excel cắt số `0` đầu của số tài khoản ngân hàng.

### Touches
- **Backend — Dependencies & Config:**
  - `backend/pom.xml` (thêm `com.github.librepdf:openpdf:3.0.5`, `com.github.librepdf:openpdf-fonts-extra:3.0.5`)
  - `backend/src/main/resources/application.yml` (thêm cấu hình `app.redis.streams.*`)
- **Backend — Shared Redis Streams:**
  - `backend/src/main/java/vn/hrmpig/shared/redis/` (`RedisStreamQueue.java`, `RedisStreamProperties.java`, `SpringRedisStreamQueue.java`, `RedisStreamConfig.java`)
- **Backend — Cross-module minimal ports/listeners:**
  - `backend/src/main/java/vn/hrmpig/attendance/` (`ClosedMonthTimesheet.java`, `AttendanceFacade.java`, `internal/service/AttendanceFacadeImpl.java`, `internal/service/timesheet/TimesheetSummaryReader.java`)
  - `backend/src/main/java/vn/hrmpig/workflow/` (`internal/entity/RequestTypeTemplate.java` thêm `PAYROLL_RUN`)
  - `backend/src/main/java/vn/hrmpig/notification/` (`internal/entity/NotificationKind.java` thêm `PAYSLIP_PUBLISHED`, `internal/service/NotificationService.java` chunked email outbox, `internal/service/PayrollNotificationListener.java`)
- **Backend — Database migration:**
  - `backend/src/main/resources/db/migration/V202612171100__payroll_runs_and_payslips.sql` (`pay_run`, `pay_payslip`, `pay_bank_export_template`, RLS, CHECK `wf_request_type` & `ntf_notification`)
- **Backend — Payroll module (`backend/src/main/java/vn/hrmpig/payroll/`):**
  - Public: `PayrollRunClosed.java`, `PayrollFacade.java`, `internal/service/PayrollFacadeImpl.java`
  - Entities & Repositories: `PayrollRun.java`, `PayrollRunStatus.java`, `PayrollCalcStatus.java`, `Payslip.java`, `BankExportTemplate.java`, `BankExportField.java`, `PayrollRunRepository.java`, `PayslipRepository.java`, `BankExportTemplateRepository.java`
  - Services: `PayrollCalculationEngine.java`, `PayrollCalculationWorker.java`, `PayrollRunService.java`, `PayrollWorkflowListener.java`, `PayslipAdjustmentService.java`, `BankExportTemplateService.java`, `PayrollExportService.java`, `PayslipPdfRenderer.java`, `MyPayslipService.java`, cập nhật `PayrollGuard.java`, `PayrollErrorCode.java`, `PayrollDevSeed.java`
  - Controllers & DTOs: `PayrollRunController.java`, `BankExportTemplateController.java`, `MyPayslipController.java` + request/response DTOs
  - Endpoints mới (prefix `/api/v1`):
    - `GET/POST /companies/{companyId}/payroll-runs`
    - `GET /companies/{companyId}/payroll-runs/{runId}`
    - `GET /companies/{companyId}/payroll-runs/{runId}/payslips`
    - `GET /companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}`
    - `GET /companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}/pdf`
    - `PATCH /companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}`
    - `GET /payroll-adjustment-import-template`
    - `POST /companies/{companyId}/payroll-runs/{runId}/adjustments/import`
    - `POST /companies/{companyId}/payroll-runs/{runId}/recalculate`
    - `POST /companies/{companyId}/payroll-runs/{runId}/submit`
    - `POST /companies/{companyId}/payroll-runs/{runId}/withdraw`
    - `POST /companies/{companyId}/payroll-runs/{runId}/close`
    - `POST /companies/{companyId}/payroll-runs/{runId}/reopen`
    - `GET /companies/{companyId}/payroll-runs/{runId}/export` (bảng lương chi tiết Excel)
    - `GET /companies/{companyId}/payroll-runs/{runId}/bank-export` (file chi lương ngân hàng Excel)
    - `GET/POST /companies/{companyId}/payroll-bank-templates`, `PUT/DELETE /companies/{companyId}/payroll-bank-templates/{templateId}`
    - `GET /my-payslips`, `GET /my-payslips/{payslipId}`, `GET /my-payslips/{payslipId}/pdf`
- **API contract & Frontend:**
  - `docs/api/openapi.yaml`, `frontend/src/shared/api/schema.d.ts` (generated)
  - `frontend/src/shared/paths.ts`, `frontend/src/app/router.tsx`, `frontend/src/app/navigation.ts`, `frontend/src/shared/i18n/vi.ts`, `frontend/src/shared/i18n/en.ts`
  - `frontend/src/features/payroll/` (`index.ts`, `api/errors.ts`, `api/usePayrollRuns.ts`, `api/useMyPayslips.ts`, `pages/PayrollRunsPage.tsx`, `pages/PayrollRunDetailPage.tsx`, `pages/MyPayslipsPage.tsx`, `components/PayrollRunHeader.tsx`, `components/PayslipTable.tsx`, `components/PayslipDetailDrawer.tsx`, `components/PayslipAdjustmentModal.tsx`, `components/AdjustmentImportModal.tsx`, `components/BankExportModal.tsx`, `components/ReopenPayrollModal.tsx`)
- **Living docs (Bước 7):** `docs/modules/payroll.md`, `docs/modules/attendance.md`, `docs/modules/workflow.md`, `docs/modules/notification.md`, `docs/architecture/data-model.md`, `docs/architecture/SOLUTION.md`, `.agent/rules/project/modules.md`, `docs/security/PII-REGISTER.md`, `docs/security/THREAT-MODEL.md`, `docs/ba/RTM.md`.
- **Ai phụ thuộc:** `notification` phụ thuộc `PayrollRunClosed` & `PayrollFacade`; `reporting`/`ModularityTest`/`ArchitectureTest` kiểm tra ranh giới module và lớp.

### Risks
- **R1 — Race condition giữa commit `pay_run` và worker Redis Streams `jobs:payroll`:** Nếu `XADD` chạy trong transaction trước khi commit, worker có thể đọc chưa thấy dòng `pay_run` hoặc thấy `calc_generation` cũ.
  - *Giảm thiểu:* Chỉ `XADD` trong `TransactionSynchronizationManager.registerSynchronization` (`afterCommit()`, không dùng `@TransactionalEventListener` tránh deadlock HikariPool — `LESSONS.md` 2026-12-17); worker bỏ qua idempotent nếu `calc_generation` không khớp và retry 5× nếu lỗi tạm thời.
- **R2 — Cạn `HikariPool(5)` khi phát 5.000 email thông báo phiếu lương hoặc chạy song song nhiều batch:**
  - *Giảm thiểu:* Worker tính 500 NV/transaction ngắn tuần tự trên từng lô; `PayrollNotificationListener` dùng `TenantSessions.apply` trên transaction hiện tại (không `REQUIRES_NEW` lồng nhau) và `NotificationService` gom `NotificationEmailRequested` theo lô 100 ID.
- **R3 — Lộ số tiền lương hoặc IDOR phiếu lương (`BR-03`, `BR-30`, `T-04`, `SEC-07`):**
  - *Giảm thiểu:* Mã hoá AES-256-GCM toàn bộ cột tiền/STK/chi tiết trên `pay_payslip`; kiểm tra nghiêm ngặt `payslip.employeeId == self.id` + `run.status == CLOSED` ở `MyPayslipService`; không ghi giá trị tiền trong `audit_log` và không đưa bất kỳ con số tiền lương nào vào nội dung `Notification`/`SimpleMailMessage` (kiểm tự động bằng integration test AC10 + kiểm raw ciphertext DB + RLS test 2 công ty).
- **R4 — Lỗi hiển thị dấu tiếng Việt hoặc thiếu glyph khi xuất PDF trên container Linux không cài font hệ thống:**
  - *Giảm thiểu:* Nhúng trực tiếp phông Liberation Sans từ `openpdf-fonts-extra` với `BaseFont.IDENTITY_H` + `Normalizer.Form.C`; viết unit test trích xuất văn bản/byte PDF và khẳng định chứa chuỗi tiếng Việt có dấu đầy đủ (vd. `"Nguyễn Văn Đạt"`, `"Thực lĩnh"`, `"Thuế TNCN"`).
- **R5 — Xung đột `AtomicLong SEQ` / `employeeCodePrefix` hoặc `reset(mail)` làm flaky CI `kit-run testcov` (`LESSONS.md` 2026-12-17):**
  - *Giảm thiểu:* Cấp dải `SEQ` riêng chưa ai dùng (`976_000_000_000L` cho `PayrollRunIntegrationTest`, `977_000_000_000L` cho `MyPayslipIntegrationTest`), sinh mã công ty bằng `HrFixture.suffix().substring(0, 6)`, tuyệt đối không gọi `reset(mail)` / `doNothing().when(mail).send(...)` trong `@BeforeEach`, chạy `kit-run testcov` và Playwright trước khi `finish`.
- **R6 — Ngân sách kích thước task (`size_loc_m: 8500`) và giới hạn checkpoint (`500 LOC`):**
  - *Giảm thiểu:* Chia 12 slice nhỏ đều nhau (~300–480 weighted LOC/slice, tổng ước tính ~5.400 weighted LOC, còn ~3.100 LOC dự phòng cho review/fix), tái sử dụng tối đa `FormulaEvaluator`, `TaxCalculator`, `ExcelImports`, `ExcelExports`, `WorkflowFacade`, và kiểm `kit-task size` sau mỗi checkpoint.
- **Rollback:** Toàn bộ thay đổi nằm trên nhánh `feature/TASK-076-*` với restore point `kit/TASK-076/base` và từng checkpoint `cp-N`; migration `V202612171100` chỉ thêm bảng mới và mở rộng CHECK constraint theo hướng tương thích ngược nên rollback an toàn trước khi merge.

### Slices
Mỗi slice tuân thủ TDD (tests đỏ → code xanh → `kit-run check` → `kit-task checkpoint`), giữ ≤ `500` weighted LOC/slice (test tính 50%; `schema.d.ts` miễn tính theo `.gitattributes`), tổng ước tính **~5.400 weighted LOC** (≈ 64% ngân sách `size_loc_m: 8500`):

1. **Slice 1 — Hạ tầng Redis Streams (`shared/redis`) + Migration `V202612171100` + Entities/Repositories + RLS test** (~460 weighted LOC):
   - `RedisStreamQueue`, `SpringRedisStreamQueue`, `RedisStreamConfig`, `RedisStreamProperties`, unit/IT retry 5× & `jobs:dead` + `ArchitectureTest`.
   - `V202612171100__payroll_runs_and_payslips.sql`, entities `PayrollRun`, `Payslip`, `BankExportTemplate`, repositories và mở rộng `PayrollRepositoryIntegrationTest` kiểm tra RLS 2 công ty.
2. **Slice 2 — Cổng chéo module (`attendance`, `workflow`, `notification`)** (~340 weighted LOC):
   - `AttendanceFacade.closedMonthSummaries` + test; `RequestTypeTemplate.PAYROLL_RUN` + test template service; `PayrollRunClosed`, `PayrollFacade.payslipRecipientAccountIds`, `NotificationKind.PAYSLIP_PUBLISHED`, `PayrollNotificationListener`, batching chunk 100 ID trong `NotificationService` + test nội dung email không chứa số tiền (`AC10`).
3. **Slice 3 — Động cơ tính lương, `PayrollCalculationWorker` (lô 500 NV) & kiểm chứng `NFR-08`** (~480 weighted LOC):
   - `PayrollCalculationEngine`, `PayrollCalculationWorker`, fixture `nfr08-reference-cases.json` + `PayrollNfr08VerificationTest` (khớp 100% tới 1 VND) + worker batch/idempotency test.
4. **Slice 4 — Vòng đời kỳ lương (`create`, `recalculate`, `submit`, `withdraw`, `close`, `reopen`) & `PayrollWorkflowListener`** (~490 weighted LOC):
   - `PayrollRunService`, `PayrollWorkflowListener`, cập nhật `PayrollGuard` / `PayrollErrorCode`, `PayrollRunController` + integration test bao phủ `AC1`, `AC2`, `AC4`, `AC5`, `AC6`, `AC7`, `AC10`, concurrency & state transitions.
5. **Slice 5 — Điều chỉnh thưởng/khấu trừ trực tiếp + nhập Excel thưởng/khấu trừ (`AC3`)** (~410 weighted LOC):
   - `PayslipAdjustmentService` (inline edit + tính lại tức thì + tải mẫu & import Excel all-or-nothing) + integration test `AC3`, boundary & permission-before-read.
6. **Slice 6 — Mẫu cột chi lương ngân hàng linh hoạt + xuất Excel chi lương ngân hàng & bảng lương chi tiết (`AC5`, `UC-20 A2`)** (~450 weighted LOC):
   - `BankExportTemplateService`, `BankExportTemplateController`, `PayrollExportService`, cập nhật `PayrollDevSeed` seed 2 mẫu ngân hàng + integration test kiểm tra khoá xuất khi chưa chốt, giữ nguyên số `0` đầu STK, `ExcelExports.safeCellValue` (`SEC-14`), và `audit_log` `EXPORT`.
7. **Slice 7 — Sinh PDF phiếu lương tiếng Việt (`openpdf`) & cổng tự phục vụ nhân viên `/my-payslips` (`AC8`, `AC9`, `UC-21`)** (~440 weighted LOC):
   - Thêm `openpdf:3.0.5` + `openpdf-fonts-extra:3.0.5` vào `backend/pom.xml`, `PayslipPdfRenderer`, `MyPayslipService`, `MyPayslipController` + `MyPayslipIntegrationTest` (chỉ thấy kỳ `CLOSED`, chặn IDOR người khác `403`, kiểm PDF Unicode tiếng Việt & `audit_log`).
8. **Slice 8 — Hợp đồng OpenAPI 3.1 (`docs/api/openapi.yaml`) + `kit-run apigen` + Frontend API hooks, error map, routes, nav & i18n** (~460 weighted LOC):
   - Cập nhật `openapi.yaml` (pass Spectral + `oasdiff`), sinh `schema.d.ts`, thêm `usePayrollRuns.ts`, `useMyPayslips.ts`, cập nhật `errors.ts` + `errors.test.ts`, `paths.ts`, `router.tsx`, `navigation.ts`, `vi.ts`, `en.ts`.
9. **Slice 9 — Frontend `PayrollRunsPage` + `PayrollRunDetailPage` (header trạng thái, tiến độ tính nền, bảng rà soát, drawer chi tiết)** (~480 weighted LOC):
   - Giao diện danh sách kỳ lương, lập kỳ lương tháng, thanh tiến độ tính nền, timeline duyệt, bảng phiếu lương có lọc/tìm kiếm/cảnh báo thiếu hồ sơ lương và drawer xem chi tiết từng khoản.
10. **Slice 10 — Frontend modals thao tác HR (sửa/import thưởng-khấu trừ, mở lại có lý do, xuất file chi lương + cấu hình mẫu ngân hàng)** (~470 weighted LOC):
    - `PayslipAdjustmentModal`, `AdjustmentImportModal`, `ReopenPayrollModal`, `BankExportModal` (chọn & quản lý cấu hình cột ngân hàng) kèm component test `payroll-runs.test.tsx` (đủ 4 trạng thái UI & phân quyền).
11. **Slice 11 — Frontend `MyPayslipsPage` (chọn kỳ, xem chi tiết, tải PDF) + component test + Playwright E2E & WCAG 2.1 AA** (~480 weighted LOC):
    - `MyPayslipsPage.tsx`, `my-payslips.test.tsx`, và `frontend/e2e/payroll-runs.spec.ts` (luồng HR lập/sửa/duyệt/chốt/xuất + luồng nhân viên xem/tải PDF + kiểm axe-core sáng/tối & 360px không tràn ngang).
12. **Slice 12 — Verify, Review, Security & Living Docs (`§7 Docs impact`)** (~250 weighted LOC):
    - Chạy `kit-run testcov`, `kit-run api`, `kit-run arch`, Playwright E2E, `kit-review` + `kit-security`, cập nhật đầy đủ các tài liệu sống trong bảng `Docs impact` và `kit-task verify`.

## 4. Test plan
Xem ma trận kiểm thử đầy đủ (Core 6 Test Matrix, ánh xạ từng `AC1`–`AC10`, `NFR-08`, mẫu ngân hàng, PDF tiếng Việt, RLS, concurrency và E2E/a11y) tại [docs/qa/TASK-076.md](../../docs/qa/TASK-076.md). Các bài test sẽ được viết trước (đỏ) ở mỗi slice trước khi cài đặt mã nguồn.

## 5. Implementation steps
1. Slice 1 — Hạ tầng Redis Streams (`shared/redis`) + Migration `V202612171100` + Entities/Repositories + RLS test
2. Slice 2 — Cổng chéo module (`attendance`, `workflow`, `notification`)
3. Slice 3 — Động cơ tính lương, `PayrollCalculationWorker` (lô 500 NV) & kiểm chứng `NFR-08`
4. Slice 4 — Vòng đời kỳ lương (`create`, `recalculate`, `submit`, `withdraw`, `close`, `reopen`) & `PayrollWorkflowListener`
5. Slice 5 — Điều chỉnh thưởng/khấu trừ trực tiếp + nhập Excel thưởng/khấu trừ (`AC3`)
6. Slice 6 — Mẫu cột chi lương ngân hàng linh hoạt + xuất Excel chi lương & bảng lương chi tiết (`AC5`, `UC-20 A2`)
7. Slice 7 — Sinh PDF phiếu lương tiếng Việt (`openpdf`) & cổng tự phục vụ nhân viên `/my-payslips` (`AC8`, `AC9`, `UC-21`)
8. Slice 8 — OpenAPI 3.1 (`docs/api/openapi.yaml`) + `kit-run apigen` + Frontend API/routes/nav/i18n/errors
9. Slice 9 — Frontend `PayrollRunsPage` + `PayrollRunDetailPage`
10. Slice 10 — Frontend modals HR (`PayslipAdjustment`, `AdjustmentImport`, `Reopen`, `BankExport` + quản lý mẫu ngân hàng) & `payroll-runs.test.tsx`
11. Slice 11 — Frontend `MyPayslipsPage` + `my-payslips.test.tsx` + Playwright E2E (`payroll-runs.spec.ts`) & WCAG 2.1 AA
12. Slice 12 — `kit-run testcov` + `kit-review` + `kit-security` + cập nhật sống `§7 Docs impact` + `kit-task verify`

## 7. Result
Hoàn thành trọn vẹn toàn bộ 12 slice (backend + Redis Streams + DB RLS/AES-256-GCM + OpenPDF tiếng Việt + OpenAPI 3.1 + Frontend HR & Employee + kiểm chứng NFR-08 + E2E WCAG 2.1 AA) cho kỳ lương tháng, phê duyệt, chốt/mở lại, xuất chi lương ngân hàng linh hoạt và phiếu lương cá nhân (`US-34`, `US-35`, `US-36`, `UC-20`, `UC-21`, `BR-29`, `BR-30`, `FR-42`–`FR-46`, `NFR-08`).

- **Xác minh tự động:**
  - `kit-run testcov` (toàn bộ unit + integration tests backend + JaCoCo ≥ 70% & frontend Vitest + coverage ≥ 70%): xanh.
  - `PayrollNfr08VerificationTest`: khớp 100% tới đơn vị đồng (`1 VND`) trên toàn bộ bộ đối chiếu chuẩn luật Việt Nam (`nfr08-reference-cases.json`).
  - `PayslipPdfRendererTest` & `MyPayslipIntegrationTest`: xác nhận PDF hợp lệ `%PDF-`, trích xuất văn bản tiếng Việt có dấu Unicode (`NFC`), chặn IDOR (`403`) và kỳ chưa chốt (`404`), email & thông báo chốt kỳ 0 số tiền (`AC10`).
  - `kit-run api` + `KIT_CI_EVENT=pr KIT_CI_BASE=develop .agent/scripts/kit-ci api` (Spectral 0 lỗi/cảnh báo + `oasdiff` tương thích ngược + `schema.d.ts` khớp).
  - `kit-run arch` (ArchUnit + Spring Modulith + depcruise), `kit-run dup`, `kit-run docs`, `kit-run trace`, `npx playwright test e2e/payroll-runs.spec.ts` (WCAG 2.1 AA sáng/tối + 360px không tràn ngang): xanh.
- **Ghi chú tiếp nối cho `TASK-079` (dữ liệu mẫu & báo cáo tổng hợp nếu cần):** `PayrollDevSeed` đã bổ sung sẵn 2 mẫu cột chi lương ngân hàng (`Mẫu chuẩn 7 cột`, `Mẫu VCB`); báo cáo quỹ lương tổng hợp (`TASK-079`) có thể đọc trực tiếp cột tổng hợp công ty trên `pay_run` hoặc mở rộng `PayrollFacade` mà không giải mã từng dòng `pay_payslip`.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/payroll.md`, `docs/modules/attendance.md`, `docs/modules/workflow.md`, `docs/modules/notification.md`, `docs/modules/shared.md` |
| Data model (migrations → data-model doc) | `docs/architecture/data-model.md` |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | `docs/security/PII-REGISTER.md` |
| Glossary (`docs/GLOSSARY.md`) | n/a — các thuật ngữ Kỳ lương, Phiếu lương, Khoản lương và Nhân viên tự phục vụ đã có sẵn trong `docs/GLOSSARY.md` |
| Architecture / module boundaries | `.agent/rules/project/modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — triển khai tuân thủ các ADR đã chốt (`ADR-0005`, `ADR-0007`, `ADR-0013`) |

## Risks / rollback notes
- Nếu phát hiện sai lệch tính toán hoặc lỗi worker giữa chừng, dùng `kit-task rollback` về checkpoint xanh gần nhất; migration `V202612171100` chỉ tạo bảng mới và mở rộng CHECK constraint tương thích ngược.

## Progress log
- 2026-12-18 10:26 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — develop sync (PR #83) verified: dup, check, 46/46 Excel+Payroll+Attendance ITs pass [code 34c4bbce63f2]
- 2026-12-18 01:16 — finished, PR to develop
- 2026-12-18 01:11 — checkpoint cp-29: split TC-11/TC-12 automated test refs one per row in QA matrix
- 2026-12-18 01:10 — checkpoint cp-28: record code and security review for TASK-076
- 2026-12-18 01:10 — Review: BLOCKER 1 fixed (SmartLifecycle) · MAJOR 3 fixed (adjustment timesheet guard, PDF/header safety, FE modals/360px) · MINOR 2 noted — by code-reviewer [code aa67ba02a4e9]
- 2026-12-18 01:10 — checkpoint cp-27: fix review BLOCKER/MAJOR findings and update living docs for TASK-076
- 2026-12-18 00:40 — checkpoint cp-26: add MyPayslipsPage, component tests, and Playwright E2E WCAG AA
- 2026-12-18 00:28 — checkpoint cp-25: add payroll-runs component tests and permission/modal guards
- 2026-12-18 00:21 — checkpoint cp-24: extract PayrollRunTestWorld to deduplicate payroll integration tests
- 2026-12-18 00:17 — checkpoint cp-23: add BankExportModal with flexible template CRUD and wire modals to detail page
- 2026-12-18 00:17 — checkpoint cp-22: add PayslipAdjustmentModal, AdjustmentImportModal, ReopenPayrollModal
- 2026-12-18 00:09 — checkpoint cp-21: add PayrollRunDetailPage with KPIs, approval steps, payslip table, and drawer
- 2026-12-18 00:09 — checkpoint cp-20: add PayrollRunsPage list and create-run modal
- 2026-12-18 00:09 — checkpoint cp-19: add PayslipBreakdownView and PayrollRunHeader components
- 2026-12-17 23:58 — checkpoint cp-18: add vi/en i18n keys for payroll runs, bank templates, and my-payslips
- 2026-12-17 23:58 — checkpoint cp-17: add frontend payroll run and my-payslips API hooks, error map, and paths
- 2026-12-17 23:54 — checkpoint cp-16: update OpenAPI 3.1 contract for payroll runs, templates, and my-payslips
- 2026-12-17 23:51 — checkpoint cp-15: add MyPayslipService/Controller, HR PDF endpoint, and MyPayslipIntegrationTest
- 2026-12-17 23:48 — checkpoint cp-14: add OpenPDF 3.0.5 and PayslipPdfRenderer with Vietnamese Unicode test
- 2026-12-17 23:45 — checkpoint cp-13: add PayrollRunIntegrationTest covering AC1-AC7, exports, and concurrency
- 2026-12-17 23:35 — checkpoint cp-12: add PayrollExportService bank/summary Excel exports and unit tests
- 2026-12-17 23:34 — checkpoint cp-11: add BankExportTemplate CRUD service, controller, and dev seed
- 2026-12-17 23:24 — checkpoint cp-10: add PayslipAdjustmentService for inline and Excel adjustments
- 2026-12-17 23:22 — checkpoint cp-9: add PayrollRunService lifecycle, workflow listener, and controller
- 2026-12-17 23:19 — checkpoint cp-8: add PayrollCalculationWorker (500-emp batches) and run guards
- 2026-12-17 23:18 — checkpoint cp-7: add PayrollCalculationEngine and NFR-08 single-VND verification
- 2026-12-17 23:15 — checkpoint cp-6: add cross-module attendance, workflow PAYROLL_RUN, and notification ports
- 2026-12-17 23:10 — checkpoint cp-5: add Payslip entity/repo and extend RLS test for payroll run tables
- 2026-12-17 23:08 — checkpoint cp-4: add V202612171100 payroll tables, PayrollRun and BankExportTemplate
- 2026-12-17 23:06 — checkpoint cp-3: add RedisStreamQueue with retry and dead-letter in shared/redis
- 2026-12-17 23:02 — checkpoint cp-2: confirm 4 assumptions and plan-ok
- 2026-12-17 23:02 — Plan approved by Tùng Nguyễn
- 2026-12-17 22:59 — checkpoint cp-1: plan §1-§4 + docs/qa/TASK-076.md
- 2026-12-17 22:47 — started in worktree ../HRM-TASK-076 on feature/TASK-076-luong-ky-luong-duyet-chot-va-phieu-luong (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
