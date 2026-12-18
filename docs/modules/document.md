---
title: Module document
category: reference
status: active
owner: backend
updated: 2026-12-18
---
# Module `document` (`vn.hrmpig.document`)

## 1. Mục đích
Lưu trữ và quản lý giấy tờ nhân viên trên kho S3 tương thích **Garage** (`ADR-0018`), kiểm tra nội dung file bằng magic bytes (`BR-22`), quét mã độc bắt buộc qua **ClamAV** (`ADR-0014`), phân quyền theo hồ sơ và dữ liệu nhạy cảm (`BR-23`), ghi nhật ký truy cập (`BR-20`), và quét nhắc giấy tờ sắp hết hạn hằng ngày (`US-25`).

## 2. Dữ liệu sở hữu (`V202612121400__document_module.sql`)
- `doc_type`: danh mục loại giấy tờ theo công ty (`company_id`, `code`, `name`, `sensitive`, `requires_expiry`, `mandatory`, `active`) + RLS `app_company_visible`. (`V202612162110__document_mandatory_and_attendance_location_purge.sql`, TASK-073: mặc định `CONTRACT_SCAN` và `DECISION` có `mandatory = true`, các loại còn lại `false`).
- `doc_file`: metadata giấy tờ gắn `employee_id`, `doc_type_id`, `storage_bucket`, `storage_key` (UUID), `original_name`, `content_type`, `size_bytes`, `issued_date`, `expires_at`, `expiry_notified_at` + RLS `app_company_visible`.
- `doc_folder`, `doc_folder_acl` (`V202612121800__document_library.sql`, TASK-040): cây thư mục tài liệu công ty và phân quyền (`ALL_COMPANY` / `ROLE` / `UNIT` × `VIEW` / `UPLOAD` / `MANAGE`, kế thừa từ cha nếu `inherit_parent = true`).
- `doc_attachment` (`V202612131500__document_attachments.sql`, TASK-060): file đính kèm của module khác (`owner_module`, `storage_key`, `original_name`, `content_type`, `size_bytes`) + RLS — ví dụ ảnh tài sản.
- `doc_library_document`, `doc_library_version`: tài liệu kho công ty, bộ đếm `current_version`, xoá mềm vào thùng rác 30 ngày (`deleted_at`), và lịch sử phiên bản bất biến.

## 3. Public API & Phụ thuộc
- **Public API**:
  - `DocumentFacade.ensureDefaultTypes(groupId, companyId)` và `documentsExpiringBetween(companyId, from, to)` (TASK-069 cho module `calendar`)
  - `EmployeeScopeLookup` (SPI do `employee` cài đặt để kiểm tra `DataScope` mà không tạo phụ thuộc vòng)
  - `AttachmentFacade.store/read/delete` (TASK-060, ADR-0022): lưu file của module khác qua cùng kho, kiểm tra magic bytes, loại cho phép, cỡ tối đa và quét virus fail-closed.
  - Sự kiện `DocumentExpiring` (phát khi giấy tờ còn ≤ 30 ngày tới `expiresAt`)
- **Phụ thuộc**: `shared`, `audit`, `identity`, `organization`.

## 4. API & Quyền (`docs/api/openapi.yaml`)
- `GET/POST /api/v1/document-types`, `PUT/DELETE /api/v1/document-types/{id}` (`DOCUMENTS:VIEW/UPDATE/DELETE`)
- `GET/POST /api/v1/employees/{employeeId}/documents` (`DOCUMENTS:VIEW/CREATE` + `DataScope` + `SENSITIVE:VIEW` cho loại nhạy cảm)
- `GET /api/v1/documents/{id}/download-url`, `GET /api/v1/documents/{id}/content` (presigned URL 5 phút nếu có `S3_PUBLIC_ENDPOINT`, fallback stream `/content`; ghi `AuditAction.VIEW_SENSITIVE` khi loại nhạy cảm)
- `DELETE /api/v1/documents/{id}` (`DOCUMENTS:DELETE`)
- `GET /api/v1/documents/expiring?companyId=...&days=30` (`DOCUMENTS:VIEW`)
- `GET/POST /api/v1/document-folders`, `PUT/DELETE /api/v1/document-folders/{folderId}`, `GET/PUT /api/v1/document-folders/{folderId}/permissions` (US-26, BR-24)
- `GET/POST /api/v1/document-folders/{folderId}/documents`, `GET /api/v1/library-documents/search`, `GET /api/v1/library-documents/trash`, `GET /api/v1/library-documents/{id}/versions`, `POST /api/v1/library-documents/{id}/versions/{ver}/restore`, `GET /api/v1/library-documents/{id}/download-url|content`, `DELETE /api/v1/library-documents/{id}`, `POST /api/v1/library-documents/{id}/restore`, `DELETE /api/v1/library-documents/{id}/permanent` (US-27, BR-24; job `DocumentTrashService` tự xoá vĩnh viễn sau 30 ngày).

## 5. Điểm dễ sai
- Giới hạn 200 MB (ADR-0023) kiểm tra ở client (`MAX_DOCUMENT_BYTES`), `FileValidator` (`app.document.max-file-size`, biến `DOC_MAX_FILE_SIZE`) và `GlobalExceptionHandler` (`MaxUploadSizeExceededException` → `400 DOC_FILE_TOO_LARGE`). Spring multipart (201/202 MB) và nginx `client_max_body_size 202m` phải lớn hơn giới hạn này, nếu không người dùng nhận 413.
- Upload/tải về xử lý dạng luồng (`UploadSource`, `UploadSteps`, `FileStoragePort.open`): không gọi `getBytes()`/`readAllBytes()` trên file người dùng. Luồng `validate → ClamAV → S3 put → tx.execute(persist)` được hợp nhất trong `FileUploadPipeline` (TASK-093) cho `EmployeeDocumentService`, `LibraryDocumentService` và `AttachmentService`, đảm bảo toàn bộ I/O mạng chạy ngoài DB TX và tự động gọi `storage.delete` dọn object S3 mồ côi khi bước lưu DB thất bại; `AttachmentService.delete` đăng ký `TransactionSynchronization.afterCommit()` nếu đang ở trong TX ngoài. Loại file nhận diện bằng nội dung (`FileSignature`, `ZipContentDetector` cho OOXML/ODF, kiểm văn bản cho TXT/CSV); danh sách định dạng ở `MagicBytesDetector.ALLOWED_FORMATS` và `DOCUMENT_ACCEPT` (frontend) phải khớp nhau.
- Chạy trong Docker: backend cần `CLAMAV_HOST=clamav`, `S3_ENDPOINT=http://garage:3900` và khoá S3 (`compose.yaml`); `clamd` cần `StreamMaxLength` ≥ 210M.
- `ClamAvScanner` chạy **fail-closed**: nếu `clamd` không kết nối được sẽ từ chối tải lên (`503 DOC_VIRUS_SCAN_UNAVAILABLE`) và không lưu file vào Garage.
- Quét hết hạn bỏ qua bản ghi có `expires_at IS NULL` và ghi `expiry_notified_at` để không gửi lặp trong cửa sổ 30 ngày. Cả `DocumentExpiryService.scheduledScan` (`document:expiry-scan`, 08:00 giờ VN) và `DocumentTrashService.scheduledPurge` (`document:trash-purge`, 02:30 giờ VN) đều chạy dưới `@SchedulerLock` và múi giờ `Asia/Ho_Chi_Minh` (TASK-093).
- **Giới hạn giấy tờ không bắt buộc sau 2 năm nghỉ việc (`BR-43`, `ADR-0015`, TASK-073):** Với tài liệu có `mandatory = false` của nhân viên `TERMINATED` đã qua `leaving_on + 2 năm` (giờ VN, đọc qua `EmployeeScopeLookup`), `DocumentAccessGuard` và `EmployeeDocumentService` chỉ cho phép Quản trị dữ liệu (`PRIVACY:VIEW`, không phải `SYSTEM_ADMIN`) có `DOCUMENTS:VIEW` xem/tải/xoá; các vai trò khác nhận `canAccess = false` trong danh sách và `403 DOC_RETENTION_RESTRICTED` khi gọi `download-url`, `/content` hoặc `DELETE`. Giấy tờ `mandatory = true` (`CONTRACT_SCAN`, `DECISION`) và hồ sơ nghỉ ≤ 2 năm không bị giới hạn thêm.
