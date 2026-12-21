# Implementation Priority

No code changes are authorized by this discovery report. This order minimizes risk to personal financial totals and reuses the current local rule-based implementation.

## Critical

1. **Add a posting-state gate before ledger insertion.** Keep explicit posted, pending, failed, refund-pending, reversed, non-financial, and unknown outcomes distinct. Pending authorizations and failed/no-debit notices must not enter totals. Avoid broad keyword-only state detection; service notifications also use “pending.”
2. **Separate event type from debit/credit and reporting treatment.** Start with the events that prevent the largest accounting errors: ordinary purchase/income, own/third-party transfer, credit-card settlement, refund/reversal, loan, investment, cash movement, fee, cashback/reimbursement, and unknown. Keep unknown neutral/reviewable. This is necessary because current aggregate totals sum all non-duplicate credits as income and debits as expense.
3. **Add regression tests before tuning rules.** Test the generated cases in `RULE-TEST-CASES.md`, especially failed/pending/refund-pending, unknown credits, card purchase versus settlement, own transfers, and no-auto-merge. Preserve existing Phase 1 fixtures and expected outputs.

## Useful next

4. **Make amount roles explicit and ambiguity-aware.** Retain existing contextual selection, but validate amounts against tests containing transaction amount plus balance/limit/due. If competing candidates cannot be distinguished, route to review. The supplied corpus cannot validate exact numeric extraction because values are redacted.
5. **Keep entity fields distinct end-to-end.** Retain raw counterparty evidence and expose normalized merchant, payment channel, and transaction description separately. Extend the existing Phase 1 normalization instead of replacing it. Do not turn gateway or VPA into a merchant by default.
6. **Use reason-coded review evidence.** Prefer deterministic reasons (unknown event, conflicting state, ambiguous amount, uncertain counterparty, candidate duplicate) over treating the current fixed parser score or reconciliation score as calibrated classification confidence.
7. **Tighten import idempotency and duplicate candidates.** Use the device SMS row ID to recognize the same local SMS on re-scan. Continue surfacing cross-alert matches as candidates for user action; retain the current manual merge/duplicate controls. Do not silently drop distinct rows because sender/body text matches.

## Optional / wait for suitable evidence

8. **Recurring subscriptions and EMIs:** wait for non-synthetic timestamps and repeated settled records. A single mandate, offer, reminder, or pending authorization is insufficient.
9. **Fine-grained subcategories and income-source heuristics:** wait until event/state distinctions are stable and actual categories can be confirmed by the user. The supplied corpus is not labeled ground truth.
10. **Merchant alias learning:** add only from user-confirmed corrections and preserve the original evidence; do not infer a merchant from gateway text or automatically promote a single unverified name.

## Do not implement

- “Every credit is income” or “every debit is expense.”
- Auto-merging by amount, date, and merchant alone.
- Counting pending authorizations or refund initiation as posted events.
- Treating a card settlement, own-account transfer, loan proceeds, investment redemption, cash deposit, or cashback as ordinary income without explicit event evidence.
- Guessing a subcategory or merchant from a payment processor/VPA.
- Numeric confidence thresholds or percentages without labeled calibration data.
- Cloud AI, external APIs, or remote logging of SMS.

## Operational constraints

Keep all parsing and report processing local/offline. `AndroidManifest.xml` currently removes INTERNET permission and disables Android Auto Backup. The latter protects against unintentional cloud backup but does not deliver dependable user-controlled backup/restore; design and validate a separate encrypted local export/restore flow rather than changing it as part of this discovery.
