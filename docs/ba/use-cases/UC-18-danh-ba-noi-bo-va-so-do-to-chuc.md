---
id: UC-18
title: Danh bạ nội bộ và sơ đồ tổ chức
status: draft               # draft | reviewed | approved
actors: Mọi người dùng
priority: Must              # MoSCoW
milestone: M1
stories: [US-28, US-29]
rules: [BR-25]
updated: 2026-12-08
---
# UC-18 Danh bạ nội bộ và sơ đồ tổ chức

| Field | Content |
|---|---|
| Goal | Tìm đồng nghiệp và hiểu cơ cấu tổ chức (G9, mốc M1) |
| Primary actor | Người dùng |
| Secondary actors / systems | — |
| Trigger | Cần liên hệ hoặc tra cứu tổ chức |
| Pre-conditions | Đăng nhập |
| Post-conditions (success) | Thấy thông tin liên hệ công việc |
| Post-conditions (failure) | — |
| Business rules | BR-25 |
| Frequency / volume | Hằng ngày |

## Main flow
1. Người dùng mở Danh bạ
2. Tìm theo tên, đơn vị, chức danh
3. Xem thẻ liên hệ
4. Chuyển sang Sơ đồ tổ chức dạng cây, bấm vào đơn vị để xem thành viên

## Alternative flows
- A1: xuất danh bạ đơn vị ra Excel (người có quyền)

## Exception flows
- E1: tìm không thấy → trạng thái rỗng kèm gợi ý

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người dùng mở Danh bạ"]
  s --> n1
  n2["2. Tìm theo tên, đơn vị, chức danh"]
  n1 --> n2
  n3["3. Xem thẻ liên hệ"]
  n2 --> n3
  n4["4. Chuyển sang Sơ đồ tổ chức dạng cây, bấm vào đơn vị để xem thành viên"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1: tìm không thấy → trạng thái rỗng kèm gợi ý"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Người dùng
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người dùng mở Danh bạ
  U->>FE: Tìm theo tên, đơn vị, chức danh
  U->>FE: Xem thẻ liên hệ
  U->>FE: Chuyển sang Sơ đồ tổ chức dạng cây, bấm vào đơn vị để xem thành viên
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
