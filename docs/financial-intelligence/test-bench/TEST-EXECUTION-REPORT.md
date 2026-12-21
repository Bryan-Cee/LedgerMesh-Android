# Test Execution Report

## Run summary

Executed the canonical 50-message baseline through the current `SmsParser` and `ExpenseCategorySuggester` using the in-memory test runner. No production classification rules were modified to fit the dataset.

| Measure | Result |
|---|---:|
| Baseline records | 50 |
| Fully passed cases | 0 / 50 (0%) |
| Failed cases | 50 |
| Unscored cases | 0 |
| Direction extraction | 48 / 48 supported assertions (100%); 0 mismatches |
| Amount extraction | 48 / 48 supported assertions (100%); 0 mismatches |
| Normalized merchant extraction | 39 / 48 supported assertions (81%); 9 mismatches |
| Event detection | N/A; 0 / 50 supported (0% coverage) |
| Category assertions | 3 / 21 supported matches (14%); 18 mismatches, 14 unsupported (60% coverage) |
| Subcategory assertions | 0 / 21 supported matches (0%); 21 mismatches, 14 unsupported (60% coverage) |
| Expense case classification | 0 / 21 passed |
| Income case classification | N/A; all 10 unsupported |
| Special-event case classification | N/A; all 10 unsupported |
| Reporting treatment | N/A; all 50 unsupported |
| Manual-review decision | N/A; all 50 unsupported |
| Duplicate detection | N/A; all 50 unsupported |

Percentages for extraction/category field metrics are integer percentages produced by the test runner. Expected assertions marked unsupported are excluded from accuracy and included in coverage. End-to-end accuracy is zero because every baseline case has at least one asserted field that mismatches or is not produced.

## Phase 1 comparison

| Measure | Initial baseline | After Phase 1 extraction | Final raw/normalized output |
|---|---:|---:|---:|
| Direction extraction | 47 / 48 | 48 / 48 | 48 / 48 |
| Amount extraction | 47 / 48 | 48 / 48 | 48 / 48 |
| Legacy counterparty/merchant comparison | 41 / 49 | 46 / 49 | Superseded by separate fields |
| Normalized merchant comparison | Not available | Not available | 39 / 48 |
| Fully passed cases | 0 / 50 | 0 / 50 | 0 / 50 |

The 50 records and all original expectations remain intact except `EVT-010`, whose `expected_merchant` is now null because a cash deposit has no merchant. The parser keeps `rawCounterparty` separate from `normalizedMerchant`; the original SMS text remains unchanged in `ObservationEntity.rawPayload`. It selects the posted amount when a message also contains a balance, handles comma-grouped amounts, and extracts counterparties for the rent, own-account transfer, and cash-deposit formats. `EDGE-048`, `EDGE-049`, and `EDGE-050` are distinguished as pending, failed-without-debit, and non-financial messages; these dispositions do not create posted observations.

## Findings

- Direction and amount match all 48 applicable assertions. Regression tests cover comma-grouped balances before debit and credit amounts.
- `EXP-001` now exposes raw `RAVI GROCERY via UPI` and normalized `RAVI GROCERY`; `EDGE-047` exposes raw `RAVI GROCERY for UPI purchase` and normalized `RAVI GROCERY`. Gateway/reference regressions confirm that the original evidence is retained while recognized route and reference suffixes are excluded from the normalized name.
- `EVT-010` has no expected merchant assertion. The actual raw counterparty and normalized merchant are both `own bank account`, and the merchant check is `NOT_ASSERTED`; `from cash` remains source context, not part of a merchant name.
- Normalized merchant accuracy is 39 / 48 (9 mismatches). The remaining mismatches are `EXP-004`, `EXP-006`, `EXP-010`, `EXP-013`, `EXP-017`, `EXP-020`, `EDGE-041`, `EDGE-045`, and `EDGE-046`: their original expected merchant strings retain UPI/channel or purchase-description text that normalization now removes. Those expectations were not rewritten; the lower score exposes the existing contract inconsistency.
- The existing category suggester uses a limited legacy taxonomy and does not provide the requested ArthOne hierarchy/subcategories. Expense classification therefore did not pass any full expense case. Examples include grocery mapped to `Groceries` instead of `Grocery`, utilities mapped to `Bills`, and fuel mapped to `Fuel expenses` rather than the expected travel category.
- Pending, confirmed failed-with-no-debit, and qualifying non-financial messages are now returned with distinct parser dispositions and are not inserted as posted observations by the SMS import path.
- The production application does not currently emit event type, income category/subcategory, reporting treatment, review decision, or duplicate status. These 50 expected-output checks are explicitly reported unsupported. Duplicate alert detection is not implemented by the tested production path.
- The test bench does not infer a review decision, financial event, or accounting treatment from the expected fixture. It also cannot show a classifier rule ID or category-specific confidence because the production suggester does not expose them.
- The final raw-versus-normalized merchant results, mismatch IDs, and EVT-010 schema correction are documented in [PHASE-1-CLOSURE-REPORT.md](analysis/PHASE-1-CLOSURE-REPORT.md).

## Conclusion

The current production classification path is not yet capable of satisfying the 50-case acceptance criteria. Direction and amount extraction pass all supported assertions; normalized merchant extraction matches 39/48 assertions, with nine remaining mismatches where unchanged expectations include channel or transaction-description text. Expense category coverage is limited; income, event, duplicate, reporting, and review outputs are unavailable. These are diagnostic results, not a reason to tune production rules to this sample.

## Verification

The complete `:app:testDebugUnitTest` suite passed: 38 tests, 0 failures, 0 errors. The canonical runner processed all 50 baseline cases. Direction and amount remain 48 / 48. The runner reports normalized merchant output separately from raw counterparty and keeps unsupported capabilities N/A. Automated checks verify that both datasets contain 50 unique cases in the required 20/10/10/10 distribution and that CSV records match the canonical JSON records.
