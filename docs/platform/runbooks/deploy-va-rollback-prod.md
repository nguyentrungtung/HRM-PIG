---
title: Vận hành triển khai và rollback môi trường production
status: active
owner: kit-devops (TASK-044)
updated: 2026-12-16
---
# Runbook: Triển khai và rollback production (`hrm-pig`)

| | |
|---|---|
| Trigger / alert | Triển khai bản phát hành `v*`, rollback thủ công qua `workflow_dispatch`, hoặc cảnh báo lỗi healthcheck/HTTPS sau deploy |
| Severity | SEV1 (sập toàn hệ thống) / SEV2 (lỗi phát hành mới đã tự giữ bản cũ) |
| Impact on users | Deploy bình thường: gián đoạn ~2–3 giây khi đổi container. Rollback từ lỗi healthcheck: 0 gián đoạn (container cũ vẫn chạy). |
| Dashboards / logs | `docker compose -p hrm-pig-prod ps`, `docker compose -p hrm-pig-prod logs --tail=200`, Traefik JSON access log |
| Escalation | DevOps / IT nội bộ → Tech Lead / Người duyệt Environment `production` |

## 1. Luồng triển khai & quyết định rollback

```mermaid
flowchart TD
  A["Push tag vX.Y.Z hoặc workflow_dispatch"] --> B["Build & Trivy scan HIGH/CRITICAL"]
  B -->|Đạt| C["Chờ người duyệt trên GitHub Environment production"]
  B -->|Lỗi| X["Dừng pipeline, không chạm VPS"]
  C --> D["SSH đồng bộ compose & chạy deploy/deploy.sh prod"]
  D --> E["Scale backend=2 (--no-recreate), chờ readiness 120s"]
  E -->|Healthy| F["Chuyển Traefik, dừng backend cũ, roll frontend"]
  E -->|Unhealthy / Timeout| G["Xoá container mới lỗi, giữ container cũ chạy"]
  G --> H["Thoát mã lỗi != 0, người vận hành kiểm tra log"]
  F --> I["Smoke test HTTPS /api/v1/health & header bảo mật"]
  I -->|Đạt| J["Hoàn tất phát hành"]
  I -->|Lỗi sau swap| K["Chạy rollback IMAGE_TAG=tag_truoc"]
```

## 2. Prerequisites and access
<!-- Names of roles, tools and secrets only — never secret values. -->
| Need | Detail |
|---|---|
| Access / role (and who grants it) | Người duyệt Environment `production` trên GitHub; quyền SSH bằng khoá vào VPS (`DEPLOY_USER`) |
| Where to run (host, directory, branch or tag) | VPS prod tại Việt Nam (`/opt/hrm-pig` hoặc `vars.DEPLOY_PATH`); tag git `vX.Y.Z` hoặc GitHub Actions `cd.yml` |
| Tools and config names | Docker Engine + Compose plugin, `curl`, `openssl`; các tệp `compose.yaml`, `compose/compose.prod.yaml`, `compose/.env.prod`, `deploy/traefik/dynamic.yml`, `deploy/deploy.sh` |
| Restore point or backup (needed when a step changes state) | Snapshot ổ đĩa hằng ngày của nhà cung cấp VPS (`R-06`); bản sao offline của `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY` |

## 3. Thiết lập VPS lần đầu & checklist Go-live bắt buộc

Thực hiện đủ từng mục trước khi mở cho người dùng thật:

1. **Chọn hạ tầng & rà soát pháp lý (`R-02`, `R-03`, `R-04`):**
   - Thuê VPS đặt tại Việt Nam (tối thiểu **4 vCPU / 8 GB RAM / 100 GB SSD** theo `docs/platform/sizing.md`) để dữ liệu cá nhân ở trong lãnh thổ VN theo Luật 91/2025/QH15 (`R-04`).
   - Rà soát và hoàn tất xác nhận pháp lý cho `R-02` (cơ sở xử lý dữ liệu ngoài hợp đồng lao động) và `R-03` (chính sách lưu trữ & bút danh hoá).
2. **Bật snapshot & diễn tập khôi phục (`R-06`, `SEC-17`):**
   - Bật **snapshot ổ đĩa tự động hằng ngày** trên trang quản trị nhà cung cấp VPS.
   - Chạy ít nhất 1 lần **diễn tập khôi phục từ snapshot** sang máy tạm trước ngày go-live để xác nhận DB PostgreSQL, Redis AOF và Garage dữ liệu hoạt động bình thường.
3. **Bảo mật hệ điều hành & mạng (`PLATFORM.md §2`):**
   - Cài Ubuntu LTS, Docker Engine, Docker Compose plugin.
   - Bật tường lửa (`ufw`): chỉ mở cổng `22/tcp` (khuyến nghị giới hạn IP văn phòng/VPN hoặc cấu hình `fail2ban`), `80/tcp`, `443/tcp`.
   - Cấu hình SSH chỉ dùng khoá (`PasswordAuthentication no`, `PermitRootLogin no`).
   - Trỏ bản ghi DNS `A` của tên miền `APP_DOMAIN` (ví dụ `hrm.company.vn`) về IP công cộng của VPS.
4. **Tạo `compose/.env.prod` (`chmod 600`) và bộ khoá mã hoá:**
   - Đồng bộ `compose.yaml`, `compose/compose.prod.yaml`, `deploy/`, `compose/.env.prod.example` lên `/opt/hrm-pig`.
   - Sao chép `compose/.env.prod.example` → `/opt/hrm-pig/compose/.env.prod` và đặt `chmod 600 compose/.env.prod`.
   - Sinh mật khẩu dịch vụ dạng alphanumeric (`openssl rand -hex 24`) cho `POSTGRES_PASSWORD`, `APP_DB_PASSWORD`, `REDIS_PASSWORD` (tránh ký tự đặc biệt làm hỏng chuỗi URL `REDIS_URL`), `GARAGE_ADMIN_TOKEN`, và `openssl rand -hex 32` cho `GARAGE_RPC_SECRET`.
   - Sinh 3 khoá mã hoá độc lập (`openssl rand -base64 32`) cho `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY`, rồi **sao lưu bản sao offline** (password manager / két công ty) ngay lập tức — mất khoá sẽ không giải mã được CCCD/lương/bảng tái định danh.
   - Xác nhận cấu hình bắt buộc trên prod:
     - `APP_ENV=prod`
     - `APP_SEED_DEMO=false` (tuyệt đối không bật `DevSeed` / dữ liệu mẫu trên prod)
     - `APP_COOKIE_SECURE=true`
     - `CLAMAV_ENABLED=true`
     - `DOC_MAX_FILE_SIZE=200MB`
     - `GARAGE_CAPACITY=100G`
     - `TRUSTED_PROXY_IPS=` (để trống nếu VPS nhận kết nối trực tiếp từ Internet để Traefik không tin `X-Forwarded-For` giả; chỉ điền dải CIDR nếu đứng sau Cloudflare/LB tin cậy)
     - `S3_PUBLIC_ENDPOINT=` (giữ rỗng mặc định — xem mục 7 nếu cần mở subdomain `files.<domain>`)
5. **Cấu hình tài khoản quản trị & Gmail SMTP:**
   - Đặt `ADMIN_EMAIL` và `ADMIN_INITIAL_PASSWORD` (10–128 ký tự) để lần khởi động đầu tạo tài khoản `SYSTEM_ADMIN` đầu tiên.
   - Cấu hình Gmail SMTP (`SMTP_HOST=smtp.gmail.com`, `SMTP_PORT=587`, `SMTP_AUTH=true`, `SMTP_STARTTLS=true`, `SMTP_USERNAME`, `SMTP_PASSWORD` = Google App Password, `SMTP_FROM`, `APP_PUBLIC_URL=https://<APP_DOMAIN>`).
   - Ngay sau lần deploy đầu tiên thành công: đăng nhập tài khoản `SYSTEM_ADMIN`, **đổi mật khẩu ngay lập tức**, xoá hoặc giữ trống `ADMIN_INITIAL_PASSWORD` trong `compose/.env.prod`, và tạo một tài khoản nhân viên thử để xác nhận email kích hoạt gửi qua Gmail SMTP thành công.
6. **Khởi tạo Garage S3 (`100G`) lần đầu:**
   - Sau khi `garage` lên trạng thái `healthy`:
     ```bash
     cd /opt/hrm-pig
     GARAGE_CONTAINER=hrm-pig-prod-garage-1 GARAGE_CAPACITY=100G bash deploy/garage/init-garage.sh
     ```
   - Chép `Key ID` và `Secret key` in ra từ lệnh trên vào `S3_ACCESS_KEY` và `S3_SECRET_KEY` trong `compose/.env.prod`, rồi khởi động lại `backend`.
7. **Cấu hình GitHub Repository & Environment:**
   - Trên Environment `production` (và `staging` nếu bật `STAGING_ENABLED=true`):
     - Bật **Required reviewers** cho `production`.
     - Secrets: `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_PORT`, `DEPLOY_SSH_KEY`, `DEPLOY_KNOWN_HOSTS` (khuyến nghị), `GHCR_READ_TOKEN` (nếu repo private).
     - Variables: `APP_DOMAIN`, `DEPLOY_PATH` (mặc định `/opt/hrm-pig`).
   - Repository variable `STAGING_ENABLED`: chỉ đặt `true` khi đã thuê VPS staging.

## 4. Stop and roll back when
<!-- Fill in BEFORE starting, not during the problem. -->
| Signal | How to check (command, query, dashboard) | Threshold | Who decides |
|---|---|---|---|
| Container mới lỗi healthcheck khi deploy | Output của `deploy/deploy.sh` thoát mã != 0 | > 120s chưa `healthy` hoặc `unhealthy` | Tự động (`deploy.sh` tự dọn bản mới, giữ bản cũ) |
| HTTPS `/api/v1/health` lỗi 5xx/502/504 | `curl -fsS https://<APP_DOMAIN>/api/v1/health` | Bất kỳ lỗi != 200 trong 3 lần thử | DevOps / Người duyệt release |
| Lỗi migration Flyway hoặc lỗi nghiệp vụ nghiêm trọng sau swap | `docker compose -p hrm-pig-prod logs --tail=200 backend` | Xuất hiện lỗi Flyway / crash loop / 500 hàng loạt | Tech Lead + DevOps |
| RAM hoặc đĩa VPS gần chạm ngưỡng | `free -h`, `df -h`, `docker stats --no-stream` | Đĩa > 85% hoặc OOMKill | DevOps |

## 5. Quy trình phát hành bình thường (Tag `v*`)
1. Đảm bảo CI trên `master`/`main` xanh hoàn toàn.
2. Tạo và đẩy tag semver: `git tag vX.Y.Z && git push origin vX.Y.Z`.
3. Chờ job `build` trên GitHub Actions hoàn tất build, quét Trivy (`HIGH,CRITICAL` = 0) và đẩy image `ghcr.io/<owner>/hrm-pig-backend:vX.Y.Z`, `hrm-pig-frontend:vX.Y.Z`.
4. Người duyệt mở GitHub Actions run, kiểm tra tag và bấm **Approve and deploy** trên Environment `production`.
5. Kiểm tra bước `Smoke test production HTTPS` xanh và xác nhận mở được `https://<APP_DOMAIN>/` bằng trình duyệt.

## 6. Diagnose
1. Kiểm tra trạng thái các container trên VPS:
   ```bash
   cd /opt/hrm-pig
   docker compose -p hrm-pig-prod -f compose.yaml -f compose/compose.prod.yaml --env-file compose/.env.prod ps
   ```
2. Xem log dịch vụ nghi ngờ (`traefik`, `backend`, `postgres`, `redis`, `garage`, `clamav`):
   ```bash
   docker compose -p hrm-pig-prod -f compose.yaml -f compose/compose.prod.yaml --env-file compose/.env.prod logs --tail=200 backend traefik
   ```
3. Kiểm tra bảo mật cổng (chỉ `traefik` được mở `80`/`443`):
   ```bash
   ss -tulpn | grep -E ':(80|443|5432|6379|3900|8080)\b'
   ```

## 7. Mitigate & Tuỳ chọn mở `S3_PUBLIC_ENDPOINT`
1. Nếu `deploy/deploy.sh` dừng vì container mới lỗi healthcheck: container cũ **vẫn đang chạy** phục vụ bình thường; kiểm tra log container lỗi đã in ở stderr, không cần thao tác gấp lên bản cũ.
2. Nếu bản mới đã swap xong nhưng phát sinh sự cố ở tầng ứng dụng: thực hiện ngay mục **Rollback** bên dưới.
3. **Tuỳ chọn bật subdomain tải file riêng (`files.<APP_DOMAIN>`):**
   - Mặc định `S3_PUBLIC_ENDPOINT` để trống để backend stream tài liệu qua `/api/v1/documents/{id}/content` (không lộ Garage ra ngoài, tránh sai chữ ký SigV4 khi cắt tiền tố đường dẫn).
   - Chỉ khi cần giảm tải cho backend: trỏ DNS `files.<APP_DOMAIN>` về VPS, mở một router HTTPS Traefik trỏ về `garage:3900` trên mạng nội bộ, đặt `S3_PUBLIC_ENDPOINT=https://files.<APP_DOMAIN>`, và bổ sung `https://files.<APP_DOMAIN>` vào `frame-src` / `img-src` trong `deploy/traefik/dynamic.yml`.

## 8. Recover / verify
1. Xác nhận `https://<APP_DOMAIN>/api/v1/health` trả `200`, `http://<APP_DOMAIN>/` chuyển hướng `301` sang `https://`, và `/actuator/health` trả `404`.
2. Đăng nhập kiểm tra mở xem trước PDF trong `PreviewModal` hoạt động bình thường (route `/content` có `frame-ancestors 'self'`).
3. Kiểm tra kích thước đĩa và nhật ký xoay vòng Docker (`max-size: 50m`, `max-file: 5`).

## 9. Rollback
<!-- Point of no return: the first step after which only restore or forward-fix works. -->
**Point of no return:** Chạy migration Flyway phá vỡ tương thích ngược (`contract` xoá cột/bảng — tránh bằng quy tắc `expand -> migrate -> contract` trong `PLATFORM.md §4`) hoặc ghi đè/xoá dữ liệu volume. Trước bước đó, mọi bản phát hành đều rollback được bằng đổi `IMAGE_TAG`.

1. **Cách 1 — Qua GitHub Actions (`workflow_dispatch`, khuyến nghị):**
   - Mở tab **Actions → cd → Run workflow**.
   - Nhập `image_tag` = tag ổn định trước đó (ví dụ `v0.1.0`), chọn `environment = production`, rồi bấm chạy và phê duyệt Environment `production`.
2. **Cách 2 — Trực tiếp trên VPS qua SSH:**
   ```bash
   cd /opt/hrm-pig
   IMAGE_TAG=v0.1.0 bash deploy/deploy.sh prod
   ```
3. **Cách 3 — Khôi phục toàn máy từ snapshot VPS (khi hỏng đĩa hoặc dữ liệu DB/Garage):**
   - Đưa hệ thống về chế độ bảo trì, khôi phục snapshot ngày gần nhất từ bảng điều khiển nhà cung cấp VPS.
   - Xác minh `compose/.env.prod` vẫn khớp 3 khoá mã hoá offline (`APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY`).
   - Chạy `bash deploy/deploy.sh prod` và thực hiện lại mục **Recover / verify**.

## 10. After the incident
- Ghi lại dòng thời gian sự cố, nguyên nhân gốc và các hành động khắc phục thành task mới (blameless post-mortem).
