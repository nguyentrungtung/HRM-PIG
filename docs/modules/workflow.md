---
title: Module workflow — loại đơn và luồng phê duyệt
category: reference
status: draft
owner: backend
updated: 2026-12-18
---
# Module workflow — loại đơn và luồng phê duyệt

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Danh mục loại đơn của từng công ty (BR-09), luồng phê duyệt tuần tự có điều kiện (BR-10), gửi đơn và phê duyệt theo luồng đã chụp (BR-11, BR-13), uỷ quyền duyệt chống bắc cầu (US-15, BR-12), và nhắc duyệt quá hạn theo cấu hình giờ của công ty (US-16). Đã làm: US-11..US-17 (TASK-026, TASK-028, TASK-030), chính sách phép năm (TASK-032), khoá kỳ công thật (TASK-036).

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/workflow/` (`WorkflowFacade`, `internal/{controller,service,repository,entity,dto}`) + cổng `LeaveBalancePort`, `PeriodLockPort`, sự kiện `RequestSubmitted`, `RequestDecided`, `RequestStepOverdue` |
| Frontend | `frontend/src/features/workflow/` — `/request-types`, `/request-types/:id`, `/requests`, `/requests/new`, `/requests/:id`, `/requests/pending-approval`, `/delegations` |
| Migration | `V202612112120`..`V202612112300`, `V202612161400__workflow_delegation_and_reminder.sql` |
| Test | `RequestTypeIntegrationTest`, `RoutePreviewIntegrationTest`, `ApproverResolverTest`, `RequestDevSeedTest`, `RequestSubmitIntegrationTest`, `RequestDecisionIntegrationTest`, `RequestQueryIntegrationTest`, `DelegationResolverTest`, `DelegationIntegrationTest`, `ApprovalReminderIntegrationTest`, `DevSeedIntegrationTest`, `workflow.test.tsx`, `requests.test.tsx`, `delegations.test.tsx`; ca kiểm thử [TASK-030](../qa/TASK-030.md), [TASK-082](../qa/TASK-082.md) |

## Dữ liệu
Bảng `wf_request_type` (loại đơn), `wf_request_field` (trường, theo `position`), `wf_route_step` (bước, theo `position`) —
chi tiết: [data-model](../architecture/data-model.md). Cả ba có RLS: `wf_request_type` theo `app_company_visible`, hai bảng
con qua `exists` trên bảng cha.

| Ràng buộc | Cách làm | Lỗi trả về |
|---|---|---|
| Mỗi công ty có đủ 7 loại đơn mẫu BR-09, đang dùng, luồng mặc định 1 bước "quản lý trực tiếp" | `RequestTypeTemplateService` (nghe `CompanyCreated`; khi khởi động bù loại mẫu còn thiếu) | — |
| Tên loại đơn ≤ 100, duy nhất trong công ty không phân biệt hoa thường; mô tả ≤ 500 | `uq_wf_request_type_name` + service | 409 `WORKFLOW_DUPLICATE_NAME` |
| ≤ 30 trường, ≤ 10 bước | Bean Validation | 400 |
| Tên trường duy nhất trong loại đơn; trường lựa chọn có 1–50 lựa chọn | `RequestTypeRules.fields` | 422 `WORKFLOW_INVALID_FIELD` (`field` = số thứ tự) |
| Trường hệ thống của loại mẫu (vd. "Số ngày nghỉ") không xoá, không đổi tên / kiểu / bắt buộc / lựa chọn | `RequestTypeRules.fields` | 422 `WORKFLOW_SYSTEM_FIELD_LOCKED` (`field` = tên) |
| Bước "người được chỉ định" cần nhân viên đang làm của công ty; loại khác không mang nhân viên | `RequestTypeRules.steps` | 422 `WORKFLOW_INVALID_STEP` (`step`) |
| Điều kiện chỉ trên trường đã lưu kiểu số (= ≠ > ≥ < ≤, giá trị là số) hoặc lựa chọn (= ≠, giá trị là một lựa chọn) | `RequestTypeRules.steps` | 422 `WORKFLOW_INVALID_CONDITION` (`step`) |
| Loại đơn đang dùng cần ít nhất 1 bước; loại mới tạo ở trạng thái ngừng dùng | `RequestTypeService` | 422 `WORKFLOW_ROUTE_REQUIRED` |
| Loại mẫu chỉ ngừng dùng, không xoá | `RequestTypeService.delete` | 409 `WORKFLOW_TEMPLATE_NOT_DELETABLE` |
| Sửa trên bản cũ | `version` (`StaleEdits.check`, mỗi lần lưu tăng version) | 409 |

Đổi cấu hình chỉ áp dụng cho đơn gửi **sau** đó (đơn đã gửi giữ luồng lúc gửi — TASK-028 chụp lại luồng).

## Xác định người duyệt (`ApproverResolver`)
Hàm thuần, không lưu gì; xem trước luồng và gửi đơn (TASK-028) cho cùng kết quả. Với từng bước theo thứ tự:

1. Bước có điều kiện mà điều kiện không thoả → **bỏ qua** (`SKIPPED`, `CONDITION_NOT_MET`). Giá trị trống hoặc không
   đọc được thì coi là không thoả.
2. Người duyệt theo loại bước:
   - **Quản lý trực tiếp**: `managerId` trên hồ sơ; chưa có thì **trưởng đơn vị của người gửi** (`FROM_UNIT_HEAD`, Q1).
   - **Trưởng đơn vị** / **trưởng đơn vị cấp trên**: theo cây đơn vị của người gửi (`OrganizationFacade.unitAncestry`).
   - **Người được chỉ định**: nhân viên đã chọn.
   - **HR công ty**: mọi tài khoản đang hoạt động có `REQUESTS:APPROVE` phạm vi công ty / tập đoàn trong công ty
     (`IdentityFacade.companyApprovers`, Q3); một người duyệt là đủ.
3. Người duyệt "dùng được" = nhân viên **đang làm** của **cùng công ty** **có tài khoản**. Không dùng được → HR công ty
   (`NO_APPROVER`, BR-10).
4. Người duyệt chính là người gửi → **lên một cấp** trong cây đơn vị tới trưởng đơn vị đầu tiên dùng được khác người gửi
   (`ESCALATED`, Q2); hết cây → HR công ty.
5. HR công ty không bao giờ gồm người gửi; không còn ai → `UNASSIGNED`.

## API
Hợp đồng: tag `workflow` trong [openapi.yaml](../api/openapi.yaml).

| Endpoint | Quyền (trong công ty của loại đơn) |
|---|---|
| `GET /api/v1/companies/{companyId}/request-types` | `REQUEST_TYPES:VIEW` thấy tất cả (lọc `status`); có `REQUESTS:CREATE` chỉ thấy loại đang dùng |
| `GET /api/v1/request-types/{id}` | như trên |
| `POST /api/v1/companies/{companyId}/request-types` | `REQUEST_TYPES:CREATE` |
| `PUT /api/v1/request-types/{id}`, `POST …/activate`, `POST …/deactivate` | `REQUEST_TYPES:UPDATE` |
| `DELETE /api/v1/request-types/{id}` | `REQUEST_TYPES:DELETE`; loại tự tạo đã có đơn trả 409 `WORKFLOW_TYPE_IN_USE` |
| `POST /api/v1/companies/{companyId}/requests` | `REQUESTS:CREATE` + nhân viên đang làm của công ty |
| `GET /api/v1/companies/{companyId}/requests/mine` | Người gửi (phân trang, lọc `status`) |
| `GET /api/v1/companies/{companyId}/requests/pending-approval` | `REQUESTS:APPROVE`, chỉ đơn đang tới lượt người gọi |
| `GET /api/v1/requests/{id}` | Người gửi, người được giao, hoặc `REQUESTS:VIEW` trong phạm vi (`CallerAccess.reaches`) |
| `POST /api/v1/requests/{id}/approve`, `…/reject`, `…/cancel` | Duyệt/từ chối: chỉ người được giao ở bước hiện tại (`403` nếu không); huỷ: chỉ người gửi khi đơn còn mở |
| `POST /api/v1/request-types/{id}/route-preview` | `REQUEST_TYPES:VIEW`; người gửi phải là nhân viên đang làm của công ty, else 422 `WORKFLOW_INVALID_EMPLOYEE` |

Vai trò mẫu: Quản trị có đủ `REQUEST_TYPES:*`; HR có VIEW/CREATE/UPDATE/DELETE (migration
`V202612112120__iam_add_request_types_permission.sql` bổ sung cho vai trò đã có).

## Liên quan module khác
- organization: `unitAncestry` (đơn vị → gốc, kèm trưởng đơn vị), sự kiện `CompanyCreated` (tạo bộ mẫu).
- employee: `EmployeeFacade.profile` / `profileByAccount` (đơn vị, quản lý, đang làm, tài khoản, tên).
- identity: `CallerAccess` (quyền theo công ty), `companyApprovers` (HR công ty).

## Gửi đơn và phê duyệt (TASK-028)
- Migration `V202612112300__workflow_create_requests.sql`: `wf_request`, `wf_request_value`, `wf_request_step`, `wf_request_approver`, `wf_leave_balance` (đều có RLS theo công ty).
- Khi gửi đơn (`RequestService`), hệ thống chụp tên loại đơn, nhãn/kiểu giá trị trường và toàn bộ luồng từ `ApproverResolver` (ADR-0021); đổi cấu hình loại đơn sau đó không làm đổi đơn đang chạy.
- Hai cổng tích hợp: `LeaveBalancePort` (mặc định `DefaultLeaveBalance`: 12 ngày/năm, trừ khi duyệt bước cuối `ANNUAL_LEAVE`) và `PeriodLockPort` (mặc định `OpenPeriodLock`: luôn mở tới TASK-036).
- Hai sự kiện outbox: `RequestSubmitted` và `RequestDecided` (`APPROVED`, `REJECTED`, `CANCELLED` — chỉ mang id, ADR-0005) cho module `notification` ([notification](notification.md), TASK-030) và module `advance` ([advance](advance.md), TASK-061).
- `RequestTypeTemplate.ADVANCE_PURCHASE`, `OUTGOING_LETTER`, `MEETING_ROOM_BOOKING`, và `PAYROLL_RUN` (`TASK-076`, 4 trường `month` `TEXT`, `employee_count`/`total_gross`/`total_net` `NUMBER`, không dùng trường `DATE` để tránh `PeriodLockPort` chặn kỳ công đã chốt) đều có `systemOnly = true`, bị chặn gửi trực tiếp qua `POST /requests` (`422 SYSTEM_MANAGED_TYPE`); các module gọi qua `WorkflowFacade.submitSystemRequest` / `cancelSystemRequest` / `requestInfo`. Migration `V202612171100__payroll_runs_and_payslips.sql` mở rộng `ck_wf_request_type_template_code` thêm `PAYROLL_RUN`.
- Duyệt / từ chối / huỷ khoá bản ghi đơn (`PESSIMISTIC_WRITE`) + `version` nên hai người duyệt đồng thời không trừ phép hai lần.

## Uỷ quyền duyệt & nhắc duyệt quá hạn (TASK-030)
- `V202612161400__workflow_delegation_and_reminder.sql`: thêm `wf_delegation` (ràng buộc GiST `ex_wf_delegation_overlap` chống trùng khoảng ngày còn hiệu lực), thêm `opened_at`/`reminded_at` trên `wf_request_step`, thêm `delegated_from_account_id`/`delegated_from_name` trên `wf_request_approver`.
- Tạo / thu hồi uỷ quyền: `POST/GET /api/v1/companies/{companyId}/delegations` (`REQUESTS:APPROVE` để tạo; bất kỳ ai nhận đều xem được), `POST /api/v1/delegations/{id}/revoke` (ngừng áp dụng cho các bước mở mới sau thời điểm thu hồi; đơn đang chờ sẵn ở bước cũ giữ nguyên người đã giao). Chống bắc cầu A→B→C (422 `WORKFLOW_DELEGATION_CHAIN`), tự uỷ quyền (`WORKFLOW_DELEGATION_SELF`), trùng ngày (409 `WORKFLOW_DELEGATION_OVERLAP`).
- Nhắc duyệt quá hạn (`ApprovalReminderScheduler`, `@Scheduled` mỗi 15 phút): bước `PENDING` mở lâu hơn `approvalReminderHours` giờ (1–168h, cấu hình qua `GET/PUT /api/v1/companies/{companyId}/workflow-settings` quyền `REQUEST_TYPES:VIEW`/`UPDATE`) và chưa nhắc (`reminded_at is null`) được phát sự kiện `RequestStepOverdue` một lần duy nhất.
- Dữ liệu mẫu dev (`RequestDevSeed`, `@DevSeedOnly`, `order = 60`, dùng `Clock` múi giờ `Asia/Ho_Chi_Minh`, `TASK-062`, `TASK-082`): tạo 4 đơn `ANNUAL_LEAVE` đủ 4 trạng thái (`PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`) và 1 uỷ quyền duyệt sắp tới (`wf_delegation`, `ACTIVE`, `today + 14`..`today + 17`, `quanly` → `hr`) để màn hình `/delegations` có dữ liệu mà không chuyển hướng các đơn `PENDING` hiện tại; bỏ qua an toàn khi thiếu tài khoản demo hoặc đã trùng khoảng ngày.

## Điểm dễ sai
- Điều kiện trỏ tới **id** trường: trường mới chưa có id tới khi lưu, nên chỉ đặt điều kiện trên trường đã lưu.
- Không đọc `wf_*` từ module khác; giao tiếp qua `LeaveBalancePort`, `PeriodLockPort`, `RequestSubmitted`, `RequestDecided`.
- Thêm loại bước mới → sửa `ApproverKind`, check constraint `wf_route_step`, `wf_request_step`, `ApproverResolver`, OpenAPI và giao diện.
