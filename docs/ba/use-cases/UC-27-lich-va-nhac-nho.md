---
id: UC-27
title: Lịch và nhắc nhở
status: draft               # draft | reviewed | approved
actors: HR, Nhân viên
priority: Must              # MoSCoW
milestone: M2
stories: [US-44, US-45]
rules: [BR-36]
updated: 2026-12-08
---
# UC-27 Lịch và nhắc nhở

| Field | Content |
|---|---|
| Goal | Không quên sự kiện, lịch trình, ngày quan trọng (G8, mốc M2) |
| Primary actor | Người dùng |
| Secondary actors / systems | Dịch vụ email |
| Trigger | Tạo sự kiện hoặc tới giờ nhắc |
| Pre-conditions | Đăng nhập |
| Post-conditions (success) | Sự kiện hiện trên lịch đúng người, nhắc đúng giờ |
| Post-conditions (failure) | — |
| Business rules | BR-36 |
| Frequency / volume | Hằng ngày |

## Main flow
1. Người dùng mở lịch (ngày/tuần/tháng)
2. Tạo sự kiện: tiêu đề, thời gian, lặp, người tham dự (HR: sự kiện công ty)
3. Đặt nhắc trước X phút
4. Tới giờ, hệ thống gửi nhắc
5. Lịch tự hiện phép, ngày lễ, sinh nhật, hạn hợp đồng/giấy tờ

## Alternative flows
- A1: sự kiện cá nhân chỉ mình thấy

## Exception flows
- E1: nhân viên tạo sự kiện công ty khi không có quyền → không cho

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Người dùng mở lịch (ngày/tuần/tháng)"]
  s --> n1
  n2["2. Tạo sự kiện: tiêu đề, thời gian, lặp, người tham dự (HR: sự kiện công ty)"]
  n1 --> n2
  n3["3. Đặt nhắc trước X phút"]
  n2 --> n3
  n4["4. Tới giờ, hệ thống gửi nhắc"]
  n3 --> n4
  n5["5. Lịch tự hiện phép, ngày lễ, sinh nhật, hạn hợp đồng/giấy tờ"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1: nhân viên tạo sự kiện công ty khi không có quyền → không cho"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Người dùng
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Người dùng mở lịch (ngày/tuần/tháng)
  U->>FE: Tạo sự kiện: tiêu đề, thời gian, lặp, người tham dự (HR: sự kiện công ty)
  U->>FE: Đặt nhắc trước X phút
  U->>FE: Tới giờ, hệ thống gửi nhắc
  U->>FE: Lịch tự hiện phép, ngày lễ, sinh nhật, hạn hợp đồng/giấy tờ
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
