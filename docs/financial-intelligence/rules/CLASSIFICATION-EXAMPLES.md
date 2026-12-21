# ArthOne Classification Examples

**Status:** Synthetic test/design examples only; not guaranteed bank-provider formats.
**Related documents:** [Expense rulebook](EXPENSE-CATEGORISATION-RULEBOOK.md), [Income rulebook](INCOME-CATEGORISATION-RULEBOOK.md), [special events](SPECIAL-FINANCIAL-EVENT-RULEBOOK.md), [cross-category matrix](CROSS-CATEGORY-DECISION-MATRIX.md), [rule engine](RULE-ENGINE-SPECIFICATION.md), [exceptions](EXCEPTION-AND-EDGE-CASES.md).

## 1. Expense and merchant examples

| Synthetic SMS | Direction | Event | Category/subcategory | Confidence/action | Explanation |
|---|---|---|---|---|---|
| `Rs. 750.00 spent at HPCL FUEL STATION, card XX1234, Ref 9012` | Debit | `PURCHASE` | Travel & Transport / Fuel | 95+ candidate if posted/MCC or text verified | Explicit fuel-station purchase. |
| `Rs. 428 paid to Blinkit via UPI Ref 9013` | Debit | `PURCHASE_CANDIDATE` | Unclassified | Review | Blinkit basket could be grocery, household, or prepared food. |
| `Rs. 428 paid to Blinkit: milk, tomatoes, atta via UPI Ref 9014` | Debit | `PURCHASE` | Grocery / pantry basket | 95 candidate if line items are reliable | Item-level food evidence. |
| `Rs. 399 paid to Blinkit: detergent and garbage bags Ref 9015` | Debit | `PURCHASE` | Household / Cleaning supplies | 95 candidate | Item context differentiates household products from groceries. |
| `Rs. 320 paid to Swiggy - grocery order: milk, eggs Ref 9016` | Debit | `PURCHASE` | Grocery / Dairy and bakery | 95 candidate | Order descriptor identifies groceries. |
| `Rs. 540 paid to Swiggy for restaurant order: meals Ref 9017` | Debit | `PURCHASE` | Personal / Food | 88 review | Prepared food delivery is Personal/Food by default; user may choose Dining. |
| `Rs. 2,400 paid to DEMO RESTAURANT for table 12 Ref 9018` | Debit | `PURCHASE` | Dining / Restaurant | 95 candidate | Explicit dine-in context. |
| `UPI Rs. 1,250 sent to RAVI@UPI Ref 9019` | Debit | `UNKNOWN_DEBIT` | None | 45, review | No purchase purpose; may be transfer, loan, shared expense, or purchase. |
| `Card XX1234 spent Rs. 1,799 at AMAZON Ref 9020` | Debit | `PURCHASE_CANDIDATE` | None | 60, review | Amazon alone does not identify product or personal/business purpose. |
| `Card XX1234 spent Rs. 2,400 at UBER TRIP Ref 9021` | Debit | `PURCHASE` | Travel & Transport / Taxi and ride-hailing | 95 candidate if posted trip | Merchant plus trip descriptor. |
| `Rs. 4,250 BESCOM electricity bill paid, Ref 9022` | Debit | `UTILITY_PAYMENT` | Utilities / Electricity | 97 candidate | Named utility bill and payment. |
| `Rs. 799 Netflix monthly subscription renewal Ref 9023` | Debit | `SUBSCRIPTION` | Subscriptions / Streaming | 97 candidate | Explicit recurring subscription. |
| `Rs. 899 debit at MEDPLUS pharmacy for medicines Ref 9024` | Debit | `PURCHASE` | Health / Pharmacy | 95 candidate | Merchant plus medicines context. |
| `Rs. 24,000 school fee paid to DEMO SCHOOL Ref 9025` | Debit | `EDUCATION_FEE` | Education / School fees | 97 candidate | Explicit institution and fee. |
| `ATM cash withdrawal Rs. 5,000 from XX1234 Ref 9026` | Debit | `CASH_WITHDRAWAL` | None | 99 event, no expense | Bank cash moved to cash wallet; spending is unknown. |

## 2. Income and credit examples

| Synthetic SMS | Direction | Event | Category/subcategory | Genuine income? | Confidence/action |
|---|---|---|---|---|---|
| `Rs. 82,000 salary credited by DEMO EMPLOYER for Nov UTR 9101` | Credit | `SALARY` | Salary / Regular salary | Yes | 97 if employer identity is confirmed. |
| `Rs. 24,000 salary arrears credited by DEMO EMPLOYER UTR 9102` | Credit | `SALARY_ARREARS` | Salary / Salary arrears | Yes | Keep arrears separate when explicit. |
| `Rs. 50,000 annual bonus credited by DEMO EMPLOYER UTR 9103` | Credit | `EMPLOYER_BONUS` | Salary / Employer bonus | Yes | Employer + bonus text. |
| `NEFT Rs. 35,000 received from CLIENT A invoice INV-77` | Credit | `BUSINESS_INCOME_CANDIDATE` | Business / Client payment | Yes after confirmation | Confirm client/business relationship. |
| `Rs. 1,250 savings account interest credited` | Credit | `INTEREST_INCOME` | Interest / Savings interest | Yes | 97 if explicit. |
| `FD maturity principal Rs. 1,00,000 interest Rs. 5,700; total Rs. 1,05,700` | Credit | `FIXED_DEPOSIT_MATURITY` | Interest / FD interest only for ₹5,700 | ₹5,700 only | Explicit split; principal is asset return. |
| `Dividend Rs. 480 credited by DEMO FUND UTR 9104` | Credit | `DIVIDEND` | Investment Income / Dividend | Yes | Explicit dividend wording. |
| `Mutual fund redemption proceeds Rs. 25,000 credited` | Credit | `INVESTMENT_REDEMPTION` | None unless gain known | No for principal | Review cost basis/gain. |
| `Rs. 22,000 received from TENANT for Nov rent` | Credit | `RENTAL_INCOME` | Rental / Residential rent | Yes after mapping | Confirm tenant/property mapping. |
| `Rs. 1,200 credited refund for UPI Ref 9019` | Credit | `REFUND` | Refunds & Reversals / Merchant refund | No | Link original debit; contra-expense. |
| `Rs. 4,500 office travel reimbursement claim EXP-41 credited` | Credit | `REIMBURSEMENT` | Reimbursements / Work travel | No | Link expense claim. |
| `UPI Rs. 5,000 received from AMIT@UPI` | Credit | `UNKNOWN_CREDIT` | None | No, until confirmed | Always review; do not infer gift. |
| `Rs. 2,00,000 personal loan amount disbursed by DEMO BANK` | Credit | `LOAN_RECEIVED` | Loan Received / Personal loan | No | Cash and liability increase. |
| `Rs. 15,000 own a/c transfer from XX7788` | Credit | `INTERNAL_TRANSFER` | None | No | Verify owned account and match opposite side. |
| `Rs. 3,50,000 credited by buyer for used car sale` | Credit | `ASSET_SALE` | Asset Sale Proceeds / Vehicle | No for principal; gain only if proven | Record asset reduction; cost basis needed. |
| `Rs. 350 card cashback credited for eligible spend Ref 9105` | Credit/card liability | `CREDIT_CARD_REWARD_CASHBACK` | None or linked recovery | No by default | Link qualifying expense; avoid both income and expense reduction. |

## 3. Special events and accounting examples

| Synthetic SMS pair or message | Event sequence | Expense/income result | Cash/asset/liability result |
|---|---|---|---|
| `Rs. 1,250 UPI paid to RAVI Ref X`; later `Rs. 1,250 received from own HDFC a/c Ref X` | Paired internal transfer if both accounts user-owned | No expense/income | Reduce source cash, increase destination cash; consolidated net zero. |
| `Card purchase Rs. 3,000 at DEMO SHOP Ref Y`; `Bank debit Rs. 25,000 card bill payment` | `CARD_PURCHASE` + `CREDIT_CARD_BILL_PAYMENT` | ₹3,000 expense once; bill payment no expense | Card liability increases on purchase, decreases on payment; bank cash falls on payment. |
| `Rs. 10,000 SIP debited to DEMO MF Folio` | Investment purchase | No expense | Cash down, investment asset up. |
| `Rs. 11,500 mutual fund redemption credited; cost basis Rs. 10,000` | Investment redemption | ₹1,500 gain income only if basis is reliable | Cash +₹11,500; investment asset −₹10,000; gain ₹1,500. |
| `Rs. 20,000 FD opened from XX1234` | FD creation | No expense | Liquid cash to FD asset. |
| `FD maturity Rs. 51,200; principal Rs. 50,000; interest Rs. 1,200` | FD maturity | ₹1,200 interest income | FD asset decreases, cash increases by total. |
| `Loan EMI Rs. 18,000; principal Rs. 14,500; interest Rs. 3,500` | Split loan repayment | ₹3,500 interest expense only | Cash decreases ₹18,000; loan liability decreases ₹14,500. |
| `Hotel deposit Rs. 10,000 refundable` then `deposit refund Rs. 10,000` | Deposit + return | No expense/income | Receivable then cash return; net asset converted. |
| `ATM withdrawal Rs. 5,000`; later manual cash purchase ₹650 | Cash transfer + separately recorded purchase | ₹650 expense only | Cash wallet falls for spend; withdrawal itself is not expense. |
| `UPI Rs. 500 failed`; `Rs. 500 reversal credited` | Failed + reversal | No expense/income | No net settled movement. |
| `Authorization Rs. 4,000 pending`; next day `posted Rs. 4,000` | Pending linked to posted event | Count posted event once | Pending excluded from settled; posted cash/card effects apply. |

## 4. Expected classifier output example

For `Rs. 750.00 spent at HPCL FUEL STATION, card XX1234, Ref 9012`, a complete output is:

```text
direction: DEBIT
eventType: PURCHASE
postingState: POSTED (only if the source confirms settled state)
expenseCategoryId: EXP.TRAVEL
expenseSubcategoryId: EXP.TRAVEL.FUEL
incomeCategoryId: null
accountToken: local-token-for-card-ending-1234
eventConfidence: 96 (illustrative, requires calibration)
categoryConfidence: 96 (illustrative, requires calibration)
reportTreatment: EXPENSE
reviewRequired: false only when verified fuel context and posted state pass gates
explanation: "The posted card debit names a fuel station and matches the fuel rule."
```

If the SMS says only `Rs. 750 spent at HPCL`, keep a review flag if the station also sells convenience goods or the purchase context is unknown. Do not overstate confidence.

## 5. Test-fixture requirements

Each example should have:

- Positive expected parse/event/category and reporting result.
- Negative near-match (e.g., `HPCL wallet top-up`, which is not fuel purchase).
- Contradiction fixture (e.g., same message also says `pending` or `reversed`).
- Duplicate fixture with another sender/alert for same reference.
- Manual-review outcome for missing/ambiguous evidence.
