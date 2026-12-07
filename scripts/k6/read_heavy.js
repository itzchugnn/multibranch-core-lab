// Scenario C1: Read-Heavy Workload (80% Read / 20% Write)
// Evaluates Index + Redis Cache-Aside impact on RPS, p50, p95, p99, and DB CPU/RAM.
// To be populated after Core APIs (Flows 1-4) are implemented in Phase 2/3.
import http from "k6/http";
import { check } from "k6";

export const options = {
  stages: [
    { duration: "15s", target: 50 },
    { duration: "45s", target: 100 },
    { duration: "15s", target: 0 },
  ],
  thresholds: {
    http_req_failed: ["rate<0.01"],
  },
};

const BASE_URL = __ENV.BASE_URL || "http://app:8080";

export default function () {
  const res = http.get(`${BASE_URL}/api/v1/health/smoke`);
  check(res, { "placeholder health 200": (r) => r.status === 200 });
}
