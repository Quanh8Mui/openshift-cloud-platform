#!/usr/bin/env bash
# KỊCH BẢN B (Tenant 2 - Self-Service Container Image Non-Root):
# Triển khai nhanh nginxinc/nginx-unprivileged:alpine kèm Edge TLS Route trong tenant-demo.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
NAMESPACE="tenant-demo"

echo "============================================================"
echo " [TENANT-DEMO] KỊCH BẢN B: TRIỂN KHAI CONTAINER IMAGE NON-ROOT"
echo " Image   : nginxinc/nginx-unprivileged:alpine (port 8080)"
echo " Project : ${NAMESPACE}"
echo "============================================================"

oc apply -f "${SCRIPT_DIR}/scenario-b-docker-image.yaml"
oc rollout status deployment/guest-nginx-demo -n "${NAMESPACE}" --timeout=120s

ROUTE_HOST=$(oc get route guest-nginx-route -n "${NAMESPACE}" -o jsonpath='{.spec.host}')
echo ""
echo "[OK] Triển khai thành công trên ${NAMESPACE}!"
echo "     URL HTTPS Edge TLS: https://${ROUTE_HOST}"
