#!/usr/bin/env bash
# Script Rolling Update không gián đoạn (Zero-Downtime) giữa phiên bản v1 và v2 cho gara-frontend
# Cách dùng:
#   ./workloads/gara-app/trigger-rolling-update.sh v2
#   ./workloads/gara-app/trigger-rolling-update.sh v1

set -euo pipefail

TARGET_TAG="${1:-v2}"
NAMESPACE="tenant-gara"
DEPLOYMENT="gara-frontend"
IMAGE_REPO="image-registry.openshift-image-registry.svc:5000/${NAMESPACE}/${DEPLOYMENT}"

if [[ "${TARGET_TAG}" != "v1" && "${TARGET_TAG}" != "v2" ]]; then
  echo "[ERROR] Phiên bản không hợp lệ: '${TARGET_TAG}'. Chỉ chấp nhận 'v1' hoặc 'v2'."
  exit 1
fi

echo "============================================================"
echo " KÍCH HOẠT ROLLING UPDATE (ZERO-DOWNTIME): ${DEPLOYMENT} -> ${TARGET_TAG}"
echo " Chiến lược: maxSurge=1, maxUnavailable=0"
echo "============================================================"

oc set image "deployment/${DEPLOYMENT}" "${DEPLOYMENT}=${IMAGE_REPO}:${TARGET_TAG}" -n "${NAMESPACE}"
oc rollout status "deployment/${DEPLOYMENT}" -n "${NAMESPACE}" --timeout=120s

echo ""
echo "[OK] Hoàn tất cập nhật ${DEPLOYMENT} sang phiên bản ${TARGET_TAG} không gián đoạn!"
oc get pods -l app="${DEPLOYMENT}" -n "${NAMESPACE}" -o wide
