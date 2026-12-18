# Decisions index (append-only) — details in docs/adr/
| ADR | Date | Decision | Status | File |
|---|---|---|---|---|
| ADR-0001 | 2026-12-08 | Chọn stack Spring Boot + PostgreSQL + Redis (cache + queue) + React | accepted | docs/adr/0001-chon-stack-spring-boot-postgresql-redis-react.md |
| ADR-0002 | 2026-12-08 | Kiểu kiến trúc: modular monolith với Spring Modulith | accepted | docs/adr/0002-kieu-kien-truc-modular-monolith-spring-modulith.md |
| ADR-0003 | 2026-12-08 | Tách dữ liệu theo công ty: cột tập đoàn/công ty + lọc bắt buộc + Row-Level Security | accepted | docs/adr/0003-tach-du-lieu-theo-cong-ty-bang-cot-va-rls.md |
| ADR-0004 | 2026-12-08 | Đăng nhập: phiên phía máy chủ lưu Redis, cookie HttpOnly | accepted | docs/adr/0004-dang-nhap-bang-phien-may-chu-luu-redis.md |
| ADR-0005 | 2026-12-08 | Bất đồng bộ: sự kiện miền có outbox (Spring Modulith) + việc nặng qua Redis Streams | accepted | docs/adr/0005-bat-dong-bo-outbox-va-redis-streams.md |
| ADR-0006 | 2026-12-08 | Lưu file: MinIO (chuẩn S3) chạy cùng hệ thống | accepted | docs/adr/0006-luu-file-bang-minio-chuan-s3.md |
| ADR-0007 | 2026-12-08 | Bộ máy công thức lương: biểu thức giới hạn trên cây JSON, tự viết | accepted | docs/adr/0007-bo-may-cong-thuc-luong-tren-cay-json.md |
| ADR-0008 | 2026-12-08 | Khoá chính UUIDv7 | accepted | docs/adr/0008-khoa-chinh-uuidv7.md |
| ADR-0009 | 2026-12-08 | Frontend: React + TypeScript + Vite + Ant Design | accepted | docs/adr/0009-frontend-react-vite-ant-design.md |
| ADR-0010 | 2026-12-08 | Cấu trúc code trong module: phân lớp controller → service → repository, gọi chéo module qua Facade | accepted | docs/adr/0010-cau-truc-code-trong-module-phan-lop-controller-ser.md |
| ADR-0011 | 2026-12-08 | Cache tập trung trong shared, bật/tắt và TTL bằng cấu hình | accepted | docs/adr/0011-cache-tap-trung-trong-shared-bat-tat-bang-cau-hinh.md |
| ADR-0012 | 2026-12-08 | Giao diện: Ant Design 5 cho component phức tạp + Tailwind CSS cho bố cục và component tự viết, chung một bộ token | accepted | docs/adr/0012-frontend-styling-ant-design-ket-hop-tailwind.md |
| ADR-0013 | 2026-12-08 | Chuẩn mật mã và token: Argon2id, AES-256-GCM, token một lần băm SHA-256, JWT RS256 cho API client | accepted | docs/adr/0013-chuan-mat-ma-va-token.md |
| ADR-0014 | 2026-12-09 | Mức bảo mật OWASP ASVS L2; mở Internet chỉ qua HTTPS (Traefik + Let's Encrypt); quét mã độc file bằng ClamAV; chưa có MFA | accepted | docs/adr/0014-asvs-l2-https-traefik-clamav.md |
| ADR-0015 | 2026-12-09 | Lưu dữ liệu nhân sự vĩnh viễn; bút danh hoá sau 10 năm nghỉ việc, mã tái định danh mã hoá, chỉ quản trị dữ liệu xem có ghi nhật ký | accepted | docs/adr/0015-luu-vinh-vien-va-but-danh-hoa.md |
| ADR-0016 | 2026-12-09 | Hạ tầng: 1 VPS trong nước chạy Docker Compose cho mỗi môi trường (staging, prod); CI/CD GitHub Actions + GHCR; triển khai cuốn chiếu | accepted | docs/adr/0016-hosting-vps-trong-nuoc-docker-compose-github-actio.md |
| ADR-0017 | 2026-12-09 | Nâng phiên bản frontend lên React 19 và Ant Design 6 | accepted | docs/adr/0017-nang-phien-ban-frontend-len-react-19-va-ant-design.md |
| ADR-0018 | 2026-12-09 | Thay MinIO bằng Garage làm kho file S3 | accepted | docs/adr/0018-thay-minio-bang-garage-lam-kho-file-s3.md |
| ADR-0019 | 2026-12-09 | Không dùng OpenSpec; nguồn yêu cầu là docs/ba và docs/qa | accepted | docs/adr/0019-khong-dung-openspec-nguon-yeu-cau-la-docs-ba-va-do.md |
| ADR-0020 | 2026-12-11 | Công ty đang làm việc trên header và một vai trò mỗi công ty | accepted | docs/adr/0020-cong-ty-dang-lam-viec-tren-header-va-mot-vai-tro-m.md |
| ADR-0021 | 2026-12-11 | Xác định người duyệt bằng hàm thuần trên cây đơn vị | accepted | docs/adr/0021-xac-dinh-nguoi-duyet-bang-ham-thuan-tren-cay-don-v.md |
| ADR-0022 | 2026-12-13 | Module advance cho tạm ứng mua sắm, duyệt qua loại đơn workflow | accepted | docs/adr/0022-module-advance-cho-tam-ung-mua-sam-duyet-qua-loai.md |
| ADR-0023 | 2026-12-14 | Tài liệu tới 200 MB, nhiều định dạng, xử lý dạng luồng | accepted | docs/adr/0023-tai-lieu-200-mb-nhieu-dinh-dang-xu-ly-dang-luong.md |
| ADR-0024 | 2026-12-17 | Thong bao realtime SSE va Redis PubSub | accepted | docs/adr/0024-thong-bao-realtime-sse-va-redis-pubsub.md |
| ADR-0025 | 2026-12-17 | Thư viện biểu đồ frontend: Apache ECharts 6 qua wrapper shared/ui/charts | accepted | docs/adr/0025-thu-vien-bieu-do-frontend-echarts.md |
| ADR-0026 | 2026-12-18 | Gỡ MapStruct, dùng mapper Java thuần trong internal service | accepted | docs/adr/0026-go-mapstruct-dung-mapper-java-thuan-trong-internal.md |
