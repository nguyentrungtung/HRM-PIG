---
id: UC-21
title: Xem phiếu lương
status: draft               # draft | reviewed | approved
actors: Nhân viên
priority: Must              # MoSCoW
milestone: M2
stories: [US-36]
rules: [BR-30]
updated: 2026-12-08
---
# UC-21 Xem phiếu lương

| Field | Content |
|---|---|
| Goal | Nhân viên biết chi tiết thu nhập và khấu trừ (G4, mốc M2) |
| Primary actor | Nhân viên |
| Secondary actors / systems | Dịch vụ email |
| Trigger | Kỳ lương được chốt |
| Pre-conditions | Đăng nhập |
| Post-conditions (success) | Thấy phiếu lương các kỳ đã chốt |
| Post-conditions (failure) | — |
| Business rules | BR-30 |
| Frequency / volume | Mỗi tháng |

## Main flow
1. Nhân viên nhận email/thông báo "Đã có phiếu lương"
2. Mở Phiếu lương trong ứng dụng
3. Xem chi tiết từng khoản, công, khấu trừ, thực lĩnh

## Alternative flows
- A1: tải phiếu lương PDF

## Exception flows
- E1: mở phiếu của người khác → "Không có quyền"

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Nhân viên nhận email/thông báo 'Đã có phiếu lương'"]
  s --> n1
  n2["2. Mở Phiếu lương trong ứng dụng"]
  n1 --> n2
  n3["3. Xem chi tiết từng khoản, công, khấu trừ, thực lĩnh"]
  n2 --> n3
  z([Kết thúc])
  n3 --> z
  n3 -. ngoại lệ .-> e1["E1: mở phiếu của người khác → 'Không có quyền'"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Nhân viên
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Nhân viên nhận email/thông báo 'Đã có phiếu lương'
  U->>FE: Mở Phiếu lương trong ứng dụng
  U->>FE: Xem chi tiết từng khoản, công, khấu trừ, thực lĩnh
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
