---
title: Platform
status: draft
owner: kit-devops (TASK-007)
updated: 2026-12-09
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
| 1 | 1 | Môi trường: a) local (compose trên máy dev) + staging (1 VPS nhỏ, dữ liệu giả) + prod · b) chỉ local + prod · c) local + dev + staging + prod | a — có chỗ cho HR thử (UAT) trước khi lên prod | | |
| 2 | 1 | Nơi đặt máy chủ prod (1 máy Docker Compose, SOLUTION §0 câu 3): a) VPS/máy chủ trong VN (Viettel IDC, FPT, VNPT, CMC, BizFly…), cỡ ~8 vCPU / 16 GB RAM / 200 GB SSD · b) nhà cung cấp nước ngoài (DigitalOcean, AWS Singapore…) → hồ sơ chuyển dữ liệu (R-04) · c) máy chủ tại văn phòng công ty | a — tránh R-04, độ trễ thấp cho người dùng VN | | |
| 3 | 1 | CI/CD: a) GitHub Actions + GitHub Container Registry; merge `develop` → tự deploy staging; tag release → deploy prod sau khi người duyệt bấm · b) CI chỉ build/test, deploy tay bằng script · c) GitLab CI / Jenkins | a — repo đã ở GitHub | | |
| 4 | 1 | Sao lưu (RPO 15 phút, RTO 4 giờ): a) PostgreSQL full hằng ngày + WAL liên tục (pgBackRest), MinIO đồng bộ hằng đêm, tất cả mã hoá và đẩy sang kho S3 ở **nơi khác máy prod**; giữ 30 bản ngày + 12 bản tháng; thử khôi phục mỗi tháng · b) chỉ pg_dump hằng đêm ra ổ đĩa khác trên cùng máy | a — b không đạt RPO 15 phút và mất cả backup nếu hỏng máy | | |
| 5 | 1 | Giám sát & cảnh báo: a) tự host bộ nhẹ Prometheus + Grafana + Loki + Alertmanager (trên máy prod hoặc staging), cảnh báo qua email + Telegram · b) chỉ Uptime Kuma kiểm trang sống + log file · c) dịch vụ ngoài (Grafana Cloud, Datadog) → log/số liệu ra nước ngoài | a — dữ liệu ở lại, đủ cho SLO; kênh cảnh báo: email + Telegram | | |
| 6 | 1 | Triển khai & gián đoạn: a) cập nhật cuốn chiếu trên 1 máy (container mới healthy rồi Traefik mới chuyển), gián đoạn vài giây; migration DB kiểu expand → contract; thay đổi lớn làm ngoài giờ · b) dừng rồi chạy lại, chấp nhận gián đoạn 1–2 phút ngoài giờ | a | | |

## 1. Environments
| Env | Purpose | Hosting | Data | Access | Deployed by / when |
|---|---|---|---|---|---|
| local | development | docker compose | synthetic | developer | `kit-run up` |
| staging | QA / UAT | | anonymised | team | merge to develop |
| prod | users | | real | restricted | release tag + approval |

## 2. Hosting model & topology
<!-- VPS + compose / PaaS / Kubernetes (ADR). Network zones, ingress/TLS, egress, DNS, managed services. -->
```mermaid
C4Deployment
  title Production
  Deployment_Node(edge, "Edge", "CDN / WAF") {
    Container(lb, "Load balancer / ingress", "TLS")
  }
  Deployment_Node(app, "App tier", "containers x2+") {
    Container(api, "API", "image:tag")
  }
  Deployment_Node(data, "Data tier", "managed") {
    ContainerDb(db, "Database", "HA, encrypted, backups")
  }
  Rel(lb, api, "HTTPS")
  Rel(api, db, "TLS")
```

## 3. Build, release & CI/CD
| Stage | What | Gate |
|---|---|---|
| guard | secrets, branch, commit messages | required |
| quality | format, lint, types, arch, tests, specs | required |
| security | SAST, dependencies, IaC misconfig, SBOM | required |
| build | image build, scan, push (tag = version) | main/develop |
| deploy staging | automatic | smoke tests |
| deploy prod | manual approval | rollback plan ready |

## 4. Deployment strategy & rollback
<!-- rolling / blue-green / canary; migration order expand → migrate → contract; feature flags; exact rollback steps. -->

## 5. Secrets & configuration
| Secret / config | Store | Rotation | Consumers |
|---|---|---|---|

## 6. Observability & SLOs
| Capability | SLI | SLO | Alert (burn rate) | Runbook |
|---|---|---|---|---|
| | p95 latency, error rate | 99.9% / 28d | fast 2% in 1h, slow 5% in 6h | docs/platform/runbooks/… |

## 7. Backup & disaster recovery
| Data | Backup method | Frequency | Retention | Encrypted | Last restore test | RTO / RPO |
|---|---|---|---|---|---|---|

## 8. Sizing & cost
See `sizing.md`.

## 9. Open items for a human to apply
<!-- terraform apply, secrets to create, DNS, environment protection, approvals. -->
