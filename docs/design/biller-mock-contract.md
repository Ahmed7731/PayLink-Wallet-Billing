# Biller Mock Contract

Applies to the three mock billers used for Phase 2 integration tests.
This contract matches the ER diagram (`V3`, `V6`), the class diagram, the sequence diagram, and FR-13/FR-14/FR-15.

## 1. Global rules

- Money on the wire is always a two-decimal string, e.g. `"350.00"`. Never float. (NFR-8)
- Internal Java code uses `com.paylink.common.Money` and `WireMoney`.
- Live biller timeout: **10 seconds** (`biller.timeout_seconds` in `config_setting`). After timeout: `Unknown`, hold stays.
- Every payment request carries `paymentReference`, `idempotencyKey`, `amount` (bill amount only, not fee), `billId`.
- Base paths in the Spring Boot app:
    - ElectroCo: `/mock/electroco`
    - AquaCo:    `/mock/aquaco`
    - TopUpNet:  `/mock/topupnet`
- Callback secret: header `X-Mock-Secret: dev-secret` (provisional per A5).

## 2. Field mapping (`biller_service_field.field_name` <-> wire)

| Biller | DB `field_name` | Wire JSON/XML field | Notes |
|---|---|---|---|
| ElectroCo | `meterNumber` | `meterNumber` | JSON |
| AquaCo | `AccountNumber` | `<aqua:AccountNumber>` | XML |
| TopUpNet | `phoneNumber` | `phoneNumber` / amount input | JSON |

## 3. Fault injection

Every mock exposes:
- `POST /__control/fault` body: `{"mode":"normal|delay|timeout|error|refuse","delayMs":12000,"errorCode":"...","count":1}`
- `GET /__control/state`
- `POST /__control/reset`

For TopUpNet also: `"callback":"success|failed|none|duplicate"`, `"callbackDelayMs":1000`.

## 4. ElectroCo (JSON, fast)
- `POST /mock/electroco/inquiry` `{"meterNumber":"M-1001"}` -> `{"billId":"EC-9001","billAmount":"350.00","currency":"EGP"}`
- `POST /mock/electroco/pay` -> `{"status":"confirmed","billerReference":"..."}` or `{"status":"refused","errorCode":"...","reason":"..."}`
- `POST /mock/electroco/status` `{"billerReference":"..."}` -> `{"status":"confirmed|refused|unknown"}`

## 5. AquaCo (XML, 2–4 s, rejects amount > bill)
- `POST /mock/aquaco/inquiry` XML `<aqua:InquiryRequest>` -> `<aqua:InquiryResponse>` with `AQ-7001`, `120.00`
- `POST /mock/aquaco/pay` XML `<aqua:PaymentRequest>`; if `Amount > 120.00` returns `Status refused` + `ERR_AMOUNT_EXCEEDS_BILL`.
- `POST /mock/aquaco/status` XML `<aqua:StatusRequest>` -> `<aqua:StatusResponse>`

## 6. TopUpNet (JSON, async callback)
- `POST /mock/topupnet/topup` -> `{"status":"accepted","topupReference":"TU-...."}` immediately.
- Later callback POST to `callbackUrl` with header `X-Mock-Secret` and body:
  ```json
  {
    "eventId": "EVT-...",
    "topupReference": "TU-0001",
    "paymentReference": "PAY-0003",
    "status": "success",
    "idempotencyKey": "cust-3-key-1",
    "reason": "only when failed"
  }
  ## ElectroCo (v2) — REST/JSON, fast, signed

- Base path: `/mock/electroco/v2`
- All v2 requests carry `X-ElectroCo-Signature: <hex HMAC-SHA256>`
  over `METHOD + "\n" + PATH + "\n" + BODY` using
  `paylink.biller.electroco.signing-secret` (default `electroco-v2-signing-secret`).
- Amounts on the wire are integer **piasters** (e.g. `35000` for `350.00 EGP`).
- `POST /mock/electroco/v2/inquiry`
  request: `{"meter":"M-1001"}`
  response: `{"billRef":"EC-9001","billAmountPiasters":35000}`
  error: `ERR_METER_REQUIRED`, `ERR_METER_NOT_FOUND`, `ERR_INVALID_SIGNATURE` (401)
- `POST /mock/electroco/v2/pay`
  request: `{"billRef":"EC-9001","amountPiasters":35000,"paymentReference":"PL-...","idempotencyKey":"..."}`
  response: `{"status":"confirmed","billerReference":"EC-9001-PAY-PL-..."}` or
  `{"status":"refused","errorCode":"...","reason":"..."}`
- `POST /mock/electroco/v2/status`
  request: `{"billerReference":"..."}`
  response: `{"status":"confirmed|refused|unknown","billerReference":"..."}`
- Fault control stays at `/mock/electroco/__control/fault`, `/state`, `/reset`.