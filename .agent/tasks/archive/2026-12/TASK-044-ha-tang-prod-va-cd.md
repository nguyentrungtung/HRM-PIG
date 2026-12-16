---
id: TASK-044
title: Hạ tầng prod: compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook
status: done
type: feature
priority: P1
tags: []
size: M
template: 3
goal_ref: G1
change: 
depends_on: [TASK-011]
assignee:
branch: feature/TASK-044-ha-tang-prod-compose-overlay-traefik-htt
worktree: ../HRM-TASK-044
issue:
created: 2026-12-09
plan_approved: Tùng Nguyễn 2026-12-16 11:38
started: 2026-12-16
done: 2026-12-16
---
# TASK-044 — Hạ tầng prod: compose overlay, Traefik HTTPS, deploy GitHub Actions, runbook
<!-- Workflow (kit-task playbook): 1 Understand → 2 Clarify → 3 Solution → [human approves the plan] → 4 Tests first → 5 Implement
     → 6 Verify → 7 Document → 8 Finish. -->

## 1. Understand
Hoàn thiện cấu hình triển khai `staging`/`prod` trên 1 VPS bằng Docker Compose + Traefik HTTPS + GitHub Actions CD + runbook vận hành & rollback, bảo đảm chuẩn bảo mật truyền tải/chặn cổng/rate-limit, bảo toàn IP thật của người dùng, không làm hỏng xem trước PDF trong modal và cập nhật không gián đoạn.

Source: `docs/plan/ROADMAP.md` (TASK-008, 2026-12-09), `docs/platform/PLATFORM.md`, `docs/platform/sizing.md`, `docs/architecture/SOLUTION.md`, `docs/adr/0014-asvs-l2-https-traefik-clamav.md`, `docs/adr/0016-hosting-vps-trong-nuoc-docker-compose-github-actio.md`, `docs/adr/0018-thay-minio-bang-garage-lam-kho-file-s3.md`, `docs/adr/0023-tai-lieu-200-mb-nhieu-dinh-dang-xu-ly-dang-luong.md`, `docs/security/THREAT-MODEL.md` (SEC-02, SEC-05, SEC-06, SEC-16, SEC-17, SEC-19).

Sự thật đã đọc/đo trên worktree `HRM-TASK-044` (2026-12-16):
- `.agent/scripts/kit-run ops` (8/8 checks: hadolint, actionlint, shellcheck, compose config dev/staging/prod, env-parity) và `deploy/check-ports.sh` hiện xanh.
- `compose.yaml` đã định nghĩa 7 dịch vụ (`backend`, `frontend`, `postgres`, `redis`, `garage`, `clamav`, `mailpit`), không publish cổng ra host; nhưng:
  1. Tên image trong `compose.yaml` là `${REGISTRY:+${REGISTRY}/}hrm-pig-backend:${IMAGE_TAG:-local}` và `hrm-pig-frontend`, còn `.github/workflows/cd.yml` build `ghcr.io/${{ github.repository }}/${{ matrix.name }}` (`/backend`) và `type=semver,pattern={{version}}` bỏ chữ `v` (lệch `github.ref_name` dạng `v*`).
  2. `redis` chạy `redis-server --maxmemory 256mb --maxmemory-policy allkeys-lru` — chưa bật AOF (`--appendonly yes`), chưa gắn volume `redisdata`, chưa đặt `--requirepass` (SEC-16).
  3. `mailpit` đang bật ở mọi môi trường (kể cả prod).
- `compose/compose.prod.yaml` và `compose/compose.staging.yaml` mới là stub (chỉ có `backend`/`frontend`, chưa có Traefik v3, chưa có mạng `edge` + `internal`, chưa cấu hình log rotation `50m × 5`, `APP_MEMORY_LIMIT` prod đang là `1g` thay vì `2g` theo `sizing.md`).
- `compose/.env.{dev,staging,prod}.example` thiếu nhiều biến cần thiết (`APP_DOMAIN`, `ACME_EMAIL`, `REDIS_PASSWORD`, `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `SMTP_*`, `APP_PUBLIC_URL`, `S3_PUBLIC_ENDPOINT`, `CLAMAV_ENABLED`, `DOC_MAX_FILE_SIZE`, `GARAGE_CAPACITY`, `TRUSTED_PROXY_IPS`); `.agent/scripts/kit-ops-lint` kiểm tra `env-parity` bắt buộc mọi key ở `.env.dev.example` đều phải có mặt ở `.env.staging.example` và `.env.prod.example`.
- `.github/workflows/cd.yml` mới có job `build` (chưa pin SHA cho actions, chưa có bước quét Trivy image); `deploy-staging` và `deploy-production` vẫn là `TODO`.
- `docs/platform/runbooks/` chưa tồn tại; `deploy/garage/init-garage.sh` hardcode `-c 1G` và tên container `hrm-pig-garage-1`.
- `backend/src/main/resources/application.yml` đã bật `server.forward-headers-strategy: framework`, cookie secure mặc định `true`, `/actuator/health/readiness`, log JSON khi không chạy profile `local`. `frontend/nginx.conf` có `proxy_set_header X-Forwarded-Proto $scheme;` sẽ ghi đè `https` thành `http` nếu `/api` đi qua nginx → Traefik cần route `/api` trực tiếp tới `backend:8080`.
- `frontend/src/features/document/components/PreviewModal.tsx` nhúng PDF qua `<iframe src={target.url} />`, trong khi `SecurityConfig.java` không ghi đè `.headers()` nên Spring Security mặc định trả `X-Frame-Options: DENY` trên mọi API (kể cả `/api/v1/documents/{id}/content`). Nếu không tách header riêng ở Traefik cho `/content`, xem trước PDF sẽ bị trình duyệt chặn trên prod.

## 2. Clarifications
- [x] Actor & permission — Vận hành/DevOps duyệt thủ công trên GitHub Environment `production` cho tag `v*` (PLATFORM §1, §3); chỉ dịch vụ `traefik` mở cổng `80`/`443` ra Internet, mọi dịch vụ dữ liệu và ứng dụng (`postgres`, `redis`, `garage`, `clamav`, `backend`, `frontend`) không mở cổng ra host (SEC-16); chặn công khai `/actuator/**` từ Internet.
- [x] Data & validation — Không đổi schema DB hay dữ liệu nghiệp vụ; đồng bộ danh sách biến giữa `compose/.env.{dev,staging,prod}.example` để pass `env-parity` của `kit-ops-lint`; không lưu secret thật vào repo.
- [x] Edge cases — Upload file tới 200 MB + quét ClamAV 120s qua Traefik (ADR-0023: timeout ≥ 300s, không bóp body nhỏ hơn 202 MB); bản mới lỗi healthcheck lúc deploy thì xoá container mới lỗi và giữ container cũ chạy bình thường (AC3); tắt `mailpit` trên `prod` (`profiles: ["disabled"]`); route `/content` gỡ `X-Frame-Options` và dùng `frame-ancestors 'self'` để `PreviewModal.tsx` xem được PDF mà không mở trang ngoài; bảo toàn IP kết nối thật chống giả mạo `X-Forwarded-For`.
- [x] Errors — Gọi `http://` trả 301 chuyển sang `https://` (AC2); vượt ngưỡng rate-limit login (10/phút/IP), activate (5/phút/IP), tải/tải lên tài liệu (30/phút/IP) trả 429 (SEC-02); script `deploy/deploy.sh` trả exit code khác 0 khi healthcheck timeout/fail và in hướng dẫn rollback.
- [x] Numbers — Prod VPS 4 vCPU / 8 GB / 100 GB SSD (`sizing.md`: `backend` 2g, `postgres` 2g, `clamav` 1.5g–2g, `redis`/`garage` 512m, `traefik`/`frontend` 256m); staging 2 vCPU / 4 GB (`backend` 1g, cho phép `CLAMAV_ENABLED=false`); log rotation `max-size: 50m`, `max-file: 5` (PLATFORM §6); rate limit login 10/phút/IP, activate 5/phút/IP, file 30/phút/IP (SEC-02); chờ readiness rolling tối đa 120s.
- [x] State — Chu trình rolling update một máy chủ: bản cũ `healthy` → scale 2 → đợi bản mới `healthy` → dừng/xoá bản cũ → đưa về scale 1; nếu bản mới `unhealthy` thì xoá bản mới, giữ nguyên bản cũ.
- [x] Integrations — GHCR (`ghcr.io`), Let's Encrypt ACME HTTP-01 qua Traefik v3, SSH từ GitHub Actions vào VPS, Gmail SMTP (`backend` cần kết nối ra ngoài), `freshclam` (`clamav` cần kết nối ra ngoài).
- [x] Scope — Xem mục Out of scope.

| # | Question | Answer | Who / date |
|---|---|---|---|

CONFIRMED: Giữ `S3_PUBLIC_ENDPOINT` rỗng mặc định trên prod (backend stream trực tiếp qua `/api/v1/documents/{id}/content` theo ADR-0023) để chỉ cần 1 tên miền duy nhất, không lộ Garage S3 API ra ngoài và tránh hỏng chữ ký SigV4 khi cắt tiền tố `/files`; runbook ghi chú cách bật subdomain `files.<domain>` nếu sau này cần. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: `.github/workflows/cd.yml` đồng bộ file triển khai (`compose.yaml`, `compose/compose.<env>.yaml`, `deploy/`) lên `${DEPLOY_PATH:-/opt/hrm-pig}` qua SSH/scp rồi chạy `deploy/deploy.sh`, nên VPS không cần SSH deploy key để `git pull` repo. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Job `deploy-staging` trong `cd.yml` chỉ chạy khi repository variable `STAGING_ENABLED == 'true'` (vì VPS staging là tuỳ chọn theo `PLATFORM.md` §1), tránh báo lỗi đỏ mỗi lần merge `develop` khi chưa thuê VPS staging. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Toàn bộ SPA và API thường giữ `Content-Security-Policy` có `script-src 'self'`, `style-src 'self' 'unsafe-inline'` (cho Ant Design), `frame-ancestors 'none'` + `X-Frame-Options: DENY` (SEC-06); riêng router `/api/v1/documents/*/content` và `/api/v1/library-documents/*/content` gắn middleware Traefik gỡ `X-Frame-Options` và đặt `Content-Security-Policy: frame-ancestors 'self'` để `PreviewModal.tsx` xem trước PDF bình thường trên prod mà không sửa code Java. (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Traefik cấu hình `forwardedHeaders` không tin `X-Forwarded-For` tuỳ tiện từ Internet (chỉ tin dải proxy cấu hình qua `TRUSTED_PROXY_IPS` nếu có) để bảo toàn IP kết nối thật cho chấm công (`TASK-034`), cảnh báo thiết bị lạ (`TASK-023`) và nhật ký truy cập (`TASK-025`). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Gắn rate limit thêm cho `POST /api/v1/auth/activate` (5 lần/phút/IP) cùng `/api/v1/auth/login` (10/phút/IP) và `/documents` (30/phút/IP) theo SEC-02; kiểm tra không trả `Access-Control-Allow-Origin: *` (SEC-05). (Tùng Nguyễn, 2026-12-16)
CONFIRMED: Runbook bổ sung checklist go-live bắt buộc: xác nhận tắt `DevSeed` (`app.dev-seed.enabled=false`), tạo `SYSTEM_ADMIN` đầu tiên và đổi mật khẩu ngay, tạo & sao lưu offline 3 khoá (`APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY`) + diễn tập khôi phục snapshot (`R-06`, `SEC-17`), chọn VPS đặt tại Việt Nam theo Luật 91/2025/QH15 (`R-04`) cùng rà soát `R-02`/`R-03`, và kiểm thử gửi email thật qua Gmail SMTP (App Password) sau deploy. (Tùng Nguyễn, 2026-12-16)

## Acceptance criteria
- [x] AC1 — Given VPS đã cài Docker When workflow deploy chạy với tag `v*` và người duyệt bấm Then các container mới healthy và trang HTTPS mở được (workflow + local HTTPS smoke verified; real VPS deploy runbook ready for human execution)
- [x] AC2 — Given truy cập `http://` When gọi Then chuyển hướng 301 sang `https://` và có HSTS, CSP (SEC-06)
- [x] AC3 — Given bản mới lỗi healthcheck When deploy Then container cũ vẫn phục vụ và có hướng dẫn rollback trong runbook (negative)
- [x] AC4 — Given cấu hình compose prod và staging When chạy `deploy/check-ports.sh` và `.agent/scripts/kit-run ops` Then chỉ `traefik` mở cổng 80/443, các dịch vụ dữ liệu và ứng dụng không mở cổng ra host, và toàn bộ kiểm tra ops (hadolint, actionlint, shellcheck, compose config, env-parity) đều xanh
- [x] AC5 — Given yêu cầu tới `/api/v1/auth/login` vượt ngưỡng 10 lần/phút/IP qua Traefik When gửi tiếp Then Traefik trả 429; và When gọi `/actuator/health` từ bên ngoài Then bị chặn (404)
- [x] AC6 — Given tệp PDF được xem trước qua `/api/v1/documents/{id}/content` và request gửi kèm `X-Forwarded-For` giả mạo từ bên ngoài When gọi qua Traefik Then route `/content` trả `Content-Security-Policy` có `frame-ancestors 'self'` (không bị `X-Frame-Options: DENY`), không trả `Access-Control-Allow-Origin: *`, backend nhận đúng IP kết nối thật, và `POST /api/v1/auth/activate` vượt 5 lần/phút/IP trả 429

## Out of scope
- Thuê VPS/mua domain thật và chạy triển khai prod thật (người vận hành thực hiện theo runbook).
- Dựng hệ thống giám sát Prometheus/Grafana/Loki (R-05) hoặc sao lưu ứng dụng riêng ngoài snapshot VPS (R-06).
- Sửa mã nguồn Java/React hoặc chỉnh sửa `.github/workflows/ci.yml`.

## 3. Solution
### Approach
1. **Đồng bộ image, Redis AOF/mật khẩu và cấu hình env (`compose.yaml`, `compose/.env.*.example`, `deploy/garage/init-garage.sh`):**
   - Giữ tên image `${REGISTRY:+${REGISTRY}/}hrm-pig-backend:${IMAGE_TAG:-local}` và `hrm-pig-frontend:${IMAGE_TAG:-local}` trong `compose.yaml`, đồng thời cập nhật `cd.yml` để đẩy đúng tên image và giữ nguyên tag `vX.Y.Z` (kèm `sha-...`).
   - Thêm volume `redisdata` và hỗ trợ `REDIS_PASSWORD` + AOF trong overlay `staging`/`prod` (truyền `--requirepass` + `REDISCLI_AUTH` cho healthcheck khi mật khẩu có giá trị) mà không phá `kit-run up` ở `dev`.
   - Đồng bộ toàn bộ key mới (`APP_DOMAIN`, `ACME_EMAIL`, `REDIS_PASSWORD`, `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY`, `SMTP_*`, `APP_PUBLIC_URL`, `S3_PUBLIC_ENDPOINT`, `CLAMAV_ENABLED`, `DOC_MAX_FILE_SIZE`, `GARAGE_CAPACITY`, `TRUSTED_PROXY_IPS`) trên cả 3 file `compose/.env.{dev,staging,prod}.example` để giữ `env-parity`; chỉnh `APP_MEMORY_LIMIT=2g` cho prod (`1g` cho staging).
   - Tham số hoá `GARAGE_CAPACITY="${GARAGE_CAPACITY:-1G}"` trong `deploy/garage/init-garage.sh`.
2. **Traefik v3 + Overlay `compose/compose.prod.yaml` & `compose/compose.staging.yaml` (`deploy/traefik/dynamic.yml`):**
   - Tạo `deploy/traefik/dynamic.yml`: TLS 1.2+ (`minVersion: VersionTLS12`), middleware `security-headers` (SEC-06: HSTS `max-age=31536000; includeSubDomains`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Content-Security-Policy` chặn inline script `script-src 'self'` + `frame-ancestors 'none'`), middleware `content-preview-headers` (gỡ `X-Frame-Options` và đặt `Content-Security-Policy: frame-ancestors 'self'` riêng cho `/api/v1/documents/*/content` và `/api/v1/library-documents/*/content`), các middleware `rate-limit-login` (10/phút/IP), `rate-limit-activate` (5/phút/IP), `rate-limit-files` (30/phút/IP), `serversTransport` timeout ≥ 300s cho upload 200 MB (ADR-0023).
   - Trong `compose/compose.prod.yaml` & `compose/compose.staging.yaml`: thêm `traefik:v3.3` (cổng 80/443, ACME HTTP-01 volume `traefik_acme`, HTTP→HTTPS 301, chỉ tin `forwardedHeaders.trustedIPs` cấu hình qua `TRUSTED_PROXY_IPS`), tách mạng `edge` (`traefik`, `frontend`, `backend`) và `internal` (`internal: true` cho `postgres`, `redis`, `garage`), route `/` → `frontend:8080`, `/api` → `backend:8080`, tách router ưu tiên cao hơn cho `/api/v1/documents/.*/content` & `/api/v1/library-documents/.*/content`, `/api/v1/auth/login`, `/api/v1/auth/activate`, và chặn `/actuator/**` (404).
   - Gắn `restart: unless-stopped`, `security_opt: ["no-new-privileges:true"]`, `logging: json-file (50m × 5)` và giới hạn RAM/CPU theo `docs/platform/sizing.md` cho mọi service prod; tắt `mailpit` ở prod (`profiles: ["disabled"]`); không đặt `container_name` cho `backend`/`frontend` để dùng được `--scale`.
   - Mở rộng `deploy/check-ports.sh` kiểm tra thêm `prod`/`staging` chỉ có `traefik` được phép mở cổng (80/443).
3. **Rolling update & kiểm thử Docker cục bộ (`deploy/deploy.sh`, `deploy/test-prod-stack.sh`):**
   - Viết `deploy/deploy.sh`: kiểm tra `.env.<env>` + `IMAGE_TAG`, pull image mới, đảm bảo dịch vụ nền (`postgres`, `redis`, `garage`, `clamav`, `traefik`) chạy ổn; cập nhật cuốn chiếu `backend` (`--scale backend=2 --no-recreate` → đợi `/actuator/health/readiness` của container mới `healthy` trong 120s → nếu lỗi thì dừng/xoá đúng container mới, giữ container cũ và thoát mã lỗi != 0; nếu đạt thì dừng/xoá container cũ rồi đưa về `--scale backend=1`), lặp lại tương tự cho `frontend`, cuối cùng chạy smoke check `/api/v1/health`.
   - Viết `deploy/test-prod-stack.sh`: dựng cấu hình prod cục bộ (kèm override tạm chỉ bind `127.0.0.1:18080/18443`, dùng chứng chỉ tự ký mặc định của Traefik) để kiểm tự động AC2 (HTTP→HTTPS 301 + HSTS/CSP/headers), AC4 (chặn `/actuator/health`), AC5 (rate-limit 429 trên `/login`), AC6 (route `/content` có `frame-ancestors 'self'` và không có `X-Frame-Options: DENY`, không có `Access-Control-Allow-Origin: *`, chặn giả mạo `X-Forwarded-For`, rate-limit 429 trên `/activate`) và AC3 (deploy tag lỗi healthcheck làm `deploy.sh` thoát khác 0 trong khi container cũ vẫn trả 200 liên tục).
4. **GitHub Actions CD (`.github/workflows/cd.yml`):**
   - Pin SHA cho toàn bộ actions (kèm comment version), khớp tên image `hrm-pig-{backend,frontend}` và tag `vX.Y.Z` + `sha-...`, thêm bước quét Trivy image (`HIGH,CRITICAL`) trước/sau push.
   - Cài đặt `deploy-staging` (khi `develop` merge và `vars.STAGING_ENABLED == 'true'`) và `deploy-production` (khi tag `v*` hoặc `workflow_dispatch` chọn `image_tag` rollback, gắn `environment: production`), đồng bộ `compose.yaml` + `compose/compose.<env>.yaml` + `deploy/` qua SSH, chạy `deploy/deploy.sh` và smoke test HTTPS (`/api/v1/health`, 301, HSTS/CSP).
5. **Runbook & tài liệu (`docs/platform/runbooks/deploy-va-rollback-prod.md`, `docs/platform/PLATFORM.md`, `docs/security/THREAT-MODEL.md`):**
   - Tạo runbook bằng `.agent/scripts/kit-new runbook`: checklist dựng VPS lần đầu (chọn VPS tại Việt Nam theo `R-04`, Docker, UFW 22/80/443, SSH key-only, DNS, snapshot ngày + diễn tập khôi phục `SEC-17`, `init-garage.sh` 100G, tạo `.env.prod` xác nhận tắt `DevSeed`, tạo `SYSTEM_ADMIN` đầu tiên + đổi mật khẩu ngay, sao lưu offline 3 khoá mã hoá, kiểm thử Gmail SMTP App Password, GitHub Environment secrets, rà soát pháp lý `R-02`/`R-03`), quy trình deploy tag `v*`, bảng dừng-và-rollback, lệnh rollback `IMAGE_TAG=<tag_cu>`, và quy trình khôi phục từ snapshot.

### Alternatives considered
- Route `/api` từ Traefik qua `frontend` nginx rồi proxy sang `backend`: loại vì `frontend/nginx.conf` gán `X-Forwarded-Proto $scheme` (http), sẽ ghi đè giao thức HTTPS của Traefik làm sai cookie `Secure` và tăng thêm 1 bước trung gian.
- Sửa `SecurityConfig.java` để gỡ `X-Frame-Options: DENY` cho `/content`: loại vì việc cấu hình ở Traefik middleware đạt kết quả tương đương mà không phải đụng mã Java (giữ 0% xung đột với các worktree song song).
- Dùng `docker compose up -d --force-recreate` trong `deploy/deploy.sh`: loại vì gây downtime 15–30s lúc Spring Boot khởi động và nếu bản mới lỗi thì làm sập luôn bản đang chạy (vi phạm AC3).
- Dùng Kubernetes hoặc Docker Swarm: loại vì ADR-0016 đã chốt 1 VPS Docker Compose để phù hợp đội IT nội bộ.

### Touches
- Mới: `deploy/traefik/dynamic.yml`, `deploy/deploy.sh`, `deploy/test-prod-stack.sh`, `docs/platform/runbooks/deploy-va-rollback-prod.md`, `docs/qa/TASK-044.md`.
- Sửa: `compose.yaml`, `compose/compose.prod.yaml`, `compose/compose.staging.yaml`, `compose/.env.dev.example`, `compose/.env.staging.example`, `compose/.env.prod.example`, `deploy/check-ports.sh`, `deploy/garage/init-garage.sh`, `.github/workflows/cd.yml`, `docs/platform/PLATFORM.md`, `docs/security/THREAT-MODEL.md`.

### Risks
- Thay đổi cấu hình Redis ở `compose.yaml` có thể làm hỏng `kit-run up` môi trường `dev` nếu thiếu `REDIS_PASSWORD` → giải quyết bằng chỉ bật `--requirepass` khi đặt ở overlay `staging`/`prod`.
- Lệch danh sách biến giữa `compose/.env.dev.example` và `compose/.env.{staging,prod}.example` làm `kit-run ops` thất bại → kiểm chứng `kit-run ops` ở mỗi slice.
- CSP chặn `'unsafe-inline'` ở `style-src` sẽ làm vỡ giao diện Ant Design (`@ant-design/cssinjs`), hoặc quên gỡ `X-Frame-Options: DENY` ở route `/content` sẽ làm trắng iframe PDF → kiểm chứng trực tiếp qua `deploy/test-prod-stack.sh`.
- Đặt `container_name` trong compose sẽ khiến `docker compose up --scale backend=2` báo lỗi xung đột tên → đảm bảo bỏ `container_name` trên `backend` và `frontend`.

### Slices
1. Đồng bộ `compose.yaml`, `compose/.env.{dev,staging,prod}.example`, `deploy/garage/init-garage.sh`, `deploy/check-ports.sh` → chạy `.agent/scripts/kit-run ops` xanh → checkpoint.
2. Thêm `deploy/traefik/dynamic.yml` (gồm SEC-02, SEC-06, `/content` `frame-ancestors 'self'`, `trustedIPs`) và hoàn thiện `compose/compose.prod.yaml`, `compose/compose.staging.yaml` → chạy `kit-run ops` + `deploy/check-ports.sh` xanh → checkpoint.
3. Viết `deploy/deploy.sh` và `deploy/test-prod-stack.sh`, chạy test tự động AC2–AC6 trên Docker cục bộ → checkpoint.
4. Hoàn thiện `.github/workflows/cd.yml` (pin SHA, Trivy image scan, deploy staging/prod, smoke test) → chạy `kit-run ops` (`actionlint`) xanh → checkpoint.
5. Viết runbook `docs/platform/runbooks/deploy-va-rollback-prod.md` (đủ checklist go-live/SMTP/khoá/VN VPS), cập nhật `docs/platform/PLATFORM.md` và `docs/security/THREAT-MODEL.md` → `kit-run docs` + `kit-run ops` + review → finish.

## 4. Test plan
docs/qa/TASK-044.md

## 5. Implementation steps
<!-- Follows §3 Slices; each step ends green (kit-run check) + kit-task checkpoint. -->
1. Đồng bộ `compose.yaml` (volume `redisdata`, `APP_REID_KEY`), `compose/.env.{dev,staging,prod}.example` (`env-parity`), `deploy/garage/init-garage.sh` (`GARAGE_CAPACITY`) và `deploy/check-ports.sh` (khẳng định chỉ `traefik` mở cổng 80/443 ngoài dev).
2. Tạo `deploy/traefik/dynamic.yml` (TLS 1.2+, SEC-06, tách `content-preview-headers` với `frame-ancestors 'self'` & gỡ `X-Frame-Options` cho `/content`, SEC-02 rate limit `/login`, `/activate`, `/documents`, `responseHeaderTimeout: 360s`) và hoàn thiện `compose/compose.prod.yaml`, `compose/compose.staging.yaml` (Traefik v3.3, mạng `edge` + `internal: true`, `TRUSTED_PROXY_IPS`, route `/api` trực tiếp sang `backend`, chặn `/actuator/**`, tắt `mailpit` trên prod, log `50m × 5`, `no-new-privileges`, Redis AOF + `--requirepass`, giới hạn theo `sizing.md`).
3. Viết `deploy/deploy.sh` (rolling update `--scale 2 --no-recreate`, tự dọn container mới lỗi mà giữ container cũ) và `deploy/test-prod-stack.sh` (kiểm chứng AC2–AC6 trên stack cô lập `hrm-pig-prod-test` gắn `127.0.0.1:18080/18443`).
4. Hoàn thiện `.github/workflows/cd.yml` (actions ghim SHA, Trivy image scan `HIGH,CRITICAL`, `deploy-staging` theo `vars.STAGING_ENABLED == 'true'`, `deploy-production` tag `v*` + `workflow_dispatch` rollback + Environment `production` + smoke test HTTPS).
5. Tạo runbook `docs/platform/runbooks/deploy-va-rollback-prod.md` và cập nhật `docs/platform/PLATFORM.md`, `docs/security/THREAT-MODEL.md`.

## 7. Result
Đã hoàn thiện hạ tầng triển khai `staging`/`prod` (Docker Compose overlay + Traefik v3 HTTPS + rolling deploy script + GitHub Actions CD + runbook & cập nhật tài liệu bảo mật/nền tảng):
- **Compose & env:** `compose.yaml`, `compose/.env.{dev,staging,prod}.example`, `compose/compose.prod.yaml`, `compose/compose.staging.yaml`, `deploy/garage/init-garage.sh`, `deploy/check-ports.sh`.
- **Traefik & kiểm thử stack cục bộ:** `deploy/traefik/dynamic.yml`, `deploy/deploy.sh`, `deploy/test-prod-stack.sh`.
- **CD pipeline:** `.github/workflows/cd.yml` (actions ghim SHA, Trivy image scan `HIGH,CRITICAL`, `deploy-staging` khi `vars.STAGING_ENABLED == 'true'`, `deploy-production` theo tag `v*` hoặc `workflow_dispatch` rollback).
- **Tài liệu & kiểm chứng:** `docs/platform/runbooks/deploy-va-rollback-prod.md`, `docs/platform/PLATFORM.md`, `docs/security/THREAT-MODEL.md`, `docs/qa/TASK-044.md`.
- **Verification:** `.agent/scripts/kit-run ops` (8/8 checks), `bash deploy/check-ports.sh`, `bash deploy/test-prod-stack.sh` (TC-01 local HTTPS, TC-02..TC-08 pass), `.agent/scripts/kit-run docs` (102/102 diagrams OK), `.agent/scripts/kit-task verify`.
- **Follow-ups:** Không phát sinh task mới; người vận hành thực hiện checklist dựng VPS thật (chọn VPS tại VN, bật snapshot ngày + diễn tập khôi phục, điền `compose/.env.prod`, khởi tạo Garage `100G`, tạo `SYSTEM_ADMIN` & đổi mật khẩu ngay, kiểm thử Gmail SMTP, cấu hình GitHub Environment `production`) theo `docs/platform/runbooks/deploy-va-rollback-prod.md`.

### Docs impact
| Area | Updated file or reason |
|---|---|
| Platform & runbook | `docs/platform/PLATFORM.md`, `docs/platform/runbooks/deploy-va-rollback-prod.md` |
| Security threat model | `docs/security/THREAT-MODEL.md` (T-13, T-17, SEC-02, SEC-06, SEC-16) |
| QA test cases | `docs/qa/TASK-044.md` |
| API / modules / ADRs | n/a — hạ tầng triển khai, không đổi Java/React hay hợp đồng OpenAPI |

## Risks / rollback notes
- **R-04 / R-02 / R-03:** Cần chọn VPS đặt tại Việt Nam và hoàn tất rà soát pháp lý trước go-live (chi tiết trong runbook §3).
- **R-05 / R-06:** Không thêm container giám sát hay backup ngoài snapshot VPS; đã cấu hình xoay vòng log `50m × 5`, `restart: unless-stopped`, Redis AOF, và checklist bật snapshot hằng ngày + lưu offline 3 khoá mã hoá (`APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY`).
- **Rollback:** `deploy/deploy.sh` tự giữ container cũ khi container mới fail healthcheck. Sau khi đã swap, rollback bằng `workflow_dispatch` trên `.github/workflows/cd.yml` (`image_tag=<tag_cu>`) hoặc `IMAGE_TAG=<tag_cu> bash deploy/deploy.sh prod` trên VPS.

## Progress log
- 2026-12-16 14:53 — finished, PR to develop
- 2026-12-16 14:47 — Review: BLOCKER 0 · MAJOR 0 · MINOR 0 — post-develop sync & ops verified [code 07c336abe672]
- 2026-12-16 14:11 — Review: BLOCKER 0 · MAJOR 1 fixed (added packages: read permission & ACME smoke retry on cd.yml deploy jobs; synced origin/develop TASK-067) — by code-reviewer [code 71f6dc423a07]
- 2026-12-16 12:35 — Review: BLOCKER 0 · MAJOR 1 fixed (added packages: read permission & ACME smoke retry on cd.yml deploy jobs) — by code-reviewer [code 5381b15cdb0d]
- 2026-12-16 12:27 — checkpoint cp-5: add prod runbook, update platform and threat model docs
- 2026-12-16 12:16 — checkpoint cp-4: complete CD workflow with SHA-pinned actions, trivy scan, staging/prod deploy
- 2026-12-16 12:12 — checkpoint cp-3: add rolling deploy script and automated prod stack verification
- 2026-12-16 12:04 — checkpoint cp-3: add rolling deploy script and automated prod stack verification
- 2026-12-16 11:47 — checkpoint cp-2: add traefik dynamic config and complete staging/prod overlays
- 2026-12-16 11:40 — checkpoint cp-1: sync compose base, env parity, garage capacity, port check
- 2026-12-16 11:38 — Plan approved by Tùng Nguyễn
- 2026-12-16 11:04 — started in worktree ../HRM-TASK-044 on feature/TASK-044-ha-tang-prod-compose-overlay-traefik-htt (base: origin/develop)
<!-- Newest first. kit-task writes checkpoints here; record the review with: kit-task review "BLOCKER 0 · MAJOR 1 fixed · MINOR 2 → TASK-031 — by code-reviewer" -->
- 2026-12-09 — created

## Handoff notes
<!-- Written by kit-handoff: exact next step, open questions, gotchas. -->
