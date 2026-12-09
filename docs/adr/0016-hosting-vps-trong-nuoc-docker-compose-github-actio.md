---
id: ADR-0016
title: Hạ tầng: 1 VPS trong nước chạy Docker Compose cho mỗi môi trường (staging, prod); CI/CD GitHub Actions + GHCR; triển khai cuốn chiếu
status: accepted
decided_by: "Tùng Nguyễn "
decided: 2026-12-09
date: 2026-12-09
task: TASK-007
---
# ADR-0016: Hạ tầng: 1 VPS trong nước chạy Docker Compose cho mỗi môi trường (staging, prod); CI/CD GitHub Actions + GHCR; triển khai cuốn chiếu

## Context
SOLUTION §0 câu 3 đã chốt IT nội bộ vận hành, 1 máy Docker Compose. Vòng hỏi DevOps (TASK-007, 2026-12-09): môi trường local + staging +
prod (1a), VPS trong VN (2a — tránh chuyển dữ liệu xuyên biên giới R-04), GitHub Actions (3a), triển khai cuốn chiếu (6a), không hệ
thống giám sát (5, R-05); không sao lưu riêng, chỉ snapshot VPS (7, R-06); email qua Gmail SMTP; công ty hiện ~100 người nên
chọn cách đơn giản nhất, nâng cấp khi quy mô tăng.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **1 VPS/môi trường + Docker Compose + GitHub Actions deploy qua SSH** | Đơn giản, IT nội bộ vận hành được, rẻ | Một điểm hỏng; scale theo chiều dọc | ~1–2 triệu VND/tháng |
| Kubernetes (k3s) | Tự phục hồi, scale ngang | Quá nặng cho đội và tải này | Cao |
| PaaS/cloud quản lý | Ít vận hành | Thường ở nước ngoài (R-04), đắt hơn | Trung bình–cao |

## Decision
Mỗi môi trường (prod; staging tuỳ chọn) là **1 VPS trong VN** (prod 4 vCPU / 8 GB / 100 GB, bật snapshot hằng ngày) chạy **Docker Compose** (Traefik, web, api, postgres, redis, minio, clamav);
chỉ Traefik publish 80/443. Email gửi qua Gmail SMTP (app password trong `.env`). **GitHub Actions**: CI trên mọi PR; merge `develop` → build image, đẩy **GHCR**, deploy staging qua SSH;
tag `v*` → deploy prod sau khi người duyệt bấm (GitHub Environment `production`). Triển khai **cuốn chiếu** (container mới healthy rồi
mới bỏ container cũ), migration expand → contract. Chi tiết: `docs/platform/PLATFORM.md`, `docs/platform/sizing.md`.

## Consequences
- Tích cực: một cách chạy giống nhau từ máy dev tới prod (compose); chi phí thấp; không phụ thuộc nhà cung cấp.
- Tiêu cực: máy prod hỏng → khôi phục từ snapshot, mất tối đa ~24 giờ (R-06); không giám sát (R-05); Gmail giới hạn ~500 email/ngày (đủ cho ~100 người).
- Việc tiếp theo: task dựng hạ tầng: compose prod/staging overlay, workflow GitHub Actions, runbook cài VPS và deploy/rollback.

## Enforcement
`kit-ops-lint` (hadolint, actionlint, compose config); kiểm compose chỉ Traefik có `ports:`; CI bắt buộc trước merge; GitHub
Environment `production` có required reviewer.
