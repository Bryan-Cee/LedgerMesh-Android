# Real SMS Pattern Report

## Scope and evidence quality

Analysis was performed locally on the supplied `arthone_sms_sanitized_for_copilot.xml`; the source XML was read only. It contains 29,144 `<sms>` records: 28,071 inbox records and 1,073 sent records. The `date`/`date_sent` fields span 2023-11-14 22:13:21 UTC to 2023-11-15 06:19:04 UTC, while `readable_date` is marked synthetic. There are **no records dated 2025-01-01 or later**. The requested recent-period analysis is therefore unavailable; counts below are pattern hits across the supplied export and are not counts of unique financial events.

The export is heavily redacted: 16,481 messages contain an `<AMOUNT>` token, and many contain `<ACCOUNT>`, `<PERSON>`, `<UPI_ID>`, `<PHONE>`, or other placeholders. A simple scan found only 102 messages with a numeric amount after a recognized currency marker. This data cannot validate exact amount selection, account/merchant ownership, timing recurrence, or final classification accuracy. Redaction is not exhaustive in free text, so no source message body, sender address, or personal identifier is reproduced here. Examples below are **new structural paraphrases** with synthetic amounts and placeholders, not verbatim SMS.

Broad keyword counts overlap and include advice, marketing, and non-transaction messages. They indicate where wording occurs, not how many genuine transactions are present.

## Observed formats and signals

| Pattern | Corpus evidence | What it means for ArthOne |
|---|---:|---|
| UPI | 6,647 messages contain a UPI/VPA marker; 3,874 use a `UPI/`-style path; 513 contain a VPA/address-like form; 4,901 contain a reference cue. | A single SMS may carry a bank account, UPI handle/path, merchant, and UPI reference. Treat these as separate evidence fields. |
| Bank sender families | Sender-ID substring matching finds ICICI 7,723 messages, HDFC 3,351, SBI 2,214, Axis 620, Paytm 706, Kotak 8, Google Pay 1; 14,521 are opaque/other. | Existing profiles cover several frequent banks but not every sender family or payment service in this export. The counts are sender-ID heuristics, not verified institution labels. |
| Debit/credit language | Broad debit terms appear in 10,857 messages and credit terms in 7,061; 3,487 contain at least one term from each set. | Context matters: policy text, payment status, and card settlement wording can mention both directions. A single keyword is not a reliable event decision. |
| Balance and amount roles | 2,009 messages contain balance/limit/due wording; 1,629 have balance-like phrasing. Twelve messages contain multiple numeric currency-marked amounts; four of those also contain balance/limit/due terms. | Transaction amount and available balance/limit/due must be assigned roles. The redacted values prevent checking whether the production selector chose correctly. |
| Cards and settlement | 929 messages match broad card-bill/due terms; 967 match a broader credit-card/card phrase scan. | A card purchase and a payment received on a credit card are different events even when both mention a card and an amount. |
| Refunds and reversals | 380 messages contain a refund/reversal-family term. | “Initiated” or “will be credited” is not proof of a posted refund. Match a posted reversal to its original only when evidence is sufficient. |
| Failed and pending | 268 messages contain failed/declined wording; 105 contain pending/processing/authorization wording. | “Pending” also appears in non-financial service updates; require financial context. “Failed” plus “account not charged” must not enter the ledger. |
| Salary, interest, loan and recurring language | 28 salary/payroll hits, 139 interest/dividend hits, 522 EMI/loan hits, and 1,379 subscription/recurring/mandate hits. | These are candidate phrases, not verified income or recurring transactions. Offers, reminders, and marketing can contain the same words. |
| Cashback, authentication and cash | 227 cashback/reward hits, 401 OTP/authentication hits, and 78 ATM/cash-withdrawal/deposit hits. | Separate a posted cashback from an offer; authentication SMS must never be a transaction. Cash movement is not necessarily income/expense. |
| Repeated text | 2,848 lowercased, whitespace-normalized body groups have 7,451 additional copies. | Sanitization replaces transaction-specific values with common tokens. These counts cannot establish duplicate events or a real duplicate rate. |

### Representative structural paraphrases

- Bank debit: `A/c <ACCOUNT> debited for INR 1,250 at <MERCHANT>; available balance INR 4,500; UPI Ref <REFERENCE>.`
- UPI receipt: `<ACCOUNT> credited INR 2,000 from <UPI_ID>; UPI Ref <REFERENCE>.`
- Card settlement: `Payment of INR 4,000 received on credit card <CARD>.`
- Failed payment: `Payment of INR 800 to <COUNTERPARTY> failed; account not charged.`
- Refund in progress: `Refund for INR 650 initiated; expected to reach card in 3-5 business days.`

Amounts in these examples are synthetic. They illustrate observed message structures only.

## Interpretation limits

The corpus supports prioritizing contextual rules for UPI decomposition, amount roles, lifecycle state, card settlements, refund state, and non-financial filtering. It does **not** show which interpretation is correct for any particular message or establish precision/recall. Synthetic timestamps also make recurring-payment intervals and chronological duplicate windows untestable from this export.

## Source implementation references

- `app/src/main/java/com/example/arthone/ingestion/sms/DefaultProfiles.kt:7-153` — built-in UPI, SBI, HDFC, ICICI, Axis, Kotak, and generic bank patterns.
- `app/src/main/java/com/example/arthone/ingestion/sms/SmsParser.kt:92-127,139-207,220-281,374-443` — parse order, limited pending/failed/non-financial handling, amount selection, normalization, and confidence constant.
- `app/src/main/java/com/example/arthone/domain/usecase/ExpenseCategorySuggester.kt:12-45` — current debit-only keyword suggestions.
- `app/src/main/java/com/example/arthone/data/db/dao/AggregateDao.kt:109-124` — income/expense totals currently use direction only.
