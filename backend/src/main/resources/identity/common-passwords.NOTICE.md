# common-passwords.txt

Mật khẩu phổ biến dùng để chặn khi đặt/đổi mật khẩu (BR-39, ADR-0014, TASK-023).

- Nguồn: SecLists — `Passwords/Common-Credentials/10k-most-common.txt`, `100k-most-used-passwords-NCSC.txt`,
  `xato-net-10-million-passwords-100000.txt` (https://github.com/danielmiessler/SecLists), giấy phép MIT,
  Copyright (c) 2018 Daniel Miessler.
- Xử lý (2026-12-14): gộp 3 tệp, chỉ giữ dòng ASCII in được dài 10–128 ký tự (ngắn hơn đã bị chặn bởi độ dài),
  chuyển chữ thường, bỏ trùng, bỏ dòng `$hex[...]`. Mỗi dòng một mật khẩu, không có dòng chú thích.
