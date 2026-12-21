# Remediation Roadmap

## Operating constraints

This roadmap is proposed, not approved implementation work. Do not modify the production classifier or baseline expectations until the user approves a phase. Keep SMS as the ingestion source; do not introduce uploads, cloud processing, or external AI. Preserve user-confirmed decisions and make ambiguous/high-impact results reviewable.

The original 50-case JSON/CSV is the immutable baseline. Corrections must report both the frozen-baseline result and separately versioned new fixtures. Unsupported metrics remain N/A until the production capability actually exists and is exercised.

## Phase 1 — Extraction reliability

**Scope:** sender/profile matching, direction evidence, amount candidate selection, counterparty parsing, pending/failed/nonfinancial recognition, field-level confidence.

**Work:**

- Replace accidental coupling between sender aliases and one regex with versioned profile fixtures and explicit alias matching.
- Separate direction, settlement status, event wording, and parsed amount; do not treat authorization as settled debit.
- Identify amount candidates by labels/context (transaction, balance, fee, credit limit, cashback) rather than accepting one untyped number.
- Preserve raw counterparty text while separating normalized merchant, VPA, gateway, and purpose evidence.
- Treat unmatched/ambiguous content explicitly as unknown or nonfinancial; do not invent transaction rows.
- Calibrate confidence from the matched template and missing/ambiguous fields instead of a fixed 0.85.

**Exit criteria:** all existing extraction assertions meet their unchanged expectations; new fixtures cover bank/UPI/card wording, rupee formats, multiple amounts and counterparty variants; failed/nonfinancial texts do not create postings; no critical false-positive regression.

**Primary risks:** overgeneralized regexes, incorrect transaction/balance selection, merchant over-normalization, and misclassifying pending authorizations as posted.

## Phase 2 — Financial event detection

**Scope:** explicit event output before expense/income suggestion.

**Work:** add an explainable event decision result with direction, event type, status, evidence, confidence, and a review/unknown outcome. Apply precedence for nonfinancial, failed, pending, reversal/refund, internal transfer, card settlement, investment, FD, loan, deposit, cash, and reward events before ordinary purchase/income handling.

**Exit criteria:** all relevant event labels in the original baseline are supported or explicitly unknown pending approval; no special event reaches ordinary income/expense suggestion merely because it has CREDIT/DEBIT direction.

**Primary risks:** overlap between refund/reversal and cashback, mixed-purpose transfers, and creating a false “special event” from one keyword.

## Phase 3 — Expense and income classification

**Scope:** requested category tree and income taxonomy.

**Work:** map expense suggestions to category plus optional subcategory; support the agreed parent/child taxonomy; classify credits separately into genuine income types only when evidence supports them. Do not auto-classify ambiguous Amazon/Flipkart/UPI/P2P descriptions; preserve user confirmation and current historical decisions.

**Exit criteria:** exact expected classifications for supported baseline rows; ambiguous transactions go to review; loan/transfer/refund/reimbursement/investment principal do not become genuine income by default.

**Primary risks:** keyword overlap, merchant-specific overreach, taxonomy migration, and historical reclassification without explicit user action.

## Phase 4 — Special financial event handling

**Scope:** accounting treatment for non-income/non-expense events.

**Work:** model transfers, card-liability settlement, investment/FD asset movement, redemption principal versus gain, loan principal versus interest, refundable deposits, cash movement, refunds/reversals, reimbursements, fees, pending settlement, and cashback. Link source observations and related transactions where evidence exists; keep the MVP treatment explicit and limited.

**Exit criteria:** each event has a reviewed treatment and no duplicate posting path; unresolved splits (such as loan principal/interest or redemption principal/gain) remain reviewable rather than guessed.

**Primary risks:** double-counting between cash and liability/asset movements, incorrect principal/gain splits, and missing original transaction links.

## Phase 5 — Review and duplicate management

**Scope:** review-required predictions, candidate duplicate detection, and user decisions.

**Work:** produce review reasons and decision state separately from parser confidence. Generate duplicate candidates from reference, amount, currency, time, account, counterparty, and source evidence, but require the user to confirm merge/mark-duplicate actions. Keep an auditable undo path.

**Exit criteria:** unknown P2P, pending, ambiguous event/category, and material amount conflicts route to review; duplicates are candidate-only until confirmed; confirmed duplicate handling cannot inflate totals.

**Primary risks:** false-positive merges, review fatigue, and automatic historical mutation. No automatic duplicate merge or historical reclassification is proposed.

## Phase 6 — Reporting validation

**Scope:** reporting treatment and totals across event types.

**Work:** derive reporting inclusion from confirmed event/treatment rather than raw direction alone. Add independent ledger invariants for income, expense, contra-expense, assets, liabilities, transfers, pending items, cashback, and duplicate exclusion. Verify dashboard, analytics, and ledger agree.

**Exit criteria:** internal transfers and asset/liability movements do not inflate ordinary income/expense; refunds/reimbursements adjust/link as specified; pending/failed/nonfinancial events do not post; exact totals reconcile across surfaces.

**Primary risks:** migration of historic totals and mismatches between aggregates and reporting projections. Any historical backfill must be explicit, auditable, and user-approved.

## Dependencies and approval gates

1. Phase 1 precedes event detection because all later decisions depend on reliable evidence.
2. Phase 2 precedes Phases 3 and 4 so ordinary categories cannot preempt special-event handling.
3. Phase 5 consumes the event/category confidence and candidate evidence produced by Phases 1–4, but manual review/duplicate actions remain user-controlled.
4. Phase 6 depends on stable event and reporting semantics from Phases 2–5.
5. After each approved phase, rerun the unchanged 50-case baseline, publish old-versus-new metrics and unsupported coverage, and add focused regression tests before proceeding.

No phase is authorized by this document; implementation should begin only after approval.
