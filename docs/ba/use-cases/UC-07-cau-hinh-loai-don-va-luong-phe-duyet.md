---
id: UC-07
title: Cấu hình loại đơn và luồng phê duyệt
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
stories: [US-11, US-12]
rules: [BR-09, BR-10]
updated: 2026-12-08
---
# UC-07 Cấu hình loại đơn và luồng phê duyệt

| Field | Content |
|---|---|
| Goal | Mỗi công ty có loại đơn và luồng duyệt phù hợp mà không sửa code (G2) |
| Primary actor | HR |
| Secondary actors / systems | — |
| Trigger | Ban hành hoặc đổi quy trình |
| Pre-conditions | HR có quyền cấu hình đơn |
| Post-conditions (success) | Loại đơn dùng được ngay cho nhân viên công ty |
| Post-conditions (failure) | Cấu hình không đổi |
| Business rules | BR-09, BR-10 |
| Frequency / volume | Vài lần/quý |

## Main flow
1. HR mở danh sách loại đơn (bộ mẫu có sẵn)
2. Tạo hoặc sửa loại đơn: tên, trường của đơn (kiểu, bắt buộc)
3. Thiết kế luồng: thêm bước, chọn người duyệt theo quan hệ hoặc người cụ thể
4. Tuỳ chọn đặt điều kiện cho bước (trường, phép so sánh, giá trị)
5. Lưu và kích hoạt

## Alternative flows
- A1: ngừng dùng loại đơn đã có đơn phát sinh (không xoá)

## Exception flows
- E1 (bước 5): luồng không có bước nào → không cho kích hoạt
- E2 (bước 4): điều kiện tham chiếu trường không tồn tại → lỗi

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR mở danh sách loại đơn (bộ mẫu có sẵn)"]
  s --> n1
  n2["2. Tạo hoặc sửa loại đơn: tên, trường của đơn (kiểu, bắt buộc)"]
  n1 --> n2
  n3["3. Thiết kế luồng: thêm bước, chọn người duyệt theo quan hệ hoặc người cụ thể"]
  n2 --> n3
  n4["4. Tuỳ chọn đặt điều kiện cho bước (trường, phép so sánh, giá trị)"]
  n3 --> n4
  n5["5. Lưu và kích hoạt"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 5): luồng không có bước nào → không cho kích hoạt"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR mở danh sách loại đơn (bộ mẫu có sẵn)
  U->>FE: Tạo hoặc sửa loại đơn: tên, trường của đơn (kiểu, bắt buộc)
  U->>FE: Thiết kế luồng: thêm bước, chọn người duyệt theo quan hệ hoặc người cụ thể
  U->>FE: Tuỳ chọn đặt điều kiện cho bước (trường, phép so sánh, giá trị)
  U->>FE: Lưu và kích hoạt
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
