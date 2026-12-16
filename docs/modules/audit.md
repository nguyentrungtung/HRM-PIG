---
title: Module audit — nhật ký truy cập
category: reference
status: active
owner: backend
updated: 2026-12-16
---
# Module audit — nhật ký truy cập

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích
Ghi và cung cấp tra cứu nội bộ nhật ký truy cập dữ liệu cá nhân, thao tác quản trị (vai trò/phiên) và xuất báo cáo (BR-20, SEC-09, SEC-12, SEC-15). Không sửa, không xoá qua ứng dụng; giữ ≥ 2 năm.
Phần ghi nền làm ở TASK-017; IP, hành động `DELETE`/`VIEW`/`EXPORT`, tra cứu/lọc và `company_id` null toàn tập đoàn bổ sung ở TASK-025 (màn hình tra cứu thuộc module `reporting`).

| Thành phần | Vị trí |
|---|---|
| API cho module khác | `AuditFacade.record(AuditEntry)`, `AuditFacade.search(AuditLogFilter, Pageable)`, `AuditFacade.listForExport(AuditLogFilter, int)`, `AuditAction` (`VIEW_SENSITIVE`, `CREATE`, `UPDATE`, `DELETE`, `VIEW`, `EXPORT`) |
| Cài đặt | `audit/internal/service/AuditFacadeImpl`, `repository/AuditLogRepository`, `shared/internal/web/ClientIpFilter` (`ClientIp`) |
| Migration | `V202612101900__audit_log.sql`, `V202612161200__audit_log_ip_and_actions.sql` |
| Test | `AuditLogIntegrationTest`, `ClientIpFilterTest` |

## Hành vi
- `record` ghi **trong transaction của bên gọi** (`Propagation.MANDATORY` — gọi ngoài transaction là lỗi): thao tác rollback thì dòng nhật ký cũng mất, không có nhật ký "ma".
- `group_id` lấy từ tenant hiện tại (`TenantContext.current()`); người làm (`AuditEntry.Actor`: id nullable cho `SYSTEM`, email) do bên gọi truyền vào; `ip_address` tự lấy từ `ClientIp.current()` (do `ClientIpFilter` tách từ request).
- `company_id` có thể null cho nhật ký cấp tập đoàn (vd. xem/xuất nhật ký toàn tập đoàn, báo cáo nhân sự toàn tập đoàn).
- `fields` chỉ chứa **tên** trường đã xem/đổi, không bao giờ chứa giá trị.
- `search` và `listForExport` tự dùng Hibernate filter `tenantGroup` hoặc `tenantCompany` tuỳ `filter.companyIds()` (chỉ lấy nhật ký thuộc `group_id` hiện tại).

## Dữ liệu
Bảng `audit_log` (xem [data-model](../architecture/data-model.md)):
- append-only bằng quyền DB: `hrm_app` chỉ có `INSERT`, `SELECT`; migration thu hồi `UPDATE`, `DELETE`, `TRUNCATE`;
- RLS `p_audit_log_tenant`: lọc theo `group_id` và `company_id`, cho phép `app.all_companies = 'true'` đọc/ghi dòng `company_id IS NULL`;
- chỉ mục: `(entity_type, entity_id, occurred_at desc)`, `(company_id, occurred_at desc)`, `(actor_id, occurred_at desc)` (`ix_audit_log_actor`), `(group_id, occurred_at desc)` (`ix_audit_log_group_occurred`).

## Phụ thuộc
Chỉ dùng `shared`. Module được phép gọi: `organization`, `identity`, `employee`, `reporting` (xem `.agent/rules/project/modules.md`).

## Điểm dễ sai
- Bảng mới nhận quyền mặc định có `UPDATE`/`DELETE`: mọi bảng append-only phải `revoke` trong chính migration tạo bảng.
- `AuditFacade.record` dùng `Propagation.MANDATORY`: gọi từ controller không có `@Transactional` (hoặc hàm tự kiểm tra sau truy vấn đọc) phải bọc `TransactionTemplate` (`REQUIRES_NEW`) nếu cần lưu độc lập.
- Chưa có job dọn dữ liệu cũ; khi thêm phải giữ ≥ 2 năm (BR-20).

## Nguồn
BR-20 · ADR-0003 · SEC-15 · TASK-017 · TASK-025.
