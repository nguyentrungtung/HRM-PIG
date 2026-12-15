---
task: TASK-064
title: Docker build: đồng bộ package-lock cho npm 10, sửa tên container Garage mặc định
change: 
updated: 2026-12-15
---
# Test cases — TASK-064 Docker build: đồng bộ package-lock cho npm 10, sửa tên container Garage mặc định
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
| TC-01 | AC1 — When the backend uploads a file to an S3 endpoint over HTTP Then the request is not aws-chunked with a checksum trailer (no `x-amz-trailer`, `x-amz-content-sha256` without `TRAILER`) | regression | unit | fake S3 (JDK `HttpServer`) | `GarageS3Storage.put` 12 byte | không có trailer | `backend/src/test/java/vn/hrmpig/document/internal/service/GarageS3StorageTest.java::uploadIsSignedWithoutChecksumTrailer` | pass (đỏ khi bỏ bản sửa) |
| TC-02 | AC1 — upload thật qua stack Docker tới Garage | positive | e2e (manual) | stack `kit-run up`, khoá S3 trong `compose/.env.dev` | Kho tài liệu công ty → Tải lên | 201, file hiện trong danh sách | manual — cần Garage thật | manual — đã chạy, pass (Tùng Nguyễn, 2026-12-15) |
| TC-03 | AC2 — When `npm ci` runs with npm 10 (image `node:22-alpine`) Then it installs from the lock without "Missing … from lock file" | positive | build | lock mới | `npx npm@10 ci --dry-run`, `npm ci --dry-run` (npm 11), `kit-run up` | cả hai exit 0; image frontend build xong | manual — bước build Docker | manual — đã chạy, pass (2026-12-15; lock cũ: npm 10 exit 1) |
| TC-05 | AC4 — When gitleaks quét thư mục làm việc có khoá thật trong `.env`/`compose/.env.dev` Then sạch với `.gitleaks.toml`, còn token ở file khác (kể cả `.env.dev.example`) vẫn bị bắt | security | script | khoá thật trong 2 file env; thư mục thử có `app.yml` + `.env.dev.example` chứa token ngẫu nhiên | `gitleaks detect --no-git --source .` có/không `--config` | không cấu hình: exit 1; có: exit 0; thư mục thử: exit 1, báo 2 file | manual — cần khoá thật trên máy | manual — đã chạy, pass (2026-12-15) |
| TC-04 | AC3 — When `init-garage.sh` runs without `GARAGE_CONTAINER` Then it targets `hrm-pig-garage-1` | positive | script | stack dev | `bash deploy/garage/init-garage.sh` | layout v1, bucket `employee-docs`, key `hrm-app-key` | manual — cần Docker | manual — đã chạy, pass (2026-12-15) |

## Edge & negative cases checklist
- [x] **Boundaries (BVA):** n/a — không đổi giới hạn (200 MB giữ nguyên từ TASK-063).
- [x] **Validation (Negative):** n/a — không đổi kiểm tra đầu vào.
- [x] **Security & Authorization:** n/a — không đổi quyền; khoá S3 chỉ có tên biến trong `.env.dev.example`, giá trị do người đặt.
- [x] **State & Business Rules:** n/a.
- [x] **Concurrency & Idempotency:** `init-garage.sh` chạy lại nhiều lần vẫn an toàn (TC-04).
- [x] **External Failures:** Garage lỗi → `DOC_STORAGE_ERROR` 502 như cũ (không đổi).

## Run
`cd backend && mvn test -Dtest=GarageS3StorageTest`; build: `.agent/scripts/kit-run up`; tay: tải lên ở Kho tài liệu công ty.
