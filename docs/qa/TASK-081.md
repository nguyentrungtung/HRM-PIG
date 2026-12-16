---
task: TASK-081
title: Khôi phục package-lock frontend để Docker npm ci build được
change: 
updated: 2026-12-16
---
# Test cases — TASK-081 Khôi phục package-lock frontend để Docker npm ci build được
<!-- 
Written BEFORE writing code (TDD Red-to-Green, kit-testcases).
Tiêu chuẩn Bộ 6 Ca Kiểm Thử (Core 6 Test Matrix):
- TC-01: Happy Path (Positive functional execution)
- TC-02: Boundary & Limits (BVA: min, max, empty, null, unicode)
- TC-03: Negative & Validation (Missing fields, invalid format, conflict 409)
- TC-04: Security & Access Control (Auth 401/403, IDOR/BOLA, token expiry)
- TC-05: State Transition & Business Rules (Invalid state transition, business rule violations)
- TC-06: Resilience & Concurrency (Idempotency, duplicate requests, timeouts)

Mỗi AC phải có ít nhất 1 dòng; mỗi dòng phải trỏ tới file test thật ("path/to/file::test_name") hoặc ghi "manual" kèm lý do.
-->

| ID | AC / scenario | Type | Level | Precondition / data | Steps / input | Expected | Automated in | Status |
|---|---|---|---|---|---|---|---|---|
| TC-01 | AC1 — Cho `package-lock.json` trên nhánh, Khi chạy `npm ci` bằng npm 10 (image `node:22-alpine`) và build image frontend, Thì cài đặt thành công và `deploy/dev-rebuild.sh` dựng xong stack (frontend healthy). | positive | manual | Lock trên nhánh; image `node:22-alpine` | `docker run node:22-alpine npm ci --dry-run`; `deploy/dev-rebuild.sh frontend` | npm ci thành công; frontend healthy | — | manual — cần Docker và mạng tới npm registry, CI không dựng image; đã chạy 2026-12-16: npm 10.9.9 ci OK, 8 container healthy |
| TC-02 | AC2 — Cho một file lock thiếu mục của một phụ thuộc (như `@tiptap/extension-bubble-menu → @floating-ui/dom`), Khi chạy test frontend, Thì test `package-lock.json` đỏ và nêu đúng gói và phụ thuộc thiếu. | regression | unit | Lock thiếu mục `@floating-ui/dom` (bản `158b502`) | `npx vitest run src/app/__tests__/package-lock.test.ts` | Đỏ, liệt kê `@tiptap/extension-bubble-menu → @floating-ui/dom`; với lock đã sửa: xanh | frontend/src/app/__tests__/package-lock.test.ts::has an entry for every dependency of every locked package | pass |
| TC-03 | AC3 — Cho người phát triển chạy `kit-run install` (cũng là bước cài của CI), Khi máy dùng npm 11, Thì frontend cài bằng `npm ci` và `package-lock.json` không bị ghi lại. | positive | manual | Máy dev npm 11 | `.agent/scripts/kit-run install`; `git status frontend/package-lock.json` | Cài bằng `npm ci`, lock không đổi | — | manual — kiểm bằng `cmp` lock sau `kit-run install`; đã chạy 2026-12-16: không đổi |

## Edge & negative cases checklist
- [ ] **Boundaries (BVA):** Min length, max length, 0, negative values, string trimming.
- [ ] **Validation (Negative):** Missing required fields, invalid format/regex, duplicate unique fields.
- [ ] **Security & Authorization:** Unauthenticated (401), unauthorized role (403), accessing another user's resource (IDOR).
- [ ] **State & Business Rules:** Operation rejected when resource is in invalid state (e.g. locked, deleted, completed).
- [ ] **Concurrency & Idempotency:** Duplicate submission handling, concurrency lock / optimistic lock.
- [ ] **External Failures:** Downstream service timeout, network retry, database error handling.

## Run
<!-- Command(s) that run exactly these tests, e.g. .agent/scripts/kit-run test -->
