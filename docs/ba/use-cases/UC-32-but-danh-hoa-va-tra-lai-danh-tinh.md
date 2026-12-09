---
id: UC-32
title: Bút danh hoá và tra lại danh tính
status: draft               # draft | reviewed | approved
actors: Hệ thống (job); Quản trị dữ liệu
priority: Should              # MoSCoW
stories: [US-52]
rules: [BR-43]
updated: 2026-12-09
---
# UC-32 Bút danh hoá và tra lại danh tính

| Field | Content |
|---|---|
| Goal | Lưu vĩnh viễn nhưng giảm rủi ro lộ danh tính người đã nghỉ lâu (G6, ADR-0015) |
| Primary actor | Quản trị dữ liệu |
| Secondary actors / systems | Job nền hằng tuần |
| Trigger | Nhân viên đã nghỉ việc đủ số năm cấu hình; có yêu cầu tra danh tính |
| Pre-conditions | Cấu hình số năm bút danh hoá của công ty (mặc định 10) |
| Post-conditions (success) | Trường định danh thay bằng mã PSN; giá trị gốc lưu mã hoá; mỗi lần tra có nhật ký kèm lý do |
| Post-conditions (failure) | Không thay đổi dữ liệu; job thử lại lần sau |
| Business rules | BR-43 |
| Frequency / volume | Job hằng tuần; tra cứu hiếm |

## Main flow
1. Job tìm nhân viên đã nghỉ đủ số năm cấu hình
2. Job chuyển giá trị định danh sang bảng mã tái định danh (mã hoá)
3. Job thay trường định danh bằng mã PSN
4. Quản trị dữ liệu nhập mã PSN và lý do để tra lại
5. Hệ thống hiển thị danh tính 5 phút và ghi nhật ký

## Alternative flows
- A1: job hằng tháng xoá IP và toạ độ của lượt chấm công thuộc kỳ công đã chốt quá 12 tháng

## Exception flows
- E1 (bước 4): người không có vai trò Quản trị dữ liệu → từ chối
- E2 (bước 4): lý do dưới 10 ký tự → báo lỗi

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Job tìm nhân viên đã nghỉ đủ số năm cấu hình"]
  s --> n1
  n2["2. Job chuyển giá trị định danh sang bảng mã tái định danh (mã hoá)"]
  n1 --> n2
  n3["3. Job thay trường định danh bằng mã PSN"]
  n2 --> n3
  n4["4. Quản trị dữ liệu nhập mã PSN và lý do để tra lại"]
  n3 --> n4
  n5["5. Hệ thống hiển thị danh tính 5 phút và ghi nhật ký"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n5 -. ngoại lệ .-> e1["E1 (bước 4): người không có vai trò Quản trị dữ liệu → từ chối"]
  n5 -. ngoại lệ .-> e2["E2 (bước 4): lý do dưới 10 ký tự → báo lỗi"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Quản trị dữ liệu
  participant FE as Web
  participant BE as Hệ thống
  BE-->>FE: Job tìm nhân viên đã nghỉ đủ số năm cấu hình
  BE-->>FE: Job chuyển giá trị định danh sang bảng mã tái định danh (mã hoá)
  BE-->>FE: Job thay trường định danh bằng mã PSN
  U->>FE: Quản trị dữ liệu nhập mã PSN và lý do để tra lại
  FE->>BE: gửi yêu cầu
  BE-->>FE: Hệ thống hiển thị danh tính 5 phút và ghi nhật ký
```
