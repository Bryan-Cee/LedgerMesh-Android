package com.example.arthone

import com.example.arthone.data.db.entity.ObservationEntity
import com.example.arthone.domain.model.SourceType
import com.example.arthone.domain.model.TransactionDirection
import com.example.arthone.domain.usecase.CanonicalProjection
import org.junit.Assert.assertEquals
import org.junit.Test

class CanonicalProjectionTest {
    @Test
    fun amountTieIsStableRegardlessOfObservationOrder() {
        val observations = listOf(
            observation("sms-100-a", 100),
            observation("sms-100-b", 100),
            observation("sms-200-a", 200),
            observation("sms-200-b", 200)
        )

        val firstOrder = CanonicalProjection.compute("aggregate", observations)
        val reversedOrder = CanonicalProjection.compute("aggregate", observations.reversed())

        assertEquals(100L, firstOrder.canonicalAmountMinor)
        assertEquals(firstOrder.canonicalAmountMinor, reversedOrder.canonicalAmountMinor)
    }

    private fun observation(id: String, amountMinor: Long) = ObservationEntity(
        observationId = id,
        sourceType = SourceType.SMS,
        sourceLocator = id,
        rawPayload = id,
        amountMinor = amountMinor,
        currency = "INR",
        timestamp = 1_700_000_000_000L,
        direction = TransactionDirection.DEBIT,
        reference = null,
        counterparty = null,
        accountHint = null,
        parseConfidence = 1.0,
        contentHash = id,
        importSessionId = null,
        fpRef = null,
        fpAmtTime = null,
        fpAmtDay = null,
        fpSenderAmt = null
    )
}
