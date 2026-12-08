---
id: UC-04
title: Quản lý hợp đồng lao động
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
stories: [US-07]
rules: [BR-06, BR-19]
updated: 2026-12-08
---
# UC-04 Quản lý hợp đồng lao động

| Field | Content |
|---|---|
| Goal | Theo dõi hợp đồng và không bỏ sót hợp đồng hết hạn (G1) |
| Primary actor | HR |
| Secondary actors / systems | Hệ thống thông báo |
| Trigger | Ký mới, gia hạn, chấm dứt hợp đồng |
| Pre-conditions | Hồ sơ nhân viên đã có |
| Post-conditions (success) | Hợp đồng hiệu lực đúng; cảnh báo hết hạn đúng hạn |
| Post-conditions (failure) | Hợp đồng không lưu |
| Business rules | BR-06, BR-19 |
| Frequency / volume | Hằng tuần |

## Main flow
1. HR mở hồ sơ nhân viên, tab hợp đồng
2. Thêm hợp đồng: loại, số, ngày bắt đầu, ngày kết thúc, file scan
3. Hệ thống kiểm tra không chồng ngày và lưu
4. Hằng ngày hệ thống quét hợp đồng còn ≤ 30 ngày và báo HR

## Alternative flows
- A1: chấm dứt hợp đồng sớm → nhập ngày chấm dứt và lý do

## Exception flows
- E1 (bước 3): chồng ngày với hợp đồng đang hiệu lực → từ chối (FR-10)
- E2 (bước 2): hợp đồng có thời hạn thiếu ngày kết thúc → lỗi tại trường

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR mở hồ sơ nhân viên, tab hợp đồng"]
  s --> n1
  n2["2. Thêm hợp đồng: loại, số, ngày bắt đầu, ngày kết thúc, file scan"]
  n1 --> n2
  n3["3. Hệ thống kiểm tra không chồng ngày và lưu"]
  n2 --> n3
  n4["4. Hằng ngày hệ thống quét hợp đồng còn ≤ 30 ngày và báo HR"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): chồng ngày với hợp đồng đang hiệu lực → từ chối (FR-10)"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR mở hồ sơ nhân viên, tab hợp đồng
  U->>FE: Thêm hợp đồng: loại, số, ngày bắt đầu, ngày kết thúc, file scan
  U->>FE: Hệ thống kiểm tra không chồng ngày và lưu
  U->>FE: Hằng ngày hệ thống quét hợp đồng còn ≤ 30 ngày và báo HR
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
