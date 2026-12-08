---
id: UC-01
title: Quản lý cơ cấu tổ chức
status: draft               # draft | reviewed | approved
actors: Quản trị, HR
priority: Must              # MoSCoW
stories: [US-01]
rules: [BR-01]
updated: 2026-12-08
---
# UC-01 Quản lý cơ cấu tổ chức

| Field | Content |
|---|---|
| Goal | Dựng và duy trì cây công ty → chi nhánh → phòng ban (G1) |
| Primary actor | Quản trị hệ thống |
| Secondary actors / systems | HR (trong phạm vi công ty) |
| Trigger | Thành lập / đổi / giải thể đơn vị |
| Pre-conditions | Người dùng có quyền quản lý tổ chức |
| Post-conditions (success) | Cây tổ chức phản ánh đúng thực tế; đơn vị mới dùng được cho hồ sơ và phân quyền |
| Post-conditions (failure) | Cây không đổi |
| Business rules | BR-01 |
| Frequency / volume | Vài lần/tháng |

## Main flow
1. Người dùng mở cây tổ chức
2. Chọn đơn vị cha và bấm thêm đơn vị con
3. Nhập tên, mã, loại đơn vị, trưởng đơn vị
4. Hệ thống kiểm tra mã không trùng trong công ty và lưu
5. Cây hiển thị đơn vị mới

## Alternative flows
- A1 (bước 2): sửa tên/trưởng đơn vị hoặc kéo thả đơn vị sang đơn vị cha khác trong cùng công ty

## Exception flows
- E1 (bước 4): mã đơn vị trùng → báo lỗi tại trường mã
- E2: xoá đơn vị còn nhân viên hoặc đơn vị con → từ chối, nêu lý do (FR-02)

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người dùng mở cây tổ chức"]
  s --> n1
  n2["2. Chọn đơn vị cha và bấm thêm đơn vị con"]
  n1 --> n2
  n3["3. Nhập tên, mã, loại đơn vị, trưởng đơn vị"]
  n2 --> n3
  n4["4. Hệ thống kiểm tra mã không trùng trong công ty và lưu"]
  n3 --> n4
  n5["5. Cây hiển thị đơn vị mới"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 4): mã đơn vị trùng → báo lỗi tại trường mã"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Quản trị hệ thống
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người dùng mở cây tổ chức
  U->>FE: Chọn đơn vị cha và bấm thêm đơn vị con
  U->>FE: Nhập tên, mã, loại đơn vị, trưởng đơn vị
  U->>FE: Hệ thống kiểm tra mã không trùng trong công ty và lưu
  U->>FE: Cây hiển thị đơn vị mới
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
