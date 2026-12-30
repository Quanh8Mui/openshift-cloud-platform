# CẨM NANG HƯỚNG DẪN ĐẨY DỰ ÁN MỚI LÊN HỆ THỐNG OPENSHIFT 4 MULTI-TENANT

Tài liệu này tổng hợp kết quả **kiểm thử thực tế** bằng tài khoản người thuê (`dev-guest` trên `tenant-demo`), chỉ rõ **4 lỗi thực tế thường gặp trên OpenShift CRC (và cách đã xử lý)**, danh sách **dự án mẫu chạy mượt 100%** cùng hướng dẫn chi tiết từng thao tác để đẩy bất kỳ dự án mới nào lên cụm.

---

## PHẦN 1: 4 VẤN ĐỀ THỰC TẾ ĐÃ PHÁT HIỆN KHI KIỂM THỬ & CÁCH ĐÃ KHẮC PHỤC

Qua quá trình kiểm thử thực tế (bao gồm phân tích trực tiếp lỗi build `nodejs-rest-http-git` trên `tenant-demo`), có **4 nguyên nhân chính** khiến người dùng mới đẩy dự án lên OpenShift CRC hay gặp lỗi:

### 1. Lỗi thiếu trình Build S2I mặc định trên CRC (`Samples Operator = Removed`)
- **Hiện tượng:** Trên bản OpenShift Local (CRC), Red Hat mặc định tắt `openshift-samples` (`managementState: Removed`) để tiết kiệm dung lượng máy ảo, dẫn tới khi dán link Git vào `+Add -> Import from Git` thì không thấy bộ khung build S2I (`Nginx`, `Apache HTTPD`, `Node.js`, `Python`).
- **Đã khắc phục trên cụm:** Đã nạp bộ 4 `ImageStream` S2I chính hãng từ `quay.io/sclorg` vào namespace `openshift` (lưu tại `infra/05-s2i-builders/openshift-s2i-imagestreams.yaml`). Hiện Web Console và lệnh `oc new-app` đã nhận diện S2I tự động.

### 2. Lỗi `container exited on killed` (OOMKilled) hoặc treo 10–15 phút khi chọn Repo mẫu quá nặng trong Project có Quota nhỏ
- **Hiện tượng thực tế:** Khi chọn mẫu `nodeshift-starters/nodejs-rest-http.git` trên `tenant-demo`, bước `RUN npm install` không có `package-lock.json` nên phải tải và giải quyết hơn 800 gói thư viện `devDependencies`, ngốn >`400MB` RAM. Do `LimitRange` cũ của `tenant-demo` giới hạn mặc định `256Mi` RAM/container, Linux Kernel đã tiêu diệt tiến trình build (`container exited on killed`) khiến Pod ứng dụng bị treo ở `ImagePullBackOff`.
- **Đã khắc phục & Kinh nghiệm:**
  - Đã nâng `LimitRange` mặc định của `tenant-demo` lên `448Mi` RAM (cho phép tối đa `768Mi`/container) tại `infra/03-quotas/02-tenant-demo-quota.yaml`.
  - Khi demo trên `tenant-demo` (nơi cố tình đặt trần tổng `1Gi` RAM để demo bài test chặn Quota), **luôn chọn các repo website gọn nhẹ** (như mục Phần 2 bên dưới — build chỉ mất **30–60 giây**). Nếu triển khai dự án lớn (Spring Boot, Node.js lớn), hãy cấp một Project có Quota rộng như `tenant-gara` (`4 CPU`, `4Gi RAM`).

### 3. Lỗi kẹt Pod khi chạm trần `pods: 3` của `tenant-demo`
- **Hiện tượng:** Khi bấm `+Add -> Import from Git`, OpenShift tạo **đồng thời 2 Pod** (`1 Pod Build` đang chạy + `1 Pod Deployment` đứng chờ Image). Vì `tenant-demo` khóa trần tối đa **`3` Pods**, nếu trong `tenant-demo` đang chạy sẵn `2` ứng dụng cũ thì ứng dụng thứ `3` sẽ không đủ chỗ tạo Pod Build (`2 + 2 = 4 > 3`).
- **Cách xử lý:** Trước khi đẩy dự án mới vào `tenant-demo`, kiểm tra `oc get pods -n tenant-demo`; nếu đã có 2 Pod đang chạy thì xóa bớt 1 app thử nghiệm cũ (trên Web Console: chuột phải vào vòng tròn ứng dụng trong **Topology $\rightarrow$ Delete Application**).

### 4. Lỗi `ERR_NAME_NOT_RESOLVED` khi mở tên miền `.apps-crc.testing` mới trên trình duyệt
- **Hiện tượng:** Mỗi ứng dụng mới sinh ra một tên miền `<tên-app>-tenant-demo.apps-crc.testing` chưa có trong file `hosts` của Windows.
- **Giải pháp triệt để (Không cần sửa file `hosts`):** Khi tạo Route (trên Web Console hoặc CLI), đặt tên miền theo dạng:
  ```text
  <tên-website>.100.88.13.67.nip.io
  ```
  Dịch vụ DNS tự động `nip.io` phân giải thẳng tên miền này về IP Tailscale `100.88.13.67` của máy chủ OpenShift — mở được ngay trên Chrome của mọi máy trong mạng Tailscale!

---

## PHẦN 2: CÁC DỰ ÁN WEBSITE MẪU ĐƠN GIẢN ĐÃ KIỂM CHỨNG CHẠY MƯỢT 100%

Bạn có thể dùng ngay 3 dự án dưới đây để thực hành hoặc trình diễn trực tiếp trước Hội đồng (đều chạy Non-root cổng `8080`, build xong dưới **60 giây**):

| STT | Loại dự án | Đường dẫn nguồn (Git URL / Thư mục) | Thời gian Build | Ghi chú |
|---|---|---|---|---|
| **1** | **Website tĩnh Nginx (GitHub S2I)** | `https://github.com/sclorg/nginx-ex.git` | ~`60 giây` | Repo mẫu chính thức của Red Hat SCLorg, giao diện Welcome Nginx chuẩn OpenShift |
| **2** | **Website tĩnh Apache (GitHub S2I)** | `https://github.com/sclorg/httpd-ex.git` | ~`45 giây` | Repo mẫu chính thức của Red Hat SCLorg chạy trên Apache HTTPD 2.4 Non-root |
| **3** | **Website Cloud Portfolio Tiếng Việt (Thư mục trên Laptop)** | `workloads/tenant-demo-samples/simple-portfolio-web` | ~`33 giây` | Đã đẩy sẵn lên `tenant-demo`, mở xem ngay tại: **`https://portfolio.100.88.13.67.nip.io`** |

---

## PHẦN 3: HƯỚNG DẪN CHI TIẾT TỪNG BƯỚC ĐẨY DỰ ÁN MỚI LÊN OPENSHIFT

### CÁCH 1: Đẩy từ GitHub bằng Giao diện Web Console (Trực quan nhất khi Demo)

1. Mở trình duyệt truy cập: `https://console-openshift-console.apps-crc.testing`
2. Chọn **`htpasswd_provider`** $\rightarrow$ đăng nhập tài khoản **`dev-guest`** / mật khẩu **`Guest@2026`**.
3. Chuyển sang góc nhìn **Developer** (menu góc trên bên trái) và chọn Project **`tenant-demo`**.
   *(Mẹo: Nhìn trên màn hình **Topology**, nếu đang có từ 2 vòng tròn ứng dụng trở lên thì chuột phải xóa bớt 1 ứng dụng test cũ để chừa slot trong giới hạn `3 Pods`).*
4. Ở thanh menu trái, bấm **`+Add`** $\rightarrow$ chọn ô **`Import from Git`**.
5. Điền các thông tin sau:
   - **Git Repo URL:** Dán `https://github.com/sclorg/nginx-ex.git` (hoặc `https://github.com/sclorg/httpd-ex.git`).
   - **Import Strategy:** Nếu hệ thống tự chọn S2I Builder là **Nginx** (hoặc bấm *Edit Import Strategy* $\rightarrow$ chọn *Builder Image* $\rightarrow$ chọn **Nginx** hoặc **Apache HTTP Server**).
   - **Application / Name:** Đặt tên ngắn gọn, ví dụ `my-web`.
   - **Target port:** Đảm bảo là **`8080`**.
6. Kéo xuống cuối trang, bấm mở mục **`Show advanced Routing options`**:
   - Đánh dấu tích **`Create a route to the Application`**.
   - **Hostname:** Gõ **`my-web.100.88.13.67.nip.io`** *(để xem ngay trên Chrome không cần sửa file `hosts`)*.
   - Đánh dấu tích **`Secure Route`**:
     - **TLS Termination:** Chọn **`Edge`**.
     - **Insecure Traffic:** Chọn **`Redirect`**.
7. Bấm nút **`Create`**.
8. Chờ khoảng **45–60 giây** để vòng tròn trên màn hình **Topology** chuyển sang màu xanh đậm, sau đó bấm vào biểu tượng mũi tên mở link ở góc phải vòng tròn $\rightarrow$ trang web `https://my-web.100.88.13.67.nip.io` sẽ hiển thị ngay lập tức!

---

### CÁCH 2: Đẩy một Website tự viết từ Thư mục trên Laptop (Không cần GitHub, không cần Docker)

Giả sử bạn có một website tĩnh (HTML/CSS/JS hoặc thư mục `dist/` sau khi build React/Vue) nằm ở thư mục `D:\my-website`:

#### Bước 1: Tạo file `Dockerfile` chuẩn Non-Root OpenShift đặt ngay trong `D:\my-website\Dockerfile`
```dockerfile
FROM nginxinc/nginx-unprivileged:alpine

USER 0
COPY . /usr/share/nginx/html/
RUN chgrp -R 0 /usr/share/nginx/html /var/cache/nginx /var/run /var/log/nginx && \
    chmod -R g=u /usr/share/nginx/html /var/cache/nginx /var/run /var/log/nginx

USER 1001
EXPOSE 8080
CMD ["nginx", "-g", "daemon off;"]
```

#### Bước 2: Đẩy lên bằng 1 lệnh tự động (hoặc 4 lệnh `oc` chuẩn)
- **Cách nhanh 1 lệnh (dùng script đã viết sẵn trong dự án):**
  ```bash
  "C:\Program Files\Git\bin\bash.exe" workloads/tenant-demo-samples/scenario-c-local-folder.sh "D:/my-website" my-website
  ```
- **Hoặc gõ từng lệnh `oc` để hiểu rõ bản chất:**
  ```powershell
  # 1. Đăng nhập tài khoản người thuê
  oc login https://api.crc.testing:6443 -u dev-guest -p Guest@2026

  # 2. Khởi tạo Binary BuildConfig
  oc new-build --name=my-website --binary --strategy=docker -n tenant-demo

  # 3. Tải thư mục từ Laptop lên cụm OpenShift để build thành Image
  oc start-build my-website --from-dir="D:\my-website" --follow -n tenant-demo

  # 4. Tạo Deployment, Service & mở Route HTTPS qua nip.io
  oc new-app my-website -n tenant-demo
  oc create route edge my-website --service=my-website --hostname=my-website.100.88.13.67.nip.io --insecure-policy=Redirect -n tenant-demo
  ```
- Mở trình duyệt vào ngay: **`https://my-website.100.88.13.67.nip.io`**!

---

### CÁCH 3: Tạo hẳn một Project (Tenant) mới có Quota lớn cho Dự án Full-stack (Dành cho `kubeadmin`)

Nếu bạn muốn đẩy một dự án lớn (Node.js/Next.js nhiều thư viện, Spring Boot, Python + Database) mà không muốn bị bó hẹp trong trần `3 Pods / 1Gi RAM` của `tenant-demo`, hãy đăng nhập `kubeadmin` và tạo một Project mới:

```powershell
# 1. Tạo Project mới
oc new-project tenant-newapp --display-name="Du an Moi"

# 2. (Tùy chọn) Cấp quyền quản trị dự án này cho dev-guest hoặc dev-gara
oc adm policy add-role-to-user edit dev-guest -n tenant-newapp
```
Trong Project mới không bị khóa trần thấp như `tenant-demo`, bạn có thể build bất kỳ dự án Node.js, Java, Python nặng nào mà không lo bị giới hạn `3 Pods` hay `OOMKilled`.
