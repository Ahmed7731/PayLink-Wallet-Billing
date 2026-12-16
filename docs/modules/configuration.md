# Configuration of the business rules (FR-24)

The limits, fees, timeouts and retry delays are not in the code. They are rows of the table `config_setting`
(created and filled by migration V7). Modules read them through `ConfigProvider` on every call, so a new value is
used by the next payment without a restart or a redeploy. An admin changes them with the REST endpoints below.

## Endpoints

| Method and path | Purpose |
|---|---|
| `GET /api/config` | all values with the time of their last change |
| `GET /api/config/{key}` | one value, for example `/api/config/limit.daily.basic` |
| `PUT /api/config/{key}` | change one value. Body: `{"value": "6000", "reason": "Raised for the pilot"}` |

The header `X-Actor` names the admin. A reason is required. Every change is saved together with an audit record
(action `UPDATE_CONFIG`, entity `config_setting`, entity id = the key, reason = your reason and the old and new
value) in one transaction.

## Keys and rules

| Key | Meaning | Rule for a new value |
|---|---|---|
| `limit.daily.basic`, `limit.daily.verified` | daily limit in EGP | amount above 0, at most 2 decimals. Basic cannot be higher than verified. |
| `limit.single.min`, `limit.single.max` | smallest and largest single payment in EGP | amount above 0. Min cannot be higher than max. |
| `velocity.max_payments`, `velocity.window_seconds`, `velocity.block_minutes` | velocity rule | whole number from 1 to 1000000 |
| `fee.fixed.amount`, `fee.percent.min`, `fee.tier.threshold`, `fee.tier.low`, `fee.tier.high` | fee amounts in EGP | amount from 0, at most 2 decimals |
| `fee.percent.rate`, `commission.rate` | percentage fee and agent commission | rate from 0 to 1 with at most 4 decimals (0.40 is 40%) |
| `biller.timeout_seconds`, `notification.max_retries`, `inquiry.validity_minutes` | timeouts and retries | whole number from 1 to 1000000 |
| `unknown.retry_minutes` | delays of the status queries, for example `1,5,15` | comma-separated whole numbers |

A value that breaks a rule is refused with `400 INVALID_CONFIG_VALUE` and nothing changes. A change that would put two
related limits in the wrong order is refused with `409 CONFIG_CONFLICT`. An unknown key gives `404 CONFIG_KEY_UNKNOWN`.

## For module owners

- Read a value with `config.getMoney("fee.fixed.amount")` or `config.getInt("biller.timeout_seconds")`. Never copy
  the value into a field when the application starts, because the admin may change it later.
- A new key needs two things: a row in a migration (a new `V8__...sql`, never an edit of V7) and a line in
  `ConfigRules`, otherwise the admin endpoint refuses to change it.
- In tests use `InMemoryConfigStore`. It is a `ConfigProvider` with the same starting values as migration V7.
- There is no login in this version, so the endpoints are not protected. The admin role is a convention until
  authentication is added.
