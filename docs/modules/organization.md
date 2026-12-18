---
title: Module organization — tập đoàn, công ty và cây đơn vị
category: reference
status: draft
owner: backend
updated: 2026-12-18
---
# Module organization — tập đoàn, công ty và cây đơn vị

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích và phạm vi hiện có
Một bản cài đặt = một tập đoàn, nhiều công ty; mỗi công ty là một tenant (ADR-0003) và có cây đơn vị (chi nhánh, phòng
ban). Đã làm: US-01 AC1–AC7 (TASK-013), khoá lạc quan khi sửa (TASK-049), dữ liệu mẫu dev (TASK-050), trưởng đơn vị (TASK-026), điều chuyển nhân sự (TASK-018), danh bạ nội bộ & sơ đồ tổ chức trực quan (US-28, US-29 — TASK-042).

| Thành phần | Vị trí |
|---|---|
| Backend | `backend/src/main/java/vn/hrmpig/organization/` (API công khai ở gốc package; `internal/{controller,service,repository,entity,dto}`) |
| Frontend | `frontend/src/features/organization/` — `/companies`, `/units` (cây đơn vị), `/directory` (danh bạ nội bộ), `/org-chart` (sơ đồ tổ chức) |
| Migration | `V202612100900__organization.sql`, `V202612112100__organization_add_unit_head.sql` |
| Test | `OrganizationApiIntegrationTest`, `TenantIsolationIntegrationTest`, `OrgChartServiceTest`, `DirectoryAndOrgChartIntegrationTest`; ca kiểm thử `docs/qa/TASK-013.md`, `docs/qa/TASK-042.md` |

## Dữ liệu
Bảng `org_group`, `org_company`, `org_unit` — chi tiết cột, ERD: [data-model](../architecture/data-model.md).
`org_company` và `org_unit` có RLS (`app_company_visible`, ADR-0003); id của công ty chính là `company_id` của tenant.

| Ràng buộc | Cách làm | Lỗi trả về |
|---|---|---|
| Tập đoàn tạo một lần khi khởi động lần đầu (TASK-013 Q1), tên từ `app.organization.group-name` | `GroupService` | — |
| Mã công ty duy nhất trong tập đoàn, không phân biệt hoa thường; chữ, số, `_`, `-`, ≤ 20 | `uq_org_company_code` | 409 `COMPANY_CODE_EXISTS` |
| Tiền tố mã nhân viên duy nhất trong tập đoàn; `[A-Z0-9]{1,10}` (BR-04) | `uq_org_company_prefix` | 409 `COMPANY_PREFIX_EXISTS` |
| Công ty mới mặc định nghỉ thứ 7 + CN, nhắc duyệt sau 24 giờ (Q5); nhắc duyệt 1–168 giờ | `CompanyService.create` | 400 |
| Sửa công ty: bỏ trống ngày nghỉ / giờ nhắc thì giữ giá trị cũ | `CompanyService.update` | — |
| Mã đơn vị duy nhất trong công ty, không phân biệt hoa thường (AC5) | `uq_org_unit_code` | 409 `UNIT_CODE_EXISTS` |
| Loại đơn vị: `BRANCH` hoặc `DEPARTMENT` | check trong DB | 400 |
| Đơn vị cha cùng công ty; khi chuyển, cha mới không được là chính nó hay con cháu của nó (AC7) | `UnitService.move`, `UnitPaths.isSelfOrDescendant` | 422 `UNIT_INVALID_PARENT` |
| Chỉ xoá đơn vị không còn đơn vị con | `UnitService.delete` | 409 `UNIT_HAS_CHILDREN` |
| Chỉ xoá đơn vị không còn nhân viên (AC6); body có `employeeCount` | `UnitMembershipCounter` (employee cài) | 409 `UNIT_HAS_EMPLOYEES` |
| Trưởng đơn vị (`head_employee_id`, TASK-026): nhân viên **đang làm** của **cùng công ty**; bỏ trống được. Không có khoá ngoại sang `emp_employee` (khác module) — kiểm qua SPI `UnitHeadDirectory` | `UnitService.checkedHead` | 422 `ORG_UNIT_INVALID_HEAD` |
| Sửa trên bản cũ | `version` (`StaleEdits.check`) | 409 |

## Cây đơn vị
- Đường dẫn vật hoá `unit_path` = `/<gốc>/…/<id>/` (ADR-0003). **DB tính** khi thêm (trigger `org_unit_set_path`); khi chuyển
  đơn vị, service viết lại đường dẫn của cả cây con.
- Mọi thao tác đổi hình dạng cây (thêm, chuyển, xoá) **khoá dòng công ty trước** (`CompanyService.lockForTreeChange`,
  SOLUTION §7b): hai lệnh chuyển chéo nhau chạy song song từng tạo vòng (LESSONS 2026-12-09).
- Sau khi cây đổi, phát `UnitTreeChanged(companyId)`: identity xoá cache quyền để tính lại phạm vi UNIT. Hai cache `org-unit-tree` (30m) và `company-settings` (30m) (`ADR-0011`, `TASK-093`) được nối qua proxy `OrganizationCache` dùng snapshot `ArrayList` cho Jackson 3; mọi luồng đọc (`OrganizationFacadeImpl`, `UnitService.list`, `CompanyService.get`) đều kiểm tra RLS (`companies.existsById` / `companies.load`) **trước** khi đọc cache, `headNames` được giải ngoài cache để không cũ khi đổi tên trưởng đơn vị, và mọi đường ghi (`UnitService.create/update/move/delete`, `CompanyService.create/update`, `OrganizationFacadeImpl.updateWeeklyDaysOff/updateApprovalReminderHours`) đều evict cache sau commit (`transactionAware`).

## API
Hợp đồng: tag `organization` trong [openapi.yaml](../api/openapi.yaml).

| Endpoint | Quyền |
|---|---|
| `GET /api/v1/companies`, `GET /api/v1/companies/{id}` | đã đăng nhập; chỉ công ty trong ngữ cảnh của người gọi (công ty không thấy → 404) |
| `POST /api/v1/companies`, `PUT /api/v1/companies/{id}` | quản trị hệ thống |
| `GET /api/v1/companies/{companyId}/units` | đã đăng nhập; chỉ công ty thấy được |
| `GET /api/v1/org-chart` (lọc tuỳ chọn `companyId`) | mọi người dùng đã đăng nhập (`OrganizationPermissions.READ`); đọc toàn tập đoàn qua `TenantContext.wholeGroup` trong `REQUIRES_NEW` `readOnly = true` (BR-25, TASK-042): trả nút công ty + cây đơn vị kèm `headName` đang làm (`hireDate <= today`, null → UI hiện "Chưa có trưởng đơn vị"), `directEmployeeCount` và `totalEmployeeCount` cộng dồn không đếm trùng kiêm nhiệm |
| `POST /api/v1/companies/{companyId}/units`, `PUT /api/v1/units/{id}`, `POST /api/v1/units/{id}/move`, `DELETE /api/v1/units/{id}` | quản trị hệ thống |

Ghi (công ty, đơn vị) hiện **chỉ dành cho quản trị hệ thống** (`OrganizationPermissions.MANAGE`, TASK-013 Q3); quyền
`ORGANIZATION:*` của vai trò chưa được dùng ở đây. Đọc mở cho mọi người đã đăng nhập vì form của module khác cần chọn công
ty và đơn vị; RLS giới hạn tới công ty của người gọi.

## API cho module khác
- `OrganizationFacade`: `groupId()`, `companyIds()` (công ty người gọi thấy), `companyVisible`, `unitNames(ids)`, `companyNames(ids)`, `unitIdsMatchingName(q)`, `unitCompanyId`,
  `employeeCodePrefix`, `approvalReminderHours`, `approvalReminderHoursByCompany`, `updateApprovalReminderHours` (TASK-030),
  `unitSubtree` (đơn vị và mọi đơn vị con — phạm vi UNIT của BR-02), `unitAncestry` (đơn vị → gốc,
  mỗi cấp kèm trưởng đơn vị, `UnitLink` — workflow dùng để tìm người duyệt).
- SPI `UnitHeadDirectory`: employee cài; `mayHead(companyId, employeeId)`, `names(ids)`, và `activeNames(ids, onDate)` (chỉ trưởng đơn vị `ACTIVE` và `hireDate <= onDate` cho sơ đồ tổ chức).
- SPI `UnitMembershipCounter`: module có nhân viên thuộc đơn vị cài nó (employee: `EmployeeMembershipCounter`); `countEmployees(unitId)` để chặn xoá đơn vị, `countActiveByUnits(unitIds, onDate)` đếm hàng loạt nhân sự chính `ACTIVE` (`hireDate <= onDate`) theo `GROUP BY unit_id` cho sơ đồ tổ chức.
- Sự kiện `CompanyCreated(companyId, groupId)`: phát **trong** transaction tạo công ty, listener đồng bộ (identity tạo 4 vai
  trò mẫu) chạy cùng transaction — có cả hai hoặc không có gì.
- Sự kiện `UnitTreeChanged(companyId)`.

## Liên quan module khác
- identity: dùng `unitSubtree` cho phạm vi UNIT; tạo vai trò mẫu khi có `CompanyCreated`.
- employee: tiền tố mã nhân viên, kiểm đơn vị, chặn xoá đơn vị còn người ([employee](employee.md)).
- shared: tenant context, RLS, khoá lạc quan (`StaleEdits`).

## Điểm dễ sai
- Module này chỉ phụ thuộc `shared` (`@ApplicationModule(allowedDependencies = "shared")`): cần thông tin từ module khác thì
  dùng SPI hoặc sự kiện, không import ngược.
- Đổi cây đơn vị mà quên khoá dòng công ty → có thể tạo vòng khi chạy song song; test đồng thời thật.
- Đổi cây mà không phát `UnitTreeChanged` → phạm vi UNIT trong cache quyền còn cũ.
