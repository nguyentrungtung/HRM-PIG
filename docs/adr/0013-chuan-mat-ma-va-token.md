---
id: ADR-0013
title: Chuẩn mật mã và token: Argon2id, AES-256-GCM, token một lần băm SHA-256, JWT RS256 cho API client
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0013: Chuẩn mật mã và token: Argon2id, AES-256-GCM, token một lần băm SHA-256, JWT RS256 cho API client

## Context
Hệ thống giữ CCCD, lương, tài khoản ngân hàng (Luật 91/2025, BR-20) và cần nhiều loại "bí mật": mật khẩu, phiên đăng nhập, token
CSRF, link đặt lại mật khẩu / mời tài khoản, link tải file, mã hoá trường nhạy cảm. Sau này còn có token cho client gọi API (tích hợp,
app di động, SSO — hiện là non-goal). Người dùng (2026-12-08) yêu cầu token API ký bằng **RS256** và muốn mọi thuật toán được chỉ
định rõ thay vì để mỗi chỗ tự chọn. ADR-0004 (phiên máy chủ cho web) giữ nguyên.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **Một bảng chuẩn mật mã duy nhất, cài đặt tập trung trong `shared/crypto` + identity; JWT RS256 cho API client** | Không ai tự chọn thuật toán; dễ kiểm và đổi khoá; RS256 hỗ trợ rộng, bên nhận chỉ cần khoá công khai (JWKS) | RSA chữ ký lớn và chậm hơn ES256/EdDSA (không đáng kể ở tải này) | Thấp |
| JWT HS256 (khoá đối xứng) | Đơn giản | Mọi bên xác minh đều giữ được khoá ký → giả mạo được token; khó chia cho bên thứ ba | Thấp |
| JWT ES256 / EdDSA | Chữ ký nhỏ, nhanh | Một số thư viện/thiết bị cũ hỗ trợ kém hơn RS256 | Thấp |

## Decision
| Mục đích | Chuẩn | Tham số |
|---|---|---|
| Mật khẩu | **Argon2id** (`Argon2PasswordEncoder` trong `DelegatingPasswordEncoder`, tiền tố `{argon2}`) | m = 19 MiB, t = 2, p = 1 (mức tối thiểu OWASP); đo lại để mỗi lần băm ~ 0,3–0,5 s; tự băm lại khi đổi tham số |
| Phiên web (ADR-0004) | Spring Session id ngẫu nhiên (`SecureRandom`, ≥ 128 bit) | cookie `HttpOnly; Secure; SameSite=Lax`; đổi id khi đăng nhập (chống session fixation); hết hạn 30 phút không hoạt động |
| CSRF | Token ngẫu nhiên ≥ 128 bit, cookie-to-header `X-XSRF-TOKEN` | Spring Security `CookieCsrfTokenRepository` |
| Token một lần (đặt lại mật khẩu, mời tài khoản, link hành động trong email) | 32 byte ngẫu nhiên (`SecureRandom`), Base64URL; DB chỉ lưu **SHA-256** của token | hết hạn 30 phút (mời: 72 giờ), dùng một lần, huỷ khi đổi mật khẩu |
| **Token API cho client (tích hợp, app, khi cần)** | **JWT ký RS256** (Spring Security OAuth2 Resource Server / Nimbus) | khoá RSA **3072 bit**; header có `kid`; công bố khoá công khai qua JWKS `/.well-known/jwks.json`; access token 15 phút; refresh token là chuỗi ngẫu nhiên (không phải JWT), lưu băm SHA-256, xoay vòng mỗi lần dùng; kiểm `iss`, `aud`, `exp`, `nbf`, lệch giờ ≤ 60 s; **chỉ chấp nhận `alg = RS256`** (từ chối `none`, HS*) |
| Trường nhạy cảm (CCCD, lương, STK, MST, số BHXH) | **AES-256-GCM**, IV 96 bit ngẫu nhiên mỗi lần ghi, lưu `key_version` | cột tra cứu/kiểm trùng = **HMAC-SHA256** với khoá riêng (BR-04) |
| Link tải file (ADR-0006) | S3 presigned URL (SigV4, HMAC-SHA256) | hết hạn 5 phút |
| TLS | TLS 1.2+ (ưu tiên 1.3) ở reverse proxy | HSTS (kit-devops) |

Quản lý khoá: khoá riêng RSA, khoá AES, khoá HMAC chỉ nằm trong biến môi trường / file secret do người vận hành cấp (tên biến trong
`.env.example`, giá trị không bao giờ trong repo); xoay khoá ký JWT 6–12 tháng một lần, giữ khoá công khai cũ trong JWKS tới khi token
cũ hết hạn; xoay khoá AES bằng `key_version` + mã hoá lại nền. Token API chỉ bật khi có client thật (giai đoạn 2); web vẫn dùng phiên
theo ADR-0004 vì khoá tài khoản có hiệu lực ngay (US-09) và không để token trong trình duyệt.

## Consequences
- Tích cực: một chỗ quy định mọi thuật toán; code dùng `shared/crypto` (`TokenService`, `FieldEncryptor`, `PasswordPolicy`), không gọi
  `MessageDigest`/`Cipher` rải rác.
- Tiêu cực: phải có quy trình cấp và xoay khoá (kit-devops viết runbook); Argon2id tốn RAM khi nhiều người đăng nhập cùng lúc → giới
  hạn tốc độ đăng nhập (kit-appsec).
- Việc tiếp theo: kit-appsec rà lại bảng này trong threat model; task identity cài đặt.

## Enforcement
- ArchUnit: chỉ `vn.hrmpig.shared.crypto..` và `vn.hrmpig.identity..` được dùng `javax.crypto..`, `java.security.MessageDigest`, `com.nimbusds..`.
- Test: token JWT `alg=none`/HS256/sai `kid`/hết hạn bị từ chối; token một lần dùng lần hai bị từ chối; mã hoá → giải mã đúng, IV khác
  nhau mỗi lần; mật khẩu băm có tiền tố `{argon2}`. Semgrep rule cấm `MD5`, `SHA1`, `DES`, `ECB`, `new Random()` cho bí mật.
