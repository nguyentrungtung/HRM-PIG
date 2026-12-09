---
id: ADR-0018
title: Thay MinIO bằng Garage làm kho file S3
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-09
task: TASK-011
---
# ADR-0018: Thay MinIO bằng Garage làm kho file S3

## Context
ADR-0006 chọn MinIO (API S3) chạy trong Docker Compose. Khi dựng runtime (TASK-011, 2026-12-09): image `minio/minio` không còn tải được
từ Docker Hub, quay.io không còn tag phát hành; dự án MinIO mã nguồn mở đã ngừng phát hành bản build cộng đồng và chỉ còn bảo trì.
Cần một kho tương thích S3 tự chạy được (on-prem/VPS), image chính thức cho cả amd64 và arm64, đủ cho ~100 người (~100 GB năm đầu).

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| MinIO bản build của Chainguard (`chainguard/minio`) | Không đổi ADR-0006 | MinIO không còn phát triển; bản miễn phí chỉ có tag `latest`; image không có shell để healthcheck | Thấp bây giờ, rủi ro về sau |
| **Garage (`dxflrs/garage`)** | Mã nguồn mở (AGPL-3.0, chỉ chạy dịch vụ, không sửa mã), nhẹ, image chính thức amd64/arm64, có presigned URL và SSE-C | Không có S3 object versioning/object lock; phải khởi tạo layout + bucket + khoá bằng lệnh `garage` | Thấp |
| SeaweedFS | Apache-2.0, nhiều tính năng | Cấu hình và vận hành phức tạp hơn cho quy mô nhỏ | Trung bình |

## Decision
Kho file dùng **Garage** thay cho MinIO; mọi điểm khác của ADR-0006 giữ nguyên: ứng dụng gọi qua **API S3 (AWS SDK)**, bucket theo loại,
khoá đối tượng là UUID, đường dẫn ký hạn 5 phút, quét ClamAV bắt buộc. Phiên bản tài liệu do ứng dụng quản lý (`doc_version`, mỗi phiên
bản một khoá riêng) nên không cần S3 object versioning.
Người chọn: Tùng Nguyễn (trả lời câu hỏi trong TASK-011, 2026-12-09).

## Consequences
- Tích cực: có image chạy được trên máy dev (arm64) và VPS (amd64); không khoá vào sản phẩm đã ngừng phát triển; đổi sang S3 cloud
  vẫn không sửa code.
- Tiêu cực: khởi tạo lần đầu phải chạy `garage layout assign/apply`, tạo bucket và khoá truy cập (script khởi tạo — TASK-038);
  test tích hợp dùng `GenericContainer` (Testcontainers không có module Garage).
- Việc tiếp theo: TASK-011 thay dịch vụ `minio` bằng `garage` trong compose; TASK-038 khởi tạo bucket/khoá và nối AWS SDK.

## Enforcement
Compose chỉ có dịch vụ `garage` (không còn `minio`); test tích hợp tải lên/ký đường dẫn chạy trên Garage (TASK-038). Review khi nâng major.
