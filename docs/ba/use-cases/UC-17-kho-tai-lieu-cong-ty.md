---
id: UC-17
title: Kho tài liệu công ty
status: draft               # draft | reviewed | approved
actors: HR, Nhân viên
priority: Must              # MoSCoW
milestone: M1
stories: [US-26, US-27]
rules: [BR-22, BR-24]
updated: 2026-12-08
---
# UC-17 Kho tài liệu công ty

| Field | Content |
|---|---|
| Goal | Lưu quy chế, biểu mẫu, quyết định tập trung, đúng người được xem (G7, mốc M1) |
| Primary actor | HR |
| Secondary actors / systems | Nhân viên |
| Trigger | Ban hành tài liệu mới hoặc sửa đổi |
| Pre-conditions | Người dùng có quyền Quản lý hoặc Tải lên ở thư mục |
| Post-conditions (success) | Tài liệu nằm đúng thư mục, đúng quyền, có phiên bản |
| Post-conditions (failure) | Không đổi |
| Business rules | BR-22, BR-24 |
| Frequency / volume | Hằng tuần |

## Main flow
1. HR tạo thư mục và đặt quyền theo vai trò/đơn vị
2. Tải tài liệu lên thư mục
3. Hệ thống tạo phiên bản mới nếu trùng tên
4. Nhân viên tìm, xem trước, tải tài liệu được phép

## Alternative flows
- A1: khôi phục một phiên bản cũ
- A2: xoá vào thùng rác, khôi phục trong 30 ngày

## Exception flows
- E1: người không có quyền mở đường dẫn tài liệu → "Không có quyền"
- E2: file sai định dạng/dung lượng → từ chối

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR tạo thư mục và đặt quyền theo vai trò/đơn vị"]
  s --> n1
  n2["2. Tải tài liệu lên thư mục"]
  n1 --> n2
  n3["3. Hệ thống tạo phiên bản mới nếu trùng tên"]
  n2 --> n3
  n4["4. Nhân viên tìm, xem trước, tải tài liệu được phép"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1: người không có quyền mở đường dẫn tài liệu → 'Không có quyền'"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR tạo thư mục và đặt quyền theo vai trò/đơn vị
  U->>FE: Tải tài liệu lên thư mục
  U->>FE: Hệ thống tạo phiên bản mới nếu trùng tên
  U->>FE: Nhân viên tìm, xem trước, tải tài liệu được phép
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
