package com.example.arthone

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.arthone.data.db.ArthOneDatabase
import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.domain.model.ReviewStatus
import com.example.arthone.domain.model.TransactionDirection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AggregateReviewStatusTest {
    @Test
    fun reviewedTransactionsLeaveQueueWithoutChangingConfidence() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, ArthOneDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = database.aggregateDao()
            val approved = lowConfidenceAggregate("approved")
            val dismissed = lowConfidenceAggregate("dismissed")
            dao.insert(approved)
            dao.insert(dismissed)

            assertEquals(2, dao.getLowConfidenceFlow(75).first().size)

            dao.update(approved.copy(reviewStatus = ReviewStatus.APPROVED))
            dao.update(dismissed.copy(reviewStatus = ReviewStatus.DISMISSED))

            assertEquals(0, dao.getLowConfidenceFlow(75).first().size)
            assertEquals(30, dao.getById("approved")?.confidenceScore)
            assertEquals(30, dao.getById("dismissed")?.confidenceScore)
        } finally {
            database.close()
        }
    }

    private fun lowConfidenceAggregate(id: String) = AggregateEntity(
        aggregateId = id,
        canonicalAmountMinor = 1000,
        canonicalCurrency = "INR",
        canonicalTimestamp = 1_700_000_000_000L,
        canonicalDirection = TransactionDirection.DEBIT,
        canonicalReference = null,
        canonicalCounterparty = null,
        canonicalAccountHint = null,
        confidenceScore = 30,
        categoryId = null,
        userNotes = null
    )
}
