---
id: UC-31
title: Tra cứu nhật ký truy cập
status: draft               # draft | reviewed | approved
actors: Quản trị; Kiểm toán
priority: Should              # MoSCoW
stories: [US-51]
rules: [BR-20, BR-42]
updated: 2026-12-09
---
# UC-31 Tra cứu nhật ký truy cập

| Field | Content |
|---|---|
| Goal | Chứng minh ai đã xem/sửa dữ liệu cá nhân (G6, Luật 91/2025) |
| Primary actor | Kiểm toán |
| Secondary actors / systems | — |
| Trigger | Có yêu cầu kiểm tra hoặc khiếu nại về dữ liệu cá nhân |
| Pre-conditions | Người dùng có vai trò Quản trị hoặc Kiểm toán |
| Post-conditions (success) | Danh sách bản ghi nhật ký theo bộ lọc; việc tra cứu cũng được ghi nhật ký |
| Post-conditions (failure) | Không hiển thị dữ liệu |
| Business rules | BR-20, BR-42 |
| Frequency / volume | Thỉnh thoảng |

## Main flow
1. Kiểm toán mở "Nhật ký truy cập"
2. Kiểm toán chọn bộ lọc: người thao tác, hồ sơ, hành động, khoảng thời gian
3. Hệ thống hiển thị kết quả phân trang trong phạm vi quyền
4. Hệ thống ghi nhật ký việc tra cứu

## Alternative flows
- A1: xuất kết quả ra Excel → việc xuất được ghi nhật ký

## Exception flows
- E1: khoảng thời gian > 12 tháng → yêu cầu thu hẹp (giới hạn truy vấn)

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Kiểm toán mở "Nhật ký truy cập""]
  s --> n1
  n2["2. Kiểm toán chọn bộ lọc: người thao tác, hồ sơ, hành động, khoảng thời gian"]
  n1 --> n2
  n3["3. Hệ thống hiển thị kết quả phân trang trong phạm vi quyền"]
  n2 --> n3
  n4["4. Hệ thống ghi nhật ký việc tra cứu"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n4 -. ngoại lệ .-> e1["E1: khoảng thời gian > 12 tháng → yêu cầu thu hẹp (giới hạn truy vấn)"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Kiểm toán
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Kiểm toán mở "Nhật ký truy cập"
  FE->>BE: gửi yêu cầu
  U->>FE: Kiểm toán chọn bộ lọc: người thao tác, hồ sơ, hành động, khoảng thời gian
  FE->>BE: gửi yêu cầu
  BE-->>FE: Hệ thống hiển thị kết quả phân trang trong phạm vi quyền
  BE-->>FE: Hệ thống ghi nhật ký việc tra cứu
```
