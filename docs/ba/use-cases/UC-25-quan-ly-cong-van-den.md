---
id: UC-25
title: Quản lý công văn đến
status: draft               # draft | reviewed | approved
actors: Văn thư/HR, Người xử lý
priority: Must              # MoSCoW
milestone: M2
stories: [US-42]
rules: [BR-34]
updated: 2026-12-08
---
# UC-25 Quản lý công văn đến

| Field | Content |
|---|---|
| Goal | Không thất lạc, xử lý đúng hạn công văn đến (G5, mốc M2) |
| Primary actor | Văn thư (HR) |
| Secondary actors / systems | Lãnh đạo, Người xử lý |
| Trigger | Nhận công văn |
| Pre-conditions | Có quyền văn thư |
| Post-conditions (success) | Công văn có số đến, có người xử lý, có trạng thái |
| Post-conditions (failure) | Không đăng ký |
| Business rules | BR-34 |
| Frequency / volume | Hằng ngày |

## Main flow
1. Văn thư đăng ký công văn đến, đính kèm bản scan
2. Hệ thống cấp số đến
3. Lãnh đạo/văn thư chuyển xử lý kèm ý kiến và hạn
4. Người xử lý cập nhật kết quả, hoàn thành

## Alternative flows
- A1: tìm công văn theo số, ngày, nơi gửi, trích yếu

## Exception flows
- E1: quá hạn xử lý → nhắc người xử lý

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Văn thư đăng ký công văn đến, đính kèm bản scan"]
  s --> n1
  n2["2. Hệ thống cấp số đến"]
  n1 --> n2
  n3["3. Lãnh đạo/văn thư chuyển xử lý kèm ý kiến và hạn"]
  n2 --> n3
  n4["4. Người xử lý cập nhật kết quả, hoàn thành"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1: quá hạn xử lý → nhắc người xử lý"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Văn thư (HR)
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Văn thư đăng ký công văn đến, đính kèm bản scan
  U->>FE: Hệ thống cấp số đến
  U->>FE: Lãnh đạo/văn thư chuyển xử lý kèm ý kiến và hạn
  U->>FE: Người xử lý cập nhật kết quả, hoàn thành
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
