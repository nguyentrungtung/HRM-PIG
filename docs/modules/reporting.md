---
title: Module reporting — nhật ký truy cập và báo cáo nhân sự
category: reference
status: active
owner: backend
updated: 2026-12-16
---
# Module `reporting` (`vn.hrmpig.reporting`)

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## 1. Mục đích
Cung cấp hai chức năng đọc/xuất hợp nhất của hệ thống ở đáy đồ thị phụ thuộc (`US-23`, `US-51`, `BR-42`):
1. Tra cứu và xuất Excel nhật ký truy cập dữ liệu nhạy cảm & thao tác quản trị (`AUDIT_LOGS:VIEW`).
2. Báo cáo nhân sự hợp nhất theo tháng (đầu kỳ, vào, nghỉ, cuối kỳ, tỉ lệ nghỉ việc, hợp đồng hết hạn trong 30 ngày, phân loại hợp đồng, chi tiết đơn vị trực thuộc) và xuất Excel 2 sheet (`REPORTS:VIEW`).

## 2. Dữ liệu & Phụ thuộc
- Không sở hữu bảng DB riêng; chỉ đọc tổng hợp qua public API của `audit`, `organization`, `identity`, `employee`.
- Migration liên quan: `V202612161210__iam_add_audit_logs_permission.sql` (cấp `AUDIT_LOGS:VIEW` cho vai trò mẫu Quản trị), `V202612161220__org_company_allow_inactive_status.sql` (cho phép `org_company.status IN ('ACTIVE', 'INACTIVE')` để tính báo cáo công ty đã ngừng hoạt động nhưng còn lịch sử nhân sự).
- **Phụ thuộc** (`.agent/rules/project/modules.md`): `shared`, `audit`, `organization`, `identity`, `employee`.
- **Public API**: `ReportingFacade`, `ReportingPermissions`.

## 3. API & Quyền (`docs/api/openapi.yaml`, tag `reporting`)
- `GET /api/v1/audit-logs` & `GET /api/v1/audit-logs/export` (`AUDIT_LOGS:VIEW`):
  - Lọc `companyId`, `employeeId`, `entityType`, `action`, `actorId`, `systemOnly`, `from`, `to` (theo ngày giờ `Asia/Ho_Chi_Minh`, tối đa 12 tháng mỗi truy vấn, vượt mức trả `422 INVALID_DATE_RANGE`).
  - Phạm vi dữ liệu (`ReportingGuard`): `systemAdmin` hoặc vai trò `GROUP` xem toàn tập đoàn hoặc một công ty; vai trò `COMPANY`/`UNIT` chỉ xem công ty mình có quyền (chọn công ty khác hoặc tra cứu không có `companyId` khi không phải phạm vi `GROUP` → `403`, trừ trường hợp toàn bộ công ty của người dùng bị giới hạn rõ).
  - Tự ghi nhật ký `AuditAction.VIEW` (`GET /audit-logs`) và `AuditAction.EXPORT` (`GET /audit-logs/export`) bằng `REQUIRES_NEW` sau khi truy vấn thành công (`company_id = null` nếu tra cứu toàn tập đoàn). Xuất Excel tối đa `10_000` dòng (`422 EXPORT_LIMIT_EXCEEDED`), thoát tiền tố công thức `= + - @ \t \r` qua `ExcelExports`.
- `GET /api/v1/reports/headcount` (`month=YYYY-MM`, `companyId` tuỳ chọn), `GET /api/v1/reports/headcount/export`, `GET /api/v1/reports/headcount/companies/{companyId}/units` (`REPORTS:VIEW`):
  - `HeadcountCalculator` tính trên tập nhân viên trong phạm vi (`UNIT`/`SELF` áp dụng theo `CurrentAccess` qua `EmployeeFacade`), hợp đồng hiệu lực tại cuối kỳ (bao gồm `Chưa có HĐ`), `Tỉ lệ nghỉ việc (%)` làm tròn 2 chữ số thập phân.
  - Phạm vi `GROUP` hoặc `systemAdmin` mới có `groupTotal`; phạm vi `COMPANY`/`UNIT` không trả `groupTotal` và không xem được công ty ngoài phạm vi (`403`).
  - Xuất Excel 2 sheet (`Theo công ty` + `Theo đơn vị`) dùng `ExcelExports`, ghi nhật ký `AuditAction.EXPORT` với trường `["headcount_report", "month"]`.

## 4. Giao diện (`frontend/src/features/reporting`)
- `/audit-logs` (`AuditLogsPage`): bộ lọc công ty/nhân viên/loại đối tượng/hành động/khoảng ngày/`Hệ thống`, bảng có `scroll={{ x: 'max-content' }}`, phân trang `20/50/100`, nút xuất Excel.
- `/reports/headcount` (`HeadcountReportPage`): chọn tháng `YYYY-MM`, bảng theo công ty + hàng tổng tập đoàn (nếu có quyền `GROUP`), mở rộng từng công ty để tải bảng đơn vị, nút xuất Excel.
- Nhóm menu `Báo cáo & Kiểm toán` trong `navigation.ts` chỉ hiện mục người dùng có quyền (`REPORTS:VIEW` / `AUDIT_LOGS:VIEW`).

## 5. Kiểm thử
- Backend unit: `AuditLogQueryServiceTest`, `HeadcountCalculatorTest`, `ExcelExportsTest`, `ClientIpFilterTest`, `CallerAccessTest`.
- Backend integration: `AuditLogQueryIntegrationTest` (`SEQ = 992_000_000_000L`), `HeadcountReportIntegrationTest` (`SEQ = 993_000_000_000L`), `ModularityTest`, `ArchitectureTest`.
- Frontend Vitest: `AuditLogsPage.test.tsx`, `HeadcountReportPage.test.tsx`, `layout.test.tsx`, `router.test.tsx`.

## 6. Nguồn
US-23 · US-51 · BR-20 · BR-42 · SEC-12 · SEC-14 · SEC-15 · NFR-05 · TASK-025.
