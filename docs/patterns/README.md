# Design patterns

Each pattern has a short note with the problem, the code before, the AI refactoring prompt and answer, the critique
of that answer and the final code. The table says where the pattern is in the repository. Paths marked with
"expected" are written by the owner of the module. The owner confirms or corrects the path when the module is merged.

| # | Pattern | Problem it solves | Folders | Note | Owner |
|---|---|---|---|---|---|
| 1 | Chain of Responsibility | Four fraud rules that change independently and run in a fixed order | `src/main/java/com/paylink/fraud/application` | [chain-of-responsibility.md](chain-of-responsibility.md) | Ahmed Mansour |
| 2 | State | The payment may only follow the transitions of section 2.5 | `src/main/java/com/paylink/payment/domain` | [state-payment.md](state-payment.md) | Ahmed Hassan |
| 3 | Strategy | Four ways to calculate a fee (fixed, percentage, tiered, promotion) | `src/main/java/com/paylink/fees/domain` | [strategy-fees.md](strategy-fees.md) | Ahmed Hassan |
| 4 | Adapter and Factory | Each biller has its own protocol and field names | expected: `src/main/java/com/paylink/billerintegration` | to be written | Mark Emad |
| 5 | Observer | Notifications must react to payment events without the payment knowing them | `src/main/java/com/paylink/common/events` (the subject side) and `src/main/java/com/paylink/notifications` | [observer.md](observer.md) | Mahmoud Sultan |
| 6 | Command (optional) | A status query that is repeated after 1, 5 and 15 minutes | expected: `src/main/java/com/paylink/billerintegration` | to be written | Mark Emad |

The brief needs at least 5 patterns. Pattern 6 is extra.

