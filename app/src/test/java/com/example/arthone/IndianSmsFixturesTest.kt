package com.example.arthone

import com.example.arthone.domain.model.TransactionDirection
import com.example.arthone.domain.usecase.FingerprintGenerator
import com.example.arthone.ingestion.sms.CaptureGroups
import com.example.arthone.ingestion.sms.SmsMessage
import com.example.arthone.ingestion.sms.SmsParser
import com.example.arthone.ingestion.sms.SmsPattern
import com.example.arthone.ingestion.sms.SenderProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class IndianSmsFixturesTest {
    private val parser = SmsParser(FingerprintGenerator())
    private val timestamp = 1_700_000_000_000L

    @Test
    fun parsesUpiDebitWithRupeeSymbolAndPaise() {
        val result = parse(
            "UPI",
            "INR 123.45 sent to redactedmerchant@upi via UPI Ref 812345678901"
        )

        assertNotNull(result.observation)
        assertEquals(12345L, result.observation?.amountMinor)
        assertEquals(TransactionDirection.DEBIT, result.observation?.direction)
        assertEquals("812345678901", result.observation?.reference)
    }

    @Test
    fun parsesBankCreditWithInrAndReference() {
        val result = parse(
            "HDFCBK",
            "Rs.10,250.50 credited to A/c XX1234 from REDACTED UPI UTR 700123456789"
        )

        assertNotNull(result.observation)
        assertEquals(1025050L, result.observation?.amountMinor)
        assertEquals(TransactionDirection.CREDIT, result.observation?.direction)
        assertEquals("700123456789", result.observation?.reference)
    }

    @Test
    fun parsesCardDebitFromIndianBankSender() {
        val result = parse(
            "AXISBK",
            "Rs.799.00 spent on Axis Bank Card XX1234 at REDACTED Merchant. Ref 441122"
        )

        assertNotNull(result.observation)
        assertEquals(79900L, result.observation?.amountMinor)
        assertEquals(TransactionDirection.DEBIT, result.observation?.direction)
        assertEquals("441122", result.observation?.reference)
    }

    @Test
    fun rejectsMoreThanTwoDecimalPlaces() {
        val result = parse(
            "UPI",
            "Rs.123.456 paid to merchant@upi via UPI Ref 123456"
        )

        assertNull(result.observation)
    }

    @Test
    fun rejectsZeroAndNegativeAmount() {
        val zero = parse("SBI", "Rs.0.00 debited to merchant via UPI Ref 111")
        val negative = parse("ICICIB", "Rs.-25.00 debited to merchant via UPI Ref 222")

        assertNull(zero.observation)
        assertNull(negative.observation)
    }

    @Test
    fun triesLowerPrioritySenderProfileWhenFirstProfileCannotParseAmount() {
        parser.updateProfiles(
            listOf(
                profile("strict", """Rs\.([\d.]+) debited""", "DEBIT", priority = 10),
                profile("fallback", """Rs\.([\d.]+) credited""", "CREDIT", priority = 1)
            )
        )

        val result = parse("BANK", "Rs.123.456 debited; Rs.12.34 credited")

        assertNotNull(result.observation)
        assertEquals(1234L, result.observation?.amountMinor)
        assertEquals(TransactionDirection.CREDIT, result.observation?.direction)
        assertEquals("fallback", result.matchedProfile)
    }

    @Test
    fun triesContentProfileWhenMatchingSenderProfileFailsToParse() {
        parser.updateProfiles(
            listOf(
                profile("sender", """Rs\.([\d.]+) debited""", "DEBIT", priority = 10),
                SenderProfile(
                    id = "generic",
                    name = "Generic",
                    senderAddresses = emptyList(),
                    patterns = listOf(
                        SmsPattern(
                            name = "credit",
                            regex = """Rs\.([\d.]+) credited""",
                            direction = "CREDIT",
                            captureGroups = CaptureGroups(amount = 1)
                        )
                    )
                )
            )
        )

        val result = parse("BANK", "Rs.123.456 debited; Rs.12.34 credited")

        assertNotNull(result.observation)
        assertEquals(1234L, result.observation?.amountMinor)
        assertEquals("generic", result.matchedProfile)
    }

    private fun parse(sender: String, body: String) =
        parser.parse(SmsMessage(id = 1, sender = sender, body = body, dateMillis = timestamp), "fixture")

    private fun profile(id: String, regex: String, direction: String, priority: Int) =
        SenderProfile(
            id = id,
            name = id,
            senderAddresses = listOf("BANK"),
            priority = priority,
            patterns = listOf(
                SmsPattern(
                    name = "transaction",
                    regex = regex,
                    direction = direction,
                    captureGroups = CaptureGroups(amount = 1)
                )
            )
        )
}
