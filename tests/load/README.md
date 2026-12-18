# Load test (NFR-2)

Target from the brief: 100 payments per second sustained for 1 minute against the mock billers.
Team target on top: fewer than 1% technical errors. That is 6,000 payments in the run.

## Before you run it

This is a placeholder harness, not submission evidence. The current demo has no login-token endpoint and Payment Processing expects an inquiry reference. Update the drivers and fixture setup against live OpenAPI before measuring.

1. Start the stack with the mock billers: `docker compose up -d --build`.
2. Create enough funded customers. 6,000 payments of 10.00 EGP need 60,000 EGP in total and the daily
   limit is 5,000 EGP for basic customers, so use at least 100 verified customers with enough balance
   (each pays about 60 times, 600 EGP in total, which is below any limit).
3. Save one login token per customer as a JSON array in `tests/load/tokens.json`
   (this file contains secrets: it is ignored by Git, never commit it).
4. Check the placeholders at the top of `pay-bill.js` against the real payment API.

## Run

```
k6 run -e BASE_URL=http://localhost:8080 -e TOKENS_FILE=./tokens.json tests/load/pay-bill.js
```

k6 prints the request rate, the error rate and the duration percentiles, and exits with an error if
a threshold fails. Copy these lines into the report together with the date, the laptop used (CPU, memory)
and the commit.

## Limits to state honestly in the report

- Run on one laptop, the load generator and the system compete for the same CPU.
- The mock billers answer faster than real billers.
- A run that misses 100 payments per second is reported as it is, with the bottleneck found.
