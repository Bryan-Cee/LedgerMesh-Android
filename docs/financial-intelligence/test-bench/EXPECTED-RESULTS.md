# Expected Results

## Baseline contract

`SMS-TEST-DATASET-50.json` is the authoritative 50-record fixture. It contains exactly 20 `EXP-*`, 10 `INC-*`, 10 `EVT-*`, and 10 `EDGE-*` records. The CSV is a field-for-field export of the same records. Amounts are INR decimal values with paise precision; synthetic references and names are used throughout.

Each record provides the full schema:

`test_case_id`, `sms_sender`, `sms_body`, `expected_direction`, `expected_event_type`, `expected_amount`, `expected_merchant`, `expected_category`, `expected_subcategory`, `expected_income_category`, `expected_income_subcategory`, `expected_reporting_treatment`, `expected_review_required`, `expected_duplicate_status`, `test_description`.

The parser and result export distinguish the captured `raw_counterparty` from the derived `normalized_merchant`; the original SMS remains available as evidence. `expected_merchant` is compared with the normalized value. `EVT-010` has no expected merchant because an own-account cash deposit is not a merchant transaction. Results CSV exports both `actual_raw_counterparty` and `actual_normalized_merchant`.

## Pass semantics

Every non-null expected value is an assertion. Text comparisons ignore case and repeated whitespace; amounts compare at two decimal places; booleans and event/category labels compare exactly after text normalization. A null expected value is `NOT_ASSERTED`, even if the parser exposes a value. The case is a full pass only when all asserted fields match. Missing production output for an asserted field is reported as `UNSUPPORTED` and fails the case; it is not guessed from the fixture.

Metrics are separate for direction, amount extraction, merchant extraction, event detection, category, subcategory, expense-case classification, income-case classification, special-event classification, reporting treatment, review decision, and duplicate detection. Each field metric reports coverage and accuracy among supported assertions. An entirely unsupported metric is `N/A`, with 0% coverage; it is not a successful 0% or 100% classifier score.

## Key expected event/reporting rules represented

- Ordinary purchases are expense events and count as expense only after the expected category/subcategory is established.
- Salary, business receipts, interest, dividends, and rent receipts are genuine income in the corresponding income category.
- Own-account transfers, credit-card bill settlements, investments, FD movements, loan principal, loan proceeds, refundable deposits, and cash movements are special events, not ordinary income/expense.
- Refunds and reversals adjust/link to an original expense where possible; they are not ordinary income.
- Reimbursements should link to the original expense and must not inflate genuine income.
- Unidentified incoming or outgoing P2P messages require review; they are not presumed income or expense.
- Pending and failed transactions are not successful ordinary expenses.
- Duplicate alerts must not add another ledger transaction.
- Promotional and OTP messages create no financial transaction.

## Diagnostic boundaries

The current application only produces SMS extraction fields and a debit expense-category suggestion. It does not currently return the domain outputs above. The expected values intentionally remain in the fixtures so the test bench can make these gaps visible. Do not remove assertions, weaken expected values, or add a test-only classifier to improve the score.
