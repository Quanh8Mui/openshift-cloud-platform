# NỘI DUNG CHI TIẾT BỘ SLIDE THUYẾT TRÌNH BẢO VỆ ĐỒ ÁN (15 SLIDES)

**Đề tài:** Xây dựng Hệ thống Container Đa người thuê (Multi-tenant PaaS) trên nền tảng Red Hat OpenShift 4  
**Thời lượng trình bày chuẩn:** 10 – 12 phút (Thuyết trình Slide: 5–6 phút + Demo trực tiếp: 5–6 phút)  
**Gợi ý sử dụng:** Bạn có thể dùng trực tiếp file PDF đính kèm (`NOI_DUNG_SLIDE_THUYET_TRINH.pdf` đã dàn trang chuẩn màn hình ngang `16:9` từng Slide — có thể chiếu trực tiếp hoặc Import thẳng vào **Canva / Gamma / PowerPoint**), hoặc copy nội dung từng Slide dưới đây.

---

## SLIDE 1: TRANG BÌA (TITLE SLIDE)
- **Tiêu đề chính:** XÂY DỰNG HỆ THỐNG CONTAINER ĐA NGƯỜI THUÊ (MULTI-TENANT PaaS) TRÊN NỀN TẢNG RED HAT OPENSHIFT 4
- **Tiêu đề phụ:** Triển khai thực nghiệm Hệ thống Quản lý Gara Ô tô 3 tầng Cloud-Native, Bảo mật Zero-Trust & Tự động Co giãn theo tải
- **Thông tin trình bày:**
  - Sinh viên thực hiện / Nhóm thực hiện: *[Điền Họ tên & MSSV]*
  - Giảng viên hướng dẫn: *[Điền Tên Giảng viên]*
  - Nền tảng công nghệ: Red Hat OpenShift 4 (CRC `v5.0.3` / K8s `v1.36.6`) • Spring Boot 3.2 • React 18 • MySQL 8.0
- **Lời dẫn thuyết trình (15 giây):** *"Kính chào Hội đồng. Hôm nay em xin trình bày đề tài: Xây dựng Hệ thống Container Đa người thuê trên nền tảng Red Hat OpenShift 4, kết hợp triển khai thực nghiệm hệ thống phần mềm Quản lý Gara Ô tô 3 tầng chuẩn Cloud-Native."*

---

## SLIDE 2: ĐẶT VẤN ĐỀ & MỤC TIÊU ĐỀ TÀI
- **Thực trạng & Thách thức khi chia sẻ chung hạ tầng Cloud:**
  1. **Rủi ro đâm xuyên mạng & lộ dữ liệu:** Các ứng dụng chạy chung cụm có thể truy cập trái phép vào Database của nhau nếu thiếu vi phân đoạn mạng.
  2. **Hiệu ứng "Hàng xóm ồn ào" (*Noisy Neighbor*):** Một dự án lỗi hoặc tăng tải đột biến chiếm sạch CPU/RAM, kéo sập các dự án khác trên cùng máy chủ.
  3. **Rủi ro đặc quyền & Gián đoạn dịch vụ:** Container chạy quyền `root` mất an toàn; sập Pod làm mất dữ liệu hoặc gây downtime khi cập nhật phiên bản.
- **Mục tiêu của Đồ án:**
  - Xây dựng nền tảng **Multi-tenant PaaS trên OpenShift 4** cô lập chặt chẽ về **Định danh, Tài nguyên, Mạng và Bảo mật Non-Root**.
  - Chuẩn hóa & vận hành thực tế **Hệ thống Quản lý Gara Ô tô 3 tầng** đạt tính sẵn sàng cao (HA, Self-healing, PVC, HPA, Zero-Downtime Rolling Update).
  - Cung cấp luồng **Tự phục vụ (Self-Service PaaS)** cho phép người thuê mới đẩy bất kỳ website nào lên Cloud dưới `60 giây`.

---

## SLIDE 3: KIẾN TRÚC TỔNG THỂ HỆ THỐNG TRÊN OPENSHIFT 4
- **Mô hình kết nối vật lý:** Máy điều khiển & Kiểm thử tải (`oc` CLI, Browser, `k6`) $\leftrightarrow$ **Tailscale Mesh VPN (`100.88.13.67`)** $\leftrightarrow$ Cụm **Red Hat OpenShift 4 (`v5.0.3` / Kubernetes `v1.36.6`)**.
- **Sơ đồ phân vùng Đa người thuê (2 Tenants cô lập trên 1 Cụm):**
  - **Cổng vào duy nhất:** `OpenShift HAProxy Ingress Router` (Mã hóa **HTTPS Edge TLS**, tự động Redirect HTTP $\rightarrow$ HTTPS).
  - **Project 1 — `tenant-gara` (Người thuê `dev-gara`):** Vận hành hệ thống doanh nghiệp 3 tầng (`gara-frontend` $\rightarrow$ `gara-backend` gắn HPA $\rightarrow$ `gara-db` gắn ổ đĩa `PVC`).
  - **Project 2 — `tenant-demo` (Người thuê `dev-guest`):** Không gian tự phục vụ (triển khai ứng dụng qua Git S2I, Container Image, Binary Build).
- **Hình minh họa gợi ý:** Sơ đồ khối kiến trúc 2 Project hoặc ảnh chụp màn hình **Topology** của OpenShift Web Console.

---

## SLIDE 4: QUẢN TRỊ ĐA NGƯỜI THUÊ — OAUTH, RBAC & KHÓA TRẦN TÀI NGUYÊN
- **Xác thực & Phân quyền Độc lập:**
  - Cấu hình `OAuth Cluster` tích hợp `HTPasswd Identity Provider` (mã băm `bcrypt` / `SHA`), tách biệt hoàn toàn với tài khoản quản trị cụm `kubeadmin`.
  - Áp dụng **RBAC `RoleBinding` (`ClusterRole: edit`)**: `dev-gara` chỉ thấy `tenant-gara`; `dev-guest` chỉ thấy `tenant-demo`, không thể xóa Quota hay xem Namespace hệ thống.
- **Bảng đối chiếu Hạn mức Tài nguyên (`ResourceQuota` & `LimitRange`):**

| Thông số khóa trần | `tenant-gara` (Gói Doanh nghiệp) | `tenant-demo` (Gói Tiêu chuẩn / Demo) |
|---|---|---|
| **CPU (Requests / Limits)** | `2 cores` / `4 cores` | `500m` / `1 core` |
| **RAM (Requests / Limits)** | `2 GiB` / `4 GiB` | `512 MiB` / `1 GiB` |
| **Số lượng Pod tối đa** | **`10 Pods`** | **`3 Pods`** |
| **Ổ đĩa bền vững (`PVC`)** | `3 PVCs` | `1 PVC` |
| **`LimitRange` mặc định / Pod** | `100m..1 CPU` / `256Mi..1Gi RAM` | `100m..400m CPU` / `128Mi..448Mi RAM` |

---

## SLIDE 5: BẢO MẬT CONTAINER NON-ROOT & VI PHÂN ĐOẠN MẠNG ZERO-TRUST
- **Chuẩn bảo mật Non-Root (`restricted-v2` Security Context Constraints):**
  - 100% Container (Nginx Unprivileged, Spring Boot JRE 17, MySQL 8 SCLorg) **tuyệt đối không chạy quyền `root`**.
  - Mọi tiến trình chạy dưới **UID ngẫu nhiên riêng biệt theo Namespace** (`uid=1000650000, gid=0`), chỉ mở cổng không đặc quyền `>= 1024` (`8080`, `3306`).
- **5 Chính sách Tường lửa Vi phân đoạn (`OVN-Kubernetes NetworkPolicy`):**
  1. `default-deny-ingress`: Mặc định chặn toàn bộ kết nối đi vào `tenant-gara`.
  2. `allow-router-to-frontend`: Chỉ cho phép OpenShift Ingress Router gọi vào `gara-frontend:8080`.
  3. `allow-frontend-to-backend`: Chỉ cho phép `gara-frontend` gọi sang `gara-backend:8080`.
  4. `allow-backend-to-database`: Chỉ cho phép `gara-backend` gọi vào `gara-db:3306` (**Database không có Route công khai**).
  5. `isolate-tenant-demo-ingress`: Chặn hoàn toàn lưu lượng mạng chéo giữa `tenant-demo` và `tenant-gara`.

---

## SLIDE 6: CHUẨN HÓA CLOUD-NATIVE CHO HỆ THỐNG GARA Ô TÔ 3 TẦNG
- **Cải tiến Mã nguồn sang Kiến trúc 12-Factor Cloud-Native:**
  - Tách toàn bộ cấu hình nhạy cảm (DB credentials, JWT Secret, CORS, VNPAY URL) sang `Secret` & `ConfigMap` (loại bỏ hoàn toàn hardcode `localhost`).
  - Bổ sung Endpoint `/healthz` cho Kubernetes `livenessProbe` / `readinessProbe` và `/api/stress?ms=250` phục vụ kiểm thử tải thực tế.
  - Cấu hình `Nginx Reverse Proxy` gom định tuyến SPA (`try_files`) và chuyển tiếp `/api/*` nội bộ sang `http://gara-backend-svc:8080`.
- **Đóng gói trực tiếp trên OpenShift Internal Registry (Binary Build):**
  - Không phụ thuộc Docker Desktop hay Docker Hub bên ngoài (`oc start-build --from-dir`).
  - Quản lý phiên bản qua `ImageStream`: `gara-backend:v1`, `gara-frontend:v1` và `gara-frontend:v2` (`v2.0 Cloud`).

---

## SLIDE 7: NGHIỆP VỤ PHẦN MỀM QUẢN LÝ GARA Ô TÔ (3 PHÂN HỆ VAI TRÒ)
- **Hệ thống nghiệp vụ khép kín trên nền React 18 + Spring Boot 3.2 + MySQL 8:**
  1. **Khách hàng (`CUSTOMER`):** Quản lý hồ sơ xe $\rightarrow$ Đặt lịch hẹn bảo dưỡng (`Booking`) $\rightarrow$ Xem & Duyệt báo giá trực tuyến (xuất PDF) $\rightarrow$ Theo dõi tiến độ sửa xe $\rightarrow$ Thanh toán Tiền mặt / **VNPay QR** & Đánh giá sao.
  2. **Nhân viên Kỹ thuật (`STAFF`):** Tiếp nhận xe & mở **Lệnh sửa chữa (`Repair Order - RO`)** $\rightarrow$ Khám xe, lập báo giá công thợ & phụ tùng $\rightarrow$ Gửi phiếu xin xuất kho $\rightarrow$ Cập nhật tiến độ & In biên bản bàn giao xe.
  3. **Quản trị viên (`ADMIN`):** **Dashboard biểu đồ thời gian thực** (doanh thu 7 ngày, trạng thái lệnh `RO`), quản trị tồn kho & cảnh báo dưới định mức `minStock`, duyệt phiếu xuất kho tự động trừ tồn, quản lý nhân sự & **xuất báo cáo Excel (`.xlsx`)**.
- **Hình minh họa gợi ý:** Ảnh chụp màn hình trang **Admin Dashboard** của Website Gara Ô tô đang chạy trên HTTPS.

---

## SLIDE 8: TỰ PHỤC HỒI (SELF-HEALING), BỀN VỮNG PVC & ROLLING UPDATE
- **Tính sẵn sàng cao (High Availability) & Tự phục hồi:**
  - Tầng `Frontend` và `Backend` luôn duy trì tối thiểu **`2 Replicas`** kèm `readinessProbe /healthz`. Khi 1 Pod gặp sự cố bị xóa nóng, Ingress/Service lập tức điều hướng sang Pod còn lại (`0%` gián đoạn) và ReplicaSet tự bù Pod mới.
- **Lưu trữ bền vững cho Cơ sở dữ liệu (`PersistentVolumeClaim`):**
  - Pod `gara-db` gắn phân vùng lưu trữ `gara-db-pvc` trên StorageClass **`crc-csi-hostpath-provisioner`**.
  - Dữ liệu giao dịch MySQL tách rời khỏi vòng đời Container: Pod Database bị hủy sẽ tự khởi tạo lại và mount đúng ổ đĩa cũ.
- **Cập nhật phiên bản Không gián đoạn (`Zero-Downtime Rolling Update`):**
  - Chiến lược `maxSurge: 1, maxUnavailable: 0`: Pod `v2.0 Cloud` mới phải vượt qua `/healthz` đạt `Ready` trước khi Pod `v1` cũ dừng nhận tải.

---

## SLIDE 9: CO GIÃN NGANG TỰ ĐỘNG (HPA) & SELF-SERVICE PaaS
- **Cơ chế `HorizontalPodAutoscaler` (`autoscaling/v2`):**
  - Giám sát liên tục chỉ số CPU thực tế của `gara-backend` thông qua OpenShift Metrics Server.
  - Cấu hình: `minReplicas: 2`, `maxReplicas: 5`, ngưỡng kích hoạt **`averageUtilization: 50%`**.
  - Khi lưu lượng truy cập tăng đột biến làm CPU vượt `50%`, HPA tự động nhân bản số lượng Pod Backend lên tối đa `5 Pods` để chia tải.
- **Luồng Tự phục vụ (`Self-Service PaaS`) trên `tenant-demo`:**
  - Đã tích hợp sẵn bộ **Red Hat S2I Builder ImageStreams** (`Nginx`, `Apache HTTPD`, `Node.js`, `Python`).
  - Người thuê (`dev-guest`) tự triển khai dự án mới trong `< 60 giây` qua 3 phương thức: **Git S2I trên Web Console**, **Container Image**, hoặc **Local Binary Build** kèm tên miền tự động `*.100.88.13.67.nip.io`.

---

## SLIDE 10: KẾT QUẢ THỰC NGHIỆM 1 — CÔ LẬP MẠNG & KHÓA TRẦN QUOTA
- **Bài kiểm thử 1: Vi phân đoạn mạng Đa người thuê (`tests/test-isolation.sh`)**

| Luồng kiểm thử kết nối | Nguồn $\rightarrow$ Đích | Kết quả đo thực tế | Đánh giá |
|---|---|---|---|
| Đâm xuyên chéo vào Database | `tenant-demo` $\rightarrow$ `gara-db-svc.tenant-gara:3306` | `Operation timed out` (DROP 100%) | **ĐẠT (An toàn tuyệt đối)** |
| Đâm xuyên chéo vào API nội bộ | `tenant-demo` $\rightarrow$ `gara-backend-svc.tenant-gara:8080` | `Operation timed out` (DROP 100%) | **ĐẠT (An toàn tuyệt đối)** |
| Giao tiếp hợp lệ đúng phân tầng | `gara-backend` $\rightarrow$ `gara-db-svc.tenant-gara:3306` | `Connected (< 10ms)` | **ĐẠT (Thông suốt)** |

- **Bài kiểm thử 2: Chặn vượt trần tài nguyên (`tests/test-quota.sh`)**
  - Thao tác: Tài khoản `dev-guest` yêu cầu scale ứng dụng lên **`6 Replicas`** (vượt hạn mức `pods: 3`).
  - Kết quả: OpenShift Admission Controller khóa cứng ở **`3/3 Pods`** và ghi nhận cảnh báo chặn chính xác:
    `Error creating: pods is forbidden: exceeded quota: tenant-demo-quota, requested: pods=1, used: pods=3, limited: pods=3`.

---

## SLIDE 11: KẾT QUẢ THỰC NGHIỆM 2 — TỰ PHỤC HỒI, PVC & ROLLING UPDATE
- **Bài kiểm thử 3: Tự phục hồi & Bảo toàn dữ liệu (`tests/test-self-healing.sh`)**
  1. **Xóa nóng Pod Backend (`gara-backend`):**
     - Phản hồi Website ngay thời điểm xóa: **`HTTP 200 OK` (0 giây gián đoạn)**.
     - Thời gian tự khởi tạo Pod Spring Boot mới đạt `2/2 Ready`: **`66 giây`**.
  2. **Xóa nóng Pod Database MySQL (`gara-db`):**
     - Thời gian hủy Pod cũ, dựng Pod mới và gắn lại ổ đĩa `gara-db-pvc` đạt `1/1 Ready`: **`23 giây`**.
     - Đối chiếu tài khoản khách hàng & dữ liệu dịch vụ vừa tạo trước sự cố: **Bảo toàn `100%` (`0` mất mát dữ liệu)**.
- **Bài kiểm thử Rolling Update (`trigger-rolling-update.sh v2`):**
  - Chuyển đổi toàn bộ `2 Pods` Frontend từ `v1` sang `OTO Garage v2.0 Cloud` hoàn tất trong **`16 giây`**, không phát sinh lỗi `502/503`.

---

## SLIDE 12: KẾT QUẢ THỰC NGHIỆM 3 — HIỆU NĂNG BẮN TẢI `k6` & CO GIÃN HPA
- **Thiết lập kiểm thử (`tests/load-test-hpa.js`):** Bắn tải HTTPS tăng dần **`10 $\rightarrow$ 30 $\rightarrow$ 50 VUs`** liên tục trong **`120 giây`** vào `/api/stress?ms=250`.
- **Diễn biến HPA tự động nhân bản theo thời gian thực:**
  - `T+0s .. T+31s`: CPU `1% -> 27% / 50%` $\rightarrow$ Duy trì **`2 Pods`**.
  - `T+42s`: CPU vọt lên **`220% / 50%`** $\rightarrow$ HPA lập tức mở rộng đợt 1 từ **`2 $\rightarrow$ 4 Pods`**.
  - `T+52s .. T+120s`: CPU **`249% / 50%`** $\rightarrow$ HPA mở rộng đạt trần **`5/5 Pods Ready`** cân bằng tải ổn định.
- **Các chỉ số hiệu năng đạt được từ `k6`:**
  - Tổng lượng truy cập thành công: **`6.064 HTTP Requests`** (Thông lượng trung bình **`50,42 req/s`**).
  - Tỷ lệ lỗi (`http_req_failed`): **`0,00%`** (`100%` request trả về HTTP 200 hợp lệ trong suốt quá trình scale).
  - Độ trễ phản hồi: Trung vị `p50 = 396,85 ms` | Trung bình `avg = 402,70 ms` | Phân vị **`p95 = 547,92 ms`**.

---

## SLIDE 13: KỊCH BẢN DEMO TRỰC TIẾP TRÊN HỆ THỐNG (5 BƯỚC)
1. **Bước 1 — Quản trị Đa người thuê & Chặn Quota:** Quan sát `OAuth`, `ResourceQuotas` trên Admin Console và chạy `test-quota.sh` chứng minh khóa trần `3/3 Pods`.
2. **Bước 2 — Bảo mật Non-Root, Cô lập mạng & Nghiệp vụ Gara:** Kiểm chứng UID `1000650000`, chạy `test-isolation.sh` chặn đâm xuyên DB và thao tác thực tế trên **Website Gara Ô tô (HTTPS)**.
3. **Bước 3 — Xóa nóng Pod & Kiểm chứng PVC:** Xóa trực tiếp Pod Backend & Pod MySQL trên màn hình **Topology**, xác nhận tự phục hồi sau `23s` và giữ nguyên `100%` dữ liệu.
4. **Bước 4 — Bắn tải `k6` kích hoạt HPA & Rolling Update:** Chạy `k6` quan sát Backend tự nhân bản `2 -> 5 Pods` và nâng cấp nóng giao diện lên `v2.0 Cloud` trong `16s`.
5. **Bước 5 — Tự phục vụ (Self-Service PaaS):** Đăng nhập `dev-guest` (`tenant-demo`) đẩy trực tiếp một Website mới lên HTTPS `*.100.88.13.67.nip.io`.

---

## SLIDE 14: KẾT LUẬN & HƯỚNG PHÁT TRIỂN
- **Kết luận — Các kết quả đạt được:**
  - Xây dựng hoàn chỉnh nền tảng **Multi-tenant PaaS trên Red Hat OpenShift 4** đáp ứng 6 tiêu chuẩn Production: OAuth + RBAC, ResourceQuota/LimitRange, Non-Root `restricted-v2`, Zero-Trust `NetworkPolicy`, Self-healing + PVC và HPA `autoscaling/v2`.
  - Chuẩn hóa và vận hành ổn định ứng dụng thực tế **Quản lý Gara Ô tô 3 tầng** chịu tải `6.064 requests` với **`0,00%` lỗi** và **`100%` toàn vẹn dữ liệu**.
- **Hướng phát triển tiếp theo:**
  1. Triển khai mô hình **Multi-Node HA Cluster** kết hợp lưu trữ phân tán **OpenShift Data Foundation (Ceph/Rook)**.
  2. Tích hợp đường ống **GitOps CI/CD tự động** với **OpenShift Pipelines (Tekton)** và **OpenShift GitOps (ArgoCD)**.
  3. Mở rộng giám sát tập trung theo từng Tenant bằng **Prometheus, Grafana & OpenTelemetry Distributed Tracing**.

---

## SLIDE 15: LỜI CẢM ƠN & PHẦN HỎI ĐÁP (Q&A)
- **Nội dung hiển thị:**
  - **CẢM ƠN HỘI ĐỒNG ĐÃ LẮNG NGHE!**
  - Sẵn sàng thực hiện Demo trực tiếp & Trả lời câu hỏi phản biện.
  - Link mã nguồn & hồ sơ minh chứng: `github.com/Quanh8Mui/openshift-cloud-platform`

---

## PHỤ LỤC DÀNH RIÊNG CHO NGƯỜI THUYẾT TRÌNH: 6 CÂU HỎI HỘI ĐỒNG HAY HỎI & ĐÁP ÁN

1. **Câu hỏi 1: Tại sao lại chọn Red Hat OpenShift 4 thay vì Kubernetes thuần (Vanilla K8s)?**
   - *Trả lời:* Kubernetes thuần mặc định cho phép container chạy quyền `root`, không có sẵn hệ thống định danh OAuth, không có Internal Registry & cơ chế build S2I tích hợp sẵn. OpenShift 4 cung cấp sẵn mô hình **Enterprise PaaS khép kín**: mặc định ép bảo mật `restricted-v2` Non-root SCC, tích hợp sẵn OAuth Server, HAProxy Edge TLS Route, SDN OVN-Kubernetes và S2I/Binary Build rất phù hợp cho bài toán Đa người thuê (Multi-tenant).
2. **Câu hỏi 2: Khi xóa Pod MySQL, tại sao Pod mới tạo lại có tên khác (IP khác) mà Backend vẫn kết nối được và không mất dữ liệu?**
   - *Trả lời:* Vì 2 cơ chế: (1) Backend không nối vào IP của từng Pod mà nối qua tên DNS nội bộ `gara-db-svc:3306` (`ClusterIP Service`) nên Pod mới mọc lên được Service tự động cập nhật endpoint; (2) Thư mục `/var/lib/mysql/data` được mount vào `PersistentVolumeClaim (gara-db-pvc)` nằm trên ổ đĩa bền vững của Node nên dữ liệu tách rời hoàn toàn khỏi container.
3. **Câu hỏi 3: Người thuê `dev-guest` có quyền `edit` trong Project của họ, vậy họ có tự sửa hoặc xóa `ResourceQuota` và `NetworkPolicy` để vượt rào được không?**
   - *Trả lời:* **Tuyệt đối không.** Trong RBAC của OpenShift, `ClusterRole: edit` chỉ cho phép thao tác trên các tài nguyên ứng dụng (`Pod`, `Deployment`, `Service`, `Route`, `BuildConfig`, `PVC`), nhưng **không có quyền ghi/xóa** lên `ResourceQuota`, `LimitRange`, `NetworkPolicy` và `RoleBinding`. Chỉ `cluster-admin` (`kubeadmin`) mới chỉnh sửa được các rào chắn này.
4. **Câu hỏi 4: Tại sao Dockerfile trên Docker thường chạy được mà đưa thẳng lên OpenShift lại hay bị lỗi `Permission denied`?**
   - *Trả lời:* Vì Docker mặc định chạy dưới `UID 0 (root)` và cho phép mở cổng `80`. Ngược lại, OpenShift `restricted-v2` SCC gán một **UID ngẫu nhiên lớn** (như `1000650000`) nhưng luôn thuộc **Group `0` (`gid=0`)** và chặn cổng `< 1024`. Do đó em đã chuẩn hóa Dockerfile chuyển sang cổng `8080` và cấp quyền nhóm `0` (`chgrp -R 0` & `chmod -R g=u`) cho các thư mục ghi runtime.
5. **Câu hỏi 5: Làm sao hệ thống đảm bảo không bị lỗi `502 Bad Gateway` khi đang cập nhật từ `v1` lên `v2`?**
   - *Trả lời:* Nhờ kết hợp cấu hình `RollingUpdate (maxSurge: 1, maxUnavailable: 0)` với `readinessProbe /healthz`. OpenShift tạo thêm 1 Pod `v2` trước, đợi Pod `v2` phản hồi `/healthz` HTTP 200 thì HAProxy Router mới đưa Pod `v2` vào danh sách nhận tải, rồi mới rút và tắt Pod `v1` cũ.
6. **Câu hỏi 6: Nếu người thuê thứ 2 muốn truy cập Database của Gara bằng địa chỉ IP Pod trực tiếp thay vì tên Service thì `NetworkPolicy` có chặn được không?**
   - *Trả lời:* **Chặn 100%.** `NetworkPolicy` trên OVN-Kubernetes hoạt động ở tầng mạng ảo L3/L4 ngay trên vSwitch của từng Pod đích dựa theo nhãn (`podSelector` & `namespaceSelector`), nên dù gọi bằng DNS Service hay gọi thẳng vào IP nội bộ của Pod MySQL đều bị DROP gói tin ngay lập tức.
