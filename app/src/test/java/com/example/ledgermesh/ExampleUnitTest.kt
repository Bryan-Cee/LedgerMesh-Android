package com.example.ledgermesh

import org.junit.Test
import org.junit.Assert.*
import com.example.ledgermesh.domain.usecase.FingerprintGenerator
import com.example.ledgermesh.ingestion.sms.DefaultProfiles
import com.example.ledgermesh.ingestion.sms.SmsMessage
import com.example.ledgermesh.ingestion.sms.SmsParser
import com.example.ledgermesh.domain.model.TransactionDirection

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
    @Test
    fun indianUpiDebitParsesExactPaise() {
        val parser = SmsParser(FingerprintGenerator())
        val sms = SmsMessage(
            id = 1,
            sender = "UPI",
            body = "Rs.123.45 paid to BigBasket via UPI Ref 123456789",
            dateMillis = 1_700_000_000_000
        )

        val result = parser.parse(sms, "test-session")

        assertNotNull(result.observation)
        assertEquals(12345L, result.observation?.amountMinor)
        assertEquals("INR", result.observation?.currency)
        assertEquals(TransactionDirection.DEBIT, result.observation?.direction)
    }

    @Test
    fun indianDebitAndCreditProfilesUseInr() {
        val profiles = DefaultProfiles.getAll()
        assertTrue(profiles.isNotEmpty())
        assertTrue(profiles.all { it.currency == "INR" })
        assertTrue(profiles.none { it.currency == "KES" })
    }

    @Test
    fun malformedAmountDoesNotBecomeATransaction() {
        val parser = SmsParser(FingerprintGenerator())
        val sms = SmsMessage(
            id = 2,
            sender = "HDFCBK",
            body = "Debited Rs.not-an-amount from account",
            dateMillis = 1_700_000_000_000
        )

        val result = parser.parse(sms, "test-session")
        assertNull(result.observation)
    }
}