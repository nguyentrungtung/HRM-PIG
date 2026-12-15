---
task: TASK-063
title: Upload tài liệu: sửa cấu hình ClamAV/S3/nginx, thêm định dạng và nâng giới hạn 200 MB
change: 
updated: 2026-12-14
---
# Test cases — TASK-063 Upload tài liệu: sửa cấu hình ClamAV/S3/nginx, thêm định dạng và nâng giới hạn 200 MB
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
| TC-01 | AC1 — When HR uploads a valid JPG/PNG/PDF through the Docker stack (frontend :8081 → nginx → backend → ClamAV → Garage) Then the file is saved and listed (no `ClamAV unavailable at localhost`, no 413 for files > 1 MB). | positive | e2e (manual) | stack `kit-run up` với `.env` có khoá S3 | upload ảnh 3 MB, PDF 15 MB ở Hồ sơ NV → Giấy tờ và Kho tài liệu | 201, file hiện trong danh sách, log backend không có `ClamAV unavailable` | manual — cần stack Docker thật (nginx + clamd + Garage) | manual — đã chạy, pass (Tùng Nguyễn, 2026-12-15: tải lên ở Kho tài liệu công ty sau TASK-064) |
| TC-02 | AC1 — backend container nhận cấu hình ClamAV/S3 | positive | config | `compose.yaml` | `docker compose config` | `backend.environment` có `CLAMAV_HOST=clamav`, `S3_ENDPOINT=http://garage:3900`; nginx `client_max_body_size 202m` | manual — `docker compose config` + `nginx -t` trong container | manual — đã chạy, pass (2026-12-15: backend có `CLAMAV_HOST=clamav`, `S3_ENDPOINT=http://garage:3900`; `nginx -t` ok, `client_max_body_size 202m`) |
| TC-03 | AC2 — When a file of a newly allowed format (HEIC/HEIF, WEBP, GIF, BMP, TIFF, PPT, PPTX, ODT, ODS, ODP, RTF, TXT, CSV, ZIP, RAR, 7Z) is uploaded Then it is accepted and stored with the MIME type detected from its content. | positive | unit | header mẫu từng định dạng | `validate(name, source)` | MIME đúng từng loại | backend/src/test/java/vn/hrmpig/document/internal/service/FileValidatorTest.java::acceptsNewFormatsByContent | pass |
| TC-04 | AC2 — upload định dạng mới qua API | positive | integration | Testcontainers Postgres + scanner/S3 giả | POST upload `.pptx`, `.zip` | 201, `contentType` đúng | backend/src/test/java/vn/hrmpig/document/DocumentLibraryIntegrationTest.java::uploadsNewFormats | pass |
| TC-05 | AC3 — When the content does not match an allowed format (e.g. an executable renamed `.jpg`, a `.txt` containing NUL bytes, an OLE2 file named `.exe`) Then 400 `DOC_UNSUPPORTED_TYPE` lists the allowed formats and nothing is stored. | negative | unit | MZ header tên `.jpg`; TXT có byte 0; OLE2 tên `.exe`; ZIP tên `.docx` không có `word/` | `validate` | `DOC_UNSUPPORTED_TYPE`, thông báo liệt kê định dạng | backend/src/test/java/vn/hrmpig/document/internal/service/FileValidatorTest.java::rejectsDisguisedOrBinaryText | pass |
| TC-06 | AC4 — When a file of exactly 200 MB is uploaded Then it is accepted; When it is 200 MB + 1 byte Then 400 `DOC_FILE_TOO_LARGE` (not 413 from nginx/Spring), and the frontend blocks it before sending with "File vượt quá giới hạn 200 MB". | boundary | unit | size = 200 MB / 200 MB + 1 (nguồn giả, không cấp phát thật) | `validate` | nhận / `DOC_FILE_TOO_LARGE` | backend/src/test/java/vn/hrmpig/document/internal/service/FileValidatorTest.java::enforcesConfiguredLimitAtBoundary | pass |
| TC-07 | AC4 — frontend chặn > 200 MB | boundary | component | File giả 200 MB + 1 | chọn file ở form upload | thông báo "File vượt quá giới hạn 200 MB", không gọi API | frontend/src/features/document/__tests__/document.test.tsx::blocks files over 200 MB before upload | pass |
| TC-08 | AC5 — When a large file is uploaded or downloaded through the backend Then it is streamed (validator, ClamAV and S3 read from the multipart temp file / S3 stream in chunks) so backend memory does not grow with the file size. | non-functional | unit | luồng 5 MB đếm số byte đọc mỗi lần | `ClamAvScanner.scan(name, stream)` với clamd giả | gửi theo khối ≤ 64 KB, không `readAllBytes` | backend/src/test/java/vn/hrmpig/document/internal/service/ClamAvScannerTest.java::streamsInChunks | pass |
| TC-09 | AC5 — tải về qua proxy là luồng | non-functional | integration | tài liệu đã upload | GET `/content` | body đúng byte, trả `InputStreamResource` có `Content-Length`, không gọi `storage.get` | backend/src/test/java/vn/hrmpig/document/DocumentLibraryIntegrationTest.java::streamsContentDownload | pass |
| TC-10 | AC5 — thử tay file lớn | non-functional | e2e (manual) | stack Docker | upload file 199 MB, theo dõi `docker stats` backend | thành công, RAM backend không tăng ~200 MB | manual — cần stack + file lớn | manual — chưa chạy; đóng task theo yêu cầu người dùng (2026-12-15), theo dõi trong STATE.md |
| TC-11 | AC6 — When ClamAV is down or reports a virus Then the upload fails closed with 503 `DOC_VIRUS_SCAN_UNAVAILABLE` / 422 `DOC_VIRUS_DETECTED` and no S3 object or DB row is left. | resilience | integration | scanner giả báo virus / mất kết nối | POST upload | 503, không gọi `storage.put`, không có dòng DB (422 virus: test hiện có `ClamAvScannerTest::detectsVirusFound`) | backend/src/test/java/vn/hrmpig/document/DocumentLibraryIntegrationTest.java::failsClosedWhenScanFails | pass |
| TC-12 | AC7 — When an uploaded file is WEBP or GIF Then it is previewable inline like PDF/JPG/PNG; When it is any other new format Then it is offered as a download. | positive | unit | MIME webp/gif/heic/pptx | `FileValidator.isPreviewable`, `LibraryDocumentVersion.isPreviewable` | webp/gif = true; heic/pptx/zip = false | backend/src/test/java/vn/hrmpig/document/internal/service/FileValidatorTest.java::previewsWebpAndGifOnly | pass |
| TC-13 | Bảo mật — quyền upload không đổi | security | integration | người không có quyền UPLOAD thư mục | POST upload | 403 như cũ | backend/src/test/java/vn/hrmpig/document/DocumentLibraryIntegrationTest.java::deniesFolderAndDocumentWhenRoleNotGranted | pass |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [x] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [x] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [x] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
`.agent/scripts/kit-run testcov` (unit + `*IntegrationTest` + Vitest); thủ công: `.agent/scripts/kit-run up` rồi TC-01/02/10.
