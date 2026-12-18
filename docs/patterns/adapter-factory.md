# Pattern note: Adapter and Factory (biller integration)

- Author: Mark Emad
- AI tool: Instinct (Private Beta)

## Problem

Payment Processing must ask a biller what a bill costs, send the payment, and re-query a payment that is still
Unknown. The three billers do not speak the same protocol: ElectroCo v2 uses REST/JSON with new field names
(`meter`, `billRef`), amounts in piasters and an HMAC signature on every request; AquaCo uses XML with an
`aqua:` namespace and its own bill id; TopUpNet accepts a JSON top-up and answers asynchronously with a callback
that must carry the configured callback secret.

Payment Processing must not know JSON, XML, signatures, field names or piaster conversion. A new biller should be
one new adapter plus catalog configuration, with no change to the payment module (FR-15, NFR-4, hard case 8).
Without the pattern, one gateway class switches on the biller code and contains every protocol.

## Code before

A representative pre-refactor shape — one gateway method that knows every protocol:

```java
public BillerAnswer pay(BillerServiceView service, String reference, String inputs, Money amount) {
    if ("ELECTROCO".equals(service.billerCode())) {
        // build JSON with meter/billRef, convert to piasters, sign HMAC, parse JSON
    } else if ("AQUACO".equals(service.billerCode())) {
        // build XML with aqua:BillId, parse XML with regex
    } else if ("TOPUPNET".equals(service.billerCode())) {
        // send JSON top-up, treat accepted as unknown and wait for callback
    } else {
        throw new ApiException(404, "BILLER_NOT_CONFIGURED", "No adapter for " + service.billerCode());
    }
}
```

Problems: every new biller edits the payment-facing gateway, the protocols cannot be tested alone, and the payment
module starts to depend on biller field names and money wire formats.

## AI refactoring prompt

```text
Role: You are a Java developer who knows the GoF design patterns well.

Context: PayLink is a Spring Boot bill-payment backend. Payment Processing talks to billers through the port
BillerGateway (inquire, pay, query). Three billers already exist: ElectroCo v2 (REST/JSON, meter/billRef, amounts
in piasters, HMAC-SHA256 signature), AquaCo (XML with aqua: namespace) and TopUpNet (JSON, asynchronous callback
with a shared secret). Each biller has different field names and protocols.

Constraints:
- Refactor to Adapter and Factory. One BillerAdapter implementation per biller, and a factory that maps the biller
  code to the adapter.
- Payment Processing must depend only on BillerGateway and must never see JSON, XML, signatures or piasters.
- A new biller must need only a new adapter and catalog configuration; existing payment code must not change.
- A biller timeout or inconclusive answer must return UNKNOWN, never wait forever.
- An unknown biller code must fail with 404 and error code BILLER_NOT_CONFIGURED.
- Beginner friendly. Do not add libraries.
- Say what could go wrong with your design (protocol quirks, signing, callback secrets, timeouts, caching).

Output: the port, the adapter interface, the adapters, the factory, the gateway bridge, the Spring wiring and a
list of risks.
```

## AI answer (summary)

The AI proposed `BillerAdapter` with `inquiry`, `pay` and `queryStatus`, and one implementation per biller:
`ElectroCoAdapter`, `AquaCoAdapter` and `TopUpNetAdapter`. A `BillerAdapterFactory` holds a map from biller code to
adapter and normalizes the code to upper case. `RealBillerGateway` implements the payment-side port `BillerGateway`
and chooses the adapter through the factory; it converts the payment command into a `BillerRequest`, maps
`PaymentResult` to `BillerOutcome`, and passes the TopUpNet callback URL only for mobile services. `BillerConfiguration`
creates the REST client, the adapters, the factory and the primary gateway. A `StubBillerAdapter` was kept to prove
the interface before the concrete adapters existed.

## Critique of the answer

- **Right:** Payment Processing depends on `BillerGateway`, not on any protocol class. The three adapters hide JSON,
  XML, the ElectroCo HMAC signature, the piaster conversion and the TopUpNet callback secret.
- **Right:** `BillerAdapterFactory` is the only place that knows the biller-code mapping. `getAdapter` trims and
  upper-cases the code and throws `ApiException.notFound("BILLER_NOT_CONFIGURED", ...)` for an unknown code, as
  `BillerAdapterFactoryTest` checks.
- **Right:** hard case 8 is proved by `HardCase8NewBillerTest`: a new `NetCoTestAdapter` plus catalog configuration
  creates a new biller and service, and existing payment, wallet, fee and fraud code is unchanged.
- **Caught by the tests:** TopUpNet answers `accepted`, which is not `confirmed`. `RealBillerGateway.mapOutcome`
  maps `ACCEPTED` to `UNKNOWN`, so the payment stays Unknown until the callback arrives. Treating `accepted` as
  `CONFIRMED` would have completed a top-up before the biller confirmed it.
- **Risky:** `RealBillerGateway` caches `billIds` in a `ConcurrentHashMap` keyed by adapter code and input values.
  That cache is process-local: after a restart, or on another instance, `pay` falls back to the biller reference.
  It is acceptable for the current single-process flow but must not be treated as durable state.
- **Risky:** `adapterCode` falls back to `ServiceType` when the biller code is blank (`ELECTRICITY -> ELECTROCO`,
  `WATER -> AQUACO`, `MOBILE -> TOPUPNET`). That fallback is useful for old data, but a new biller with a blank
  code could silently get the wrong adapter. The catalog must keep requiring an explicit biller code.
- **Risky:** callback security belongs to the adapter. `TopUpNetAdapter.handleCallback` rejects a wrong secret with
  409 `INVALID_CALLBACK_SECRET`; the gateway must not bypass that check.
- **Cost:** one interface, three adapters, one factory and one bridge. The gain is that a new biller is a new class
  and a configuration row, and the payment module stays unaware of biller protocols.

## Final code

- `src/main/java/com/paylink/payment/api/BillerGateway.java` (the payment-side port)
- `src/main/java/com/paylink/biller/api/BillerAdapter.java` (the adapter interface)
- `src/main/java/com/paylink/biller/api/BillerRequest.java`, `InquiryResult.java`, `PaymentResult.java`,
  `CallbackPayload.java`
- `src/main/java/com/paylink/biller/application/AquaCoAdapter.java`, `ElectroCoAdapter.java`,
  `TopUpNetAdapter.java`, `StubBillerAdapter.java`
- `src/main/java/com/paylink/biller/application/BillerAdapterFactory.java`
- `src/main/java/com/paylink/biller/application/RealBillerGateway.java`
- `src/main/java/com/paylink/biller/BillerConfiguration.java`
- `src/main/java/com/paylink/biller/infrastructure/http/HttpClients.java`
- Tests: `src/test/java/com/paylink/biller/BillerAdapterFactoryTest.java`,
  `BillerAdapterIntegrationTest.java`, `HardCase8NewBillerTest.java`, `ElectroCoV2Test.java`,
  `BillerMockContractTest.java`