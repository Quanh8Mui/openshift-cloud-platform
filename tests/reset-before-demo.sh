#!/usr/bin/env bash
# SCRIPT ĐƯA HỆ THỐNG VỀ TRẠNG THÁI SẠCH TRƯỚC GIỜ BẢO VỆ ĐỒ ÁN 15 PHÚT
# Chức năng:
#   1. Chuyển gara-frontend trong tenant-gara về bản gốc v1 (để sẵn sàng demo Rolling Update lên v2).
#   2. Đảm bảo HPA hoạt động ổn định và gara-backend trở về mức cơ sở 2 replicas.
#   3. Dọn dẹp các tài nguyên thử nghiệm dư thừa (S2I/test pods) trong tenant-demo, giữ lại 1 Pod chuẩn guest-nginx-demo.
#   4. Kiểm tra sức khỏe toàn bộ Pods, Routes, PVCs và báo cáo sẵn sàng.

set -euo pipefail

echo "======================================================================"
echo " RESET HỆ THỐNG OPENSHIFT ĐA NGƯỜI THUÊ TRƯỚC GIỜ BẢO VỆ ĐỒ ÁN"
echo "======================================================================"

echo "--- [1/4] Đưa gara-frontend về phiên bản v1 ---"
oc set image deployment/gara-frontend \
  gara-frontend=image-registry.openshift-image-registry.svc:5000/tenant-gara/gara-frontend:v1 \
  -n tenant-gara
oc rollout status deployment/gara-frontend -n tenant-gara --timeout=120s

echo ""
echo "--- [2/4] Chuẩn hóa số lượng bản sao gara-backend về 2 replicas ---"
oc apply -f workloads/gara-app/03-backend-deploy-hpa.yaml
oc scale deployment/gara-backend --replicas=2 -n tenant-gara
oc rollout status deployment/gara-backend -n tenant-gara --timeout=120s
oc rollout status deployment/gara-db -n tenant-gara --timeout=120s

echo ""
echo "--- [3/4] Dọn dẹp tài nguyên test thừa trong tenant-demo ---"
oc delete deployment,service,route,buildconfig,imagestream -l app=guest-s2i-web -n tenant-demo --ignore-not-found=true
oc delete deployment,service,route,buildconfig,imagestream -l app=portfolio-web -n tenant-demo --ignore-not-found=true
oc apply -f workloads/tenant-demo-samples/scenario-b-docker-image.yaml
oc scale deployment/guest-nginx-demo --replicas=1 -n tenant-demo
oc rollout status deployment/guest-nginx-demo -n tenant-demo --timeout=120s

echo ""
echo "--- [4/4] Kiểm tra trạng thái tổng thể 2 Tenant ---"
echo "[TENANT 1: tenant-gara]"
oc get pods,svc,route,pvc,hpa -n tenant-gara
echo ""
echo "[TENANT 2: tenant-demo]"
oc get pods,svc,route,resourcequota -n tenant-demo
echo ""
echo "[OK] Hệ thống đã ở trạng thái SẠCH 100% và sẵn sàng trình diễn trước Hội đồng!"
