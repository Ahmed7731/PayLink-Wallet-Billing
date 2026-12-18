// Load test for NFR-2: 100 payments per second for 60 seconds, fewer than 1% technical errors.
// Self-contained: setup() discovers an active biller service, registers funded customers
// (default 1,500 so each pays 4 times in 60s, staying under the 5/60s velocity rule),
// and each iteration runs POST /api/inquiries followed by POST /api/payments.
//
// Run:
//   k6 run -e BASE_URL=http://localhost:8080 tests/load/pay-bill.js

import http from 'k6/http';
import { check, fail } from 'k6';
import exec from 'k6/execution';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const CUSTOMERS = parseInt(__ENV.CUSTOMERS || '1500', 10);
const TOPUP_AMOUNT = Number(__ENV.TOPUP_AMOUNT || '2000');
const SETUP_BATCH_SIZE = 20;

export const options = {
  setupTimeout: '300s',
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
    http_req_failed: ['rate<0.01'], // fewer than 1% technical errors (NFR-2)
    checks: ['rate>0.99'],
  },
};

function buildSafeInputs(service) {
  const inputs = {};
  const fields = service.fields || [];
  for (const field of fields) {
    const name = field.fieldName;
    const fmt = field.format || '';
    // MockBillerGateway: endsWith("8") => UNKNOWN, endsWith("9") => REFUSED, "00000000" => NOT_FOUND.
    // Values ending in "1" are always confirmed immediately.
    if (
      /phone|mobile|msisdn/i.test(name) ||
      fmt.startsWith('^01') ||
      service.serviceType === 'MOBILE'
    ) {
      inputs[name] = '01012345671';
    } else {
      inputs[name] = '12345671';
    }
  }
  return inputs;
}

export function setup() {
  const headers = { 'Content-Type': 'application/json', 'X-Actor': 'load-test' };

  // 1. Discover an active biller service (prefer MOBILE with 10.00 EGP, otherwise any active service)
  const billersRes = http.get(`${BASE_URL}/api/billers`);
  if (billersRes.status !== 200) {
    fail(`GET /api/billers failed (${billersRes.status}): ${billersRes.body}`);
  }
  const billers = billersRes.json();
  const activeServices = [];
  for (const b of billers) {
    for (const s of b.services || []) {
      if (s.active) {
        activeServices.push(s);
      }
    }
  }
  if (activeServices.length === 0) {
    fail('No active biller services found at GET /api/billers. Seed/create a biller service first.');
  }

  const chosenService =
    activeServices.find((s) => s.serviceType === 'MOBILE') || activeServices[0];
  const inputs = buildSafeInputs(chosenService);
  const requestedAmount = chosenService.serviceType === 'MOBILE' ? 10.0 : null;

  // 2. Register customers in batches (unique phone prefix per run to avoid 409 on re-runs)
  const runPrefix = String(Date.now() % 100000).padStart(5, '0');
  const accounts = [];

  for (let start = 0; start < CUSTOMERS; start += SETUP_BATCH_SIZE) {
    const end = Math.min(start + SETUP_BATCH_SIZE, CUSTOMERS);
    const regBatch = [];
    for (let i = start; i < end; i++) {
      const idx = String(i).padStart(4, '0');
      regBatch.push([
        'POST',
        `${BASE_URL}/api/accounts/customers`,
        JSON.stringify({
          name: `Load User ${i}`,
          phone: `+20${runPrefix}${idx}`,
          email: `load-${runPrefix}-${idx}@paylink.test`,
          password: 'LoadTest#2026!',
          shopName: null,
        }),
        { headers },
      ]);
    }
    const regResponses = http.batch(regBatch);

    const topUpBatch = [];
    for (const res of regResponses) {
      if (res.status !== 201) {
        fail(`Customer registration failed (${res.status}): ${res.body}`);
      }
      const acc = res.json();
      accounts.push(acc.id);
      topUpBatch.push([
        'POST',
        `${BASE_URL}/api/wallets/${acc.walletId}/top-ups`,
        JSON.stringify({
          amount: TOPUP_AMOUNT,
          source: 'CARD',
          cardNumber: '4111111111111111',
          agentId: null,
        }),
        { headers },
      ]);
    }

    const topUpResponses = http.batch(topUpBatch);
    for (const res of topUpResponses) {
      if (res.status !== 201) {
        fail(`Wallet top-up failed (${res.status}): ${res.body}`);
      }
    }
  }

  return {
    accounts,
    billerServiceId: chosenService.id,
    inputs,
    requestedAmount,
  };
}

export default function (data) {
  const iter = exec.scenario.iterationInTest;
  const accountId = data.accounts[iter % data.accounts.length];
  const baseHeaders = {
    'Content-Type': 'application/json',
    'X-Actor': 'load-test',
  };

  // Step 1: Create inquiry
  const inquiryRes = http.post(
    `${BASE_URL}/api/inquiries`,
    JSON.stringify({
      accountId,
      billerServiceId: data.billerServiceId,
      inputs: data.inputs,
      amount: data.requestedAmount,
    }),
    { headers: baseHeaders, tags: { step: 'inquiry' } }
  );

  const inquiryOk = check(inquiryRes, {
    'inquiry created (201)': (r) => r.status === 201,
  });
  if (!inquiryOk) {
    return;
  }

  const inquiryReference = inquiryRes.json('inquiryReference');

  // Step 2: Pay the inquiry
  const payRes = http.post(
    `${BASE_URL}/api/payments`,
    JSON.stringify({
      accountId,
      agentId: null,
      inquiryReference,
    }),
    {
      headers: {
        ...baseHeaders,
        'X-Idempotency-Key': `load-${iter}-${__VU}-${Date.now()}`,
      },
      tags: { step: 'payment' },
    }
  );

  check(payRes, {
    'payment accepted (201)': (r) => r.status === 201,
    'payment completed': (r) => r.status === 201 && r.json('status') === 'COMPLETED',
  });
}
