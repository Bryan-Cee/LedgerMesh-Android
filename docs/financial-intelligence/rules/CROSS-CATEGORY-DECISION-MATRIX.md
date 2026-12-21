# ArthOne Cross-Category Decision Matrix

**Status:** Design only; no application code is specified here.
**Purpose:** Define one precedence order for expense, income, and special-event rulebooks so a single SMS cannot inflate a category total or receive contradictory classifications.

## 1. Output contract

Every transaction decision returns:

- `direction`: `DEBIT`, `CREDIT`, or `UNKNOWN`.
- `eventType`: exactly one event type or `UNKNOWN_REQUIRES_REVIEW`.
- `accountingTreatment`: one of genuine income, expense, contra-expense, transfer, asset movement, liability movement, pending, or no posting.
- Optional `incomeCategoryId`, `expenseCategoryId`, and subcategory ID. Income and expense category are mutually exclusive.
- `classificationStatus`: provisional automatic, review required, user confirmed, ignored, or failed.
- Confidence dimensions, rule IDs/versions, explanation, evidence references, and any linked transaction ID.

Unknown is a valid result. No fallback rule may convert unknown to Miscellaneous expense or Other Income.

## 2. Ordered decision tree

The first matching hard gate wins. Rules later in the tree cannot overwrite a higher-priority event classification. Contradictions set `CONFLICT` and route to review.

```text
START: local SMS envelope
  |
  +-- 1. Authentication / OTP / credential / nonfinancial?
  |       Yes -> REJECT_NON_FINANCIAL; discard body; no transaction row.
  |       No
  |
  +-- 2. Valid financial amount/currency/time evidence?
  |       No -> INVALID_OR_REVIEW; no income/expense posting.
  |       Yes
  |
  +-- 3. Is message explicitly failed, declined, cancelled, pending, or authorization hold?
  |       Failed -> FAILED_TRANSACTION; no settled accounting effect.
  |       Pending -> PENDING_SETTLEMENT; keep outside settled reports.
  |       Otherwise
  |
  +-- 4. Is it an explicit reversal, refund, chargeback, or reimbursement?
  |       Yes -> resolve/link original first; contra-expense/recovery, not income.
  |       No
  |
  +-- 5. Does it match an owned-account, wallet, or cash transfer?
  |       Yes + verified paired endpoints -> INTERNAL_TRANSFER/WALLET_MOVEMENT.
  |       Possible/unpaired -> transfer candidate + review.
  |       No
  |
  +-- 6. Is it a card bill settlement, card purchase, loan, FD, investment,
  |      refundable deposit, cash withdrawal/deposit, bank fee, or reward?
  |       Yes -> explicit special EVENT; apply event-specific posting treatment.
  |       No
  |
  +-- 7. Direction-specific event candidates
  |       DEBIT -> purchase/service/charge/unknown debit
  |       CREDIT -> salary/business/interest/dividend/rent/gift/asset sale/
  |                 unknown credit
  |
  +-- 8. Resolve merchant/account aliases and transaction purpose.
  |       Merchant identity alone for multipurpose seller -> review.
  |
  +-- 9. Assign a category only after event type is eligible for that category.
  |
  +-- 10. Apply confidence and hard safety gates.
          >=95 + all gates + calibrated rule -> provisional automatic.
          80-94 -> suggestion and review.
          <80 or conflict/high-risk class -> manual review.
          User-confirmed value is immutable to system reevaluation.
```

## 3. Precedence table

| Priority | Candidate event | Evidence required | Must prevent |
|---:|---|---|---|
| 0 | Nonfinancial/authentication | OTP/password/login/reset-link patterns; no transaction semantics | Persisting OTP/auth text or making a transaction from its numbers |
| 1 | Failed/cancelled/pending | Explicit failed/declined/processing/authorization terms and lifecycle | Counting holds and failed attempts as settled transactions |
| 2 | Reversal/refund/chargeback | Refund/reversal terms plus reference/account/amount or explicit user link | Treating refund as salary/other income or as duplicate purchase |
| 3 | Reimbursement | Expense-claim context and preferably original expense | Counting recovery as genuine income |
| 4 | Internal transfer/wallet/cash movement | User-owned accounts, matched opposite side, reference/amount/currency/time | Treating own money movement as expense/income |
| 5 | Card bill settlement/card event | Known card account and explicit purchase/payment event | Counting payment of card bill as second expense |
| 6 | Investment/FD/loan/deposit | Explicit type and relevant asset/liability account or user confirmation | Treating principal as ordinary expense/income |
| 7 | Bank charge/reward/cash movement | Explicit charge/reward/withdrawal/deposit type | Confusing fee with principal or cashback with income |
| 8 | Explicit purchase or genuine-income event | Explicit event + source evidence | Category assignment from direction only |
| 9 | Merchant/category rules | Purpose evidence; user rule scope and precedence | Merchant-only classification for mixed sellers |
| 10 | Generic direction fallback | Debit/credit only | Must remain unknown and be reviewed, never auto-categorized |

## 4. Cross-category decision examples

| SMS / Transaction Description | Direction | Event Type | Classification | Report treatment | Review outcome |
|---|---|---|---|---|---|
| `UPI Rs. 1,250 paid to RAVI@UPI Ref 8012` | Debit | `UNKNOWN_DEBIT` | No category | No expense until confirmed | Required; transfer/expense/loan unknown |
| `Rs. 750 spent at HPCL FUEL STATION` | Debit | `PURCHASE` | Travel & Transport / Fuel | Expense | Auto only if posted and evidence/calibration passes |
| `Rs. 25,000 transferred to own account XX8899` | Debit | Transfer candidate | None | Account movement only | Review unless target is confirmed owned and paired |
| `Rs. 20,000 credited as loan disbursement` | Credit | `LOAN_RECEIVED` | Loan Received for navigation | Cash flow + liability; no genuine income | Link/confirm loan account |
| `Rs. 3,200 credited as refund for Ref 5501` | Credit | `REFUND` | Refunds & Reversals | Contra-expense; no income | Auto-link only on strong match |
| `Rs. 48,000 card bill paid from bank` | Debit | `CREDIT_CARD_BILL_PAYMENT` | None | Cash outflow + liability down | No expense; verify card account |
| `Rs. 9,000 mutual fund redemption proceeds` | Credit | `INVESTMENT_REDEMPTION` | Investment Income only for verified gain | Cash inflow + asset down | Principal/gain split required |
| `Rs. 500 ATM withdrawal` | Debit | `CASH_WITHDRAWAL` | None | Bank-to-cash transfer | Not expense |
| `Rs. 1,000 employer travel claim credited` | Credit | `REIMBURSEMENT` | Reimbursements | Recovery, not income | Link to original expense if available |
| `Rs. 999 failed transaction; amount reversed` | Debit then credit | `FAILED_TRANSACTION` + `REVERSAL` | None | Net zero settled impact | Link lifecycle and exclude both from expense/income |
| `Rs. 500 credited by friend` | Credit | `UNKNOWN_CREDIT` | None | Cash flow only provisionally | Always manual review |
| `Rs. 80 credited as card reward cashback` | Credit/liability credit | `CREDIT_CARD_REWARD_CASHBACK` | None or linked contra-expense | Reward line, not genuine income | Link to purchase if exact |

## 5. Precedence and conflict handling

- Exact linked refund/reversal classification outranks generic credit rules.
- Owned-account transfer classification outranks a recipient/merchant category rule.
- Card-bill settlement outranks a generic debit-expense rule.
- Investment redemption and loan proceeds outrank generic credit-income rules.
- A purchase rule cannot run on a pending authorization or failed transaction.
- A generic bank transfer cannot be classified as salary/business income without independent evidence.
- If debit and credit signals conflict, do not choose by rule priority; produce conflict review.
- If two rules at the same effective priority produce different event types, do not pick the highest confidence silently. Mark conflict, preserve candidates and explanations, and route to review.
- A user-confirmed transaction decision outranks every system rule for that transaction. A reusable user rule applies only within its explicit scope and cannot contradict a transaction-specific confirmation.
- New rule versions affect future decisions by default. Historical re-evaluation is a user-approved previewed action; it creates new history and never erases old decisions.

## 6. Reporting control table

| Event family | Genuine income | Expense | Cash flow | Assets | Liabilities |
|---|---:|---:|---|---|---|
| Purchase/service | No | Yes if posted and expense-bearing | Outflow | Usually no | Card payable may increase |
| Salary/business/interest/dividend/rent | Yes if confirmed | No | Inflow | Cash increases | Usually no |
| Refund/reimbursement/reversal | No | Contra-expense/reverses original | Inflow or reversal | Cash/receivable changes | May reverse card payable |
| Internal transfer/wallet/cash movement | No | No | Account-level in/out; consolidated zero | Reallocate liquid assets | None |
| Loan received | No | No | Inflow | Cash increases | Loan liability increases |
| Loan principal repayment | No | No | Outflow | Cash decreases | Loan liability decreases |
| Loan interest/bank charge | No | Yes | Outflow | Cash decreases | None |
| Investment purchase/redemption | Gain only if evidenced | Principal is not expense | Outflow/inflow | Investment asset changes | None |
| Fixed deposit | Interest only | Penalty/fee only if explicit | Cash moves | FD asset changes | None |
| Refundable deposit | No | No until forfeited | Outflow/inflow | Deposit receivable changes | None |
| Failed/pending | No | No settled impact | Pending only | No posted effect | No posted effect |
| Cashback/reward | Not genuine income by default | Contra-expense only if linked by policy | Inflow/liability reduction | Cash/reward balance may increase | Card liability may reduce |
