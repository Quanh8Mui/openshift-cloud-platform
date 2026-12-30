#!/usr/bin/env bash
# BÀI KIỂM THỬ 2: KIỂM SOÁT HẠN MỨC TÀI NGUYÊN (RESOURCEQUOTA ENFORCEMENT)
# Mục tiêu:
#   - Đăng nhập bằng tài khoản người thuê dev-guest (chỉ có quyền edit trên tenant-demo).
#   - Thử scale Deployment guest-nginx-demo lên 6 replicas (vượt trần pods: 3, requests.cpu: 500m, limits.memory: 1Gi).
#   - Ghi nhận thông điệp lỗi 'exceeded quota' từ Kubernetes Admission Controller.
#   - Đưa số lượng replica trở về 1 để khôi phục trạng thái ổn định.

set -euo pipefail

echo "======================================================================"
echo " TEST 2: KIỂM THỬ CHẶN VƯỢT TRẦN TÀI NGUYÊN (RESOURCEQUOTA)"
echo "======================================================================"

API_SERVER=$(oc whoami --show-server)
TMP_KUBE=$(mktemp)
trap 'rm -f "${TMP_KUBE}"' EXIT

echo "--- [Bước 2.1] Đăng nhập phiên riêng bằng user 'dev-guest' ---"
oc login "${API_SERVER}" -u dev-guest -p 'Guest@2026' --insecure-skip-tls-verify=true --kubeconfig="${TMP_KUBE}"
echo "[INFO] User hiện tại trong phiên test: $(oc whoami --kubeconfig="${TMP_KUBE}")"
echo ""

echo "--- [Bước 2.2] Trạng thái ResourceQuota của tenant-demo trước khi scale ---"
oc get resourcequota tenant-demo-quota -n tenant-demo --kubeconfig="${TMP_KUBE}"
echo ""

echo "--- [Bước 2.3] Thử scale guest-nginx-demo lên 6 replicas (vượt giới hạn pods=3) ---"
oc scale deployment/guest-nginx-demo --replicas=6 -n tenant-demo --kubeconfig="${TMP_KUBE}"
sleep 5

echo ""
echo "--- [Bước 2.4] Trạng thái Pods & ResourceQuota khi bị khóa trần ---"
oc get pods -n tenant-demo --kubeconfig="${TMP_KUBE}"
echo ""
oc get resourcequota tenant-demo-quota -n tenant-demo --kubeconfig="${TMP_KUBE}"
echo ""

echo "--- [Bước 2.5] Trích xuất log sự kiện lỗi 'exceeded quota' từ ReplicaSet ---"
QUOTA_EVENTS=$(oc get events -n tenant-demo --kubeconfig="${TMP_KUBE}" | grep -i "exceeded quota" || true)
if [[ -z "${QUOTA_EVENTS}" ]]; then
  QUOTA_EVENTS=$(oc describe rs -l app=guest-nginx-demo -n tenant-demo --kubeconfig="${TMP_KUBE}" | grep -i "exceeded quota" || true)
fi

echo "${QUOTA_EVENTS}"

if [[ -z "${QUOTA_EVENTS}" ]]; then
  echo "[FAIL] Không tìm thấy thông báo chặn 'exceeded quota'!"
  oc scale deployment/guest-nginx-demo --replicas=1 -n tenant-demo --kubeconfig="${TMP_KUBE}"
  exit 1
fi
echo "[PASS] Hệ thống OpenShift đã chặn tạo Pod vượt hạn mức với lỗi 'exceeded quota'!"
echo ""

echo "--- [Bước 2.6] Khôi phục guest-nginx-demo về 1 replica ---"
oc scale deployment/guest-nginx-demo --replicas=1 -n tenant-demo --kubeconfig="${TMP_KUBE}"
oc rollout status deployment/guest-nginx-demo -n tenant-demo --timeout=60s --kubeconfig="${TMP_KUBE}"

echo ""
echo "======================================================================"
echo " KẾT LUẬN TEST 2: RESOURCEQUOTA KHÓA TRẦN TÀI NGUYÊN CHÍNH XÁC 100%"
echo "======================================================================"
