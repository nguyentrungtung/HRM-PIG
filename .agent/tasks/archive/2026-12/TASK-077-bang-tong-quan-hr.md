---
id: TASK-077
title: Bảng tổng quan HR
status: done
type: feature
priority: P2
tags: []
size: M
template: 4
goal_ref: G9
change: 
depends_on: [TASK-025]
assignee:
branch: feature/TASK-077-bang-tong-quan-hr
worktree: ../HRM-TASK-077
issue:
created: 2026-12-16
plan_approved: Tùng Nguyễn 2026-12-16 20:59
started: 2026-12-16
done: 2026-12-17
---
# TASK-077 — Bảng tổng quan HR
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
Mở rộng module `reporting` (được dựng ở `TASK-025`) để cung cấp API và trang Bảng tổng quan HR (M2, E11) hiển thị các chỉ số nhân sự trong đúng phạm vi quyền người xem (`BR-01`, `BR-02`, `BR-38`): tổng nhân sự, vào/nghỉ trong tháng, tỉ lệ nghỉ việc, cơ cấu theo đơn vị/giới tính/loại hợp đồng, hợp đồng & giấy tờ sắp hết hạn, sinh nhật trong tháng, đơn đang chờ duyệt; hỗ trợ lọc theo công ty/đơn vị trong phạm vi và bấm vào chỉ số để mở danh sách chi tiết.

Source: `US-48` (`docs/ba/stories/US-48-bang-tong-quan-hr.md`), `UC-29` (`docs/ba/use-cases/UC-29-bang-tong-quan-hr.md`), `BR-38`, `BR-01`, `BR-02`, `BR-03`, `BR-23`, `FR-58`, `NFR-05` (`docs/ba/REQUIREMENTS.md`), `docs/plan/ROADMAP.md` (`TASK-068`, 2026-12-16).

Hiện trạng quan sát được trong codebase (`HRM-TASK-077`):
- `reporting` (`backend/src/main/java/vn/hrmpig/reporting/`) hiện có `HeadcountReportController` (`/api/v1/reports/headcount`), `AuditLogController` (`/api/v1/audit-logs`), `ReportingPermissions` (`REPORTS:VIEW`, `AUDIT_LOGS:VIEW`), `ReportingGuard` (giải quyết `CallerAccess`, `TenantContext`, `DataScope`), `HeadcountReportService` (tính theo tháng `Asia/Ho_Chi_Minh`, `transactionManager` `REQUIRES_NEW` + `readOnly = true` bên trong `tenant.callAs`).
- `backend/src/main/java/vn/hrmpig/reporting/package-info.java` hiện khai báo `allowedDependencies = {"shared", "audit", "organization", "identity", "employee"}`, trong khi `.agent/rules/project/modules.md` đã cho phép `reporting` phụ thuộc thêm `workflow` và `document` (đây là module lá ở đáy DAG, không sở hữu bảng DB riêng).
- `RoleTemplate.java` đã cấp sẵn `REPORTS:VIEW` cho các vai trò mẫu `ADMIN`, `HR`, `MANAGER` (và không cấp cho `EMPLOYEE`); lưu ý `MANAGER` mặc định không có `DOCUMENTS:VIEW` và `viewSensitive = false`.
- `EmployeeFacade` đã có `headcountStats(...)` và `unitHeadcountStats(...)`, tái sử dụng `HeadcountCalculator` (`turnoverRatePct`, `resolveUnitAt`, `ContractRules.NOTICE_DAYS = 30`), nhưng chưa trả cơ cấu giới tính (`Gender`), danh sách hợp đồng sắp hết hạn (30 ngày), danh sách sinh nhật tháng và lọc theo `unitId` / cây đơn vị con.
- `DocumentFacade` hiện chỉ có `ensureDefaultTypes` và `belongsTo`; logic hạn giấy tờ nằm ở `DocumentExpiryService` + `DocumentFileRepository` (`expiresAt`, `DocumentType.isSensitive()`).
- `WorkflowFacade` hiện có `pendingRequests(companyId, from, to)` nhưng chưa lọc theo phạm vi đơn vị/người duyệt của `CallerAccess` (`REQUESTS:VIEW` trong phạm vi `DataScope` hoặc `REQUESTS:APPROVE` chờ chính caller duyệt) và chưa trả `totalCount` + `submittedAt`.
- Frontend: `frontend/src/app/HomePage.tsx` đang là màn hình tạm (`/** Temporary home screen until the dashboard exists. */`); `frontend/src/shared/paths.ts` đã có sẵn các đường dẫn drill-down (`employees`, `headcountReport`, `directoryForUnit`, `expiringContracts`, `expiringDocuments`, `approvals`, `employee(id)`, `request(id)`). `frontend/package.json` chưa cài thư viện biểu đồ ngoài nên phần biểu đồ cơ cấu cần tự dựng bằng Tailwind + HTML ngữ nghĩa theo `tokens.ts` (`ADR-0012`).

## 2. Clarifications
- [x] Actor & permission — `HR`, `Lãnh đạo`, `Quản lý` (hoặc tài khoản có `REPORTS:VIEW` / `ROLE_SYSTEM_ADMIN`) theo từng công ty đang làm việc (`BR-02`, `TASK-057`, `RoleTemplate`); chưa đăng nhập → 401, không có `REPORTS:VIEW` → 403. Ở trang chủ `/`, chỉ tài khoản có `REPORTS:VIEW` ở công ty đang làm việc mới tải dashboard HR; `Nhân viên` không có `REPORTS:VIEW` thấy màn hình trang chủ tự phục vụ (không gọi API dashboard). Xem giấy tờ sắp hết hạn tuân theo `DOCUMENTS:VIEW` và `SENSITIVE:VIEW` (`BR-23`, `BR-03`).
- [x] Data & validation — Query params `GET /api/v1/reports/dashboard`: `companyId` (UUID tuỳ chọn; mặc định công ty được chọn hoặc toàn bộ công ty trong phạm vi `GROUP`), `unitId` (UUID tuỳ chọn; phải thuộc công ty chọn và nằm trong phạm vi đơn vị được phép — mở rộng cả cây đơn vị con theo `organization.unitSubtree`), `month` (`YYYY-MM`, tuỳ chọn, mặc định tháng hiện tại theo `Asia/Ho_Chi_Minh`). Chỉ số cơ cấu (đơn vị/giới tính/loại HĐ) và sinh nhật tháng tính trên nhân sự đang làm việc tại `asOf = min(today, monthEnd)` (hoặc `monthEnd` với kỳ tương lai); HĐ & giấy tờ sắp hết hạn dùng cửa sổ `[today, today + 30]` (`ContractRules.NOTICE_DAYS` / `DocumentProperties.expiryNoticeDays()`).
- [x] Edge cases — Công ty chưa có dữ liệu trả 200 với toàn bộ bộ đếm = 0, `turnoverRatePct = 0.0`, các danh sách rỗng và UI hiển thị Empty State (`UC-29 E1`); công ty ngừng hoạt động vẫn giữ số liệu lịch sử nếu được phép xem; người có `REPORTS:VIEW` nhưng thiếu `DOCUMENTS:VIEW` (như `MANAGER`) nhận `expiringDocuments.accessible = false` và danh sách rỗng; danh sách chi tiết trên widget giới hạn tối đa 10 dòng kèm `totalCount` chính xác; đổi `WorkingCompany` trên header tự tải lại theo công ty mới.
- [x] Errors — 401 khi chưa đăng nhập; 403 khi thiếu `REPORTS:VIEW`, chọn `companyId` ngoài quyền, hoặc chọn `unitId` ngoài cây đơn vị được phép; 404 khi `companyId`/`unitId` không tồn tại trong phạm vi tập đoàn; 400 `REPORTING_INVALID_MONTH` khi `month` sai định dạng `YYYY-MM`, hoặc khi truyền `unitId` mà không xác định được một công ty cụ thể; FE dùng `ErrorAlert` / `<Alert>` kèm khoá `reportingErrorKey` (RFC 9457).
- [x] Numbers — Cửa sổ sắp hết hạn: 30 ngày; giới hạn danh sách widget trên dashboard: tối đa 10 bản ghi/widget (bấm "Xem tất cả" để sang trang danh sách đầy đủ có phân trang); tỉ lệ nghỉ việc (%) làm tròn 2 chữ số thập phân (`HALF_UP`); đọc trong một `readTx` (`readOnly = true`) mỗi module để tránh N+1.
- [x] State — Chỉ đọc dữ liệu tổng hợp; đơn chờ duyệt chỉ tính `RequestStatus` ở trạng thái `PENDING` hoặc `IN_REVIEW`; hợp đồng sắp hết hạn chỉ tính bản ghi có `terminatedOn == null` và nhân sự còn làm việc; nhân sự tính cơ cấu/sinh nhật là nhân sự chưa nghỉ tại `asOf`.
- [x] Integrations — `reporting` là module lá, chỉ gọi đồng bộ các facade `OrganizationFacade`, `EmployeeFacade`, `DocumentFacade`, `WorkflowFacade` và `CurrentAccess`/`CurrentTenant`; không gọi chéo vào repository/entity của module khác (`ADR-0010`); không gọi hệ thống ngoài.
- [x] Scope — Không bao gồm báo cáo hợp nhất nhiều công ty & nhật ký truy cập (`TASK-025` đã xong), không gồm KPI tuyển dụng/đánh giá (`Out of scope`), không xuất Excel trên màn dashboard (xuất Excel thuộc `/reports/headcount`).

| # | Question | Answer | Who / date |
|---|---|---|---|
| 1 | Vị trí hiển thị Bảng tổng quan HR và phạm vi khối "Đơn chờ duyệt" của Quản lý đơn vị (AC2)? (a) [Khuyến nghị] Hiển thị ngay tại trang chủ `/` cho người có `REPORTS:VIEW` (kèm `/reports/dashboard`, còn `EMPLOYEE` thấy trang chủ cá nhân); khối "Đơn chờ duyệt" của `MANAGER` đếm đơn chờ duyệt thuộc đơn vị mình quản lý. (b) Đặt ở `/reports/dashboard` dưới menu Báo cáo, giữ `/` đơn giản; khối "Đơn chờ duyệt" chỉ đếm đơn chờ chính mình duyệt. (c) Hiển thị tại `/` như (a), nhưng khối "Đơn chờ duyệt" chỉ đếm đơn chờ chính người xem duyệt. | (a) Hiển thị ngay tại trang chủ `/` cho người có `REPORTS:VIEW` (kèm `/reports/dashboard`, `EMPLOYEE` thấy trang chủ cá nhân); khối "Đơn chờ duyệt" của `MANAGER` đếm đơn chờ duyệt thuộc đơn vị mình quản lý. | Tùng Nguyễn, 2026-12-16 |
| 2 | Hành vi khi đổi bộ lọc Tháng quá khứ trên Dashboard và kiểu biểu đồ cơ cấu? (a) [Khuyến nghị] Chỉ số tổng/vào/nghỉ/tỉ lệ nghỉ/cơ cấu/sinh nhật tính theo tháng đang chọn, còn 3 khối vận hành (HĐ sắp hết hạn 30 ngày, Giấy tờ sắp hết hạn 30 ngày, Đơn chờ duyệt) luôn tính theo hiện tại (`today`); biểu đồ cơ cấu dùng thanh phân bố ngang thuần Tailwind + tokens. (b) Cả HĐ & giấy tờ sắp hết hạn cũng neo 30 ngày theo cuối tháng đang chọn; dùng thanh ngang Tailwind. (c) Logic như (a), nhưng thêm biểu đồ tròn/donut bằng SVG thuần cho cơ cấu giới tính & loại HĐ. | (a) Tổng/vào/nghỉ/tỉ lệ nghỉ/cơ cấu/sinh nhật tính theo tháng đang chọn, còn 3 khối vận hành (HĐ sắp hết hạn 30 ngày, Giấy tờ sắp hết hạn 30 ngày, Đơn chờ duyệt) luôn tính theo hiện tại (`today`); biểu đồ cơ cấu dùng thanh phân bố ngang thuần Tailwind + tokens. | Tùng Nguyễn, 2026-12-16 |
| 3 | Phạm vi công ty mặc định trên Dashboard cho tài khoản có quyền toàn tập đoàn (`GROUP`)? | (a) Mặc định bám theo Công ty đang làm việc trên header (đổi công ty tự tải lại theo ADR-0020), kèm nút chuyển nhanh "Toàn tập đoàn" cho tài khoản phạm vi `GROUP` (ẩn lọc đơn vị khi xem toàn tập đoàn). | Tùng Nguyễn, 2026-12-16 |
| 4 | Độ tươi dữ liệu (caching) và xử lý quyền khi bấm drill-down từ các thẻ/bảng trên Dashboard? | (a) Backend đọc trực tiếp DB (không cache Redis tránh lệch số liệu/phân quyền), FE dùng TanStack Query `staleTime` 60s + nút Làm mới; link drill-down chỉ bật bấm khi có quyền trang đích (thiếu quyền thì hiện văn bản thường, tránh 403). | Tùng Nguyễn, 2026-12-16 |

## Acceptance criteria
- [x] AC1 — Given tôi là HR công ty A When mở Tổng quan Then thấy tổng nhân sự, vào/nghỉ tháng, cơ cấu, HĐ và giấy tờ sắp hết hạn, sinh nhật tháng, đơn chờ duyệt của công ty A
- [x] AC2 — Given tôi là Quản lý phòng Kinh doanh When mở Tổng quan Then chỉ số chỉ tính trên phòng Kinh doanh (negative)

## Out of scope
- Báo cáo nhân sự hợp nhất toàn tập đoàn và nhật ký truy cập (thuộc `TASK-025`).
- KPI tuyển dụng/đánh giá (non-goal giai đoạn 2 trong `PROJECT.md`).

## 3. Solution
### Approach
1. **Mở rộng ranh giới module `reporting` (`ADR-0010`)**:
   - Cập nhật `backend/src/main/java/vn/hrmpig/reporting/package-info.java` bổ sung `"workflow"` và `"document"` vào `@ApplicationModule(allowedDependencies = ...)` để khớp với `.agent/rules/project/modules.md` (không cần migration DB vì `reporting` không sở hữu bảng và `REPORTS:VIEW` đã có sẵn ở `RoleTemplate`; chỉ sử dụng prefix `V202612162200__...` nếu phát sinh index, dự kiến không cần).
2. **Bổ sung hàm đọc tổng hợp chỉ-đọc (additive) trên các Facade**:
   - **`EmployeeFacade`** (+ `EmployeeFacadeImpl`, thêm DTO public `EmployeeDashboardStats` trong `vn.hrmpig.employee`): tính theo `CallerAccess` (`DataScope`) và bộ lọc tuỳ chọn `Set<UUID> unitFilter` (tính từ `organization.unitSubtree(unitId)`):
     - Chỉ số tháng (`opening`, `joined`, `left`, `closing` tại `asOf`, `turnoverRatePct` qua `HeadcountCalculator`)
     - Cơ cấu tại `asOf`: theo đơn vị chính (`HeadcountCalculator.resolveUnitAt`), theo giới tính (`MALE`, `FEMALE`, `OTHER`), theo loại HĐ (`PROBATION`, `FIXED_TERM`, `INDEFINITE`, `NO_CONTRACT`)
     - Hợp đồng sắp hết hạn trong 30 ngày (`[today, today + 30]`, `terminatedOn == null`, nhân sự trong phạm vi quyền): `totalCount` + top `limit` (10) mục
     - Sinh nhật trong tháng của `monthStart` trên tập nhân sự đang làm việc tại `asOf` trong phạm vi quyền: `totalCount` + top `limit` (10) mục sắp xếp theo ngày sinh trong tháng tăng dần (không truy vấn/giải mã trường PII nhạy cảm `BR-03`)
   - **`DocumentFacade`** (+ `DocumentTypeService`, thêm DTO `ExpiringDocumentsSummary` trong `vn.hrmpig.document`):
     - Với từng `companyId` trong tập cho phép, kiểm tra `caller.can(companyId, Feature.DOCUMENTS, Action.VIEW)`. Nếu caller không có quyền `DOCUMENTS:VIEW` ở công ty nào → trả `accessible = false`, `totalCount = 0`, `items = List.of()`.
     - Nếu có quyền: đọc `DocumentFileRepository.findByCompanyIdAndExpiresAtBetweenOrderByExpiresAtAsc(companyId, today, today.plusDays(withinDays))`, lọc nhân viên theo `caller.reaches(...)` và `unitFilter`, kiểm tra `DocumentType.isSensitive()` với `caller.canViewSensitive(companyId)` để che tên file `"Đã ẩn (dữ liệu nhạy cảm)"` (`BR-23`), trả `totalCount` + top `limit` (10) mục.
   - **`WorkflowFacade`** (+ `WorkflowFacadeImpl`, thêm DTO `PendingRequestsSummary` trong `vn.hrmpig.workflow`):
     - Đọc đơn `status IN ('PENDING', 'IN_REVIEW')` trong các công ty được chọn; nếu caller có `REQUESTS:VIEW` ở công ty đó → lọc `submitterUnitId` theo `CompanyReach` (`wholeCompany` / `unitIds` / `self`) và `unitFilter`; nếu chỉ có `REQUESTS:APPROVE` → lọc đơn đang chờ chính `caller.accountId()` tại `currentStep` (và khớp `unitFilter` nếu có). Trả `accessible`, `totalCount`, và top `limit` (10) mục sắp theo `submittedAt` tăng dần (đơn chờ lâu nhất lên đầu).
3. **API `reporting` (`HrDashboardController`, `HrDashboardService`, `ReportingGuard`, `docs/api/openapi.yaml`)**:
   - Endpoint: `GET /api/v1/reports/dashboard` (`@PreAuthorize(ReportingPermissions.REPORTS_VIEW)`), params `month` (tuỳ chọn `YYYY-MM`), `companyId` (tuỳ chọn UUID), `unitId` (tuỳ chọn UUID).
   - `ReportingGuard.requireDashboardScope(companyId, unitId)`:
     - Kiểm tra quyền `REPORTS:VIEW` trên công ty đích (tái sử dụng `requireHeadcountScope`), nếu có `unitId` thì bắt buộc xác định được `companyId` (nếu thiếu công ty rõ ràng khi truyền `unitId` → 400), xác minh `unitId` tồn tại trong công ty đó (`organization.unitCompanyId` → 404 nếu không thuộc công ty), và kiểm tra nếu caller là `UNIT`-scoped thì `unitId` phải thuộc `CompanyReach.unitIds()` (ngược lại → 403), sau đó mở rộng `organization.unitSubtree(unitId)` làm `unitFilter`.
   - `HrDashboardService.getDashboard(...)` chạy bên trong `tenant.callAs(scope.tenant(), () -> readTx.execute(...))`, đọc trực tiếp DB qua 4 facade (không cache Redis để tránh lệch số liệu/phân quyền theo công ty/đơn vị) và trả `HrDashboardResponse` (record DTO). Chỉ số tổng/vào/nghỉ/tỉ lệ nghỉ/cơ cấu/sinh nhật tính theo `month` đang chọn, còn 3 khối vận hành (HĐ sắp hết hạn 30 ngày, Giấy tờ sắp hết hạn 30 ngày, Đơn chờ duyệt) luôn tính theo `today` hiện tại.
   - Cập nhật `docs/api/openapi.yaml` (tag `reporting`, path `/reports/dashboard`, schemas `HrDashboardResponse`, ...) và chạy `kit-run apigen` sinh lại `frontend/src/shared/api/schema.d.ts`.
4. **Giao diện Frontend (`frontend/src/features/reporting/` + `frontend/src/app/HomePage.tsx`)**:
   - Tạo `HrDashboardPage` và các component con trong `frontend/src/features/reporting/{components,pages,api}` (`DashboardKpiCards`, `StructureCharts`, `ExpiringContractsCard`, `ExpiringDocumentsCard`, `BirthdaysCard`, `PendingRequestsCard`), export `HrDashboardPage` qua `features/reporting/index.ts`.
   - Hook `useHrDashboard(params, enabled)` trong `features/reporting/api/useReporting.ts` dùng kiểu sinh từ `schema.d.ts`, `staleTime: 60_000` (60 giây), kèm nút `"Làm mới"` (`refetch()`) và query key factory `reportingKeys.dashboard(...)`.
   - `HomePage.tsx`: nếu `can(me.data, working.companyId, 'REPORTS:VIEW')` (hoặc `me.data?.systemAdmin`) thì render `HrDashboardPage` (lazy hoặc component từ `features/reporting`); nếu không có `REPORTS:VIEW` thì render màn hình trang chủ cá nhân gọn nhẹ (lời chào + lối tắt `paths.me`, `paths.myAttendance`, `paths.directory`) không gọi API dashboard. Đồng thời hỗ trợ route `/reports/dashboard` trong `paths.ts` + `router.tsx` (segment `reports`, `dashboard` khớp từ trong `openapi.yaml` nên pass `paths.test.ts`).
   - Thanh công cụ `HrDashboardPage`: tiêu đề "Tổng quan nhân sự", mặc định bám theo Công ty đang làm việc trên header (`WorkingCompany`, tự tải lại khi đổi theo ADR-0020), kèm nút chuyển nhanh `"Toàn tập đoàn"` cho tài khoản phạm vi `GROUP` (khi bật chế độ toàn tập đoàn thì ẩn bộ lọc đơn vị và bỏ `companyId` khỏi query), badge phạm vi (`Toàn tập đoàn` / `Công ty` / `Đơn vị`), bộ chọn tháng (`DatePicker picker="month"`, mặc định tháng hiện tại), bộ lọc đơn vị (`TreeSelect` dựng từ `useUnits(companyId)`, chỉ hiện các đơn vị thuộc phạm vi caller), và nút `"Làm mới"`.
   - Biểu đồ cơ cấu (theo đơn vị / giới tính / loại HĐ): dựng bằng Tailwind CSS + HTML ngữ nghĩa dùng biến token từ `tokens.ts` (`bg-primary`, `bg-surface`, `border-border`, `text-text-muted`, hỗ trợ đầy đủ sáng/tối và màn hình ≥ 360 px mà không cần thêm thư viện npm).
   - Drill-down (chỉ bật liên kết bấm khi caller có quyền trang đích `EMPLOYEES:VIEW`, `DOCUMENTS:VIEW`, `REQUESTS:VIEW`/`APPROVE`; thiếu quyền thì hiển thị văn bản thường để tránh lỗi 403):
     - Thẻ `Tổng nhân sự` → `paths.employees`
     - Thẻ `Vào tháng` / `Nghỉ tháng` / `Tỉ lệ nghỉ` → `paths.headcountReport`
     - Dòng trong cơ cấu theo đơn vị → `paths.directoryForUnit(unitId, companyId)`
     - Khối `Hợp đồng sắp hết hạn` → `paths.expiringContracts` (và bấm dòng → `paths.employee(employeeId)`)
     - Khối `Giấy tờ sắp hết hạn` → `paths.expiringDocuments` (và bấm dòng → `paths.employee(employeeId)`; ẩn khối hoặc hiện ghi chú không có quyền nếu `accessible === false`)
     - Khối `Sinh nhật tháng` → bấm dòng → `paths.employee(employeeId)`
     - Khối `Đơn chờ duyệt` → `paths.approvals` (và bấm dòng → `paths.request(requestId)`)

### Alternatives considered
1. **Gộp số liệu qua 4–5 HTTP calls rời từ Frontend (`/reports/headcount`, `/employees/contracts/expiring`, `/documents/expiring`, `/requests/pending-approval`)**:
   - *Bị loại*: (a) `/documents/expiring` chặn bằng `DOCUMENTS:VIEW`, `/employees/contracts/expiring` cần `EMPLOYEES:VIEW` và không lọc được theo đơn vị cha/cây đơn vị con; (b) không có endpoint tổng hợp cho cơ cấu giới tính & sinh nhật tháng; (c) gây nhiều request nối tiếp và lệch thời điểm tính toán giữa các widget. Một endpoint tổng hợp `GET /api/v1/reports/dashboard` giữ tính nhất quán thời điểm, kiểm soát chặt `DataScope` ở backend và chỉ tốn 1 round-trip.
2. **Truy vấn SQL trực tiếp từ `reporting` sang bảng `emp_*`, `doc_*`, `wf_*`**:
   - *Bị loại*: Vi phạm `ADR-0010` và `.agent/rules/project/modules.md` (cấm module đọc bảng của module khác; `ModularityTest` / `ArchitectureTest` sẽ fail). Bổ sung method đọc gọn qua `EmployeeFacade`, `DocumentFacade`, `WorkflowFacade` tuân thủ ranh giới module.
3. **Cài thư viện chart bên ngoài (như `recharts` hoặc `@ant-design/charts`)**:
   - *Bị loại*: Thêm dependency nặng không cần thiết (`AGENTS.md` §3, `frontend.md`), tăng bundle và dễ xung đột dark-mode/CSS variables với Ant Design 6 + Tailwind 4 (`ADR-0012`). Tự dựng thanh phân bố ngang + thẻ số liệu bằng Tailwind tokens đơn giản, nhanh và kiểm soát WCAG 2.1 AA dễ dàng.

### Touches
- **Backend — `reporting` module**:
  - `backend/src/main/java/vn/hrmpig/reporting/package-info.java` (thêm `"workflow"`, `"document"` vào `allowedDependencies`)
  - `backend/src/main/java/vn/hrmpig/reporting/internal/dto/HrDashboardResponse.java` (và các sub-record DTO)
  - `backend/src/main/java/vn/hrmpig/reporting/internal/service/ReportingGuard.java` (thêm `requireDashboardScope(companyId, unitId)`)
  - `backend/src/main/java/vn/hrmpig/reporting/internal/service/HrDashboardService.java`
  - `backend/src/main/java/vn/hrmpig/reporting/internal/controller/HrDashboardController.java`
- **Backend — Additive read-only Facade hooks (tách biệt hoàn toàn với `TASK-073`)**:
  - `backend/src/main/java/vn/hrmpig/employee/EmployeeFacade.java`, `EmployeeDashboardStats.java`, `internal/dto/HeadcountRows.java`, `internal/repository/EmployeeRepository.java`, `internal/service/EmployeeFacadeImpl.java`
  - `backend/src/main/java/vn/hrmpig/document/DocumentFacade.java`, `ExpiringDocumentsSummary.java`, `internal/service/DocumentTypeService.java`
  - `backend/src/main/java/vn/hrmpig/workflow/WorkflowFacade.java`, `PendingRequestsSummary.java`, `internal/service/ApprovedRequestReader.java` (hoặc reader riêng), `internal/service/WorkflowFacadeImpl.java`
- **Contract & Docs**:
  - `docs/api/openapi.yaml` (thêm `/reports/dashboard` và schemas) + `frontend/src/shared/api/schema.d.ts` (sinh qua `kit-run apigen`)
  - `docs/modules/reporting.md`, `docs/ba/RTM.md` (cập nhật dòng `FR-58` / `US-48` khi hoàn tất), `docs/qa/TASK-077.md`
- **Frontend**:
  - `frontend/src/features/reporting/api/useReporting.ts`, `frontend/src/features/reporting/pages/HrDashboardPage.tsx`, `frontend/src/features/reporting/components/*`, `frontend/src/features/reporting/index.ts`
  - `frontend/src/app/HomePage.tsx`, `frontend/src/shared/paths.ts`, `frontend/src/app/router.tsx`, `frontend/src/app/navigation.ts` (nếu thêm mục menu dưới nhóm Báo cáo thì cập nhật kèm `layout.test.tsx`), `frontend/src/shared/i18n/{vi,en}.ts`
- **Tests**:
  - `backend/src/test/java/vn/hrmpig/reporting/internal/service/HrDashboardServiceTest.java`
  - `backend/src/test/java/vn/hrmpig/reporting/HrDashboardIntegrationTest.java` (dùng dải `SEQ = 994_000_000_000L` tách khỏi `992`/`993`)
  - `frontend/src/features/reporting/__tests__/HrDashboardPage.test.tsx`

### Risks
- **Rò rỉ dữ liệu ngoài phạm vi (`UNIT`, `COMPANY`, `DOCUMENTS:VIEW`, `SENSITIVE:VIEW`)**: Quản lý phòng ban có `REPORTS:VIEW` nhưng chỉ được xem đơn vị mình (`UNIT`) và mặc định không có `DOCUMENTS:VIEW` (`RoleTemplate`). *Giảm thiểu*: áp dụng kép `TenantContext` (RLS cấp công ty) + `CallerAccess.reaches(...)` / `companyReach` trong từng Facade, kiểm tra rõ `DOCUMENTS:VIEW` và `canViewSensitive` cho giấy tờ, và viết test tích hợp kiểm chứng cả `UNIT`, cross-company, thiếu quyền tài liệu và nhạy cảm.
- **Độ trễ / N+1 khi tải nhiều khối dữ liệu cùng lúc**: Dashboard tổng hợp nhân viên, hợp đồng, giấy tờ, đơn. *Giảm thiểu*: dùng projection nhẹ không giải mã cột PII (`HeadcountRows` mở rộng `gender`, `dateOfBirth`), map `unitNames` theo lô, đọc giới hạn top 10 bản ghi hiển thị và đóng gói trong 1 transaction `readOnly = true` per scope.
- **Xung đột `ModularityTest` hoặc `paths.test.ts` / `layout.test.tsx`**: Quên cập nhật `package-info.java`, hoặc đặt route không khớp từ REST trong `openapi.yaml`. *Giảm thiểu*: cập nhật `reporting/package-info.java` và `openapi.yaml` trước ở Slice 1, chạy `ModularityTest`, `ArchitectureTest`, `paths.test.ts`, `layout.test.tsx` trong quá trình verify.
- **Tương thích `date_of_birth` null từ `TASK-073` & `AtomicLong SEQ` / mã lỗi frontend**: `TASK-073` cho phép `emp_employee.date_of_birth` bằng `null` khi hồ sơ đã bút danh hoá. *Giảm thiểu*: `HeadcountRows`, `EmployeeRepository` và truy vấn sinh nhật tháng phải lọc `date_of_birth IS NOT NULL AND pseudonymized_at IS NULL` (không NPE). `HrDashboardIntegrationTest` dùng dải `SEQ = 994_000_000_000L` (đã đối chiếu tách biệt khỏi `develop`, PR #64/`069` `901..904`, PR #66/`074` `970, 975`, `TASK-071` `910..911`, `TASK-073` `912..915`); frontend kèm unit test duyệt đủ mã lỗi `reporting` (`LESSONS.md` 2026-12-15).
- **Rollback**: Toàn bộ thay đổi là chỉ-đọc và additive (không sửa bảng DB hay migration dữ liệu); có thể rollback sạch qua `kit-task rollback` mà không ảnh hưởng dữ liệu sản xuất.

### Slices
1. **Slice 1 — Contract OpenAPI & Ranh giới module (~180 LOC)**:
   - Cập nhật `backend/src/main/java/vn/hrmpig/reporting/package-info.java` thêm `"workflow"`, `"document"`.
   - Thêm endpoint `/reports/dashboard` và các schema vào `docs/api/openapi.yaml`, chạy `kit-run api` và `kit-run apigen`.
2. **Slice 2 — Facade đọc tổng hợp ở `employee`, `document`, `workflow` (~320 LOC)**:
   - Thêm method + DTO chỉ-đọc `EmployeeFacade.hrDashboardStats(...)`, `DocumentFacade.expiringSummary(...)`, `WorkflowFacade.pendingSummary(...)` kèm bộ lọc phạm vi `CallerAccess` + `unitFilter`.
3. **Slice 3 — Service, Guard, Controller `reporting` & Backend Tests (~420 LOC)**:
   - Viết trước (Red) `HrDashboardServiceTest` và `HrDashboardIntegrationTest` theo `docs/qa/TASK-077.md` (`TC-01`..`TC-06`, `TC-08`).
   - Cài đặt `ReportingGuard.requireDashboardScope`, `HrDashboardResponse`, `HrDashboardService`, `HrDashboardController` đến khi xanh (`kit-run lint`, `ModularityTest`, `ArchitectureTest`, integration tests).
4. **Slice 4 — Frontend `HrDashboardPage`, `HomePage`, i18n, Drill-down & Vitest (~450 LOC)**:
   - Viết trước (Red) `HrDashboardPage.test.tsx` (`TC-01`..`TC-03`, `TC-05`, `TC-07`).
   - Cài đặt `useHrDashboard`, `HrDashboardPage` + widget cards + Tailwind breakdown bars, nối `HomePage.tsx`, `paths.ts`, `router.tsx`, `i18n/{vi,en}.ts`, chạy Vitest + typecheck + lint + build.
5. **Slice 5 — Cập nhật tài liệu & kiểm chứng tổng thể (~80 LOC)**:
   - Cập nhật `docs/modules/reporting.md`, `docs/ba/RTM.md`, `docs/qa/TASK-077.md` (status `pass`), chạy `kit-task verify`.

## 4. Test plan
Xem chi tiết tại [docs/qa/TASK-077.md](../../docs/qa/TASK-077.md) (bao gồm đầy đủ ca kiểm thử tích hợp Backend `HrDashboardIntegrationTest`, unit `HrDashboardServiceTest`, component Frontend `HrDashboardPage.test.tsx`, kiểm thử ranh giới `ModularityTest`/`ArchitectureTest` và điều hướng drill-down cho `AC1`–`AC2`).

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Cài đặt Slice 1: cập nhật `reporting/package-info.java` thêm `"workflow"`, `"document"`; thêm `/reports/dashboard` vào `docs/api/openapi.yaml`, chạy `kit-run api` + `kit-run apigen` → `kit-task checkpoint`.
2. Cài đặt Slice 2: bổ sung các hàm đọc tổng hợp chỉ-đọc trên `EmployeeFacade`, `DocumentFacade`, `WorkflowFacade` (lọc `date_of_birth IS NOT NULL` khi tính sinh nhật) → `kit-run typecheck` + `kit-run arch` → `kit-task checkpoint`.
3. Cài đặt Slice 3: viết `HrDashboardServiceTest` & `HrDashboardIntegrationTest` (`SEQ = 994_000_000_000L`) trước (Red) → cài đặt `ReportingGuard.requireDashboardScope`, `HrDashboardService`, `HrDashboardController` đến xanh → `kit-run lint` + `kit-run test` → `kit-task checkpoint`.
4. Cài đặt Slice 4: viết `HrDashboardPage.test.tsx` & kiểm tra bảng mã lỗi `reporting` trước (Red) → cài đặt `HrDashboardPage`, widget cards, Tailwind breakdown bars, nối `HomePage.tsx`, `paths.ts`, `router.tsx`, `i18n/{vi,en}.ts` → `kit-run check` + `kit-run test` → `kit-task checkpoint`.
5. Cài đặt Slice 5: cập nhật `docs/modules/reporting.md`, `docs/ba/RTM.md`, `docs/qa/TASK-077.md`, chạy `kit-review`, `kit-run testcov`, `kit-task verify` → `kit-task finish`.

## 7. Result
Hoàn thành tính năng Bảng tổng quan HR (`US-48`, `UC-29`, `FR-58`, `BR-38`) trên nhánh `feature/TASK-077-bang-tong-quan-hr`:
- **Backend**:
  - Mở rộng `reporting/package-info.java` bổ sung `"workflow"`, `"document"` vào `allowedDependencies` theo `.agent/rules/project/modules.md`; giữ nguyên thiết kế không thêm bảng/migration DB mới.
  - Bổ sung các hàm đọc tổng hợp chỉ-đọc (additive): `EmployeeFacade.hrDashboardStats(...)` (`EmployeeDashboardStats`, `DashboardStatsCalculator`, `EmployeeRepository.findDashboardRows`, `ContractRepository.findEndingBetween`, xử lý an toàn `date_of_birth == null` và sửa `EmployeeScopeLookupImpl.findActiveByCompany` truyền đúng `accountId`), `DocumentFacade.expiringSummary(...)` (`ExpiringDocumentsSummary`, che tên tài liệu nhạy cảm theo `BR-23` khi thiếu `SENSITIVE:VIEW`, trả `accessible = false` khi thiếu `DOCUMENTS:VIEW`), và `WorkflowFacade.pendingSummary(...)` (`ApprovedRequestReader.pendingSummary` lọc đơn `PENDING`/`IN_REVIEW` theo `REQUESTS:VIEW` + `DataScope` hoặc `REQUESTS:APPROVE`).
  - Cài đặt `HrDashboardController` (`GET /api/v1/reports/dashboard`), `HrDashboardService` (transaction `readOnly = true` + `REQUIRES_NEW` trong `CurrentTenant`), `ReportingGuard.requireDashboardScope`, `ReportingPeriodSupport` (dùng chung cho cả báo cáo hợp nhất và dashboard), `ReportingErrorCode.UNIT_REQUIRES_COMPANY` và `HrDashboardResponse`.
- **Contract & Frontend**:
  - Cập nhật `docs/api/openapi.yaml` và sinh `frontend/src/shared/api/schema.d.ts` qua `kit-run apigen`.
  - Cài đặt `HrDashboardPage` và các component con (`DashboardToolbar`, `DashboardKpiCards`, `DashboardStructureSection` dùng Tailwind + SVG theo `tokens.ts`, `DashboardWidgetsSection`), hook `useHrDashboard` (`staleTime: 60_000`), cập nhật `errors.ts` + `errors.test.ts`, `HomePage.tsx` (lazy-load `HrDashboardPage` cho người có `REPORTS:VIEW`, trang chủ cá nhân cho `EMPLOYEE`), `paths.ts`, `router.tsx`, và `i18n/{vi,en}.ts`.
- **Kiểm chứng**:
  - `DashboardStatsCalculatorTest`, `HrDashboardServiceTest`, `HrDashboardIntegrationTest` (`SEQ = 994_000_000_000L`), `ModularityTest`, `ArchitectureTest`, `HrDashboardPage.test.tsx`, `errors.test.ts`, `layout.test.tsx`, `router.test.tsx`, `paths.test.ts`.
  - Kết quả `.agent/scripts/kit-run testcov` và `.agent/scripts/kit-task verify` đều xanh trước khi hoàn tất.

### Docs impact
| Area | Updated (file changed in this branch) or n/a — why |
|---|---|
| Module doc (`docs/modules/<module>.md`, or the spec of an active spec plugin) | `docs/modules/reporting.md` |
| Data model (migrations → data-model doc) | n/a — module `reporting` không sở hữu bảng DB riêng và không thêm migration |
| API contract | `docs/api/openapi.yaml` |
| Security / personal data | n/a — tái sử dụng cơ chế `DataScope`, `DOCUMENTS:VIEW`, `SENSITIVE:VIEW` (`BR-23`) và không thêm trường PII mới trong `docs/security/PII-REGISTER.md` |
| Glossary (`docs/GLOSSARY.md`) | n/a — không thêm thuật ngữ domain mới |
| Architecture / module boundaries | n/a — phụ thuộc `workflow` và `document` của `reporting` đã được khai báo sẵn trong `.agent/rules/project/modules.md` |
| BA (`docs/ba/RTM.md` — FR / US / BR delivered or changed) | `docs/ba/RTM.md` |
| Lessons (`.agent/memory/LESSONS.md` — one line per review BLOCKER/MAJOR, rework, surprise) | `.agent/memory/LESSONS.md` |
| ADR | n/a — không phát sinh quyết định kiến trúc liên dự án mới |

## Risks / rollback notes

## Progress log
- 2026-12-16 22:17 — finished, PR to develop
- 2026-12-16 22:09 — checkpoint cp-9: Slice 5: fix QA test ref format and refresh review after IT fix
- 2026-12-16 22:09 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 fixed — self-review [code 2c1c8a18c390]
- 2026-12-16 22:08 — checkpoint cp-8: Slice 5: isolate doc_file seed in HrDashboardIntegrationTest and log lesson
- 2026-12-16 21:45 — Review: BLOCKER 0 · MAJOR 0 · MINOR 1 fixed — self-review [code bab3ae6374f7]
- 2026-12-16 21:45 — checkpoint cp-7: Slice 5: living docs, QA status and self-review fix
- 2026-12-16 21:38 — checkpoint cp-6: Slice 4: Frontend HrDashboardPage, HomePage, i18n, permission-aware drill-down and Vitest tests
- 2026-12-16 21:24 — checkpoint cp-5: Slice 3 green: HrDashboardIntegrationTest passing
- 2026-12-16 21:21 — checkpoint cp-4: Slice 3: HrDashboardController, HrDashboardService, ReportingGuard and backend unit/integration tests
- 2026-12-16 21:13 — checkpoint cp-3: Slice 2: Read-only dashboard facade hooks in employee, document, workflow
- 2026-12-16 21:06 — checkpoint cp-2: Slice 1: OpenAPI contract and reporting module boundaries
- 2026-12-16 20:59 — checkpoint cp-1: plan approved and test plan ready
- 2026-12-16 20:59 — Plan approved by Tùng Nguyễn
- 2026-12-16 20:32 — started in worktree ../HRM-TASK-077 on feature/TASK-077-bang-tong-quan-hr (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-16 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
