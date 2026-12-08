---
id: UC-02
title: Quản lý hồ sơ nhân sự
status: draft               # draft | reviewed | approved
actors: HR, Nhân viên
priority: Must              # MoSCoW
stories: [US-02, US-03, US-04, US-05]
rules: [BR-03, BR-04, BR-05, BR-07, BR-20, BR-21]
updated: 2026-12-08
---
# UC-02 Quản lý hồ sơ nhân sự

| Field | Content |
|---|---|
| Goal | Lưu và tra cứu hồ sơ nhân sự đầy đủ, đúng phạm vi quyền (G1) |
| Primary actor | HR |
| Secondary actors / systems | Nhân viên (xem hồ sơ của mình) |
| Trigger | Tuyển mới, thay đổi thông tin, điều chuyển |
| Pre-conditions | HR có quyền với công ty/đơn vị của hồ sơ |
| Post-conditions (success) | Hồ sơ lưu đúng, có mã nhân viên, lịch sử thay đổi được ghi nhật ký |
| Post-conditions (failure) | Hồ sơ không đổi, lỗi hiển thị theo trường |
| Business rules | BR-03, BR-04, BR-05, BR-07, BR-20, BR-21 |
| Frequency / volume | Hằng ngày; ≤ 5.000 hồ sơ |

## Main flow
1. HR mở danh sách nhân sự (lọc theo đơn vị, trạng thái)
2. Bấm thêm mới hoặc chọn hồ sơ
3. Nhập/sửa thông tin chung, giấy tờ, trường tuỳ chỉnh
4. Hệ thống kiểm tra bắt buộc và duy nhất, sinh mã nhân viên khi tạo mới
5. Hệ thống lưu và ghi nhật ký thay đổi

## Alternative flows
- A1 (bước 2): điều chuyển / kiêm nhiệm → nhập đơn vị, chức danh, ngày hiệu lực; hệ thống thêm dòng quá trình công tác
- A2: nhân viên mở "Hồ sơ của tôi" → chỉ xem

## Exception flows
- E1 (bước 4): thiếu trường bắt buộc hoặc CCCD/email trùng → lỗi tại trường
- E2: người dùng không có quyền xem dữ liệu nhạy cảm → trường nhạy cảm hiển thị dạng che

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR mở danh sách nhân sự (lọc theo đơn vị, trạng thái)"]
  s --> n1
  n2["2. Bấm thêm mới hoặc chọn hồ sơ"]
  n1 --> n2
  n3["3. Nhập/sửa thông tin chung, giấy tờ, trường tuỳ chỉnh"]
  n2 --> n3
  n4["4. Hệ thống kiểm tra bắt buộc và duy nhất, sinh mã nhân viên khi tạo mới"]
  n3 --> n4
  n5["5. Hệ thống lưu và ghi nhật ký thay đổi"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 4): thiếu trường bắt buộc hoặc CCCD/email trùng → lỗi tại trường"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR mở danh sách nhân sự (lọc theo đơn vị, trạng thái)
  U->>FE: Bấm thêm mới hoặc chọn hồ sơ
  U->>FE: Nhập/sửa thông tin chung, giấy tờ, trường tuỳ chỉnh
  U->>FE: Hệ thống kiểm tra bắt buộc và duy nhất, sinh mã nhân viên khi tạo mới
  U->>FE: Hệ thống lưu và ghi nhật ký thay đổi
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
