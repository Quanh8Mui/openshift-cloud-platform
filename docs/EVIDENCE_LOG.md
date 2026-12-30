# NHẬT KÝ MINH CHỨNG THỰC NGHIỆM & SỐ LIỆU BÁO CÁO (CHƯƠNG 4)

**Đề tài:** Xây dựng Hệ thống Container Đa người thuê (Multi-tenant) trên nền tảng Red Hat OpenShift 4  
**Ứng dụng thực nghiệm:** Hệ thống Quản lý Gara Ô tô (3 tầng: React SPA + Spring Boot 3.2 + MySQL 8)  
**Thời gian ghi nhận:** 30/12/2026  

---

## 1. GIAI ĐOẠN 1: KIỂM TRA SỨC KHỎE CỤM & HẠ TẦNG ĐA NGƯỜI THUÊ (MULTI-TENANT)

### 1.1. Thông tin cụm OpenShift & StorageClass mặc định
- **Tài khoản quản trị thực thi (`oc whoami`):** `kubeadmin`
- **API Server:** `https://api.crc.testing:6443`
- **Phiên bản hệ thống (`oc version`):**
  - OpenShift Client: `5.0.6` (Kustomize `v5.8.1`)
  - OpenShift Server: `5.0.3`
  - Kubernetes Engine: `v1.36.6`
- **Trạng thái Node (`oc get nodes`):**

| Tên Node | Trạng thái | Vai trò (Roles) | Phiên bản K8s | Thời gian hoạt động |
|---|---|---|---|---|
| `crc` | `Ready` | `control-plane,master,worker` | `v1.36.6` | `29d` |

- **StorageClass mặc định (`oc get sc`):**
  - Tên StorageClass mặc định: **`crc-csi-hostpath-provisioner`** *(default)*
  - Provisioner: `kubevirt.io.hostpath-provisioner`
  - ReclaimPolicy: `Retain` | VolumeBindingMode: `WaitForFirstConsumer`
- **Sức khỏe các ClusterOperator (`oc get co`):** 25/25 ClusterOperator (`authentication`, `console`, `dns`, `etcd`, `image-registry`, `ingress`, `kube-apiserver`, `monitoring`, `network`, `service-ca`...) đều đạt trạng thái `AVAILABLE=True`, `PROGRESSING=False`, `DEGRADED=False`.

### 1.2. Cấu hình xác thực người dùng HTPasswd & OAuth
- Đã tạo mã băm mật khẩu chuẩn `bcrypt` (`$2y$10$...`) cho 2 tài khoản người thuê:
  - `dev-gara` (Chủ sở hữu Tenant 1 - Hệ thống Quản lý Gara Ô tô)
  - `dev-guest` (Chủ sở hữu Tenant 2 - Không gian Tự phục vụ Demo)
- Đã tách Secret mặc định của CRC sang `crc-default-htpass-secret` để bảo toàn tài khoản `kubeadmin`/`developer`, đồng thời cấu hình Secret `htpass-secret` trong `openshift-config` và bổ sung Identity Provider `htpasswd_provider` vào `OAuth/cluster` (xem manifest tại `infra/01-auth/`).
- Kết quả rollout Pod xác thực: `deployment "oauth-openshift" successfully rolled out`.

### 1.3. Phân tách Không gian làm việc (Project), RBAC & Trần tài nguyên (ResourceQuota / LimitRange)
- **Các lệnh đã thực thi:**
  ```bash
  oc apply -f infra/02-tenants/ -f infra/03-quotas/
  oc rollout status deployment/oauth-openshift -n openshift-authentication
  ```
- **Bảng tổng hợp hạn mức tài nguyên (ResourceQuota & LimitRange):**

| Thông số hạn mức | Project `tenant-gara` (User: `dev-gara`, Role: `edit`) | Project `tenant-demo` (User: `dev-guest`, Role: `edit`) |
|---|---|---|
| `requests.cpu` | `2` cores | `500m` |
| `limits.cpu` | `4` cores | `1` core |
| `requests.memory` | `2Gi` | `512Mi` |
| `limits.memory` | `4Gi` | `1Gi` |
| `pods` tối đa | `10` Pods | `3` Pods |
| `persistentvolumeclaims` | `3` PVCs | `1` PVC |
| `LimitRange` Default Request | `100m` CPU / `256Mi` RAM | `100m` CPU / `128Mi` RAM |
| `LimitRange` Default Limit | `1` CPU / `1Gi` RAM | `400m` CPU / `448Mi` RAM |

### 1.4. Kiểm chứng đăng nhập & Cô lập quyền truy cập RBAC
- Đăng nhập bằng `dev-gara`:
  ```text
  Login successful.
  You have one project on this server: "tenant-gara"
  Using project "tenant-gara".
  ```
- Đăng nhập bằng `dev-guest`:
  ```text
  Login successful.
  You have one project on this server: "tenant-demo"
  Using project "tenant-demo".
  ```
- Danh sách Identity ghi nhận trên cụm (`oc get users,identities`):
  - `user/dev-gara` ↔ `htpasswd_provider:dev-gara`
  - `user/dev-guest` ↔ `htpasswd_provider:dev-guest`
  - Phiên quản trị chính đã xác nhận quay lại `kubeadmin` (`oc whoami` = `kubeadmin`).

---

## 2. GIAI ĐOẠN 2: PHÂN TÍCH & ĐÓNG GÓI CONTAINER CHUẨN NON-ROOT (OPENSHIFT `restricted-v2` SCC)

### 2.1. Xác định Tech Stack của Website Quản lý Gara Ô tô (`source-gara-app/OTO`)
- **Tầng Giao diện (Frontend):** React 18, TypeScript, Vite 5, Recharts, XLSX; gọi API tương đối qua `/api/*`.
- **Tầng Nghiệp vụ (Backend):** Java 17, Spring Boot 3.2.5, Spring Security + JWT, Spring Data JPA / Hibernate, Flyway Migration, Swagger OpenAPI.
- **Tầng Cơ sở dữ liệu (Database):** MySQL 8.0 (`oto`), tự động khởi tạo schema qua Flyway `V1__init_schema.sql` và dữ liệu mẫu qua `DataInitializer`.

### 2.2. Cải tiến Cloud-Native & Bảo mật Non-Root
1. **Loại bỏ phụ thuộc `localhost` & Chuẩn hóa Biến môi trường:**
   - Cấu hình `application.yml` và `PublicVnpayCallbackController.java` đọc hoàn toàn từ biến môi trường (`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT=8080`, `CORS_ORIGINS`, `JWT_SECRET`, `FRONTEND_URL`).
   - Cấu hình `SecurityConfig.java` dùng `setAllowedOriginPatterns` và mở quyền truy cập public cho `/healthz`, `/api/stress`.
2. **Bổ sung Endpoint Giám sát & Kiểm thử Co giãn (HPA):**
   - Tạo `CloudHealthStressController.java`:
     - `GET /healthz`: trả về HTTP 200 `{"status":"ok"}` cho Kubernetes `readinessProbe` & `livenessProbe`.
     - `GET /api/stress?ms=250`: thực hiện vòng lặp tính toán lượng giác tiêu thụ CPU thực tế trong `250ms` phục vụ kiểm thử tải HPA.
3. **Đóng gói Multi-stage Dockerfile chuẩn Non-Root (`restricted-v2`):**
   - **Backend (`source-gara-app/OTO/backend/Dockerfile`):** Build bằng `maven:3.9.6-eclipse-temurin-17-alpine`, chạy runtime trên `eclipse-temurin:17-jre-alpine` ở cổng `8080`, cấp quyền `chgrp -R 0 /app && chmod -R g=u /app`, chạy dưới `USER 1001`.
   - **Frontend (`source-gara-app/OTO/frontend/Dockerfile` & `nginx.conf`):** Build bundle tĩnh bằng `node:20-alpine`, chạy runtime trên `nginxinc/nginx-unprivileged:alpine` ở cổng `8080`, cấp quyền group `0` (`g=u`) cho các thư mục cache/run/log, cấu hình `try_files` cho React SPA và Reverse Proxy `/api/` sang Service nội bộ `http://gara-backend-svc:8080/api/`.

### 2.3. Kết quả Binary Build trực tiếp trên OpenShift Internal Registry
- **Các lệnh thực thi:**
  ```bash
  oc new-build --name=gara-backend --binary --strategy=docker -n tenant-gara
  oc new-build --name=gara-frontend --binary --strategy=docker -n tenant-gara
  oc start-build gara-backend --from-dir=source-gara-app/OTO/backend --follow -n tenant-gara
  oc start-build gara-frontend --from-dir=source-gara-app/OTO/frontend --follow -n tenant-gara
  oc tag gara-backend:latest gara-backend:v1 -n tenant-gara
  oc tag gara-frontend:latest gara-frontend:v1 -n tenant-gara
  ```
- **Kết quả ghi nhận (`oc get builds,is -n tenant-gara`):**

| Tên Build / ImageStream | Chiến lược | Trạng thái | Thời gian Build | Tag trên Internal Registry |
|---|---|---|---|---|
| `gara-backend-1` (`is/gara-backend`) | Docker Binary | `Complete` | `3m50s` | `v1`, `latest` (`sha256:e5144d5dbb2d...`) |
| `gara-frontend-1` (`is/gara-frontend`) | Docker Binary | `Complete` | `2m22s` | `v1`, `latest` (`sha256:0d134dd2651d...`) |

---

## 3. GIAI ĐOẠN 3: TRIỂN KHAI KIẾN TRÚC 3 TẦNG GARA Ô TÔ, BẢO MẬT ZERO-TRUST & CO GIÃN TỰ ĐỘNG (HPA)

### 3.1. Danh sách Tài nguyên Sản xuất (Production Manifests) trên `tenant-gara`
- **Các lệnh triển khai:**
  ```bash
  oc apply -f workloads/gara-app/01-config-secret.yaml
  oc apply -f workloads/gara-app/02-database-pvc.yaml
  oc apply -f infra/04-network-policies/tenant-isolation.yaml
  oc apply -f workloads/gara-app/03-backend-deploy-hpa.yaml
  oc apply -f workloads/gara-app/04-frontend-route.yaml
  ```
- **Bảng thông số kiến trúc 3 tầng đã vận hành (`oc get pods,svc,route,pvc,hpa -n tenant-gara`):**

| Tầng (Tier) | Tên Deployment / Số Pod | Image Vận hành | Service / Port | Bảo mật & Lưu trữ / Co giãn |
|---|---|---|---|---|
| **Frontend** | `gara-frontend` (`2/2 Running`) | `tenant-gara/gara-frontend:v1` | `gara-frontend-svc` (`8080/TCP`) | Route `gara-web-route` (**Edge TLS + Redirect HTTP$\rightarrow$HTTPS**) |
| **Backend** | `gara-backend` (`2/2 Running`) | `tenant-gara/gara-backend:v1` | `gara-backend-svc` (`8080/TCP`) | `HPA autoscaling/v2` (`min: 2`, `max: 5`, target CPU `50%`) |
| **Database** | `gara-db` (`1/1 Running`) | `quay.io/sclorg/mysql-80-c9s:latest` | `gara-db-svc` (`3306/TCP` - **Không mở Route**) | Gắn `PVC gara-db-pvc` (`Bound` trên `crc-csi-hostpath-provisioner`) |

### 3.2. Bằng chứng Bảo mật Non-Root (`restricted-v2` SCC)
Kiểm tra trực tiếp định danh tiến trình bên trong cả 3 tầng container (`oc exec ... -- id`):
```text
gara-backend  : uid=1000650000(1000650000) gid=0(root) groups=0(root),1000650000
gara-frontend : uid=1000650000(1000650000) gid=0(root) groups=0(root),1000650000
gara-db       : uid=1000650000(1000650000) gid=0(root) groups=0(root),1000650000
```
*(100% container chạy dưới UID ngẫu nhiên `1000650000` được cấp riêng cho namespace `tenant-gara`, tuyệt đối không chạy quyền `root`).*

### 3.3. Vi phân đoạn Mạng Zero-Trust (`NetworkPolicy` - OVN-Kubernetes)
Đã áp dụng 5 chính sách `NetworkPolicy` tại `infra/04-network-policies/tenant-isolation.yaml`:
1. `default-deny-ingress` (`tenant-gara`): Chặn mặc định toàn bộ lưu lượng mạng đi vào `tenant-gara`.
2. `allow-router-to-frontend` (`tenant-gara`): Chỉ mở cổng `8080` trên `gara-frontend` cho OpenShift Ingress Router (`network.openshift.io/policy-group: ingress`).
3. `allow-frontend-to-backend` (`tenant-gara`): Chỉ cho phép Pod `gara-frontend` cùng namespace gọi cổng `8080` của `gara-backend`.
4. `allow-backend-to-database` (`tenant-gara`): Chỉ cho phép Pod `gara-backend` cùng namespace gọi cổng `3306` của `gara-db`.
5. `isolate-tenant-demo-ingress` (`tenant-demo`): Cô lập hoàn toàn `tenant-demo` không nhận kết nối chéo từ `tenant-gara`.

### 3.4. Kiểm chứng Kết nối HTTPS Edge TLS & Nghiệp vụ API thực tế
- **Tên miền Route công khai:** `https://gara-web-route-tenant-gara.apps-crc.testing`
- **Kiểm tra Healthcheck (`/healthz`):** `{"status":"ok"}` (HTTP 200)
- **Kiểm tra truy vấn dữ liệu từ MySQL qua chuỗi Router $\rightarrow$ Nginx $\rightarrow$ Spring Boot $\rightarrow$ MySQL (`/api/public/catalog/services`):**
  ```json
  [
    {"id":2,"code":"BD-40K","name":"Bảo dưỡng 40.000 km","description":"Định kỳ theo hãng","basePrice":2100000.00},
    {"id":1,"code":"BD-50K","name":"Bảo dưỡng 50.000 km","description":"Lọc dầu, lọc gió, kiểm tra tổng quát","basePrice":2500000.00},
    {"id":3,"code":"CHK-GEN","name":"Kiểm tra tổng quát","description":"Đọc lỗi, kiểm tra cơ bản","basePrice":350000.00}
  ]
  ```
- **Kiểm tra Endpoint tạo tải CPU (`/api/stress?ms=250`):**
  ```json
  {"status":"ok","requestedMs":250,"elapsedMs":260,"iterations":4551,"checksum":-381.001}
  ```

---

## 4. GIAI ĐOẠN 4: LUỒNG TỰ PHỤC VỤ (SELF-SERVICE PAAS) & CẬP NHẬT KHÔNG GIÁN ĐOẠN (ROLLING UPDATE)

### 4.1. Triển khai Dịch vụ Tự phục vụ trên `tenant-demo` (`dev-guest`)
- Đã xây dựng 2 kịch bản tự phục vụ trong `workloads/tenant-demo-samples/`:
  - **Kịch bản A (`scenario-a-s2i-git.sh`):** Triển khai tự động ứng dụng từ kho mã nguồn Git bất kỳ qua cơ chế OpenShift Source-to-Image (`oc new-app` + `oc create route edge`).
  - **Kịch bản B (`scenario-b-docker-image.yaml` & `.sh`):** Triển khai container chuẩn Non-root `nginxinc/nginx-unprivileged:alpine` cổng `8080` kèm `Route` Edge TLS.
- **Kết quả vận hành thực tế Kịch bản B trên `tenant-demo`:**
  - Pod: `guest-nginx-demo-6b469b585f-tgf64` đạt `1/1 Running` (`0` restarts).
  - Route HTTPS: `https://guest-nginx-route-tenant-demo.apps-crc.testing` phản hồi `HTTP/1.1 200 OK` (`nginx/1.31.7`).
  - Đã cập nhật cả 2 tên miền Route vào `docs/HOSTS_UPDATE.txt`.

### 4.2. Đóng gói `gara-frontend:v2` & Kiểm chứng Rolling Update (Zero-Downtime)
- Cập nhật giao diện & tiêu đề trang lên phiên bản **`OTO Garage v2.0 Cloud`**, thực hiện Binary Build (`build/gara-frontend-2`, thời gian `1m56s`) và gắn tag `:v2` trên Internal Registry (`sha256:f38be3f62422...`), giữ nguyên `:v1` (`sha256:0d134dd2651d...`).
- Thực thi `workloads/gara-app/trigger-rolling-update.sh v2`:
  - Thời gian hoàn tất chuyển đổi toàn bộ 2 Pod sang `v2`: **`16 giây`**.
  - Chiến lược `maxSurge: 1, maxUnavailable: 0` đảm bảo Pod mới đạt `Ready` trước khi Pod cũ `Terminating`, không gây gián đoạn truy cập (`<title>OTO Garage v2.0 Cloud — Quản lý gara ô tô</title>`).

---

## 5. GIAI ĐOẠN 5: KIỂM THỬ THỰC NGHIỆM TỰ ĐỘNG & PHÂN TÍCH SỐ LIỆU ĐÁNH GIÁ

### 5.1. Bài kiểm thử 1: Cô lập mạng Đa người thuê & Vi phân đoạn Database (`tests/test-isolation.sh`)
- **Lệnh thực thi:** `bash tests/test-isolation.sh`
- **Kết quả đo đạc thực tế:**

| Kịch bản kết nối | Nguồn (Source Pod) | Đích (Target Service:Port) | Kết quả thực tế | Đánh giá |
|---|---|---|---|---|
| Truy cập chéo trái phép vào DB | `guest-nginx-demo` (`tenant-demo`) | `gara-db-svc.tenant-gara.svc:3306` | `Operation timed out` (DROP sau `5s`) | **ĐẠT (Bị chặn 100%)** |
| Truy cập chéo trái phép vào API nội bộ | `guest-nginx-demo` (`tenant-demo`) | `gara-backend-svc.tenant-gara.svc:8080` | `Operation timed out` (DROP sau `5s`) | **ĐẠT (Bị chặn 100%)** |
| Kết nối hợp lệ nội bộ đúng phân tầng | `gara-backend` (`tenant-gara`) | `gara-db-svc.tenant-gara.svc:3306` | `(10.217.5.254:3306) open` (`<10ms`) | **ĐẠT (Thông suốt)** |

---

### 5.2. Bài kiểm thử 2: Kiểm soát Trần tài nguyên Đa người thuê (`tests/test-quota.sh`)
- **Lệnh thực thi:** `bash tests/test-quota.sh` (đăng nhập phiên thực tế bằng tài khoản `dev-guest`).
- **Thao tác:** Thử nhân bản `deployment/guest-nginx-demo` lên `6` replicas (vượt giới hạn cứng `pods: 3` của `tenant-demo-quota`).
- **Trạng thái sử dụng bị khóa cứng ở mức trần (`oc get resourcequota -n tenant-demo`):**
  - `pods: 3/3` | `requests.cpu: 300m/500m` | `requests.memory: 384Mi/512Mi` | `limits.cpu: 750m/1` | `limits.memory: 768Mi/1Gi`
- **Thông điệp chặn từ Admission Controller trích xuất trực tiếp từ Event log:**
  ```text
  Warning  FailedCreate  replicaset/guest-nginx-demo-6b469b585f
  Error creating: pods "guest-nginx-demo-6b469b585f-7drvj" is forbidden:
  exceeded quota: tenant-demo-quota, requested: pods=1, used: pods=3, limited: pods=3
  ```
- Sau kiểm thử, script tự động đưa `guest-nginx-demo` về `1` replica ổn định.

---

### 5.3. Bài kiểm thử 3: Tự phục hồi (Self-healing) & Bền vững dữ liệu trên PVC (`tests/test-self-healing.sh`)
- **Lệnh thực thi:** `bash tests/test-self-healing.sh`
- **Quy trình & Số liệu thực nghiệm:**
  1. **Trước khi gây lỗi:** Truy vấn API ghi nhận `3` dịch vụ mẫu; đồng thời đăng ký mới tài khoản khách hàng `pvc.verify.1798568734@garage.local` lưu trực tiếp xuống ổ đĩa `gara-db-pvc`.
  2. **Xóa nóng Pod Backend (`oc delete pod gara-backend-66c87758cc-hgtbm`):**
     - Phản hồi HTTP của Website ngay tại thời điểm Pod bị xóa: **`HTTP 200 OK`** *(không gián đoạn dịch vụ nhờ Pod replica thứ 2 đang hoạt động song song)*.
     - Thời gian Kubernetes tự khởi tạo lại Pod Spring Boot mới và vượt qua `readinessProbe /healthz` đạt `2/2 Ready`: **`66 giây`**.
  3. **Xóa nóng Pod Database MySQL (`oc delete pod gara-db-784c84d7f9-828lc`):**
     - Thời gian OpenShift hủy Pod cũ, tạo Pod MySQL mới (`gara-db-784c84d7f9-5xp9d`), gắn lại `PVC gara-db-pvc` và đạt `1/1 Ready`: **`23 giây`**.
  4. **Đối chiếu toàn vẹn dữ liệu sau sự cố:**
     - Danh mục dịch vụ: giữ nguyên `3/3` bản ghi.
     - Đăng nhập thử lại qua `POST /api/auth/login` bằng tài khoản `pvc.verify.1798568734@garage.local` thành công 100% $\rightarrow$ **Tỷ lệ bảo toàn dữ liệu trên PVC đạt 100% (`0` mất mát dữ liệu)**.

---

### 5.4. Bài kiểm thử 4: Bắn tải Hiệu năng & Tự động Co giãn Ngang HPA (`tests/load-test-hpa.js`)
- **Công cụ & Kịch bản:** `k6` bắn tải HTTPS (`insecureSkipTLSVerify: true`) vào `https://gara-web-route-tenant-gara.apps-crc.testing/api/stress?ms=250` trong **2 phút (120 giây)** theo 4 giai đoạn: `0 -> 10 VUs (20s)` $\rightarrow$ `10 -> 30 VUs (40s)` $\rightarrow$ `30 -> 50 VUs (45s)` $\rightarrow$ `50 -> 0 VUs (15s)`.

#### Bảng 5.4a: Diễn biến Co giãn Tự động HPA (`oc get hpa gara-backend-hpa -n tenant-gara` mỗi 10 giây)

| Thời điểm | Giờ hệ thống | Mức sử dụng CPU / Ngưỡng (`TARGETS`) | Cấu hình `MIN / MAX` | Số Replica HPA quyết định | Tổng số Pod Backend hoạt động |
|---|---|---|---|---|---|
| `T+0s` | `01:31:46` | `1% / 50%` | `2 / 5` | `2` | `2` |
| `T+10s` | `01:31:57` | `2% / 50%` | `2 / 5` | `2` | `2` |
| `T+21s` | `01:32:07` | `2% / 50%` | `2 / 5` | `2` | `2` |
| `T+31s` | `01:32:18` | `27% / 50%` | `2 / 5` | `2` | `2` |
| `T+42s` | `01:32:28` | **`220% / 50%`** | `2 / 5` | `2` $\rightarrow$ `4` | **`4`** *(Đợt mở rộng 1)* |
| `T+52s` | `01:32:39` | **`249% / 50%`** | `2 / 5` | **`4`** $\rightarrow$ **`5`** | **`5`** *(Đạt trần `maxReplicas`)* |
| `T+63s` | `01:32:49` | `249% / 50%` | `2 / 5` | `4` $\rightarrow$ `5` | **`5`** |
| `T+73s` | `01:32:59` | `250% / 50%` | `2 / 5` | **`5`** | **`5/5 Ready`** |
| `T+83s` | `01:33:10` | `250% / 50%` | `2 / 5` | **`5`** | **`5/5 Ready`** |
| `T+94s` | `01:33:20` | `250% / 50%` | `2 / 5` | **`5`** | **`5/5 Ready`** |
| `T+104s` | `01:33:31` | `250% / 50%` | `2 / 5` | **`5`** | **`5/5 Ready`** |
| `T+115s` | `01:33:41` | `250% / 50%` | `2 / 5` | **`5`** | **`5/5 Ready`** |
| `T+125s` | `01:33:51` | `250% / 50%` | `2 / 5` | **`5`** | **`5/5 Ready`** |

#### Bảng 5.4b: Thống kê Hiệu năng Tổng hợp từ `k6`

| Chỉ số Đo lường (`k6` Metric) | Giá trị Thực nghiệm | Nhận xét Kỹ thuật |
|---|---|---|
| **Tổng số HTTP Requests (`http_reqs`)** | **`6.064` requests** | Thông lượng trung bình đạt **`50,42 req/s`** qua Edge TLS + Nginx Proxy |
| **Tỷ lệ kiểm tra hợp lệ (`checks_succeeded`)** | **`100,00%`** (`12.128 / 12.128`) | 100% phản hồi đạt HTTP 200 kèm JSON `{"status":"ok"}` |
| **Tỷ lệ lỗi (`http_req_failed`)** | **`0,00%`** (`0 / 6.064`) | **Không có bất kỳ request lỗi nào** trong suốt quá trình nhân bản 2 $\rightarrow$ 5 Pods |
| **Độ trễ tối thiểu (`min`)** | `256,13 ms` | Phụ phí mạng VPN + Ingress TLS + Nginx chỉ ~`6,13 ms` trên nền `250 ms` xử lý CPU |
| **Độ trễ trung vị (`med / p50`)** | `396,85 ms` | Phản hồi rất ổn định ở mức tải trung bình |
| **Độ trễ trung bình (`avg`)** | `402,70 ms` | Cân bằng tải đồng đều giữa 5 Pod Backend |
| **Độ trễ phân vị 90 (`p90`)** | `502,11 ms` | 90% truy cập hoàn thành dưới `0,5 giây` |
| **Độ trễ phân vị 95 (`p95`)** | **`547,92 ms`** | Đạt chuẩn SLA tốt dưới ngưỡng tải đỉnh `50 VUs` đồng thời |
| **Độ trễ phân vị 99 (`p99`)** | `649,42 ms` | Không xảy ra nghẽn cổ chai hàng đợi |

---

## 6. GIAI ĐOẠN 6: BỘ TÀI LIỆU TRÌNH DIỄN HỘI ĐỒNG & CÔNG CỤ VẬN HÀNH

1. **Kịch bản bảo vệ 10 phút (`docs/DEMO_SCRIPT.md`):** Đã biên soạn chi tiết 5 phần trình diễn trực quan kết hợp Web Console và CLI.
2. **Danh sách ánh xạ tên miền (`docs/HOSTS_UPDATE.txt`):** Cung cấp sẵn cấu hình `hosts` cho `gara-web-route-tenant-gara.apps-crc.testing` và `guest-nginx-route-tenant-demo.apps-crc.testing` trỏ về IP Tailscale `100.88.13.67`.
3. **Cấu hình mẫu Cloudflare Tunnel (`infra/cloudflared-config.yml`):** Hỗ trợ mở kết nối HTTPS công khai ra Internet cho giảng viên trải nghiệm trực tiếp trên thiết bị di động.
4. **Script chuẩn hóa trước giờ bảo vệ (`tests/reset-before-demo.sh`):** Tự động khôi phục `gara-frontend:v1`, đưa `gara-backend` về `2` replicas và làm sạch `tenant-demo` chỉ với 1 câu lệnh.
