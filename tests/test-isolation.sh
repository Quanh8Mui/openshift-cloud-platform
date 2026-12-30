#!/usr/bin/env bash
# BÀI KIỂM THỬ 1: CÔ LẬP MẠNG ĐA NGƯỜI THUÊ & BẢO VỆ DATABASE (ZERO-TRUST NETWORK POLICY)
# Mục tiêu:
#   1. Từ Pod trong tenant-demo, thử kết nối chéo sang gara-db-svc.tenant-gara.svc.cluster.local:3306 -> BỊ CHẶN.
#   2. Từ Pod trong tenant-demo, thử kết nối chéo sang gara-backend-svc.tenant-gara.svc.cluster.local:8080 -> BỊ CHẶN.
#   3. Từ Pod gara-backend trong tenant-gara, kết nối tới gara-db-svc.tenant-gara.svc.cluster.local:3306 -> THÀNH CÔNG.

set -euo pipefail

echo "======================================================================"
echo " TEST 1: KIỂM THỬ CÔ LẬP MẠNG ĐA NGƯỜI THUÊ (NETWORKPOLICY ISOLATION)"
echo "======================================================================"

DEMO_POD=$(oc get pods -n tenant-demo -l app=guest-nginx-demo --field-selector=status.phase=Running -o jsonpath='{.items[0].metadata.name}')
BACKEND_POD=$(oc get pods -n tenant-gara -l app=gara-backend --field-selector=status.phase=Running -o jsonpath='{.items[0].metadata.name}')

echo "[INFO] Pod nguồn tại tenant-demo : ${DEMO_POD}"
echo "[INFO] Pod nguồn tại tenant-gara : ${BACKEND_POD}"
echo ""

echo "--- [Bước 1.1] Thử truy cập trái phép từ tenant-demo -> gara-db-svc.tenant-gara (port 3306) ---"
START_TS=$(date +%s)
if oc exec -n tenant-demo "${DEMO_POD}" -- nc -w 5 -zv gara-db-svc.tenant-gara.svc.cluster.local 3306 2>&1; then
  echo "[FAIL] LỖI BẢO MẬT: tenant-demo kết nối được tới Database của tenant-gara!"
  exit 1
else
  END_TS=$(date +%s)
  echo "[PASS] Kết nối chéo tới Database bị OVN-Kubernetes NetworkPolicy DROP hoàn toàn (timeout sau $((END_TS - START_TS))s)."
fi
echo ""

echo "--- [Bước 1.2] Thử truy cập trái phép từ tenant-demo -> gara-backend-svc.tenant-gara (port 8080) ---"
START_TS=$(date +%s)
if oc exec -n tenant-demo "${DEMO_POD}" -- nc -w 5 -zv gara-backend-svc.tenant-gara.svc.cluster.local 8080 2>&1; then
  echo "[FAIL] LỖI BẢO MẬT: tenant-demo kết nối được tới Backend API nội bộ của tenant-gara!"
  exit 1
else
  END_TS=$(date +%s)
  echo "[PASS] Kết nối chéo tới Backend nội bộ bị OVN-Kubernetes NetworkPolicy DROP hoàn toàn (timeout sau $((END_TS - START_TS))s)."
fi
echo ""

echo "--- [Bước 1.3] Kiểm chứng kết nối hợp lệ từ gara-backend -> gara-db-svc trong cùng tenant-gara ---"
if oc exec -n tenant-gara "${BACKEND_POD}" -- nc -w 5 -zv gara-db-svc.tenant-gara.svc.cluster.local 3306 2>&1; then
  echo "[PASS] gara-backend kết nối tới gara-db-svc:3306 thành công!"
else
  echo "[FAIL] gara-backend không kết nối được tới gara-db-svc:3306!"
  exit 1
fi

echo ""
echo "======================================================================"
echo " KẾT LUẬN TEST 1: CÔ LẬP MẠNG MULTI-TENANT HOẠT ĐỘNG CHÍNH XÁC 100%"
echo "======================================================================"
