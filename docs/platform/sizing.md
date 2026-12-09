# Infrastructure sizing & cost
<!-- kit-sa: derive from BA volumes. Show the arithmetic so it can be re-checked. -->

## Load model
| Metric | Value | Source / assumption |
|---|---|---|
| Users total / daily active / peak concurrent | 5.000 / ~4.000 / 500 | PROJECT.md (500–5.000 nhân sự), NFR-01 |
| Peak requests per second | ~6 rps chấm công (5.000 lượt / 900 s); ~50 rps thao tác (500 người × 1 yêu cầu / 10 s) | NFR-02, NFR-01 |
| Data growth per month | DB ~0,2 GB (chấm công 5.000 × 2 × 22 = 220k dòng × ~200 B ≈ 44 MB + đơn, nhật ký, lương); file ~8 GB | ~100 GB file năm đầu (SOLUTION §0 câu 6) |
| Retention | vĩnh viễn (ADR-0015) → đĩa tăng ~100 GB/năm | |

## Per environment
| Env | Container | Replicas | vCPU | RAM | Storage | Notes |
|---|---|---|---|---|---|---|
| prod | api (JVM `-Xmx3g`) | 1 (2 khi đang deploy) | 2–4 | 4 GB | — | |
| prod | postgres | 1 | 2 | 4 GB (`shared_buffers` 1 GB) | 30 GB năm đầu | |
| prod | redis / minio / clamav / traefik / web | 1 | chia chung | 1 / 1 / 1,5 / 0,2 / 0,1 GB | MinIO ~100 GB/năm | ClamAV tốn RAM nhất |
| prod | **Tổng máy** | | **8 vCPU** | **16 GB** (dùng ~12) | **200 GB SSD** (mở rộng khi > 70%) | |
| staging | như prod, 1 bản mỗi container | 1 | 2 | 4 GB (ClamAV có thể tắt) | 60 GB | dữ liệu giả |

## Monthly cost estimate
Giá tham khảo VPS trong nước, cần báo giá thật khi chọn nhà cung cấp.
| Item | Option A | Option B | Notes |
|---|---|---|---|
| Compute prod (8 vCPU / 16 GB / 200 GB) | ~2–3 triệu VND | — | ước tính |
| Compute staging (2 vCPU / 4 GB) | ~0,4–0,6 triệu VND | — | ước tính |
| Kho sao lưu khác máy | chờ câu 7 | | |
| Observability | 0 (không giám sát, R-05) | | |
| GitHub Actions / GHCR | 0 (gói miễn phí repo cá nhân/riêng tư có giới hạn phút) | | |
| **Total** | **~2,5–3,6 triệu VND/tháng** + sao lưu | | |

## Scaling triggers
| Signal | Threshold | Action |
|---|---|---|
| Đĩa prod | > 70% | mở rộng ổ đĩa VPS |
| RAM prod | swap thường xuyên | nâng gói VPS (dọc) |
| p95 > 1 s khi k6 trước release | NFR-01 | tối ưu truy vấn / nâng gói |
