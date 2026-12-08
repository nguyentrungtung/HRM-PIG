---
id: UC-22
title: Quản lý danh mục tài sản và kiểm kê
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
milestone: M2
stories: [US-37, US-38]
rules: [BR-31, BR-32]
updated: 2026-12-08
---
# UC-22 Quản lý danh mục tài sản và kiểm kê

| Field | Content |
|---|---|
| Goal | Biết công ty có tài sản gì, ở đâu, tình trạng thế nào (G5, mốc M2) |
| Primary actor | HR (hành chính) |
| Secondary actors / systems | — |
| Trigger | Mua mới, thanh lý, kiểm kê định kỳ |
| Pre-conditions | HR có quyền quản lý tài sản |
| Post-conditions (success) | Danh mục và tình trạng tài sản đúng thực tế |
| Post-conditions (failure) | Không đổi |
| Business rules | BR-31, BR-32 |
| Frequency / volume | Hằng tuần; kiểm kê theo quý/năm |

## Main flow
1. HR thêm tài sản: mã, loại, tên, serial, giá trị, ngày mua, tình trạng, ảnh
2. HR mở đợt kiểm kê cho đơn vị
3. Ghi kết quả từng tài sản
4. HR chốt đợt, hệ thống cập nhật trạng thái

## Alternative flows
- A1: nhập danh mục tài sản từ Excel
- A2: thanh lý tài sản

## Exception flows
- E1: mã tài sản trùng → lỗi
- E2: thanh lý tài sản đang cấp phát → từ chối

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR thêm tài sản: mã, loại, tên, serial, giá trị, ngày mua, tình trạng, ảnh"]
  s --> n1
  n2["2. HR mở đợt kiểm kê cho đơn vị"]
  n1 --> n2
  n3["3. Ghi kết quả từng tài sản"]
  n2 --> n3
  n4["4. HR chốt đợt, hệ thống cập nhật trạng thái"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1: mã tài sản trùng → lỗi"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR (hành chính)
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR thêm tài sản: mã, loại, tên, serial, giá trị, ngày mua, tình trạng, ảnh
  U->>FE: HR mở đợt kiểm kê cho đơn vị
  U->>FE: Ghi kết quả từng tài sản
  U->>FE: HR chốt đợt, hệ thống cập nhật trạng thái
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
