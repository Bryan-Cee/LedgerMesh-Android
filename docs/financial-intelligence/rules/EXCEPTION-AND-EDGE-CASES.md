# ArthOne Classification Exceptions and Edge Cases

**Status:** Design only; no application code is specified here.
**Related documents:** [Expense rulebook](EXPENSE-CATEGORISATION-RULEBOOK.md), [Income rulebook](INCOME-CATEGORISATION-RULEBOOK.md), [special events](SPECIAL-FINANCIAL-EVENT-RULEBOOK.md), [cross-category matrix](CROSS-CATEGORY-DECISION-MATRIX.md), [rule engine](RULE-ENGINE-SPECIFICATION.md), [examples](CLASSIFICATION-EXAMPLES.md).

## 1. Non-negotiable fallback

If evidence is incomplete or conflicting, preserve the parsed financial facts, set event/category to unknown, and route to review. Never “fill in” an unknown with Expense / Miscellaneous, Income / Other, or a merchant default. A user-confirmed decision is never overwritten by rule updates.

## 2. Required exceptions

| Case | Required event/result | Expense/income policy | Required handling |
|---|---|---|---|
| Credit-card bill payment | `CREDIT_CARD_BILL_PAYMENT` | No new expense or income | Reduce bank cash and card liability; link known card/account. |
| Internal transfer | `INTERNAL_ACCOUNT_TRANSFER` | Neither | Match owned accounts; unmatched transfer candidate requires review. |
| Cash withdrawal | `CASH_WITHDRAWAL` | Neither | Move bank balance to cash wallet; later spending must be separately recorded. |
| Refund | `REFUND` | Contra-expense, not income | Link original by reference/account/amount/time; partial refund allowed. |
| Failed transaction | `FAILED_TRANSACTION` | Neither | Do not post settled effect; retain lifecycle state only if useful. |
| Reversal | `TRANSACTION_REVERSAL` | Reverse original event; not income | Link original; unmatched reversal goes to review. |
| Loan principal repayment | `LOAN_PRINCIPAL_REPAYMENT` | Not expense | Reduce liability; separate interest if SMS itemizes it. |
| Loan interest | `LOAN_INTEREST_PAYMENT` | Expense | Record only stated interest, not total EMI. |
| Investment purchase | `INVESTMENT_PURCHASE` | Not expense | Cash-to-investment asset move. |
| Refundable deposit | `REFUNDABLE_SECURITY_DEPOSIT` | Not expense unless forfeited | Track receivable; a forfeiture requires a new reviewed event. |
| Bank charge / ATM charge | `BANK_CHARGE` / `ATM_FEE` | Expense | Distinguish fee from withdrawal principal; link later fee reversal. |
| Duplicate bank/app alerts | Same transaction, multiple evidence | Count once | Prefer exact reference and compatible account/currency/amount; preserve every source. |

## 3. Edge-case catalogue

### 3.1 Generic and contradictory SMS

- **Amount + “debited” but no purpose:** Event remains `UNKNOWN_DEBIT`; no expense category.
- **One SMS contains both debit and credit verbs:** Use profile context and sentence/field provenance; if still ambiguous, `CONFLICT`.
- **Balance alert with no transaction amount:** Do not create a transaction from account balance.
- **Currency missing:** Use the bank profile's verified currency only if the profile is reliable; otherwise require review. Do not infer currency from device locale.
- **Multiple amount candidates:** Separate transaction amount from available balance, minimum due, fee, and account balance using field context; unresolved candidates go to review.
- **Amount has more than two decimal places or malformed grouping:** Reject parse or send to review; never round silently.
- **Message mentions a transaction and a fee:** Split only when both values are explicit and evidence identifies separate postings.

### 3.2 Merchant and purpose ambiguity

- **Marketplace with no item:** Amazon/Flipkart and similar merchants do not automatically become Shopping.
- **Mixed grocery and household basket:** If item amounts are absent, do not invent a split. Use a user-selected parent/one category or review.
- **Restaurant chain with delivery and dine-in:** Use order/ticket context; merchant identity alone is insufficient.
- **Food app grocery vs prepared meal:** Use order description; app name is not category.
- **Pharmacy with mixed basket:** Medical item text can support Health; cosmetics/general merchandise require review.
- **Fuel station convenience-store purchase:** If fuel was not purchased, do not assign Fuel solely from station brand.
- **Merchant alias collision:** Preserve multiple candidate merchants and ask user; never join aliases solely because normalized strings are similar.
- **One merchant sells personal and business items:** Ask whether this transaction is personal/business; a user merchant default is a candidate, not an absolute.

### 3.3 Transfers and P2P

- **Unknown recipient debit:** Could be purchase, family support, loan repayment, transfer, or gift; review.
- **Unknown P2P credit:** Always review; never assume gift, salary, business income, or repayment.
- **Known person's name:** Contact-like name is not proof of account ownership or purpose.
- **One side of own transfer is missing:** Keep an unmatched transfer candidate; do not create an opposite-side posting out of thin air.
- **Same amount/date with no account pair:** Not enough to infer internal transfer.
- **Cash or wallet top-up:** Neutral transfer to cash/wallet balance; merchant spend is counted separately.

### 3.4 Card and wallet lifecycle

- **Authorization followed by settlement:** Link pending event to posted event; count once.
- **Authorization disappears:** Mark expired/voided; no expense.
- **Card purchase alert plus bank feed alert:** Deduplicate using reference/account/amount/currency and preserve two evidence rows.
- **Card bill payment plus purchase(s):** Only purchase(s) are expenses; bill payment reduces liability.
- **Card interest/late fee:** Expense-bearing bank charge/interest, not bill payment.
- **Wallet load and purchase:** Load is transfer; purchase is expense. Do not count both as expense.
- **Wallet withdrawal:** Transfer to owned bank account; fee is separate expense.

### 3.5 Refund, reversal, reimbursement, cashback

- **Partial refund:** Link partial amount to original; accumulate linked recoveries without exceeding original purchase amount silently.
- **Refund after split purchase:** Link to relevant original line/event if available; otherwise review.
- **Refund with no original transaction in ledger:** Treat as unmatched recovery; not genuine income.
- **Chargeback under dispute:** Keep pending/disputed state; do not assume permanent refund until settled.
- **Reimbursement for several expenses:** Allocate only with explicit claim detail; otherwise one recovery group and review.
- **Employer reimburses a travel claim but payer says “salary”:** Prefer explicit claim/reference context; if conflict remains, review rather than inflate salary.
- **Cashback tied to purchase:** Either contra-expense or separate rewards line by policy; never both in the same net expense.
- **Reward points without cash value:** No monetary credit until redemption and valuation are evidenced.
- **Card reward reduces outstanding balance:** Liability reduction, not cash income.

### 3.6 Loans, investments, deposits, assets

- **EMI amount without principal/interest split:** `LOAN_REPAYMENT_UNSPLIT`; no full amount expense until split.
- **Loan disbursement described as “credit”:** Liability increase, not income.
- **Loan repayment to individual:** Review; could be gift/transfer/loan principal/interest.
- **FD maturity total only:** Treat as maturity event; principal/interest split unresolved; entire credit is not income.
- **Investment redemption without cost basis:** Record cash and investment asset movement; no guessed gain.
- **SIP debit without fund context:** Could be investment; review before classifying expense.
- **Refundable deposit later returned:** Asset recovery, not income.
- **Deposit forfeited:** User confirmation and a separate expense event are required.
- **Asset sale with unknown acquisition cost:** Track proceeds and asset reduction; do not call entire amount income.

### 3.7 Duplicates and corrections

- **Same source SMS rescanned:** Idempotent source handling; no additional posting.
- **Same reference but different amount/currency/account:** Conflict, not automatic duplicate.
- **Same amount, counterparty and time but different reference:** Keep separate until user resolves.
- **A reversal and original share reference:** Link as lifecycle, not duplicate.
- **User says two similar transactions are separate:** Persist transaction-specific exclusion from future duplicate matching.
- **User changes category:** Keep original and corrected decision in audit history.
- **New rule matches historical transactions:** Show impact preview; apply future-only unless user explicitly authorizes retroactive reclassification.
- **User confirmed a transaction before new rule:** New rule may not overwrite it.

### 3.8 Privacy and malformed evidence

- **OTP/password/reset URL:** Reject before storage; never create a financial record.
- **Transaction message includes full PAN/Aadhaar/card/account/phone/address:** Redact locally before display/log/export; retain only the minimum needed.
- **No safe redaction possible:** Do not persist raw body; preserve parse result only and route to review.
- **SMS sender spoofed or unknown:** Sender name is not authentication; require body/account/reference evidence.
- **Malformed/unrecognized language:** No keyword guess; show unreadable/unsupported-format review outcome.
- **Sensitive exception text:** Replace raw exception body with an error code and import-session ID.
- **User deletes source evidence:** Follow retention policy and preserve only allowed, user-approved audit metadata; do not retain hidden plaintext copies.

## 4. Review queue reason codes

Recommended stable reason codes:

- `UNKNOWN_DEBIT_PURPOSE`
- `UNKNOWN_CREDIT_SOURCE`
- `DIRECTION_CONFLICT`
- `EVENT_TYPE_CONFLICT`
- `CATEGORY_PURPOSE_AMBIGUOUS`
- `MULTIPURPOSE_MERCHANT`
- `UNMATCHED_TRANSFER`
- `POSSIBLE_DUPLICATE`
- `REFUND_UNLINKED`
- `REIMBURSEMENT_UNLINKED`
- `CARD_ACCOUNT_UNKNOWN`
- `LOAN_COMPONENTS_UNSPLIT`
- `INVESTMENT_BASIS_UNKNOWN`
- `FD_PRINCIPAL_INTEREST_UNSPLIT`
- `PENDING_OR_FAILED_STATE`
- `SENSITIVE_CONTENT_REDACTION`
- `UNSUPPORTED_SMS_FORMAT`
- `AMOUNT_OR_CURRENCY_AMBIGUOUS`

Each queue item presents one primary reason, additional evidence on expansion, and safe actions. “Ignore” must not silently mean “expense confirmed.”

## 5. State/accounting invariants

1. A failed or pending item has no settled expense/income posting.
2. A reversal must reference or explicitly remain unlinked to a prior event.
3. An internal transfer changes account-level balances but not consolidated income/expense.
4. A card purchase and its bill payment cannot both produce expense.
5. Cash withdrawal and wallet load do not become expense until actual spend is recorded.
6. Refunds and reimbursements do not count as genuine income.
7. Investment/loan/deposit principal does not count as ordinary expense/income.
8. Confirmed duplicate cluster contributes once to consolidated reports.
9. Split financial events preserve exact total in paise.
10. Unknown purpose remains unknown until user or reliable evidence resolves it.

## 6. Unresolved policy decisions

- When does a refund restate the original purchase month versus reduce expenses in the month received? Default recommendation: current-period cash reporting with original-linked drilldown.
- Are one-time ATM fees reported under Miscellaneous/Bank charges or a separate ATM-fees leaf? Event type stays distinct either way.
- How long should redacted SMS evidence be retained, and what is required for a user to audit a decision after deletion?
- Should cash spending be entered manually in MVP or excluded from expense reporting until a supported source exists?
- How should partial merchant refunds be allocated across a mixed purchase?
- Are overdraft fees, card annual fees, taxes, and fines all Miscellaneous or should any get dedicated leaves?
