package com.example.arthone.ingestion.sms

import com.example.arthone.data.db.entity.ObservationEntity
import com.example.arthone.domain.model.SourceType
import com.example.arthone.domain.model.TransactionDirection
import com.example.arthone.domain.usecase.FingerprintGenerator
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A raw SMS message to be parsed into an [ObservationEntity].
 *
 * @property id Device-local SMS `_ID` from the content provider.
 * @property sender The SMS `address` field (e.g. "MPESA", "+254...").
 * @property body Full text of the SMS message.
 * @property dateMillis Epoch milliseconds when the SMS was received.
 */
data class SmsMessage(
    val id: Long,
    val sender: String,
    val body: String,
    val dateMillis: Long
)

/**
 * Result of attempting to parse a single [SmsMessage].
 *
 * Exactly one of [observation] or [error] will be non-null. When parsing
 * succeeds, [matchedProfile] and [matchedPattern] identify which profile
 * and pattern produced the result.
 */
data class SmsParseResult(
    val observation: ObservationEntity?,
    val matchedProfile: String?,
    val matchedPattern: String?,
    val error: String? = null,
    val extractedFields: SmsExtractedFields?,
    val disposition: SmsParseDisposition
)

data class SmsExtractedFields(
    val amountMinor: Long?,
    val currency: String?,
    val direction: TransactionDirection?,
    val reference: String?,
    val rawCounterparty: String?,
    val normalizedMerchant: String?
)

enum class SmsParseDisposition {
    POSTED_TRANSACTION,
    PENDING_TRANSACTION,
    FAILED_PAYMENT,
    NON_FINANCIAL,
    UNMATCHED
}

/**
 * Parses SMS messages into [ObservationEntity] records by matching the
 * sender address and body against a prioritised list of [SenderProfile]s.
 *
 * Sender-matched profiles are tried in priority order, followed by content-only
 * profiles, until one successfully parses the message.
 *
 * Thread-safe: the [profiles] list is replaced atomically via [updateProfiles].
 */
@Singleton
class SmsParser @Inject constructor(
    private val fingerprintGenerator: FingerprintGenerator
) {

    @Volatile
    private var profiles: List<SenderProfile> = DefaultProfiles.getAll()

    /**
     * Replace the active profile list. Profiles are re-sorted by priority
     * descending so that higher-priority profiles are checked first.
     */
    fun updateProfiles(newProfiles: List<SenderProfile>) {
        profiles = newProfiles.sortedByDescending { it.priority }
    }

    /**
     * Attempt to parse a single SMS message into an [ObservationEntity].
     *
     * @param sms The raw SMS to parse.
     * @param importSessionId The import session this observation belongs to.
     * @return A [SmsParseResult] with either a parsed observation or an error message.
     */
    fun parse(sms: SmsMessage, importSessionId: String): SmsParseResult {
        val activeProfiles = profiles.filter { it.enabled }.sortedByDescending { it.priority }
        parsePendingCardAuthorization(sms, activeProfiles)?.let { return it }
        parseFailedPayment(sms, activeProfiles)?.let { return it }

        val senderMatchedProfiles = activeProfiles
            .filter { it.senderAddresses.isNotEmpty() }
            .filter { profile ->
                profile.senderAddresses.any { addr ->
                    sms.sender.equals(addr, ignoreCase = true) ||
                        sms.sender.contains(addr, ignoreCase = true)
                }
            }

        var lastFailure: SmsParseResult? = null
        for (profile in senderMatchedProfiles) {
            val result = tryParseWithProfile(sms, profile, importSessionId)
            if (result.observation != null) return result
            lastFailure = result
        }

        val genericProfiles = activeProfiles
            .filter { it.senderAddresses.isEmpty() }
            .filter { profile ->
                profile.patterns.any { pattern ->
                    Regex(pattern.regex, RegexOption.IGNORE_CASE).containsMatchIn(sms.body)
                }
            }

        for (profile in genericProfiles) {
            val result = tryParseWithProfile(sms, profile, importSessionId)
            if (result.observation != null) return result
            lastFailure = result
        }

        parseNonFinancialMessage(sms, lastFailure)?.let { return it }

        return lastFailure ?: SmsParseResult(
            observation = null,
            matchedProfile = null,
            matchedPattern = null,
            error = "No matching profile for sender: ${sms.sender}",
            extractedFields = null,
            disposition = SmsParseDisposition.UNMATCHED
        )
    }

    private fun parsePendingCardAuthorization(
        sms: SmsMessage,
        activeProfiles: List<SenderProfile>
    ): SmsParseResult? {
        val match = PENDING_CARD_PATTERN.find(sms.body) ?: return null
        val amount = parseAmount(match.groupValues[1], MINOR_UNIT_MULTIPLIER)
        if (amount == 0L) return null

        val profile = matchingProfile(sms.sender, activeProfiles)
        val rawCounterparty = match.groupValues[2].trim().ifBlank { null }
        return SmsParseResult(
            observation = null,
            matchedProfile = profile?.id,
            matchedPattern = "pending_card_authorization",
            extractedFields = SmsExtractedFields(
                amountMinor = amount,
                currency = profile?.currency ?: "INR",
                direction = TransactionDirection.DEBIT,
                reference = null,
                rawCounterparty = rawCounterparty,
                normalizedMerchant = normalizeMerchant(rawCounterparty)
            ),
            disposition = SmsParseDisposition.PENDING_TRANSACTION
        )
    }

    private fun parseFailedPayment(
        sms: SmsMessage,
        activeProfiles: List<SenderProfile>
    ): SmsParseResult? {
        if (!FAILED_WITH_NO_DEBIT_PATTERN.containsMatchIn(sms.body)) return null
        val counterparty = FAILED_MERCHANT_PATTERN.find(sms.body)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.ifBlank { null }
        val normalizedMerchant = normalizeMerchant(counterparty)
        val profile = matchingProfile(sms.sender, activeProfiles)
        return SmsParseResult(
            observation = null,
            matchedProfile = profile?.id,
            matchedPattern = "failed_payment_no_debit",
            extractedFields = SmsExtractedFields(
                amountMinor = null,
                currency = null,
                direction = null,
                reference = null,
                rawCounterparty = counterparty,
                normalizedMerchant = normalizedMerchant
            ),
            disposition = SmsParseDisposition.FAILED_PAYMENT
        )
    }

    private fun parseNonFinancialMessage(
        sms: SmsMessage,
        lastFailure: SmsParseResult?
    ): SmsParseResult? {
        val hasTransactionAmount = MONEY_AMOUNT_PATTERN.containsMatchIn(sms.body)
        val hasPostingLanguage = POSTING_LANGUAGE_PATTERN.containsMatchIn(sms.body)
        val promotionalCashback = PROMOTIONAL_CASHBACK_PATTERN.containsMatchIn(sms.body)
        val hasOtp = OTP_PATTERN.containsMatchIn(sms.body)
        if ((!promotionalCashback && !hasOtp) || hasTransactionAmount || hasPostingLanguage) return null

        return SmsParseResult(
            observation = null,
            matchedProfile = lastFailure?.matchedProfile,
            matchedPattern = if (promotionalCashback) "promotional_cashback" else "otp_message",
            extractedFields = null,
            disposition = SmsParseDisposition.NON_FINANCIAL
        )
    }

    private fun matchingProfile(sender: String, activeProfiles: List<SenderProfile>): SenderProfile? =
        activeProfiles.firstOrNull { profile ->
            profile.senderAddresses.any { address ->
                sender.equals(address, ignoreCase = true) ||
                    sender.contains(address, ignoreCase = true)
            }
        }

    private fun selectTransactionAmount(
        body: String,
        direction: String,
        capturedAmount: String
    ): String {
        val candidates = CURRENCY_AMOUNT_PATTERN.findAll(body).toList()
        if (candidates.size < 2) return capturedAmount

        val actionPattern = when (direction) {
            "DEBIT" -> DEBIT_ACTION_PATTERN
            "CREDIT" -> CREDIT_ACTION_PATTERN
            else -> return capturedAmount
        }
        val actions = actionPattern.findAll(body).toList()
        if (actions.isEmpty()) return capturedAmount

        val selected = candidates.minWithOrNull(
            compareBy<MatchResult>(
                { candidate ->
                    val context = amountContext(body, candidate.range)
                    if (NON_TRANSACTION_AMOUNT_PATTERN.containsMatchIn(context)) 1 else 0
                },
                { candidate ->
                    actions.minOf { action -> distance(candidate.range, action.range) }
                },
                { candidate -> if (candidate.groupValues[1] == capturedAmount) 0 else 1 }
            )
        )
        return selected?.groupValues?.get(1) ?: capturedAmount
    }

    private fun amountContext(body: String, range: IntRange): String {
        val start = (range.first - AMOUNT_CONTEXT_CHARS).coerceAtLeast(0)
        val end = (range.last + AMOUNT_CONTEXT_CHARS + 1).coerceAtMost(body.length)
        return body.substring(start, end)
    }

    private fun distance(first: IntRange, second: IntRange): Int = when {
        first.last < second.first -> second.first - first.last
        second.last < first.first -> first.first - second.last
        else -> 0
    }

    private fun normalizeMerchant(rawCounterparty: String?): String? {
        if (rawCounterparty.isNullOrBlank()) return null

        val normalized = rawCounterparty
            .replace(REFERENCE_SUFFIX_PATTERN, "")
            .replace(UPI_PURCHASE_SUFFIX_PATTERN, "")
            .replace(PAYMENT_DESCRIPTION_SUFFIX_PATTERN, "")
            .replace(PAYMENT_CHANNEL_SUFFIX_PATTERN, "")
            .trim()
            .trimEnd(',', ';', ':', '-')
            .trim()
        return normalized.ifBlank { null }
    }

    /**
     * Try each pattern in [profile] against the SMS body and return the
     * first successful parse, or an error if no pattern matches.
     */
    private fun tryParseWithProfile(
        sms: SmsMessage,
        profile: SenderProfile,
        importSessionId: String
    ): SmsParseResult {
        for (pattern in profile.patterns) {
            val regex = Regex(pattern.regex, RegexOption.IGNORE_CASE)
            val match = regex.find(sms.body) ?: continue

            try {
                val capturedAmount = match.groupValues.getOrNull(pattern.captureGroups.amount)
                    ?: continue
                val amountStr = selectTransactionAmount(sms.body, pattern.direction, capturedAmount)
                val amount = parseAmount(amountStr, MINOR_UNIT_MULTIPLIER)
                if (amount == 0L) continue

                val reference = pattern.captureGroups.reference?.let {
                    match.groupValues.getOrNull(it)?.trim()?.ifBlank { null }
                }
                val rawCounterparty = pattern.captureGroups.counterparty?.let {
                    match.groupValues.getOrNull(it)?.trim()?.ifBlank { null }
                }
                val normalizedMerchant = normalizeMerchant(rawCounterparty)
                val accountHint = pattern.captureGroups.accountHint?.let {
                    match.groupValues.getOrNull(it)?.trim()?.ifBlank { null }
                }

                val direction = when (pattern.direction) {
                    "DEBIT" -> TransactionDirection.DEBIT
                    "CREDIT" -> TransactionDirection.CREDIT
                    else -> TransactionDirection.UNKNOWN
                }
                val extractedFields = SmsExtractedFields(
                    amountMinor = amount,
                    currency = profile.currency,
                    direction = direction,
                    reference = reference,
                    rawCounterparty = rawCounterparty,
                    normalizedMerchant = normalizedMerchant
                )

                val contentHash = fingerprintGenerator.generateContentHash(
                    SourceType.SMS.name, sms.sender, sms.body
                )

                val observation = ObservationEntity(
                    sourceType = SourceType.SMS,
                    sourceLocator = sms.sender,
                    rawPayload = sms.body,
                    amountMinor = amount,
                    currency = profile.currency,
                    timestamp = sms.dateMillis,
                    timestampDateOnly = false,
                    direction = direction,
                    reference = reference,
                    counterparty = rawCounterparty,
                    accountHint = accountHint ?: profile.name,
                    parseConfidence = SMS_PARSE_CONFIDENCE,
                    contentHash = contentHash,
                    importSessionId = importSessionId,
                    fpRef = fingerprintGenerator.generateFpRef(reference),
                    fpAmtTime = fingerprintGenerator.generateFpAmtTime(amount, sms.dateMillis),
                    fpAmtDay = fingerprintGenerator.generateFpAmtDay(amount, sms.dateMillis),
                    fpSenderAmt = fingerprintGenerator.generateFpSenderAmt(sms.sender, amount)
                )

                return SmsParseResult(
                    observation = observation,
                    matchedProfile = profile.id,
                    matchedPattern = pattern.name,
                    extractedFields = extractedFields,
                    disposition = SmsParseDisposition.POSTED_TRANSACTION
                )
            } catch (_: Exception) {
                // Pattern matched but extraction failed; try the next pattern
                continue
            }
        }

        return SmsParseResult(
            observation = null,
            matchedProfile = profile.id,
            matchedPattern = null,
            error = "No pattern matched for message from ${profile.name}",
            extractedFields = null,
            disposition = SmsParseDisposition.UNMATCHED
        )
    }

    /**
     * Parse an amount string (e.g. "1,500.00") into minor units (Long).
     * Strips thousand separators and multiplies by [multiplier].
     */
    private fun parseAmount(amountStr: String, multiplier: Int): Long {
        val cleaned = amountStr.replace(",", "").trim()
        return try {
            val decimal = BigDecimal(cleaned)
            if (decimal.signum() <= 0 || decimal.scale() > 2) return 0L
            decimal
                .multiply(BigDecimal(multiplier))
                .setScale(0, RoundingMode.UNNECESSARY)
                .longValueExact()
        } catch (_: Exception) {
            0L
        }
    }

    companion object {
        private val PENDING_CARD_PATTERN = Regex(
            """(?is)(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?\bpending\b.*?\bcard transaction\b.*?\bat\s+(.+?)\s+authorization\b"""
        )
        private val FAILED_WITH_NO_DEBIT_PATTERN = Regex(
            """(?is)\bpayment failed\b.*?\bno\s+amount\s+debited\b"""
        )
        private val FAILED_MERCHANT_PATTERN = Regex(
            """(?is)\bfailed\s+at\s+([^.\n]+)"""
        )
        private val PROMOTIONAL_CASHBACK_PATTERN = Regex(
            """(?is)\benjoy\s+\d+\s*%\s+cashback\b.*\b(?:terms apply|this weekend|valid)\b"""
        )
        private val OTP_PATTERN = Regex(
            """(?is)\b(?:OTP|one[- ]time password)\b"""
        )
        private val MONEY_AMOUNT_PATTERN = Regex(
            """(?i)(?:Rs\.?|INR|₹)\s*[\d,]+(?:\.\d{1,2})?"""
        )
        private val POSTING_LANGUAGE_PATTERN = Regex(
            """(?i)\b(?:debited|credited|withdrawn|spent|paid|sent|transferred|received|deposited)\b"""
        )
        private val CURRENCY_AMOUNT_PATTERN = Regex(
            """(?i)(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d))"""
        )
        private val DEBIT_ACTION_PATTERN = Regex(
            """(?i)\b(?:debited|withdrawn|spent|paid|sent|transferred|charged)\b"""
        )
        private val CREDIT_ACTION_PATTERN = Regex(
            """(?i)\b(?:credited|received|deposited)\b"""
        )
        private val NON_TRANSACTION_AMOUNT_PATTERN = Regex(
            """(?i)\b(?:available\s+balance|balance|credit\s+limit|available\s+limit|remaining\s+limit|minimum\s+due|total\s+due|outstanding)\b"""
        )
        private val REFERENCE_SUFFIX_PATTERN = Regex(
            """(?i)\s+(?:(?:via|through|using)\s+)?(?:UPI\s+)?\b(?:Ref|Txn|UTR|RRN|Reference)\b\s*[:#-]?\s*[A-Za-z0-9][A-Za-z0-9-]*.*$"""
        )
        private val UPI_PURCHASE_SUFFIX_PATTERN = Regex(
            """(?i)\s+for\s+UPI\s+(?:purchase|payment|transaction)\b.*$"""
        )
        private val PAYMENT_DESCRIPTION_SUFFIX_PATTERN = Regex(
            """(?i)\s+(?:as|for)\s+(?:(?:a|an)\s+)?(?:purchase\s+refund|purchase|payment|transaction|order|bill|refund|cashback)\b.*$"""
        )
        private val PAYMENT_CHANNEL_SUFFIX_PATTERN = Regex(
            """(?i)\s+(?:via|through|using)\s+(?:UPI|IMPS|NEFT|RTGS|Razorpay|PayU|Cashfree|BillDesk|Paytm|PhonePe|Google\s+Pay|GPay|CCAvenue|Stripe|PayPal)(?:\s+(?:payment\s+)?gateway)?(?:\s+(?:UPI|IMPS|NEFT|RTGS))?$"""
        )
        private const val AMOUNT_CONTEXT_CHARS = 40

        /** INR to paise (minor units). */
        private const val MINOR_UNIT_MULTIPLIER = 100

        /**
         * Default parse confidence for SMS-extracted observations.
         * Lower than CSV (0.8) because SMS regex extraction is more fragile.
         */
        private const val SMS_PARSE_CONFIDENCE = 0.85
    }
}
