#!/usr/bin/env bash
# KỊCH BẢN A (Tenant 2 - Self-Service S2I từ Git):
# Chứng minh người thuê dev-guest có thể tự triển khai mã nguồn bất kỳ từ GitHub
# thông qua cơ chế Source-to-Image (S2I) trên OpenShift 4 kèm tên miền nip.io (không cần sửa file hosts).
#
# Kho Git mẫu nhẹ khuyên dùng (build xong trong ~45-60 giây):
#   - https://github.com/sclorg/nginx-ex.git (Website tĩnh HTML/CSS trên Nginx 1.24 S2I)
#   - https://github.com/sclorg/httpd-ex.git (Website tĩnh HTML trên Apache HTTPD 2.4 S2I)

set -euo pipefail

NAMESPACE="tenant-demo"
APP_NAME="${2:-guest-s2i-web}"
GIT_REPO="${1:-https://github.com/sclorg/nginx-ex.git}"
CLUSTER_IP="${CLUSTER_IP:-100.88.13.67}"
NIP_HOST="${APP_NAME}.${CLUSTER_IP}.nip.io"

echo "============================================================"
echo " [TENANT-DEMO] KỊCH BẢN A: TRIỂN KHAI TỰ PHỤC VỤ TỪ GIT (S2I)"
echo " Repo Git : ${GIT_REPO}"
echo " Project  : ${NAMESPACE}"
echo " URL Web  : https://${NIP_HOST}"
echo "============================================================"

if ! oc get deployment "${APP_NAME}" -n "${NAMESPACE}" >/dev/null 2>&1; then
  if [[ "${GIT_REPO}" == *"nginx"* ]]; then
    oc new-app "nginx~${GIT_REPO}" --name="${APP_NAME}" -n "${NAMESPACE}"
  elif [[ "${GIT_REPO}" == *"httpd"* ]]; then
    oc new-app "httpd~${GIT_REPO}" --name="${APP_NAME}" -n "${NAMESPACE}"
  else
    oc new-app "${GIT_REPO}" --name="${APP_NAME}" -n "${NAMESPACE}"
  fi
else
  echo "[INFO] Ứng dụng ${APP_NAME} đã tồn tại, kích hoạt build mới..."
  oc start-build "${APP_NAME}" -n "${NAMESPACE}"
fi

if ! oc get route "${APP_NAME}" -n "${NAMESPACE}" >/dev/null 2>&1; then
  oc create route edge "${APP_NAME}" \
    --service="${APP_NAME}" \
    --hostname="${NIP_HOST}" \
    --insecure-policy=Redirect \
    -n "${NAMESPACE}"
fi

echo ""
echo "[INFO] Theo dõi tiến trình build S2I và khởi tạo Pod..."
oc logs -f "bc/${APP_NAME}" -n "${NAMESPACE}" || true
oc rollout status "deployment/${APP_NAME}" -n "${NAMESPACE}" --timeout=180s

echo ""
echo "[OK] Triển khai S2I thành công! Mở ngay trên trình duyệt (KHÔNG cần sửa file hosts):"
echo "     https://${NIP_HOST}"
