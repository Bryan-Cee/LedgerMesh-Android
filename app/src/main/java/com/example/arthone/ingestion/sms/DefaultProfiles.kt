package com.example.arthone.ingestion.sms

object DefaultProfiles {
    fun getAll(): List<SenderProfile> = listOf(
        upiProfile(),
        sbiProfile(),
        hdfcProfile(),
        iciciProfile(),
        axisProfile(),
        kotakProfile(),
        genericIndianBankProfile()
    ).sortedByDescending { it.priority }

    private fun upiProfile(): SenderProfile = SenderProfile(
        id = "upi",
        name = "UPI",
        senderAddresses = listOf("UPI", "BHIM", "GooglePay", "PhonePe", "Paytm"),
        currency = "INR",
        priority = 20,
        patterns = listOf(
            SmsPattern(
                name = "upi_debit",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:paid|sent|debited).*?(?:to|for|via|at)\s+([^.\n]+).*?(?:UPI|Ref|Txn|UTR)[^\w]*([A-Za-z0-9]+).*""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
            ),
            SmsPattern(
                name = "upi_credit",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:received|credited).*?(?:from|by|in)\s+([^.\n]+).*?(?:UPI|Ref|Txn|UTR)[^\w]*([A-Za-z0-9]+).*""",
                direction = "CREDIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
            )
        )
    )

    private fun sbiProfile(): SenderProfile = SenderProfile(
        id = "sbi",
        name = "State Bank of India",
        senderAddresses = listOf("SBI", "SBIN", "SBIINB", "SBIUPI"),
        currency = "INR",
        priority = 10,
        patterns = listOf(
            SmsPattern(
                name = "debit",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:debited|withdrawn|spent|paid|sent).*?(?:at|to|via|for)\s+([^.\n]+).*?(?:Ref|Txn|UPI|UTR)[^\w]*([A-Za-z0-9]+).*""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
            ),
            SmsPattern(
                name = "credit",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:credited|received|deposit).*?(?:from|by|in)\s+([^.\n]+).*?(?:Ref|Txn|UPI|UTR)[^\w]*([A-Za-z0-9]+).*""",
                direction = "CREDIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
            )
        )
    )

    private fun hdfcProfile(): SenderProfile = SenderProfile(
        id = "hdfc",
        name = "HDFC Bank",
        senderAddresses = listOf("HDFC", "HDFCBK", "HDFCBANK"),
        currency = "INR",
        priority = 10,
        patterns = indianDebitCreditPatterns()
    )

    private fun iciciProfile(): SenderProfile = SenderProfile(
        id = "icici",
        name = "ICICI Bank",
        senderAddresses = listOf("ICICI", "ICICIB", "ICICIBANK"),
        currency = "INR",
        priority = 10,
        patterns = indianDebitCreditPatterns()
    )

    private fun axisProfile(): SenderProfile = SenderProfile(
        id = "axis",
        name = "Axis Bank",
        senderAddresses = listOf("AXIS", "AXISBK", "AXB"),
        currency = "INR",
        priority = 10,
        patterns = indianDebitCreditPatterns()
    )

    private fun kotakProfile(): SenderProfile = SenderProfile(
        id = "kotak",
        name = "Kotak Mahindra Bank",
        senderAddresses = listOf("KOTAK", "KTKB", "KOTAKB"),
        currency = "INR",
        priority = 10,
        patterns = indianDebitCreditPatterns()
    )

    private fun indianDebitCreditPatterns(): List<SmsPattern> = listOf(
        SmsPattern(
            name = "debit",
            regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:debited|withdrawn|spent|paid|sent).*?(?:to|at|via|for)\s+([^.\n]+).*?(?:Ref|Txn|UPI|UTR)[^\w]*([A-Za-z0-9]+).*""",
            direction = "DEBIT",
            captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
        ),
        SmsPattern(
            name = "credit",
            regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:credited|received|deposited).*?(?:from|by|in)\s+([^.\n]+).*?(?:Ref|Txn|UPI|UTR)[^\w]*([A-Za-z0-9]+).*""",
            direction = "CREDIT",
            captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
        )
    )

    private fun genericIndianBankProfile(): SenderProfile = SenderProfile(
        id = "generic_indian_bank",
        name = "Indian bank SMS",
        senderAddresses = emptyList(),
        currency = "INR",
        priority = 0,
        patterns = listOf(
            SmsPattern(
                name = "generic_debit_counterparty",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:debited|paid|sent|withdrawn|transferred|spent).*?(?:to|at|via|for)\s+([^.\n]+?)(?=\s+(?:for|via|using|through|from|Ref|Txn|UPI|UTR)\b|[.\n]|$).*""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2)
            ),
            SmsPattern(
                name = "generic_debit",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:debited|paid|sent|withdrawn|transferred|spent).*""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1)
            ),
            SmsPattern(
                name = "generic_credit_counterparty",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:credited|received|deposited).*?(?:from|by|in|to)\s+([^.\n]+?)(?=\s+(?:for|via|using|through|from|Ref|Txn|UPI|UTR)\b|[.\n]|$).*""",
                direction = "CREDIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2)
            ),
            SmsPattern(
                name = "generic_credit",
                regex = """(?is).*(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*?(?:credited|received|deposited).*""",
                direction = "CREDIT",
                captureGroups = CaptureGroups(amount = 1)
            ),
            SmsPattern(
                name = "generic_debit_action_before_amount",
                regex = """(?is).*(?:debited|withdrawn|spent|paid|sent|transferred).*?(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1)
            ),
            SmsPattern(
                name = "generic_credit_action_before_amount",
                regex = """(?is).*(?:credited|received|deposited).*?(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?(?!\d|,\d|\.\d)).*""",
                direction = "CREDIT",
                captureGroups = CaptureGroups(amount = 1)
            )
        )
    )
}
