---
id: ADR-0001
title: Chọn stack Spring Boot + PostgreSQL + Redis (cache + queue) + React
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-001
---
# ADR-0001: Chọn stack Spring Boot + PostgreSQL + Redis (cache + queue) + React

## Context
HRM-PIG là hệ thống nhân sự cho tập đoàn 500–5.000 nhân sự, chạy được cả on-prem lẫn cloud/VPS bằng Docker, bản đầu trong 3 tháng
(`.agent/context/PROJECT.md`). Người dùng đã chọn công nghệ ngay từ yêu cầu ban đầu (TASK-001 §1, 2026-12-08): backend Java Spring,
PostgreSQL, Redis cho cache và cho hàng đợi khi cần, frontend ReactJS. ADR này ghi lại lựa chọn đó để các quyết định sau (kit-sa) dựa vào.
Cần hàng đợi cho: gửi email/thông báo, nhập file Excel và file máy chấm công, chạy kỳ lương — các việc không nên chạy trong request.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| Redis làm cả cache và hàng đợi (Redis Streams + consumer group) | Một hạ tầng ít hơn để vận hành on-prem; đủ cho tải 500–5.000 nhân sự; có xác nhận (ack) và đọc lại tin chưa xử lý | Không có sẵn dead-letter, retry trễ, định tuyến như broker chuyên dụng — phải tự viết; độ bền phụ thuộc cấu hình AOF | Thấp |
| Thêm RabbitMQ làm hàng đợi | Retry, dead-letter, định tuyến có sẵn | Thêm một dịch vụ phải vận hành và sao lưu ở mỗi nơi cài on-prem | Trung bình |
| Bảng hàng đợi trong PostgreSQL (outbox + `SKIP LOCKED`) | Giao dịch cùng dữ liệu nghiệp vụ, không mất việc | Tăng tải DB; trái với lựa chọn Redis của người dùng | Thấp |

## Decision
Backend Java 21 + Spring Boot (Maven), PostgreSQL 16 làm kho dữ liệu chính, Redis 7 làm cache và hàng đợi (Redis Streams),
frontend React (TypeScript). Hàng đợi chuyên dụng (RabbitMQ/Kafka) chỉ thêm khi Redis Streams không đáp ứng — qua ADR mới.

## Consequences
- Tích cực: một bộ hạ tầng gọn (Postgres + Redis) dễ cài on-prem; đội Java/React phổ biến.
- Tiêu cực: phải tự làm retry/dead-letter trên Redis Streams; Redis cần bật AOF để không mất việc khi khởi động lại.
- Việc tiếp theo: kit-sa quyết kiểu kiến trúc, mô hình tách dữ liệu theo công ty và cách ghi việc vào hàng đợi cùng giao dịch DB
  (ví dụ outbox) — ghi ADR riêng.

## Enforcement
`.agent/kit.lock` (stack, services) và `compose.yaml`; thêm broker khác phải qua ADR mới — review only.
