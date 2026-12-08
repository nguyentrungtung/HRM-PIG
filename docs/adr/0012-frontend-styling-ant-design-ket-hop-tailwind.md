---
id: ADR-0012
title: Giao diện: Ant Design 5 cho component phức tạp + Tailwind CSS cho bố cục và component tự viết, chung một bộ token
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0012: Giao diện: Ant Design 5 cho component phức tạp + Tailwind CSS cho bố cục và component tự viết, chung một bộ token

## Context
ADR-0009 chọn Ant Design 5 và tuỳ biến bằng theme token + CSS modules. Người dùng (2026-12-08) muốn giao diện dễ tuỳ biến hơn và
tự viết component khi Ant Design không có, nên chọn kết hợp Ant Design + Tailwind. ADR này thay dòng "Styling" của ADR-0009; các lựa
chọn khác của ADR-0009 (React, TS, Vite, TanStack Query, react-hook-form/zod, i18next) giữ nguyên.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| Chỉ Ant Design + theme token (ADR-0009) | Một hệ thống style | Bố cục/component riêng phải viết CSS modules, tuỳ biến chậm | Thấp |
| **Ant Design 5 + Tailwind CSS 4, một nguồn token** | Giữ bảng, form, cây, lịch, upload của Ant; bố cục và component riêng làm nhanh bằng class tiện ích | Hai hệ style → phải quy định thứ tự CSS và chia vai trò rõ | Thấp |
| shadcn/ui + Tailwind | Tuỳ biến tự do nhất | Tự dựng bảng lớn, cây, chọn ngày → trễ mốc 3 tháng | Trung bình–cao |

## Decision
- **Ant Design 5** cho component tương tác phức tạp: Table, Form controls, Select/TreeSelect, DatePicker, Tree, Upload, Modal/Drawer,
  Menu, Calendar, message/notification.
- **Tailwind CSS 4** cho bố cục trang, khoảng cách, chữ, và **component tự viết** trong `frontend/src/shared/ui/` (thẻ thống kê,
  timeline, sơ đồ tổ chức, khối lịch…) bằng HTML ngữ nghĩa + Tailwind.
- **Một nguồn token**: `frontend/src/shared/ui/tokens.ts` → sinh `ThemeConfig` của Ant Design và biến CSS `@theme` của Tailwind;
  không màu/kích thước cứng trong component.
- **Thứ tự CSS**: `@layer theme, base, antd, components, utilities;` + `StyleProvider layer` của Ant Design để Tailwind ghi đè được
  mà không cần `!important`; preflight của Tailwind không phá style Ant.

## Consequences
- Tích cực: tuỳ biến nhanh; component Ant không có thì tự viết theo cùng token, giao diện vẫn thống nhất.
- Tiêu cực: hai cách style. Luật trong `.agent/rules/project/frontend.md` quy định dùng cái nào ở đâu.
- Việc tiếp theo: task dựng khung frontend cài Tailwind 4 + plugin Vite, dựng `tokens.ts`, `StyleProvider`, màn hình mẫu.

## Enforcement
ESLint: cấm `style={…}` trong `features/` và cấm giá trị tuỳ ý cho màu (`bg-[#…]`, `text-[#…]`); dependency-cruiser: component tự
viết chỉ nằm trong `shared/ui` hoặc `features/*/components`; test giao diện mẫu kiểm Tailwind ghi đè được style Ant.
