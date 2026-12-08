---
id: UC-10
title: Đăng thông báo nội bộ
status: draft               # draft | reviewed | approved
actors: HR, Nhân viên
priority: Must              # MoSCoW
stories: [US-17]
rules: [BR-19]
updated: 2026-12-08
---
# UC-10 Đăng thông báo nội bộ

| Field | Content |
|---|---|
| Goal | Truyền thông nội bộ tới đúng người (G2) |
| Primary actor | HR |
| Secondary actors / systems | Dịch vụ email, Nhân viên |
| Trigger | Có thông tin cần phổ biến |
| Pre-conditions | HR có quyền đăng thông báo |
| Post-conditions (success) | Người nhận thấy thông báo trong ứng dụng và nhận email |
| Post-conditions (failure) | Thông báo không được đăng |
| Business rules | BR-19 |
| Frequency / volume | Hằng tuần |

## Main flow
1. HR soạn tiêu đề, nội dung, đính kèm
2. Chọn người nhận theo công ty / đơn vị
3. Đăng
4. Hệ thống gửi trong ứng dụng và email (chạy nền)
5. Nhân viên xem và đánh dấu đã đọc

## Alternative flows
- A1: HR xem tỉ lệ đã đọc

## Exception flows
- E1: gửi email thất bại → thử lại tự động, thông báo trong ứng dụng vẫn có

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR soạn tiêu đề, nội dung, đính kèm"]
  s --> n1
  n2["2. Chọn người nhận theo công ty / đơn vị"]
  n1 --> n2
  n3["3. Đăng"]
  n2 --> n3
  n4["4. Hệ thống gửi trong ứng dụng và email (chạy nền)"]
  n3 --> n4
  n5["5. Nhân viên xem và đánh dấu đã đọc"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1: gửi email thất bại → thử lại tự động, thông báo trong ứng dụng vẫn có"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR soạn tiêu đề, nội dung, đính kèm
  U->>FE: Chọn người nhận theo công ty / đơn vị
  U->>FE: Đăng
  U->>FE: Hệ thống gửi trong ứng dụng và email (chạy nền)
  U->>FE: Nhân viên xem và đánh dấu đã đọc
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
