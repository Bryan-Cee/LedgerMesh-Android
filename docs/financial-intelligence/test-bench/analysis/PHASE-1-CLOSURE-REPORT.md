# Phase 1 Closure Report — SMS Extraction Reliability

**Status:** Approved Phase 1 extraction correction implemented and verified. Phase 2 has not started.

## Summary

The approved Phase 1 work improved direction extraction from 47/48 to 48/48 supported assertions and amount extraction from 47/48 to 48/48. The parser now preserves a `rawCounterparty` and separately derives a `normalizedMerchant`. It corrects `EXP-001` and `EDGE-047`; original SMS evidence remains unchanged. `EVT-010` no longer asserts a merchant because it is a cash deposit, not a merchant transaction.

All original expected values are preserved except `EVT-010.expected_merchant`, changed to null as explicitly approved. The normalized merchant comparison now scores 39/48 (9 mismatches); this is not directly comparable to the prior raw-counterparty-as-merchant score because the former fixture values inconsistently include channel and transaction-description text.

## Reviewed merchant cases

| Test ID | Expected merchant | Raw counterparty | Normalized merchant | Finding |
|---|---|---|---|---|
| `EXP-001` | `RAVI GROCERY` | `RAVI GROCERY via UPI` | `RAVI GROCERY` | The payee is explicit; UPI is payment-rail text. Normalization removes the rail suffix; no manual review is needed. |
| `EDGE-047` | `RAVI GROCERY` | `RAVI GROCERY for UPI purchase` | `RAVI GROCERY` | The payee is explicit; `for UPI purchase` is a payment descriptor. Normalization removes the descriptor; no manual review is needed. |
| `EVT-010` | null (not applicable) | `own bank account` | `own bank account` | The SMS identifies an own-account destination and cash source, not a merchant. `expected_merchant` is null and the field is `NOT_ASSERTED`; no manual review is needed. |

The source records are in `app/src/main/assets/SMS-TEST-DATASET-50.json`; the parser patterns are in `app/src/main/java/com/example/arthone/ingestion/sms/DefaultProfiles.kt`.

## Implemented correction

`SmsExtractedFields` now exposes `rawCounterparty` and `normalizedMerchant`. The `ObservationEntity.counterparty` continues to store the raw extracted counterparty, and `rawPayload` continues to store the full original SMS. The normalized merchant removes recognized UPI/gateway suffixes, UPI-purchase descriptors, and reference suffixes without mutating that evidence. Results and CSV exports expose `actual_raw_counterparty` and `actual_normalized_merchant` separately.

Regression tests cover both corrected baseline SMS messages, a UPI reference, a Razorpay gateway suffix, and preservation of the original SMS evidence. The test runner compares `expected_merchant` with the normalized merchant. Explicitly null expected fields are `NOT_ASSERTED`, rather than requiring the actual field to be null.

The normalized merchant score is 39/48. Remaining mismatches are `EXP-004`, `EXP-006`, `EXP-010`, `EXP-013`, `EXP-017`, `EXP-020`, `EDGE-041`, `EDGE-045`, and `EDGE-046`: their original expected merchant strings include UPI/channel or purchase-description text removed from the normalized value. These expectations were not changed. This makes the fixture-contract discrepancy visible rather than encoding case-specific exceptions.

## Phase 1 closure

- **Accepted extraction results:** direction 48/48 and amount 48/48 supported assertions.
- **Merchant fields:** `EXP-001` and `EDGE-047` now normalize to the expected merchant while retaining raw counterparties; `EVT-010` has no merchant assertion. Normalized merchant accuracy is 39/48 because of the remaining unchanged fixture expectations listed above.
- **Full classification:** 0/50 cases pass. Event, income, reporting, manual-review, and duplicate assertions remain unsupported; they are not inferred or scored as parser failures.
- **Scope:** no Phase 2 event-classification work was started and no unrelated classification logic was changed.
- **Verification:** all 38 unit tests passed; the regression runner processed all 50 cases. Direction and amount were 48/48; normalized merchant was 39/48.
