# ArthOne Financial Transaction Classification & Intelligence

**Status:** Design proposal for review; no application implementation is included.

**Repository baseline:** `souminpatel/arthone`, branch `souminpatel-ledgermesh-source-audit`, commit `14704455871cdb260eec76e6e12bf106f7511461`.
**Product constraint:** Local-first Android application. SMS is the only transaction ingestion source in the MVP. No statement upload, cloud processing, or external AI API.

## Contents

1. Product requirements document
2. Existing project and architecture assessment
3. Functional requirements
4. Financial classification taxonomy
5. SMS mapping rules and examples
6. Transaction lifecycle and states
7. Recommended system architecture
8. Database model and relationships
9. Classification engine and confidence
10. Duplicate detection and reconciliation
11. UX specifications and wireframes
12. Privacy and security
13. Test scenarios and acceptance criteria
14. Phased implementation roadmap
15. MVP boundary, approvals, and unresolved risks

---

## 1. Product Requirements Document

### 1.1 Product vision

ArthOne turns locally received bank, UPI, card, and wallet SMS notifications into a trustworthy personal financial ledger. It distinguishes the *movement of money* from the *economic meaning* of that movement: an account debit can be an expense, a transfer, an investment purchase, a loan principal payment, or a refundable deposit; a credit can be salary, a refund, a loan, an asset sale, or a transfer.

### 1.2 Users and primary jobs

- **Individual account holder:** Understand real spending, income, cash flow, assets, and liabilities without uploading financial data.
- **Reviewer (the account holder):** Resolve uncertain transaction type, category, duplicate, or merchant identity with a short, explainable action.
- **Power user:** Maintain categories, account ownership, merchant aliases, and reusable rules while retaining an audit trail.

### 1.3 Product goals

1. Ingest eligible SMS locally and identify transaction evidence without storing authentication messages.
2. Extract amount, currency, direction, timestamp, reference, account hint, and counterparty with provenance.
3. Assign a financial event type independently from debit/credit direction.
4. Distinguish expense/income categories from balance-sheet movements.
5. Automatically classify only when evidence meets calibrated confidence and safety gates.
6. Send ambiguous, conflicting, or high-impact classifications to a review queue.
7. Preserve user decisions, explain system decisions, and make corrections auditable.
8. Keep reports reproducible from the underlying transaction and event records.

### 1.4 Non-goals for the MVP

- Importing bank statements, CSVs, PDFs, email, or contacts.
- External AI, cloud services, remote analytics, or cross-device synchronization.
- Autonomous movement of funds, bill payment, or banking actions.
- Full double-entry accounting, tax advice, investment performance/tax-lot accounting, or credit scoring.
- Inferring a person's identity from a phone number or exposing full account/card identifiers.
- Treating every debit as an expense or every credit as income.

### 1.5 Success measures

- Classification precision is measured separately for event type and category, using reviewed test fixtures.
- Zero known false automatic classifications in the high-risk acceptance suite (transfers, refunds, card bill settlements, loans, investments, and conflicting evidence).
- All manually confirmed classifications survive rescans, reconciliation, and app upgrades.
- The sum of report totals can be traced to included transaction IDs and event postings.
- Review actions require no more than a few taps and show a plain-language explanation.
- No raw SMS body, account identifier, or classification payload leaves the device.

---

## 2. Existing Project and Architecture Assessment

### 2.1 Project inventory

The repository contains one Android app module, `app`, built with Kotlin, Jetpack Compose, Room, Hilt, WorkManager, and SQLCipher. The only repository-level product documentation found is `README.md`; there is no existing PRD, classification taxonomy, architecture specification, or financial accounting policy.

Relevant current source areas:

| Area | Current files |
|---|---|
| Android entry and navigation | `app/src/main/java/com/example/arthone/MainActivity.kt`; `app/src/main/java/com/example/arthone/ui/navigation/ArthOneNavigation.kt`; `app/src/main/java/com/example/arthone/ui/navigation/ArthOneNavHost.kt` |
| SMS ingestion and parsing | `app/src/main/java/com/example/arthone/ingestion/sms/SmsReader.kt`; `SmsParser.kt`; `SmsImportUseCase.kt`; `DefaultProfiles.kt`; `SenderProfile.kt`; `SmsMonitorManager.kt`; `SmsMonitorWorker.kt` |
| Domain/reconciliation | `app/src/main/java/com/example/arthone/domain/usecase/ReconciliationEngine.kt`; `CanonicalProjection.kt`; `FingerprintGenerator.kt`; `TransactionOperationsUseCase.kt`; `ExpenseCategorySuggester.kt` |
| Persistence | `app/src/main/java/com/example/arthone/data/db/ArthOneDatabase.kt`; `data/db/entity/`; `data/db/dao/`; `data/repository/`; `di/DatabaseModule.kt` |
| UI | `app/src/main/java/com/example/arthone/ui/dashboard/`; `ledger/`; `detail/`; `review/`; `analytics/`; `import_center/`; `settings/` |
| Build and Android permissions | `app/build.gradle.kts`; `app/src/main/AndroidManifest.xml`; `gradle/libs.versions.toml` |
| Tests | `app/src/test/java/com/example/arthone/`; `app/src/androidTest/java/com/example/arthone/` |

### 2.2 Existing capabilities confirmed in source

- **Local SMS reading:** `SmsReader.kt` queries `Telephony.Sms.Inbox` in keyset-paginated batches. `SmsImportUseCase.kt` scans and parses batches, records import-session counts, inserts observations, and invokes reconciliation.
- **SMS parsing:** `DefaultProfiles.kt` contains Indian sender profiles for UPI, SBI, HDFC, ICICI, Axis, Kotak, and a generic INR fallback. `SmsParser.kt` extracts amount, direction, optional reference/counterparty, and stores the raw body in `ObservationEntity`.
- **Amount representation:** parsed INR values are stored as integer minor units (paise); parsing uses `BigDecimal`.
- **Idempotency for an identical message:** `FingerprintGenerator.generateContentHash()` hashes source type, sender, and raw body; `ObservationEntity` has a unique index on `contentHash`.
- **User-controlled transaction reconciliation:** `ReconciliationEngine.kt` creates one aggregate per unlinked observation. It does not automatically merge financial transactions; the user can merge/split/mark duplicates through `TransactionOperationsUseCase.kt`.
- **Review status:** `AggregateEntity.reviewStatus` and `ReviewQueueViewModel.kt` support pending, approved, and dismissed review decisions. The review queue currently focuses on low reconciliation confidence.
- **Manual categories and suggestions:** `CategoryEntity.kt` supports a parent category ID in schema version 4. `TransactionDetailViewModel.kt` initializes default categories and `ExpenseCategorySuggester.kt` offers a local keyword-based suggestion that the user confirms.
- **Local encrypted storage:** `DatabaseModule.kt` opens a SQLCipher-backed Room database. A random database passphrase is wrapped using an Android Keystore AES-GCM key.
- **Offline manifest:** `AndroidManifest.xml` requests `READ_SMS` and removes the `INTERNET` permission from the merged manifest. It also sets `allowBackup="false"`.
- **Local export and deletion:** `SettingsViewModel.kt` supports a user-initiated CSV ledger export and a reset-all-data action. Exported CSV is plaintext at the destination selected by the user.
- **Background scanning:** `SmsMonitorManager.kt` schedules periodic WorkManager scans; `SmsMonitorWorker.kt` checks SMS permission. WorkManager timing is opportunistic, not real-time.
- **Current tests:** `IndianSmsFixturesTest.kt`, `ExpenseCategorySuggesterTest.kt`, `CategoryAnalyticsTest.kt`, `CanonicalProjectionTest.kt`, `SmsReaderTest.kt`, ledger filter tests, currency formatting tests, `AggregateReviewStatusTest.kt`, and the Android example test.

### 2.3 Material gaps and architectural constraints

| Finding | Evidence and design implication |
|---|---|
| Direction is not an event type | `ObservationEntity.kt` and `AggregateEntity.kt` contain `TransactionDirection` but no transfer/refund/loan/investment event type. A classifier must add a separate event dimension before reports can be trusted. |
| Debit and credit totals are treated as expense and income | `AggregateDao.kt` sums every nonduplicate `DEBIT` into expense and every nonduplicate `CREDIT` into income. This incorrectly includes transfers, loans, investment movements, refunds, and reimbursements. |
| No account ownership model | `canonicalAccountHint` is a string in `AggregateEntity.kt`; there is no account entity or stable account token to recognize self-transfers or card settlement pairs. |
| Reconciliation score is not classification confidence | `CanonicalProjection.kt` scores source count, reference agreement, timestamp spread, parse confidence, and amount agreement. `SmsParser.kt` currently assigns a constant parse confidence. Neither score represents the correctness of event type or category. |
| Current auto-suggestion is deliberately narrow | `ExpenseCategorySuggester.kt` uses a small ordered keyword list and returns a category candidate; it has no confidence explanation, rule provenance, merchant alias model, or event-type handling. |
| Merchant evidence can be ambiguous | `ExpenseCategorySuggester.kt` reads counterparty plus raw SMS. Merchant-only keywords such as a marketplace name cannot determine the purchased product. Suggestions must be bounded and explainable. |
| Raw SMS is persisted | `SmsParser.kt` assigns the full `sms.body` to `ObservationEntity.rawPayload`. Authentication messages must be filtered before persistence and sensitive tokens must be locally redacted. |
| Content hash is not a robust cross-message duplicate key | `FingerprintGenerator.kt` hashes the entire raw SMS with unkeyed SHA-256. Different notification text for one event will not match; the hash should not be treated as proof that two financial events are identical. |
| Review queue is not classification-complete | `AggregateDao.getLowConfidenceFlow()` and `ReviewQueueViewModel.kt` gate the queue by reconciliation confidence. Future review reasons must also include ambiguous direction/event/category, conflict, refund linkage, and duplicate candidates. |
| Category tree is only partially modeled | Schema v4 stores `parentCategoryId`, but no parent foreign key or category-kind distinction (expense vs income). Category creation/management screens do not yet exist. |
| Transaction history is not append-only end-to-end | `TransactionOperationsUseCase.kt` records edits in `ops_log`, but canonical transaction fields are overwritten. The proposed decision history should separately preserve immutable classifier and user decisions. |
| Current docs overstate reconciliation | `README.md` describes a “CRDT-based engine” that automatically merges duplicates; `ReconciliationEngine.kt` explicitly creates separate aggregates and says users decide whether observations should be linked. Update documentation only after design approval and implementation. |
| SMS permission affects distribution | `AndroidManifest.xml` requests `READ_SMS`. Android/Google Play SMS permission eligibility and default-handler rules need product/distribution review before public Play release. |
| SMS scanning is periodic | `SmsMonitorManager.kt` uses periodic WorkManager. New-message processing may be delayed by platform scheduling and battery restrictions; UX must state scan status and last completed scan rather than promise instant ingestion. |
| Current taxonomy does not match the requested final taxonomy | The current seed set is a flat list in `TransactionDetailViewModel.kt`. The new proposal needs typed, hierarchical expense and income categories and a versioned migration. |

### 2.4 Baseline conclusion

Keep the current Room/SQLCipher, repository, Hilt, Compose, and WorkManager foundation. Do not extend the regex parser into a single monolithic classifier. Add modular stages and explicit event accounting around the existing SMS observation and aggregate concepts. Preserve existing source evidence and audit operations while migrating the category schema and report queries carefully.

---

## 3. Functional Requirements Specification

### 3.1 Functional requirements

| ID | Requirement |
|---|---|
| FR-01 | Read SMS only after an explicit user grant; provide manual scan and opt-in periodic scan. |
| FR-02 | Discard OTP, authentication, password-reset, and nonfinancial messages before transaction persistence. |
| FR-03 | Parse amount, ISO currency, debit/credit direction, timestamp, reference, account hint, and counterparty independently, with field-level provenance. |
| FR-04 | Assign exactly one event type or `UNKNOWN_REQUIRES_REVIEW` to every recognized transaction. |
| FR-05 | Assign expense and income taxonomy separately; a transaction cannot be both an expense and genuine income. |
| FR-06 | Permit provisional automatic classification only when confidence and event-specific safety gates pass. |
| FR-07 | Record rule ID, engine version, evidence, confidence, and explanation for every system classification. |
| FR-08 | Never overwrite a user-confirmed category or event type during re-import, rule refresh, or app upgrade. |
| FR-09 | Identify duplicate candidates conservatively. Do not silently merge uncertain financial events. |
| FR-10 | Link refunds/reversals and reimbursements to originating expenses when evidence supports the match. |
| FR-11 | Exclude neutral balance-sheet movements from genuine income and expense totals. |
| FR-12 | Provide distinct cash-flow, expense, income, investment, asset, and liability reports. |
| FR-13 | Allow users to correct a transaction and choose one-transaction-only or reusable-rule scope. |
| FR-14 | Keep source evidence, decisions, links, and user corrections locally encrypted and auditable. |
| FR-15 | Make export, retention, reset, and deletion explicit user actions; never export secrets by default. |

### 3.2 Nonfunctional requirements

- **Privacy:** no network permission or network client in the classification path; no third-party telemetry containing financial data.
- **Reliability:** idempotent imports and deterministic rule evaluation for a given rule-set version.
- **Explainability:** every automatic decision shows evidence and a human-readable reason.
- **Safety:** uncertainty and conflicting evidence lower the result to review; no “best guess” for risky events.
- **Maintainability:** extraction, event detection, duplicate resolution, merchant normalization, category assignment, and reporting are separate modules.
- **Accessibility:** screen-reader labels, scalable typography, sufficient contrast, plain language, and non-color-only status cues.
- **Migration:** schema updates preserve user data and confirmed decisions; migrations are tested from every supported schema.

---

## 4. Financial Classification Taxonomy

### 4.1 Independent dimensions

Store these as separate values; do not encode multiple meanings in one category:

1. **Direction:** `DEBIT`, `CREDIT`, `UNKNOWN`.
2. **Financial event type:** what happened economically (for example `PURCHASE`, `INTERNAL_TRANSFER`, `REFUND`, `LOAN_PRINCIPAL_REPAYMENT`).
3. **Reporting treatment:** `EXPENSE`, `GENUINE_INCOME`, `CONTRA_EXPENSE`, `TRANSFER`, `ASSET_MOVEMENT`, `LIABILITY_MOVEMENT`, `NO_POSTING`, or `PENDING`.
4. **Category:** a user-facing expense/income taxonomy node, or null for neutral events.
5. **Status:** pending extraction, classified, needs review, confirmed, ignored, or failed.

Direction is a bank/SMS cash movement, not an accounting conclusion. A credit can be a loan or refund; a debit can be a transfer or investment.

### 4.2 Expense category dictionary

Use the requested top-level names and a modest set of subcategories. Categories are editable/disableable by the user; stable category codes, not translated display names, are stored on transactions.

| Category | Suggested subcategories | Guardrail/examples |
|---|---|---|
| **House** | Rent; Mortgage interest; Home repairs; Property fees | Rent is an expense. Mortgage principal is a liability movement, not an expense. |
| **Grocery** | Fresh produce; Dairy and bakery; Staples; Meat and pantry | Vegetables, milk, rice, and cooking ingredients. Do not infer this only from a store name. |
| **Household** | Cleaning supplies; Kitchenware; Home consumables; Small home goods | Detergent, utensils, basic household supplies. |
| **Utilities** | Electricity; Water; Piped gas; Internet and mobile; Municipal services | Utility billers and explicit bill-payment messages. |
| **Personal** | Food; Shopping; Entertainment; Personal Care; Other Personal | Café or personal takeaway → Personal / Food; clothing or grooming requires purchase context. |
| **Family** | Childcare; Dependent care; Family support; Family activities | Keep family support distinct from the user's own personal purchases. |
| **Health** | Pharmacy; Clinic and dental; Hospital; Health insurance | A pharmacy merchant can sell non-health goods; use transaction context when available. |
| **Education** | School fees; Books and supplies; Tuition; Courses | School/tuition evidence is stronger than a generic transfer to an individual. |
| **Travel & Transport** | Fuel; Taxi and ride-hailing; Public transit; Rail and air; Parking and tolls; Lodging | Fuel, cab, and train belong here under this specification. |
| **Dining** | Restaurant; Catering; Dining experience | Full-service restaurant dining. Café/takeaway can be Personal / Food when that is the user's intent. |
| **Subscriptions** | Streaming; Software; Memberships; News and digital services | Require recurring/service evidence; a merchant name alone is not always enough. |
| **Miscellaneous** | Bank charges; Government fees; Unclassified expense | Use only after specific rules fail; never use as a high-confidence catch-all. |

**Taxonomy precedence:** The current demo-specific `Personal / Fuel expenses` suggestion conflicts with the new requested taxonomy. This design follows the explicit taxonomy example: fuel → **Travel & Transport / Fuel**. Retain `Personal / Fuel expenses` only if the product owner approves that exception.

### 4.3 Income category dictionary

| Category | Suggested subcategories | Reporting treatment |
|---|---|---|
| **Salary** | Regular salary; Bonus; Pension | Genuine income after strong employer/payroll evidence. |
| **Business / Professional Income** | Client payment; Professional fee; Business sale | Genuine income only when business context is supported/confirmed. |
| **Interest Income** | Savings interest; Fixed-deposit interest; Bond interest | Interest portion is income; returned principal is not. |
| **Investment Income** | Dividend; Distribution; Realized gain | Do not label redemption principal as income. |
| **Rental Income** | Residential rent; Commercial rent | Genuine income when rent context is explicit or confirmed. |
| **Refunds & Reversals** | Merchant refund; Card reversal; UPI reversal | Contra-expense or cancellation; never genuine income. |
| **Reimbursements** | Work travel; Medical; Other expense recovery | Link to the original expense; do not inflate genuine income. |
| **Gifts & Personal Receipts** | Gift; Family support; Personal receipt | Person-to-person credit remains review-required until confirmed. |
| **Loan Received** | Personal loan; Home loan; Vehicle loan; Short-term borrowing | Cash inflow and liability increase; excluded from genuine income. |
| **Asset Sale Proceeds** | Vehicle; Property; Other asset | Cash proceeds and asset reduction; only realized gain is income if supported. |
| **Other Income** | Confirmed other income | Manual confirmation required by default. |

`Refunds & Reversals`, `Reimbursements`, `Loan Received`, and `Asset Sale Proceeds` live in the income-oriented user taxonomy because people need to find those credits. Their financial event type and reporting treatment prevent them from inflating genuine income.

### 4.4 Non-expense/non-income event types

| Event type | Typical debit/credit | Expense/income treatment | Cash flow | Balance-sheet treatment |
|---|---|---|---|---|
| Internal account transfer | Paired debit and credit | Neither | Consolidated net zero; account-level movement shown | Move value between owned accounts |
| Credit-card bill payment | Bank debit; card settlement credit | Neither; card purchases are the expense | Cash outflow at bank level | Reduce card liability |
| Investment purchase | Debit | Not an expense | Cash outflow | Increase investment asset |
| Investment redemption | Credit | Principal not income; supported realized gain may be income | Cash inflow | Reduce investment asset |
| Fixed-deposit placement/maturity | Debit/credit | Principal neutral; interest separate | Cash moves between liquid and deposit account | Move asset; recognize interest only |
| Loan disbursement | Credit | Not income | Cash inflow | Increase loan liability |
| Loan principal repayment | Debit | Not expense | Cash outflow | Reduce loan liability |
| Loan interest | Debit | Expense, usually Miscellaneous or user-selected interest category | Cash outflow | No principal reduction |
| Refundable security deposit | Debit/credit | Not expense/income while recoverable | Cash outflow/inflow | Increase/decrease deposit receivable |
| Cash withdrawal/deposit | Debit/credit | Neither at withdrawal; later cash purchase may be expense | Account outflow/inflow; not consolidated external spend itself | Transfer bank ↔ cash wallet |
| Bank charge | Debit | Expense | Cash outflow | No special asset/liability |
| Failed transaction | Attempted debit/credit | No posted expense/income | No posted cash flow | No posting; preserve status for review |
| Reversal | Opposite direction of original | Cancel/adjust original event | Cash flow follows actual reversal posting | Reverse corresponding original posting |
| Pending settlement/authorization | Usually provisional debit | No final expense until posted | Pending-only view; excluded from settled totals | Hold/reservation, not final posting |

### 4.5 Classification decision matrix

| Evidence/result | Event type | Category | Automatic action |
|---|---|---|---|
| Explicit, recognized purchase with strong merchant/context evidence | `PURCHASE` | Expense taxonomy | Auto-assign only at ≥95% with no conflict and safe rule |
| Generic UPI debit to unknown recipient | `UNKNOWN_DEBIT` | None | Review; do not default to expense |
| Paired movement between two user-confirmed owned accounts | `INTERNAL_TRANSFER` | None | Auto-link only after both account identities and amount/time match meet strict rule |
| Card purchase SMS with merchant and posted amount | `CARD_PURCHASE` | Expense taxonomy | Expense once; include card account liability posting |
| Card statement payment | `CARD_BILL_PAYMENT` | None | Liability settlement, not another expense |
| Refund/reversal with original transaction reference | `REFUND` / `REVERSAL` | Contra-expense linked to original | Auto-link only with strong reference/account/amount evidence |
| Unknown credit from a person | `UNKNOWN_CREDIT` | None | Manual review; never assume gift, salary, or income |
| Loan message / known loan disbursement | `LOAN_DISBURSEMENT` | Loan Received for navigation | Cash and liability; not genuine income |
| Investment transaction | `INVESTMENT_PURCHASE` / `INVESTMENT_REDEMPTION` | Investment category when useful | Keep principal separate; review gain component |
| Contradictory debit/credit, amount, reference, or event evidence | `CONFLICT` | None | Manual review regardless of numeric confidence |

---

## 5. SMS-to-Transaction Mapping Rules

### 5.1 Rule contract

Rules are versioned, deterministic, explainable, and local. A rule contains:

| Field | Meaning |
|---|---|
| `ruleId`, `version`, `enabled` | Stable identity and lifecycle |
| `directionConstraint` | Debit, credit, either, or unknown |
| `eventType` | Financial event classification |
| `senderPattern` | Optional normalized sender/institution match |
| `messagePattern` | Positive and negative text patterns against locally redacted parse text |
| `counterpartyPattern` | Optional merchant/counterparty constraint |
| `accountConstraint` | Optional stable owned-account/card token |
| `amountCondition` | Optional exact/range condition, never a sole classification signal |
| `categoryCode` | Optional taxonomy leaf; null for neutral event |
| `priority` | Deterministic order after safety gates |
| `baseConfidence` | Starting confidence calibrated from labeled examples |
| `requiredEvidence` | Fields/tokens that must be present |
| `negativeEvidence` | Contradictions or exclusions that veto the rule |
| `requiresConfirmation` | Explicit safety requirement |
| `explanationTemplate` | User-facing reason (“SMS says petrol purchase; debit matched your bank”) |
| `origin` | Built-in, user-created, or imported-by-user rule |

### 5.2 Rule evaluation precedence

1. Reject nonfinancial/authentication messages.
2. Parse fields and retain per-field source spans/confidence.
3. Apply hard safety/contradiction gates.
4. Resolve exact known event patterns (refund, reversal, card settlement, loan, investment, transfer, pending/failed) before generic purchase/income rules.
5. Evaluate institution-specific rules, then user-confirmed rules, then built-in generic rules.
6. Resolve merchant aliases; do not let an alias alone establish purchase purpose.
7. Select an expense/income category only after event type is known.
8. Calculate independent extraction, direction, event, duplicate, and category confidence.
9. Apply auto/review/manual thresholds and append a decision record.
10. Preserve user-confirmed decisions; a newer system rule can propose a conflict but cannot overwrite it.

### 5.3 Illustrative rules

| Rule ID | Example local evidence | Expected result | Confirmation |
|---|---|---|---|
| `EXP_FUEL_EXPLICIT_01` | Debit; recognized financial SMS explicitly says “fuel/petrol purchase”; merchant/amount present; no contradictory bill/transfer wording | `PURCHASE`, Expense → Travel & Transport / Fuel | Automatic only if calibrated confidence ≥95 |
| `EXP_UPI_UNKNOWN_01` | “₹1,250 paid to RAVI@UPI”; no goods/service context | `UNKNOWN_DEBIT`; no category | Required |
| `EXP_CAFE_CONTEXT_01` | Debit; explicit café/takeaway descriptor; not a transfer; user’s current taxonomy preference | `PURCHASE`, Personal / Food candidate | Automatic only when evidence is specific enough; merchant-only case is review |
| `EXP_RESTAURANT_01` | Debit; explicit restaurant dining description | `PURCHASE`, Dining / Restaurant | Auto only if rule and context are high-confidence |
| `INC_SALARY_01` | Credit; known payroll sender/account and salary wording/reference | `SALARY`; Salary / Regular salary | High-confidence automation may be allowed after user confirms employer mapping |
| `INC_P2P_UNKNOWN_01` | Credit from an individual/UPI sender without purpose | `UNKNOWN_CREDIT`; no genuine-income category | Always review |
| `REFUND_REFERENCE_01` | Credit says refund/reversal and exact original reference matches a debit | `REFUND` linked to original; contra-expense | Auto-link with exact reference and compatible amount/account |
| `CARD_SETTLEMENT_01` | Bank debit says “credit card payment”; card account is registered | `CARD_BILL_PAYMENT`; liability settlement | No expense category; auto only for strong account match |
| `LOAN_CREDIT_01` | Credit says loan disbursed / loan amount | `LOAN_DISBURSEMENT`; liability increase | Review unless institution + user’s loan account mapping are trusted |
| `INVESTMENT_01` | Debit says SIP/mutual fund/stock purchase | `INVESTMENT_PURCHASE`; asset movement | Review by default in MVP |
| `FAILURE_NO_POST_01` | “Transaction failed/declined/not processed” | `FAILED`; no posting | Auto-exclude from settled reports; offer ignore/review |

### 5.4 Synthetic SMS examples

These are examples for rule design, not guaranteed provider-specific formats:

| Synthetic SMS | Parsed direction | Event | Expected classification/report effect |
|---|---|---|---|
| `Rs. 750.00 spent at DEMO FUEL STATION. Card XX1234. Ref 9012` | Debit | Card purchase | Expense → Travel & Transport / Fuel if “fuel” is explicit and rule confidence qualifies |
| `INR 249.50 paid to Cafe Demo via UPI Ref 123456` | Debit | Unknown UPI purchase | Review; cafe merchant alone does not prove whether this was café food, grocery, or another purchase |
| `Rs. 4,500 credited as salary by DEMO EMPLOYER UTR 778899` | Credit | Salary | Salary / Regular salary; genuine income if payroll mapping is confirmed |
| `Rs. 1,200 credited as refund for UPI Ref 123456` | Credit | Refund | Link original purchase; reduce expense, not genuine income |
| `Rs. 20,000 transferred to own account XX8899 UTR 556677` | Debit | Internal transfer candidate | Review unless both ends map to owned accounts; exclude from expense/income when confirmed |
| `Rs. 15,000 credited as personal loan disbursement` | Credit | Loan disbursement | Loan Received; cash inflow and liability increase, not genuine income |
| `Rs. 5,000 debited for mutual fund SIP Folio XX123` | Debit | Investment purchase | Asset movement; not an expense |
| `Rs. 300 debited; transaction failed; amount will be reversed` | Debit-like attempt | Failed/pending | No settled expense unless a completed posting is later evidenced |

---

## 6. Transaction Lifecycle and State Diagram

### 6.1 Lifecycle states

- `DISCOVERED`: SMS row read locally.
- `REJECTED_NON_FINANCIAL`: OTP, authentication, or clearly nonfinancial message; body discarded.
- `EXTRACTED`: Candidate fields parsed with provenance.
- `INVALID_OR_INCOMPLETE`: Required amount/currency/direction unavailable or contradictory.
- `DUPLICATE_CANDIDATE`: Similar existing event found; original evidence retained.
- `AWAITING_CLASSIFICATION`: Event/category confidence is insufficient or a safety gate applies.
- `AUTO_CLASSIFIED_PROVISIONAL`: Confidence and rule permit a provisional assignment; user can correct it.
- `AWAITING_REVIEW`: User action required for one or more dimensions.
- `USER_CONFIRMED`: User accepts/sets event and category; future rules cannot overwrite.
- `POSTED`: Settled event included in appropriate accounting/cash-flow projections.
- `PENDING_SETTLEMENT`: Provisional hold, excluded from settled totals.
- `FAILED_OR_REVERSED`: No net settled effect, or original is counter-posted/adjusted.
- `IGNORED`: User excludes a message from transaction history, with reason retained locally.

### 6.2 State transitions

```mermaid
stateDiagram-v2
    [*] --> DISCOVERED
    DISCOVERED --> REJECTED_NON_FINANCIAL: OTP/auth/nonfinancial
    DISCOVERED --> EXTRACTED: transaction evidence found
    DISCOVERED --> IGNORED: user ignores message
    EXTRACTED --> INVALID_OR_INCOMPLETE: required evidence missing/conflict
    EXTRACTED --> DUPLICATE_CANDIDATE: candidate match found
    EXTRACTED --> AWAITING_CLASSIFICATION: low/ambiguous confidence
    EXTRACTED --> AUTO_CLASSIFIED_PROVISIONAL: >=95 and safety gates pass
    DUPLICATE_CANDIDATE --> POSTED: user keeps as separate event
    DUPLICATE_CANDIDATE --> USER_CONFIRMED: user confirms duplicate/link
    AWAITING_CLASSIFICATION --> AWAITING_REVIEW: review gate
    AWAITING_CLASSIFICATION --> AUTO_CLASSIFIED_PROVISIONAL: re-evaluation after rule update
    AUTO_CLASSIFIED_PROVISIONAL --> USER_CONFIRMED: user accepts/edits
    AUTO_CLASSIFIED_PROVISIONAL --> AWAITING_REVIEW: conflict or user flags
    AWAITING_REVIEW --> USER_CONFIRMED: user confirms event/category
    AWAITING_REVIEW --> IGNORED: user excludes
    USER_CONFIRMED --> POSTED: settled posting
    AUTO_CLASSIFIED_PROVISIONAL --> POSTED: settled posting
    EXTRACTED --> PENDING_SETTLEMENT: authorization/pending signal
    PENDING_SETTLEMENT --> POSTED: settlement confirmed
    PENDING_SETTLEMENT --> FAILED_OR_REVERSED: failed/expired/reversed
    POSTED --> FAILED_OR_REVERSED: matched reversal/void
    POSTED --> AWAITING_REVIEW: correction required; prior decision retained
```

### 6.3 State invariants

- A record may be extracted but not yet count as a posted expense or income.
- `POSTED` does not mean “expense”; report inclusion follows event type and accounting treatment.
- A confirmed user decision is immutable history; changes create a new correction event.
- A refund/reversal is its own cash movement linked to the original; it never becomes a second salary-like income.
- Duplicate linkage never destroys the underlying SMS evidence.
- A pending card authorization is not counted alongside its final posted transaction.

---

## 7. Recommended System Architecture

### 7.1 Component boundaries

1. **Permission and scan coordinator:** explicit permission state, manual scan, optional periodic scan, progress, last-success time.
2. **SMS source adapter:** page inbox rows, normalize sender/time, pass raw body only to local processing.
3. **Privacy pre-filter:** OTP/auth/nonfinancial rejection, local secret detection/redaction.
4. **Financial message detector:** identify candidate postings without claiming expense/income.
5. **Field extractor:** provider-specific and generic patterns produce amount/currency/direction/time/reference/account/counterparty plus confidence and source spans.
6. **Event classifier:** identify purchase, transfer, refund, card settlement, loan, investment, fee, failed, or unknown.
7. **Duplicate candidate service:** idempotency plus conservative financial-event matching.
8. **Merchant/account resolver:** local aliases and user-owned account mapping, with context checks.
9. **Category rule engine:** deterministic, versioned, scoped rules and taxonomy.
10. **Confidence/review policy:** hard safety gates plus calibrated thresholds.
11. **Ledger writer and audit trail:** atomic transaction/evidence/decision persistence.
12. **Projection/reporting layer:** expense/income/cash-flow/assets/liabilities calculated from typed postings, not raw direction alone.
13. **Compose UI:** dashboard, ledger, detail, taxonomy, review, rule management, reports, privacy.

### 7.2 Architecture diagram

```mermaid
flowchart LR
    SMS[Android SMS Inbox] --> READER[SMS Source Adapter]
    READER --> FILTER[Privacy and OTP Filter]
    FILTER --> DETECT[Financial Message Detector]
    DETECT --> EXTRACT[Field Extraction Profiles]
    EXTRACT --> EVENT[Event Type Classifier]
    EVENT --> DUPE[Duplicate Candidate Service]
    DUPE --> MERCHANT[Merchant and Account Resolver]
    MERCHANT --> RULES[Deterministic Category Rule Engine]
    RULES --> CONF[Confidence and Safety Gates]
    CONF --> REVIEW{Auto-safe?}
    REVIEW -->|Yes, provisional| WRITER[Atomic Ledger Writer]
    REVIEW -->|No / conflict| QUEUE[Local Review Queue]
    QUEUE -->|User confirms/corrects| WRITER
    WRITER --> DB[(Room + SQLCipher)]
    DB --> AUDIT[Decision and Correction History]
    DB --> REPORT[Typed Financial Projections]
    REPORT --> UI[Dashboard, Ledger, Reports]
    AUDIT --> UI
    UI --> RULES
    UI --> MERCHANT
```

### 7.3 Module responsibility and interfaces

| Module | Input | Output | Must not do |
|---|---|---|---|
| SMS adapter | Android inbox row | transient `RawSmsEnvelope` | Classify merchant or store body before privacy filtering |
| Privacy filter | sender/body/timestamp | discard, or redacted local evidence | Send raw/derived content over network |
| Extractor | eligible redacted body + profile set | `ParsedObservation` with per-field confidence | Decide if a debit is income/expense |
| Event classifier | parsed observation + local account/merchant memory | event candidates + reasons | Assign category based only on direction |
| Duplicate service | normalized event candidates + existing ledger | candidate pairs/scores | Auto-merge uncertain same-amount transactions |
| Rule engine | event, merchant context, rules, taxonomy | category candidate + rule provenance | Override a confirmed user decision |
| Confidence policy | independent confidence dimensions + hard gates | auto/review/manual disposition | Average away a contradictory signal |
| Ledger writer | confirmed/provisional decision bundle | atomic persisted records | Partially persist a transaction without evidence/history |
| Reporting projections | posted events and accounting effects | categorized aggregates | Count transfer/refund/loan principal as genuine income or expense |

---

## 8. Database Entity Relationship Model

### 8.1 Proposed entities

The design deliberately avoids a separate persisted row for every report. A canonical transaction plus immutable evidence/decision records and explicit accounting postings is sufficient for the MVP.

| Entity | Core fields and purpose |
|---|---|
| `SmsEvidence` | Local source ID, keyed content fingerprint, sender token, received time, redacted body or minimum redacted excerpt, retention state. No OTP/auth message rows. |
| `Transaction` | Canonical amount in integer minor units, ISO currency, direction, event type, settled/pending status, event date, counterparty/merchant/account refs, category ref, classification status, duplicate status. |
| `TransactionEvidence` | Transaction-to-source link, extracted field values, source spans, parser/profile version, per-field confidence. Supports more than one SMS observation for one event. |
| `Account` | User-defined label, account kind (bank/cash/wallet/credit card/investment/loan), locally keyed identifier token, last four digits only when needed, ownership flag, currency. |
| `Category` | Stable code, name, kind (`EXPENSE`/`INCOME`/`SYSTEM`), nullable parent, sort order, active/default flags. Parent-child cycles prohibited. |
| `ClassificationRule` | Rule definition/version/scope, typed predicates, priority, base confidence, mandatory-review flag, user/built-in origin, enabled state. |
| `Merchant` | Normalized display identity, user-confirmed status, optional user default category; default is a candidate, not an unconditional classification. |
| `MerchantAlias` | Alias token/pattern -> merchant; source and confirmation metadata; prevents collisions. |
| `ClassificationDecision` | Append-only decision version, rule/model version, event/category candidates, confidence dimensions, explanation, created time, superseded-by link. |
| `UserCorrection` | Previous/new event/category/merchant, user scope (transaction only or reusable rule), confirmation time, associated decision. |
| `ReviewQueueItem` | Transaction, review reason codes, priority, opened/resolved timestamps and outcome. |
| `TransactionLink` | Typed relationship (`DUPLICATE_OF`, `REFUND_OF`, `REVERSAL_OF`, `REIMBURSES`, `TRANSFER_PAIR`, `SETTLES_CARD`, `PENDING_FOR`) with confidence and user confirmation. |
| `AccountingPosting` | Positive amount, currency, account/ledger target, debit/credit effect, posting kind, transaction/event ref. Enables cash/asset/liability effects without abusing category. |
| `ImportSession` | Scan start/end, counts, status, last cursor/time, failure category; no raw SMS in errors. |
| `AuditEvent` | Append-only user/system actions and before/after identifiers; sensitive values redacted. |
| `InvestmentPosition` / `LiabilityPosition` | Phase 2 extensions for balances, principal, units, and realized gain; not required to fake a full portfolio in MVP. |

### 8.2 Relationship diagram

```mermaid
erDiagram
    SMS_EVIDENCE ||--o{ TRANSACTION_EVIDENCE : supports
    TRANSACTION ||--o{ TRANSACTION_EVIDENCE : has
    ACCOUNT o|--o{ TRANSACTION : owns_movement
    CATEGORY o|--o{ CATEGORY : parent_of
    CATEGORY o|--o{ TRANSACTION : categorizes
    MERCHANT o|--o{ TRANSACTION : resolved_counterparty
    MERCHANT ||--o{ MERCHANT_ALIAS : has
    TRANSACTION ||--o{ CLASSIFICATION_DECISION : receives
    CLASSIFICATION_RULE o|--o{ CLASSIFICATION_DECISION : produced
    TRANSACTION ||--o{ USER_CORRECTION : corrected
    TRANSACTION ||--o{ REVIEW_QUEUE_ITEM : reviewed
    TRANSACTION ||--o{ TRANSACTION_LINK : left_side
    TRANSACTION ||--o{ TRANSACTION_LINK : right_side
    TRANSACTION ||--o{ ACCOUNTING_POSTING : posts
    ACCOUNT o|--o{ ACCOUNTING_POSTING : affects
    IMPORT_SESSION ||--o{ SMS_EVIDENCE : scanned
    TRANSACTION ||--o{ AUDIT_EVENT : audited
```

### 8.3 Integrity and migration rules

- Category references use stable UUID/code and a checked parent relationship. Store category kind; an expense transaction cannot reference an income leaf.
- `Transaction` uses positive `amountMinor`; `direction` and posting effects carry sign/meaning. Never use floating point for money.
- Enforce one active canonical transaction per confirmed duplicate cluster; keep all `SmsEvidence` and transaction links.
- Refund/reimbursement links may be partial and one original can have multiple partial recoveries; total linked recovery cannot silently exceed the original amount.
- Transfer pairs are represented as two account-side movements joined by one transfer relationship; the household-consolidated result is zero.
- Store rule-set and schema versions so old decisions remain explainable after rules change.
- Existing `ObservationEntity`, `AggregateEntity`, and `AggregateObservationEntity` data should be migrated transactionally. Do not infer event types for historical records solely from DEBIT/CREDIT.
- Historical records without adequate evidence receive `UNKNOWN` event and `NEEDS_REVIEW`, while explicit user category decisions are retained.
- Migration chain must be tested from schema versions 1, 2, 3, and 4; current Room schema export is enabled.

### 8.4 Mapping from current schema

| Current source | Proposed target |
|---|---|
| `ObservationEntity` | `SmsEvidence` + `TransactionEvidence` |
| `AggregateEntity` | `Transaction` (retain stable IDs where feasible) |
| `AggregateObservationEntity` | `TransactionEvidence` relationship |
| `CategoryEntity` | `Category` with stable kind/code and parent integrity |
| `OpsLogEntity` | `AuditEvent` + `UserCorrection`/typed transaction links |
| `ImportSessionEntity` | `ImportSession` |
| `canonicalDirection` | Preserve as bank movement direction, not event kind |
| `categoryId` | Preserve confirmed category where valid; unresolved classifications remain reviewable |

---

## 9. Classification Engine Design

### 9.1 Independent scores

Keep confidence dimensions separate:

- `extractionConfidence`: amount/currency/date/reference/account/counterparty field quality.
- `directionConfidence`: debit/credit evidence agreement.
- `eventConfidence`: purchase/transfer/refund/loan/investment/other event evidence.
- `categoryConfidence`: evidence for a specific taxonomy node.
- `duplicateConfidence`: evidence that two observations are the same event.

The displayed score is the weakest relevant dimension with calibrated adjustments, not a naïve average that can hide a weak event decision behind good amount extraction. Store dimension scores, rule IDs, positive/negative evidence, and engine version.

### 9.2 Initial confidence policy requested

| Score | Default disposition |
|---|---|
| 95–100% | Automatic provisional classification only if all required dimensions pass and no safety veto applies |
| 80–94% | Classification candidate with review flag; not silently finalized |
| Below 80% | Manual review; leave event/category unknown |
| Any conflicting evidence | Manual review regardless of score |

Additional hard gates:

- Unknown person-to-person credits always require confirmation.
- Generic UPI recipient with no purchase description cannot receive a confident expense subcategory.
- Merchant identity alone cannot exceed review confidence for merchants that sell multiple product types.
- Transfers, card bill settlements, investment principal, loan principal, refundable deposits, and refund links require strong account/reference evidence or user confirmation.
- A user-confirmed event/category is not changed by later automation.
- Reversals and failed messages cannot auto-create settled expenses.

### 9.3 Calibration plan

1. Build a labeled synthetic fixture corpus first, then add opt-in, locally reviewed examples without uploading them.
2. Measure precision/recall separately by event class, category, bank profile, and language.
3. Do not activate automatic rules for a slice until precision is acceptable and the high-risk false-positive suite is zero.
4. Keep confidence thresholds stable and auditable; a versioned rule update cannot silently reclassify confirmed history.
5. Track “user changed suggestion” locally as feedback. Do not treat one correction as a global merchant fact.
6. Use calibration plots/Brier score or expected calibration error only if enough held-out labels exist; otherwise show a qualitative confidence band and require review.

### 9.4 Deterministic precedence

1. Authentication/nonfinancial exclusion.
2. Failed/pending/reversal/refund signals.
3. Known liability, investment, loan, deposit, and transfer patterns.
4. Explicit purchase/receipt event.
5. Account ownership and known merchant context.
6. Category-specific cues.
7. Generic debit/credit fallback -> unknown event and review.

Any contradictory signal short-circuits automatic classification. The classifier returns a candidate set and explanation, not just a category ID.

### 9.5 Future AI policy

The MVP uses deterministic local rules only. If on-device AI is later evaluated, it must be an optional local model with no raw SMS upload, must not overrule confirmed decisions or safety gates, and must produce a candidate plus explanation/confidence. No external AI API is permitted by this architecture.

---

## 10. Duplicate Detection Strategy

### 10.1 Two separate problems

1. **Message idempotency:** The same inbox row or unchanged SMS is scanned repeatedly.
2. **Financial event duplication:** Different SMS messages may describe the same real-world posting, or two similar postings may be separate purchases.

Do not treat one fingerprint as proof of the other.

### 10.2 Candidate signals, strongest first

1. Exact normalized bank/UPI/card reference + same currency + amount + compatible direction/account.
2. Exact provider transaction ID with a known issuer profile.
3. Same masked account token + exact amount + narrow time window + normalized counterparty.
4. Same amount/date/direction/counterparty as a lower-confidence candidate only.
5. Similar message text only as supporting evidence; never the sole financial-event match.

Use keyed HMAC with a Keystore-protected local key for content idempotency fingerprints to reduce dictionary attacks against unkeyed hashes. Keep device-local SMS row IDs as temporary source locators, not durable global identity.

### 10.3 Resolution policy

- Exact duplicate source row on re-scan: suppress repeat insertion idempotently.
- High-confidence duplicate event candidate: show both sources, proposed primary event, and evidence; auto-link only for an exact issuer reference with strict field agreement and a reversible audit trail.
- Ambiguous candidate: user chooses “same transaction”, “separate transactions”, or “not sure”.
- Same amount and close timestamps alone never auto-merge.
- A user rejection becomes a transaction-specific exclusion, not a global rule unless explicitly requested.
- Merging affects reporting once, while preserving all source evidence and correction history.

### 10.4 Required duplicate tests

- Same UPI reference delivered by bank and UPI-app SMS -> one event, two source evidence records.
- Same merchant/amount/time but different reference -> separate transactions.
- Two identical merchant purchases on same day -> not auto-merged.
- Refund with the original reference -> linked as contra-expense, not duplicate.
- Same SMS body from distinct sender/account -> not assumed identical without normalized identity checks.
- User-selected “separate” remains separate after rescan and rule update.

---

## 11. UX/UI Specifications and Wireframes

### 11.1 Visual/product principles

- Premium, calm, high-trust interface; clear numeric hierarchy and generous spacing.
- INR formatting and localized dates; positive, negative, pending, and neutral movement use labels/icons in addition to color.
- Always show “why” a system suggested an event/category and whether it is provisional or confirmed.
- One primary decision per review card; advanced evidence behind an expandable section.
- No unexplained “AI classified” badge; use “Matched rule” and show the rule reason.
- Category colors/icons are decorative, never the only way to distinguish transaction state.

### 11.2 Shared layout shell

```text
┌─────────────────────────────────────────┐
│ ArthOne       [current month] [privacy] │
├─────────────────────────────────────────┤
│ Main screen content                     │
│                                         │
├─────────────────────────────────────────┤
│ Dashboard  Ledger  Review  Reports  More │
└─────────────────────────────────────────┘
```

Use a persistent bottom navigation for the primary four destinations and a “More” entry for setup/privacy where screen width is constrained. Do not hide review count or last SMS scan state.

### 11.3 Screen specifications

#### 1. Financial dashboard

```text
┌────────────────────────────────┐
│ This month                  ▾  │
│ Income ₹…   Spending ₹…        │
│ Genuine income / expenses      │
│ Net cash flow ₹…               │
├────────────────────────────────┤
│ Needs review  3  [Review]      │
│ Last SMS scan: 10:42 [Scan]    │
├────────────────────────────────┤
│ Spending by category           │
│ Travel & Transport  ₹…         │
│ Grocery             ₹…         │
│ Uncategorized       ₹…         │
├────────────────────────────────┤
│ Recent transactions            │
└────────────────────────────────┘
```

Show settled genuine income, net expense after contra-expenses, and cash flow separately. Do not label total credits “income” without event treatment.

#### 2. SMS processing status

Show permission state, manual scan button, optional auto-scan toggle, progress counts (scanned/recognized/review/ignored), last success timestamp, and a clear statement that periodic scans may be delayed by Android. Explain why permission is needed and link to Android settings after denial.

#### 3. Transaction list

Filter chips: month, account, event type, expense/income category, review status, pending, and duplicate candidates. Each row shows amount, sign/direction, event label, counterparty, category or “Needs review”, settlement state, and date. Transfers and investments must not masquerade as expenses.

#### 4. Transaction details

```text
₹1,250.00     DEBIT
Event: Unknown UPI debit     [Change]
Category: Unclassified       [Choose]
Why: Recipient present; purchase purpose absent.
Confidence: Event 62 / Category 31  [Review needed]
Account: Bank ••1234
Reference: …123456
Source evidence: [View redacted SMS]
Actions: Confirm | Change | Transfer | Loan | Ignore
History: parsed → suggested → user corrected…
```

Clearly separate parsed facts, system inference, and user-confirmed values. Category and event edits create correction history.

#### 5. Expense category management

Tree/list with expandable top-level categories, subcategory count, usage totals, add/rename/disable, reorder, and merge category. Warn that deleting a used category requires reassignment; never orphan historical transactions.

#### 6. Income category management

Parallel to expense category management, with labels explaining which credit types are not genuine income (refunds, loans, transfers). Keep taxonomy type enforced.

#### 7. Review and approval queue

Priority order: event-type ambiguity/conflict, unknown credits, potential transfer/loan/investment, duplicate candidate, then category uncertainty. Card shows event and category separately, short reason, source count, and one-tap choices. Bulk approval only for clearly identical low-risk cases; never bulk-confirm ambiguous person-to-person credits.

Example:

```text
₹1,250  Unknown UPI recipient
Event: Unknown debit     Suggested: Unclassified
Reason: SMS does not state what was purchased.
[Confirm expense] [Change category] [Transfer]
[Loan movement] [Ignore] [Details]
```

#### 8. Merchant management

Search normalized merchant and aliases; display user-confirmed status, alias list, transaction count, default category as a *soft default*, and category override history. A merchant can have several contexts/categories. Offer “apply to this transaction” vs “save reusable merchant rule” when the user corrects a classification.

#### 9. Classification rule management

List built-in rules separately from user rules. Rule detail shows event/category, match conditions, priority, confidence band, sample count, enabled state, and explanation. User rules must have a preview (“will affect N prior transactions”) and explicit choice to apply retroactively. Provide disable/undo and detect contradictory rules.

#### 10. Duplicate transaction resolution

Side-by-side cards show amounts, date/time, account, counterparty, references, and redacted source excerpts. Explain exact vs weak matching evidence. Actions: same event, separate events, defer. Merging or linking is reversible and does not erase source evidence.

#### 11. Monthly income and expense reports

Tabs for genuine income, gross expenses, refunds/reimbursements, and net expenses. Show category/source breakdown and reconciliation footer (“includes N posted transactions; excludes transfers, loans, pending, and duplicates”). Tap any total to list contributing transaction IDs.

#### 12. Cash-flow report

Opening/closing cash position where available; external inflows/outflows; internal transfers in a separate neutral section; pending settlement separate. Credit-card purchase impacts expenses and liability, while card bill payment appears as account cash outflow + liability reduction, not a second expense.

#### 13. Assets and liabilities overview

MVP shows only known account movements and user-entered/manual starting balances with “incomplete data” label. Do not imply a complete net worth unless all accounts/liabilities are represented. Future sections: cash/bank, investments, deposits, receivables, card debt, loans, refundable deposits.

#### 14. Privacy and data management

Permission explanation, auto-scan toggle, database encryption status, raw evidence retention period, local export preview/fields, delete one source/message, reset all data, and clear rule/merchant memory. Explain that CSV export is plaintext and user controls destination. No network endpoints or cloud sync controls should be suggested as enabled.

### 11.4 Correction flow

1. User changes a candidate category/event.
2. Show scope choice: **This transaction only** (default), **Save a reusable rule**, or **Cancel**.
3. If reusable, show exact condition and a preview of affected historical transactions; user can exclude specific cases.
4. Save an immutable `UserCorrection` and append the new decision version.
5. Future automation may use the rule only within the approved scope and never overrides a later transaction-specific confirmation.

---

## 12. Privacy and Security Design

### 12.1 Data minimization pipeline

- Read only inbox rows required for SMS transaction processing.
- Before persistence, reject OTPs, login codes, passwords, reset links, and nonfinancial texts.
- Parse only needed fields; normalize locally.
- Mask account/card numbers, PAN, Aadhaar, phone numbers, addresses, and long identifiers in UI/logs/exports by default.
- Store full raw text only when retention is necessary for evidence, after local redaction. Otherwise retain a redacted excerpt and keyed integrity fingerprint.
- Do not put message bodies, references, account numbers, or user notes in exception strings, crash reports, analytics, or WorkManager tags.

### 12.2 Local protection

- Keep Room on SQLCipher with a random passphrase protected by Android Keystore; never embed a fixed password.
- Consider requiring device authentication before revealing full source evidence or exports; financial ledger access policy remains a product decision.
- Protect locally stored rule/merchant memory with the same encrypted database.
- Use a keyed HMAC for idempotency fingerprints; do not store unkeyed hashes of low-entropy SMS content.
- Redact `Logcat` and error messages; favor structured error codes and import-session counts.
- Keep `allowBackup=false`; verify data extraction/backup configuration in release artifacts.

### 12.3 Network boundary

- No `INTERNET` permission in the merged app manifest.
- No external AI endpoint; no third-party SDK should receive raw or derived transaction data.
- The system browser/file picker may be invoked only for user-requested export; do not upload exports.
- If an on-device model is introduced later, document model source, size, versioning, and execution boundary; network access remains prohibited.

### 12.4 User controls and retention

- Explain SMS access at the point of request, with manual scan available.
- User can disable background scans independently of stored ledger data.
- Offer configurable raw-evidence retention and transaction-history retention; deletion should cascade or pseudonymize safely with confirmation.
- Export only selected fields; default redact account/reference details; warn before plaintext file creation.
- Reset all data must clear database rows, scan cursor, local rule memory, and classification feedback, with clear final confirmation.
- Preserve a user-visible local audit history for reclassification and duplicate resolution while allowing the user to delete their complete local data.

---

## 13. Test Scenarios and Acceptance Criteria

### 13.1 Core classification fixtures

| Test | Expected outcome |
|---|---|
| Explicit petrol/fuel purchase, debit, known user account | Event `PURCHASE`; Travel & Transport / Fuel candidate; auto only if ≥95 and no conflict |
| Café merchant, no purchase detail | Candidate only; review/confirm; do not assume dining vs personal food |
| Vegetables/milk/ingredients in SMS description | Grocery category |
| Restaurant dining descriptor | Dining category |
| Electricity bill message | Utilities / Electricity |
| Pharmacy debit with medical descriptor | Health / Pharmacy |
| Unknown UPI debit to individual | Unknown debit; manual review; no automatic subcategory |
| Employer salary credit with confirmed payroll mapping | Salary; genuine income |
| Unknown person-to-person credit | Review; not Gift or income by default |
| Refund with matching original reference | Link original; contra-expense; no genuine income |
| Reimbursement linked to expense | Recovery/contra-expense; not genuine income |
| Loan disbursement credit | Loan liability increase; not income |
| Loan repayment with principal and interest split in message | Principal reduces liability; interest is expense |
| Credit-card purchase then card bill payment | Purchase counted as expense once; bill payment settles liability |
| Transfer between user-owned bank accounts | Two linked movements; consolidated income/expense zero |
| Mutual fund SIP | Investment asset movement; not expense |
| Investment redemption containing principal and gain | Principal asset reduction; only evidenced gain as investment income |
| Failed/declined payment SMS | No settled posting |
| Pending authorization followed by posted transaction | Pending is excluded; posted event counted once |
| Conflicting amount/direction/event words | Review regardless of score |
| Re-scan same SMS | No duplicate evidence/transaction creation |
| Same amount and merchant but separate reference | Two transactions; no automatic merge |
| User confirms category, then rules update | Confirmation preserved |
| User creates merchant mapping for one transaction | Scope prompt; transaction-only default; reusable rule requires explicit consent |
| OTP contains currency-like digits | Rejected before transaction persistence |
| SMS contains full account/card/PAN-like value | UI/log/export masked; no external transmission |
| DB schema v4 upgrade | Existing data and confirmed category preserved; new tree fields valid |

### 13.2 Reporting invariants

For any selected period and currency:

- `GenuineIncome` includes only event types explicitly classified as genuine income.
- `GrossExpenses` includes posted expense events and excludes duplicate, pending, transfer, loan principal, investment principal, and failed events.
- `NetExpenses = GrossExpenses - linked refunds - linked reimbursements` under the selected period policy; refund/recovery totals remain visible separately.
- `NetCashFlow = posted external cash inflows - posted external cash outflows`; internal transfers net to zero at household scope.
- Loan proceeds affect cash flow and liability, not genuine income.
- Card purchase affects expense and card liability; bill settlement affects cash and card liability, not expense.
- Investment purchases/redemptions affect cash and investment assets; principal does not become expense/income.
- Every report number drills down to its contributing postings and transaction IDs.
- Totals use integer minor units and checked overflow behavior.

### 13.3 Acceptance criteria

1. Every persisted financial transaction has direction, event type or explicit unknown, currency, amount, and lifecycle state.
2. No debit/credit-only rule can classify an event as genuine expense/income.
3. Every automatic classification has a traceable rule, version, confidence dimensions, and explanation.
4. High-risk and contradictory cases are routed to review regardless of numeric score.
5. Confirmed user decisions remain unchanged after rescans and ruleset updates.
6. Duplicate candidates do not lose source evidence and uncertain pairs are user-controlled.
7. Refunds, reimbursements, transfers, card settlements, loans, investments, and deposits reconcile to the stated reporting treatment.
8. Sensitive-message and redaction fixtures pass without external network access.
9. Database migration tests cover all supported old schema versions and preserve valid user data.
10. The category and rule screens support keyboard, TalkBack, large text, and non-color status communication.

---

## 14. Phased Implementation Roadmap

### Phase 0 — Product decisions and accounting policy

- Approve taxonomy names, nested categories, event types, reporting treatment, automatic-classification policy, and review behavior.
- Resolve Play Store `READ_SMS` eligibility before choosing a public distribution plan.
- Freeze examples and acceptance fixtures using synthetic SMS only.

### Phase 1 — Safe typed ledger foundation

- Add event type, classification status, category kind, and typed reporting treatment.
- Add versioned migration preserving existing transactions and categories.
- Keep historical direction-only entries as unknown/review rather than inventing event meanings.
- Add unit/instrumentation migration and accounting invariant tests.

### Phase 2 — Privacy-safe extraction and review

- Separate SMS privacy filtering, field extraction, event detection, and category engine modules.
- Add sensitive-token masking and reject OTP/auth messages before persistence.
- Add field-level provenance and explicit classification-review reasons.
- Keep all new event assignments reviewable.

### Phase 3 — Deterministic classification MVP

- Implement explicit institution/event rules and requested expense/income taxonomy.
- Support conservative confidence scoring, explanations, and provisional high-confidence results.
- Add user category/event confirmation and transaction-only corrections.
- Keep no AI and no network path.

### Phase 4 — Reconciliation, account ownership, and merchant memory

- Add locally managed accounts and masked account identifiers.
- Improve duplicate candidate evidence and explicit same/separate resolution.
- Add merchant aliases and optional reusable user rules with impact preview.
- Add refund, reimbursement, transfer, and card-settlement relationship handling.

### Phase 5 — Financial reporting and assets/liabilities

- Replace direction-only aggregate queries with posted-event projections.
- Add expense/income/cash-flow reports and drilldowns.
- Add explicit investment and liability views only where the underlying evidence supports them.
- Label incomplete account coverage and avoid unsupported net-worth claims.

### Phase 6 — Calibration and controlled expansion

- Evaluate the labeled fixture set and real user-corrected data locally.
- Tune thresholds by event class; keep risky events review-gated.
- Consider optional on-device AI only after deterministic baseline measurement and explicit product approval.

---

## 15. MVP Boundary, Approvals, and Unresolved Risks

### 15.1 Recommended MVP

**Include**

- Local SMS ingestion and privacy pre-filter.
- Indian INR extraction profiles with field provenance.
- Independent direction and event type.
- Requested expense/income taxonomy with modest subcategories.
- Deterministic local event/category rules and confidence bands.
- Auto-classification only for safe, explicit, ≥95% cases; all others reviewed.
- User-confirmed event/category corrections and immutable decision history.
- Duplicate candidates with user-controlled ambiguous resolution.
- Core treatment for purchases, transfers, card purchases/payments, refunds/reversals, failed/pending messages, loans, investments, bank charges, and reimbursements.
- Separate expense, genuine income, and cash-flow totals; no full net-worth claim until account coverage exists.
- SQLCipher storage, no network/AI API, local masking, export warning, and user deletion.

**Defer**

- Investment performance/tax-lot accounting, OCR, statements, email, cloud sync, shared household accounts, budget forecasting, and automatic merchant inference from external datasets.
- Broad category prediction from merchant name alone.
- External or server-side AI.

### 15.2 Key decisions requiring product-owner approval

1. **Automatic categorization vs earlier confirmation-only policy:** This assignment specifies automatic classification at 95–100%, while the earlier product direction required user-confirmed categorization. Recommended resolution: permit only provisional, explainable auto-classification at ≥95% for low-risk explicit rules; preserve confirmation requirement for every other case. Confirm whether that is acceptable.
2. **Fuel taxonomy:** This brief explicitly places fuel under **Travel & Transport / Fuel**. The immediately preceding demo-specific implementation placed it under **Personal / Fuel expenses**. Recommended canonical choice: follow this brief and move fuel to Travel & Transport.
3. **Refund accounting period:** Recommended MVP: cash-flow and net-expense reports recognize refund/reimbursement in the period received, link to original purchase, and show a separate “adjust original period” view later. Confirm if you instead want historical-period restatement by default.
4. **Raw SMS retention:** Recommended default: store redacted evidence only, with user-configurable retention; do not retain OTP/auth messages. Confirm whether transaction users need full redacted message evidence or only extracted fields plus a fingerprint.
5. **Public distribution:** Confirm intended distribution channel and eligibility for `READ_SMS`; Play policies may restrict SMS access. Internal demo and Play Store release may require different delivery strategies.
6. **Accounts and beginning balances:** Decide whether MVP supports manually named accounts and balances. Without account ownership/identities, robust internal-transfer and net-cash-flow reconciliation is not possible.
7. **Correction learning scope:** Default one-transaction correction; ask before making a reusable merchant or rule mapping. Confirm whether corrected rules should be offered for future transactions only or also preview retroactive candidates.

### 15.3 Known risks and unresolved questions

- SMS formats vary across banks, languages, issuers, and app versions; regexes need fixture coverage and graceful review fallback.
- A sender name or merchant alias can be spoofed, shortened, or reused; sender identity alone is not enough for high confidence.
- Generic SMS sometimes describes authorization, settlement, reversal, or balance rather than a new posting.
- Account numbers may be incomplete or absent, limiting transfer/card matching.
- Real-time SMS ingestion is not guaranteed by periodic WorkManager scans.
- Android SMS permission policy may block consumer Play distribution unless eligibility requirements are met.
- A classifier can appear accurate on synthetic fixtures while being poorly calibrated on production messages; high-risk auto-classification must remain disabled until evidence is sufficient.
- Historical data from the current schema lacks event type, so reports may become temporarily less complete while entries are reviewed.
- Plain CSV exports can expose financial data after leaving the encrypted app database.
- The category hierarchy and event accounting are a meaningful schema change; migration failure must never fall back to destructive database recreation.

### 15.4 Recommendation

Build a **typed, local-first event ledger with deterministic explainable rules**, not a keyword-only category patch. The event type and reporting treatment must be correct before category totals are considered meaningful. Use high-confidence automation only behind explicit safety gates, retain user authority and provenance, and route ambiguity to a concise review workflow. No application implementation should begin until the seven product decisions above are resolved.
