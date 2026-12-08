---
id: ADR-0011
title: Cache tập trung trong shared, bật/tắt và TTL bằng cấu hình
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0011: Cache tập trung trong shared, bật/tắt và TTL bằng cấu hình

## Context
Cần cache các dữ liệu đọc nhiều, ít đổi: cây tổ chức, quyền theo vai trò, cài đặt công ty, danh mục (loại đơn, ca, ngày lễ), vùng
IP/GPS chấm công (SOLUTION Q2, §7b). Người dùng (2026-12-08) yêu cầu dùng chung một lớp Redis: bật/tắt cache khi cần, sửa tập trung
một chỗ, không rải lệnh Redis khắp code. Hệ thống nhiều công ty (ADR-0003) nên key cache phải có công ty, để công ty này không đọc
được cache của công ty khác.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Spring Cache (`@Cacheable`/`@CacheEvict`) + cấu hình tập trung trong `shared/cache` (tên cache, TTL, cờ bật/tắt) + key có công ty** | Một file cấu hình; tắt toàn bộ hoặc từng cache không sửa code; chuẩn Spring | Phải nhớ `@CacheEvict` khi ghi | Thấp |
| Mỗi service tự dùng `RedisTemplate` | Linh hoạt | Rải rác, khó tắt, dễ quên công ty trong key | Thấp nhưng rủi ro |
| Cache 2 tầng (Caffeine trong bộ nhớ + Redis) | Nhanh hơn | Phức tạp hơn mức cần cho ≤ 5.000 nhân sự | Trung bình |

## Decision
Trong module `shared`:
```
shared/cache/
  CacheNames.java              # hằng số tên cache — nơi DUY NHẤT khai báo cache mới
  CacheProperties.java         # @ConfigurationProperties("app.cache")
  CacheConfig.java             # enabled=false → NoOpCacheManager; còn lại RedisCacheManager, TTL + bật/tắt từng cache, JSON serializer
  TenantCacheKeyGenerator.java # key = <company_id>:<tham số>; mặc định cho mọi @Cacheable
  CacheService.java            # get/put/evict/evictCompany cho chỗ cần gọi tay; tuân theo cùng cờ bật/tắt
shared/redis/
  RedisKeys.java               # mọi tiền tố key: hrm:cache:, hrm:session:, jobs:, lock:
```
Cấu hình (application.yml, ghi đè bằng biến môi trường, tên biến thêm vào `.env.example`):
```yaml
app:
  cache:
    enabled: ${APP_CACHE_ENABLED:true}   # tắt toàn bộ cache
    default-ttl: 10m
    specs:
      org-unit-tree:     { ttl: 30m }
      role-permissions:  { ttl: 15m }
      company-settings:  { ttl: 30m }
      leave-types:       { ttl: 1h, enabled: true }
```
Luật: module chỉ dùng `@Cacheable(cacheNames = CacheNames.X)` / `@CacheEvict` hoặc `CacheService`; chỉ cache DTO, không cache entity;
không cache dữ liệu nhạy cảm (lương, CCCD, tài khoản ngân hàng, BR-20); service ghi dữ liệu phải evict cache liên quan trong cùng
method. Hàng đợi Redis Streams cũng đi qua lớp dùng chung (`JobPublisher`, ADR-0005), không gọi Redis trực tiếp.

## Consequences
- Tích cực: tắt cache để gỡ lỗi chỉ bằng `APP_CACHE_ENABLED=false`; đổi TTL không build lại; key luôn có công ty.
- Tiêu cực: quên evict thì dữ liệu cũ tồn tại tới hết TTL. Giảm bằng TTL ngắn và test evict.
- Việc tiếp theo: task walking skeleton dựng `shared/cache`, `shared/redis` và test.

## Enforcement
- ArchUnit: chỉ `vn.hrmpig.shared.cache..`, `vn.hrmpig.shared.redis..` (và cấu hình Spring Session) được phụ thuộc
  `org.springframework.data.redis..`.
- Test: `enabled=false` → `NoOpCacheManager`; cache tắt riêng thì không ghi Redis; công ty A không đọc được cache của công ty B.
