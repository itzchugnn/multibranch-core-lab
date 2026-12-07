// Scenario C2: Burst Booking Workload (200-500 VUs for 60s)
// Evaluates Pessimistic vs Optimistic locking throughput, latency percentiles, and 409/5xx rates.
// To be populated after Booking API (Flow 2) is implemented in Phase 2/3.
import http from "k6/http";
import { check } from "k6";

export const options = {
  scenarios: {
    burst_booking: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "10s", target: 200 },
        { duration: "40s", target: 300 },
        { duration: "10s", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],
  },
};

const BASE_URL = __ENV.BASE_URL || "http://app:8080";

export default function () {
  const res = http.get(`${BASE_URL}/api/v1/health/smoke`);
  check(res, { "placeholder health 200": (r) => r.status === 200 });
}
