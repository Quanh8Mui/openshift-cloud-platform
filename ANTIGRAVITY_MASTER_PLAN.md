# MASTER EXECUTION PLAN: HỆ THỐNG CONTAINER ĐA NGƯỜI THUÊ TRÊN OPENSHIFT 4

> **Hướng dẫn dành cho người dùng (Bạn):**
> 1. Lưu file này vào thư mục gốc dự án (ví dụ: `openshift-cloud-platform/ANTIGRAVITY_MASTER_PLAN.md`).
> 2. Chép mã nguồn Website Quản lý Gara ô tô của bạn vào thư mục `source-gara-app/`.
> 3. Đảm bảo trên Laptop bạn đã đăng nhập sẵn `oc login -u kubeadmin ...` (kiểm tra `oc whoami` trả về `kubeadmin`).
> 4. Mở thư mục dự án bằng **Google Antigravity** và gửi lần lượt từng câu lệnh ngắn ở **Phần 4** để Agent tự động làm từ Phase 1 đến Phase 6.

---

## PHẦN 1: QUY TẮC BẮT BUỘC DÀNH CHO AI AGENT (ANTIGRAVITY RULES)

Khi thực thi bất kỳ giai đoạn nào trong kế hoạch này, Agent **BẮT BUỘC** tuân thủ các quy tắc kỹ thuật sau:

1. **Môi trường đích:** Red Hat OpenShift 4 (CRC) đang chạy trên PC từ xa, điều khiển qua `oc` CLI đã đăng nhập sẵn trên Laptop (IP Tailscale PC: `100.88.13.67`).
2. **Tuyệt đối không dùng tài nguyên cũ của OpenShift 3:** Không dùng `DeploymentConfig`, không dùng `oc cluster up`. Chỉ dùng `Deployment`, `Service`, `Route`, `BuildConfig`, `ImageStream`, `HorizontalPodAutoscaler` (`autoscaling/v2`), `NetworkPolicy`, `ResourceQuota`, `LimitRange`.
3. **Tuân thủ nghiêm ngặt bảo mật Non-Root (SCC `restricted-v2`):**
   - OpenShift chạy mọi container bằng một UID ngẫu nhiên thuộc group `0`.
   - KHÔNG dùng `USER root` khi chạy ứng dụng; KHÔNG dùng cổng đặc quyền `< 1024` (dùng cổng `8080`, `3000`, `5000`...).
   - Mọi thư mục cần ghi trong `Dockerfile` phải cấp quyền group `0`: `chgrp -R 0 <dir> && chmod -R g=u <dir>`.
4. **Build trực tiếp trên OpenShift Internal Registry:** Ưu tiên sử dụng cơ chế Binary Build (`oc new-build --binary` và `oc start-build --from-dir`) để build Dockerfile trực tiếp trên cụm OpenShift. Cách này giúp không cần cài Docker Desktop trên Laptop và không phụ thuộc tài khoản Docker Hub bên ngoài.
5. **Chuẩn Production cho mọi Manifest YAML:**
   - Mọi `Deployment` phải khai báo `resources.requests` và `resources.limits` (bắt buộc cho HPA & ResourceQuota).
   - Mọi `Deployment` phải có `readinessProbe` và `livenessProbe`.
   - Database **KHÔNG ĐƯỢC** mở `Route` công khai, chỉ dùng `Service` loại `ClusterIP` và gắn `PersistentVolumeClaim (PVC)`.
   - Mọi `Route` công khai đều bật mã hóa Edge TLS (`termination: edge`, `insecureEdgeTerminationPolicy: Redirect`).
6. **Kiểm chứng & Ghi nhận minh chứng (Verification-First):**
   - Sau mỗi lệnh `oc apply` / `oc start-build`, phải tự kiểm tra `oc get pods`, `oc rollout status`, `oc logs`. Nếu có lỗi (`CrashLoopBackOff`, `Permission denied`, `ImagePullBackOff`), phải tự đọc log, sửa file và triển khai lại cho đến khi 100% Pod đạt trạng thái `Running (1/1)`.
   - Ghi toàn bộ kết quả quan trọng, lệnh đã chạy và số liệu đo đạc bằng **Tiếng Việt** vào file `docs/EVIDENCE_LOG.md` để người dùng đưa vào Chương 4 báo cáo đồ án.

---

## PHẦN 2: CẤU TRÚC THƯ MỤC DỰ ÁN MỤC TIÊU

```text
openshift-cloud-platform/
├── ANTIGRAVITY_MASTER_PLAN.md    # File kế hoạch này
├── source-gara-app/              # Mã nguồn Website Quản lý Gara ô tô (người dùng đã chép sẵn)
├── infra/
│   ├── 01-auth/                  # Cấu hình HTPasswd & OAuth (tạo user dev-gara, dev-guest)
│   ├── 02-tenants/               # Project & RBAC RoleBinding cho 2 tenant
│   ├── 03-quotas/                # ResourceQuota & LimitRange
│   └── 04-network-policies/      # NetworkPolicy cô lập mạng Multi-tenant & Database
├── workloads/
│   ├── gara-app/                 # Manifest YAML 3 tầng cho Tenant 1 (Gara ô tô)
│   │   ├── 01-config-secret.yaml
│   │   ├── 02-database-pvc.yaml
│   │   ├── 03-backend-deploy-hpa.yaml
│   │   ├── 04-frontend-route.yaml
│   │   └── trigger-rolling-update.sh
│   └── tenant-demo-samples/      # Kịch bản S2I Git & Image mẫu cho Tenant 2
├── tests/
│   ├── test-isolation.sh         # Kiểm thử chặn mạng chéo giữa 2 tenant
│   ├── test-quota.sh             # Kiểm thử chặn vượt trần tài nguyên
│   ├── test-self-healing.sh      # Kiểm thử xóa Pod tự phục hồi & bền vững PVC
│   ├── load-test-hpa.js          # Script k6 bắn tải kích hoạt HPA
│   └── reset-before-demo.sh      # Script đưa hệ thống về trạng thái sạch trước giờ bảo vệ
└── docs/
    ├── EVIDENCE_LOG.md           # Nhật ký minh chứng & số liệu báo cáo
    ├── DEMO_SCRIPT.md            # Kịch bản trình diễn 10 phút trước hội đồng
    └── HOSTS_UPDATE.txt          # Danh sách tên miền Route mới cần thêm vào file hosts Windows
```

---

## PHẦN 3: CHI TIẾT 6 GIAI ĐOẠN THỰC THI TỰ ĐỘNG

### PHASE 1: Kiểm tra cụm & Dựng hạ tầng Đa người thuê (Multi-tenant)
- **Mục tiêu:** Thiết lập hệ thống xác thực người dùng, tạo 2 không gian làm việc cô lập hoàn toàn kèm phân quyền RBAC và khóa trần tài nguyên.
- **Công việc Agent cần làm:**
  1. Tạo toàn bộ cây thư mục dự án ở Phần 2.
  2. Chạy `oc whoami`, `oc version`, `oc get nodes`, `oc get sc`, `oc get co` để kiểm tra sức khỏe cụm và ghi nhận tên `StorageClass` mặc định vào `docs/EVIDENCE_LOG.md`.
  3. Tạo file `htpasswd` (dùng Python `bcrypt`/script hoặc công cụ có sẵn trên máy) chứa 2 tài khoản:
     - `dev-gara` / mật khẩu: `Gara@2026`
     - `dev-guest` / mật khẩu: `Guest@2026`
  4. Tạo Secret `htpass-secret` trong `openshift-config`, cấu hình `OAuth/cluster` thêm Identity Provider `htpasswd_provider`, lưu manifest mẫu (đã che mật khẩu) vào `infra/01-auth/`. Chờ Pod xác thực trong `openshift-authentication` khởi động lại hoàn tất.
  5. Tạo 2 Project và phân quyền RBAC trong `infra/02-tenants/`:
     - Project `tenant-gara`: gán role `edit` cho user `dev-gara`.
     - Project `tenant-demo`: gán role `edit` cho user `dev-guest`.
  6. Áp hạn mức tài nguyên trong `infra/03-quotas/`:
     - `tenant-gara`: `ResourceQuota` (requests.cpu: `2`, limits.cpu: `4`, requests.memory: `2Gi`, limits.memory: `4Gi`, pods: `10`, persistentvolumeclaims: `3`) + `LimitRange`.
     - `tenant-demo`: `ResourceQuota` nhỏ để dễ demo lỗi vượt trần (requests.cpu: `500m`, limits.cpu: `1`, requests.memory: `512Mi`, limits.memory: `1Gi`, pods: `3`, persistentvolumeclaims: `1`) + `LimitRange` (defaultRequest: 100m/128Mi, defaultLimit: 250m/256Mi).
  7. Kiểm chứng đăng nhập thử bằng `dev-gara` (chỉ thấy `tenant-gara`) và `dev-guest` (chỉ thấy `tenant-demo`), sau đó đăng nhập lại `kubeadmin`.

---

### PHASE 2: Phân tích & Đóng gói Container chuẩn Non-root cho Website Gara ô tô
- **Mục tiêu:** Chuẩn hóa mã nguồn trong `source-gara-app/` sang chuẩn Cloud-Native và build sẵn 2 Image (`gara-backend:v1`, `gara-frontend:v1`) lên OpenShift Internal Registry của `tenant-gara`.
- **Công việc Agent cần làm:**
  1. Quét thư mục `source-gara-app/` để xác định rõ Tech Stack (Frontend, Backend, Database, biến môi trường, port).
  2. Chỉnh sửa tối thiểu mã nguồn (không làm hỏng nghiệp vụ):
     - Backend đọc chuỗi kết nối Database, Port và CORS từ biến môi trường (xóa hardcode `localhost`).
     - Frontend gọi API qua đường dẫn tương đối `/api` (hoặc biến môi trường chuẩn) để đi qua Nginx Reverse Proxy.
     - Bổ sung vào Backend 2 endpoint:
       - `GET /healthz`: trả về HTTP 200 `{ "status": "ok" }`.
       - `GET /api/stress?ms=250`: chạy vòng lặp tính toán CPU trong `ms` mili-giây rồi trả về HTTP 200 (phục vụ test HPA).
  3. Viết `Dockerfile` Multi-stage chuẩn Non-root cho Frontend (dùng `nginxinc/nginx-unprivileged:alpine`, port `8080`, cấu hình `nginx.conf` có `try_files` cho SPA và `location /api/` proxy sang `http://gara-backend-svc:8080`) và Backend (lắng nghe cổng `8080`, cấp quyền `chgrp -R 0` & `chmod -R g=u`, chạy `USER 1001`).
  4. Dùng OpenShift Binary Build trong project `tenant-gara` để build trực tiếp 2 Image lên Internal Registry (không cần Docker Hub):
     - `oc new-build --name=gara-backend --binary --strategy=docker -n tenant-gara` -> `oc start-build gara-backend --from-dir=... --follow -n tenant-gara`
     - `oc new-build --name=gara-frontend --binary --strategy=docker -n tenant-gara` -> `oc start-build gara-frontend --from-dir=... --follow -n tenant-gara`
  5. Gắn tag `:v1` cho cả 2 `ImageStream` và xác nhận build thành công 100%.

---

### PHASE 3: Triển khai hệ thống 3 tầng Gara ô tô, Bảo mật & Co giãn (HPA)
- **Mục tiêu:** Vận hành hoàn chỉnh Website Gara ô tô trên `tenant-gara` với đầy đủ tính năng Cloud (PVC, Secret, HPA, Edge TLS Route, NetworkPolicy).
- **Công việc Agent cần làm:**
  1. Tạo và áp dụng các file YAML trong `workloads/gara-app/`:
     - `01-config-secret.yaml`: `Secret` (mật khẩu DB, JWT secret) và `ConfigMap` (biến môi trường, script init DB nếu cần).
     - `02-database-pvc.yaml`: `PVC` (`2Gi`, dùng StorageClass mặc định), `Deployment` Database tương thích non-root OpenShift (strategy: `Recreate`, mount PVC), `Service` `gara-db-svc` (`ClusterIP`, không tạo Route).
     - `03-backend-deploy-hpa.yaml`: `Deployment` `gara-backend` (2 replicas, image từ `ImageStream` nội bộ `gara-backend:v1`, `requests/limits`, `readinessProbe` & `livenessProbe` trỏ `/healthz`), `Service` `gara-backend-svc`, và `HorizontalPodAutoscaler` (`minReplicas: 2`, `maxReplicas: 5`, target CPU `50%`).
     - `04-frontend-route.yaml`: `Deployment` `gara-frontend` (2 replicas, image `gara-frontend:v1`), `Service` `gara-frontend-svc`, và `Route` `gara-web-route` bật Edge TLS.
  2. Tạo và áp dụng `infra/04-network-policies/tenant-isolation.yaml`:
     - Trong `tenant-gara`: chặn truy cập chéo namespace; chỉ cho Ingress Router vào `gara-frontend`, chỉ cho `gara-frontend` vào `gara-backend`, và chỉ cho `gara-backend` vào cổng của `gara-db`.
     - Trong `tenant-demo`: chặn truy cập sang `tenant-gara` và ngược lại.
  3. Theo dõi đến khi mọi Pod đều `Running (1/1)`, lấy tên miền của `gara-web-route` ghi vào `docs/HOSTS_UPDATE.txt` (nhắc người dùng thêm vào file `hosts` Windows nếu cần mở bằng trình duyệt), đồng thời test bằng `curl -k` từ terminal để xác nhận web và API hoạt động bình thường.

---

### PHASE 4: Luồng Tự phục vụ (Deploy dự án bất kỳ) & Cập nhật không gián đoạn
- **Mục tiêu:** Chứng minh nền tảng OpenShift cho phép người dùng khác (`dev-guest`) tự deploy bất kỳ dự án nào, đồng thời chuẩn bị bản `v2` để demo Rolling Update không downtime.
- **Công việc Agent cần làm:**
  1. Tạo 2 kịch bản mẫu trong `workloads/tenant-demo-samples/` cho `tenant-demo` (user `dev-guest`):
     - Kịch bản A (S2I từ Git): Script triển khai một repo Git mẫu (Node.js/Python nhẹ) bằng `oc new-app` + `oc create route edge`, chứng minh OpenShift tự kéo code, build và chạy.
     - Kịch bản B (Docker Image): Script triển khai nhanh `nginxinc/nginx-unprivileged:alpine` + `Route` Edge TLS.
  2. Chạy thử Kịch bản B trên `tenant-demo` để lấy sẵn 1 Pod chạy cho bài test cô lập mạng ở Phase 5, ghi tên miền Route vào `docs/HOSTS_UPDATE.txt`.
  3. Tạo bản cập nhật nhẹ `gara-frontend:v2` (đổi dòng tiêu đề/banner nhỏ có chữ `v2.0 Cloud`), build lên Internal Registry, và viết script `workloads/gara-app/trigger-rolling-update.sh` (hỗ trợ chuyển nhanh giữa `v1` và `v2` không downtime).

---

### PHASE 5: Kiểm thử thực nghiệm tự động & Xuất số liệu báo cáo
- **Mục tiêu:** Chạy 4 bài kiểm thử tự động và xuất toàn bộ bằng chứng, bảng số liệu vào `docs/EVIDENCE_LOG.md`.
- **Công việc Agent cần làm:**
  1. Viết và chạy `tests/test-isolation.sh`: Từ Pod trong `tenant-demo`, thử kết nối tới `gara-db-svc.tenant-gara.svc.cluster.local` -> chứng minh bị chặn hoàn toàn; trong khi `gara-backend` trong `tenant-gara` kết nối tới DB thành công.
  2. Viết và chạy `tests/test-quota.sh`: Dùng quyền `dev-guest` thử scale Deployment trong `tenant-demo` lên `6` replicas (vượt trần `pods: 3`) -> trích xuất log lỗi `exceeded quota` -> scale trả về `1`.
  3. Viết và chạy `tests/test-self-healing.sh`: Kiểm tra dữ liệu mẫu qua API -> xóa nóng 1 Pod `gara-backend` và Pod `gara-db` -> đo chính xác số giây tự phục hồi -> kiểm tra lại dữ liệu mẫu vẫn còn nguyên 100% nhờ PVC.
  4. Viết và chạy `tests/load-test-hpa.js` (bằng `k6`): Bắn tải tăng dần (10 -> 50 VUs trong 2 phút) vào `https://<gara-web-route>/api/stress?ms=250` (bật `insecureSkipTLSVerify: true`), song song ghi log `oc get hpa -n tenant-gara` mỗi 10 giây. Ghi lại bảng thống kê (CPU %, số Pod tăng từ 2 lên 4–5, tổng request, error rate, p95 latency) vào `docs/EVIDENCE_LOG.md`.

---

### PHASE 6: Hoàn thiện Kịch bản Demo bảo vệ & Script Reset
- **Mục tiêu:** Chuẩn bị sẵn sàng mọi thứ cho buổi bảo vệ 10 phút trước hội đồng.
- **Công việc Agent cần làm:**
  1. Tạo file `docs/DEMO_SCRIPT.md` viết chi tiết từng bước trình diễn 10 phút (5 phần: Admin Console & Quota → User `dev-gara` & Web Gara ô tô → Xóa Pod Self-healing & PVC → Bắn tải HPA & Rolling Update v1→v2 → User `dev-guest` tự deploy dự án bất kỳ qua `+Add -> Import from Git`).
  2. Tạo file `tests/reset-before-demo.sh` để trước giờ bảo vệ 15 phút chỉ cần chạy 1 lệnh là hệ thống tự đưa `gara-frontend` về `v1`, `gara-backend` về `2` replicas, và dọn sạch tài nguyên test thừa trong `tenant-demo`.
  3. Tạo file cấu hình mẫu Cloudflare Tunnel (`infra/cloudflared-config.yml`) phòng trường hợp cần mở link HTTPS công khai cho giảng viên truy cập từ điện thoại.
