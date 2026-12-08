---
id: UC-14
title: Lập và chốt bảng công tháng
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
stories: [US-22]
rules: [BR-15, BR-16, BR-17]
updated: 2026-12-08
---
# UC-14 Lập và chốt bảng công tháng

| Field | Content |
|---|---|
| Goal | Có bảng công đúng làm đầu vào cho lương (G3) |
| Primary actor | HR |
| Secondary actors / systems | Nhân viên (xem bảng công của mình) |
| Trigger | Cuối kỳ công |
| Pre-conditions | Có ca, lượt chấm công, đơn đã duyệt của kỳ |
| Post-conditions (success) | Bảng công đã chốt, không bị thay đổi ngầm |
| Post-conditions (failure) | Bảng công ở trạng thái Đang lập |
| Business rules | BR-15, BR-16, BR-17 |
| Frequency / volume | Mỗi tháng/công ty |

## Main flow
1. HR chọn công ty và kỳ, bấm Lập bảng công
2. Hệ thống tính công từng ngày từng người
3. HR xem, lọc ngày thiếu dữ liệu, nhắc nhân viên giải trình
4. HR bấm Tính lại sau khi có thêm đơn
5. HR chốt bảng công

## Alternative flows
- A1: mở khoá bảng công đã chốt kèm lý do → sửa → chốt lại
- A2: xuất bảng công ra Excel

## Exception flows
- E1 (bước 5): còn đơn chờ duyệt có ngày trong kỳ → cảnh báo, HR vẫn chốt được
- E2: mở khoá không nhập lý do → không cho

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR chọn công ty và kỳ, bấm Lập bảng công"]
  s --> n1
  n2["2. Hệ thống tính công từng ngày từng người"]
  n1 --> n2
  n3["3. HR xem, lọc ngày thiếu dữ liệu, nhắc nhân viên giải trình"]
  n2 --> n3
  n4["4. HR bấm Tính lại sau khi có thêm đơn"]
  n3 --> n4
  n5["5. HR chốt bảng công"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 5): còn đơn chờ duyệt có ngày trong kỳ → cảnh báo, HR vẫn chốt được"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR chọn công ty và kỳ, bấm Lập bảng công
  U->>FE: Hệ thống tính công từng ngày từng người
  U->>FE: HR xem, lọc ngày thiếu dữ liệu, nhắc nhân viên giải trình
  U->>FE: HR bấm Tính lại sau khi có thêm đơn
  U->>FE: HR chốt bảng công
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
