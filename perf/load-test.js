// k6 load test for the payment gateway, run against the bank simulator.
//
// It checks that the gateway stays correct and fast under concurrent load.
// The simulator answers instantly, so the numbers measure the gateway's own
// overhead, not a real bank's latency.
//
//   k6 run perf/load-test.js
//   k6 run -e RATE=100 -e DURATION=30s perf/load-test.js

import { check } from "k6";
import http from "k6/http";

const BASE_URL = __ENV.BASE_URL || "http://localhost:8090";
const PAYMENTS = `${BASE_URL}/api/v1/payments`;

// The simulator decides by the last digit: odd is authorized, even is
// declined, and 0 makes the bank answer 503, which the gateway returns as 502.
const AUTHORIZED_CARD = "2222405343248877";
const DECLINED_CARD = "2222405343248878";
const BANK_ERROR_CARD = "2222405343248870";
const CARDS = [AUTHORIZED_CARD, DECLINED_CARD, BANK_ERROR_CARD];

export const options = {
  scenarios: {
    payments: {
      // Open model: new payments keep arriving at the same rate even when the
      // gateway slows down, as shoppers at checkout would.
      executor: "constant-arrival-rate",
      rate: Number(__ENV.RATE || 50),
      timeUnit: "1s",
      duration: __ENV.DURATION || "1m",
      preAllocatedVUs: 20,
      maxVUs: 100,
    },
  },
  thresholds: {
    "http_req_failed": ["rate<0.01"],
    "http_req_duration{name:POST /payments}": ["p(95)<200"],
    "http_req_duration{name:GET /payments/{id}}": ["p(95)<100"],
    "checks": ["rate>0.99"],
  },
};

// A 502 is the expected answer for the bank error card, not a failure.
const POST_STATUSES = http.expectedStatuses(201, 502);

export default function () {
  const card = CARDS[Math.floor(Math.random() * CARDS.length)];
  const res = http.post(PAYMENTS, paymentJson(card), {
    headers: { "Content-Type": "application/json" },
    tags: { name: "POST /payments" },
    responseCallback: POST_STATUSES,
  });

  if (card === BANK_ERROR_CARD) {
    check(res, { "bank unavailable is 502": (r) => r.status === 502 });
    return;
  }

  const expected = card === AUTHORIZED_CARD ? "Authorized" : "Declined";
  const created = check(res, {
    "processed payment is 201": (r) => r.status === 201,
    "status matches the card": (r) => r.json("status") === expected,
  });
  if (!created) {
    return;
  }

  const id = res.json("id");
  const stored = http.get(`${PAYMENTS}/${id}`, {
    tags: { name: "GET /payments/{id}" },
  });
  check(stored, {
    "stored payment is 200": (r) => r.status === 200,
    "stored payment matches": (r) => r.json("id") === id,
  });
}

function paymentJson(cardNumber) {
  return JSON.stringify({
    card_number: cardNumber,
    expiry_month: 4,
    expiry_year: new Date().getUTCFullYear() + 2,
    currency: "GBP",
    amount: 1050,
    cvv: "123",
  });
}
