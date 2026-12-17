---
id: ADR-0024
title: Thông báo realtime qua Server-Sent Events (SSE) và Redis Pub/Sub
status: accepted
decided_by: Tùng Nguyễn
decided: 2026-12-17
date: 2026-12-17
task: TASK-088
---
# ADR-0024: Thông báo realtime qua Server-Sent Events (SSE) và Redis Pub/Sub

## Context
Chuông thông báo trên header (`NotificationBell`) hiện gọi `GET /api/v1/companies/{companyId}/notifications/unread-count` định kỳ mỗi 60 giây (`useNotificationApi.ts`). Cách polling 60 giây có 3 nhược điểm:
1. Người dùng chờ tới 60 giây mới thấy đơn cần duyệt, kết quả duyệt, nhắc lịch hay thông báo nội bộ mới (US-16, US-17, BR-19).
2. Mọi tab mở đều gửi request mỗi phút, làm tăng lưu lượng HTTP/DB nền không cần thiết và liên tục gia hạn `lastAccessedTime` của Spring Session trong Redis.
3. Chưa có cơ chế đồng bộ tức thì giữa nhiều tab khi người dùng đánh dấu đã đọc ở một tab.

Hệ thống dùng Spring Boot 4.2 + Java 21 virtual threads (`spring.threads.virtual.enabled=true`), Spring Session Redis indexed (ADR-0004), Redis 7 sẵn có (ADR-0001, ADR-0005, ADR-0011), và chạy sau Nginx (dev) / Traefik v3 HTTPS HTTP/2 (staging/prod, `writeTimeout=360s`). Theo `ArchitectureTest.redisOnlyInShared` (ADR-0011), mọi truy cập `org.springframework.data.redis..` chỉ được nằm trong `shared/cache`, `shared/redis` và cấu hình session.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Server-Sent Events (`SseEmitter`) + Redis Pub/Sub qua `shared/redis` + fallback polling 60s** | Một chiều máy chủ → trình duyệt đúng nhu cầu; chạy trên HTTP/1.1 & HTTP/2 tiêu chuẩn qua `EventSource` kèm cookie `SESSION` (không cần token trong JS, không cần CSRF cho GET); không thêm dependency Maven/npm; Redis Pub/Sub sẵn sàng đa instance, không tốn dung lượng lưu trữ Redis; tự động quay lại polling 60s khi gián đoạn | Giới hạn 6 kết nối/origin trên HTTP/1.1 (chỉ ảnh hưởng dev local; staging/prod dùng HTTP/2); cần tắt buffering Nginx và xoay vòng kết nối trước `writeTimeout=360s` của Traefik | Thấp |
| WebSocket / STOMP | Hai chiều, không giới hạn HTTP/1.1 | Dư thừa cho đẩy thông báo một chiều; cần thư viện STOMP client & cấu hình upgrade proxy/CSRF/session phức tạp hơn | Trung bình–cao |
| Giữ HTTP polling ngắn hơn (5–10s) | Đơn giản | Tốn tải DB/backend liên tục và vẫn làm vô hiệu hạn phiên 30 phút (ADR-0004) | Thấp nhưng kém hiệu quả |

## Decision
Dùng **Server-Sent Events (`SseEmitter`)** tại `GET /api/v1/companies/{companyId}/notifications/stream` kết hợp **Redis Pub/Sub** qua kênh `hrm:pubsub:notifications` (cài đặt tập trung trong `vn.hrmpig.shared.redis`, tuân thủ ADR-0011).

- **Không đưa PII vào Redis Pub/Sub:** Thông điệp trên kênh `hrm:pubsub:notifications` chỉ chứa định danh kỹ thuật (`companyId`, tập `recipientAccountIds`, `reason`, `notificationId` tuỳ chọn) — không chứa tiêu đề, nội dung hay họ tên nhân sự.
- **Sau commit DB:** Đăng ký callback `TransactionSynchronization.afterCommit()` qua `TransactionSynchronizationManager.registerSynchronization` (không dùng `@TransactionalEventListener` vì Spring Modulith tự động ghi mọi `@TransactionalEventListener` vào bảng outbox `event_publication` của ADR-0005 và mở giao dịch `REQUIRES_NEW` lồng nhau trong `afterCompletion`; đẩy realtime là best-effort, trình duyệt tự đồng bộ lại qua REST khi kết nối lại).
- **Bảo mật & thu hồi phiên tức thì:** Cho phép `DispatcherType.ASYNC` trong `SecurityConfig`; lắng nghe `SessionDestroyedEvent` (Spring Session Redis keyspace notifications) để đóng ngay `SseEmitter` theo `sessionId`; `AccountService.lock(id)` gọi `sessions.endAll(id)` theo đúng ADR-0004.
- **Ổn định qua proxy & tài nguyên:** Heartbeat mỗi `25s`, xoay vòng emitter sạch sau `4m` (nhỏ hơn `300s` Nginx và `360s` Traefik `writeTimeout`), giới hạn tối đa `5` kết nối/tài khoản (FIFO đóng kết nối cũ nhất) và trần toàn cục `2000`, tắt buffering (`X-Accel-Buffering: no` + cấu hình `frontend/nginx.conf`), đóng toàn bộ emitter khi `@PreDestroy` / shutdown.
- **Khôi phục & fallback ở frontend:** Tắt polling 60s khi SSE đang kết nối; tự động quay về polling 60s + backoff nối lại + thăm dò `unread-count` (để phát hiện `401` → `/login`) khi mất kết nối; đồng bộ lại ngay khi nhận sự kiện `connected`; giãn ngẫu nhiên 0–500ms khi nhận sự kiện thông báo hàng loạt (`ANNOUNCEMENT`) để tránh dội truy vấn đồng thời.

## Consequences
- **Tích cực:** Thông báo đơn từ, lịch, công văn, thông báo nội bộ và trạng thái đã đọc giữa nhiều tab cập nhật gần như tức thì (< 2s); giảm 4× lưu lượng HTTP nền khi chờ rỗi (1 lần xoay vòng `PT4M` thay vì 4 lần polling `60s`); sẵn sàng mở rộng nhiều instance mà không thêm hạ tầng hay dependency mới.
- **Tiêu cực:** Mỗi tab mở ở môi trường dev HTTP/1.1 giữ 1 kết nối trong giới hạn 6 kết nối/origin của trình duyệt (đã giảm thiểu bằng trần 5 kết nối/tài khoản trên server; staging/prod chạy HTTP/2 nên không bị giới hạn). Do emitter xoay vòng mỗi `4m` để nằm dưới `writeTimeout=360s` của Traefik, lần nối lại định kỳ vẫn gửi cookie `SESSION` và làm mới `lastAccessedTime` — việc tự động hết hạn phiên sau 30 phút không tương tác khi tab vẫn mở thuộc bài toán chính sách phiên riêng (không xử lý ở tầng SSE).
- **Tài liệu cập nhật cùng PR:** `docs/api/openapi.yaml`, `docs/modules/notification.md`, `docs/modules/shared.md`.

## Enforcement
- `ArchitectureTest.redisOnlyInShared`: đảm bảo `vn.hrmpig.notification..` không phụ thuộc trực tiếp `org.springframework.data.redis..`.
- `ModularityTest`: đảm bảo không phá vỡ ranh giới module DAG trong `.agent/rules/project/modules.md`.
- `NotificationSseRegistryTest`, `NotificationSseIntegrationTest` (Postgres + Redis Testcontainers thật), `GlobalExceptionHandlerTest`, và `notification.test.tsx` (Vitest) kiểm chứng đầy đủ luồng đẩy, cách ly công ty (404), thu hồi phiên/khoá tài khoản, xoay vòng/giới hạn kết nối, và fallback polling.

> 2026-12-17 accepted by Tùng Nguyễn: Approved in master plan
