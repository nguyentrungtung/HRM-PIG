---
id: ADR-0006
title: Lưu file: MinIO (chuẩn S3) chạy cùng hệ thống
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0006: Lưu file: MinIO (chuẩn S3) chạy cùng hệ thống

## Context
G7 (giấy tờ số hoá, kho tài liệu có phiên bản), biên bản tài sản, công văn scan; file ≤ 20 MB, xem trước PDF/ảnh (BR-22); ước ~100 GB
năm đầu (SOLUTION §0 câu 6); chạy on-prem hoặc VPS, có thể lên cloud sau.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **MinIO (API S3) trong Docker Compose; ứng dụng dùng AWS SDK S3** | Đổi sang S3/R2/Wasabi không sửa code; versioning, đường dẫn ký hạn ngắn | Thêm một container phải sao lưu | Thấp |
| Thư mục trên đĩa máy chủ | Đơn giản | Khó mở rộng sang nhiều máy; tự làm phiên bản và phân quyền tải | Thấp |
| Chỉ S3 cloud | Không phải vận hành | Không chạy được on-prem không có internet | Thấp |

## Decision
File lưu trong **MinIO** (bucket riêng theo loại: `employee-docs`, `company-docs`, `attachments`), khoá đối tượng không chứa thông tin
cá nhân (UUID); metadata, quyền và phiên bản do module document quản lý trong PostgreSQL. Tải lên/xuống qua API của ứng dụng (kiểm quyền,
ghi nhật ký BR-20) rồi chuyển hướng tới **đường dẫn ký hạn 5 phút**. Kiểm loại file bằng nội dung (magic bytes), không chỉ đuôi; quét mã độc:
kit-appsec quyết (ClamAV tuỳ chọn).

## Consequences
- Tích cực: chạy được on-prem và cloud; sao lưu file tách khỏi DB.
- Tiêu cực: MinIO cần mã hoá ở mức đĩa/bucket cho giấy tờ nhạy cảm (kit-appsec); DevOps sao lưu bucket.

## Enforcement
Test tích hợp với MinIO Testcontainers: tải lên sai loại/quá 20 MB bị từ chối; người không có quyền không nhận được đường dẫn ký.
