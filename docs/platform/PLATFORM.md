---
title: Platform
status: active
owner: kit-devops (TASK-007, TASK-044)
updated: 2026-12-16
---
# Platform & operations
<!-- Owned by DevOps (kit-devops). Living document: matches what is actually deployed. Decisions → docs/adr/. -->

## Clarifications Q&A
<!-- Question rounds: .agent/rules/core/questions.md — questions_per_round closed questions with a recommended
     answer each. Write a question down WHEN YOU ASK IT, not when it is answered: kit-questions reads this table,
     so the next session sees what is still owed. Later rounds continue the numbering (7, 8, …), fill the Round
     column, and never re-ask an answered row.
     No human available → "ASSUMPTION: <recommended>"; only a human rewrites it as "CONFIRMED: <answer> (who, date)". -->
| # | Round | Question (options) | Recommended | Answer | Who / date |
|---|---|---|---|---|---|
| 1 | 1 | Môi trường: a) local (compose trên máy dev) + staging (1 VPS nhỏ, dữ liệu giả) + prod · b) chỉ local + prod · c) local + dev + staging + prod | a — có chỗ cho HR thử (UAT) trước khi lên prod | CONFIRMED (người dùng, 2026-12-09): a | Tùng Nguyễn, 2026-12-09 |
| 2 | 1 | Nơi đặt máy chủ prod (1 máy Docker Compose, SOLUTION §0 câu 3): a) VPS/máy chủ trong VN (Viettel IDC, FPT, VNPT, CMC, BizFly…), cỡ ~8 vCPU / 16 GB RAM / 200 GB SSD · b) nhà cung cấp nước ngoài (DigitalOcean, AWS Singapore…) → hồ sơ chuyển dữ liệu (R-04) · c) máy chủ tại văn phòng công ty | a — tránh R-04, độ trễ thấp cho người dùng VN | CONFIRMED (người dùng, 2026-12-09): a — VPS trong VN | Tùng Nguyễn, 2026-12-09 |
| 3 | 1 | CI/CD: a) GitHub Actions + GitHub Container Registry; merge `develop` → tự deploy staging; tag release → deploy prod sau khi người duyệt bấm · b) CI chỉ build/test, deploy tay bằng script · c) GitLab CI / Jenkins | a — repo đã ở GitHub | CONFIRMED (người dùng, 2026-12-09): a | Tùng Nguyễn, 2026-12-09 |
| 4 | 1 | Sao lưu (RPO 15 phút, RTO 4 giờ): a) PostgreSQL full hằng ngày + WAL liên tục (pgBackRest), MinIO đồng bộ hằng đêm, tất cả mã hoá và đẩy sang kho S3 ở **nơi khác máy prod**; giữ 30 bản ngày + 12 bản tháng; thử khôi phục mỗi tháng · b) chỉ pg_dump hằng đêm ra ổ đĩa khác trên cùng máy | a — b không đạt RPO 15 phút và mất cả backup nếu hỏng máy | Người dùng muốn bỏ sao lưu (2026-12-09) — mâu thuẫn với RPO/RTO đã xác nhận ở SOLUTION §0 câu 2 → hỏi lại ở câu 7 | — |
| 5 | 1 | Giám sát & cảnh báo: a) tự host bộ nhẹ Prometheus + Grafana + Loki + Alertmanager (trên máy prod hoặc staging), cảnh báo qua email + Telegram · b) chỉ Uptime Kuma kiểm trang sống + log file · c) dịch vụ ngoài (Grafana Cloud, Datadog) → log/số liệu ra nước ngoài | a — dữ liệu ở lại, đủ cho SLO; kênh cảnh báo: email + Telegram | CONFIRMED (người dùng, 2026-12-09): không có hệ thống giám sát (rủi ro R-05); chỉ giữ healthcheck + tự khởi động lại + xoay vòng log (không thêm container) | Tùng Nguyễn, 2026-12-09 |
| 6 | 1 | Triển khai & gián đoạn: a) cập nhật cuốn chiếu trên 1 máy (container mới healthy rồi Traefik mới chuyển), gián đoạn vài giây; migration DB kiểu expand → contract; thay đổi lớn làm ngoài giờ · b) dừng rồi chạy lại, chấp nhận gián đoạn 1–2 phút ngoài giờ | a | CONFIRMED (người dùng, 2026-12-09): a | Tùng Nguyễn, 2026-12-09 |
| 7 | 2 | Sao lưu (thay câu 4): a) **gọn**: mỗi đêm một script cron dump PostgreSQL + đồng bộ MinIO, nén + mã hoá, đẩy sang kho lưu trữ khác máy (object storage của nhà cung cấp VPS); giữ 14 bản ngày + 12 bản tháng; mất tối đa 24 giờ dữ liệu, khôi phục ~2–4 giờ; không thêm container · b) bật snapshot ổ đĩa hằng ngày của nhà cung cấp VPS (bấm bật, tính phí nhỏ); mất tối đa 24 giờ; chỉ khôi phục được cả máy · c) không sao lưu — chấp nhận mất toàn bộ dữ liệu khi hỏng máy/bị mã hoá tống tiền (rủi ro R-06) | a — rẻ, đơn giản, giữ được lời hứa "lưu vĩnh viễn" (ADR-0015) | CONFIRMED (người dùng, 2026-12-09): không cần quy trình sao lưu phức tạp (công ty ~100 người); tối thiểu bật snapshot hằng ngày của nhà cung cấp VPS khi thuê; không sao lưu riêng ở mức ứng dụng (rủi ro R-06) | Tùng Nguyễn, 2026-12-09 |
| 8 | 2 | Repo GitHub đang **public**: a) chuyển sang private + mua GitHub Pro (~4 USD/tháng) để giữ branch protection và người duyệt deploy prod · b) chuyển private, gói Free (mất branch protection + người duyệt deploy prod trên GitHub; dựa vào hook của kit và kỷ luật) · c) giữ public (code mở; threat model, rủi ro chấp nhận, kiến trúc ai cũng đọc được) | a | CONFIRMED (người dùng, 2026-12-09): bỏ qua — chưa cần ở quy mô hiện tại; giữ cách làm đơn giản | Tùng Nguyễn, 2026-12-09 |
| 9 | 2 | Deploy từ GitHub Actions vào VPS qua SSH (máy chạy CI của GitHub đổi IP liên tục nên cổng 22 phải mở Internet): a) user `deploy` riêng chỉ dùng khoá, không có quyền quản trị máy, chỉ chạy được script deploy; fail2ban; tắt đăng nhập root/mật khẩu · b) CI chỉ build image; người vận hành SSH vào chạy `deploy.sh` bằng tay (cổng 22 chỉ mở cho IP công ty) | a | CONFIRMED (người dùng, 2026-12-09): bỏ qua — chưa cần ở quy mô hiện tại; giữ cách làm đơn giản | Tùng Nguyễn, 2026-12-09 |
| 10 | 2 | Email gửi đi (SMTP): a) dùng email công ty đang có (Google Workspace / Microsoft 365 / mail server riêng — ghi tên); nội dung email **không chứa** lương, CCCD, STK, chỉ có link vào hệ thống · b) thuê SMTP trong nước | a — ghi nhà cung cấp | CONFIRMED (người dùng, 2026-12-09): Gmail SMTP (cấu hình qua biến môi trường), không cần phức tạp | Tùng Nguyễn, 2026-12-09 |
| 11 | 2 | Tên miền: a) dùng tên miền công ty, tạo `hrm.<tên-miền>` và `staging-hrm.<tên-miền>` (cần để Let's Encrypt cấp HTTPS) — ghi tên miền · b) mua tên miền mới | a | CONFIRMED (người dùng, 2026-12-09): bỏ qua — chưa cần ở quy mô hiện tại; giữ cách làm đơn giản | Tùng Nguyễn, 2026-12-09 |
| 12 | 2 | Ngày bắt đầu tính 3 tháng (M1 hết tháng 2, M2 tháng 3): a) 09/12/2026 · b) ngày khác (ghi) | a | CONFIRMED (người dùng, 2026-12-09): bỏ qua — chưa cần ở quy mô hiện tại; giữ cách làm đơn giản | Tùng Nguyễn, 2026-12-09 |

## 1. Environments
| Env | Purpose | Hosting | Data | Access | Deployed by / when |
|---|---|---|---|---|---|
| local | phát triển | Docker Compose trên máy dev (`kit-run up`) | giả (seed) | developer | developer |
| staging | QA / HR dùng thử (UAT) | 1 VPS nhỏ trong VN (2 vCPU / 4 GB / 40 GB) — có thể bỏ nếu muốn tiết kiệm | **chỉ dữ liệu giả** (data-protection rule) | đội dự án, HR thử | GitHub Actions khi merge `develop` |
| prod | người dùng thật | 1 VPS trong VN (4 vCPU / 8 GB / 100 GB SSD, đủ cho ~100 người hiện tại) — ADR-0016 | thật | IT nội bộ (SSH bằng khoá), người dùng qua HTTPS | GitHub Actions khi gắn tag `v*` + người duyệt bấm |

**Local (TASK-011):** `.agent/scripts/kit-run up` dựng 7 dịch vụ (postgres, redis, garage, clamav, mailpit, backend, frontend), chờ tất cả
healthy. Web http://127.0.0.1:8081 (nginx chuyển `/api` sang backend), API http://127.0.0.1:8080, Mailpit http://127.0.0.1:8025.
Mọi cổng chỉ bind `127.0.0.1`; ngoài dev, dịch vụ dữ liệu không publish cổng — kiểm bằng `deploy/check-ports.sh` (SEC-16).
ClamAV tải chữ ký lần đầu mất vài phút và dùng ~1–1,5 GB RAM. Garage cần khởi tạo layout/bucket/khoá ở TASK-038.

## 2. Hosting model & topology
Một máy, Docker Compose (SOLUTION §0 câu 3, ADR-0016). Chỉ Traefik publish cổng 80/443; mọi dịch vụ khác nằm trong mạng Docker
`internal` (không publish cổng — SEC-16). SSH chỉ bằng khoá, tắt đăng nhập mật khẩu, tường lửa chỉ mở 22 (giới hạn IP nếu được), 80, 443.
```mermaid
C4Deployment
  title Production — 1 VPS trong VN, Docker Compose
  Deployment_Node(vps, "VPS prod", "Ubuntu LTS, Docker") {
    Deployment_Node(edge, "Mạng edge", "cổng 80/443") {
      Container(traefik, "Traefik", "HTTPS Let's Encrypt, rate limit, header bảo mật")
    }
    Deployment_Node(appnet, "Mạng internal", "không publish cổng") {
      Container(web, "web", "nginx + React build")
      Container(api, "api", "Spring Boot, image ghcr.io/<owner>/hrm-pig-backend:vX.Y.Z")
      Container(clam, "clamav", "clamd")
      ContainerDb(db, "postgres", "PostgreSQL 16, volume")
      ContainerDb(redis, "redis", "Redis 7 AOF, volume")
      ContainerDb(garage, "garage", "Garage, volume")
    }
  }
  Rel(traefik, web, "HTTP nội bộ")
  Rel(traefik, api, "/api (trực tiếp)")
  Rel(api, db, "JDBC")
  Rel(api, redis, "RESP")
  Rel(api, garage, "S3")
  Rel(api, clam, "TCP 3310")
```
Ghi chú: Traefik định tuyến `/api` trực tiếp sang `backend` (giữ nguyên `X-Forwarded-Proto: https` và IP kết nối thật theo `TRUSTED_PROXY_IPS`), chặn công khai `/actuator/**` (404), và tách header riêng cho `/api/v1/documents/*/content` và `/api/v1/library-documents/*/content` (`frame-ancestors 'self'`, gỡ `X-Frame-Options: DENY`). Mặc định `S3_PUBLIC_ENDPOINT` để trống để `backend` stream file qua `/content` (ADR-0023); chỉ mở subdomain `files.<domain>` nếu cần theo runbook.

## 3. Build, release & CI/CD
GitHub Actions (ADR-0016); toàn bộ action ghim theo SHA, `permissions:` tối thiểu; image đẩy lên GitHub Container Registry (`ghcr.io/<owner>/hrm-pig-{backend,frontend}`), tag `vX.Y.Z` (hoặc `sha-<short>`) và quét Trivy `HIGH,CRITICAL` trước khi triển khai.
| Stage | What | Gate |
|---|---|---|
| guard | secrets scan, nhánh, commit message (`kit-ci`) | required |
| quality | format, lint, typecheck, arch, test, coverage ≥ 70%, OpenAPI lint/diff, specs | required |
| security | semgrep, OWASP dependency-check, npm audit, trivy (image), SBOM | required |
| build | build image `hrm-pig-backend` + `hrm-pig-frontend` (multi-stage, non-root), đẩy GHCR, quét Trivy `HIGH,CRITICAL` | `develop`, tag `v*.*.*` |
| deploy staging | đồng bộ `compose.yaml`, `compose/compose.staging.yaml`, `deploy/` qua SSH và chạy `deploy/deploy.sh staging` + smoke test HTTPS | `develop` khi `vars.STAGING_ENABLED == 'true'` (hoặc `workflow_dispatch`) |
| deploy prod | đồng bộ `compose.yaml`, `compose/compose.prod.yaml`, `deploy/` qua SSH và chạy `deploy/deploy.sh prod` + smoke test HTTPS | tag `v*.*.*` hoặc `workflow_dispatch` rollback + GitHub Environment `production` duyệt thủ công |

## 4. Deployment strategy & rollback
- **Cuốn chiếu trên 1 máy** (`deploy/deploy.sh`, câu 6a): chạy thêm container `backend` bản mới (`--scale backend=2 --no-recreate`) → chờ healthcheck `/actuator/health/readiness` xanh (tối đa 120s) →
  Traefik tự đưa vào vòng → dừng/xoá container cũ; nếu bản mới lỗi thì xoá đúng container mới lỗi, giữ nguyên bản cũ và thoát mã lỗi khác 0. `frontend` thay tương tự. Kiểm thử tự động toàn bộ stack trên Docker cục bộ bằng `deploy/test-prod-stack.sh` và kiểm cổng bằng `deploy/check-ports.sh`.
- **Migration DB** (Flyway chạy khi `api` khởi động) kiểu **expand → migrate → contract**: bản N thêm cột/bảng (tương thích bản N-1),
  bản N+1 mới xoá cái cũ. Không đổi tên/xoá cột trong cùng một bản.
- **Rollback**: chạy `workflow_dispatch` trên `.github/workflows/cd.yml` với `image_tag=<bản trước>` hoặc chạy `IMAGE_TAG=<bản trước> bash deploy/deploy.sh prod` trên VPS. Chi tiết xem `docs/platform/runbooks/deploy-va-rollback-prod.md`.

## 5. Secrets & configuration
| Secret / config | Store | Rotation | Consumers |
|---|---|---|---|
| Mật khẩu PostgreSQL, Redis, Garage | file `.env` trên VPS (chmod 600, chủ root), do người vận hành tạo | khi nghi lộ / người vận hành nghỉ | các container |
| `APP_FIELD_ENC_KEY`, `APP_FIELD_HMAC_KEY`, `APP_REID_KEY` (ADR-0013/0015) | như trên + **bản sao offline** (két/password manager công ty) — mất khoá = mất dữ liệu | AES: theo `key_version` khi cần | api |
| SMTP: Gmail (`SMTP_HOST=smtp.gmail.com`, `SMTP_USERNAME`, `SMTP_PASSWORD` = app password của Google) | như trên | khi đổi tài khoản | api |
| Khoá SSH deploy, `GHCR` token đọc | GitHub Environment secrets (`staging`, `production`) | 12 tháng | GitHub Actions |
| Cấu hình không bí mật (`APP_CACHE_ENABLED`…) | `.env` / `application.yml` | — | api |
Tên biến nằm trong file mẫu biến môi trường của repo; giá trị không bao giờ vào repo, image hay log CI.

## 6. Observability & SLOs
Không có hệ thống giám sát (câu 5, rủi ro R-05). Giữ mức tối thiểu không thêm container:
| Capability | Cách làm | Ghi chú |
|---|---|---|
| Tự phục hồi | healthcheck cho mọi container + `restart: unless-stopped` | container chết tự chạy lại |
| Log | JSON log có `correlationId`; Docker `json-file` max-size 50 MB × 5 file | tránh đầy đĩa; xem bằng `kit-run logs` / `docker compose logs` |
| Sức khoẻ | `/actuator/health` (liveness/readiness), Traefik access log | CI smoke test sau mỗi deploy |
| SLO | không cam kết số đo; mục tiêu NFR-01/02 kiểm bằng k6 trước release | |

## 7. Backup & disaster recovery
| Data | Backup method | Frequency | Retention | Encrypted | Last restore test | RTO / RPO |
|---|---|---|---|---|---|---|
| Cả máy prod (DB, file, cấu hình) | Snapshot ổ đĩa của nhà cung cấp VPS (bật khi thuê) | hằng ngày | theo gói nhà cung cấp | theo nhà cung cấp | — | khôi phục cả máy, mất tối đa ~24 giờ (nếu đã bật) |
| Khoá mã hoá (AES/HMAC/REID) | bản sao offline do người vận hành giữ | khi tạo/đổi khoá | vĩnh viễn | — | — | mất khoá = mất dữ liệu đã mã hoá |

Không có sao lưu riêng ở mức ứng dụng (câu 7, rủi ro R-06). Nâng lên sao lưu đẩy ra kho khác máy khi quy mô tăng.

## 8. Sizing & cost
See `sizing.md`.

## 9. Open items for a human to apply
<!-- terraform apply, secrets to create, DNS, environment protection, approvals. -->
- Thuê VPS trong VN (prod; staging tuỳ chọn), **bật snapshot hằng ngày**; trỏ một tên miền về IP để Let's Encrypt cấp HTTPS.
- Tạo file `compose/.env.prod` trên VPS (mật khẩu dịch vụ, khoá AES/HMAC/REID, Gmail app password) và cất bản sao khoá offline.
- GitHub: thêm khoá SSH deploy vào Environment secrets và bật Required Reviewers cho `production`.
- Cài Docker + cấu hình tường lửa, SSH chỉ bằng khoá và khởi tạo Garage theo checklist tại `docs/platform/runbooks/deploy-va-rollback-prod.md`.

## 10. Platform risks
| ID | Risk | Mitigation | Accepted by / date |
|---|---|---|---|
| R-06 | Không sao lưu riêng ngoài snapshot VPS: hỏng máy/mã độc/nhà cung cấp gặp sự cố có thể mất dữ liệu (kể cả dữ liệu "lưu vĩnh viễn" ADR-0015) | bật snapshot hằng ngày khi thuê VPS; xem lại khi quy mô tăng | Tùng Nguyễn, 2026-12-09 |
| R-05 | Không giám sát: hệ thống ngừng, đầy đĩa, chứng chỉ lỗi chỉ biết khi người dùng báo | tự khởi động lại, xoay vòng log, smoke test sau deploy | Tùng Nguyễn, 2026-12-09 |
