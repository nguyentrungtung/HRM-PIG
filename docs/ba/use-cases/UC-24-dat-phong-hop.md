---
id: UC-24
title: Đặt phòng họp
status: draft               # draft | reviewed | approved
actors: Nhân viên, Người duyệt phòng
priority: Must              # MoSCoW
milestone: M2
stories: [US-40, US-41]
rules: [BR-33, BR-36]
updated: 2026-12-08
---
# UC-24 Đặt phòng họp

| Field | Content |
|---|---|
| Goal | Đặt phòng không trùng, mời đúng người (G5, mốc M2) |
| Primary actor | Nhân viên |
| Secondary actors / systems | Người duyệt (phòng cần duyệt) |
| Trigger | Cần tổ chức cuộc họp |
| Pre-conditions | Đăng nhập; phòng đang dùng |
| Post-conditions (success) | Lượt đặt được xác nhận và hiện trên lịch người tham dự |
| Post-conditions (failure) | Không đặt được, có gợi ý giờ trống |
| Business rules | BR-33, BR-36 |
| Frequency / volume | Hằng ngày |

## Main flow
1. Nhân viên mở lịch phòng họp
2. Chọn phòng và khung giờ trống
3. Nhập tiêu đề, người tham dự
4. Hệ thống kiểm tra trùng và lưu
5. Người tham dự thấy sự kiện trên lịch và được nhắc

## Alternative flows
- A1: phòng cần duyệt → lượt đặt chờ duyệt, vẫn giữ chỗ
- A2: đổi giờ hoặc huỷ

## Exception flows
- E1 (bước 4): trùng giờ → từ chối, gợi ý giờ trống

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Nhân viên mở lịch phòng họp"]
  s --> n1
  n2["2. Chọn phòng và khung giờ trống"]
  n1 --> n2
  n3["3. Nhập tiêu đề, người tham dự"]
  n2 --> n3
  n4["4. Hệ thống kiểm tra trùng và lưu"]
  n3 --> n4
  n5["5. Người tham dự thấy sự kiện trên lịch và được nhắc"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 4): trùng giờ → từ chối, gợi ý giờ trống"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Nhân viên
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Nhân viên mở lịch phòng họp
  U->>FE: Chọn phòng và khung giờ trống
  U->>FE: Nhập tiêu đề, người tham dự
  U->>FE: Hệ thống kiểm tra trùng và lưu
  U->>FE: Người tham dự thấy sự kiện trên lịch và được nhắc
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
