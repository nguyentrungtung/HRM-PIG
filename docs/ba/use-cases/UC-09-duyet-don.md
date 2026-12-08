---
id: UC-09
title: Duyệt đơn
status: draft               # draft | reviewed | approved
actors: Quản lý, HR
priority: Must              # MoSCoW
stories: [US-14, US-15, US-16]
rules: [BR-10, BR-11, BR-12, BR-13, BR-17, BR-19]
updated: 2026-12-08
---
# UC-09 Duyệt đơn

| Field | Content |
|---|---|
| Goal | Duyệt đơn trong vòng 1 ngày (G2) |
| Primary actor | Người duyệt |
| Secondary actors / systems | Người được uỷ quyền, dịch vụ email |
| Trigger | Đơn tới lượt duyệt |
| Pre-conditions | Người duyệt là người được giao ở bước hiện tại |
| Post-conditions (success) | Đơn sang bước kế hoặc kết thúc; người gửi được báo |
| Post-conditions (failure) | Đơn giữ nguyên bước |
| Business rules | BR-10, BR-11, BR-12, BR-13, BR-17, BR-19 |
| Frequency / volume | Hằng ngày |

## Main flow
1. Người duyệt mở hộp "Chờ tôi duyệt"
2. Xem chi tiết đơn, lịch sử duyệt, quỹ phép người gửi
3. Bấm Duyệt hoặc Từ chối (nhập lý do)
4. Hệ thống chuyển bước hoặc kết thúc, trừ quỹ phép nếu là đơn phép năm đã duyệt xong
5. Hệ thống báo người gửi và người duyệt kế

## Alternative flows
- A1: người duyệt đặt uỷ quyền khi vắng
- A2: đơn chờ quá N giờ → hệ thống nhắc

## Exception flows
- E1 (bước 3): từ chối không có lý do → không cho gửi
- E2 (bước 4): kỳ công của ngày trong đơn đã chốt → không cho duyệt (FR-30)
- E3: hai người cùng thao tác một bước → chỉ thao tác đầu tiên có hiệu lực

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người duyệt mở hộp 'Chờ tôi duyệt'"]
  s --> n1
  n2["2. Xem chi tiết đơn, lịch sử duyệt, quỹ phép người gửi"]
  n1 --> n2
  n3["3. Bấm Duyệt hoặc Từ chối (nhập lý do)"]
  n2 --> n3
  n4["4. Hệ thống chuyển bước hoặc kết thúc, trừ quỹ phép nếu là đơn phép năm đã duyệt xong"]
  n3 --> n4
  n5["5. Hệ thống báo người gửi và người duyệt kế"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): từ chối không có lý do → không cho gửi"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Người duyệt
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người duyệt mở hộp 'Chờ tôi duyệt'
  U->>FE: Xem chi tiết đơn, lịch sử duyệt, quỹ phép người gửi
  U->>FE: Bấm Duyệt hoặc Từ chối (nhập lý do)
  U->>FE: Hệ thống chuyển bước hoặc kết thúc, trừ quỹ phép nếu là đơn phép năm đã duyệt xong
  U->>FE: Hệ thống báo người gửi và người duyệt kế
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
