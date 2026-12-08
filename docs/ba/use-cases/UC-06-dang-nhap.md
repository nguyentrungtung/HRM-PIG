---
id: UC-06
title: Đăng nhập
status: draft               # draft | reviewed | approved
actors: Mọi người dùng
priority: Must              # MoSCoW
stories: [US-10]
rules: [BR-02]
updated: 2026-12-08
---
# UC-06 Đăng nhập

| Field | Content |
|---|---|
| Goal | Vào hệ thống an toàn bằng tài khoản riêng (G6) |
| Primary actor | Người dùng |
| Secondary actors / systems | Dịch vụ email |
| Trigger | Người dùng mở hệ thống |
| Pre-conditions | Tài khoản đã kích hoạt |
| Post-conditions (success) | Người dùng vào trang chủ theo quyền |
| Post-conditions (failure) | Ở lại trang đăng nhập, thông báo lỗi chung |
| Business rules | BR-02 |
| Frequency / volume | Hằng ngày; ≤ 500 đồng thời |

## Main flow
1. Người dùng nhập email và mật khẩu
2. Hệ thống xác thực
3. Hệ thống mở trang chủ theo vai trò

## Alternative flows
- A1: quên mật khẩu → nhập email, nhận liên kết đặt lại qua email
- A2: đăng xuất → kết thúc phiên

## Exception flows
- E1 (bước 2): sai thông tin → thông báo chung không tiết lộ email có tồn tại
- E2: sai 5 lần liên tiếp → khoá 15 phút (FR-16)

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người dùng nhập email và mật khẩu"]
  s --> n1
  n2["2. Hệ thống xác thực"]
  n1 --> n2
  n3["3. Hệ thống mở trang chủ theo vai trò"]
  n2 --> n3
  z([Kết thúc])
  n3 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 2): sai thông tin → thông báo chung không tiết lộ email có tồn tại"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Người dùng
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người dùng nhập email và mật khẩu
  U->>FE: Hệ thống xác thực
  U->>FE: Hệ thống mở trang chủ theo vai trò
  FE->>BE: gửi yêu cầu
  alt hợp lệ
    BE-->>FE: kết quả thành công
  else lỗi nghiệp vụ hoặc không đủ quyền
    BE-->>FE: lỗi kèm lý do
  end
  FE-->>U: hiển thị kết quả
```

## Open questions
- none (chi tiết kỹ thuật: kit-sa)
