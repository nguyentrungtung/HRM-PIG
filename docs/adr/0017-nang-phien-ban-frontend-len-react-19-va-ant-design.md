---
id: ADR-0017
title: Nâng phiên bản frontend lên React 19 và Ant Design 6
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-09
task: TASK-010
---
# ADR-0017: Nâng phiên bản frontend lên React 19 và Ant Design 6

## Context
ADR-0009 và ADR-0012 ghi React 18 + Ant Design 5. Tại thời điểm dựng khung frontend (TASK-010, 2026-12-09) bản hiện hành là
React 19.3 và Ant Design 6.7; Ant Design 5 dừng ở 5.29 (chỉ vá lỗi). Chọn phiên bản bây giờ vì chưa có dòng code frontend nào —
nâng cấp sau sẽ tốn hơn.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| Giữ React 18 + Ant Design 5 (đúng ADR-0009) | Không đổi tài liệu | AntD 5 sắp hết vòng đời; React 18 cần bản vá tương thích; phải nâng cấp lại trong vòng đời dự án | Thấp bây giờ, cao về sau |
| **React 19 + Ant Design 6** | Bản được hỗ trợ chính; AntD 6 hỗ trợ React 19 sẵn, CSS variables mặc định → nối token với Tailwind 4 đơn giản | Ít ví dụ cộng đồng hơn AntD 5; một số thư viện phụ có thể chậm cập nhật | Thấp |

## Decision
Frontend dùng **React 19 + Ant Design 6** (thay phần phiên bản của ADR-0009 và ADR-0012). Mọi quyết định khác của hai ADR giữ nguyên:
Vite, TypeScript strict, TanStack Query, React Router, react-hook-form + zod, i18next, Tailwind 4, một nguồn token `tokens.ts`,
thứ tự `@layer theme, base, antd, components, utilities`.
Người chọn: Tùng Nguyễn (trả lời câu hỏi trong TASK-010, 2026-12-09).

## Consequences
- Tích cực: không phải nâng cấp lớn trong vòng đời dự án; token Ant (CSS variables) dùng lại trực tiếp trong `@theme` của Tailwind.
- Tiêu cực: tài liệu/ví dụ AntD 5 trên mạng có thể không khớp API AntD 6.
- Việc tiếp theo: cập nhật dòng phiên bản trong docs/architecture/ui-design-system.md và .agent/rules/project/frontend.md (TASK-010).

## Enforcement
Phiên bản khoá trong `frontend/package.json` + `package-lock.json`; `npm ci` trong CI (TASK-011). Review khi nâng major.
