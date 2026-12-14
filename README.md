# Payment Gateway

A payment gateway API that lets a merchant process a card payment through an acquiring bank and retrieve it later. It is the Java solution to the [Checkout.com payment gateway challenge](https://github.com/cko-recruitment/.github/blob/main/profile/README.md).

- Java 17, Spring Boot 3.5, Gradle
- The bank is the Mountebank simulator in `imposters/` (unchanged)
- Swagger UI: http://localhost:8090/swagger-ui.html

## Running it

**Requirements:** JDK 17+ and Docker.

Everything in containers (the gateway on port 8090, the bank simulator on 8080):

```bash
docker compose up --build
```

Or the bank in Docker and the gateway from Gradle:

```bash
docker compose up -d bank_simulator
./gradlew bootRun
```

Build and run all tests:

```bash
./gradlew build
```

**Configuration:**
- `GATEWAY_BANK_BASE_URL`: the bank's URL (default `http://localhost:8080`)
- `GATEWAY_BANK_CONNECT_TIMEOUT`: default `2s`
- `GATEWAY_BANK_READ_TIMEOUT`: default `5s`

## API

All JSON is snake_case. Amounts are integers in minor units: `1050` is 10.50.

```bash
curl -i http://localhost:8090/api/v1/payments \
  -H 'Content-Type: application/json' \
  -d '{"card_number": "2222405343248877", "expiry_month": 4, "expiry_year": 2030,
       "currency": "GBP", "amount": 1050, "cvv": "123"}'
```

```http
HTTP/1.1 201 Created
Location: http://localhost:8090/api/v1/payments/8f11e7a2-b7fb-4d81-b336-ab359b3e0b07

{"id": "8f11e7a2-b7fb-4d81-b336-ab359b3e0b07", "status": "Authorized",
 "card_number_last_four": "8877", "expiry_month": 4, "expiry_year": 2030,
 "currency": "GBP", "amount": 1050}
```

`GET /api/v1/payments/{id}` returns the same body. The full card number is never returned.

**Validation:**
- `card_number`: 14–19 digits
- `expiry_month`: 1–12
- `expiry_year`: with the month, not in the past
- `currency`: `USD`, `EUR` or `GBP`
- `amount`: a positive integer
- `cvv`: 3–4 digits

All fields are required. The simulator decides by the card's last digit: odd is authorized, even is declined, and `0` makes the bank answer 503.

| Case | HTTP | Stored? |
|---|---|---|
| Authorized or Declined by the bank | `201 Created` with `Location` | Yes |
| Invalid request: **Rejected** | `400 Bad Request` | No, and the bank is not called |
| Bank answered 503, or could not be reached: **not processed**, safe to retry | `502 Bad Gateway` | No |
| Bank timed out, or answered without a readable decision: **outcome unknown**, do not retry blindly | `502 Bad Gateway` | No (see the known limitation) |
| Bank answered 400: the gateway sent a bad request | `502 Bad Gateway`, logged at ERROR | No |
| Unknown payment id | `404 Not Found` | n/a |

Errors use [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details. The `type` tells a client what happened without parsing text: `/problems/payment-rejected`, `/problems/payment-not-found`, `/problems/bank-unavailable`, `/problems/bank-outcome-unknown` or `/problems/bank-error`. A rejection lists every invalid field at once:

```json
{
  "type": "/problems/payment-rejected",
  "title": "Payment rejected",
  "status": 400,
  "payment_status": "Rejected",
  "errors": [
    {"field": "currency", "message": "must be one of USD, EUR, GBP"},
    {"field": "cvv", "message": "must be 3-4 digits"}
  ]
}
```

## How a payment flows

```mermaid
sequenceDiagram
    participant M as Merchant
    participant G as Gateway
    participant Bank as Acquiring bank

    M->>G: POST /api/v1/payments
    alt invalid
        G-->>M: 400 Rejected (bank not called)
    else valid
        G->>Bank: POST /payments
        alt 200
            Bank-->>G: authorized true / false
            G->>G: store payment (last four digits only)
            G-->>M: 201 Authorized / Declined
        else 503 or unreachable
            G-->>M: 502 bank unavailable (safe to retry)
        else timeout, or no readable decision
            G-->>M: 502 outcome unknown (may be authorized)
        else 400
            G-->>M: 502 bank error (logged at ERROR)
        end
    end
```

## Design decisions

- **Two kinds of bank failure, because the merchant's next step differs.** "Bank unavailable" means the bank certainly did not process the payment: it answered 503, or the connection could not be opened, so a retry is safe. "Outcome unknown" means the bank may have authorized it: the answer timed out, or arrived without a readable decision (another 5xx, an empty body, `"authorized": 2`). Both are 502, with a different problem `type`.
- **Known limitation: an unknown outcome is not resolved.** The gateway tells the merchant the outcome is unknown, but stores nothing, so it cannot later say whether the bank approved the payment. Resolving it needs a durable record of the attempt and reconciliation with the bank (see Next steps).
- **The bank's error bodies are never logged.** Some acquirers echo request fields, card number included, in their error messages.
- **No automatic retries.** An authorization is not idempotent, so retrying could charge the card twice.
- **The bank client speaks domain types.** `AcquiringBankClient` takes an `AuthorizationRequest` and returns an `AuthorizationResult`. The bank's JSON format stays inside `HttpAcquiringBankClient`, so the API and the bank contract can change independently, and a second acquirer is a second adapter.
- **Rejected payments are not stored.** The challenge defines Rejected as "no payment could be created". They are still counted in metrics.
- **Declined is a 201.** The payment was processed correctly; the bank said no.
- **Card data is minimised.** The stored payment keeps only the last four digits. The full card number and CVV are masked in `toString()`, never echoed in errors, and a test fails the build if they appear in the logs.
- **One error list.** Currency is validated as a String rather than bound to an enum, so an unsupported currency is reported together with every other invalid field.
- **Strict JSON, in both directions.** A value of the wrong type is rejected, never converted: `"amount": "1050"` and `"amount": 10.5` are Rejected, and extra JSON after the payment object is too. The same rules apply to the bank's answer, so `"authorized": 2` or `"true"` can never become an approval.
- **Short timeouts:** 2s to connect, 5s to answer, because a shopper is waiting at checkout.
- **An injected `Clock`** makes the expiry check testable, including the December to January rollover. A card is valid until the end of its expiry month (UTC).
- **Spring Boot was upgraded from 3.1 to 3.5**, which is supported and brings `RestClient`.

## Assumptions

- There is no merchant authentication, so any caller can read any payment by id.
- Actuator and Swagger UI share the API's port to keep the setup simple. In production, actuator would move to a separate management port and Swagger UI would be turned off.
- There is no Luhn check; the challenge does not ask for one.
- The in-memory repository is acceptable, as the challenge says. It is thread-safe, but data is lost on restart.
- The bank's `authorization_code` is stored with the payment, for capture, refunds and reconciliation, but not returned, because the specified response fields do not include it.

## Observability

- **Health:** `/actuator/health/liveness` and `/actuator/health/readiness`. Readiness deliberately ignores the bank: a bank outage should raise an alert, not take the gateway out of rotation.
- **Metrics** at `/actuator/prometheus`:
  - `payments_processed_total{status}`
  - `bank_errors_total{type}`
  - Spring's `http_client_requests_seconds`, for bank latency
- **Tracing:** every log line carries a `traceId`, and the trace is passed to the bank in a `traceparent` header.
- **Logs:** one INFO line per processed payment and per rejection (field names only, never values), WARN when the bank is unavailable or the outcome is unknown, ERROR only when a person has to act.

## Testing

`./gradlew build` runs all tests.

- **Unit:** every validation rule, the service logic, card masking.
- **Bank client against WireMock:** the exact bank contract, and how each answer is handled (200, 200 without a readable decision, 400, 500, 503, timeout, refused connection).
- **Web slice (`@WebMvcTest`):** status codes, JSON shape and error responses.
- **`PaymentFlowIT`:** the full application against a WireMock bank that follows the simulator's rule. It covers each outcome end to end, malformed bank decisions, trace propagation, metrics, and that no card data reaches the logs. Its clock is pinned, so the test cards never expire.

## Performance

[`perf/load-test.js`](perf/load-test.js) is a small [k6](https://grafana.com/docs/k6/latest/) load test. It sends 50 payments a second for one minute, mixing authorized, declined and bank-unavailable cards, and reads back every processed payment. It uses an open model: payments keep arriving at the same rate even if the gateway slows down, as they would at a real checkout.

With the gateway and the simulator running:

```bash
k6 run perf/load-test.js
```

Or without installing k6:

```bash
docker run --rm -i -e BASE_URL=http://host.docker.internal:8090 grafana/k6 run - < perf/load-test.js
```

The run fails if more than 1% of requests fail, if more than 1% of checks fail, or if the p95 latency is over 200 ms for a POST or 100 ms for a GET. `RATE`, `DURATION` and `BASE_URL` can be overridden with `-e`.

What it shows: the gateway stays correct under concurrent load, and its own overhead. What it does not show: real capacity. The simulator answers instantly, while a real bank takes hundreds of milliseconds. With a slow bank, each payment holds a Tomcat thread (200 by default) for up to the 5s read timeout, so a bank that hangs limits the gateway to about 40 payments a second. A circuit breaker or a bulkhead around the bank call would be the next step, sized from the `http_client_requests_seconds` metric.

## Next steps

1. **Resolve unknown outcomes.** An `Idempotency-Key` header alone is not enough: if the first attempt left no record, a retry has nothing to return. The sequence is:
   1. Store the attempt as `PENDING` before calling the bank, and send its id to the bank as a reference.
   2. On a decision, update it to Authorized or Declined. On a timeout, mark it `UNKNOWN`.
   3. Reconcile `UNKNOWN` attempts with the bank, by querying it with the reference or voiding the authorization.
   4. A retry with the same `Idempotency-Key` then returns the stored attempt and its current state instead of charging the card again.
2. **A database** behind the existing `PaymentRepository` interface, which makes the service stateless and ready to scale horizontally.
3. A CI pipeline, merchant authentication, and an automated end-to-end test against the real simulator.
