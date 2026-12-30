import http from 'k6/http';
import { check, sleep } from 'k6';

const ROUTE_HOST = __ENV.ROUTE_HOST || 'gara-web-route-tenant-gara.apps-crc.testing';
const CLUSTER_IP = __ENV.CLUSTER_IP || '100.88.13.67';
const STRESS_MS = __ENV.STRESS_MS || '250';

export const options = {
  insecureSkipTLSVerify: true,
  hosts: {
    [ROUTE_HOST]: CLUSTER_IP,
  },
  stages: [
    { duration: '20s', target: 10 }, // Khởi động tải: tăng lên 10 VUs
    { duration: '40s', target: 30 }, // Gia tăng tải: tăng lên 30 VUs
    { duration: '45s', target: 50 }, // Đỉnh tải: duy trì lên 50 VUs để kích hoạt HPA mở rộng tối đa
    { duration: '15s', target: 0 },  // Hạ tải kết thúc chu kỳ 2 phút (120s)
  ],
  thresholds: {
    http_req_failed: ['rate<0.05'],
  },
};

export default function () {
  const url = `https://${ROUTE_HOST}/api/stress?ms=${STRESS_MS}`;
  const res = http.get(url, {
    timeout: '15s',
  });

  check(res, {
    'HTTP status 200': (r) => r.status === 200,
    'Payload status ok': (r) => r.body && r.body.includes('"status":"ok"'),
  });

  sleep(0.1);
}
