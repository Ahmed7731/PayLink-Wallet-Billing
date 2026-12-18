# ElectroCo v2 change request

## What changed in v2
- field names: `meterNumber` -> `meter`, `billId` -> `billRef`
- amounts: EGP strings -> integer piasters (`billAmountPiasters`, `amountPiasters`)
- every request is signed: `X-ElectroCo-Signature`
- endpoints: `/mock/electroco/v2/inquiry|pay|status`

## Exact changed files
| File | Type |
|---|---|
| `src/main/java/com/paylink/biller/application/ElectroCoAdapter.java` | production - Biller Integration |
| `src/main/java/com/paylink/biller/mock/ElectroCoMockController.java` | production - Biller Integration (mock) |
| `src/main/java/com/paylink/biller/BillerConfiguration.java` | production - wiring |
| `src/main/resources/application.yml` | configuration |
| `docs/design/biller-mock-contract.md` | docs |
| `docs/design/electroco-v2-change.md` | docs |
| `src/test/java/com/paylink/biller/ElectroCoV2Test.java` | test (biller) |
| `src/test/java/com/paylink/biller/MockBillerServer.java` | test helper (biller) |
| `src/test/java/com/paylink/biller/BillerMockContractTest.java` | test (biller) |

## Files NOT changed
0 files in:
- `src/main/java/com/paylink/payment/**`
- `src/main/java/com/paylink/accounts/**`
- `src/main/java/com/paylink/fees/**`
- `src/main/java/com/paylink/fraud/**`
- `src/main/java/com/paylink/billercatalog/**`
- `src/main/java/com/paylink/reconciliation/**`
- `src/main/java/com/paylink/common/**`