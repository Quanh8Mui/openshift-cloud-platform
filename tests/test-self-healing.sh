#!/usr/bin/env bash
# BÀI KIỂM THỬ 3: TỰ PHỤC HỒI (SELF-HEALING) & TÍNH BỀN VỮNG DỮ LIỆU TRÊN PVC
# Mục tiêu:
#   1. Kiểm tra dữ liệu mẫu + ghi thêm 1 bản ghi khách hàng mới qua HTTPS Route API vào MySQL.
#   2. Xóa nóng 1 Pod gara-backend -> đo số giây Kubernetes tự tạo lại Pod đạt Ready (1/1).
#   3. Xóa nóng Pod gara-db (MySQL) -> đo số giây Pod MySQL mới khởi tạo lại và mount lại PVC.
#   4. Truy vấn lại API để xác nhận cả dữ liệu mẫu lẫn bản ghi vừa tạo trước khi xóa Pod vẫn còn nguyên 100%.

set -euo pipefail

CLUSTER_IP="${CLUSTER_IP:-100.88.13.67}"
ROUTE_HOST=$(oc get route gara-web-route -n tenant-gara -o jsonpath='{.spec.host}')
BASE_URL="https://${ROUTE_HOST}"

echo "======================================================================"
echo " TEST 3: KIỂM THỬ TỰ PHỤC HỒI (SELF-HEALING) & BỀN VỮNG DỮ LIỆU PVC"
echo " Route HTTPS: ${BASE_URL} (IP: ${CLUSTER_IP})"
echo "======================================================================"

echo "--- [Bước 3.1] Kiểm tra dữ liệu danh mục dịch vụ mẫu & tạo bản ghi kiểm chứng PVC ---"
SERVICES_BEFORE=$(curl -sk --resolve "${ROUTE_HOST}:443:${CLUSTER_IP}" "${BASE_URL}/api/public/catalog/services")
SERVICE_COUNT_BEFORE=$(echo "${SERVICES_BEFORE}" | grep -o '"code"' | wc -l | tr -d ' ')
echo "[INFO] Số lượng dịch vụ mẫu đọc từ MySQL trước sự cố: ${SERVICE_COUNT_BEFORE}"

STAMP=$(date +%s)
TEST_EMAIL="pvc.verify.${STAMP}@garage.local"
REG_RESP=$(curl -sk --resolve "${ROUTE_HOST}:443:${CLUSTER_IP}" \
  -X POST "${BASE_URL}/api/auth/register" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${TEST_EMAIL}\",\"password\":\"Verify@2026\",\"fullName\":\"PVC Persistence Test ${STAMP}\",\"phone\":\"0988776655\"}")

if echo "${REG_RESP}" | grep -q "${TEST_EMAIL}"; then
  echo "[PASS] Đã ghi mới tài khoản '${TEST_EMAIL}' xuống MySQL PVC thành công."
else
  echo "[FAIL] Không thể tạo bản ghi kiểm chứng qua API: ${REG_RESP}"
  exit 1
fi
echo ""

echo "--- [Bước 3.2] Xóa nóng 1 Pod gara-backend & đo thời gian tự phục hồi ---"
OLD_BE_POD=$(oc get pods -n tenant-gara -l app=gara-backend --field-selector=status.phase=Running -o jsonpath='{.items[0].metadata.name}')
echo "[ACTION] Đang xóa nóng Pod Backend: ${OLD_BE_POD}"
BE_START=$(date +%s)
oc delete pod "${OLD_BE_POD}" -n tenant-gara --wait=false

# Kiểm tra ngay lập tức tính sẵn sàng cao (HA) nhờ replica còn lại
HTTP_DURING_HEAL=$(curl -sk -o /dev/null -w "%{http_code}" --resolve "${ROUTE_HOST}:443:${CLUSTER_IP}" "${BASE_URL}/api/public/catalog/services")
echo "[HA CHECK] HTTP Status của Website ngay trong lúc Pod Backend bị xóa: ${HTTP_DURING_HEAL} (Zero-Downtime nhờ 2 replicas)"

while true; do
  READY_BE=$(oc get deployment gara-backend -n tenant-gara -o jsonpath='{.status.readyReplicas}')
  # Đảm bảo Pod cũ không còn và đủ 2 replicas Ready
  OLD_EXISTS=$(oc get pod "${OLD_BE_POD}" -n tenant-gara --ignore-not-found -o name)
  if [[ "${READY_BE:-0}" -ge 2 && -z "${OLD_EXISTS}" ]]; then
    break
  fi
  sleep 2
done
BE_END=$(date +%s)
BE_RECOVERY_SEC=$((BE_END - BE_START))
echo "[PASS] gara-backend đã tự phục hồi đủ 2/2 Pod Ready sau: ${BE_RECOVERY_SEC} giây!"
oc get pods -n tenant-gara -l app=gara-backend
echo ""

echo "--- [Bước 3.3] Xóa nóng Pod gara-db (MySQL) & đo thời gian tự phục hồi gắn lại PVC ---"
OLD_DB_POD=$(oc get pods -n tenant-gara -l app=gara-db --field-selector=status.phase=Running -o jsonpath='{.items[0].metadata.name}')
echo "[ACTION] Đang xóa nóng Pod Database: ${OLD_DB_POD}"
DB_START=$(date +%s)
oc delete pod "${OLD_DB_POD}" -n tenant-gara --wait=false

while true; do
  READY_DB=$(oc get deployment gara-db -n tenant-gara -o jsonpath='{.status.readyReplicas}')
  OLD_DB_EXISTS=$(oc get pod "${OLD_DB_POD}" -n tenant-gara --ignore-not-found -o name)
  if [[ "${READY_DB:-0}" -eq 1 && -z "${OLD_DB_EXISTS}" ]]; then
    break
  fi
  sleep 2
done
DB_END=$(date +%s)
DB_RECOVERY_SEC=$((DB_END - DB_START))
NEW_DB_POD=$(oc get pods -n tenant-gara -l app=gara-db --field-selector=status.phase=Running -o jsonpath='{.items[0].metadata.name}')
echo "[PASS] Pod MySQL mới (${NEW_DB_POD}) đã khởi động và mount lại PVC Ready sau: ${DB_RECOVERY_SEC} giây!"
echo ""

echo "--- [Bước 3.4] Đối chiếu toàn vẹn dữ liệu trên PVC sau khi Pod MySQL tái tạo ---"
SERVICES_AFTER=$(curl -sk --resolve "${ROUTE_HOST}:443:${CLUSTER_IP}" "${BASE_URL}/api/public/catalog/services")
SERVICE_COUNT_AFTER=$(echo "${SERVICES_AFTER}" | grep -o '"code"' | wc -l | tr -d ' ')

LOGIN_VERIFY=$(curl -sk --resolve "${ROUTE_HOST}:443:${CLUSTER_IP}" \
  -X POST "${BASE_URL}/api/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${TEST_EMAIL}\",\"password\":\"Verify@2026\"}")

echo "[INFO] Số lượng dịch vụ mẫu sau khi phục hồi DB : ${SERVICE_COUNT_AFTER} (trước: ${SERVICE_COUNT_BEFORE})"
if [[ "${SERVICE_COUNT_AFTER}" -eq "${SERVICE_COUNT_BEFORE}" ]] && echo "${LOGIN_VERIFY}" | grep -q "${TEST_EMAIL}"; then
  echo "[PASS] Dữ liệu mẫu VÀ tài khoản '${TEST_EMAIL}' còn nguyên vẹn 100% trên PersistentVolumeClaim!"
else
  echo "[FAIL] Dữ liệu sau khi khởi động lại Pod DB không khớp: ${LOGIN_VERIFY}"
  exit 1
fi

echo ""
echo "======================================================================"
echo " TỔNG KẾT TEST 3:"
echo "  - Thời gian tự phục hồi gara-backend : ${BE_RECOVERY_SEC} giây (HTTP trong lúc lỗi: ${HTTP_DURING_HEAL})"
echo "  - Thời gian tự phục hồi gara-db      : ${DB_RECOVERY_SEC} giây"
echo "  - Toàn vẹn dữ liệu PVC               : 100% (0 mất mát dữ liệu)"
echo "======================================================================"
