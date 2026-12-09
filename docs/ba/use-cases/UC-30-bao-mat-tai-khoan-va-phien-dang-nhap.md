---
id: UC-30
title: Bảo mật tài khoản và phiên đăng nhập
status: draft               # draft | reviewed | approved
actors: Mọi người dùng; Quản trị
priority: Must              # MoSCoW
stories: [US-49, US-50]
rules: [BR-39, BR-40, BR-41]
updated: 2026-12-09
---
# UC-30 Bảo mật tài khoản và phiên đăng nhập

| Field | Content |
|---|---|
| Goal | Giữ tài khoản an toàn khi chưa có MFA (G6, rủi ro R-01) |
| Primary actor | Người dùng |
| Secondary actors / systems | Dịch vụ email; module nhân sự (ngày nghỉ việc) |
| Trigger | Người dùng mở "Tài khoản của tôi"; đăng nhập từ thiết bị mới; ngày nghỉ việc có hiệu lực kết thúc |
| Pre-conditions | Đã đăng nhập (trừ luồng tự khoá) |
| Post-conditions (success) | Mật khẩu/phiên được cập nhật; người dùng được cảnh báo khi có đăng nhập lạ |
| Post-conditions (failure) | Giữ nguyên mật khẩu/phiên, báo lỗi |
| Business rules | BR-39, BR-40, BR-41 |
| Frequency / volume | Thấp; cảnh báo theo lượt đăng nhập |

## Main flow
1. Người dùng mở "Tài khoản của tôi"
2. Người dùng nhập mật khẩu hiện tại và mật khẩu mới
3. Hệ thống kiểm mật khẩu mới theo BR-39
4. Hệ thống lưu mật khẩu và kết thúc mọi phiên khác

## Alternative flows
- A1: xem danh sách phiên đang hoạt động → chọn "Đăng xuất" một phiên từ xa
- A2: đăng nhập thành công từ thiết bị chưa từng dùng → hệ thống gửi email cảnh báo (BR-40)
- A3: quản trị thu hồi mọi phiên của một tài khoản
- A4: ngày nghỉ việc có hiệu lực kết thúc → hệ thống tự khoá tài khoản, xoá mọi phiên (BR-41)

## Exception flows
- E1 (bước 2): mật khẩu hiện tại sai → báo lỗi, không đổi
- E2 (bước 3): mật khẩu mới không đạt BR-39 → báo lý do cụ thể

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người dùng mở "Tài khoản của tôi""]
  s --> n1
  n2["2. Người dùng nhập mật khẩu hiện tại và mật khẩu mới"]
  n1 --> n2
  n3["3. Hệ thống kiểm mật khẩu mới theo BR-39"]
  n2 --> n3
  n4["4. Hệ thống lưu mật khẩu và kết thúc mọi phiên khác"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n4 -. ngoại lệ .-> e1["E1 (bước 2): mật khẩu hiện tại sai → báo lỗi, không đổi"]
  n4 -. ngoại lệ .-> e2["E2 (bước 3): mật khẩu mới không đạt BR-39 → báo lý do cụ thể"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Người dùng
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người dùng mở "Tài khoản của tôi"
  FE->>BE: gửi yêu cầu
  U->>FE: Người dùng nhập mật khẩu hiện tại và mật khẩu mới
  FE->>BE: gửi yêu cầu
  BE-->>FE: Hệ thống kiểm mật khẩu mới theo BR-39
  BE-->>FE: Hệ thống lưu mật khẩu và kết thúc mọi phiên khác
```
