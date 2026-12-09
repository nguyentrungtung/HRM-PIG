---
id: ADR-0015
title: Lưu dữ liệu nhân sự vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc, mã tái định danh mã hoá, chỉ quản trị dữ liệu xem có ghi nhật ký
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-09
task: TASK-005
---
# ADR-0015: Lưu dữ liệu nhân sự vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc, mã tái định danh mã hoá, chỉ quản trị dữ liệu xem có ghi nhật ký

## Context
Người dùng (TASK-005 câu 4, 2026-12-09) chọn lưu dữ liệu nhân sự **vĩnh viễn**; tới hạn thì "ẩn danh" nhưng phải có **mã bí mật**
để quản trị biết lại đó là ai. Về kỹ thuật đây là **bút danh hoá** (pseudonymization), không phải ẩn danh: dữ liệu vẫn là dữ liệu
cá nhân theo Luật 91/2025, vẫn phải bảo vệ như cũ. Lưu vĩnh viễn có thể trái nguyên tắc "lưu trong thời gian cần thiết" → pháp chế
cần xác nhận (rủi ro R-03).

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| Xoá/ẩn danh không đảo ngược sau thời hạn | Đúng nguyên tắc tối thiểu hoá | Không tra lại được — người dùng không muốn | Thấp |
| Bút danh hoá, bảng mã gốc **dạng rõ** trong DB, quản trị đọc thẳng từ DB | Đơn giản | Ai có quyền DB (kể cả bản sao lưu) cũng đọc được, không có nhật ký | Thấp — loại |
| **Bút danh hoá, bảng mã gốc mã hoá AES-256-GCM bằng khoá riêng, chỉ vai trò "Quản trị dữ liệu" xem qua màn hình, có lý do + ghi nhật ký** | Tra lại được; lộ DB/backup không lộ danh tính; có dấu vết | Thêm khoá phải quản lý | Thấp–trung bình |

## Decision
- **Không xoá** hồ sơ, hợp đồng, bảng công, bảng lương, giấy tờ (lưu vĩnh viễn).
- **Mốc bút danh hoá**: 10 năm sau ngày nghỉ việc (cấu hình theo công ty `privacy.pseudonymize_after_years`, mặc định 10). Job
  định kỳ (SOLUTION §7c) thay các trường định danh (họ tên, ngày sinh, CCCD, địa chỉ, điện thoại, email, STK, MST, số BHXH, ảnh)
  bằng mã `PSN-<UUIDv7 rút gọn>`; số liệu nghiệp vụ (công, lương, hợp đồng) giữ nguyên để báo cáo.
- **Mã tái định danh**: giá trị gốc chuyển sang bảng `prv_reidentification(pseudonym, employee_id, payload_enc, key_version, created_at)`,
  `payload_enc` mã hoá AES-256-GCM bằng **khoá riêng** `APP_REID_KEY` (khác khoá trường nhạy cảm). Đọc thẳng DB chỉ thấy mã và chuỗi mã hoá.
- **Tra lại danh tính**: chỉ vai trò "Quản trị dữ liệu" (quyền `privacy.reidentify`), qua màn hình, nhập lý do; mỗi lần ghi `audit_log`.
- **Giấy tờ cá nhân không bắt buộc** (scan CCCD…) của người đã nghỉ > 2 năm: giữ nhưng chỉ "Quản trị dữ liệu" xem/tải.
- Thuộc module mới hay có sẵn: đặt trong `employee` (job + bảng `prv_`) — cập nhật modules.md khi task cài đặt.

## Consequences
- Tích cực: đáp ứng "lưu vĩnh viễn + tra lại được"; lộ backup không lộ danh tính người đã nghỉ lâu.
- Tiêu cực: dung lượng tăng mãi (theo dõi ở kit-devops); mất `APP_REID_KEY` = mất khả năng tra lại → khoá phải sao lưu riêng.
- Việc tiếp theo: BA thêm story bút danh hoá + tra lại danh tính (kit-plan); pháp chế xác nhận thời hạn.

## Enforcement
Test: job bút danh hoá đúng mốc, idempotent; sau job, truy vấn DB không còn họ tên/CCCD dạng rõ của người đó; chỉ quyền
`privacy.reidentify` gọi được API tra lại; mỗi lần tra có bản ghi `audit_log` kèm lý do.
