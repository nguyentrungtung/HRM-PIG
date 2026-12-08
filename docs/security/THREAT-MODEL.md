---
title: Threat model
status: draft
owner: kit-appsec (TASK-005)
updated: 2026-12-08
asvs_level: L2
---
# Threat model
<!-- kit-appsec. Living document: update when a trust boundary, asset, integration or personal-data flow changes. -->

## Clarifications Q&A
<!-- Question rounds: .agent/rules/core/questions.md — questions_per_round closed questions with a recommended
     answer each. Write a question down WHEN YOU ASK IT, not when it is answered: kit-questions reads this table,
     so the next session sees what is still owed. Later rounds continue the numbering (7, 8, …), fill the Round
     column, and never re-ask an answered row.
     No human available → "ASSUMPTION: <recommended>"; only a human rewrites it as "CONFIRMED: <answer> (who, date)". -->
| # | Round | Question (options) | Recommended | Answer | Who / date |
|---|---|---|---|---|---|
| 1 | 1 | Người dùng & nơi lưu dữ liệu: a) chỉ người dùng tại VN, dữ liệu lưu tại VN, email qua SMTP trong nước/của công ty — không chuyển dữ liệu ra nước ngoài · b) có người dùng/nhân sự ở EU (áp GDPR) · c) dùng dịch vụ nước ngoài (vd. SendGrid, S3 nước ngoài) → phải làm hồ sơ chuyển dữ liệu xuyên biên giới | a | | |
| 2 | 1 | Xác thực 2 lớp (MFA): a) TOTP (Google/Microsoft Authenticator) bắt buộc cho vai trò quản trị, HR, kế toán lương; tuỳ chọn cho nhân viên · b) không có MFA ở bản đầu · c) bắt buộc với mọi người | a — các vai trò này xem được CCCD, lương của cả công ty | | |
| 3 | 1 | Chính sách mật khẩu: a) theo NIST 800-63B: ≥ 10 ký tự, không ép ký tự đặc biệt, chặn mật khẩu phổ biến/đã lộ (danh sách offline), không ép đổi định kỳ · b) kiểu truyền thống: ≥ 8 ký tự, hoa + thường + số + ký tự đặc biệt, đổi mỗi 90 ngày | a — an toàn hơn và ít phiền hơn | | |
| 4 | 1 | Thời hạn lưu sau khi nhân viên nghỉ việc: a) hồ sơ, hợp đồng, bảng công, bảng lương lưu 10 năm (theo thời hạn lưu chứng từ kế toán) rồi ẩn danh; bản scan CCCD và giấy tờ cá nhân không bắt buộc xoá sau 2 năm; nhật ký truy cập 2 năm (BR-20) · b) giữ vĩnh viễn · c) pháp chế công ty quy định (ghi số) | a — cần pháp chế xác nhận | | |
| 5 | 1 | Cơ sở xử lý & sự đồng ý: a) dữ liệu nhân sự xử lý theo hợp đồng lao động + nghĩa vụ pháp lý (thuế, BHXH); dữ liệu ngoài mức cần (ảnh, thông tin người thân, dữ liệu nhạy cảm) cần văn bản đồng ý lúc tiếp nhận — hệ thống lưu bản đồng ý, ngày, phạm vi; người phụ trách bảo vệ dữ liệu cá nhân = trưởng HR (ghi tên) · b) không quản lý sự đồng ý trong hệ thống | a | | |
| 6 | 1 | Truy cập & file tải lên: a) mở ra Internet qua reverse proxy HTTPS (nhân viên chấm công, gửi đơn từ điện thoại/nhà), giới hạn tốc độ, quét mã độc ClamAV mọi file tải lên · b) chỉ truy cập trong mạng nội bộ/VPN, không quét mã độc · c) chỉ nội bộ/VPN + ClamAV | a — chấm công web/GPS (US-19) cần dùng ngoài văn phòng | | |

## Scope & assets
| Asset | Sensitivity | Where |
|---|---|---|

## Data-flow diagram (trust boundaries)
```mermaid
flowchart LR
  user([User / browser])
  subgraph internet[Internet — untrusted]
    user
  end
  subgraph edge[Edge — TLS, WAF]
    lb[Load balancer]
  end
  subgraph app[App zone]
    api[API]
  end
  subgraph data[Data zone]
    db[(Database)]
  end
  ext[[Third-party API]]
  user -- HTTPS --> lb --> api --> db
  api -- HTTPS --> ext
```

## STRIDE
| ID | Element / flow | Threat (S/T/R/I/D/E) | Likelihood | Impact | Risk | Control | Status / owner |
|---|---|---|---|---|---|---|---|
| T-01 | api ← user | S: credential stuffing | M | H | High | rate limit + lockout + MFA for admins | planned |

## Abuse cases
-

## Accepted risks (named human + date required)
| ID | Risk | Why accepted | Who | Date | Review by |
|---|---|---|---|---|---|
