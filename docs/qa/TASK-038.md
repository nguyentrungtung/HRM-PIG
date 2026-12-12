---
task: TASK-038
title: Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV) + Nhắc giấy tờ sắp hết hạn
change: 
updated: 2026-12-12
---
# Test cases — TASK-038 Tải và quản lý giấy tờ nhân viên (MinIO + ClamAV) + Nhắc giấy tờ sắp hết hạn
<!-- 
Written BEFORE writing code (TDD Red-to-Green, kit-testcases).
Tiêu chuẩn Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix):
- TC-01: Happy Path (Positive functional execution)
- TC-02: Boundary & Limits (BVA: min, max, empty, null, unicode)
- TC-03: Negative & Validation (Missing fields, invalid format, conflict 409)
- TC-04: Security & Access Control (Auth 401/403, IDOR/BOLA, token expiry)
- TC-05: State Transition & Business Rules (Invalid state transition, business rule violations)
- TC-06: Resilience & Concurrency (Idempotency, duplicate requests, timeouts)

Mỗi AC phải có ít nhất 1 dòng; mỗi dòng phải trỏ tới file test thật ("path/to/file::test_name") hoặc ghi "manual" kèm lý do.
-->

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — Given tôi là HR có quyền với hồ sơ X When tôi tải file PDF 3 MB loại "Bằng cấp" Then file hiện trong tab Giấy tờ của X, xem trước được trên web | positive | integration | Nhân viên X thuộc công ty; user có `DOCUMENTS:VIEW,CREATE`; ClamAV sạch | Upload PDF hợp lệ (%PDF-) vào `/api/v1/employees/{id}/documents` | HTTP 201, lưu metadata + S3 key UUID, mở tab Giấy tờ thấy file và lấy được URL xem trước | `backend/src/test/java/vn/hrmpig/document/DocumentIntegrationTest.java::uploadAndPreviewPdf` | pass |
| TC-02 | AC2 — Given tôi chọn file 25 MB When tôi tải lên Then hệ thống báo vượt 20 MB và không lưu (negative) | negative | unit | Giới hạn 20 MB (`20 * 1024 * 1024`) | Upload hoặc validate file 25 MB (`20 MB + 1 byte`) | Từ chối với mã `DOC_FILE_TOO_LARGE` (400), không gọi S3/DB | `backend/src/test/java/vn/hrmpig/document/internal/service/FileValidatorTest.java::rejectsOversizedFile` | pass |
| TC-03 | AC3 — Given loại "CCCD scan" đánh dấu nhạy cảm và tôi là Quản lý không có quyền xem dữ liệu nhạy cảm When tôi mở tab Giấy tờ của nhân viên đơn vị mình Then không xem/tải được file CCCD (negative) | security | integration | Loại `CCCD_SCAN` có `sensitive=true`; Quản lý có `DOCUMENTS:VIEW` phạm vi UNIT nhưng thiếu `SENSITIVE:VIEW` | GET danh sách giấy tờ & GET `/api/v1/documents/{id}/download-url` | Danh sách đánh dấu ẩn/không có quyền, gọi `/download-url` hoặc `/content` trả 403 `DOC_SENSITIVE_FORBIDDEN` | `backend/src/test/java/vn/hrmpig/document/DocumentIntegrationTest.java::hidesSensitiveDocumentWithoutPermissionAndAuditsWhenAllowed` | pass |
| TC-04 | AC4 — Given chứng chỉ của X hết hạn 30/06 When tới ngày 31/05 Then giấy tờ có nhãn "Sắp hết hạn" và HR công ty nhận thông báo | positive | integration | Giấy tờ có `expiresAt = 2026-06-30`; HR công ty có quyền `DOCUMENTS:VIEW` | Gọi `scanExpiringDocuments(2026-05-31)` & GET `/api/v1/documents/expiring?days=30` | Trả về `expiringSoon = true`, phát sự kiện `DocumentExpiring`, gửi email nhắc HR và không gửi trùng khi quét lại cùng ngày | `backend/src/test/java/vn/hrmpig/document/DocumentIntegrationTest.java::marksExpiringSoonAndNotifiesHrAndIgnoresWithoutExpiry` | pass |
| TC-05 | AC5 — Given giấy tờ không có ngày hết hạn When hệ thống quét hằng ngày Then không có nhắc nào (negative) | negative | integration | Giấy tờ có `expiresAt = null` | Gọi `scanExpiringDocuments(today)` | Không phát `DocumentExpiring`, không gửi email, không xuất hiện trong `/api/v1/documents/expiring` | `backend/src/test/java/vn/hrmpig/document/DocumentIntegrationTest.java::ignoresDocumentsWithoutExpiry` | pass |
| TC-06 | Từ chối file giả đuôi / sai magic bytes (BR-22) | negative | unit | File đuôi `.pdf` nhưng nội dung là `MZ...` (EXE) | Gọi `FileValidator.validate(...)` | Từ chối với `DOC_UNSUPPORTED_TYPE` | `backend/src/test/java/vn/hrmpig/document/internal/service/FileValidatorTest.java::rejectsSpoofedExtension` | pass |
| TC-07 | Từ chối file nhiễm mã độc ClamAV (ADR-0014) | security | unit | Chuỗi test EICAR hoặc `clamd` trả `FOUND` | Gọi `ClamAvScanner.scan(...)` & upload API | Từ chối với `DOC_VIRUS_DETECTED` (422), không lưu S3/DB | `backend/src/test/java/vn/hrmpig/document/internal/service/ClamAvScannerTest.java::detectsVirusFound` | pass |
| TC-08 | Ghi nhật ký truy cập khi xem/tải giấy tờ nhạy cảm (BR-20) | security | integration | HR có `SENSITIVE:VIEW` | GET `/api/v1/documents/{id}/download-url` với loại `sensitive=true` | Ghi 1 bản ghi `AuditLogEntry` (`VIEW_SENSITIVE`) | `backend/src/test/java/vn/hrmpig/document/DocumentIntegrationTest.java::hidesSensitiveDocumentWithoutPermissionAndAuditsWhenAllowed` | pass |
| TC-09 | UI Tab Giấy tờ hồ sơ nhân viên: tải lên, xem trước PDF, chặn > 20 MB, ẩn nút xem/tải loại nhạy cảm | positive | integration | Mock API `/api/v1/employees/{id}/documents` | Render `EmployeeDocumentsTab`, lọc loại, upload, mở modal xem trước | Hiển thị danh sách, cảnh báo file > 20 MB, ẩn nút xem/tải khi `canAccess=false` | `frontend/src/features/document/__tests__/document.test.tsx::lists documents, blocks >20MB client-side, hides sensitive actions, previews PDF, handles virus error, and deletes via confirm` | pass |
| TC-10 | UI Trang Giấy tờ sắp hết hạn: lọc 30/60/90 ngày & quản lý loại giấy tờ | positive | integration | Mock API `/api/v1/documents/expiring` & `/api/v1/document-types` | Render `ExpiringDocumentsPage`, đổi bộ lọc 60 ngày | Hiển thị đúng bảng nhân viên, loại, ngày hết hạn, số ngày còn lại | `frontend/src/features/document/__tests__/document.test.tsx::shows expiring documents, hides sensitive names, switches 30/60/90 filter, and manages document types` | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** File 0 byte, đúng 20 MB (cho phép), 20 MB + 1 byte (từ chối), `expiresAt` đúng 30 ngày vs 31 ngày.
- [x] **Validation (Negative):** Sai magic bytes, thiếu `docTypeId`, tên file chứa path traversal (`../`).
- [x] **Security & Authorization:** Thiếu `DOCUMENTS:VIEW` (403), thiếu `SENSITIVE:VIEW` với giấy tờ nhạy cảm (403), nhân viên ngoài `DataScope` (403/404), ghi audit log khi xem/tải/tải lên/xoá.
- [x] **State & Business Rules:** Không nhắc giấy tờ không có `expiresAt`, không gửi trùng thông báo trong ngày.
- [x] **Concurrency & Idempotency:** Seed loại giấy tờ mặc định idempotent theo công ty; `expiry_notified_at` tránh gửi lặp.
- [x] **External Failures:** ClamAV mất kết nối → fail-closed `503 DOC_VIRUS_SCAN_UNAVAILABLE`, không lưu file chưa quét.

## Run
```zsh
cd backend && mvn -B test -Dtest="FileValidatorTest,ClamAvScannerTest,DocumentIntegrationTest,ModularityTest,ArchitectureTest"
cd frontend && npx vitest run src/features/document/__tests__/document.test.tsx
```
