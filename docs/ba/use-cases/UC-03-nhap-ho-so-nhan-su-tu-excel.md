---
id: UC-03
title: Nhập hồ sơ nhân sự từ Excel
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
stories: [US-06]
rules: [BR-04, BR-07, BR-08]
updated: 2026-12-08
---
# UC-03 Nhập hồ sơ nhân sự từ Excel

| Field | Content |
|---|---|
| Goal | Số hoá nhanh toàn bộ hồ sơ hiện có (G1) |
| Primary actor | HR |
| Secondary actors / systems | — |
| Trigger | Đưa hệ thống vào dùng hoặc tiếp nhận nhiều nhân sự |
| Pre-conditions | HR có quyền tạo hồ sơ trong công ty; dùng file mẫu của hệ thống |
| Post-conditions (success) | Toàn bộ dòng trong file được tạo hồ sơ |
| Post-conditions (failure) | Không dòng nào được nhập; HR nhận báo cáo lỗi |
| Business rules | BR-04, BR-07, BR-08 |
| Frequency / volume | Vài lần khi triển khai; file ≤ 5.000 dòng |

## Main flow
1. HR tải file mẫu
2. HR điền dữ liệu và tải file lên
3. Hệ thống kiểm tra toàn bộ file
4. Mọi dòng hợp lệ → hệ thống tạo hồ sơ và báo số dòng đã nhập

## Alternative flows
- A1 (bước 3): file lớn → xử lý nền, HR thấy tiến độ và nhận thông báo khi xong

## Exception flows
- E1 (bước 3): có dòng lỗi → không nhập dòng nào, trả báo cáo lỗi theo dòng/cột (FR-08)
- E2 (bước 2): sai định dạng file hoặc sai cột mẫu → từ chối ngay

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR tải file mẫu"]
  s --> n1
  n2["2. HR điền dữ liệu và tải file lên"]
  n1 --> n2
  n3["3. Hệ thống kiểm tra toàn bộ file"]
  n2 --> n3
  n4["4. Mọi dòng hợp lệ → hệ thống tạo hồ sơ và báo số dòng đã nhập"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): có dòng lỗi → không nhập dòng nào, trả báo cáo lỗi theo dòng/cột (FR-08)"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR tải file mẫu
  U->>FE: HR điền dữ liệu và tải file lên
  U->>FE: Hệ thống kiểm tra toàn bộ file
  U->>FE: Mọi dòng hợp lệ → hệ thống tạo hồ sơ và báo số dòng đã nhập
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
