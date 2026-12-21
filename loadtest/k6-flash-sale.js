import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://localhost:8081';
const STOCK = Number(__ENV.STOCK || 1000);
const VUS = Number(__ENV.VUS || 200);
const successfulReservations = new Counter('reservations_success');
const unexpectedErrors = new Counter('unexpected_errors');

export const options = {
  vus: VUS,
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_duration: ['p(95)<500'],
  },
};

export function setup() {
  const response = http.post(`${BASE}/api/eval/setup`, JSON.stringify({
    store_id: 'store-1',
    product_id: 'prod-1',
    stock: STOCK,
    users: VUS,
  }), {
    headers: { 'Content-Type': 'application/json' },
  });
  check(response, { 'setup succeeded': (r) => r.status === 200 });
  return response.json('users');
}

export default function (users) {
  const user = users[(__VU - 1) % users.length];
  const response = http.post(`${BASE}/api/cart/reserve`, JSON.stringify({
    store_id: 'store-1',
    product_id: 'prod-1',
    qty: 1,
  }), {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${user.token}`,
    },
  });

  const valid = check(response, {
    'reserve returned 200, 409, or 429': (r) =>
      r.status === 200 || r.status === 409 || r.status === 429,
  });
  if (response.status === 200) {
    successfulReservations.add(1);
  }
  if (!valid) {
    unexpectedErrors.add(1);
  }
  sleep(0.05);
}

export function handleSummary(data) {
  const requestCount = data.metrics.http_reqs?.values.count || 0;
  const successCount = data.metrics.reservations_success?.values.count || 0;
  const unexpectedCount = data.metrics.unexpected_errors?.values.count || 0;
  const result = {
    requests_per_second: data.metrics.http_reqs?.values.rate || 0,
    p95_ms: data.metrics.http_req_duration?.values['p(95)'] || 0,
    error_rate: requestCount ? unexpectedCount / requestCount : 0,
    oversell_count: Math.max(0, successCount - STOCK),
  };
  return { stdout: `${JSON.stringify(result, null, 2)}\n` };
}
