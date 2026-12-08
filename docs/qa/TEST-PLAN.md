# Test plan (toàn dự án)

## Chiến lược
| Tầng | Công cụ | Phạm vi | Chạy khi |
|---|---|---|---|
| Unit (backend) | JUnit 5, Mockito, AssertJ | service, class tính toán thuần (công thức lương, tính công, định tuyến duyệt), mapper | mỗi commit (`kit-run test`) |
| Unit (frontend) | Vitest, Testing Library, MSW | component, hook, form + zod | mỗi commit |
| Kiến trúc | Spring Modulith `ModularityTest`, ArchUnit, dependency-cruiser | ranh giới module, phân lớp, Redis chỉ qua shared (ADR-0010/0011/0012) | mỗi commit (`kit-run arch`) |
| Integration | `@DataJpaTest`/`@SpringBootTest` + Testcontainers (PostgreSQL, Redis, MinIO) | repository, RLS + **test chống lọt dữ liệu giữa công ty**, outbox, Redis Streams, cache bật/tắt | CI |
| API / contract | `@WebMvcTest`, Spectral (`kit-run api`), oasdiff | controller khớp `docs/api/openapi.yaml`, lỗi RFC 9457 | CI |
| Đối chiếu lương | bộ số liệu tham chiếu (người dùng cung cấp) | 100% khớp (NFR-08) | CI, trước mỗi release |
| E2E | Playwright + axe | luồng chính mỗi story có UI, a11y WCAG 2.2 AA | CI trước merge |
| Hiệu năng | k6 (`kit-run perf`) | Q2 chấm công đầu giờ, Q3 500 người đồng thời | trước release |
| Security | secrets scan, semgrep, trivy, OWASP dependency-check | toàn repo | CI |

## Mục tiêu coverage: `coverage_min` = 70% toàn bộ (`.agent/project.yaml`); class tính toán lương/công ≥ 90% nhánh
## Dữ liệu test: fixture tối thiểu, không dùng dữ liệu thật / PII thật
## Test case theo task: `docs/qa/TASK-NNN.md`
