package com.example.arthone

import com.example.arthone.domain.model.TransactionDirection
import com.example.arthone.domain.usecase.FingerprintGenerator
import com.example.arthone.ingestion.sms.CaptureGroups
import com.example.arthone.ingestion.sms.SmsParseDisposition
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
            "₹123.45 sent to redactedmerchant@upi via UPI Ref 812345678901"
        )

        assertNotNull(result.observation)
        assertEquals(12345L, result.observation?.amountMinor)
        assertEquals(TransactionDirection.DEBIT, result.observation?.direction)
        assertEquals("812345678901", result.observation?.reference)
        assertEquals("redactedmerchant@upi via UPI", result.extractedFields?.rawCounterparty)
        assertEquals("redactedmerchant@upi", result.extractedFields?.normalizedMerchant)
        assertEquals(
            "₹123.45 sent to redactedmerchant@upi via UPI Ref 812345678901",
            result.observation?.rawPayload
        )
    }

    @Test
    fun normalizedMerchantExcludesPaymentDescriptionAndGatewayText() {
        val duplicateAlert = parse(
            "HDFCBK",
            "INR 1,240.50 debited to RAVI GROCERY for UPI purchase Ref GRO001"
        )
        val gatewayPayment = parse(
            "HDFCBK",
            "INR 900.00 debited to RAVI GROCERY via Razorpay gateway UPI Ref GW001"
        )

        assertEquals("RAVI GROCERY for UPI purchase", duplicateAlert.extractedFields?.rawCounterparty)
        assertEquals("RAVI GROCERY", duplicateAlert.extractedFields?.normalizedMerchant)
        assertEquals(
            "INR 1,240.50 debited to RAVI GROCERY for UPI purchase Ref GRO001",
            duplicateAlert.observation?.rawPayload
        )
        assertEquals(
            "RAVI GROCERY via Razorpay gateway UPI",
            gatewayPayment.extractedFields?.rawCounterparty
        )
        assertEquals("RAVI GROCERY", gatewayPayment.extractedFields?.normalizedMerchant)
        assertEquals("GW001", gatewayPayment.observation?.reference)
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

    @Test
    fun genericProfileExtractsCounterpartyWithoutImportingPurposeText() {
        val rent = parse(
            "SYNBANK",
            "INR 22,000.00 transferred to landlord for house rent Ref HSE018"
        )
        val ownTransfer = parse(
            "SYNBANK",
            "Rs. 15,000.00 transferred to OWN HDFC SAVINGS ACCOUNT Ref EVT031"
        )
        val cashDeposit = parse(
            "SYNBANK",
            "Rs. 5,000.00 deposited to own bank account from cash Ref EVT040"
        )

        assertEquals(SmsParseDisposition.POSTED_TRANSACTION, rent.disposition)
        assertEquals("landlord", rent.extractedFields?.rawCounterparty)
        assertEquals("OWN HDFC SAVINGS ACCOUNT", ownTransfer.extractedFields?.rawCounterparty)
        assertEquals("own bank account", cashDeposit.extractedFields?.rawCounterparty)
    }

    @Test
    fun actionBeforeAmountUsesTransactionAmountInsteadOfEarlierBalance() {
        val result = parse(
            "HDFCBK",
            "Available balance INR 1,000.00. Account debited by INR 500.00. Ref 123456"
        )

        assertNotNull(result.observation)
        assertEquals(
            "pattern=${result.matchedPattern}, fields=${result.extractedFields}",
            50_000L,
            result.observation?.amountMinor
        )
        assertEquals(TransactionDirection.DEBIT, result.observation?.direction)
    }

    @Test
    fun actionBeforeCreditAmountUsesCreditInsteadOfEarlierBalance() {
        val result = parse(
            "HDFCBK",
            "Available balance INR 1,000.00. Account credited with INR 500.00 from DEMO PAYER. Ref 123457"
        )

        assertNotNull(result.observation)
        assertEquals(50_000L, result.observation?.amountMinor)
        assertEquals(TransactionDirection.CREDIT, result.observation?.direction)
    }

    @Test
    fun pendingAuthorizationExposesFieldsWithoutCreatingPostedObservation() {
        val result = parse(
            "HDFCBK",
            "INR 799.00 pending card transaction at DEMO STORE authorization Ref EDGE048"
        )

        assertNull(result.observation)
        assertNull(result.error)
        assertEquals(SmsParseDisposition.PENDING_TRANSACTION, result.disposition)
        assertEquals(79_900L, result.extractedFields?.amountMinor)
        assertEquals(TransactionDirection.DEBIT, result.extractedFields?.direction)
        assertEquals("DEMO STORE", result.extractedFields?.rawCounterparty)
        assertEquals("DEMO STORE", result.extractedFields?.normalizedMerchant)
    }

    @Test
    fun confirmedFailedPaymentExposesMerchantWithoutCreatingTransaction() {
        val result = parse(
            "UPI",
            "Payment failed at Demo Store. No amount debited."
        )

        assertNull(result.observation)
        assertEquals(SmsParseDisposition.FAILED_PAYMENT, result.disposition)
        assertEquals("Demo Store", result.extractedFields?.rawCounterparty)
        assertEquals("Demo Store", result.extractedFields?.normalizedMerchant)
        assertNull(result.extractedFields?.amountMinor)
        assertNull(result.extractedFields?.direction)
    }

    @Test
    fun promotionalAndOtpMessagesAreNotTransactions() {
        val promotion = parse(
            "SYNBANK",
            "Enjoy 5% cashback on dining with Demo Card this weekend. Terms apply."
        )
        val otp = parse(
            "SYNBANK",
            "Your OTP is 123456. Do not share it with anyone."
        )

        assertNull(promotion.observation)
        assertEquals(SmsParseDisposition.NON_FINANCIAL, promotion.disposition)
        assertNull(otp.observation)
        assertEquals(SmsParseDisposition.NON_FINANCIAL, otp.disposition)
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
