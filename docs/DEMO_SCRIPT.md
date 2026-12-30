# KỊCH BẢN TRÌNH DIỄN ĐỒ ÁN 10 PHÚT TRƯỚC HỘI ĐỒNG BẢO VỆ

**Đề tài:** Xây dựng Hệ thống Container Đa người thuê (Multi-tenant) trên nền tảng Red Hat OpenShift 4  
**Mô hình triển khai:** Laptop điều khiển (`oc` CLI + Browser + `k6`) $\leftrightarrow$ Tailscale VPN (`100.88.13.67`) $\leftrightarrow$ Máy chủ OpenShift 4 (CRC)

---

## CHUẨN BỊ TRƯỚC GIỜ BẢO VỆ 15 PHÚT

1. Kiểm tra kết nối Tailscale tới máy chủ OpenShift (`ping 100.88.13.67`) và phiên đăng nhập `oc whoami` trả về `kubeadmin`.
2. Đảm bảo đã thêm các dòng tên miền trong file `docs/HOSTS_UPDATE.txt` vào `C:\Windows\System32\drivers\etc\hosts`.
3. Chạy 1 lệnh duy nhất để đưa toàn bộ hệ thống về trạng thái chuẩn (`gara-frontend:v1`, `gara-backend` = `2` replicas, `tenant-demo` sạch sẽ):
   ```bash
   bash tests/reset-before-demo.sh
   ```
4. Mở sẵn **3 cửa sổ trình duyệt** (1 cửa sổ thường + 2 cửa sổ ẩn danh/profile riêng) và **1 cửa sổ Terminal**:
   - **Tab 1 (Cửa sổ chính - Admin):** OpenShift Web Console (`https://console-openshift-console.apps-crc.testing`) đăng nhập `kubeadmin` (qua provider `developer`).
   - **Tab 2 (Cửa sổ chính):** Giao diện Website Quản lý Gara Ô tô (`https://gara-web-route-tenant-gara.apps-crc.testing`).
   - **Cửa sổ 2 (Profile riêng - Tenant 1):** OpenShift Web Console đăng nhập bằng `htpasswd_provider` $\rightarrow$ `dev-gara` / `Gara@2026`.
   - **Cửa sổ 3 (Ẩn danh - Tenant 2):** OpenShift Web Console đăng nhập bằng `htpasswd_provider` $\rightarrow$ `dev-guest` / `Guest@2026`.

---

## LỊCH TRÌNH TRÌNH DIỄN 10 PHÚT (5 PHẦN)

### PHẦN 1 (Phút 0:00 – 2:00): Kiến trúc Đa người thuê, RBAC & Khóa trần tài nguyên (Admin Console)
- **Thao tác:**
  1. Trên **OpenShift Admin Console (`kubeadmin`)**, mở mục **Administration $\rightarrow$ Cluster Settings $\rightarrow$ Configuration $\rightarrow$ OAuth** để chỉ rõ Identity Provider `htpasswd_provider` quản lý định danh người thuê.
  2. Mở **Home $\rightarrow$ Projects**, chỉ cho Hội đồng thấy 2 không gian cô lập: `tenant-gara` và `tenant-demo`.
  3. Vào **Administration $\rightarrow$ ResourceQuotas**, chọn `tenant-gara-quota` (biểu đồ tròn CPU `2/4 cores`, RAM `2Gi/4Gi`, tối đa `10 Pods`) và đối chiếu với `tenant-demo-quota` (`3 Pods`, `500m/1 CPU`, `512Mi/1Gi RAM`).
  4. Chạy nhanh lệnh kiểm thử chặn vượt hạn mức trên Terminal:
     ```bash
     bash tests/test-quota.sh
     ```
- **Điểm nhấn thuyết trình:** Chứng minh một người thuê (`dev-guest`) dù cố tình scale lên `6` Pods cũng bị Admission Controller khóa cứng ở trần `3` Pods với thông báo `exceeded quota`, bảo vệ tài nguyên chung của cụm khỏi hiện tượng *Noisy Neighbor*.

---

### PHẦN 2 (Phút 2:00 – 4:00): Không gian Tenant 1 (`dev-gara`), Bảo mật Non-root & Nghiệp vụ Website Gara Ô tô
- **Thao tác:**
  1. Chuyển sang cửa sổ của **`dev-gara`**: chứng minh RBAC chỉ hiển thị duy nhất Project `tenant-gara` (không nhìn thấy `tenant-demo` hay các namespace hệ thống).
  2. Mở **Developer Perspective $\rightarrow$ Topology**: giới thiệu kiến trúc 3 tầng hoàn chỉnh:
     - `gara-frontend` (2 Pods Nginx unprivileged port `8080`, gắn Edge TLS Route HTTPS).
     - `gara-backend` (2 Pods Spring Boot 3.2 port `8080`, gắn HPA `2..5` Pods).
     - `gara-db` (1 Pod MySQL 8 gắn `PersistentVolumeClaim` `2Gi`, **không có Route ra ngoài**, chỉ mở `ClusterIP` `3306` cho Backend).
  3. Mở Terminal chạy kiểm chứng cô lập mạng Zero-Trust & Non-root UID:
     ```bash
     oc exec -n tenant-gara deploy/gara-backend -- id
     bash tests/test-isolation.sh
     ```
  4. Chuyển sang tab **Website Quản lý Gara Ô tô (`https://gara-web-route-tenant-gara.apps-crc.testing`)**:
     - Chỉ rõ biểu tượng ổ khóa **HTTPS Edge TLS** (HTTP tự động Redirect sang HTTPS).
     - Đăng nhập tài khoản Quản trị Gara (`admin@garage.local` / `Admin@123`), mở **Admin Dashboard** xem biểu đồ doanh thu thời gian thực, danh mục dịch vụ & kho phụ tùng.
- **Điểm nhấn thuyết trình:** Mọi container đều chạy dưới UID ngẫu nhiên lớn (ví dụ `10007xxxxx`) thuộc chuẩn bảo mật `restricted-v2` SCC của OpenShift; Pod từ `tenant-demo` không thể đâm xuyên mạng sang MySQL của `tenant-gara`.

---

### PHẦN 3 (Phút 4:00 – 6:00): Khả năng Tự phục hồi (Self-healing) & Bền vững dữ liệu trên PVC
- **Thao tác:**
  1. Trên giao diện Website Gara Ô tô (hoặc qua script), tạo mới 1 tài khoản khách hàng / dịch vụ mới để lưu xuống MySQL.
  2. Đặt song song màn hình **Topology (`tenant-gara`)** và **Terminal**, xóa nóng 1 Pod Backend và xóa nóng luôn Pod Database MySQL:
     ```bash
     bash tests/test-self-healing.sh
     ```
  3. Quan sát trực tiếp trên Topology: vòng tròn Pod chuyển sang tái tạo và xanh đậm `Running (1/1)` trở lại chỉ sau vài giây.
  4. F5 lại trang **Website Quản lý Gara Ô tô**: toàn bộ dữ liệu lịch hẹn, phụ tùng và tài khoản vừa tạo vẫn còn nguyên vẹn 100%.
- **Điểm nhấn thuyết trình:** Nhờ `replicas: 2` ở tầng Backend, khi xóa 1 Pod thì Website vẫn trả về `HTTP 200` không gián đoạn; còn ở tầng Database, nhờ `PersistentVolumeClaim` (`crc-csi-hostpath-provisioner`), Pod MySQL mới tự động gắn lại ổ đĩa cũ mà không mất bất kỳ giao dịch nào.

---

### PHẦN 4 (Phút 6:00 – 8:30): Co giãn tự động theo tải (HPA) & Cập nhật không gián đoạn (Rolling Update v1 $\rightarrow$ v2)
- **Thao tác:**
  1. Chia đôi màn hình Terminal:
     - Cửa sổ trái theo dõi HPA trực tiếp:
       ```bash
       oc get hpa gara-backend-hpa -n tenant-gara -w
       ```
     - Cửa sổ phải chạy `k6` bắn tải tăng dần tới `50 VUs` vào `/api/stress?ms=250`:
       ```bash
       k6 run tests/load-test-hpa.js
       ```
  2. Chỉ cho Hội đồng thấy cột `TARGETS` vượt ngưỡng `50%` và cột `REPLICAS` trên cả Terminal lẫn giao diện **Topology** tự động nhân bản `gara-backend` từ **2 $\rightarrow$ 4 $\rightarrow$ 5 Pods**.
  3. Ngay khi hệ thống đang phục vụ truy cập, kích hoạt **Rolling Update** giao diện từ `v1` lên `v2.0 Cloud`:
     ```bash
     bash workloads/gara-app/trigger-rolling-update.sh v2
     ```
  4. F5 trình duyệt Website Gara Ô tô: giao diện hiển thị ngay huy hiệu **`v2.0 Cloud`** mà không hề xuất hiện trang lỗi `502/503`.
- **Điểm nhấn thuyết trình:** Chiến lược `RollingUpdate (maxSurge: 1, maxUnavailable: 0)` kết hợp `readinessProbe /healthz` đảm bảo OpenShift chỉ chuyển lưu lượng sang Pod `v2` sau khi container mới đã sẵn sàng 100%.

---

### PHẦN 5 (Phút 8:30 – 10:00): Luồng Tự phục vụ (Self-Service PaaS) cho Người thuê thứ 2 (`dev-guest`)
- **Thao tác:**
  1. Chuyển sang cửa sổ trình duyệt của **`dev-guest`** (đang ở Project `tenant-demo`).
  2. Trên thanh điều hướng bên trái (Developer Perspective), nhấn **`+Add`**:
     - **Cách 1 (Trực quan trên giao diện Web Console):** Chọn **`Import from Git`**, dán URL repo mẫu (ví dụ `https://github.com/sclorg/nodejs-ex.git`), giữ nguyên cấu hình tự nhận diện S2I Node.js, tích chọn **`Create a route`** (bật Secure Route - Edge TLS) và bấm **`Create`**.
     - **Cách 2 (Dự phòng cực nhanh bằng CLI nếu mạng Git tại phòng bảo vệ chậm):**
       ```bash
       bash workloads/tenant-demo-samples/scenario-b-docker-image.sh
       ```
  3. Mở đường link HTTPS Route của `tenant-demo` để chứng minh ứng dụng của người thuê thứ 2 hoạt động độc lập hoàn toàn bên cạnh hệ thống Gara Ô tô của người thuê thứ 1.
- **Kết luận trước Hội đồng:** Nền tảng đã đáp ứng trọn vẹn mô hình **Enterprise Multi-tenant PaaS trên OpenShift 4**: Định danh độc lập (HTPasswd OAuth), Phân quyền chặt chẽ (RBAC), Cô lập mạng vi phân đoạn (OVN-Kubernetes NetworkPolicy), Khóa trần tài nguyên (ResourceQuota/LimitRange), Bảo mật Non-root (`restricted-v2`), Tự phục hồi bền vững (Self-healing + PVC) và Co giãn tự động (HPA `autoscaling/v2`).
