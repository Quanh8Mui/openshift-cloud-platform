# TÀI LIỆU HƯỚNG DẪN VẬN HÀNH & SỬ DỤNG HỆ THỐNG TOÀN DIỆN

**Đề tài:** Xây dựng Hệ thống Container Đa người thuê (Multi-tenant PaaS) trên nền tảng Red Hat OpenShift 4  
**Ứng dụng thực nghiệm:** Hệ thống Quản lý Gara Ô tô 3 tầng (`React 18` + `Spring Boot 3.2` + `MySQL 8.0`) & Không gian Tự phục vụ (`Self-Service PaaS`)  
**Phiên bản nền tảng:** Red Hat OpenShift Local (CRC `v5.0.3` / Kubernetes `v1.36.6`)  

---

## 1. TỔNG QUAN KIẾN TRÚC HỆ THỐNG

Hệ thống được thiết kế theo mô hình **Đám mây Nền tảng Đa người thuê (Enterprise Multi-tenant PaaS)** trên một cụm Red Hat OpenShift 4 trung tâm (kết nối qua mạng riêng ảo **Tailscale VPN `100.88.13.67`**), phân tách rạch ròi giữa tầng Quản trị hạ tầng và các Không gian người thuê (Tenants):

```text
[ Người dùng / Trình duyệt / k6 Load Tester ]
                     │  HTTPS (Port 443 - Edge TLS + Redirect HTTP->HTTPS)
                     ▼
      [ OpenShift HAProxy Ingress Router ]
         ├──► Project: tenant-gara (User: dev-gara | Gói lớn: 4 CPU, 4Gi RAM, 10 Pods)
         │       ├── Tầng 1: gara-frontend (2 Pods Nginx Non-root :8080 | Rolling Update v1<->v2)
         │       ├── Tầng 2: gara-backend  (2..5 Pods Spring Boot 3.2 :8080 | HPA CPU 50%)
         │       └── Tầng 3: gara-db       (1 Pod MySQL 8.0 :3306 | Gắn ổ đĩa bền vững PVC, KHÔNG mở Route)
         │
         └──► Project: tenant-demo (User: dev-guest | Gói nhỏ: 1 CPU, 1Gi RAM, 3 Pods)
                 ├── guest-nginx-demo      (1 Pod Nginx Non-root :8080)
                 └── portfolio-web / S2I   (Người thuê tự đẩy dự án mới từ GitHub / Local Folder)
```

### 6 Cơ chế Bảo mật & Vận hành Cloud-Native cốt lõi
1. **Định danh & Phân quyền (`OAuth HTPasswd` + `RBAC`):** Mỗi người thuê có tài khoản riêng, chỉ nhìn thấy và thao tác (`Role: edit`) trong đúng Project được cấp; không thể xóa Quota hay can thiệp Project khác.
2. **Khóa trần Tài nguyên (`ResourceQuota` & `LimitRange`):** Chống hiệu ứng *Noisy Neighbor* (một người thuê dùng cạn CPU/RAM làm sập cụm).
3. **Bảo mật Container Non-Root (`restricted-v2` SCC):** 100% container chạy dưới UID ngẫu nhiên lớn (ví dụ `1000650000`), thuộc nhóm `0`, lắng nghe cổng `>= 1024` (`8080`, `3306`).
4. **Vi phân đoạn Mạng Zero-Trust (`OVN-Kubernetes NetworkPolicy`):** Áp dụng 5 luật tường lửa cô lập hoàn toàn giữa `tenant-demo` và `tenant-gara`; chỉ cho phép luồng `Router -> Frontend -> Backend -> Database`.
5. **Tự phục hồi & Lưu trữ bền vững (`Self-healing` + `PVC`):** Xóa nóng Pod Backend không gây gián đoạn (`HTTP 200`); xóa nóng Pod MySQL tự động tạo lại Pod mới và gắn lại ổ đĩa `gara-db-pvc` sau ~`23 giây` với `100%` dữ liệu nguyên vẹn.
6. **Co giãn tự động (`HPA autoscaling/v2`) & Cập nhật không gián đoạn (`Rolling Update`):** Tự mở rộng Backend từ `2 -> 5 Pods` khi tải CPU vượt `50%`; nâng cấp giao diện `v1 -> v2.0 Cloud` trong `16 giây` với `0%` lỗi.

---

## 2. DANH MỤC ĐƯỜNG DẪN (URL) & TÀI KHOẢN HỆ THỐNG

### 2.1. Bảng Đường dẫn Truy cập Nhanh

| Dịch vụ | Đường dẫn `.nip.io` (Mở ngay không cần sửa `hosts`) | Đường dẫn nội bộ `.apps-crc.testing` |
|---|---|---|
| **OpenShift Web Console** | — | `https://console-openshift-console.apps-crc.testing` |
| **OpenShift API Server** | — | `https://api.crc.testing:6443` |
| **Website Quản lý Gara Ô tô** | `https://gara.100.88.13.67.nip.io` | `https://gara-web-route-tenant-gara.apps-crc.testing` |
| **Web Portfolio (`tenant-demo`)** | `https://portfolio.100.88.13.67.nip.io` | — |
| **Web Nginx mẫu (`tenant-demo`)** | — | `https://guest-nginx-route-tenant-demo.apps-crc.testing` |

*(Lưu ý: Lần đầu mở trên Chrome sẽ hiện cảnh báo chứng chỉ TLS tự ký của OpenShift CRC $\rightarrow$ chọn **Advanced (Nâng cao) $\rightarrow$ Proceed (Tiếp tục truy cập)**).*

---

### 2.2. Lớp Tài khoản 1: Hạ tầng Đám mây OpenShift 4
Dùng để đăng nhập **OpenShift Web Console** hoặc dòng lệnh **`oc login`**:

| Vai trò trên Cloud | Tài khoản | Mật khẩu | Cổng đăng nhập (Provider) | Quyền hạn |
|---|---|---|---|---|
| **Quản trị tối cao cụm** | `kubeadmin` | `4IzBF-bIjuj-MktMP-QNLt5` | **`developer`** | `cluster-admin` (Toàn quyền trên toàn cụm) |
| **User mặc định CRC** | `developer` | `developer` | **`developer`** | User mẫu mặc định của Red Hat CRC |
| **Chủ thuê Tenant 1** | `dev-gara` | `Gara@2026` | **`htpasswd_provider`** | Quyền `edit` chỉ trong Project `tenant-gara` |
| **Chủ thuê Tenant 2** | `dev-guest` | `Guest@2026` | **`htpasswd_provider`** | Quyền `edit` chỉ trong Project `tenant-demo` |

- **Lấy lại mật khẩu `kubeadmin` khi cần:** `crc console --credentials`
- **Kiểm tra danh sách tài khoản OpenShift:** `oc get users,identities` và `oc get rolebinding -n tenant-gara`
- **Tạo tài khoản Người thuê mới (ví dụ `dev-shop` / `Shop@2026` cho `tenant-shop`):**
  ```powershell
  $u = "dev-shop"; $p = "Shop@2026"
  $sha = [Convert]::ToBase64String([Security.Cryptography.SHA1]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes($p)))
  $b64 = oc get secret htpass-secret -n openshift-config -o jsonpath='{.data.htpasswd}'
  $cur = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b64)).TrimEnd()
  $newB64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("$cur`n${u}:{SHA}${sha}`n"))
  oc patch secret htpass-secret -n openshift-config --type=merge -p "{`"data`":{`"htpasswd`":`"$newB64`"}}"
  oc new-project tenant-shop --display-name="Tenant 3 - Shop"
  oc adm policy add-role-to-user edit dev-shop -n tenant-shop
  ```

---

### 2.3. Lớp Tài khoản 2: Nghiệp vụ Website Quản lý Gara Ô tô
Dùng để đăng nhập tại trang **`/login` của Website Gara Ô tô** (lưu trong MySQL `gara-db`):

| Phân hệ Vai trò | Email đăng nhập | Mật khẩu | Chức năng chính |
|---|---|---|---|
| **Quản trị Gara (`ADMIN`)** | `admin@garage.local` | `Admin@123` | Dashboard doanh thu, kho phụ tùng, duyệt phiếu kho, nhân sự, dịch vụ, xuất Excel |
| **Kỹ thuật viên (`STAFF`)** | `staff@garage.local` | `Staff@123` | Tiếp nhận xe, mở lệnh sửa chữa `RO`, lập báo giá, xin phụ tùng, cập nhật tiến độ, bàn giao |
| **Khách hàng 1 (`CUSTOMER`)** | `customer1@garage.local` | `Customer@123` | Đặt lịch hẹn, xem tiến độ sửa xe, duyệt báo giá PDF, thanh toán Tiền mặt / VNPay, đánh giá |
| **Khách hàng 2 (`CUSTOMER`)** | `customer2@garage.local` | `Customer@123` | Tài khoản khách hàng mẫu số 2 (đang có báo giá chờ khách xác nhận) |

- **Cách tạo tài khoản mới trên Website:**
  - *Khách hàng mới:* Đăng ký trực tiếp tại trang `/register` của Website Gara.
  - *Nhân viên mới:* Đăng nhập `admin@garage.local` $\rightarrow$ vào menu **Nhân viên** (`/app/admin/employees`) $\rightarrow$ tạo mới.
- **Kiểm tra danh sách tài khoản trực tiếp trong MySQL Pod:**
  ```powershell
  'SELECT id, email, full_name, role, active FROM users;' | oc exec -i -n tenant-gara deploy/gara-db -- bash -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"'
  ```

---

## 3. QUY TRÌNH KHỞI ĐỘNG, TẮT MÁY & KIỂM TRA SỨC KHỎE HỆ THỐNG

1. **Trước khi tắt máy chủ PC chạy OpenShift CRC:**
   Mở PowerShell gõ `crc stop` (chờ ~45 giây để máy ảo lưu an toàn dữ liệu `etcd` và ổ đĩa `PVC` của MySQL rồi mới Shutdown Windows).
2. **Khi bật lại hệ thống:**
   - **Bước 1 (Trên máy PC `100.88.13.67`):** Đảm bảo **Tailscale** đã `Connected`, mở PowerShell chạy `crc start` (chờ 3–5 phút).
   - **Bước 2 (Kiểm tra sức khỏe tự động 4 bước):** Chạy lệnh sau tại thư mục gốc dự án:
     ```powershell
     powershell -ExecutionPolicy Bypass -File docs\check-system-ready.ps1
     ```
     Khi màn hình báo **`[SAN SANG 100%]`** là toàn bộ cụm, 2 Tenant, API và MySQL đều đã hoạt động bình thường.
   - **Bước 3 (Trước giờ Demo / Bảo vệ 15 phút):** Đưa hệ thống về trạng thái chuẩn (`gara-frontend:v1`, `gara-backend` = `2` Pods, dọn Pod test thừa ở `tenant-demo`):
     ```powershell
     & "C:\Program Files\Git\bin\bash.exe" tests/reset-before-demo.sh
     ```

---

## 4. HƯỚNG DẪN NGHIỆP VỤ PHẦN MỀM QUẢN LÝ GARA Ô TÔ (LUỒNG KHÉP KÍN 6 BƯỚC)

Quy trình vận hành thực tế trên Website Gara Ô tô đi qua 6 bước liên thông giữa 3 vai trò:

1. **Bước 1 — Khách hàng đặt lịch (`CUSTOMER` $\rightarrow$ mục *Đặt lịch*):**
   Khách hàng thêm thông tin xe (biển số, hãng, dòng xe, VIN), chọn gói dịch vụ (ví dụ `Bảo dưỡng 50.000 km`), chọn ngày hẹn & khung giờ $\rightarrow$ sinh mã đặt lịch `BK-...` ở trạng thái `PENDING / CONFIRMED`.
2. **Bước 2 — Nhân viên tiếp nhận xe vào xưởng (`STAFF` $\rightarrow$ mục *Tiếp nhận xe*):**
   Kỹ thuật viên xác nhận xe đến xưởng, ghi chú tình trạng ban đầu và mở **Lệnh sửa chữa (`Repair Order - RO`)** chuyển sang trạng thái `INTAKE`.
3. **Bước 3 — Khám xe, Lập báo giá & Xin xuất kho phụ tùng (`STAFF` $\rightarrow$ *Lập báo giá* & *Yêu cầu kho*):**
   - Nhân viên lập phiếu báo giá (`Quote`) gồm các dòng tiền công (`LABOR`) và phụ tùng (`PART`) $\rightarrow$ trạng thái `RO` chuyển sang `AWAITING_APPROVAL`.
   - Đồng thời gửi phiếu yêu cầu xuất kho (`PartsRequest`) lên Quản trị kho.
4. **Bước 4 — Khách duyệt báo giá & Admin duyệt xuất kho:**
   - **Khách hàng** vào mục *Báo giá & duyệt* xem chi tiết (có thể xuất PDF) và bấm **Đồng ý duyệt** (`APPROVED`).
   - **Quản trị viên (`ADMIN`)** vào mục *Duyệt phiếu* xác nhận cấp phụ tùng $\rightarrow$ hệ thống tự động trừ số lượng tồn kho (`quantityOnHand`).
5. **Bước 5 — Sửa chữa & Cập nhật tiến độ thời gian thực (`STAFF` $\rightarrow$ mục *Tiến độ*):**
   Kỹ thuật viên cập nhật từng chặng sửa chữa (`IN_PROGRESS` $\rightarrow$ `COMPLETED`); khách hàng theo dõi trực tiếp tại mục *Trạng thái sửa*.
6. **Bước 6 — Thanh toán, Bàn giao xe & Báo cáo doanh thu:**
   - **Khách hàng** thanh toán qua **Tiền mặt** hoặc **VNPay QR** tại mục *Thanh toán* và chấm điểm `1–5 sao` tại *Đánh giá*.
   - **Nhân viên** hoàn tất bàn giao (`DELIVERED`) và in biên bản nghiệm thu xe PDF.
   - **Quản trị viên** theo dõi biểu đồ doanh thu tăng tức thời trên *Dashboard* và xuất bảng kê ra file **Excel (`.xlsx`)** tại *Báo cáo DT*.

---

## 5. HƯỚNG DẪN NGƯỜI THUÊ ĐẨY DỰ ÁN MỚI & XÓA DỰ ÁN TRÊN OPENSHIFT

### 5.1. Đẩy một dự án Website mới từ GitHub (Giao diện Web Console - S2I)
1. Đăng nhập Web Console qua `htpasswd_provider` bằng tài khoản `dev-guest` / `Guest@2026`.
2. Chọn góc nhìn **Developer** $\rightarrow$ Project `tenant-demo` $\rightarrow$ bấm **`+Add`** $\rightarrow$ **`Import from Git`**.
3. Dán URL Git gọn nhẹ (ví dụ: `https://github.com/sclorg/nginx-ex.git` hoặc `https://github.com/sclorg/httpd-ex.git`), đặt tên `my-web`, Target port `8080`.
4. Mở **`Show advanced Routing options`**:
   - Tích **`Create a route`**, nhập **Hostname:** `my-web.100.88.13.67.nip.io` *(mở được ngay trên trình duyệt không cần sửa file `hosts`)*.
   - Tích **`Secure Route`** $\rightarrow$ Termination: **`Edge`**, Insecure Traffic: **`Redirect`** $\rightarrow$ bấm **`Create`**.

### 5.2. Đẩy một thư mục Website có sẵn trên máy tính (Không cần GitHub, không cần Docker)
Đặt một file `Dockerfile` chuẩn Non-root cổng `8080` (dùng base `nginxinc/nginx-unprivileged:alpine`) vào thư mục web và chạy 1 lệnh:
```powershell
& "C:\Program Files\Git\bin\bash.exe" workloads/tenant-demo-samples/scenario-c-local-folder.sh "D:/duong-dan-web" my-local-web
```

### 5.3. Cách xóa dự án
- **Người thuê xóa 1 ứng dụng web trong Project của mình:**
  - *Trên Web Console:* Vào **Developer $\rightarrow$ Topology** $\rightarrow$ chuột phải vào ứng dụng chọn **`Delete Application`** (hoặc **`Delete Deployment`**).
  - *Bằng dòng lệnh:*
    ```powershell
    oc delete all -l app=my-web -n tenant-demo
    oc delete bc,is my-web -n tenant-demo --ignore-not-found=true
    ```
- **Quản trị viên (`kubeadmin`) thu hồi toàn bộ một Project người thuê tạo thêm:**
  ```powershell
  oc delete project tenant-shop
  ```

---

## 6. BỘ LỆNH KIỂM THỬ THỰC NGHIỆM & CẤU TRÚC THƯ MỤC MÃ NGUỒN

### 6.1. Bảng lệnh chạy nhanh 5 Kịch bản Kiểm thử

| STT | Kịch bản kiểm thử | Câu lệnh thực thi (PowerShell trên Windows) | Kết quả kỳ vọng |
|---|---|---|---|
| **1** | **Chặn vượt trần Quota** | `& "C:\Program Files\Git\bin\bash.exe" tests/test-quota.sh` | Chặn scale `6` Pods ở mức `3/3 Pods` (`exceeded quota`) |
| **2** | **Cô lập mạng Zero-Trust** | `& "C:\Program Files\Git\bin\bash.exe" tests/test-isolation.sh` | `tenant-demo` gọi sang DB/API `tenant-gara` bị `timed out` 100% |
| **3** | **Tự phục hồi & Bền vững PVC** | `& "C:\Program Files\Git\bin\bash.exe" tests/test-self-healing.sh` | Xóa Pod Backend giữ `HTTP 200`; xóa Pod MySQL tự gắn lại PVC sau `23s`, dữ liệu còn `100%` |
| **4** | **Bắn tải kích hoạt HPA** | `k6 run tests/load-test-hpa.js` *(kèm `oc get hpa -n tenant-gara -w`)* | CPU vượt `50%`, Backend tự động mở rộng `2 -> 4 -> 5 Pods`, lỗi `0,00%` |
| **5** | **Rolling Update Zero-Downtime** | `& "C:\Program Files\Git\bin\bash.exe" workloads/gara-app/trigger-rolling-update.sh v2` | Lên bản `OTO Garage v2.0 Cloud` sau `16s` không gián đoạn |

### 6.2. Xử lý nhanh các tình huống thường gặp (Troubleshooting)
- **Mở tên miền `.apps-crc.testing` báo `ERR_NAME_NOT_RESOLVED`:** Chạy `docs\update-hosts-admin.ps1` với quyền Administrator để nạp IP `100.88.13.67` vào file `hosts`, hoặc dùng thẳng tên miền đuôi `.100.88.13.67.nip.io`.
- **Đẩy app mới vào `tenant-demo` bị treo không tạo được Pod Build:** Do `tenant-demo` khóa trần tối đa `3 Pods` (1 lần build tốn 1 Pod Build + 1 Pod App). Hãy xóa bớt 1 app thử nghiệm cũ trong `tenant-demo` trước khi build app mới.
- **Lệnh `oc` báo hết hạn phiên đăng nhập:** Chạy `oc login https://api.crc.testing:6443 -u kubeadmin -p 4IzBF-bIjuj-MktMP-QNLt5`.
