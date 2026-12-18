package com.example.ledgermesh.ingestion.sms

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
                regex = """(?s)(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?).*?(?:paid|sent|debited).*?(?:to|for)\s+([^.\n]+).*?(?:UPI|Ref|Txn|UTR)[^\w]*([A-Za-z0-9]+)""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
            ),
            SmsPattern(
                name = "upi_credit",
                regex = """(?s)(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?).*?(?:received|credited).*?(?:from|by)\s+([^.\n]+).*?(?:UPI|Ref|Txn|UTR)[^\w]*([A-Za-z0-9]+)""",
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
                regex = """(?s)(?:debited|withdrawn|spent).*?(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?).*?(?:at|to|via)\s+([^.\n]+).*?(?:Ref|Txn|UPI)[^\w]*([A-Za-z0-9]+)""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
            ),
            SmsPattern(
                name = "credit",
                regex = """(?s)(?:credited|received|deposit).*?(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?).*?(?:from|by)\s+([^.\n]+).*?(?:Ref|Txn|UPI)[^\w]*([A-Za-z0-9]+)""",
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
            regex = """(?s)(?:debited|withdrawn|spent|paid).*?(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?).*?(?:to|at|via)\s+([^.\n]+).*?(?:Ref|Txn|UPI|UTR)[^\w]*([A-Za-z0-9]+)""",
            direction = "DEBIT",
            captureGroups = CaptureGroups(amount = 1, counterparty = 2, reference = 3)
        ),
        SmsPattern(
            name = "credit",
            regex = """(?s)(?:credited|received|deposited).*?(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?).*?(?:from|by)\s+([^.\n]+).*?(?:Ref|Txn|UPI|UTR)[^\w]*([A-Za-z0-9]+)""",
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
                name = "generic_debit",
                regex = """(?i)(?:debited|paid|sent|withdrawn|transferred|spent)\s+(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?)""",
                direction = "DEBIT",
                captureGroups = CaptureGroups(amount = 1)
            ),
            SmsPattern(
                name = "generic_credit",
                regex = """(?i)(?:credited|received|deposited)\s+(?:Rs\.?|INR|₹)\s*([\d,]+(?:\.\d{1,2})?)""",
                direction = "CREDIT",
                captureGroups = CaptureGroups(amount = 1)
            )
        )
    )
}
