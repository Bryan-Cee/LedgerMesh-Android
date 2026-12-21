# Classification Test Plan

## Purpose

Measure the current production SMS parsing and expense-category suggestion behavior against a fixed, synthetic Indian banking SMS baseline. The test bench is diagnostic: it must show unsupported production outputs as unsupported, not infer answers or change the production rules to fit the fixtures.

## Baseline

The canonical baseline is `app/src/main/assets/SMS-TEST-DATASET-50.json`; the CSV version is `app/src/main/assets/SMS-TEST-DATASET-50.csv`.

| Group | Cases | Coverage |
|---|---:|---|
| Expenses | 20 | Grocery, household, food, dining, shopping, utilities, transport, health, education, rent, subscription, personal care |
| Genuine income | 10 | Salary, arrears, bonus, freelance, consulting, savings/FD interest, dividends, rent, business income |
| Special events | 10 | Owned-account transfer, card payment, mutual fund buy/sell, FD, loan repayment/disbursement, deposit, cash withdrawal/deposit |
| Exceptions and ambiguity | 10 | Refund, reversal, cashback, reimbursement, unidentified P2P, duplicate, pending, failed payment, promotional/OTP |

All examples and identifiers are synthetic. Message bodies, senders, expected labels, amounts and test IDs are fixed to make reruns comparable. The two dataset files must stay aligned; the JSON asset is the app's built-in source.

## Execution path

`ClassificationTestRunner` invokes the production `SmsParser` and `ExpenseCategorySuggester` directly. It supplies a fixed in-memory category catalog and synthetic timestamps. It does not call the Android SMS inbox, reconciliation, Room, or the user's category repository. The test run and imported dataset remain in memory; exports are written only when the user explicitly selects a destination.

The current production path does not emit a financial-event type, income category, reporting treatment, review decision, duplicate decision, category confidence, explanation, or matched category-rule ID. The runner marks those expected outputs unsupported. It must not simulate these missing production capabilities.

## Assertions and scoring

- Compare expected non-null fields exactly after normalizing case/whitespace and formatting amounts to two decimal places.
- A null expected field means “not asserted,” not “must be null.”
- A field with an expected value and no production output is unsupported, never a pass.
- A case passes only if every asserted field matches and none is unsupported.
- Field metrics report expected assertions, matches, mismatches, and unsupported fields. Accuracy uses supported assertions only; coverage is reported separately. If no assertions are supported, show `N/A`, not 0%.
- Expense, income and special-event case metrics require all relevant expected fields to match. An unsupported required field prevents a pass.
- Direction, event, category, subcategory, reporting, review, duplicate, and extraction metrics remain distinct.

## Import validation

JSON must be an array of records with all 15 schema fields. CSV must use the exact header order from the dataset. Reject malformed records, invalid amounts/booleans, duplicate IDs or identical sender/body pairs, and content matching the codec's sensitive-data guard. File imports are capped at 1 MB. Pasted input accepts one message per line, optionally `SENDER|message body`; pasted messages are unscored because no expected labels are supplied.

## Safety and isolation checks

1. Running a baseline must create no ledger observation or transaction.
2. Reset must clear only in-memory test state.
3. The test bench must never read device SMS or invoke payment operations.
4. Importing/pasting requires a synthetic-only confirmation.
5. Re-running the same dataset must produce the same predictions and metrics.

## Automated coverage

`ClassificationTestBenchTest` verifies the 50-case group counts, unique messages, one expected duplicate-alert fixture, JSON/CSV round-trip including paise precision, import rejection of duplicate/sensitive records, and execution through the actual parser and category suggester without fabricating unsupported outputs.
