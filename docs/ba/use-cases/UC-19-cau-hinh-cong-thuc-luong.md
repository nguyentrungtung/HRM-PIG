---
id: UC-19
title: Cấu hình công thức lương
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
milestone: M2
stories: [US-30, US-31, US-32]
rules: [BR-26, BR-27, BR-28]
updated: 2026-12-08
---
# UC-19 Cấu hình công thức lương

| Field | Content |
|---|---|
| Goal | Đổi cách tính lương không cần sửa code (G4, mốc M2) |
| Primary actor | HR |
| Secondary actors / systems | — |
| Trigger | Đầu năm hoặc khi đổi chính sách lương |
| Pre-conditions | HR có quyền cấu hình lương |
| Post-conditions (success) | Bảng công thức phiên bản mới dùng cho kỳ sau |
| Post-conditions (failure) | Phiên bản cũ giữ nguyên |
| Business rules | BR-26, BR-27, BR-28 |
| Frequency / volume | Vài lần/năm |

## Main flow
1. HR mở Bảng công thức lương của công ty
2. Thêm/sửa khoản: tên, loại, công thức
3. Hệ thống kiểm tra cú pháp, biến, tham chiếu vòng
4. HR chạy thử cho một nhân viên và một kỳ
5. Lưu thành phiên bản mới

## Alternative flows
- A1: cập nhật bảng bảo hiểm/thuế với ngày hiệu lực mới
- A2: chỉnh hệ số làm thêm giờ

## Exception flows
- E1 (bước 3): công thức lỗi hoặc tham chiếu vòng → chỉ ra khoản và vị trí lỗi

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR mở Bảng công thức lương của công ty"]
  s --> n1
  n2["2. Thêm/sửa khoản: tên, loại, công thức"]
  n1 --> n2
  n3["3. Hệ thống kiểm tra cú pháp, biến, tham chiếu vòng"]
  n2 --> n3
  n4["4. HR chạy thử cho một nhân viên và một kỳ"]
  n3 --> n4
  n5["5. Lưu thành phiên bản mới"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): công thức lỗi hoặc tham chiếu vòng → chỉ ra khoản và vị trí lỗi"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR mở Bảng công thức lương của công ty
  U->>FE: Thêm/sửa khoản: tên, loại, công thức
  U->>FE: Hệ thống kiểm tra cú pháp, biến, tham chiếu vòng
  U->>FE: HR chạy thử cho một nhân viên và một kỳ
  U->>FE: Lưu thành phiên bản mới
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
