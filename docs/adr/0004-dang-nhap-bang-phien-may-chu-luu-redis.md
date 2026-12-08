---
id: ADR-0004
title: Đăng nhập: phiên phía máy chủ lưu Redis, cookie HttpOnly
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0004: Đăng nhập: phiên phía máy chủ lưu Redis, cookie HttpOnly

## Context
Client duy nhất là web SPA cùng tên miền (BRIEF hand-off); khoá tài khoản phải có hiệu lực ngay (US-09 AC2); SSO để giai đoạn 2
(PROJECT non-goals). SOLUTION §0 câu 5. Chi tiết chính sách mật khẩu/khoá: kit-appsec.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Spring Session + Redis, cookie HttpOnly/Secure/SameSite=Lax, CSRF token** | Thu hồi phiên tức thì; không lưu token trong JS (chống XSS lấy token); đơn giản | Cần Redis sẵn sàng (đã có theo ADR-0001) | Thấp |
| JWT access + refresh token | Không trạng thái | Thu hồi khó (phải danh sách đen); token trong trình duyệt | Trung bình |
| Keycloak (OIDC) | SSO, MFA sẵn | Thêm một hệ thống phải vận hành, chưa cần ở bản đầu | Trung bình–cao |

## Decision
Spring Security form-login qua API JSON + **Spring Session lưu trong Redis**; cookie `SESSION` HttpOnly, Secure, SameSite=Lax;
CSRF bằng cookie-to-header token cho SPA; hết hạn phiên khi không hoạt động (ASSUMPTION: 30 phút, kit-appsec chốt); mật khẩu băm
bằng Argon2id (hoặc bcrypt) qua `DelegatingPasswordEncoder`. Khoá tài khoản = xoá mọi phiên của người dùng trong Redis. Thiết kế
để gắn OIDC (Keycloak/Google/Microsoft) ở giai đoạn 2 mà không đổi phần phân quyền.

## Consequences
- Tích cực: khoá/đăng xuất tức thì, đúng FR-16, US-09.
- Tiêu cực: Redis ngừng → không đăng nhập được (Redis là phụ thuộc bắt buộc; DevOps cấu hình AOF + khởi động lại tự động).

## Enforcement
Test tích hợp: khoá tài khoản → request kế tiếp nhận 401; cookie có cờ HttpOnly/Secure/SameSite; CSRF thiếu token → 403.
