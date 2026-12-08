---
id: UC-11
title: Cấu hình ca làm, lịch làm việc và chính sách phép
status: draft               # draft | reviewed | approved
actors: HR
priority: Must              # MoSCoW
stories: [US-18, US-19]
rules: [BR-13, BR-14, BR-15]
updated: 2026-12-08
---
# UC-11 Cấu hình ca làm, lịch làm việc và chính sách phép

| Field | Content |
|---|---|
| Goal | Có đủ cấu hình để tính công và quỹ phép đúng (G3) |
| Primary actor | HR |
| Secondary actors / systems | — |
| Trigger | Đầu năm hoặc khi đổi chế độ làm việc |
| Pre-conditions | HR có quyền cấu hình chấm công |
| Post-conditions (success) | Ca, ngày nghỉ tuần, ngày lễ, chính sách phép áp dụng từ ngày hiệu lực |
| Post-conditions (failure) | Cấu hình không đổi |
| Business rules | BR-13, BR-14, BR-15 |
| Frequency / volume | Vài lần/năm |

## Main flow
1. HR khai báo ca: giờ vào, giờ ra, nghỉ giữa ca, dung sai
2. Khai báo ngày nghỉ hằng tuần và danh sách ngày lễ của năm
3. Gán ca cho đơn vị hoặc nhân viên với ngày hiệu lực
4. Khai báo chính sách phép năm của công ty (mặc định theo luật)
5. Hệ thống tính quỹ phép từng nhân viên

## Alternative flows
- A1: điều chỉnh quỹ phép thủ công kèm lý do

## Exception flows
- E1 (bước 1): giờ ra bằng giờ vào → lỗi
- E2 (bước 3): hai gán ca cùng cấp chồng ngày → lỗi

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. HR khai báo ca: giờ vào, giờ ra, nghỉ giữa ca, dung sai"]
  s --> n1
  n2["2. Khai báo ngày nghỉ hằng tuần và danh sách ngày lễ của năm"]
  n1 --> n2
  n3["3. Gán ca cho đơn vị hoặc nhân viên với ngày hiệu lực"]
  n2 --> n3
  n4["4. Khai báo chính sách phép năm của công ty (mặc định theo luật)"]
  n3 --> n4
  n5["5. Hệ thống tính quỹ phép từng nhân viên"]
  n4 --> n5
  z([Kết thúc])
  n5 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 1): giờ ra bằng giờ vào → lỗi"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as HR
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: HR khai báo ca: giờ vào, giờ ra, nghỉ giữa ca, dung sai
  U->>FE: Khai báo ngày nghỉ hằng tuần và danh sách ngày lễ của năm
  U->>FE: Gán ca cho đơn vị hoặc nhân viên với ngày hiệu lực
  U->>FE: Khai báo chính sách phép năm của công ty (mặc định theo luật)
  U->>FE: Hệ thống tính quỹ phép từng nhân viên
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
