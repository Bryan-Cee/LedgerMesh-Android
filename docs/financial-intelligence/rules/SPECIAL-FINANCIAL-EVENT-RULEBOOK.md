# ArthOne Special Financial Event Rulebook

**Status:** Design only; no application code is specified here.
**Accounting convention:** Amounts are positive integer paise; direction and postings represent effects. “Income impact” means genuine income, not merely cash credited.
**Related documents:** [Expense rulebook](EXPENSE-CATEGORISATION-RULEBOOK.md), [Income rulebook](INCOME-CATEGORISATION-RULEBOOK.md), [cross-category matrix](CROSS-CATEGORY-DECISION-MATRIX.md), [rule engine](RULE-ENGINE-SPECIFICATION.md), [examples](CLASSIFICATION-EXAMPLES.md), [exceptions](EXCEPTION-AND-EDGE-CASES.md).

## 1. Purpose

This rulebook classifies movements that are not ordinary purchases or income. The app must use event type and accounting effect to control reports; it must not transform every debit/credit into expense/income.

## 2. Event decision matrix

| SMS Pattern | Direction | Event Type | Income Impact | Expense Impact | Asset Impact | Liability Impact | Required Action |
|---|---|---|---|---|---|---|---|
| `Transferred to own a/c XX…`; paired credit in another owned account | Debit + credit | `INTERNAL_ACCOUNT_TRANSFER` | None | None | Move between liquid accounts | None | Match both sides using confirmed account ownership, amount/currency/reference/time; user review if one side absent. |
| `Credit card payment/bill paid` from bank | Bank debit, card liability credit | `CREDIT_CARD_BILL_PAYMENT` | None | None | Bank cash decreases | Card payable decreases | Link to card account/statement; never rebook card purchases as expenses. |
| `Card purchase/spent at merchant` | Card account debit | `CARD_PURCHASE` | None | Expense if posted | None | Card payable increases | Count posted purchase once; pending authorization not counted. |
| `SIP/mutual fund/stock purchase` | Debit | `INVESTMENT_PURCHASE` | None | None | Cash decreases, investment asset increases | None | Link investment account/folio if known; principal excluded from expense. |
| `Mutual fund redemption/sale proceeds` | Credit | `INVESTMENT_REDEMPTION` | Realized gain only when known | None | Investment asset decreases, cash increases | None | Separate principal and gain; review if cost basis/units absent. |
| `FD opened/amount placed` | Debit | `FIXED_DEPOSIT_CREATION` | None | None | Liquid cash decreases, FD asset increases | None | Link to deposit account; do not classify as expense. |
| `FD matured/principal returned` | Credit | `FIXED_DEPOSIT_MATURITY` | Interest portion only | None | FD asset decreases, cash increases | None | Split stated principal/interest; otherwise review and do not count whole amount as interest. |
| `Loan EMI/repayment` | Debit | `LOAN_REPAYMENT` or split `LOAN_PRINCIPAL_REPAYMENT` + `LOAN_INTEREST_PAYMENT` | None | Interest portion only | Cash decreases | Principal liability decreases | Split only when SMS provides components or statement link; otherwise mark unsplit and review. |
| `Loan amount disbursed/credited` | Credit | `LOAN_RECEIVED` | None | None | Cash increases | Loan liability increases | Link lender/account; never count principal as income. |
| `Refundable deposit paid` | Debit | `REFUNDABLE_SECURITY_DEPOSIT` | None | None unless forfeited | Deposit receivable increases; cash decreases | None | Track refundable status; if forfeited, create a separate expense decision with review. |
| `ATM cash withdrawal` | Debit from bank | `CASH_WITHDRAWAL` | None | None | Bank cash decreases; cash wallet increases | None | Transfer to cash wallet; later cash spending needs separate evidence/manual entry. |
| `Cash deposited to bank` | Credit | `CASH_DEPOSIT` | None by default | None | Cash wallet decreases; bank cash increases | None | Match prior withdrawal/cash ledger; unknown source is review, not assumed income. |
| `Transaction failed/declined/not processed` | Attempted debit/credit | `FAILED_TRANSACTION` | None | None | No settled effect | No settled effect | Keep non-posting event or ignore; match later reversal/settlement. |
| `Reversal/reversed/chargeback` | Opposite of original | `TRANSACTION_REVERSAL` | None | Reverse/adjust original expense if linked | Reverse original asset/cash effect | Reverse original liability effect | Link original transaction; if unmatched, review. |
| `Authorization/pending/processing/hold` | Provisional debit/credit | `PENDING_SETTLEMENT` | None | None in settled reports | Optional pending hold only | Optional pending hold only | Wait for settled posting; match pending to posted/expired event. |
| `Service fee/annual fee/ATM fee` | Debit | `BANK_CHARGE` | None | Yes, explicit fee expense | Cash decreases | None | Categorize under Miscellaneous / Bank charges; separate ATM fee subtype if configured. |
| `Wallet loaded/top-up from bank` | Bank debit, wallet credit | `WALLET_LOAD` | None | None | Bank decreases, wallet asset increases | None | Link both sides; count actual wallet purchase separately. |
| `Wallet withdrawal/refund to bank` | Wallet debit, bank credit | `WALLET_WITHDRAWAL` | None | None | Wallet decreases, bank increases | None | Transfer back to owned account; identify wallet fees separately. |
| `Card reward/cashback/reward points` | Credit or liability reduction | `CREDIT_CARD_REWARD_CASHBACK` | Not genuine income by default | Contra-expense only if linked and policy says so | Cash/card value increases or card liability decreases | Card payable decreases if statement credit | Link purchase when exact; otherwise show separate rewards line and avoid duplicate benefit. |

## 3. Accounting treatment by event

### 3.1 Internal account transfers

- Record paired source and destination movements as one relationship, not two household income/expense events.
- Match only accounts the user marked as owned, including a user-configured cash or wallet account.
- Strong evidence: exact reference or provider transaction ID, amount/currency, opposite direction, compatible timestamp, and both account tokens.
- If only one side appears, keep an unmatched transfer candidate in review. A “transfer to account” string alone is not enough to identify ownership.
- Consolidated household cash flow is zero; account-level cash flow shows both sides.

### 3.2 Credit-card purchases and payments

- A posted card purchase is an expense event and increases card liability.
- A pending authorization is not a posted expense.
- A bank debit to pay the card bill decreases bank cash and card liability; it does not create expense because purchases were already recognized.
- Fees and interest charged on card are separate expenses, not card-bill settlement.
- Match issuer alerts by reference/account and protect against duplicate bank-side + card-side purchase notices.

### 3.3 Investment purchase and redemption

- Purchase: liquid asset decreases, investment asset increases; ordinary expense impact is zero.
- Redemption: investment asset decreases, cash increases. Treat returned principal as asset conversion.
- Recognize gain only with reliable acquisition cost and proceeds. If the SMS provides only “redemption proceeds”, do not label it income.
- Fees/taxes explicitly charged may be expenses; do not fold them into principal without evidence.

### 3.4 Fixed deposit creation and maturity

- Creation transfers liquid cash into an FD asset.
- Maturity transfers principal back and may credit interest. Separate principal from interest if itemized.
- A single maturity amount with no principal/interest split stays a maturity event and review candidate; no entire amount is genuine income.
- Premature closure penalty is a separate fee/interest adjustment where explicitly known.

### 3.5 Loans and EMI

- Loan proceeds increase cash and liability, not income.
- Principal repayment reduces cash and outstanding liability; it is not expense.
- Interest payment reduces cash and is expense.
- If an EMI message contains only total, store `LOAN_REPAYMENT_UNSPLIT`, exclude from ordinary expense/income totals, and request split data/user review.
- Late fee/processing fee is a separate expense event when explicit.

### 3.6 Refundable security deposits

- Payment creates a receivable/deposit asset, not expense.
- Return decreases receivable and increases cash, not income.
- If contract/deposit is forfeited, the user confirms conversion to an expense and category; record the forfeiture date and reason.
- Hotel/utility/rental deposits must not be mixed with settled bill amounts.

### 3.7 Cash withdrawals and deposits

- ATM withdrawal is a transfer from bank account to a cash-wallet ledger.
- Cash purchase is an expense only when captured by a separate reliable message or user entry.
- Cash deposit is not income if matched to the user's cash wallet or previous withdrawal. Unknown cash deposit goes to review.
- ATM fee is a separate `BANK_CHARGE` expense; do not treat the cash principal as a fee.

### 3.8 Failed transactions, reversals and pending settlement

- Failed transaction has no settled posting.
- If an attempted debit is later reversed, pair the reversal with the failed/pending debit so net settled expense remains zero.
- A reversal after a settled purchase creates a contra-posting linked to the original.
- Pending settlement is visible separately, excluded from settled income/expense/cash-flow totals, and reconciled with posted/expired status.
- Never count both authorization and posted settlement as two purchases.

### 3.9 Bank charges and ATM fees

- Explicit bank maintenance/service/ATM/annual card fee is expense-bearing `BANK_CHARGE`.
- Category defaults to Miscellaneous / Bank charges; subtype may distinguish ATM fee but must not be confused with cash withdrawal.
- Waived/refunded fee is a reversal or contra-expense linked to the original charge.

### 3.10 Wallet movements

- Wallet load and withdrawal are transfers when both sides are user-owned.
- Wallet purchase is expense at point of actual merchant spend, if the wallet SMS describes a purchase.
- Wallet cashback may be `CREDIT_CARD_REWARD_CASHBACK` or refund; distinguish promotional reward from return of purchase price.
- If wallet provider sends both load and purchase alerts, link correctly to avoid counting the top-up as expense plus the purchase.

### 3.11 Cashback and card rewards

- Exact merchant refund/cashback for a purchase is a linked contra-expense.
- Card reward credited against statement reduces card liability; it is not cash income.
- General promotional bank cashback without a source purchase is shown in a separate rewards/recovery line, not genuine income by default.
- Reward points without cash value are not a monetary transaction until redeemed/valued.
- Do not both reduce category expenses and add the same benefit to genuine income.

## 4. Duplicate prevention

1. Exact source-message re-scan is deduplicated idempotently.
2. Cross-channel duplicates require event reference, account, amount, currency, direction, and time/context compatibility.
3. Pending/posted/settled/reversal events are linked by lifecycle, not summed as independent events.
4. Card purchase and bank settlement are distinct event types; the bill payment never duplicates the original expense.
5. Wallet load and wallet purchase are distinct; only purchase affects expense.
6. Similar amount/time alone cannot merge. Preserve separate event rows and ask the user.
7. User-confirmed same/separate decision is auditable and survives rescans.

## 5. Required event invariants

- Every transaction has one primary event type or explicit `UNKNOWN_REQUIRES_REVIEW`.
- Direction is independent of event type and accounting impact.
- Genuine income and expense are computed from event-specific posting policy, not from credit/debit.
- A neutral event may have cash-flow movement and asset/liability movement while its income and expense impacts remain zero.
- Any split posting must sum exactly to its source amount in minor units.
- A duplicate cluster contributes at most one economic event to a consolidated report.
- Never infer an asset/liability account balance from one SMS without marking it partial/observed.
