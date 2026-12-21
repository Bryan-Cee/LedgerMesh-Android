# ArthOne Classification Rule Engine Specification

**Status:** Design only; schema examples are illustrative, not implementation code.
**Related documents:** [Expense rulebook](EXPENSE-CATEGORISATION-RULEBOOK.md), [Income rulebook](INCOME-CATEGORISATION-RULEBOOK.md), [special events](SPECIAL-FINANCIAL-EVENT-RULEBOOK.md), [cross-category matrix](CROSS-CATEGORY-DECISION-MATRIX.md), [examples](CLASSIFICATION-EXAMPLES.md), [exceptions](EXCEPTION-AND-EDGE-CASES.md).

## 1. Engine responsibilities

The engine consumes a locally redacted parsed observation plus local account, merchant, taxonomy, and rule context. It returns event candidates, optional category candidates, confidence dimensions, explanations, review gates, and provenance. It does not read external services, persist partial decisions, or mutate user-confirmed values.

Separate stages:

1. Message eligibility/privacy.
2. Field extraction and field provenance.
3. Event classification.
4. Duplicate/lifecycle linking.
5. Merchant/account resolution.
6. Category selection.
7. Confidence/safety policy.
8. Atomic persistence and decision audit.

## 2. Rule record fields

| Field | Type/meaning | Required behavior |
|---|---|---|
| `ruleId` | Stable unique ID | Never reuse an ID for changed meaning. |
| `version` | Positive integer or semantic version | Increment when predicates, outcome, or review behavior changes. |
| `status` | Active/inactive/draft/retired | Inactive rules cannot classify. |
| `priority` | Integer within documented precedence band | Higher within a band only; cannot bypass hard gates. |
| `direction` | Debit/credit/either/unknown | Direction constraint is separate from event type. |
| `eventType` | Stable event enum/code | Exactly one expected event result; event type precedes category. |
| `senderPattern` | Normalized sender/institution predicate | Optional; treat sender text as untrusted and not sole proof. |
| `merchantPattern` | Merchant ID/alias/pattern predicate | Optional; merchant identity alone cannot infer multi-purpose product. |
| `keywordPatterns` | Positive normalized phrase patterns | Must be token-aware; store normalized rule text and locale. |
| `negativePatterns` | Contradiction/exclusion patterns | Any configured hard contradiction can veto auto-classification. |
| `amountCondition` | Optional currency/min/max/exact value | Amount alone cannot establish event/category. |
| `accountConditions` | Owned account/card/wallet relationships | Sensitive identifiers are represented by local keyed tokens, not raw numbers. |
| `categoryId` | Optional expense or income leaf | Must match event type and category kind; null for neutral events. |
| `baseConfidence` | Calibrated 0-100 starting score | Must be tied to a labeled test slice and version. |
| `requiredEvidence` | Field/token requirements | Missing any mandatory field prevents auto disposition. |
| `explanationTemplate` | User-facing reason | Explain matched evidence and uncertainty in plain language. |
| `requiresReview` | Boolean/hard policy | If true, confidence cannot override the gate. |
| `effectiveFrom` / `effectiveTo` | Local rule validity window | Historical events use decision-time version unless user asks to reevaluate. |
| `origin` | Built-in / user rule | User rules have owner, scope, and confirmation metadata. |
| `userConfirmed` | Boolean or confirmation record ID | Built-ins and user rules retain distinct provenance. |
| `scope` | Current transaction, merchant context, sender, or all future eligible events | No implicit global application. |
| `ruleSetVersion` | Version of active engine/rule bundle | Persisted with each decision. |

Illustrative rule:

```yaml
ruleId: EXP.TRAVEL.FUEL.EXPLICIT
version: 1
status: active
priority: 820
direction: DEBIT
eventType: PURCHASE
senderPattern: null
merchantPattern:
  anyOf: [user-confirmed-fuel-merchant, verified-fuel-mcc]
keywordPatterns:
  anyOf: ["petrol", "diesel", "fuel", "ev charging"]
negativePatterns:
  anyOf: ["failed", "reversed", "pending", "wallet load", "card payment"]
amountCondition: null
accountConditions:
  postingState: POSTED
categoryId: EXP.TRAVEL.FUEL
baseConfidence: 96
requiredEvidence: [amount, currency, direction, postedState, fuelContext]
explanationTemplate: "Posted debit at a fuel merchant; the message identifies fuel."
requiresReview: false
effectiveFrom: "rule-bundle-v1"
effectiveTo: null
origin: BUILT_IN
userConfirmed: false
scope: eligible-posted-transactions
```

The example score is illustrative. A rule must not enable automation until its score is calibrated; its presence in this design is not evidence that the rule is production-ready.

## 3. Predicate and normalization semantics

- Normalize Unicode and case locally; preserve original redacted evidence separately.
- Normalize sender IDs and merchant aliases into token sequences; do not do loose substring matches that can match unrelated senders.
- Token-boundary matching is preferred over substring matching (`ola` must not match an unrelated word).
- Parse amounts with currency and decimal precision validation; INR uses paise. Never compare amounts across currencies without an explicit exchange-rate model (out of MVP).
- Account and card numbers are masked in user-facing explanations and stored as keyed local tokens where matching is necessary.
- Regex profiles extract evidence; domain rules classify meaning. Do not encode all business semantics in one regex.
- Amount thresholds are contextual only (for example, review high-value unknown purchase); they cannot identify purpose on their own.
- Date/time windows use device-local timezone policy with explicit source timestamp; ambiguous timezone is a confidence reduction.

## 4. Confidence dimensions and thresholds

Persist separate values:

- `extractionConfidence`
- `directionConfidence`
- `eventConfidence`
- `categoryConfidence`
- `duplicateConfidence`

The decision score is bounded by the weakest required dimension and can be lowered by missing fields, inconsistent sources, or weak match type. Do not average away contradictions.

| Score | Disposition |
|---|---|
| 95-100 | Provisional automatic result only if event-specific policy permits, all required evidence exists, model/rule slice is calibrated, and no hard review gate applies |
| 80-94 | Candidate shown with explanation; review required before final user-confirmed status |
| Below 80 | No category/event certainty; manual review |
| Any conflict | Manual review regardless of score |

Mandatory review conditions include unknown P2P credits, unknown P2P debits, merchant-only marketplace purchase, unknown transfer, loan/investment principal without account context, ambiguous card settlement, refund without original link, unitemized mixed basket, failed/pending lifecycle conflict, and any debit/credit contradiction.

## 5. Priority bands and precedence

| Priority band | Purpose |
|---:|---|
| 1000 | Security/privacy exclusion and invalid-message gates |
| 950 | Failed, pending, cancellation, reversal, refund, chargeback |
| 900 | Reimbursement and linked recovery |
| 850 | Owned-account, wallet, cash transfer and credit-card settlement |
| 820 | Loan, investment, fixed deposit, refundable deposit, asset-sale events |
| 800 | Explicit bank charges, ATM fees, card rewards |
| 700 | Explicit purchase/service or genuine-income event |
| 600 | Merchant-context category rules |
| 500 | User-created reusable rules, subject to explicit scope and never overriding a transaction-specific confirmed decision |
| 100 | Generic direction-only detection; emits unknown event/review, not an income/expense category |

Security gates are not ordinary priorities: they cannot be overridden by user merchant rules. A conflict at the same effective priority emits all candidates and `CONFLICT`.

## 6. Conflict resolution

1. Run hard vetoes before scoring.
2. Resolve event type before category.
3. If one event candidate has required evidence and all other candidates are contradicted, keep the valid candidate and record discarded alternatives.
4. If two valid event candidates disagree, set `CONFLICT`, preserve both explanations, and require review.
5. If event agrees but category differs, do not choose by merchant popularity; show category candidates and ask the user.
6. A category rule cannot reclassify a transfer/refund/card settlement as expense/income.
7. A transaction-specific user confirmation wins over built-in/reusable rules.
8. A user reusable rule wins only inside its approved predicate and scope; two conflicting user rules cause review, never silent last-write-wins.
9. Rule updates apply to new candidates by default. Retroactive reclassification is a separate, previewed, user-authorized operation producing append-only history.
10. If an event changes from expense to transfer, reverse the old reporting posting and create a new decision in one database transaction; preserve prior audit evidence.

## 7. User corrections and learning

Correction screen offers:

1. **This transaction only** (default).
2. **Create/update reusable rule**.

For reusable rules:

- Ask which signal should define scope (merchant + explicit order context, sender, account, exact phrase, or a combination).
- Preview future match behavior and existing historical candidates; do not apply history without separate approval.
- Never use a broad merchant-only rule for multi-purpose sellers without warning.
- Preserve excluded exceptions and user decisions.
- Reuse user feedback only locally; a corrected transaction is not automatically generalized.
- Store `UserCorrection` with previous/new event and category IDs, scope, confirmation timestamp, affected decision ID, and optional reason.
- Provide undo by appending a compensating decision, not deleting history.

## 8. Event-category compatibility

| Event type | Allowed classification |
|---|---|
| `PURCHASE`, `SERVICE_PAYMENT` | Expense category leaf if settled and purpose evidence exists |
| `BANK_CHARGE`, `ATM_FEE`, `LOAN_INTEREST_PAYMENT` | Expense category leaf with explicit fee/interest semantics |
| `SALARY`, `BUSINESS_INCOME`, `INTEREST_INCOME`, `DIVIDEND`, `RENTAL_INCOME` | Income category leaf if evidence/user mapping is sufficient |
| `REFUND`, `REVERSAL`, `REIMBURSEMENT` | Income-oriented display taxonomy may be used, but accounting treatment is contra-expense/recovery, not genuine income |
| `INTERNAL_TRANSFER`, `CREDIT_CARD_BILL_PAYMENT`, `INVESTMENT_PURCHASE`, `INVESTMENT_REDEMPTION`, `FIXED_DEPOSIT_*`, `LOAN_*`, `REFUNDABLE_DEPOSIT`, `CASH_WITHDRAWAL`, `CASH_DEPOSIT`, `WALLET_*`, `PENDING_SETTLEMENT`, `FAILED_TRANSACTION`, `CREDIT_CARD_REWARD_CASHBACK` | No ordinary expense/income category unless a clearly identified fee, interest, or realized-gain component is split into its own event |
| `UNKNOWN_*`, `CONFLICT` | No category; review |

## 9. Audit and privacy requirements

- Every applied decision stores rule ID/version, evidence references, confidence dimensions, explanation code/text, and classification timestamp.
- Do not store raw account/card/PAN/Aadhaar/OTP in rule predicates or logs.
- Exported diagnostics contain counts and rule identifiers only; never raw SMS.
- Reusable merchant rules may retain a redacted alias; no external merchant database lookup.
- Confirmed category and event fields must remain stable through rescans, duplicate resolution, migration, and ruleset upgrades.

## 10. Testability requirements

Each active rule needs:

- Positive fixture(s) with expected extracted fields, event, category, confidence band, and accounting effects.
- Negative fixture(s) with near-matching text that must not trigger.
- Contradiction fixture(s) that must route to review.
- Duplicate/lifecycle fixture(s) where applicable.
- User override fixture proving future rule execution cannot overwrite a confirmed decision.
- Rule version metadata and expected migration behavior.
