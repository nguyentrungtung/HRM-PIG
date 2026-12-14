---
title: Module advance
category: reference
status: approved
owner: HRM
updated: 2026-12-14
---
# Module advance

## Purpose and scope
Quản lý vòng đời tạm ứng mua sắm nội bộ theo [US-54](../ba/stories/US-54-de-nghi-tam-ung-mua-sam-va-chi-tien.md), [US-55](../ba/stories/US-55-quyet-toan-tam-ung-mua-sam.md) và `BR-45`:
- Đề nghị tạm ứng theo 5 danh mục cố định (`STATIONERY`, `SUPPLIES`, `FEES`, `EQUIPMENT`, `OTHER`), tự sinh mã `TU-YYYY-NNNN` theo công ty/năm.
- Luồng duyệt qua loại đơn mẫu hệ thống `ADVANCE_PURCHASE` (`WorkflowFacade.submitSystemRequest`), hỗ trợ điều kiện theo số tiền.
- HR ghi nhận đã chi (tính hạn quyết toán `disbursedDate + settlementDays`, mặc định 15 ngày, cấu hình `1..365` ngày/công ty).
- Nhân viên tải chứng từ (`JPG`/`PNG`/`PDF` ≤ 10 MB, quét virus fail-closed qua `AttachmentFacade`) và nộp các dòng quyết toán (`1..50` dòng), hệ thống tính chênh lệch hoàn lại / chi bù.
- HR trả về kèm lý do hoặc xác nhận hoàn tất quyết toán (khoá sửa); tạo tài sản cố định từ dòng quyết toán qua `AssetFacade.createFromSource` (`sourceRef = "advance-line:" + lineId`).
- Danh sách "Tạm ứng chưa quyết toán" và nhãn `Quá hạn` (`status == DISBURSED && today > settlementDueDate` theo `Asia/Ho_Chi_Minh`).

## Where it lives
| Part | Location |
|---|---|
| Code | `backend/src/main/java/vn/hrmpig/advance/**` |
| UI | `frontend/src/features/advance/**` (`/advances`, `/advances/:id`) |
| Migrations | `backend/src/main/resources/db/migration/V202612141720__advance_module.sql` |
| Tests | `backend/src/test/java/vn/hrmpig/advance/**`, `frontend/src/features/advance/__tests__/advance.test.tsx` |

## Data
Xem chi tiết bảng và RLS tại [data-model.md](../architecture/data-model.md):
- `adv_settings`: 1 dòng/công ty (`settlement_days` trong `1..365`, `@Version`, RLS `app_company_visible`).
- `adv_code_counter`: bộ đếm cấp mã `TU-YYYY-NNNN` theo `(company_id, year)`.
- `adv_advance`: hồ sơ tạm ứng (`code` unique trong công ty, `workflow_request_id` unique, `@Version`, RLS `app_company_visible`).
- `adv_settlement_line`: các dòng chi thực tế (`1..50` dòng, `asset_id` unique đảm bảo 1 dòng tạo tối đa 1 tài sản).
- `adv_receipt`: danh sách tệp chứng từ đã tải cho khoản tạm ứng (`attachment_id` unique).

## API and permissions
Hợp đồng OpenAPI tại [openapi.yaml](../api/openapi.yaml) (tag `advance`):
- `GET/PUT /api/v1/companies/{companyId}/advance-settings`: `ADVANCES:VIEW` / `ADVANCES:UPDATE`.
- `GET /api/v1/companies/{companyId}/advances/unsettled-summary`, `GET/POST /api/v1/companies/{companyId}/advances`: `ADVANCES:VIEW` / `ADVANCES:CREATE`.
- `GET /api/v1/advances/{id}`: người đề nghị, người được giao duyệt trên đơn liên kết, hoặc có `ADVANCES:VIEW` đạt phạm vi; công ty khác → `404` (RLS).
- `POST /api/v1/advances/{id}/cancel`, `POST /api/v1/advances/{id}/receipts`, `PUT /api/v1/advances/{id}/settlement`: chỉ người đề nghị.
- `GET /api/v1/advances/{id}/receipts/{attachmentId}`: quyền xem khoản tạm ứng.
- `POST /api/v1/advances/{id}/disburse`, `POST /api/v1/advances/{id}/settlement/return`, `POST /api/v1/advances/{id}/settlement/confirm`: `ADVANCES:UPDATE`.
- `POST /api/v1/advances/{id}/settlement-lines/{lineId}/asset`: `ADVANCES:UPDATE` + `ASSETS:CREATE`.

## Events and integrations
- `WorkflowFacade` (`submitSystemRequest`, `cancelSystemRequest`, `requestInfo`) và lắng nghe `RequestDecided` (`AdvanceWorkflowListener`, `@ApplicationModuleListener` + `CurrentTenant` + `REQUIRES_NEW` + `PESSIMISTIC_WRITE`).
- `AttachmentFacade` (`store`, `read`, `delete`) cho chứng từ.
- `AssetFacade.createFromSource` tạo tài sản gắn `sourceRef = "advance-line:" + lineId`.
- `IdentityFacade` (`companyAdvanceHrEmails`, `emailByAccountId`) + `AdvanceNotificationEvent` → `AdvanceMailer` gửi email sau commit (cần chi, đã chi, trả về, đã quyết toán).
- `AdvanceDevSeed` (`DevSeedStep` thứ tự 60) tạo dữ liệu mẫu đủ trạng thái.

## Business rules as decided
- 5 danh mục cố định (`STATIONERY`, `SUPPLIES`, `FEES`, `EQUIPMENT`, `OTHER`); không cho HR tự thêm.
- Hạn quyết toán mặc định `15` ngày sau ngày chi, cấu hình `1..365` ngày theo công ty.
- Cho phép gửi đề nghị mới dù còn khoản chưa quyết toán (UI chỉ hiện cảnh báo).
- Chứng từ chỉ nhận `JPG`, `PNG`, `PDF` ≤ `10 MB`, quét ClamAV fail-closed (`503` khi dịch vụ tắt).
- Luồng trạng thái: `PENDING_APPROVAL` → `PENDING_DISBURSEMENT` | `REJECTED` | `CANCELLED`; `PENDING_DISBURSEMENT` → `DISBURSED` | `CANCELLED`; `DISBURSED` → `PENDING_CONFIRMATION`; `PENDING_CONFIRMATION` → `DISBURSED` (trả về) | `SETTLED` (xác nhận, khoá sửa).

## Pitfalls
- `@ApplicationModuleListener` xử lý `RequestDecided` chạy ngoài phiên HTTP nên phải nạp `CurrentTenant` + mở `REQUIRES_NEW` + khoá `PESSIMISTIC_WRITE` trước khi truy vấn/cập nhật `adv_advance` để RLS và idempotency hoạt động đúng.

## Sources
- [US-54](../ba/stories/US-54-de-nghi-tam-ung-mua-sam-va-chi-tien.md), [US-55](../ba/stories/US-55-quyet-toan-tam-ung-mua-sam.md)
- [ADR-0022](../adr/0022-tam-ung-mua-sam-dung-workflow-va-attachment.md)
- [TASK-061](../../.agent/tasks/TASK-061-tam-ung-mua-sam-de-nghi-chi-quyet-toan-t.md)
