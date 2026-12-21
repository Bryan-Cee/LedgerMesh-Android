# Intelligence Gap Report

## Evidence boundary

The supplied sanitized export has 29,144 messages but no records dated 2025-01-01 or later; its date fields are synthetic. It also redacts amounts and many entities. Findings below combine observed wording structures with direct source inspection. They are not claims of measured production accuracy. All SMS-derived examples in this folder are generalized paraphrases with synthetic values.

## Capability matrix

| Capability | Current state | Evidence and consequence |
|---|---|---|
| SMS ingestion and raw evidence | Implemented, with limits | Inbox paging and SMS parsing exist. `ObservationEntity.rawPayload` preserves the SMS. Profile coverage is finite and unmatched records remain possible. |
| Direction | Partial | Sender-profile regexes assign DEBIT/CREDIT; generic rules use action words and handle action-before-amount variants. Direction does not determine the financial event or reporting treatment. |
| Amount | Partial | INR/Rs./rupee-symbol patterns and `BigDecimal` minor-unit conversion exist. A proximity heuristic prefers amounts near debit/credit verbs and penalizes nearby balance/limit/due terms. Redacted amounts in the provided corpus prevent validating it. |
| Counterparty and merchant | Partial | Raw counterparty and a normalized merchant are produced by `SmsParser`; the raw counterparty is persisted in `ObservationEntity`. Normalized merchant, payment channel, and transaction description are not separate persisted transaction fields. Gateway/UPI/reference cleanup is suffix-based and limited. |
| Transaction state | Partial, narrow | The parser has a specific pending-card authorization, one “payment failed / no amount debited” case, promotional cashback, and OTP exclusions. General failed, pending, refund-initiated, and posted-reversal states are not modeled consistently. |
| Financial event type | Not implemented | The persisted aggregate has direction but no event class. The test runner marks event type unsupported. |
| Expense categories | Partial | `ExpenseCategorySuggester` has a short keyword list for nine expense groups, only runs for DEBIT, and returns a suggestion. It does not derive subcategories or resolve event type first. |
| Income categories | Not implemented | No income-category classifier is invoked by the test runner. A CREDIT is not distinguishable as salary, interest, loan, transfer, refund, or unknown receipt. |
| Reporting treatment | Not implemented | `AggregateDao.totalIncomeForPeriod` sums all non-duplicate CREDIT; `totalExpenseForPeriod` sums all non-duplicate DEBIT. Transfers, card settlements, cash movements, investment flows, and refunds can therefore distort totals. |
| Review and confidence | Partial; not calibrated for classification | Review status and a low-confidence queue exist. `parseConfidence` is a fixed `0.85`; aggregate confidence rewards source agreement/reference/time/amount agreement, not whether the SMS event or category is correct. The queue threshold does not represent a validated probability. |
| Duplicate handling | Partial and user-controlled | Reconciliation deliberately creates one aggregate per unlinked observation; detail UI suggests candidates using reference/day fingerprints and says merges are not automatic. Manual merge/mark-duplicate operations exist. Separately, a unique content hash of source + sender + raw body silently ignores identical bodies, even if they could represent distinct events. Sanitized repeated-body counts cannot measure this risk. |
| Non-financial filtering | Partial | OTP and one promotional cashback pattern are excluded, but these patterns are narrow. Other marketing, card-security, bill reminder, or service messages may mention financial terms without being transactions. |
| Recurrence | Not implemented as a verified transaction feature | Subscription, mandate, and EMI keywords occur in the export, including non-posting contexts. No recurrence should be inferred from keyword presence or synthetic dates. |
| Local/offline boundary | Present | `AndroidManifest.xml` removes INTERNET permission and sets `allowBackup="false"`. This is consistent with local-first processing; it does not itself provide user-controlled backup/restore. |

## Specific intelligence gaps found in corpus-to-rule comparison

1. **Posted versus pending versus failed versus reversed:** Corpus signals include failed/declined (268), pending/authorization (105), and refund/reversal wording (380). The parser handles only narrow cases and otherwise can fall through to ordinary debit/credit patterns. “Refund initiated” must remain pending; a posted reversal is a separate event.
2. **Direction is not event type:** The corpus includes salary, interest, card-payment, cashback, cash, and transfer language. Current totals equate direction with income/expense. A credit can be a loan, own-account transfer, card refund, or unknown P2P receipt; a debit can be a card settlement, investment, transfer, fee, or expense.
3. **Amount roles:** Available balance, credit limit, and due amounts are common enough to matter (2,009 broad text hits). Current context selection is useful but heuristic; when multiple amounts remain plausible, the safe output is “needs review,” not a confident value.
4. **Merchant, processor, and channel conflation:** UPI paths and gateway terms are present. Current normalization removes some trailing channel/reference text, but does not emit separate channel and transaction-description fields. A payment gateway or VPA must not become the normalized merchant by default.
5. **Income versus receipt:** Explicit salary/interest words are infrequent compared with broad credit language and can appear in notices or offers. No income classifier exists. Unknown receipts must remain unclassified/reviewable.
6. **Recurring and EMI meaning:** EMI/loan and subscription/mandate hits include offers, reminders, authorizations, and posted payments. A recurring series needs repeated settled events, not a single message or a synthetic timestamp.
7. **Duplicate identity:** Existing fingerprints support candidate discovery and user confirmation, but content-hash idempotency is based on sender and raw body, not the SMS provider row ID. Two different alerts with identical text may be collapsed; conversely, different wordings for one transaction can remain separate until the user resolves them.
8. **Confidence and verification:** The current numeric confidence measures source reconciliation. It is not evidence that amount, merchant, event, or category is correct. Do not market it as classification confidence.

## Evidence references

- `app/src/main/java/com/example/arthone/ingestion/sms/SmsParser.kt:92-207,220-281,374-443`
- `app/src/main/java/com/example/arthone/ingestion/sms/DefaultProfiles.kt:7-153`
- `app/src/main/java/com/example/arthone/domain/usecase/ExpenseCategorySuggester.kt:12-45`
- `app/src/main/java/com/example/arthone/domain/usecase/CanonicalProjection.kt:89-115`
- `app/src/main/java/com/example/arthone/data/db/dao/AggregateDao.kt:37-48,109-124`
- `app/src/main/java/com/example/arthone/data/db/entity/ObservationEntity.kt:25-66`
- `app/src/main/java/com/example/arthone/domain/usecase/FingerprintGenerator.kt:24-78`
- `app/src/main/java/com/example/arthone/domain/usecase/ReconciliationEngine.kt:14-50`
- `app/src/main/java/com/example/arthone/ui/detail/TransactionDetailViewModel.kt:220-265`
- `app/src/main/java/com/example/arthone/domain/usecase/TransactionOperationsUseCase.kt:46-90,164-245`
- `app/src/main/java/com/example/arthone/testbench/ClassificationTestRunner.kt:48-95`
- `app/src/main/AndroidManifest.xml:6-17`
