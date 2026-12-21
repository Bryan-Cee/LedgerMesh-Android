# Test Execution Report

## Run summary

Executed the canonical 50-message baseline through the current `SmsParser` and `ExpenseCategorySuggester` using the in-memory test runner. No production classification rules were modified to fit the dataset.

| Measure | Result |
|---|---:|
| Baseline records | 50 |
| Fully passed cases | 0 / 50 (0%) |
| Failed cases | 50 |
| Unscored cases | 0 |
| Direction extraction | 47 / 48 supported assertions (97%); 1 mismatch |
| Amount extraction | 47 / 48 supported assertions (97%); 1 mismatch |
| Merchant extraction | 41 / 49 supported assertions (83%); 8 mismatches |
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

## Findings

- The parser extracted direction and amount for 47 of 48 applicable assertions each. One pending notification (`EDGE-048`) did not match a parser pattern, so its debit direction and amount were absent.
- Merchant normalization/extraction had eight mismatches. Examples include UPI counterparty suffixes being retained (`EXP-001`, `EDGE-047`) and rent/own-account/cash counterparties not being extracted (`EXP-018`, `EVT-001`, `EVT-008`, `EVT-010`).
- The existing category suggester uses a limited legacy taxonomy and does not provide the requested ArthOne hierarchy/subcategories. Expense classification therefore did not pass any full expense case. Examples include grocery mapped to `Groceries` instead of `Grocery`, utilities mapped to `Bills`, and fuel mapped to `Fuel expenses` rather than the expected travel category.
- Some messages did not parse: `EDGE-048` (pending HDFC notification), `EDGE-049` (failed UPI notification), and `EDGE-050` (promotional/OTP sender profile not recognized).
- The production application does not currently emit event type, income category/subcategory, reporting treatment, review decision, or duplicate status. These 50 expected-output checks are explicitly reported unsupported. Duplicate alert detection is not implemented by the tested production path.
- The test bench does not infer a review decision, financial event, or accounting treatment from the expected fixture. It also cannot show a classifier rule ID or category-specific confidence because the production suggester does not expose them.

## Conclusion

The current production classification path is not yet capable of satisfying the 50-case acceptance criteria. Extraction is mostly successful for direction/amount but has concrete misses; expense category coverage is limited; income, event, duplicate, reporting, and review outputs are unavailable. These are diagnostic results, not a reason to tune production rules to this sample.

## Verification

The focused baseline runner test completed successfully and confirmed the measured results above. The full `:app:testDebugUnitTest` suite also passed: 31 tests, 0 failures, 0 errors. Automated checks verified that both checked-in datasets contain 50 unique cases in the required 20/10/10/10 distribution and that CSV records exactly match the canonical JSON records.
