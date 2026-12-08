---
id: UC-15
title: Xem báo cáo nhân sự hợp nhất
status: draft               # draft | reviewed | approved
actors: Lãnh đạo tập đoàn
priority: Must              # MoSCoW
stories: [US-23]
rules: [BR-01, BR-02]
updated: 2026-12-08
---
# UC-15 Xem báo cáo nhân sự hợp nhất

| Field | Content |
|---|---|
| Goal | Nắm tình hình nhân sự toàn tập đoàn (G1) |
| Primary actor | Lãnh đạo tập đoàn |
| Secondary actors / systems | HR tập đoàn |
| Trigger | Họp định kỳ |
| Pre-conditions | Người dùng có phạm vi toàn tập đoàn |
| Post-conditions (success) | Thấy số liệu đúng theo công ty và tổng |
| Post-conditions (failure) | — |
| Business rules | BR-01, BR-02 |
| Frequency / volume | Hằng tuần |

## Main flow
1. Mở báo cáo hợp nhất
2. Chọn thời điểm/kỳ
3. Hệ thống hiển thị: số nhân sự, vào/nghỉ trong kỳ, cơ cấu theo loại hợp đồng, hợp đồng sắp hết hạn — theo công ty và tổng
4. Xuất Excel

## Alternative flows
- A1: bấm vào một công ty để xem chi tiết theo đơn vị

## Exception flows
- E1: người dùng chỉ có phạm vi công ty → chỉ thấy công ty mình (FR-12)

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Mở báo cáo hợp nhất"]
  s --> n1
  n2["2. Chọn thời điểm/kỳ"]
  n1 --> n2
  n3["3. Hệ thống hiển thị: số nhân sự, vào/nghỉ trong kỳ, cơ cấu theo loại hợp đồng, hợp đồng sắp hết hạn — theo công ty và tổng"]
  n2 --> n3
  n4["4. Xuất Excel"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1: người dùng chỉ có phạm vi công ty → chỉ thấy công ty mình (FR-12)"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Lãnh đạo tập đoàn
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Mở báo cáo hợp nhất
  U->>FE: Chọn thời điểm/kỳ
  U->>FE: Hệ thống hiển thị: số nhân sự, vào/nghỉ trong kỳ, cơ cấu theo loại hợp đồng, hợp đồng sắp hết hạn — theo công ty và tổng
  U->>FE: Xuất Excel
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
