# Final Recommendation

## Decision

**Proceed with a small, local rule-based event/state layer before expanding category coverage.** The immediate value is preventing false income/expense totals, not increasing the number of merchant keywords. Keep transaction direction, event type, posting state, reporting treatment, and category as separate decisions.

### Implement first after approval

1. Gate posting on explicit financial state: posted versus pending, failed, refund-pending/reversed, non-financial, or unknown.
2. Assign a conservative event type and reporting treatment before using a debit/credit in financial totals. Unknown credits/debits stay out of ordinary income/expense classification until verified.
3. Add the regression cases in `RULE-TEST-CASES.md` without modifying the Phase 1 50-case expectations. Preserve user-confirmed categories, duplicate decisions, and raw SMS evidence.

### Wait

- Do not claim amount extraction or recurring-payment performance from this export: most amount values are redacted, and all timestamps are synthetic and pre-2025.
- Defer recurring schedules, subcategory expansion, and merchant alias learning until there is locally validated evidence and a user-confirmation path.
- Validate the rule set against a future locally available, privacy-reviewed corpus with useful numeric amounts and trustworthy dates. Do not transmit it to external services.

### Reject

- Inferring income from any credit or expense from any debit.
- Treating gateway/VPA as merchant without evidence.
- Counting failed, pending, or refund-initiated messages as posted transactions.
- Auto-merging transactions on amount/date/merchant alone or silently removing distinct SMS rows by text equality.
- Arbitrary confidence scores, cloud AI, external APIs, and remote SMS logging.

## Confidence and limitations

The structural patterns are directly observed in the supplied export; the proposed meanings are financial-domain hypotheses, not measured classifier outcomes. Evidence confidence is **medium** for UPI, bank debit/credit, balance, card, refund, failure, and pending wording; **low/unvalidated** for event correctness, numeric amount extraction, merchant identity, recurrence, and duplicates because redaction, synthetic dates, and absent labels prevent ground-truth comparison. No percentages are reported as classification accuracy.

The corpus contains 29,144 records, but none is dated 2025-01-01 or later; the XML marks its date strings synthetic. The export also contains placeholder redactions and some free-text that is not fully redacted. No raw message text or personal identifiers were included in these reports; examples are generalized and synthetic. Treat the results as discovery, not a complete or current banking-SMS specification.

## Local-first and data-protection notes

The existing manifest blocks INTERNET permission and Android Auto Backup. Continue processing SMS locally and preserve raw evidence only within the user-controlled local store. The backup/restore objective remains separate: an encrypted, user-initiated local backup should be scoped, threat-modeled, and tested before enabling any broader backup mechanism.

## Source references

- Parser and profiles: `app/src/main/java/com/example/arthone/ingestion/sms/SmsParser.kt`; `app/src/main/java/com/example/arthone/ingestion/sms/DefaultProfiles.kt`.
- Category suggestions and event/report totals: `app/src/main/java/com/example/arthone/domain/usecase/ExpenseCategorySuggester.kt`; `app/src/main/java/com/example/arthone/data/db/dao/AggregateDao.kt`.
- Reconciliation, duplicate candidates, and user actions: `app/src/main/java/com/example/arthone/domain/usecase/ReconciliationEngine.kt`; `app/src/main/java/com/example/arthone/ui/detail/TransactionDetailViewModel.kt`; `app/src/main/java/com/example/arthone/domain/usecase/TransactionOperationsUseCase.kt`.
- Test coverage boundary: `app/src/main/java/com/example/arthone/testbench/ClassificationTestRunner.kt`; `docs/financial-intelligence/test-bench/TEST-EXECUTION-REPORT.md`.
- Offline setting: `app/src/main/AndroidManifest.xml`.
