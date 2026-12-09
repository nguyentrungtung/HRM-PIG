---
id: ADR-0014
title: Mức bảo mật OWASP ASVS L2; mở Internet chỉ qua HTTPS (Traefik + Let's Encrypt); quét mã độc file bằng ClamAV; chưa có MFA
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-09
task: TASK-005
---
# ADR-0014: Mức bảo mật OWASP ASVS L2; mở Internet chỉ qua HTTPS (Traefik + Let's Encrypt); quét mã độc file bằng ClamAV; chưa có MFA

## Context
Hệ thống giữ CCCD, lương, tài khoản ngân hàng của 500–5.000 người (Luật 91/2025). Người dùng (TASK-005, vòng hỏi 1, 2026-12-09) chọn:
mở ra Internet để nhân viên chấm công, gửi đơn từ điện thoại/nhà (câu 6a, dùng Traefik); không MFA ở bản đầu (2b); mật khẩu theo
NIST 800-63B (3a); máy chủ đặt ở đâu cũng được (1a).

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| ASVS L1 | Ít việc | Không đủ cho dữ liệu cá nhân nhạy cảm và lương | Thấp |
| **ASVS L2** | Mức mặc định cho ứng dụng doanh nghiệp có dữ liệu cá nhân | Nhiều yêu cầu kiểm hơn | Trung bình |
| ASVS L3 | Cao nhất | Quá mức cho HRM nội bộ | Cao |
| Mở Internet bằng HTTP thường | Không cần chứng chỉ | Mật khẩu, cookie phiên đi dạng rõ; cookie `Secure` không hoạt động | — loại |

## Decision
- **OWASP ASVS 5.0 L2** là mức yêu cầu; các yêu cầu cụ thể SEC-01…SEC-20 ở `docs/security/THREAT-MODEL.md`.
- **Biên (edge)**: Traefik là reverse proxy duy nhất mở ra Internet, **chỉ HTTPS** (TLS 1.2+, chứng chỉ Let's Encrypt tự gia hạn),
  cổng 80 chỉ chuyển hướng sang 443, HSTS; header bảo mật (CSP, X-Content-Type-Options, Referrer-Policy, frame-ancestors 'none');
  giới hạn tốc độ (đăng nhập, quên mật khẩu, tải file). PostgreSQL, Redis, MinIO không mở cổng ra ngoài. HTTP thường chỉ ở máy dev.
- **File tải lên**: kiểm loại bằng magic bytes + giới hạn 20 MB (BR-22) + **ClamAV** (container `clamd`) quét trước khi chuyển
  file từ vùng tạm sang kho chính thức; file nhiễm bị từ chối và ghi nhật ký.
- **Mật khẩu** (NIST 800-63B): ≥ 10 ký tự, tối đa 128, không ép loại ký tự, không ép đổi định kỳ, chặn mật khẩu phổ biến/đã lộ
  (danh sách offline trong ứng dụng), khoá 15 phút sau 5 lần sai (FR-16), băm Argon2id (ADR-0013).
- **MFA**: chưa làm ở bản đầu (rủi ro chấp nhận R-01); thiết kế identity để thêm TOTP sau không đổi cấu trúc.

## Consequences
- Tích cực: mức kiểm rõ ràng; dịch vụ dữ liệu không lộ ra Internet; chứng chỉ không tốn phí.
- Tiêu cực: thêm 2 container (Traefik, ClamAV ~1 GB RAM); không MFA → tài khoản HR/lương bị lộ mật khẩu là lộ dữ liệu cả công ty.
- Việc tiếp theo: kit-devops cấu hình Traefik, ClamAV, rate limit; kit-plan đưa SEC-xx vào các task.

## Enforcement
DAST baseline (`kit-sec-scan dast`) trên bản chạy thử; test: HTTP → 301 HTTPS, header bảo mật có mặt, file EICAR bị từ chối,
mật khẩu < 10 ký tự / nằm trong danh sách lộ bị từ chối; `kit-ops-lint` kiểm DB/Redis/MinIO không publish cổng.
