---
id: UC-29
title: Bảng tổng quan HR
status: draft               # draft | reviewed | approved
actors: HR, Lãnh đạo, Quản lý
priority: Must              # MoSCoW
milestone: M2
stories: [US-48]
rules: [BR-38]
updated: 2026-12-08
---
# UC-29 Bảng tổng quan HR

| Field | Content |
|---|---|
| Goal | Nhìn nhanh tình hình nhân sự trong phạm vi quản lý (G9, mốc M2) |
| Primary actor | HR |
| Secondary actors / systems | Lãnh đạo, Quản lý |
| Trigger | Mở trang chủ HR |
| Pre-conditions | Có quyền xem tổng quan |
| Post-conditions (success) | Thấy các chỉ số trong phạm vi |
| Post-conditions (failure) | — |
| Business rules | BR-38 |
| Frequency / volume | Hằng ngày |

## Main flow
1. Người dùng mở Tổng quan
2. Hệ thống tính chỉ số trong phạm vi quyền
3. Người dùng bấm vào chỉ số để xem danh sách chi tiết

## Alternative flows
- A1: lọc theo công ty/đơn vị trong phạm vi

## Exception flows
- E1: không có dữ liệu → trạng thái rỗng

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người dùng mở Tổng quan"]
  s --> n1
  n2["2. Hệ thống tính chỉ số trong phạm vi quyền"]
  n1 --> n2
  n3["3. Người dùng bấm vào chỉ số để xem danh sách chi tiết"]
  n2 --> n3
  z([Kết thúc])
  n3 --> z
  n3 -. ngoại lệ .-> e1["E1: không có dữ liệu → trạng thái rỗng"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người dùng mở Tổng quan
  U->>FE: Hệ thống tính chỉ số trong phạm vi quyền
  U->>FE: Người dùng bấm vào chỉ số để xem danh sách chi tiết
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
