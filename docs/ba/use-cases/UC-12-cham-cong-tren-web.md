---
id: UC-12
title: Chấm công trên web
status: draft               # draft | reviewed | approved
actors: Nhân viên
priority: Must              # MoSCoW
stories: [US-20]
rules: [BR-16, BR-17, BR-18]
updated: 2026-12-08
---
# UC-12 Chấm công trên web

| Field | Content |
|---|---|
| Goal | Ghi giờ vào/ra không cần máy chấm công (G3) |
| Primary actor | Nhân viên |
| Secondary actors / systems | — |
| Trigger | Đầu ca / cuối ca |
| Pre-conditions | Nhân viên đăng nhập; có ca được gán |
| Post-conditions (success) | Lượt chấm công được ghi |
| Post-conditions (failure) | Không ghi; nhân viên được hướng dẫn gửi đơn giải trình |
| Business rules | BR-16, BR-17, BR-18 |
| Frequency / volume | 2 lượt/người/ngày; cao điểm 5.000 lượt/15 phút |

## Main flow
1. Nhân viên bấm Chấm công
2. Hệ thống lấy IP và vị trí (nếu nhân viên cho phép)
3. Hệ thống kiểm tra vùng cho phép của chi nhánh
4. Ghi lượt chấm công và hiển thị giờ đã ghi

## Alternative flows
- A1: nhân viên xem lịch sử chấm công và bảng công của mình

## Exception flows
- E1 (bước 3): ngoài vùng → từ chối, hướng dẫn gửi đơn giải trình (FR-27)
- E2: kỳ công đã chốt → từ chối

## Activity diagram
```mermaid
flowchart TD
  s([Bắt đầu])
  n1["1. Nhân viên bấm Chấm công"]
  s --> n1
  n2["2. Hệ thống lấy IP và vị trí (nếu nhân viên cho phép)"]
  n1 --> n2
  n3["3. Hệ thống kiểm tra vùng cho phép của chi nhánh"]
  n2 --> n3
  n4["4. Ghi lượt chấm công và hiển thị giờ đã ghi"]
  n3 --> n4
  z([Kết thúc])
  n4 --> z
  n3 -. ngoại lệ .-> e1["E1 (bước 3): ngoài vùng → từ chối, hướng dẫn gửi đơn giải trình (FR-27)"]
```

## Sequence (system interaction)
```mermaid
sequenceDiagram
  actor U as Nhân viên
  participant FE as Web
  participant BE as Hệ thống
  U->>FE: Nhân viên bấm Chấm công
  U->>FE: Hệ thống lấy IP và vị trí (nếu nhân viên cho phép)
  U->>FE: Hệ thống kiểm tra vùng cho phép của chi nhánh
  U->>FE: Ghi lượt chấm công và hiển thị giờ đã ghi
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
