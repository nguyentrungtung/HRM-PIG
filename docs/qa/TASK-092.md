---
task: TASK-092
title: Handoff cuối ngày 2026-12-17: cập nhật STATE, ROADMAP, báo cáo ngày và đối soát tài liệu
change: 
updated: 2026-12-17
---
# Test cases — TASK-092 Handoff cuối ngày 2026-12-17: cập nhật STATE, ROADMAP, báo cáo ngày và đối soát tài liệu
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
| TC-01 | AC1 — `STATE.md` đúng giới hạn ≤ 40 dòng, UTF-8 hợp lệ, đủ PR #74–#81, kế hoạch 3 bước, `kit:questions` sạch và lưu ý vận hành | boundary | docs | Đã cập nhật `.agent/memory/STATE.md` và chạy `.agent/scripts/kit-questions --state` + làm sạch byte UTF-8 | Chạy `wc -l .agent/memory/STATE.md` và kiểm tra UTF-8 bằng Python `decode("utf-8")` cùng đối chiếu nội dung với `git log --merges` | Tổng số dòng ≤ 40 (32 dòng), `decode("utf-8")` không lỗi, đủ marker `kit:questions:start/end`, 4 assumption `TASK-045` và đầu vào `NFR-08`/ngân hàng/chấm công/cột dữ liệu | manual — kiểm chứng tài liệu Markdown & UTF-8 bằng CLI (`wc -l`, Python UTF-8 decoder) | manual (pass) |
| TC-02 | AC2 — Báo cáo ngày `docs/daily/2026-12/2026-12-17.md` đủ 6 mục tiếng Việt, khối AUTO mới nhất và 0 ngày thiếu | positive | docs | Đã chạy `.agent/scripts/kit-daily` và điền đủ 6 mục kết quả | Chạy `.agent/scripts/kit-daily --missing` và kiểm tra 6 mục + liên kết `ADR-0024`, `ADR-0025` | `kit-daily --missing` báo 0 ngày thiếu; Tóm tắt ≤ 5 dòng; đủ PR #70–#81, `TASK-045`, rủi ro Redis/NFR-08 và 2 liên kết ADR tồn tại | manual — kiểm chứng trực tiếp qua `.agent/scripts/kit-daily --missing` và script kiểm tra liên kết | manual (pass) |
| TC-03 | AC3 — `docs/plan/ROADMAP.md` khớp 100% trạng thái `.agent/tasks/archive/2026-12/`, có bảng Wave 1 và Wave 2 không ID ảo | validation | docs | Đã đối chiếu toàn bộ tệp trong `.agent/tasks/archive/2026-12/` và `.agent/tasks/` | Chạy `.agent/scripts/kit-trace` và kiểm tra từng dòng trạng thái M1/M2/Wave 1/Wave 2 | M1/M2 đã xong là `done`, `TASK-045` là `in-progress`, `TASK-076`/`079` là `todo`, Wave 1 đủ 9 task `done`, Wave 2 dùng nhãn `Wave 2A`/`Wave 2B`, `kit-trace` báo `0 error(s)` | manual — kiểm chứng tự động qua `.agent/scripts/kit-trace` và đối chiếu thư mục archive | manual (pass) |
| TC-04 | AC4 — Tài liệu sống không hỏng liên kết, không còn chi tiết lạc hậu và 100% sơ đồ Mermaid render thành công | integration | docs | Đã cập nhật `.agent/context/ARCHITECTURE.md`, `docs/architecture/ui-design-system.md`, `docs/modules/README.md`, `docs/modules/calendar.md` | Chạy script Python kiểm liên kết Markdown, `.agent/scripts/kit-trace`, `.agent/scripts/kit-run docs` và `.agent/scripts/kit-task verify` | 0 liên kết hỏng, `kit-trace` `0 error(s)`, `kit-run docs` render 100% sơ đồ Mermaid (`104 of 104 diagram(s) render OK`), `kit-task verify` đạt `gates OK` | manual — kiểm chứng qua `.agent/scripts/kit-trace`, `.agent/scripts/kit-run docs` và `.agent/scripts/kit-task verify` | manual (pass) |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** `STATE.md` kiểm tra chặt tổng số dòng ≤ 40 (32 dòng) và mã hoá UTF-8 sau khi `kit-questions --state` cắt 160 byte trên tiếng Việt; mục Tóm tắt báo cáo ngày giữ ≤ 5 dòng (4 dòng).
- [x] **Validation (Negative):** Kiểm tra 0 ID ảo trong `ROADMAP.md` (Wave 2 dùng `Wave 2A`/`Wave 2B` thay vì `TASK-NNN` chưa tạo) qua `.agent/scripts/kit-trace`; kiểm tra 0 liên kết tương đối bị gãy trên toàn bộ tài liệu đối soát.
- [x] **Security & Authorization:** n/a — nhánh chỉ chỉnh sửa tài liệu `.md`, không chạm mã nguồn, bí mật hay cấu hình bảo mật (`.agent/scripts/kit-run secrets` vẫn chạy qua `kit-run check`).
- [x] **State & Business Rules:** Xác nhận 100% trạng thái task trên `ROADMAP.md` khớp chính xác với `.agent/tasks/archive/2026-12/` và `.agent/tasks/` (`done` vs `in-progress` vs `todo`).
- [x] **Concurrency & Idempotency:** n/a — không thay đổi logic đồng thời; chỉ đồng bộ tài liệu `docs/modules/calendar.md` phản ánh khoá `cal_room` từ `TASK-090`.
- [x] **External Failures:** n/a — không thay đổi tích hợp dịch vụ ngoài; kiểm tra biên dịch cục bộ 100% sơ đồ Mermaid qua `.agent/scripts/kit-run docs`.

## Run
```bash
python3 -c 'data=open(".agent/memory/STATE.md","rb").read().decode("utf-8"); assert len(data.splitlines())<=40'
.agent/scripts/kit-daily --missing
.agent/scripts/kit-trace
.agent/scripts/kit-run docs
.agent/scripts/kit-task verify
```

## Execution
- Date: 2026-12-17 — TC-01, TC-02, TC-03, TC-04 pass (`STATE.md` 32 dòng UTF-8 hợp lệ, 0 liên kết hỏng, `kit-daily --missing` 0 ngày thiếu, `kit-trace` 0 error(s), `kit-run docs` 104/104 diagram OK).
