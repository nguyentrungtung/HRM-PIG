---
id: ADR-0005
title: Bất đồng bộ: sự kiện miền có outbox (Spring Modulith) + việc nặng qua Redis Streams
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0005: Bất đồng bộ: sự kiện miền có outbox (Spring Modulith) + việc nặng qua Redis Streams

## Context
Cần chạy nền: gửi email/thông báo (BR-19), nhập Excel/file chấm công (NFR-06), lập kỳ lương, nhắc duyệt quá hạn, quét hợp đồng/giấy tờ
sắp hết hạn, cộng phép theo tháng, nhắc lịch. ADR-0001 chọn Redis làm hàng đợi. Việc phải không mất khi ứng dụng khởi động lại và
không chạy trùng khi có nhiều instance.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Sự kiện miền qua Spring Modulith (bảng event publication trong PostgreSQL = outbox) + việc nặng đẩy sang Redis Streams (consumer group) + lịch định kỳ có khoá ShedLock trên Redis** | Ghi sự kiện cùng transaction nghiệp vụ, không mất việc; Redis Streams có ack, đọc lại tin chưa xử lý | Tự làm retry/dead-letter cho Streams | Thấp |
| Chỉ dùng `@Async` trong bộ nhớ | Đơn giản nhất | Mất việc khi khởi động lại | Thấp |
| Thêm RabbitMQ | Retry/DLQ sẵn | Thêm hạ tầng, trái ADR-0001 | Trung bình |

## Decision
Giao tiếp giữa module bằng **sự kiện miền Spring Modulith** với event publication registry JDBC (outbox trong PostgreSQL, tự phát lại
sự kiện chưa hoàn tất khi khởi động). Việc nặng/chậm (gửi email, nhập file, tính kỳ lương) được listener ghi thành job vào **Redis
Streams** (`jobs:<loại>`, consumer group `hrm`), worker xử lý idempotent theo `job_id`, thử lại tối đa 5 lần với giãn cách tăng dần, quá
thì chuyển stream `jobs:dead` và báo quản trị. Việc định kỳ dùng `@Scheduled` + **ShedLock** (khoá trên Redis) để chỉ một instance chạy.

## Consequences
- Tích cực: không mất việc, không chạy trùng; vẫn một ứng dụng.
- Tiêu cực: phải theo dõi độ dài stream và `jobs:dead` (DevOps đưa vào giám sát); Redis bật AOF `everysec`.

## Enforcement
Test tích hợp: dừng ứng dụng giữa chừng → sự kiện chưa hoàn tất được phát lại; job lỗi 5 lần vào `jobs:dead`; hai instance → job định kỳ chạy một lần.
