import http from "k6/http";
import { check, sleep } from "k6";

export const options = {
  vus: 5,
  duration: "10s",
  thresholds: {
    http_req_failed: ["rate==0"],
    http_req_duration: ["p(95)<500"],
  },
};

const BASE_URL = __ENV.BASE_URL || "http://app:8080";

export default function () {
  const res = http.get(`${BASE_URL}/api/v1/health/smoke`);
  check(res, {
    "status is 200": (r) => r.status === 200,
    "smoke status is UP": (r) => r.json("status") === "UP",
  });
  sleep(0.5);
}
