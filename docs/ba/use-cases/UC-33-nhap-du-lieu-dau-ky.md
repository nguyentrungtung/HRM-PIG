---
id: UC-33
title: Nhập dữ liệu đầu kỳ
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
stories: [US-53]
rules: [BR-08, BR-44]
updated: 2026-12-09
---
# UC-33 Nhập dữ liệu đầu kỳ

| Field | Content |
|---|---|
| Goal | Bắt đầu dùng hệ thống với số liệu đang có (G1) |
| Primary actor | HR |
| Secondary actors / systems | — |
| Trigger | Go-live hoặc thêm một công ty mới vào hệ thống |
| Pre-conditions | Hồ sơ nhân sự đã có (US-06); HR có quyền "Nhập dữ liệu đầu kỳ" |
| Post-conditions (success) | Hợp đồng, quỹ phép, thông tin lương, tài sản đang cấp phát có trong hệ thống |
| Post-conditions (failure) | Không ghi gì; danh sách lỗi theo dòng |
| Business rules | BR-08, BR-44 |
| Frequency / volume | Một lần mỗi công ty, có thể nhập lại |

## Main flow
1. HR chọn loại dữ liệu đầu kỳ và tải file mẫu
2. HR điền file và tải lên
3. Hệ thống kiểm toàn bộ file theo BR-44
4. Hệ thống ghi toàn bộ dữ liệu và báo số dòng đã nhập

## Alternative flows
- A1: nhập lại cùng loại → cập nhật theo khoá, không tạo trùng

## Exception flows
- E1 (bước 3): có dòng lỗi → không ghi dòng nào, trả file lỗi theo dòng

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR chọn loại dữ liệu đầu kỳ và tải file mẫu"]
  s --> n1
  n2["2. HR điền file và tải lên"]
  n1 --> n2
  n3["3. Hệ thống kiểm toàn bộ file theo BR-44"]
  n2 --> n3
  n4["4. Hệ thống ghi toàn bộ dữ liệu và báo số dòng đã nhập"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n4 -. ngoại lệ .-> e1["E1 (bước 3): có dòng lỗi → không ghi dòng nào, trả file lỗi theo dòng"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR chọn loại dữ liệu đầu kỳ và tải file mẫu
  FE->>BE: gửi yêu cầu
  U->>FE: HR điền file và tải lên
  FE->>BE: gửi yêu cầu
  BE-->>FE: Hệ thống kiểm toàn bộ file theo BR-44
  BE-->>FE: Hệ thống ghi toàn bộ dữ liệu và báo số dòng đã nhập
```
