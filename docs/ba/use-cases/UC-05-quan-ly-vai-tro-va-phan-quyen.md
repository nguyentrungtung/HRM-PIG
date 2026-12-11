---
id: UC-05
title: Quản lý vai trò và phân quyền
status: draft               # draft | reviewed | approved
actors: Quản trị
priority: Must              # MoSCoW
stories: [US-08, US-09]
rules: [BR-01, BR-02, BR-03]
updated: 2026-12-11
---
# UC-05 Quản lý vai trò và phân quyền

| Field | Content |
|---|---|
| Goal | Mỗi công ty tự định nghĩa quyền mà không sửa code, vẫn đơn giản (G6) |
| Primary actor | Quản trị hệ thống |
| Secondary actors / systems | HR (nếu được giao quyền quản lý người dùng) |
| Trigger | Thêm người dùng, đổi trách nhiệm |
| Pre-conditions | Người dùng có quyền quản trị phân quyền |
| Post-conditions (success) | Người dùng chỉ thấy đúng chức năng và dữ liệu theo vai trò |
| Post-conditions (failure) | Quyền không đổi |
| Business rules | BR-01, BR-02, BR-03 |
| Frequency / volume | Vài lần/tháng |

## Main flow
1. Quản trị mở danh sách vai trò (có 4 vai trò mẫu)
2. Sửa vai trò mẫu hoặc tạo vai trò mới ở công ty đang làm việc, tích chọn quyền theo nhóm chức năng
3. Chọn phạm vi dữ liệu: bản thân / đơn vị / công ty / tập đoàn
4. Lưu vai trò
5. Tạo tài khoản người dùng, gán một vai trò ở công ty đang làm việc (kèm đơn vị nếu phạm vi đơn vị)
6. Hệ thống gửi email kích hoạt

## Alternative flows
- A1 (bước 5): khoá tài khoản người nghỉ việc → mọi phiên đăng nhập của người đó hết hiệu lực

## Exception flows
- E1 (bước 4): tên vai trò trùng → lỗi
- E2: xoá vai trò đang gán cho người dùng → từ chối, liệt kê người đang dùng

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Quản trị mở danh sách vai trò (có 4 vai trò mẫu)"]
  s --> n1
  n2["2. Sửa hoặc tạo vai trò, tích chọn quyền theo nhóm chức năng"]
  n1 --> n2
  n3["3. Chọn phạm vi dữ liệu: bản thân / đơn vị / công ty / tập đoàn"]
  n2 --> n3
  n4["4. Lưu vai trò"]
  n3 --> n4
  n5["5. Tạo tài khoản người dùng, gán một vai trò ở công ty đang làm việc"]
  n4 --> n5
  n6["6. Hệ thống gửi email kích hoạt"]
  n5 --> n6
  z([Kết thúc])
  n6 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 4): tên vai trò trùng → lỗi"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Quản trị hệ thống
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Quản trị mở danh sách vai trò (có 4 vai trò mẫu)
  U->>FE: Sửa hoặc tạo vai trò, tích chọn quyền theo nhóm chức năng
  U->>FE: Chọn phạm vi dữ liệu: bản thân / đơn vị / công ty / tập đoàn
  U->>FE: Lưu vai trò
  U->>FE: Tạo tài khoản người dùng, gán một vai trò ở công ty đang làm việc
  U->>FE: Hệ thống gửi email kích hoạt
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
