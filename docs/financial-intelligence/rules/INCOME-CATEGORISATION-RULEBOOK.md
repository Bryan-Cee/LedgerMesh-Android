# ArthOne Income Categorisation Rulebook

**Status:** Design only; no application code is specified here.
**Currency convention:** INR amounts are positive integer paise; credit direction is separate from income meaning. All SMS examples are synthetic.
**Related documents:** [Expense rulebook](EXPENSE-CATEGORISATION-RULEBOOK.md), [special events](SPECIAL-FINANCIAL-EVENT-RULEBOOK.md), [cross-category matrix](CROSS-CATEGORY-DECISION-MATRIX.md), [rule engine](RULE-ENGINE-SPECIFICATION.md), [examples](CLASSIFICATION-EXAMPLES.md), [exceptions](EXCEPTION-AND-EDGE-CASES.md).

## 1. Income safety contract

An incoming bank credit is not automatically income. The classifier first detects refunds, reimbursements, internal transfers, loan proceeds, investment principal, asset-sale proceeds, reversals, and card rewards. Only confirmed genuine-income event types contribute to genuine-income reports.

Confidence policy is shared across documents: 95-100 can be provisionally automatic only after rule calibration and safety gates; 80-94 is review; below 80 is manual review; conflicts always require review. Unidentified person-to-person credits are always review-required regardless of score.

## 2. Income categories and rules

| Category ID / name | Definition and included transactions | Excluded transactions | Common source patterns and SMS cues | Classification, confidence, exceptions and review |
|---|---|---|---|---|
| `INC.SALARY` / Salary | Employer payroll for regular pay, arrears, bonus, pension when configured. | Reimbursement, loan, own-account credit, contractor invoice, refund. | Known employer/payroll account; `salary`, `payroll`, `arrears`, `bonus`, `wages`, `pension`. | Recurring cadence plus known employer and salary wording can classify. Split bonus/arrears when explicit. Unknown credit from employer name alone is review. 95+ only when identity and event both strong. |
| `INC.BUSINESS` / Business / Professional Income | Confirmed client payment, consulting fee, business sale/professional fee. | Loan, personal gift, own transfer, reimbursement, sale of personal asset, refund. | Known client/business account; `invoice`, `consulting fee`, `professional fee`, `client payment`. | Require a user-confirmed payer/business context or explicit invoice reference. Unknown UPI credit remains review. |
| `INC.INTEREST` / Interest Income | Interest posted on savings, FD, bond, or other interest-bearing account. | FD principal at maturity, loan principal received, investment redemption. | Bank sender; `interest credited`, `savings interest`, `FD interest`, `TDS`, interest advice. | Classify only the interest component. If one SMS gives principal plus interest, split only when amount is explicit; otherwise review and do not treat entire maturity credit as interest. |
| `INC.INVESTMENT` / Investment Income | Dividends, distributions, and evidenced realized gain portion. | Returned principal from mutual-fund/stock/bond redemption; transfer between investment accounts. | Depository/fund house; `dividend`, `distribution`, `capital gains`, `realised gain`. | Dividend/distribution wording can support genuine investment income. Redemption principal is an asset movement. Realized gain requires cost-basis data or explicit gain amount; otherwise review. |
| `INC.RENTAL` / Rental Income | Rent received for user's owned property. | Security-deposit return, property sale, own transfer, reimbursement. | Known tenant/property; `rent`, `monthly rent`, `lease payment`. | Require user-identified tenant/property or explicit rent purpose; recurrence alone does not prove income. 95+ only after tenant mapping and stable pattern. |
| `INC.REFUND` / Refunds & Reversals | Merchant refund, failed payment reversal, card/UPI reversal. | Salary, gift, cashback not related to a purchase, loan proceeds. | `refund`, `reversal`, `reversed`, `chargeback`, `failed transaction amount credited`. | Detect before ordinary income. Link to original debit by reference/account/amount. Treat as contra-expense, not genuine income. Unlinked credit stays review. |
| `INC.REIMBURSEMENT` / Reimbursements | Employer/insurer/other payer returns a previously incurred expense. | Salary, bonus, unrelated personal receipt, loan. | `reimbursement`, `expense claim`, `travel claim`, `medical claim`. | Link to original expense and show as recovery. It is not genuine income. If no original match, review and retain reimbursement event type rather than relabel as salary. |
| `INC.GIFT` / Gifts & Personal Receipts | Confirmed gift or personal support received. | Unknown P2P credit, loan, refund, salary, own-account transfer, reimbursement. | Named family/friend; `gift`, `birthday`, `personal transfer` (supporting only). | Person-to-person credit is never assumed to be a gift. Require user confirmation; classification can remain a non-income receipt if user does not know purpose. |
| `INC.LOAN` / Loan Received | Disbursed personal/home/vehicle/business loan principal. | Salary, grant, gift, investment redemption. | Bank/NBFC/lender; `loan disbursed`, `loan amount`, `sanction`, `disbursement`. | Detect as liability increase, not genuine income. Strong lender/account mapping may automate event type; user confirms account/loan relationship. |
| `INC.ASSET_SALE` / Asset Sale Proceeds | Cash proceeds from sale of vehicle/property/other owned asset. | Investment redemption principal, business sale revenue, refundable deposit return. | Buyer/dealer/escrow; `sale proceeds`, `vehicle sale`, `property sale`. | Record cash proceeds and reduce asset; proceeds are not all income. Realized gain is recognized only when cost basis is known. Unknown P2P credit is not an asset sale. |
| `INC.OTHER` / Other Income | Confirmed genuine income not represented above (for example prize/award, grant where applicable). | Any unclassified credit, own transfer, loan, refund, reimbursement. | Explicit source and purpose; no generic keyword fallback. | User-confirmed only in MVP. Unknown source remains review; never use as automatic catch-all. |

## 3. Subcategory dictionary

| Category ID | Suggested subcategory IDs / names |
|---|---|
| `INC.SALARY` | `INC.SALARY.REGULAR` Regular salary; `INC.SALARY.ARREARS` Salary arrears; `INC.SALARY.BONUS` Employer bonus; `INC.SALARY.PENSION` Pension |
| `INC.BUSINESS` | `INC.BUSINESS.CLIENT` Client payment; `INC.BUSINESS.CONSULTING` Consulting/professional fee; `INC.BUSINESS.SALES` Business sales |
| `INC.INTEREST` | `INC.INTEREST.SAVINGS` Savings interest; `INC.INTEREST.FD` Fixed-deposit interest; `INC.INTEREST.BOND` Bond/other interest |
| `INC.INVESTMENT` | `INC.INVESTMENT.DIVIDEND` Dividend; `INC.INVESTMENT.DISTRIBUTION` Fund distribution; `INC.INVESTMENT.GAIN` Realized gain |
| `INC.RENTAL` | `INC.RENTAL.RESIDENTIAL` Residential rent; `INC.RENTAL.COMMERCIAL` Commercial rent |
| `INC.REFUND` | `INC.REFUND.MERCHANT` Merchant refund; `INC.REFUND.REVERSAL` Bank/UPI/card reversal |
| `INC.REIMBURSEMENT` | `INC.REIMBURSEMENT.WORK_TRAVEL` Work travel; `INC.REIMBURSEMENT.MEDICAL` Medical; `INC.REIMBURSEMENT.OTHER` Other expense recovery |
| `INC.GIFT` | `INC.GIFT.PERSONAL` Personal gift; `INC.GIFT.FAMILY` Family support |
| `INC.LOAN` | `INC.LOAN.PERSONAL` Personal; `INC.LOAN.HOME` Home; `INC.LOAN.VEHICLE` Vehicle; `INC.LOAN.BUSINESS` Business |
| `INC.ASSET_SALE` | `INC.ASSET_SALE.VEHICLE` Vehicle; `INC.ASSET_SALE.PROPERTY` Property; `INC.ASSET_SALE.OTHER` Other asset |
| `INC.OTHER` | `INC.OTHER.CONFIRMED` Confirmed other income |

Subcategory choice does not override the reporting treatment. For example, `INC.LOAN.PERSONAL` is displayed under Loan Received but never contributes to genuine income.

## 4. Income decision matrix

| SMS / Credit Description | Detected Event | Income Category | Subcategory | Counts as Genuine Income? | Confidence | Reason |
|---|---|---|---|---|---|---|
| `Rs. 82,000 credited by DEMO EMPLOYER salary for Nov, UTR 1101` | Salary payroll | Salary | Regular salary | Yes | 97 candidate | Known employer plus explicit salary wording. |
| `Rs. 24,000 salary arrears credited by DEMO EMPLOYER, UTR 1102` | Salary arrears | Salary | Salary arrears | Yes | 96 candidate | Explicit arrears; do not merge into recurring monthly salary line without retaining subtype. |
| `Rs. 50,000 bonus credited by DEMO EMPLOYER, UTR 1103` | Employer bonus | Salary | Employer bonus | Yes | 96 candidate | Explicit bonus and employer. |
| `NEFT Rs. 35,000 received from CLIENT A invoice INV-77` | Client payment | Business / Professional Income | Client payment | Yes after payer mapping | 88 review | Business purpose is explicit but source/user business mapping should be confirmed. |
| `Rs. 1,250 interest credited to savings a/c` | Savings interest | Interest Income | Savings interest | Yes | 97 candidate | Explicit interest posting. |
| `FD maturity proceeds Rs. 1,05,700 (principal Rs. 1,00,000 + interest Rs. 5,700)` | FD maturity | Fixed Deposit Maturity + interest | FD interest | ₹5,700 only | 98 if split explicit | ₹1,00,000 principal is returned asset; only stated interest is genuine income. |
| `Dividend Rs. 480 credited by DEMO FUND, Ref 2201` | Dividend | Investment Income | Dividend | Yes | 96 candidate | Explicit distribution, not principal redemption. |
| `Mutual fund redemption proceeds Rs. 25,000 credited` | Investment redemption | Investment Redemption | None / gain only if known | No for principal | 74 review | Entire proceeds cannot be assumed gain; principal and cost basis unknown. |
| `Rs. 22,000 credited from TENANT for Nov rent` | Rental receipt | Rental Income | Residential rent | Yes after tenant mapping | 93 review | Explicit rent, confirm tenant/property association. |
| `Rs. 1,200 credited as refund for UPI Ref 7788` | Refund | Refunds & Reversals | Merchant refund | No | 98 if linked | Contra-expense, link original. |
| `Rs. 3,000 credited, failed UPI transaction reversal Ref 8877` | Reversal | Refunds & Reversals | Reversal | No | 98 if linked | Restores prior cash; do not count as income. |
| `Rs. 4,500 credited for office travel claim EXP-41` | Reimbursement | Reimbursements | Work travel | No | 90 review | Link to expense claim/original travel expense. |
| `Rs. 5,000 received from FAMILY MEMBER as gift` | Personal gift | Gifts & Personal Receipts | Family gift | Yes only after user confirmation | 83 review | Explicit gift language, but confirmation is required for P2P. |
| `Rs. 2,00,000 personal loan disbursed by DEMO BANK` | Loan disbursement | Loan Received | Personal loan | No | 97 event candidate | Cash inflow increases liability; not income. |
| `UPI Rs. 8,000 received from RAVI@UPI` | Unknown P2P credit | Review | None | No, until confirmed | 45 | Unknown personal transfer cannot be assumed gift/income. |
| `Own account transfer Rs. 15,000 credited from a/c XX1234` | Internal transfer | None | None | No | 95 only with owned-account match | Same user's money moving between accounts. |
| `Rs. 3,50,000 credited by buyer for used car sale` | Asset sale proceeds | Asset Sale Proceeds | Vehicle | Not full proceeds | 78 review | Reduce vehicle asset; gain requires cost basis. |

## 5. Salary, interest, investments, refunds, reimbursements and personal credits

### Salary

- Use sender identity, user-confirmed employer mapping, explicit payroll/salary terms, and recurring pattern as independent signals.
- Recurrence is supporting evidence, not proof: recurring reimbursement, rent, pension, or transfer can look monthly.
- Keep arrears and bonus separate when explicit; where not explicit, classify as salary only if the employer and payroll message are strong, else review.
- A salary-like credit from a new employer or unknown account requires confirmation.

### Interest and fixed-deposit maturity

- A credit containing `interest credited` is interest income only for the stated interest amount.
- At FD maturity, separate principal return from interest where the SMS states both. If it states a single maturity amount, preserve it as a maturity event and request a split; do not count the whole credit as interest.
- TDS/withholding may be a separate tax/charge event, not a reduction hidden in principal.

### Investment income

- Dividend/distribution is income when explicitly identified.
- Redemption proceeds are asset conversion, not income. If cost basis and proceeds exist, record principal returned and realized gain separately.
- If no cost basis exists, show redemption cash flow and investment asset reduction; leave taxable/realized gain unresolved.

### Refunds and reversals

- Refund detection precedes salary, gift, and other-income rules.
- Exact reference, original amount, account, merchant, and timeline strengthen a link.
- Partial refunds may link to one original transaction; cumulative refunds must not silently exceed the purchase amount.
- Report refund in its cash-receipt period as contra-expense by default; expose a linked-original view. It is never new genuine income.
- Failed transaction reversal restores funds or cancels an unposted event; avoid both counting the attempted debit and credit as separate expense/income.

### Reimbursements

- Reimbursement is a recovery of a previously recorded expense, not income.
- Link to expense report/original purchase when possible and preserve the original gross amount.
- If no matching expense exists, put the credit in review as an unmatched recovery; do not auto-promote it to salary or other income.

### Personal transfers

- Any unidentified person-to-person credit is review-required, even if the amount or timing appears familiar.
- Never infer “gift” from sender name, phone contact, or transfer recurrence alone.
- The user may confirm gift, family support, loan repayment, shared-cost reimbursement, sale, or another purpose; retain that correction's scope and provenance.

## 6. Incoming-credit guardrails

- `CREDIT` is a money direction only; it is not a genuine-income label.
- Internal transfers, loans, asset proceeds, redemptions, refunds, reimbursements, and cashback are explicitly excluded from genuine-income totals.
- Exact account ownership plus compatible paired movement is required before internal-transfer auto-linking.
- Merchant refunds and reversals are processed before income rules.
- If one SMS combines salary and reimbursement/bonus components, split only where amounts are explicit; otherwise use review.
- Do not classify interest from a principal amount or investment gain without evidence.
- The `Other Income` category is user-confirmed only; it is not a fallback for unknown credits.

## 7. Open decisions

1. Whether employer bonus is reported within Salary or as a separate top-level income source in dashboards.
2. Whether family support confirmed by the user is genuine income or a non-income transfer under local accounting/tax preferences.
3. How to represent proceeds from sale of personal assets when purchase cost is unavailable.
4. Whether reimbursements received without a known original expense remain off income reports indefinitely or can be explicitly confirmed as other income.
5. Whether a dividend with tax withholding appears gross and net as separate postings when only net credit SMS is available.
