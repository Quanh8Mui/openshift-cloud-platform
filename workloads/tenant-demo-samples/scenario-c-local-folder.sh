#!/usr/bin/env bash
# KỊCH BẢN C (Tenant 2 - Đẩy trực tiếp thư mục Website từ máy tính lên OpenShift qua Binary Build):
# Cách dùng:
#   bash workloads/tenant-demo-samples/scenario-c-local-folder.sh [ĐƯỜNG_DẪN_THƯ_MỤC] [TÊN_APP]
# Mặc định đẩy thư mục mẫu: workloads/tenant-demo-samples/simple-portfolio-web

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SOURCE_DIR="${1:-${SCRIPT_DIR}/simple-portfolio-web}"
APP_NAME="${2:-portfolio-web}"
NAMESPACE="tenant-demo"
CLUSTER_IP="${CLUSTER_IP:-100.88.13.67}"
NIP_HOST="${APP_NAME}.${CLUSTER_IP}.nip.io"

echo "============================================================"
echo " [TENANT-DEMO] KỊCH BẢN C: ĐẨY THƯ MỤC CODE CỤC BỘ (BINARY BUILD)"
echo " Thư mục : ${SOURCE_DIR}"
echo " Tên App : ${APP_NAME} (Project: ${NAMESPACE})"
echo " URL Web : https://${NIP_HOST}"
echo "============================================================"

if ! oc get bc "${APP_NAME}" -n "${NAMESPACE}" >/dev/null 2>&1; then
  oc new-build --name="${APP_NAME}" --binary --strategy=docker -n "${NAMESPACE}"
fi

oc start-build "${APP_NAME}" --from-dir="${SOURCE_DIR}" --follow -n "${NAMESPACE}"

if ! oc get deployment "${APP_NAME}" -n "${NAMESPACE}" >/dev/null 2>&1; then
  oc new-app "${APP_NAME}" -n "${NAMESPACE}"
fi

if ! oc get route "${APP_NAME}" -n "${NAMESPACE}" >/dev/null 2>&1; then
  oc create route edge "${APP_NAME}" \
    --service="${APP_NAME}" \
    --hostname="${NIP_HOST}" \
    --insecure-policy=Redirect \
    -n "${NAMESPACE}"
fi

oc rollout status "deployment/${APP_NAME}" -n "${NAMESPACE}" --timeout=120s

echo ""
echo "[OK] Đẩy website từ máy tính lên OpenShift thành công!"
echo "     Mở ngay trên trình duyệt (KHÔNG cần sửa file hosts):"
echo "     https://${NIP_HOST}"
