# Rule Test Cases

All examples below are **generated test vectors** based on anonymized message structures, with invented amounts and placeholder entities. They are not copied from the supplied XML. They are proposals for future tests only; this exercise did not modify or execute production fixtures. Preserve the existing Phase 1 50-case expectations unchanged.

| ID | Synthetic SMS structure | Expected result | Must not happen |
|---|---|---|---|
| R01 | `A/c <ACCOUNT> debited INR 1,250 at <GROCERY_MERCHANT>; available balance INR 4,500; Ref <R1>.` | Posted DEBIT; transaction amount 1,250; balance 4,500 excluded; Groceries suggestion only if counterparty evidence matches; user confirms category. | Select balance as transaction amount; classify solely from “debited.” |
| R02 | `<ACCOUNT> credited INR 2,000 from <VPA>; available balance INR 8,500; UPI Ref <R2>.` | Posted CREDIT; amount 2,000; unknown P2P receipt; review; no income category until explained. | Count every credit as income or include balance in amount. |
| R03 | `INR 900 paid to <MERCHANT> via <GATEWAY> UPI Ref <R3>.` | Posted DEBIT; merchant `<MERCHANT>`; channel/gateway and reference separate; retain original raw evidence. | Normalize merchant to the gateway, VPA, or reference. |
| R04 | `Salary of INR 75,000 credited to <ACCOUNT> by <EMPLOYER>; Ref <R4>.` | Posted CREDIT; Salary income candidate; amount 75,000; confirm if employer/context is not trusted. | Treat a salary-related notice, loan, or reimbursement as salary. |
| R05 | `INR 4,000 payment received on credit card <CARD>; Ref <R5>.` | Credit-card settlement; neutral liability payment, not income. | Add as income because text says “received.” |
| R06 | `INR 1,100 spent at <MERCHANT> on credit card <CARD>; Ref <R6>.` | Posted purchase DEBIT; ordinary expense candidate, category from merchant/purpose, user confirmation retained. | Treat as a credit-card bill settlement. |
| R07 | `Refund INR 650 credited to <ACCOUNT>; original Ref <R7>.` | Posted refund/reversal; link candidate to original event by reference; report as refund/contra-expense, not ordinary income. | Treat refund as salary/other income or silently create a second expense. |
| R08 | `Refund of INR 650 initiated; amount expected on card in 3-5 business days.` | REFUND_PENDING; no posted ledger credit yet; review if original event cannot be linked later. | Treat “initiated” as money received. |
| R09 | `INR 2,500 card transaction pending authorization at <MERCHANT>.` | PENDING; do not include in posted totals until a settlement message arrives. | Record a final expense and then count the settlement again. |
| R10 | `Payment INR 800 to <COUNTERPARTY> failed; your account was not charged.` | FAILED; no financial transaction row. | Create a debit because amount and recipient are present. |
| R11 | `INR 10,000 transferred from <ACCOUNT_A> to own linked account <ACCOUNT_B>.` | Internal transfer candidate; neutral reporting treatment when ownership is explicit; review otherwise. | Count as ordinary expense and income pair. |
| R12 | `INR 3,000 sent to <UNKNOWN_PERSON> by UPI; Ref <R12>.` | DEBIT; unknown P2P event; review whether it is purchase, gift, reimbursement, or transfer. | Invent a merchant or expense category from the UPI handle. |
| R13 | `INR 2,400 paid to <SAME_MERCHANT>; Ref <R13A>.` and a second message with `Ref <R13B>` | Two distinct posted events. | Merge solely because amount, merchant, and date match. |
| R14 | Bank and app alerts share `Ref <R14>`, amount, direction, and close time but have different wording. | Duplicate candidate; show both source observations and ask user before merging. | Auto-merge or discard either alert. |
| R15 | `Your card is eligible for EMI up to INR 50,000; apply now.` | Marketing/non-financial; no transaction. | Create an EMI, loan, or debit event. |
| R16 | `Never share your OTP, PIN, or password.` | Authentication/security notice; exclude from ledger and do not retain as a transaction. | Treat numeric OTP content as amount or transaction data. |
| R17 | `Autopay of INR 999 for <SUBSCRIPTION> completed; Ref <R17>.` | Posted DEBIT subscription expense candidate. Recurrence remains unconfirmed until subsequent settled events. | Create a recurring schedule from one authorization/notice. |
| R18 | `INR 5,000 credited to <ACCOUNT>.` | Posted CREDIT if parser evidence confirms it; event unknown and review required. | Treat as ordinary income without a source/purpose. |
| R19 | Re-import the same device SMS row (same local row ID, sender and body). | Idempotent import: one observation. | Create a second record on re-scan. |
| R20 | Two distinct device SMS row IDs have identical sender and body but different receipt times. | Keep as distinct observations unless reference/event evidence or user review establishes duplication. | Drop one solely because sender and raw body hash match. |

## Required assertions for implementation

- Assert the original Phase 1 direction, amount, and merchant regressions continue to pass without editing their expected values.
- Assert state exclusions do not enter the actual financial ledger or totals.
- Assert event type and reporting treatment are tested separately from direction.
- Assert amount role selection for transaction amount versus balance/limit/due.
- Assert raw SMS evidence is unchanged while merchant/channel/description are independently exposed.
- Assert ambiguous cases produce review reasons rather than guessed event/category/confidence.
- Assert exact-reference duplicates are only candidates; merge and duplicate exclusion remain user-confirmed.
- Assert synthetic OTP/security and marketing messages never become transactions.

Use locally generated fixtures with synthetic values for numeric regression because the supplied XML redacts most amounts. Do not claim real-corpus amount accuracy until a privacy-safe, digit-preserving local validation set is available.
