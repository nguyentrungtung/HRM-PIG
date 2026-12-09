---
id: ADR-0019
title: Không dùng OpenSpec; nguồn yêu cầu là docs/ba và docs/qa
status: proposed            # proposed | accepted | superseded by ADR-XXXX | rejected — only a human decides: kit-adr accept|reject
decided_by:                 # written by kit-adr accept|reject (the human who decided)
decided:
date: 2026-12-09
task: TASK-013
---
# ADR-0019: Không dùng OpenSpec; nguồn yêu cầu là docs/ba và docs/qa

## Context
Kit cài module `openspec` (spec sống trong `openspec/specs/`, thay đổi trong `openspec/changes/`). Tới TASK-012 chưa task nào dùng:
thư mục chỉ có `.gitkeep`, không task nào có `change:`. Yêu cầu đã được ghi đầy đủ ở bộ tài liệu BA (`docs/ba/stories/` — user story +
AC, `docs/ba/REQUIREMENTS.md` — FR/BR, `docs/ba/RTM.md` — truy vết) và từng task (`.agent/tasks/`, `docs/qa/TASK-NNN.md`).
Người dùng hỏi (2026-12-09) vì thấy OpenSpec trống; cần chốt để agent các phiên sau không tự viết spec trùng lặp.

## Options considered
| Option | Pros | Cons | Cost / effort |
|---|---|---|---|
| A. Không dùng OpenSpec, giữ module nằm im | Một nguồn yêu cầu duy nhất (docs/ba + docs/qa); không viết trùng | Bước CI kiểm OpenSpec vẫn chạy (rỗng, luôn xanh) | 0 |
| B. Dùng OpenSpec cho mọi task | Spec sống theo hành vi, có kiểm cấu trúc | Viết cùng nội dung 2 lần (story/AC và spec), dễ lệch nhau, tốn chi phí mỗi task | Cao, mỗi task |
| C. Gỡ module khỏi kit | Gọn repo | Phải sửa cấu hình kit và CI (guardrail) mà lợi ích nhỏ | Trung bình |

## Decision
Chọn A: không dùng OpenSpec. Nguồn yêu cầu duy nhất là `docs/ba/` (story, FR/BR, RTM) và, cho từng task, phần AC trong
`.agent/tasks/TASK-NNN-*.md` + `docs/qa/TASK-NNN.md`. Thư mục `openspec/` để nguyên, task không đặt `change:`.

## Consequences
- Tích cực: không viết trùng, ít chi phí mỗi task; agent biết rõ nơi đọc/ghi yêu cầu.
- Tiêu cực: bước CI "OpenSpec specs and changes valid" chạy vô ích (< 1 giây). Nếu sau này muốn spec sống theo hành vi, mở ADR mới.

## Enforcement
Review only — kit không có cổng chặn việc tạo `openspec/changes/`; plan của mỗi task được người duyệt (`kit-task plan-ok`) sẽ thấy nếu
agent đặt `change:`.
