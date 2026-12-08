---
id: UC-13
title: Nhập file máy chấm công
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
stories: [US-21]
rules: [BR-16, BR-17]
updated: 2026-12-08
---
# UC-13 Nhập file máy chấm công

| Field | Content |
|---|---|
| Goal | Đưa dữ liệu máy chấm công vào hệ thống (G3) |
| Primary actor | HR |
| Secondary actors / systems | — |
| Trigger | Định kỳ (hằng ngày/tuần) |
| Pre-conditions | Đã khai báo cột của file máy chấm công; nhân viên có mã chấm công |
| Post-conditions (success) | Lượt chấm công được ghi; các dòng không ghép được được báo |
| Post-conditions (failure) | Không ghi lượt nào |
| Business rules | BR-16, BR-17 |
| Frequency / volume | Hằng ngày/tuần; file đến vài chục nghìn dòng |

## Main flow
1. HR khai báo một lần: cột mã chấm công, cột thời điểm, định dạng ngày giờ
2. HR tải file Excel/CSV
3. Hệ thống ghép mã chấm công với nhân viên, bỏ dòng trùng đã có
4. Ghi lượt chấm công, báo số dòng đã ghi và danh sách dòng lỗi

## Alternative flows
- A1: file lớn → chạy nền, báo khi xong

## Exception flows
- E1 (bước 3): mã chấm công không khớp nhân viên → đưa vào danh sách lỗi, các dòng khác vẫn ghi
- E2: thời điểm thuộc kỳ đã chốt → dòng đó vào danh sách lỗi

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR khai báo một lần: cột mã chấm công, cột thời điểm, định dạng ngày giờ"]
  s --> n1
  n2["2. HR tải file Excel/CSV"]
  n1 --> n2
  n3["3. Hệ thống ghép mã chấm công với nhân viên, bỏ dòng trùng đã có"]
  n2 --> n3
  n4["4. Ghi lượt chấm công, báo số dòng đã ghi và danh sách dòng lỗi"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): mã chấm công không khớp nhân viên → đưa vào danh sách lỗi, các dòng khác vẫn ghi"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR khai báo một lần: cột mã chấm công, cột thời điểm, định dạng ngày giờ
  U->>FE: HR tải file Excel/CSV
  U->>FE: Hệ thống ghép mã chấm công với nhân viên, bỏ dòng trùng đã có
  U->>FE: Ghi lượt chấm công, báo số dòng đã ghi và danh sách dòng lỗi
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
