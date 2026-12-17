---
task: TASK-091
title: Nâng parallel_test_jobs lên 2 cho worktree local
change: 
updated: 2026-12-17
---
# Test cases — TASK-091 Nâng parallel_test_jobs lên 2 cho worktree local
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
| TC-01 | AC1 — Đọc đúng `parallel_test_jobs: 2` từ `.agent/project.yaml` và không đổi khoá khác | positive | config | Nhánh `chore/TASK-091-nang-parallel-test-jobs-len-2-cho-worktr` đã sửa dòng 102 `.agent/project.yaml` | Chạy `grep -n parallel_test_jobs .agent/project.yaml`, `git diff .agent/project.yaml`, và `bash -c 'source .agent/scripts/lib.sh && cfg parallel_test_jobs 1'` | Dòng 102 là `parallel_test_jobs: 2`, `git diff` chỉ thay đổi 1 dòng, hàm `cfg` trả về `2` (exit 0) | manual — chore cấu hình `.agent/project.yaml`, kiểm chứng trực tiếp qua CLI `lib.sh` `cfg` | manual (pass) |
| TC-02 | AC2 — `kit-run` nạp cấu hình sạch, cho phép 2 slot (`slot-1`, `slot-2`) và cổng `kit-trace` / `kit-task verify` pass | concurrency | integration | Ngoài môi trường CI (`CI` rỗng), `.agent/project.yaml` đặt `parallel_test_jobs: 2` | Đối chiếu `acquire_heavy_slot` trong `.agent/scripts/kit-run` (dòng 61–126), chạy `.agent/scripts/kit-run trace`, `.agent/scripts/kit-trace` và `.agent/scripts/kit-task verify` | `acquire_heavy_slot` duyệt `i=1..2` (`slot-1`, `slot-2`); `kit-run trace`, `kit-trace` (`0 error(s)`) và `kit-task verify` đều exit 0 | manual — không tạo lock thật vào `git-common-dir/kit-run-slots/` tránh ảnh hưởng worktree đang chạy song song; kiểm chứng qua CLI & `kit-task verify` | manual (pass) |
| TC-03 | AC2 — Bỏ qua giới hạn slot trên môi trường CI | boundary | config | Biến môi trường `CI=true` | Kiểm tra nhánh thoát sớm `[ -z "${CI:-}" ] || return 0` tại `.agent/scripts/kit-run` dòng 63 | `acquire_heavy_slot` thoát sớm khi `CI` được thiết lập, không tạo thư mục slot lock | manual — đối chiếu trực tiếp mã `.agent/scripts/kit-run` dòng 63 (không thay đổi script) | manual (pass) |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** Giá trị `parallel_test_jobs: 2` là số nguyên dương hợp lệ trong `[ "$max" -gt 0 ]` (`.agent/scripts/kit-run` dòng 66–67); trên CI (`CI` không rỗng) bỏ qua giới hạn.
- [x] **Validation (Negative):** n/a — không thay đổi logic kiểm tra đầu vào của ứng dụng hay `.agent/scripts/kit-run`.
- [x] **Security & Authorization:** n/a — không thay đổi xác thực, phân quyền hay xử lý dữ liệu nhạy cảm.
- [x] **State & Business Rules:** n/a — không thay đổi trạng thái hay quy tắc nghiệp vụ.
- [x] **Concurrency & Idempotency:** Xác nhận `acquire_heavy_slot` cấp tối đa 2 slot (`slot-1`, `slot-2`) với cơ chế `mkdir` nguyên tử và tự thu hồi stale lock khi PID giữ slot không còn sống.
- [x] **External Failures:** n/a — không thay đổi tích hợp dịch vụ bên ngoài.

## Run
```bash
grep -n parallel_test_jobs .agent/project.yaml
git diff .agent/project.yaml
bash -c 'source .agent/scripts/lib.sh && val="$(cfg parallel_test_jobs 1)" && echo "$val" && [ "$val" = "2" ]'
.agent/scripts/kit-trace
.agent/scripts/kit-run trace
.agent/scripts/kit-task verify
```

## Execution
- Date: 2026-12-17 — TC-01, TC-02, TC-03 pass (`cfg parallel_test_jobs 1` => `2`, `kit-trace` 0 error(s), `kit-run trace` OK, `kit-task verify` gates OK).
