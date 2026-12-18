---
title: Module onboarding
category: reference
status: active
owner: backend
updated: 2026-12-18
---
# Module `onboarding` (`vn.hrmpig.onboarding`)

## 1. Mục đích
Quản lý mẫu checklist tiếp nhận/nghỉ việc theo công ty và theo dõi thực hiện khi nhân viên vào làm hoặc nghỉ việc (`US-46`, `US-47`, `UC-28`, `BR-37`, `FR-48`, `FR-56`, `FR-57`). Hỗ trợ tự liệt kê tài sản nhân viên đang giữ qua `AssetFacade` để thu hồi đơn giản (không biên bản ký theo `TASK-059`), cho phép người phụ trách hoàn thành việc, HR bỏ qua kèm lý do và chặn đóng hồ sơ/checklist khi còn việc chưa xong.

## 2. Dữ liệu sở hữu (`V202612161510__onboarding_module.sql`, `V202612161500__iam_add_onboarding_permission.sql`)
- `onb_template`: mẫu checklist theo `(company_id, kind)` (`ONBOARDING` | `OFFBOARDING`), tên duy nhất không phân biệt hoa thường (`uq_onb_template_name`), tối đa 1 mẫu `active` mặc định mỗi loại (`uq_onb_template_default`), tuỳ chọn `asset_return_role_id` cho mẫu nghỉ việc, danh sách việc lưu trong `items` (`jsonb`), `@Version`, RLS `app_company_visible`.
- `onb_checklist`: checklist gắn với nhân viên (`employee_id`, `template_id` nullable khi nghỉ việc chỉ thu hồi tài sản, `kind`, `reference_date`, `status` `OPEN` | `CLOSED` | `CANCELLED`, `closed_at`, `closed_by_account_id`, `closed_by_email`). Chỉ mục `uq_onb_checklist_active` bảo đảm mỗi nhân viên có tối đa 1 checklist chưa huỷ cho mỗi loại. RLS `app_company_visible`.
- `onb_item`: từng đầu việc (`checklist_id` FK `on delete cascade`, `source_kind` `TEMPLATE` | `ASSET_RETURN` | `MANUAL`, `assignee_kind` `ROLE` | `EMPLOYEE`, `asset_id`/`asset_code` khi thu hồi tài sản, `due_date`, `status` `PENDING` | `DONE` | `SKIPPED`, `note`, `skip_reason`). Ràng buộc DB kiểm đủ người phụ trách (`ck_onb_item_assignee`), lý do bắt buộc khi `SKIPPED` (`ck_onb_item_skip_reason`), liên kết `asset_id` khi `ASSET_RETURN` (`ck_onb_item_asset`), và `uq_onb_item_checklist_asset` chống nhân đôi tài sản. RLS `app_company_visible`.
- Quyền `Feature.ONBOARDING`: `ADMIN` đủ quyền; `HR` có `VIEW/CREATE/UPDATE/DELETE`; `MANAGER` có `VIEW`; `EMPLOYEE` mặc định không có (`TASK-095`, quản trị cấp động khi cần cho người phụ trách checklist).

## 3. Public API & Phụ thuộc
- **Public API**: `OnboardingFacade` (`listForEmployee`, `offboardingForEmployee` trả về `ChecklistSummary`).
- **Phụ thuộc**: `shared`, `organization`, `identity` (`IdentityFacade`), `employee` (`EmployeeFacade` + lắng nghe đồng bộ `@EventListener` cho `EmployeeHired`, `EmployeeLeavingRecorded`, `EmployeeLeavingCancelled`), `asset` (`AssetFacade.heldBy`, `AssetFacade.returnFromChecklist`). `employee` **không** phụ thuộc `onboarding`.

## 4. API & Quyền (`docs/api/openapi.yaml`, tag `onboarding`)
- `GET /api/v1/companies/{companyId}/onboarding-assignees` (`ONBOARDING:VIEW`): danh sách vai trò và nhân viên đang làm để chọn người phụ trách.
- `GET/POST /api/v1/companies/{companyId}/onboarding-templates`, `GET/PUT /api/v1/onboarding-templates/{id}` (`ONBOARDING:VIEW/CREATE/UPDATE`, kiểm `version` khi sửa).
- `GET /api/v1/companies/{companyId}/checklists` (`ONBOARDING:VIEW`, lọc `kind`, `status`, `employeeId`, `q`, phân trang), `GET /api/v1/companies/{companyId}/onboarding-items/mine` (việc `PENDING` giao cho người gọi theo nhân viên hoặc vai trò).
- `GET /api/v1/employees/{employeeId}/checklists`, `GET /api/v1/checklists/{id}` (`ONBOARDING:VIEW` trong phạm vi `DataScope`, hoặc người gọi phụ trách ít nhất một việc trong checklist).
- `POST /api/v1/checklists/{id}/items`, `POST /api/v1/checklists/{id}/sync-assets`, `POST /api/v1/checklists/{id}/items/{itemId}/skip`, `POST /api/v1/checklists/{id}/close` (`ONBOARDING:UPDATE`; `close` trả `422 ONBOARDING_INCOMPLETE_ITEMS` kèm `pendingTitles` nếu còn việc `PENDING`).
- `POST /api/v1/checklists/{id}/items/{itemId}/complete` (`ONBOARDING:UPDATE` hoặc đúng người/vai trò phụ trách; việc `ASSET_RETURN` bắt buộc `returnCondition` `GOOD|BROKEN|LOST` và gọi `AssetFacade.returnFromChecklist`).

## 5. Giao diện (`frontend/src/features/onboarding`)
- `/onboarding-templates`: `ChecklistTemplatesPage` + `TemplateFormModal` (tab Tiếp nhận / Nghỉ việc, cấu hình việc với vai trò hoặc nhân viên phụ trách, chặn lưu khi thiếu phụ trách).
- `/checklists` & `/checklists/:id`: `ChecklistsPage` (`Việc của tôi` và `Tất cả checklist`) + `ChecklistDetailPage` (dùng `ChecklistPanel` với modal thu hồi tài sản `GOOD|BROKEN|LOST`, modal bỏ qua nhập lý do, đồng bộ tài sản, đóng hồ sơ nghỉ việc).
- Tab `Checklist` trên `/employees/:id` (`EmployeeChecklistsTab` nhúng vào `EmployeePage`).

## 6. Điểm dễ sai
- Đóng hồ sơ nghỉ việc (AC4/AC5) áp dụng cho `onb_checklist` loại `OFFBOARDING` (`OPEN -> CLOSED`); `LeavingScheduler` của `employee` vẫn tự chuyển `TERMINATED` sau ngày nghỉ cuối để khoá đăng nhập đúng hạn (`BR-41`).
- Thu hồi tài sản từ checklist (`AssetFacade.returnFromChecklist`) xử lý idempotent: nếu tài sản đã trả hoặc đã giao cho người khác bên module `asset`, không ghi đè chủ sở hữu hiện tại mà vẫn cho phép hoàn thành đầu việc checklist.
- Dữ liệu mẫu: `OnboardingDevSeed` (`order = 60`, `@DevSeedOnly`) seed 1 mẫu `ONBOARDING` và 1 mẫu `OFFBOARDING` mặc định cho các công ty demo (mục thu hồi tài sản mặc định giao vai trò `HR`).
