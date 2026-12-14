---
id: ADR-0023
title: Tài liệu tới 200 MB, nhiều định dạng, xử lý dạng luồng
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-14
task: TASK-063
---
# ADR-0023: Tài liệu tới 200 MB, nhiều định dạng, xử lý dạng luồng

## Context
BR-22 cũ chỉ nhận PDF, JPG, PNG, DOC, DOCX, XLS, XLSX ≤ 20 MB (ADR-0006, ADR-0014). Ngày 2026-12-14 người dùng yêu cầu module tài liệu
nhận thêm ảnh khác (HEIC/HEIF, WEBP, GIF, BMP, TIFF), Office khác (PPT, PPTX, ODT, ODS, ODP, RTF), văn bản thuần (TXT, CSV) và file
nén (ZIP, RAR, 7Z), tối đa 200 MB/file (TASK-063). Backend cũ đọc cả file vào RAM (`MultipartFile.getBytes()`), quét ClamAV và ghi S3
từ `byte[]`, tải về cũng trả `byte[]` — với 200 MB và vài upload song song sẽ làm cạn heap.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| A. Giữ `byte[]`, chỉ nâng giới hạn | Ít sửa | RAM tăng theo kích thước × số upload đồng thời; nguy cơ OOM | Thấp |
| B. Xử lý dạng luồng: multipart ghi đĩa tạm, kiểm magic bytes trên 64 KB đầu (ZIP đọc danh mục entry), quét ClamAV theo khối 64 KB, ghi S3 bằng `RequestBody.fromInputStream` + độ dài, tải về stream từ S3 | RAM cố định theo khối; giữ fail-closed và kiểm nội dung | Mở luồng nhiều lần (đĩa tạm); ClamAV cần `StreamMaxLength` ≥ 200 MB; timeout dài hơn | Trung bình |
| C. Upload thẳng lên S3 bằng presigned URL rồi quét bất đồng bộ | Không qua backend | File chưa quét nằm trong kho; cần trạng thái "đang quét" và cách ly; nhiều thay đổi | Cao |

## Decision
Chọn B. Giới hạn cấu hình `app.document.max-file-size` (mặc định 200 MB, biến `DOC_MAX_FILE_SIZE`); Spring multipart 201 MB/202 MB và
nginx `client_max_body_size 202m` để vượt giới hạn trả `400 DOC_FILE_TOO_LARGE` thay vì 413. Loại file vẫn xác định bằng nội dung
(`FileSignature`, `ZipContentDetector`); TXT/CSV phải là văn bản không có byte điều khiển. Xem trước trên web chỉ cho PDF, JPEG, PNG,
WEBP, GIF; loại khác tải về. Thay thế phần "≤ 20 MB" trong ADR-0006 và ADR-0014.

## Consequences
- RAM backend không tăng theo kích thước file; cần đĩa tạm cho multipart (≤ 202 MB/upload đang chạy).
- `clamd` phải cấu hình `StreamMaxLength`/`MaxFileSize` ≥ 210M, `MaxScanSize` ≥ 420M (đã đặt trong `compose.yaml`); prod (TASK-044) phải làm tương tự.
- File nén được quét ClamAV nhưng không giải nén để kiểm từng file bên trong ngoài phạm vi ClamAV.
- Upload 200 MB qua mạng chậm cần timeout nginx/ClamAV dài hơn (300 s / 120 s, cấu hình được).

## Enforcement
`FileValidatorTest` (định dạng, giả mạo đuôi, ranh giới 200 MB, chỉ đọc phần đầu file), `ClamAvScannerTest::streamsInChunks`,
`DocumentLibraryIntegrationTest` (`uploadsNewFormats`, `streamsContentDownload`, `failsClosedWhenScanFails`), test frontend chặn > 200 MB.
