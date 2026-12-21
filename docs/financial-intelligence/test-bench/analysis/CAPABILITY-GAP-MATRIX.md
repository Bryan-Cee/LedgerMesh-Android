# Classification Capability Gap Matrix

## Status meanings

- **Existing:** implemented in the inspected code path and represented by a concrete output/operation.
- **Partially supported:** some related behavior exists, but it does not satisfy the baseline's classification contract.
- **Not implemented:** no production output or behavior exists for the capability being measured.
- **Requires validation:** code exists, but baseline or tests do not establish that it is reliable for the stated scope.

## Matrix

| Capability | Status | Evidence / baseline result | Gap and consequence |
|---|---|---|---|
| Indian sender profiles | Partially supported | UPI, SBI, HDFC, ICICI, Axis, Kotak, and a content-only generic profile exist in `DefaultProfiles`. The bank-specific HDFC/ICICI/Axis/Kotak patterns share a common regex. | Coverage is sender/template dependent; sender aliases use substring matching; many real template variants remain untested. |
| Direction extraction | Partially supported | 47/48 supported baseline assertions. Direction is fixed by matched regex pattern. | Pending `EDGE-048` is not parsed; no status/negation handling or per-field confidence. A direction does not identify event or reporting treatment. |
| Amount extraction | Partially supported | 47/48 supported assertions; decimal values become integer paise through `BigDecimal`. | The one miss is a parser failure, not a demonstrated arithmetic defect. Multiple amount roles, balances, limits, and grouping validity are not validated. |
| Merchant/counterparty extraction | Partially supported | 41/49 exact assertions. Bank/UPI regexes capture spans; generic fallback does not capture counterparty. | 8 mismatches; no VPA/gateway/merchant separation, alias normalization, or robust truncation support. Exact baseline values sometimes include transaction-purpose text. |
| Expense suggestion | Partially supported | Debit-only keyword rules suggest one of legacy buckets: Groceries, Fuel expenses, Transport, Bills, Health, Education, Entertainment, Shopping, Food. Category metric matched 3/21 supported expected values; expense cases 0/21 passed with required subcategories. | Taxonomy does not align with the requested category/subcategory model. Keyword overlaps and no-purpose merchants can silently suggest an ordinary category; no confidence or reason returned. |
| Expense subcategory suggestion | Not implemented automatically | Runner returns a category name; category schema can express parent/child, but the suggester does not return a category/subcategory pair. | All 21 expected baseline subcategory assertions mismatch. Parent/child taxonomy can also disagree (Fuel expenses is under Personal in the default/test fixture). |
| Manual category correction | Existing, limited | Transaction detail permits choosing a category and writes `categoryId`; default categories include a generic Income and Transfer. | Manual override exists but does not create reusable rules, does not fill the requested subcategory model consistently, and is not an automated baseline prediction. |
| Income category/subcategory | Not implemented automatically | `ExpenseCategorySuggester` returns null for credits; runner marks expected income outputs unsupported. | All 10 income cases are N/A, not incorrect-income predictions. There is no salary/interest/refund/reimbursement/loan distinction. |
| Financial event type | Not implemented | Neither observation nor aggregate exposes the required event-type field; runner sets actual event type to unsupported. | All 50 event assertions are N/A. Purchases, refunds, transfers, card settlements, loans, investments, pending, failed, and nonfinancial messages are not separated by this classifier. |
| Reporting treatment | Not implemented as classification | No reporting-treatment output is produced; all 50 expected treatment fields are unsupported. | Existing aggregate DAO totals every nonduplicate CREDIT as income and every nonduplicate DEBIT as expense. Transfers, card payments, loans, refunds, investments, cash movements, and pending items can therefore distort totals. |
| Financial totals / analytics | Partially supported | Period income/expense DAO queries and monthly analytics exist; duplicate aggregates are excluded. | Totals use direction only, not event/reporting treatment. The test bench does not verify end-to-end report totals. |
| Review queue | Partially supported | Review queue surfaces low-confidence aggregates, derives reasons from source count, mixed direction, parse confidence, amount disagreement, missing reference, and time spread. User approve/dismiss decisions are persisted. | The baseline's `review_required` field is unsupported: no classifier predicts review from unknown P2P, pending state, ambiguous merchant, or event uncertainty. Review confidence is not calibrated by parsing evidence; SMS parse confidence is fixed at 0.85. |
| Semantic duplicate detection | Not implemented automatically | `ReconciliationEngine` creates one aggregate per unlinked observation and explicitly avoids inferring duplicates. Fingerprints are stored for candidate lookup; no semantic duplicate output is emitted in the tested path. | `EDGE-047` duplicate status is N/A. Different bank alerts for one underlying transaction are not automatically recognized. |
| Exact-message idempotency | Existing, narrow | Observation `contentHash` has a unique index and import path skips matching source/payload hashes. | Different senders or differently worded alerts have different hashes; this does not establish same-transaction identity. |
| User-controlled duplicate handling | Existing | `TransactionOperationsUseCase.markDuplicate` and restore operations change `isDuplicate`; totals exclude marked duplicate aggregates. | Candidate detection remains missing; human operation depends on user finding the pair. |
| Pending / failed / nonfinancial status | Not implemented in transaction classifier | `EDGE-048` and `EDGE-049` fail parsing; `EDGE-050` has no profile match. `ObservationEntity` has no posting-status field. | No explicit non-posting event/exclusion output; absence of an observation is not an auditable classification result. |
| Refund/reimbursement linkage | Not implemented | Directional credit parsing exists, but no original-expense link or contra-expense/recovery reporting output exists. | Refunds/reimbursements can be counted as income by direction-only analytics. |
| Baseline runner unsupported reporting | Existing, with one metric-contract defect | Unsupported event/income/report/review/duplicate fields are shown as N/A. | Null expected semantics are inconsistent: case checks penalize a non-null prediction, while field metrics omit expected-null checks. `EVT-002` illustrates the discrepancy. |
| Production rule explanation/confidence | Partially supported | Parser profile/pattern and a fixed parse confidence are available. | Category rule ID, category confidence, event explanation, and evidence chain are not produced. |

## Evidence references

- Parser and profiles: `app/src/main/java/com/example/arthone/ingestion/sms/SmsParser.kt`, `DefaultProfiles.kt`.
- Category suggestions: `app/src/main/java/com/example/arthone/domain/usecase/ExpenseCategorySuggester.kt`.
- Observation and aggregate schema: `app/src/main/java/com/example/arthone/data/db/entity/ObservationEntity.kt`, `AggregateEntity.kt`, `CategoryEntity.kt`.
- Reporting queries: `app/src/main/java/com/example/arthone/data/db/dao/AggregateDao.kt` (`totalIncomeForPeriod`, `totalExpenseForPeriod`).
- Reconciliation: `app/src/main/java/com/example/arthone/domain/usecase/ReconciliationEngine.kt`.
- Duplicate/review operations: `app/src/main/java/com/example/arthone/domain/usecase/TransactionOperationsUseCase.kt`, `app/src/main/java/com/example/arthone/ui/review/ReviewQueueViewModel.kt`.
- Baseline measurements and detailed expected-vs-actual results: `TEST-EXECUTION-REPORT.md` and `BASELINE-FAILURE-ANALYSIS.md` in this folder.
