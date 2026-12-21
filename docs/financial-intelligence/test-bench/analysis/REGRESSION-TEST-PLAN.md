# Regression Test Plan

## Baseline preservation

- Treat `app/src/main/assets/SMS-TEST-DATASET-50.json` and its matching CSV as immutable expectations.
- Do not rewrite an expected category, amount, direction, event, review flag, or reporting treatment to improve a score.
- Keep any new/clarified cases in a separate versioned fixture set; record provenance as synthetic.
- After an approved change, run the exact original 50 records through the same production pipeline. Report old and new results side by side.
- Report supported accuracy and coverage separately. An unsupported metric remains N/A; do not substitute a heuristic or expected fixture value as the actual prediction.

## Case-specific regressions

| Regression area | Existing baseline failures to retain | Additional focused checks | Acceptance rule |
|---|---|---|---|
| Direction / status | EDGE-048 pending card authorization | UPI/card/bank debit and credit synonyms; negation (“not debited”), future (“will debit”), pending authorization, completed settlement, reversal | Correct direction and status are separate; pending/failure cannot become posted debit. |
| Amount | EDGE-048 parse miss | INR/Rs/Rs./₹, paise, Indian comma grouping, zero/negative/overprecision, multiple currency values, balance before/after, credit limit, fee, cashback, refund amount | Exact integer paise for transaction amount; never select balance/limit by position alone. Ambiguous values are surfaced. |
| Counterparty | EXP-001, EXP-018, EVT-001, EVT-008, EVT-010, EDGE-047, EDGE-048, EDGE-049 | VPA, bank alias, gateway + actual merchant, purpose words, multiple names, masked account, truncation, trailing UPI/reference markers, generic sender | Keep raw text and normalized entity separate; unknown remains unknown; sender is not merchant. |
| Expense category | EXP-001..EXP-020 and EDGE-047 | Same merchant/different purpose; Blinkit grocery/household; Swiggy food/grocery; Amazon order vs generic Amazon; petrol vs household gas; card settlement contains “bill payment” | Event-first handling; category and subcategory must be valid in the approved taxonomy; uncertain purpose requires review. |
| Income category | INC-001..INC-010; EVT-007; EDGE-041, EDGE-042, EDGE-044 | Recurring salary, arrears/bonus, interest vs FD principal, dividend vs redemption, rent, loan, own-account transfer, refund, reimbursement, unidentified P2P | Genuine income only when evidence establishes it; loan/transfer/refund/reimbursement principal cannot inflate income. |
| Special events | EVT-001..EVT-010; EDGE-041..EDGE-044, EDGE-048..EDGE-050 | Credit-card bill vs card purchase; investment buy/redemption; loan principal/interest; refundable deposit; cash transfer; failed vs reversal; pending vs settled; cashback vs refund | Event, status, reporting treatment and links are explicit; no ordinary expense/income posting for excluded events. |
| Review and duplicates | EXP-007, EVT-004, EDGE-043..EDGE-048 | Unknown P2P credit/debit; conflicting evidence; repeated alert same transaction from different senders; same sender/body replay; legitimate repeated same-amount purchases | Review reasons are surfaced; candidate duplicate requires user decision; no automatic historical mutation or duplicate merge. |
| Reporting | All 50 cases | Transfer, card bill, loan, refund, reimbursement, investment, cash, pending, failed, duplicate, reward | Sum of reported income/expense is event-aware; internal transfers and balance-sheet movements are neutral; totals reconcile across dashboard and ledger. |

## Test-harness contract checks

Before using accuracy changes as evidence, add tests that settle and enforce null semantics:

1. Decide whether an expected null means “must emit no value” or “not asserted.”
2. Apply that choice consistently to case pass/fail, field metrics, and coverage.
3. Add a regression for `EVT-002`: it currently gets actual category `Bills` despite expected category null; the case check fails while category accuracy filters the field out.
4. Keep unsupported (`N/A`) distinct from a supported null and from a mismatch.
5. Assert that special-event outputs are scored separately from expense/income fields.

Do not silently rebaseline historical scores if the test-harness semantics change. Publish the metric-contract version and calculate old/new results using the same fixed expected data.

## Release gates after approval

- Unit tests for each identified extraction/classification defect pass.
- The complete original 50-case run executes through production code and reports each actual field.
- Old-versus-new metric table includes direction, amount, merchant, event, expense category, subcategory, income, reporting, review, and duplicate accuracy/coverage.
- Every remaining unsupported capability is explicitly N/A and excluded from accuracy, not counted as a pass.
- No production ledger write occurs during test execution; no device SMS is read.
- No change mutates already user-confirmed classifications or silently reclassifies historical transactions.
- Full Android unit test suite passes; report any untested integration/device behavior separately.
