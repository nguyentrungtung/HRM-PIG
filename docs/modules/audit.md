---
title: Module audit — nhật ký truy cập
category: reference
status: draft
owner: backend
updated: 2026-12-10
---
# Module audit — nhật ký truy cập

> [!NOTE]
> Mô tả hệ thống **như hiện tại**. Sửa trong cùng PR với code đổi hành vi (`.agent/rules/project/documentation.md`).

## Mục đích
Ghi nhật ký mọi lần xem đầy đủ dữ liệu nhạy cảm và mọi lần tạo/sửa hồ sơ (BR-20). Không sửa, không xoá qua ứng dụng; giữ ≥ 2 năm.
Đã làm phần ghi (TASK-017). Màn hình tra cứu: TASK-025.

| Thành phần | Vị trí |
|---|---|
| API cho module khác | `AuditFacade.record(AuditEntry)`, `AuditAction` (`VIEW_SENSITIVE`, `CREATE`, `UPDATE`) |
| Cài đặt | `audit/internal/service/AuditFacadeImpl`, `repository/AuditLogRepository` |
| Migration | `V202612101900__audit_log.sql` |
| Test | `AuditLogIntegrationTest` |

## Hành vi
- `record` ghi **trong transaction của bên gọi** (`Propagation.MANDATORY` — gọi ngoài transaction là lỗi): thao tác rollback thì
  dòng nhật ký cũng mất, không có nhật ký "ma".
- `group_id` lấy từ tenant hiện tại (không có tenant → lỗi); người làm (`AuditEntry.Actor`: id, email) do bên gọi truyền vào.
- `fields` chỉ chứa **tên** trường đã xem/đổi, không bao giờ chứa giá trị.

## Dữ liệu
Bảng `audit_log` (xem [data-model](../architecture/data-model.md)):
- append-only bằng quyền DB: `hrm_app` chỉ có `INSERT`, `SELECT`; migration thu hồi `UPDATE`, `DELETE`, `TRUNCATE`;
- RLS theo công ty (`app_company_visible`);
- chỉ mục `(entity_type, entity_id, occurred_at desc)` để xem lịch sử một hồ sơ, `(company_id, occurred_at desc)` để tra theo công ty.

## Phụ thuộc
Chỉ dùng `shared`. Module được phép gọi: organization, identity, employee (`.agent/rules/project/modules.md`).

## Điểm dễ sai
- Bảng mới nhận quyền mặc định có `UPDATE`/`DELETE`: mọi bảng append-only phải `revoke` trong chính migration tạo bảng.
- Chưa có job dọn dữ liệu cũ; khi thêm phải giữ ≥ 2 năm (BR-20).

## Nguồn
BR-20 · ADR-0003 · TASK-017.
