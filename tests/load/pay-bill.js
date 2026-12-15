// Load test for NFR-2: 100 payments per second for 60 seconds, fewer than 1% technical errors.
// Run: k6 run -e BASE_URL=http://localhost:8080 -e TOKENS_FILE=./tokens.json tests/load/pay-bill.js
//
// PLACEHOLDERS: the payment endpoint and request body below must match the Payments API once it
// exists (path, field names, headers). Change only the three marked constants and the body.
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PAY_PATH = __ENV.PAY_PATH || '/api/payments';            // PLACEHOLDER: real payment path
const tokens = JSON.parse(open(__ENV.TOKENS_FILE || './tokens.json')); // one login token per funded customer

export const options = {
  scenarios: {
    pay_bills: {
      executor: 'constant-arrival-rate',
      rate: 100,
      timeUnit: '1s',
      duration: '60s',
      preAllocatedVUs: 200,
      maxVUs: 1000,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'], // fewer than 1% technical errors (team target, NFR-2)
    checks: ['rate>0.99'],
  },
};

export default function () {
  const token = tokens[(__VU * 100003 + __ITER) % tokens.length];
  const idempotencyKey = `${__VU}-${__ITER}-${Date.now()}`;
  const body = JSON.stringify({
    // PLACEHOLDER body: replace with the real request of "pay a bill"
    serviceCode: __ENV.SERVICE_CODE || 'ELECTRICITY',
    accountReference: __ENV.ACCOUNT_REFERENCE || '1234567',
    amount: '10.00',
  });

  const res = http.post(`${BASE_URL}${PAY_PATH}`, body, {
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
      'Idempotency-Key': idempotencyKey,
    },
  });

  check(res, {
    'request was accepted (2xx)': (r) => r.status >= 200 && r.status < 300,
  });
}
