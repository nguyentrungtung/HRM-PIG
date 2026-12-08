---
id: UC-23
title: Cấp phát và thu hồi tài sản
status: draft               # draft | reviewed | approved
actors: HR, Nhân viên
priority: Must              # MoSCoW
milestone: M2
stories: [US-39]
rules: [BR-31]
updated: 2026-12-08
---
# UC-23 Cấp phát và thu hồi tài sản

| Field | Content |
|---|---|
| Goal | Theo dõi ai đang giữ tài sản nào, có biên bản (G5, mốc M2) |
| Primary actor | HR (hành chính) |
| Secondary actors / systems | Nhân viên |
| Trigger | Nhân viên mới, đổi thiết bị, nghỉ việc |
| Pre-conditions | Tài sản Trong kho (cấp phát) hoặc Đang cấp phát (thu hồi) |
| Post-conditions (success) | Có biên bản, trạng thái đúng |
| Post-conditions (failure) | Không đổi |
| Business rules | BR-31 |
| Frequency / volume | Hằng tuần |

## Main flow
1. HR chọn tài sản và nhân viên, nhập tình trạng, ghi chú
2. Hệ thống tạo biên bản cấp phát
3. Nhân viên xác nhận đã nhận trên ứng dụng
4. Khi thu hồi: HR ghi tình trạng, tạo biên bản thu hồi

## Alternative flows
- A1: nhân viên xem danh sách tài sản mình đang giữ

## Exception flows
- E1: tài sản không ở trạng thái Trong kho → không cho cấp phát

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR chọn tài sản và nhân viên, nhập tình trạng, ghi chú"]
  s --> n1
  n2["2. Hệ thống tạo biên bản cấp phát"]
  n1 --> n2
  n3["3. Nhân viên xác nhận đã nhận trên ứng dụng"]
  n2 --> n3
  n4["4. Khi thu hồi: HR ghi tình trạng, tạo biên bản thu hồi"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1: tài sản không ở trạng thái Trong kho → không cho cấp phát"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR (hành chính)
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR chọn tài sản và nhân viên, nhập tình trạng, ghi chú
  U->>FE: Hệ thống tạo biên bản cấp phát
  U->>FE: Nhân viên xác nhận đã nhận trên ứng dụng
  U->>FE: Khi thu hồi: HR ghi tình trạng, tạo biên bản thu hồi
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
