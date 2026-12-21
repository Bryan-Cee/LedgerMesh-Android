# ArthOne Expense Categorisation Rulebook

**Status:** Design only; no application code is specified here.
**Currency convention:** Store INR as integer paise. SMS examples are synthetic.
**Related documents:** [Income rulebook](INCOME-CATEGORISATION-RULEBOOK.md), [special events](SPECIAL-FINANCIAL-EVENT-RULEBOOK.md), [cross-category matrix](CROSS-CATEGORY-DECISION-MATRIX.md), [rule engine](RULE-ENGINE-SPECIFICATION.md), [examples](CLASSIFICATION-EXAMPLES.md), [exceptions](EXCEPTION-AND-EDGE-CASES.md).

## 1. Purpose and safety contract

Expense categorisation answers **what was purchased or consumed**, not merely whether an account was debited. A debit becomes an expense only after event classification rules exclude transfers, card settlements, investment principal, loan principal, refundable deposits, cash withdrawals, failed transactions, and pending holds.

The rulebook assigns an expense category only when:

1. The posting is settled or otherwise explicitly treated as posted.
2. Direction is confidently `DEBIT`.
3. Event type is `PURCHASE`, `SERVICE_PAYMENT`, `BANK_CHARGE`, `LOAN_INTEREST`, or another explicitly expense-bearing type.
4. No special-event or duplicate rule vetoes expense classification.
5. Evidence supports the selected leaf category, not just a plausible merchant guess.

Initial confidence policy: `95-100` may be provisionally automatic only after calibration and all category safety gates pass; `80-94` is a reviewable suggestion; below `80` remains unclassified and requires review. Conflicts always require review. Merchant-only evidence for a multi-purpose merchant is capped below automatic confidence.

## 2. Category IDs and detailed subcategory rules

IDs are stable machine identifiers. Display labels may be translated or renamed; historical transactions retain the ID and the label/version used at classification time.

### 2.1 House (`EXP.HOUSE`)

**Definition:** Costs of occupying, maintaining, or legally holding the user's home. Home purchase principal and mortgage principal are asset/liability movements, not expenses.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.HOUSE.RENT` / Rent | Recurring residential rent. Excludes refundable deposit, mortgage principal, family transfer, or an unexplained landlord transfer. | Landlord/verified property manager; `rent`, `monthly rent`, `lease`, `house rent`. | Require explicit rent wording or a user-confirmed recurring landlord rule with stable account/counterparty and recurrence. 95+ only for explicit/confirmed pattern; otherwise review. A recurring payment alone is not proof of rent. |
| `EXP.HOUSE.MORTGAGE_INTEREST` / Mortgage interest | Interest portion of a home-loan installment. Excludes principal portion. | Bank/NBFC loan servicing; `home loan interest`, `interest component`, `EMI interest`. | Require an explicit interest amount/component or a verified lender statement pattern. If SMS gives only an EMI total, classify as `LOAN_REPAYMENT_UNSPLIT` and review; never count the full EMI as expense. |
| `EXP.HOUSE.REPAIRS` / Home repairs | Repairs and maintenance labor/materials for the dwelling. Excludes movable household purchases unless clearly repair materials. | Plumber, electrician, carpenter, repair contractor; `repair`, `service visit`, `maintenance`. | Require description, user rule, or sufficiently specific service. Generic hardware-store spend is review. |
| `EXP.HOUSE.PROPERTY_FEES` / Property fees | Nonrefundable property/municipal maintenance or association charges. Excludes refundable security deposits and property acquisition. | Housing society, property manager, municipal body; `maintenance charges`, `society charges`, `property tax`. | Require explicit charge type. Property tax may use `EXP.UTILITIES.MUNICIPAL` if configured there; keep one canonical mapping and do not duplicate. Review ambiguous society transfers. |

### 2.2 Grocery (`EXP.GROCERY`)

**Definition:** Food and ingredients intended for household preparation/consumption. Grocery retailer identity alone does not establish basket contents.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.GROCERY.PRODUCE` / Fresh produce | Vegetables, fruit, herbs. Excludes flowers, meals, and personal-care items. | Vegetable/fruit vendors, produce delivery; `vegetables`, `fruits`, `sabzi`, `produce`. | Require item-level/order text or confirmed user rule. A general market transfer is not enough for 95+. |
| `EXP.GROCERY.DAIRY_BAKERY` / Dairy and bakery | Milk, curd, eggs, bread, bakery staples. Excludes café meals and restaurant orders. | Dairy subscription, bakery, milk delivery; `milk`, `dairy`, `bread`, `bakery`. | Exact item/subscription context preferred. Bakery merchant without item detail can be Personal/Food; review if unclear. |
| `EXP.GROCERY.STAPLES` / Pantry staples | Rice, flour, pulses, oil, spices, packaged ingredients. Excludes cleaning products and household equipment. | Grocery shop, supermarket; `rice`, `atta`, `dal`, `oil`, `grocery order`. | Require item-level cue or a user-confirmed grocery-basket rule. Mixed baskets may use the parent Grocery category rather than guessing a subcategory. |
| `EXP.GROCERY.PROTEIN` / Meat and pantry protein | Meat, fish, poultry, pulses, packaged protein foods. Excludes restaurant meals. | Butcher, fish vendor, grocery delivery; `chicken`, `fish`, `meat`, `protein`. | Specific item wording is needed for automatic leaf assignment. Merchant-only evidence may support a review candidate only. |

**Retailer rule:** Blinkit, Zepto, BigBasket, DMart, supermarket, kirana, and grocery-app names are merchant evidence, not sufficient category evidence. If SMS gives only a total and the user has not created a basket-specific rule, use `EXP.GROCERY` as a candidate at most and request review; do not infer Grocery versus Household from the brand.

### 2.3 Household (`EXP.HOUSEHOLD`)

**Definition:** Non-food goods and consumables used to operate or maintain a household. Excludes rent, utility service, groceries, and durable asset purchases above any user-defined threshold.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.HOUSEHOLD.CLEANING` / Cleaning supplies | Detergent, cleaners, disinfectant, garbage bags. Excludes cleaning service labor (House repairs/maintenance or Personal service per user policy). | Home-care retailer, supermarket; `detergent`, `cleaner`, `household cleaning`. | Require item description or user mapping. Mixed grocery/cleaning cart can use Household only if item share is known; otherwise review or parent-level split unavailable. |
| `EXP.HOUSEHOLD.KITCHENWARE` / Kitchenware | Utensils, cookware, storage containers. Excludes groceries and major appliances recorded as assets. | Kitchen store, department store; `utensil`, `cookware`, `kitchenware`. | Item detail needed. High-value appliance defaults to review for asset-versus-expense decision. |
| `EXP.HOUSEHOLD.CONSUMABLES` / Home consumables | Tissue, foil, batteries, light bulbs, basic home supplies. Excludes food and utilities. | Convenience, home-supply retailer; `home supplies`, `household items`. | Explicit item/order description or user-confirmed merchant-context rule; generic marketplace purchase requires review. |
| `EXP.HOUSEHOLD.HOME_GOODS` / Small home goods | Low-value décor and small home items consumed/used in home. Excludes furniture/equipment that may be an asset. | Home décor, home goods; `home decor`, `storage`, `small home item`. | Apply user-configured capitalization threshold, if any; otherwise high-value/unclear durable goods go to review. |

### 2.4 Utilities (`EXP.UTILITIES`)

**Definition:** Recurring or usage-based essential services supplied to a residence. Excludes device purchases, refundable utility deposits, and financing/loan repayments.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.UTILITIES.ELECTRICITY` / Electricity | Electricity consumption bill. Excludes refundable connection deposit. | DISCOM/provider; `electricity bill`, `power bill`, `kWh`, provider identity. | Require bill/consumer-number pattern or user-confirmed provider. Electricity provider sender alone plus a debit is not enough if message is an account alert. |
| `EXP.UTILITIES.WATER` / Water | Water supply/sewer usage bill. | Water board/municipality; `water bill`, `water charges`, `sewerage`. | Explicit utility bill evidence; municipal tax is `MUNICIPAL`. |
| `EXP.UTILITIES.PIPED_GAS` / Piped gas | Household gas usage/service bill. Excludes LPG cylinder purchase unless user elects utilities. | Gas utility; `gas bill`, `piped gas`, `PNG`, consumer number. | Explicit bill required. LPG cylinder purchase may be `Household` or Utilities by user policy; do not classify by amount alone. |
| `EXP.UTILITIES.TELECOM` / Internet and mobile | Broadband, mobile plan, landline, data service. Excludes phone/device purchase and streaming subscription. | Telecom operator/ISP; `broadband bill`, `mobile recharge`, `postpaid bill`, `internet`. | Match known service-provider billing patterns. Recharge vouchers with unknown product go to review. |
| `EXP.UTILITIES.MUNICIPAL` / Municipal services | Nonrefundable property/municipal service tax or fee. Excludes fines, refundable deposits, and property purchase. | Municipal corporation, water/sewer authority; `property tax`, `municipal tax`, `waste fee`. | Require named fee; fines should be a separate user-selected expense policy or review. |

### 2.5 Personal (`EXP.PERSONAL`)

**Definition:** Individual discretionary/non-household costs that are neither a restaurant dining event nor a more specific root category. Contains the requested five subcategories.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.PERSONAL.FOOD` / Food | Personal snacks, café/takeaway, food delivery when context is an individual meal. Excludes full-service dining explicitly identified as restaurant experience; groceries/ingredients. | Café, bakery snack, Swiggy/Zomato order; `takeaway`, `snack`, `cafe order`, `food order`. | App/merchant alone is insufficient. Item/order description, explicit takeaway/café context, or user-confirmed rule is needed for auto category. Otherwise suggest Personal/Food or Dining for review. |
| `EXP.PERSONAL.SHOPPING` / Shopping | Personal apparel, accessories, cosmetics, and ordinary personal goods. Excludes grocery, family/child goods, household items, work reimbursement, and investment assets. | Clothing/fashion/personal retailer; `apparel`, `clothing`, `fashion`, order item. | Require goods/purpose evidence. Amazon/Flipkart/marketplace alone must not auto-classify. |
| `EXP.PERSONAL.ENTERTAINMENT` / Entertainment | One-off leisure tickets, games, events, and recreational activity. Excludes recurring subscriptions (Subscriptions) and travel transport. | Cinema, event ticketing, gaming venue; `movie ticket`, `concert`, `event ticket`. | Explicit ticket/event evidence; recurring plan goes to Subscriptions. |
| `EXP.PERSONAL.CARE` / Personal Care | Grooming, salon, personal hygiene, nonmedical cosmetics. Excludes medical treatment and pharmacy prescriptions. | Salon, barber, spa, grooming; `salon`, `haircut`, `grooming`, `personal care`. | Merchant-only salon signal can be high only if merchant identity is reliable and no spa/health ambiguity; otherwise review. |
| `EXP.PERSONAL.OTHER` / Other Personal | Confirmed personal-purpose expense not fitting another category. Excludes unknown UPI transfer, P2P, and unexplained debit. | User-described individual purchase/service. | Never use as silent fallback. Require user confirmation or explicit rule; unknown transaction remains Unclassified. |

### 2.6 Family (`EXP.FAMILY`)

**Definition:** Spending explicitly for a dependent or shared family obligation, not simply a payment to a relative.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.FAMILY.CHILDCARE` / Childcare | Daycare, babysitting, child supervision. Excludes school tuition (Education). | Daycare, childcare provider; `daycare`, `childcare`, `babysitting`. | Require service purpose or confirmed provider mapping. A transfer to a person is not enough. |
| `EXP.FAMILY.DEPENDENT_CARE` / Dependent care | Elder/disability care services explicitly for a dependent. Excludes clinical treatment (Health). | Care provider, assisted living service; `care service`, `home nursing`, `elder care`. | Require evidence of care service; person-to-person payments need review. |
| `EXP.FAMILY.SUPPORT` / Family support | Confirmed recurring household support sent to a family member. Excludes loan repayments, reimbursements, gifts, and unknown P2P transfer. | User-confirmed recipient/account; `family support` if stated. | User must identify recipient and purpose. Default event is transfer, not expense, until purpose is confirmed. |
| `EXP.FAMILY.ACTIVITIES` / Family activities | Family leisure or shared activities. Excludes Dining, Travel, and children's education unless user requests this roll-up. | Family attraction, park, recreation provider. | Use explicit event context; otherwise classify to precise child category or review. |

### 2.7 Health (`EXP.HEALTH`)

**Definition:** Medical care and health protection. Excludes nonmedical cosmetics, gym membership unless user chooses Health, and investment/insurance savings products.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.HEALTH.PHARMACY` / Pharmacy | Medicines, prescriptions, medical supplies. Excludes beauty products, groceries, and health insurance premiums. | Pharmacy/chemist, MedPlus, Netmeds, PharmEasy; `medicine`, `pharmacy`, prescription. | Pharmacy merchant plus purchase descriptor can qualify. Mixed pharmacy basket or marketplace order requires review if purpose unknown. |
| `EXP.HEALTH.CLINIC_DENTAL` / Clinic and dental | Doctor consultation, diagnostics, dental, outpatient treatment. | Clinic, dentist, diagnostic lab; `consultation`, `lab test`, `dental`, `doctor`. | Require explicit service/provider evidence. Review cosmetic dentistry/spa ambiguity. |
| `EXP.HEALTH.HOSPITAL` / Hospital | Hospital care, surgery, emergency treatment. | Hospital/health network; `hospital`, `admission`, `treatment`. | Must be a settled payment, not refundable deposit/insurance preauthorization. |
| `EXP.HEALTH.INSURANCE` / Health insurance | Non-savings medical insurance premium. Excludes investment-linked insurance and refundable premium. | Insurer; `health insurance premium`, policy ID. | Require policy/product type. Unknown insurance premium requires review, not automatic expense. |

### 2.8 Education (`EXP.EDUCATION`)

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.EDUCATION.FEES` / School fees | School/college tuition or mandatory fee. Excludes education loan principal, refundable admission deposit, and scholarship received. | School/college; `tuition fee`, `school fee`, `semester fee`. | Require named institution or explicit fee description. Unknown transfer to student/relative requires review. |
| `EXP.EDUCATION.BOOKS` / Books and supplies | Textbooks, stationery, required learning supplies. | Bookstore, stationery, institution portal; `textbook`, `stationery`, `school supplies`. | Item evidence required when marketplace merchant is generic. |
| `EXP.EDUCATION.TUITION` / Tuition | Tutor, coaching, lessons. Excludes course platform subscription unless ongoing access. | Tutor/coaching provider; `tuition`, `coaching`, `lesson fee`. | Require course/service context or confirmed provider. P2P tutor payments require user mapping. |
| `EXP.EDUCATION.COURSES` / Courses | One-time course or exam registration. Excludes recurring software/digital subscription. | Learning platform, exam body; `course fee`, `exam registration`, `certification`. | Explicit course/exam description. Loan funding is not an expense reclassification. |

### 2.9 Travel & Transport (`EXP.TRAVEL`)

**Definition:** Movement of people and trip-related lodging. Excludes vehicle purchase/loan principal, cash transferred to travel wallet, and business costs pending reimbursement policy.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.TRAVEL.FUEL` / Fuel | Petrol, diesel, EV charging and vehicle fuel. | Fuel station, IndianOil, BPCL, HPCL, EV charging; `petrol`, `diesel`, `fuel`, `charging`. | Require explicit fuel merchant/MCC or description and a posted debit. A fuel-station merchant is strong evidence; mixed convenience-store purchases require review. |
| `EXP.TRAVEL.RIDE` / Taxi and ride-hailing | Cab/auto/ride-hailing fare. | Uber, Ola, Rapido, taxi; `trip`, `ride`, `fare`, `cab`. | Completed trip charge is expense. Wallet load, cancellation fee, or pending hold follows separate event rules. |
| `EXP.TRAVEL.LOCAL_TRANSIT` / Public transit | Metro, bus, local train, transit pass. | Metro/transit operator; `metro`, `bus pass`, `transit`. | Fare/pass evidence required; transit card top-up may be a stored-value transfer until spent, based on system support. |
| `EXP.TRAVEL.INTERCITY` / Rail and air | Train/flight/bus ticket and booking fees. | IRCTC, airline, bus operator; `PNR`, `ticket`, `train`, `flight`. | Refundable ticket booking is an expense only when posted; later cancellation refund links to original. |
| `EXP.TRAVEL.PARKING` / Parking and tolls | Parking, FASTag toll, road toll. | Parking operator, FASTag; `toll`, `FASTag`, `parking`. | Deduplicate issuer alert and FASTag alert by exact reference. Toll-wallet top-up is a transfer until toll is charged. |
| `EXP.TRAVEL.LODGING` / Lodging | Hotel/hostel accommodation. | Hotel, booking service; `hotel`, `stay`, `booking`. | Require lodging description. Refundable hotel deposit is a receivable until settled/forfeited. |

### 2.10 Dining (`EXP.DINING`)

**Definition:** Full-service restaurant meals, catering, and explicitly identified dining experiences. This is separate from quick café/takeaway under Personal/Food.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.DINING.RESTAURANT` / Restaurant | Dine-in/full-service restaurant meal. Excludes ingredients/groceries and explicitly personal snack/takeaway if user prefers Personal/Food. | Restaurant, hotel restaurant; `restaurant`, `dine-in`, table/bill. | Explicit restaurant bill or user rule. Restaurant brand alone can be ambiguous; route to review if it also offers grocery/catering. |
| `EXP.DINING.CATERING` / Catering | Meal service for an event/household gathering. Excludes groceries bought for self-cooking. | Caterer, event meal provider; `catering`, `meal package`. | Explicit catering/event context required. |
| `EXP.DINING.EXPERIENCE` / Dining experience | Special dining event/tasting/club dining. | Event restaurant, dining venue; `dining experience`, `tasting menu`. | User may choose this leaf; default to Restaurant if ordinary dining. |

### 2.11 Subscriptions (`EXP.SUBSCRIPTIONS`)

**Definition:** Recurring or time-bound access/service plans. Excludes one-time entertainment tickets, internet/mobile utilities, and finance/insurance products.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.SUBS.STREAMING` / Streaming | Video/music subscription. | Netflix, Spotify, Hotstar; `subscription`, `monthly plan`, renewal. | Require recurring plan or explicit subscription wording; one-time movie ticket is Entertainment. |
| `EXP.SUBS.SOFTWARE` / Software | Apps, cloud storage, productivity software. | SaaS/app store; `renewal`, `annual plan`, software plan. | Distinguish business expense/reimbursement from personal subscription; review if ownership unclear. |
| `EXP.SUBS.MEMBERSHIP` / Memberships | Gym, club, organization, or service membership. | Gym/club; `membership`, `renewal`. | Gym may be Health/Personal by user policy; this taxonomy places recurring access here unless user maps otherwise. |
| `EXP.SUBS.NEWS` / News and digital services | News, publications, digital content access. | Publisher, digital platform; `subscription`, `renewal`, `digital access`. | Require recurring access evidence. |

### 2.12 Miscellaneous (`EXP.MISC`)

**Definition:** Confirmed expense that does not fit the named categories. It is not a bucket for unresolved debit direction or unknown transfer purpose.

| Subcategory ID / name | Definition, included / excluded transactions | Common merchant types and cues | Rule, confidence, exception and review conditions |
|---|---|---|---|
| `EXP.MISC.BANK_CHARGE` / Bank charges | Account maintenance, service, cheque, and non-ATM bank fees. | Bank sender; `service charge`, `annual fee`, `bank charges`. | Identify explicit fee event; bank charge is expense-bearing special event, not generic debit. |
| `EXP.MISC.GOVERNMENT_FEE` / Government fees | Confirmed nonrefundable government/admin fee. | Government portal/agency; `application fee`, named fee. | Fines/taxes require explicit configured mapping; refundable deposits are not expenses. |
| `EXP.MISC.CONFIRMED_OTHER` / Other confirmed expense | User-confirmed expense that has no more specific leaf. | Any merchant only after purpose confirmation. | Never automatically assign from unknown merchant or generic `debited` SMS. |

## 3. Shared debit and purchase patterns

| Pattern family | Direction/event gate | Category evidence | Expected output |
|---|---|---|---|
| UPI `paid/sent to …` | Debit candidate; event still unresolved | A specific order/merchant purpose must be present | Unknown recipient -> review; never infer expense solely from `sent` |
| Debit card `spent at …` | Debit; pending vs posted must be parsed | Merchant descriptor, MCC if available, item/order or user rule | Purchase candidate; merchant-only multipurpose retailer -> review |
| Credit card `purchase/charged at …` | Card-side debit/pending event | Same purchase-purpose rules as debit card | Expense once when posted; pending is excluded from settled expense |
| Bank transfer `transferred to …` | Debit candidate | Owned-account match or explicit payment purpose | Internal transfer if own account; otherwise unknown debit/review |
| Wallet payment | Wallet debit | Merchant and purchase purpose | Expense only when spent; wallet load is neutral transfer |
| Cash withdrawal | Bank debit | ATM/cash withdrawal signal | `CASH_WITHDRAWAL`; never expense until individual cash use is evidenced |
| Generic bank debit | Direction only | No category evidence | `UNKNOWN_DEBIT`; review |

## 4. Merchant rules

| Merchant/source | Safe rule | Unsafe shortcut and required fallback |
|---|---|---|
| Blinkit / Zepto / BigBasket | Order item data: food ingredients -> Grocery; cleaning/kitchen goods -> Household; ready meal -> Personal/Food or Dining by context. | Brand alone does not distinguish basket type. Use parent-level candidate or review. |
| Swiggy / Zomato | Item/order says groceries -> Grocery; prepared meal/takeaway -> Personal/Food; explicit full-service dine-in bill -> Dining. | Delivery-app merchant alone does not prove Grocery vs Food vs Dining. |
| Amazon / Flipkart | Use item descriptor, category/MCC if reliable, or transaction-specific user rule. | Never map all marketplace debits to Shopping. Mixed orders can require manual split/review. |
| Uber / Ola / Rapido | Completed ride fare -> Travel & Transport / Taxi and ride-hailing. | Wallet top-up, cancellation, refund, or pending hold uses special event rules. |
| Petrol pump / EV charger | Explicit fuel/charge posting -> Travel & Transport / Fuel. | Convenience-store goods at pump require review if transaction purpose differs. |
| Restaurant | Explicit dining bill -> Dining / Restaurant. | Cafe/takeaway can be Personal/Food. Merchant identity alone is insufficient. |
| Pharmacy | Explicit prescription/medicine -> Health / Pharmacy. | Cosmetics, groceries, or marketplace pharmacy order require item context. |
| Electricity provider | Explicit bill payment -> Utilities / Electricity. | Provider SMS may be bill reminder or account alert, not a debit. Require a posted payment. |
| Recurring digital merchant | Explicit renewal/plan -> Subscriptions leaf. | Same brand can have one-time purchase and subscription; use message terms/recurrence, not name alone. |

## 5. Confidence, review, and non-expense guardrails

- **95–100:** Provisional automatic category only if event, direction, posting state, and category evidence each pass and there is no conflict. Examples: explicit petrol-station posted purchase; exact known utility-bill payment; explicit school-fee debit.
- **80–94:** Suggest a category and show the reason; require review before final confirmation for high-impact/ambiguous merchants.
- **Below 80:** Leave category null and route to review.
- **Always review regardless of numeric score:** unknown P2P recipient; merchant-only marketplace; unknown bank transfer; mixed basket; unclear card settlement; ambiguous loan/investment/deposit; contradictory debit/credit or failed/pending status.
- **Never expense by direction alone:** all transfers, credit-card bill payments, cash withdrawals, wallet loads, investment purchases, loan principal, deposits, failed transactions, reversals, and duplicates are handled by event rules first.
- `Miscellaneous / Other confirmed expense` is user-confirmed only. `Unclassified` is a state, not an expense category.

## 6. Expense decision matrix

All amounts and SMS strings are synthetic. Confidence is a policy band, not a claim of measured production accuracy. Confidence must be calibrated on reviewed fixtures before automatic rules are enabled.

| SMS / Transaction Description | Detected Event | Category | Subcategory | Confidence | Reason |
|---|---|---|---|---|---|
| `Rs. 750.00 spent at HPCL FUEL STATION, card XX1234, Ref 9012` | Posted purchase | Travel & Transport | Fuel | 95 candidate | Explicit fuel-station descriptor and settled debit; verify not a convenience-store basket. |
| `UPI Rs. 1,250 paid to RAVI@UPI Ref 8012` | Unknown UPI debit | Unclassified | None | 55 | No purchase purpose; `sent` is not proof of expense. |
| `UPI Rs. 320 paid to Cafe Demo - takeaway Ref 8112` | Purchase | Personal | Food | 90 review | Takeaway evidence is present but cafe order may still be ambiguous; review unless user rule calibrated. |
| `Card purchase Rs. 1,800 at DEMO RESTAURANT Ref 1234` | Card purchase | Dining | Restaurant | 90 review | Restaurant descriptor supports dining; posted/settled state still must be checked. |
| `Rs. 3,500 debited for electricity bill, BESCOM consumer XX, Ref 2234` | Utility bill payment | Utilities | Electricity | 98 candidate | Explicit named electricity bill and debit. |
| `Rs. 980 paid to BIGBASKET for vegetables, milk and rice, Ref 3344` | Purchase | Grocery | Pantry / basket-level Grocery | 96 candidate | Explicit food ingredients; if order includes non-food goods, split only when line-item amounts are available. |
| `Rs. 640 paid to Blinkit Ref 4455` | Purchase candidate | Unclassified | None | 60 | Merchant does not reveal grocery vs household vs prepared food. |
| `Rs. 799 monthly Netflix plan renewed` | Subscription | Subscriptions | Streaming | 97 candidate | Explicit recurring plan/renewal and debit. |
| `Rs. 2,400 paid to City Hospital for consultation` | Medical service | Health | Hospital or Clinic and dental | 82 review | Named hospital but exact service/subcategory is unclear; event can be health expense. |
| `Rs. 18,000 transferred to own account XX8899` | Transfer candidate | None | None | 92 review | Own-account target must be registered and match; no expense/income category. |
| `ATM cash withdrawal Rs. 5,000` | Cash withdrawal | None | None | 99 event / no expense | Move bank cash to cash wallet; await evidence of actual cash spending. |
| `Card XX1234 payment Rs. 24,500 from savings account` | Credit-card bill payment | None | None | 96 if card account matched | Liability settlement, not another purchase expense. |
| `Rs. 1,200 failed; amount will be reversed` | Failed/pending | None | None | 99 event / no expense | No settled purchase until a completed posting appears. |
| `Rs. 410 credited as refund for Ref 7788` | Refund | Refunds & Reversals | Merchant refund | 98 if linked | Contra-expense linked to original; not genuine income. |
| `Rs. 15,000 debited for mutual fund SIP` | Investment purchase | None | None | 90 review | Asset movement, not expense; confirm investment account/folio. |

## 7. Category rule record contract

Each expense leaf rule follows the shared schema in [RULE-ENGINE-SPECIFICATION.md](RULE-ENGINE-SPECIFICATION.md). At minimum, the rule must identify direction `DEBIT`, event allow-list, positive/negative evidence, category leaf, priority, confidence, explanation, review gate, and source/effective version.

Category selection is subordinate to event selection. A rule for `EXP.TRAVEL.FUEL` cannot run if event type is `INTERNAL_TRANSFER`, `CARD_BILL_PAYMENT`, `CASH_WITHDRAWAL`, `FAILED`, `REFUND`, or unresolved.

## 8. Open design decisions

1. **Fuel taxonomy conflict:** this requested taxonomy places Fuel under Travel & Transport, while the current demo implementation places it under Personal. Confirm the parent category before implementation; this rulebook follows the newly requested Travel & Transport taxonomy.
2. **Automation versus confirmation:** the requested 95-100 confidence band permits provisional automatic classification after calibration, while an earlier product preference required user confirmation. Recommended MVP default: keep automatic classification disabled until the user explicitly enables it and the rule slice passes calibration; suggestions remain reviewable.
3. Whether café/takeaway should default to Personal/Food or Dining for particular user preferences.
4. How mixed grocery/household baskets are handled when SMS exposes only one total. MVP recommendation: do not infer item split; review or use user-selected parent category.
5. Whether recurring rent/utility heuristics may become automatic only after the user confirms the first matching pattern.
6. Whether expensive durable goods need asset treatment in MVP or simply manual review.
7. Whether cashback reduces the original expense, appears as a separate rewards line, or both in different reports (never both in the same expense total).
