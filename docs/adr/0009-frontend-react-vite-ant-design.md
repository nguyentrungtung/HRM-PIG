---
id: ADR-0009
title: Frontend: React + TypeScript + Vite + Ant Design
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-08
task: TASK-004
---
# ADR-0009: Frontend: React + TypeScript + Vite + Ant Design

## Context
Web SPA responsive, tiếng Việt + i18n (BRIEF hand-off); nhiều màn hình nghiệp vụ dạng bảng, form, cây tổ chức, lịch, tải file
(US-01…US-48); đội nhỏ cần làm nhanh.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| **React 18 + TypeScript + Vite + Ant Design 5 + TanStack Query + React Router + react-hook-form/zod + i18next** | Ant Design có sẵn bảng dữ liệu, cây, lịch, upload, locale vi_VN; ít phải tự dựng | Giao diện mang dáng Ant; bundle lớn hơn | Thấp |
| shadcn/ui + Tailwind | Tuỳ biến cao, nhẹ | Phải tự dựng bảng/cây/lịch phức tạp → chậm | Trung bình |
| MUI | Đầy đủ | Thành phần bảng nâng cao trả phí (DataGrid Pro) | Trung bình |

## Decision
Frontend dùng **React + TypeScript (strict) + Vite**, **Ant Design 5** (ConfigProvider theme token + locale vi_VN), **TanStack Query**
cho dữ liệu máy chủ, **React Router**, **react-hook-form + zod**, **i18next**. Client API sinh từ `docs/api/openapi.yaml`
(`kit-run apigen`). Cấu trúc feature 1-1 với module backend (`docs/architecture/project-structure.md`).

## Consequences
- Tích cực: làm nhanh màn hình quản trị; responsive và a11y cơ bản có sẵn.
- Tiêu cực: phụ thuộc Ant Design; đổi thư viện sau là tốn kém.

## Enforcement
dependency-cruiser: features chỉ import nhau qua `index.ts`; ESLint strict-type-checked + jsx-a11y.
