# STATE — read first, keep ≤ 40 lines, overwrite (don't append)
<!-- Updated by kit-handoff at the end of each session. History lives in daily reports + task logs. -->

**Updated:** 2026-12-16 · **By:** agent

## Now
- `develop` đã merge xong toàn bộ feature M1 (`TASK-025`, `030`, `036`, `042`, `044`, `067`), `TASK-068` (plan M2), `TASK-078` (email đổi MK/hạn khoá), và đợt 1 M2: #64 (`TASK-069` lịch), #65 (`TASK-072` checklist), #66 (`TASK-074` công thức lương AST/BH-thuế) — đã đóng, vào archive.
- 4 worktree đang dở (chưa mở PR, chưa merge vào `develop`): `TASK-071` (`cp:7`, 9 dirty, chậm 15 commit), `TASK-073` (`cp:8`, sạch), `TASK-077` (`cp:9`, sạch), `TASK-084` (`cp:1`, 5 dirty — hardening `TASK-074`).
- `TASK-063` còn TC-10 chưa chạy thủ công (upload 199 MB, theo dõi RAM backend bằng `docker stats`).
- Stack dev đọc `compose/.env.dev`; khoá S3 tạo bằng `deploy/garage/init-garage.sh`; tạo tạm ứng thử bằng `admin.pig@hrm.local` (`admin@hrm.local` không gắn hồ sơ NV).

## Next up (ordered)
1. Hoàn tất & mở PR cho 4 worktree đang làm: `TASK-073`, `TASK-077` (chạy `kit-task finish`), `TASK-071` (commit phần review, sync `develop`, `testcov` + `finish`), `TASK-084` (làm tiếp hardening `payroll`).
2. Task P1 sẵn sàng (`kit-board --ready`): `TASK-070` (phòng họp), `TASK-075` (hồ sơ lương + nhập đầu kỳ), `TASK-045` (kiểm tra bảo mật/hiệu năng go-live M1). Task P2: hoàn thiện khung `TASK-082` (seed dev).
3. Wave 3–4 M2: `TASK-076` (kỳ lương, duyệt chốt, phiếu lương — sau `TASK-075` + đầu vào lương/ngân hàng), rồi `TASK-079` (chốt bảo mật/hiệu năng/đối chiếu lương M2).

## Open questions for the human
<!-- kit:questions:start (kit-questions --state, 2026-12-16; edits inside are overwritten) -->
- none open
<!-- kit:questions:end -->
- Bộ số liệu lương đối chiếu (`NFR-08`) + mẫu file chi lương ngân hàng (cần trước `TASK-076`, `TASK-079`)
- File mẫu máy chấm công (`TASK-034`) · danh sách cột dữ liệu hiện có (`TASK-043`)

## Watch out
- Chạy `.agent/scripts/kit-run testcov` trước `kit-task finish` và sau khi sync `develop` (CI chạy `mvn verify` + JaCoCo 70% + `c8` 70%).
- `*DevSeed` & `*IntegrationTest`: đếm theo phạm vi seed; dùng `AtomicLong SEQ` và `employeeCodePrefix` riêng; giữ `max_connections=300` / `maximum-pool-size=5`.
- Worktree từ phiên ở repo chính: dùng `git -C /abs/path/HRM-TASK-NNN …`. Đổi OpenAPI → `kit-run apigen` và commit.
- Merge PR task bằng **merge commit** (không squash) để `kit-task` tự đóng/archive; plan → người chạy `kit-task plan-ok`; commit subject ≤ 100 ký tự.
