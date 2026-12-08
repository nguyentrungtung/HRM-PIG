---
id: UC-26
title: Quản lý công văn đi
status: draft               # draft | reviewed | approved
actors: Người soạn, Người duyệt, Văn thư
priority: Must              # MoSCoW
milestone: M2
stories: [US-43]
rules: [BR-35, BR-10]
updated: 2026-12-08
---
# UC-26 Quản lý công văn đi

| Field | Content |
|---|---|
| Goal | Công văn đi được duyệt và cấp số đúng quy định (G5, mốc M2) |
| Primary actor | Người soạn |
| Secondary actors / systems | Người duyệt, Văn thư |
| Trigger | Cần phát hành văn bản |
| Pre-conditions | Có quyền soạn công văn |
| Post-conditions (success) | Công văn có số đi và bản scan đã ký |
| Post-conditions (failure) | Ở trạng thái dự thảo |
| Business rules | BR-35, BR-10 |
| Frequency / volume | Hằng tuần |

## Main flow
1. Người soạn tạo dự thảo, đính kèm file
2. Trình ký qua luồng duyệt
3. Được duyệt xong → hệ thống cấp số đi
4. Văn thư phát hành, đính kèm bản scan đã ký

## Alternative flows
- A1: bị từ chối → sửa dự thảo, trình lại

## Exception flows
- E1: hai công văn được duyệt cùng lúc → mỗi công văn nhận một số khác nhau, liên tiếp

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người soạn tạo dự thảo, đính kèm file"]
  s --> n1
  n2["2. Trình ký qua luồng duyệt"]
  n1 --> n2
  n3["3. Được duyệt xong → hệ thống cấp số đi"]
  n2 --> n3
  n4["4. Văn thư phát hành, đính kèm bản scan đã ký"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1: hai công văn được duyệt cùng lúc → mỗi công văn nhận một số khác nhau, liên tiếp"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Người soạn
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người soạn tạo dự thảo, đính kèm file
  U->>FE: Trình ký qua luồng duyệt
  U->>FE: Được duyệt xong → hệ thống cấp số đi
  U->>FE: Văn thư phát hành, đính kèm bản scan đã ký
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
