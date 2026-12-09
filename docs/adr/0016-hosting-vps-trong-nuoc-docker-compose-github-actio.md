---
id: ADR-0016
title: Hạ tầng: 1 VPS trong nước chạy Docker Compose cho mỗi môi trường (staging, prod); CI/CD GitHub Actions + GHCR; triển khai cuốn chiếu
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-09
task: TASK-007
---
# ADR-0016: Hạ tầng: 1 VPS trong nước chạy Docker Compose cho mỗi môi trường (staging, prod); CI/CD GitHub Actions + GHCR; triển khai cuốn chiếu

## Context
SOLUTION §0 câu 3 đã chốt IT nội bộ vận hành, 1 máy Docker Compose. Vòng hỏi DevOps (TASK-007, 2026-12-09): môi trường local + staging +
prod (1a), VPS trong VN (2a — tránh chuyển dữ liệu xuyên biên giới R-04), GitHub Actions (3a), triển khai cuốn chiếu (6a), không hệ
thống giám sát (5, R-05).

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **1 VPS/môi trường + Docker Compose + GitHub Actions deploy qua SSH** | Đơn giản, IT nội bộ vận hành được, rẻ | Một điểm hỏng; scale theo chiều dọc | ~3 triệu VND/tháng |
| Kubernetes (k3s) | Tự phục hồi, scale ngang | Quá nặng cho đội và tải này | Cao |
| PaaS/cloud quản lý | Ít vận hành | Thường ở nước ngoài (R-04), đắt hơn | Trung bình–cao |

## Decision
Mỗi môi trường (staging, prod) là **1 VPS trong VN** chạy **Docker Compose** (Traefik, web, api, postgres, redis, minio, clamav);
chỉ Traefik publish 80/443. **GitHub Actions**: CI trên mọi PR; merge `develop` → build image, đẩy **GHCR**, deploy staging qua SSH;
tag `v*` → deploy prod sau khi người duyệt bấm (GitHub Environment `production`). Triển khai **cuốn chiếu** (container mới healthy rồi
mới bỏ container cũ), migration expand → contract. Chi tiết: `docs/platform/PLATFORM.md`, `docs/platform/sizing.md`.

## Consequences
- Tích cực: một cách chạy giống nhau từ máy dev tới prod (compose); chi phí thấp; không phụ thuộc nhà cung cấp.
- Tiêu cực: máy prod hỏng → ngừng tới khi dựng lại (phụ thuộc quyết định sao lưu, câu 7); không giám sát (R-05).
- Việc tiếp theo: task dựng hạ tầng: compose prod/staging overlay, workflow GitHub Actions, runbook cài VPS và deploy/rollback.

## Enforcement
`kit-ops-lint` (hadolint, actionlint, compose config); kiểm compose chỉ Traefik có `ports:`; CI bắt buộc trước merge; GitHub
Environment `production` có required reviewer.
