---
id: UC-08
title: Gửi đơn và theo dõi
status: draft               # draft | reviewed | approved
actors: Nhân viên
priority: Must              # MoSCoW
stories: [US-13]
rules: [BR-10, BR-11, BR-13, BR-17]
updated: 2026-12-08
---
# UC-08 Gửi đơn và theo dõi

| Field | Content |
|---|---|
| Goal | Gửi đơn nhanh và biết đơn đang ở đâu (G2) |
| Primary actor | Nhân viên |
| Secondary actors / systems | Người duyệt, dịch vụ email |
| Trigger | Nhân viên cần nghỉ, giải trình, làm thêm giờ, công tác… |
| Pre-conditions | Nhân viên đăng nhập; loại đơn đang kích hoạt |
| Post-conditions (success) | Đơn ở trạng thái Chờ duyệt và người duyệt đầu tiên được báo |
| Post-conditions (failure) | Đơn không được tạo |
| Business rules | BR-10, BR-11, BR-13, BR-17 |
| Frequency / volume | Hằng ngày |

## Main flow
1. Nhân viên chọn loại đơn
2. Nhập các trường của đơn, đính kèm file nếu cần
3. Hệ thống kiểm tra (quỹ phép, kỳ công đã chốt) và xác định chuỗi người duyệt
4. Hệ thống lưu đơn, báo người duyệt đầu tiên
5. Nhân viên theo dõi trạng thái từng bước

## Alternative flows
- A1: nhân viên huỷ đơn chưa duyệt xong
- A2: yêu cầu huỷ đơn đã duyệt → đi lại luồng duyệt

## Exception flows
- E1 (bước 3): vượt quỹ phép → không cho gửi (FR-25)
- E2 (bước 3): ngày của đơn thuộc kỳ công đã chốt → không cho gửi, báo liên hệ HR

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Nhân viên chọn loại đơn"]
  s --> n1
  n2["2. Nhập các trường của đơn, đính kèm file nếu cần"]
  n1 --> n2
  n3["3. Hệ thống kiểm tra (quỹ phép, kỳ công đã chốt) và xác định chuỗi người duyệt"]
  n2 --> n3
  n4["4. Hệ thống lưu đơn, báo người duyệt đầu tiên"]
  n3 --> n4
  n5["5. Nhân viên theo dõi trạng thái từng bước"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): vượt quỹ phép → không cho gửi (FR-25)"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Nhân viên
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Nhân viên chọn loại đơn
  U->>FE: Nhập các trường của đơn, đính kèm file nếu cần
  U->>FE: Hệ thống kiểm tra (quỹ phép, kỳ công đã chốt) và xác định chuỗi người duyệt
  U->>FE: Hệ thống lưu đơn, báo người duyệt đầu tiên
  U->>FE: Nhân viên theo dõi trạng thái từng bước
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
