# Hệ Thống Container Đa Người Thuê (Multi-Tenant PaaS) Trên Red Hat OpenShift 4

Dự án xây dựng nền tảng điện toán đám mây Container **Đa người thuê (Multi-tenant)** chuẩn Production trên **Red Hat OpenShift 4 (CRC)**, triển khai thực nghiệm hệ thống **Website Quản lý Gara Ô tô 3 tầng** (React 18 SPA + Spring Boot 3.2 + MySQL 8) kết hợp không gian **Tự phục vụ (Self-Service PaaS)** cho nhiều người thuê độc lập.

---

## Kiến Trúc & Tính Năng Cốt Lõi

- **Định danh & Phân quyền Đa người thuê (OAuth + RBAC):** Xác thực qua `HTPasswd` Identity Provider (`htpasswd_provider`), phân tách quyền `edit` độc lập cho `dev-gara` (`tenant-gara`) và `dev-guest` (`tenant-demo`).
- **Khóa trần Tài nguyên (`ResourceQuota` & `LimitRange`):** Chống hiện tượng *Noisy Neighbor*, kiểm soát chặt CPU, RAM, số lượng Pod và PVC của từng Tenant.
- **Bảo mật Container Non-Root (`restricted-v2` SCC):** 100% container (Nginx Unprivileged, Spring Boot JRE 17, MySQL 8 SCLorg) chạy dưới UID ngẫu nhiên lớn (nhóm `0`), lắng nghe cổng `>= 1024` (`8080`, `3306`).
- **Vi phân đoạn Mạng Zero-Trust (`NetworkPolicy` - OVN-Kubernetes):** Chặn hoàn toàn kết nối chéo giữa các Tenant; chỉ cho phép `Ingress Router -> Frontend -> Backend -> MySQL Database` (Database không mở Route ra ngoài).
- **Tự phục hồi & Lưu trữ Bền vững (Self-healing & `PVC`):** Tầng Backend/Frontend chạy High Availability (`2` replicas), tầng Database gắn `PersistentVolumeClaim` (`crc-csi-hostpath-provisioner`), đảm bảo `0%` mất mát dữ liệu khi Pod gặp sự cố.
- **Co giãn Tự động theo tải (`HPA autoscaling/v2`) & Zero-Downtime Rolling Update:** Tự động mở rộng Backend từ `2 -> 5` Pods khi CPU vượt ngưỡng `50%`; cập nhật giao diện `v1 <-> v2` không gián đoạn (`maxSurge: 1, maxUnavailable: 0`).

---

## Cấu Trúc Thư Mục Dự Án

```text
openshift-cloud-platform/
├── ANTIGRAVITY_MASTER_PLAN.md      # Kế hoạch tổng thể 6 giai đoạn triển khai
├── source-gara-app/OTO/            # Mã nguồn Website Quản lý Gara Ô tô đã chuẩn hóa Cloud-Native Non-Root
├── infra/
│   ├── 01-auth/                    # Cấu hình OAuth Cluster & mẫu Secret HTPasswd (đã che mật khẩu)
│   ├── 02-tenants/                 # Khởi tạo Namespace/Project & RBAC RoleBinding cho 2 Tenant
│   ├── 03-quotas/                  # ResourceQuota & LimitRange cho tenant-gara và tenant-demo
│   ├── 04-network-policies/        # 5 chính sách NetworkPolicy cô lập mạng Zero-Trust
│   ├── 05-s2i-builders/            # Đăng ký S2I Builder ImageStreams (Nginx, HTTPD, Node.js, Python)
│   └── cloudflared-config.yml      # Cấu hình mẫu Cloudflare Tunnel mở HTTPS công khai
├── workloads/
│   ├── gara-app/                   # Manifest YAML 3 tầng (Secret/ConfigMap, MySQL PVC, Backend HPA, Frontend Edge TLS Route)
│   └── tenant-demo-samples/        # Kịch bản tự phục vụ cho Tenant 2 (Git S2I, Container Image, Local Binary Build)
├── tests/
│   ├── test-isolation.sh           # Kiểm thử chặn mạng chéo Multi-tenant & bảo vệ Database
│   ├── test-quota.sh               # Kiểm thử khóa trần ResourceQuota (exceeded quota)
│   ├── test-self-healing.sh        # Kiểm thử xóa nóng Pod tự phục hồi & bảo toàn dữ liệu PVC
│   ├── load-test-hpa.js            # Kịch bản k6 bắn tải (10 -> 50 VUs) kích hoạt HPA 2 -> 5 Pods
│   └── reset-before-demo.sh        # Script đưa hệ thống về trạng thái chuẩn trước giờ bảo vệ
└── docs/
    ├── EVIDENCE_LOG.md             # Nhật ký minh chứng thực nghiệm & bảng số liệu báo cáo Chương 4
    ├── DEMO_SCRIPT.md              # Kịch bản trình diễn 10 phút trước Hội đồng bảo vệ
    ├── GUIDE_DEPLOY_NEW_PROJECT.md # Cẩm nang hướng dẫn đẩy dự án mới bất kỳ lên OpenShift
    ├── check-system-ready.ps1      # Script kiểm tra sức khỏe hệ thống sau khi bật lại máy
    └── HOSTS_UPDATE.txt            # Danh sách ánh xạ tên miền nội bộ .apps-crc.testing
```

---

## Tóm Tắt Kết Quả Thực Nghiệm

| Hạng mục Kiểm thử | Công cụ / Script | Kết quả Thực tế |
|---|---|---|
| **Cô lập mạng chéo Tenant** | `tests/test-isolation.sh` | Chặn **100%** truy cập trái phép từ `tenant-demo` sang MySQL & Backend của `tenant-gara` |
| **Khóa trần Tài nguyên** | `tests/test-quota.sh` | Chặn mở rộng vượt hạn mức tại `3/3 Pods` (`exceeded quota: tenant-demo-quota`) |
| **Tự phục hồi & Bền vững PVC** | `tests/test-self-healing.sh` | Website giữ `HTTP 200` khi xóa 1 Pod Backend; MySQL gắn lại PVC sau **23 giây**, bảo toàn **100%** dữ liệu |
| **Co giãn Tự động HPA (`k6`)** | `tests/load-test-hpa.js` | Xử lý **6.064 requests** (`50,42 req/s`), tỷ lệ lỗi **`0,00%`**, `p95 = 547,92 ms`, HPA mở rộng **`2 -> 5 Pods`** |
| **Rolling Update Zero-Downtime** | `trigger-rolling-update.sh` | Chuyển đổi `gara-frontend` `v1 -> v2.0 Cloud` hoàn tất trong **16 giây** không gián đoạn |

Chi tiết số liệu đo đạc đầy đủ được ghi nhận tại [`docs/EVIDENCE_LOG.md`](docs/EVIDENCE_LOG.md).
