---
title: Module asset
category: reference
status: active
owner: backend
updated: 2026-12-17
---
# Module `asset` (`vn.hrmpig.asset`)

## 1. Mục đích
Quản lý tài sản, máy móc của công ty theo luồng đơn giản (`US-37`, `US-39`, `BR-31`, `ADR-0022`): danh mục tài sản theo loại, mã tự sinh theo tiền tố, in tem QR dán lên tài sản, giao cho nhân viên hoặc đặt tại vị trí (đơn vị), thu hồi, đổi trạng thái và lịch sử chỉ thêm. Không có kiểm kê, biên bản, khấu hao (giai đoạn 2).

## 2. Dữ liệu sở hữu (`V202612131510__asset_module.sql`)
- `ast_asset_type`: loại tài sản theo công ty (`name`, `code_prefix` 2–6 chữ hoa/số, duy nhất trong công ty, `next_seq`, `active`) + RLS `app_company_visible`.
- `ast_asset`: tài sản (`code` duy nhất không phân biệt hoa thường trong công ty, `name`, `serial`, `value` VND, `purchase_date`, `supplier`, `status`, `holder_employee_id` **hoặc** `location_unit_id` + `location_note`, `since`, `photo_attachment_id` → `doc_attachment`, `source_ref`) + RLS. Ràng buộc: chỉ một trong người giữ / vị trí; có chỗ đặt ⇔ `IN_USE`.
- `ast_asset_event`: lịch sử, chụp trạng thái sau mỗi thao tác (`action`, `status`, người giữ / vị trí, `condition`, `event_date`, `actor_account_id`, `actor_email`, `note`). Trigger chặn `UPDATE`/`DELETE` (chỉ thêm).
- Quyền `ASSETS` (`V202612131520__iam_add_assets_permission.sql`): mẫu ADMIN đủ quyền, HR mọi quyền trừ APPROVE.

## 3. Public API & Phụ thuộc
- **Public API**:
  - `AssetFacade.heldBy(employeeId)` → `HeldAsset(id, code, name, since)` — để checklist nghỉ việc (US-47) và `advance` (TASK-061) dùng.
  - `AssetFacade.createFromSource(companyId, NewAsset)` → `CreatedAsset(id, code)` — tạo tài sản từ dòng quyết toán tạm ứng (TASK-061).
  - `AssetFacade.returnFromChecklist(ChecklistReturn)` → `ReturnOutcome(assetCode, released)` — cài bởi `AssetFacadeImpl` và `ChecklistAssetReturner` (`TASK-072`) để thu hồi tài sản (`GOOD|BROKEN|LOST`) từ checklist nghỉ việc (idempotent nếu tài sản không còn do nhân viên đó giữ).
- **Phụ thuộc**: `shared`, `audit`, `organization`, `identity`, `employee`, `document` (`AttachmentFacade` lưu ảnh qua kho file + quét virus).

## 4. API & Quyền (`docs/api/openapi.yaml`, tag `asset`)
- `GET/POST /api/v1/asset-types`, `PUT /api/v1/asset-types/{id}` (`ASSETS:VIEW/CREATE/UPDATE`).
- `GET /api/v1/assets` (lọc `typeId`, `status`, `unitId`, `holderEmployeeId`, `q`, hoặc `ids` ≤ 240 cho trang in tem; `size` ≤ 240), `POST /api/v1/assets` (`ASSETS:CREATE`; để trống `code` thì sinh `<tiền tố>-0001`, khoá dòng loại để không trùng).
- `GET/PUT /api/v1/assets/{id}` (`ASSETS:VIEW/UPDATE`, sửa cần `version`).
- `POST /api/v1/assets/{id}/assignment` (Trong kho → Đang dùng; đúng một trong `employeeId` / `unitId`), `/return` (Đang dùng → Trong kho / Hỏng / Mất theo `condition`), `/status` (`MARK_BROKEN`, `MARK_LOST`, `REPAIRED`, `DISPOSE` — thanh lý cần `ASSETS:DELETE` và không còn người giữ).
- `GET /api/v1/assets/{id}/events` (lịch sử), `GET/POST /api/v1/assets/{id}/photo` (JPEG/PNG ≤ 5 MB; xem ảnh cần `ASSETS:VIEW` hoặc là người giữ).
- `GET /api/v1/assets/mine`: tài sản người gọi đang giữ (chỉ cần đăng nhập).
- `GET /api/v1/asset-opening-import-template`, `POST /api/v1/companies/{companyId}/assets/opening-imports` (`TASK-075`, `US-53`, `BR-44`): nhập tài sản đầu kỳ từ Excel (`ASSETS:CREATE` + `CallerAccess.reaches` cho nhân viên được gắn); all-or-nothing (422 `COMMON_IMPORT_ROWS_INVALID`), upsert idempotent theo `(company_id, upper(code))`, chỉ đổi trạng thái và ghi `ast_asset_event` mới khi người giữ/vị trí thực sự thay đổi, đồng thời ghi `audit_log`.

## 5. Giao diện (`frontend/src/features/asset`)
- `/assets`: danh sách, lọc, thêm, quản lý loại, chọn tối đa 240 tài sản → "In tem".
- `/assets/labels?ids=…`: tờ A4 3 × 8 = 24 tem (70 × 37 mm), mỗi tem có QR (URL `/assets/{id}`), mã và tên; in bằng hộp thoại in của trình duyệt (`labels.css`, `@page A4`).
- `/assets/{id}`: trang QR mở tới — chi tiết, ảnh, thao tác giao / thu hồi / đổi trạng thái, lịch sử. Không có quyền → "Không có quyền xem tài sản này" (403 cùng công ty, 404 công ty khác do RLS).
- `/my-assets`: "Tài sản của tôi", chỉ xem.
- `/employees/imports` (panel `Nhập tài sản đang cấp phát đầu kỳ`, hiện khi có `ASSETS:CREATE`): tải file mẫu và nhập tài sản đầu kỳ.

## 6. Điểm dễ sai
- Trang in tem gọi `GET /assets?ids=` theo lô 50 id: 240 UUID trong một query string vượt giới hạn header 8 KB của Tomcat.
- Chuyển trạng thái nằm trong `AssetRules` (thuần, có unit test); đổi luật thì sửa ở đó và `allowedChanges` phía frontend.
- Ảnh chỉ JPEG/PNG vì `MagicBytesDetector` chỉ nhận diện hai định dạng ảnh này. Tách lớp dịch vụ (`TASK-094`): `AssetService` phụ trách ghi/luân chuyển, `AssetQueryService` phụ trách truy vấn/lọc/lịch sử, `AssetPhotoService` chạy `AttachmentFacade.store/read/delete` ngoài giao dịch DB bằng `TransactionTemplate`, kiểm `file.getSize() > 5 MB` trước `file.getBytes()` (`400 DOC_FILE_TOO_LARGE`), dọn file mới nếu `writeTx` thất bại và xoá ảnh cũ best-effort sau commit.
- Dữ liệu mẫu: `AssetDevSeed` (thứ tự 55) tạo 3 loại LT/MH/MC và 4 tài sản mỗi công ty, sự kiện ghi dưới tài khoản HR demo.
- Tích hợp từ module `advance` (TASK-061): `AssetFacade.createFromSource(companyId, NewAsset)` tạo tài sản từ dòng quyết toán với `sourceRef = "advance-line:" + lineId` và trả về `CreatedAsset(id, code)`.
- Tích hợp từ module `onboarding` (`TASK-072`): `AssetFacade.returnFromChecklist(ChecklistReturn)` kiểm tra tài sản còn `IN_USE` bởi đúng `employeeId` trước khi chuyển trạng thái và ghi `ast_asset_event` `RETURNED`.
