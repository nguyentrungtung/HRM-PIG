---
id: UC-28
title: Checklist tiếp nhận và nghỉ việc
status: draft               # draft | reviewed | approved
actors: HR, Người phụ trách việc
priority: Must              # MoSCoW
milestone: M2
stories: [US-46, US-47]
rules: [BR-37, BR-31]
updated: 2026-12-08
---
# UC-28 Checklist tiếp nhận và nghỉ việc

| Field | Content |
|---|---|
| Goal | Không bỏ sót việc khi nhân viên vào/nghỉ (G9, mốc M2) |
| Primary actor | HR |
| Secondary actors / systems | Người phụ trách (IT, hành chính, quản lý) |
| Trigger | Có nhân viên mới hoặc nhân viên nghỉ việc |
| Pre-conditions | Có mẫu checklist của công ty |
| Post-conditions (success) | Mọi việc hoàn thành hoặc được bỏ qua có lý do |
| Post-conditions (failure) | Hồ sơ nghỉ việc chưa đóng được |
| Business rules | BR-37, BR-31 |
| Frequency / volume | Theo biến động nhân sự |

## Main flow
1. HR tạo mẫu checklist tiếp nhận/nghỉ việc
2. Khi khai báo nhân viên mới/ngày nghỉ việc, hệ thống tạo checklist từ mẫu
3. Người phụ trách nhận việc, đánh dấu hoàn thành
4. Nghỉ việc: thu hồi tài sản trong danh sách
5. HR đóng checklist

## Alternative flows
- A1: HR bỏ qua một việc kèm lý do

## Exception flows
- E1 (bước 5): còn việc chưa xong → không cho đóng

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR tạo mẫu checklist tiếp nhận/nghỉ việc"]
  s --> n1
  n2["2. Khi khai báo nhân viên mới/ngày nghỉ việc, hệ thống tạo checklist từ mẫu"]
  n1 --> n2
  n3["3. Người phụ trách nhận việc, đánh dấu hoàn thành"]
  n2 --> n3
  n4["4. Nghỉ việc: thu hồi tài sản trong danh sách"]
  n3 --> n4
  n5["5. HR đóng checklist"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 5): còn việc chưa xong → không cho đóng"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR tạo mẫu checklist tiếp nhận/nghỉ việc
  U->>FE: Khi khai báo nhân viên mới/ngày nghỉ việc, hệ thống tạo checklist từ mẫu
  U->>FE: Người phụ trách nhận việc, đánh dấu hoàn thành
  U->>FE: Nghỉ việc: thu hồi tài sản trong danh sách
  U->>FE: HR đóng checklist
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
