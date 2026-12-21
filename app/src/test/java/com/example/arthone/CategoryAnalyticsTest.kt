package com.example.arthone

import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.data.db.entity.CategoryEntity
import com.example.arthone.data.db.entity.displayName
import com.example.arthone.domain.model.TransactionDirection
import com.example.arthone.ui.analytics.buildCategoryBreakdown
import com.example.arthone.ui.dashboard.buildDashboardCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CategoryAnalyticsTest {
    private val categories = listOf(
        CategoryEntity(categoryId = "food", name = "Food"),
        CategoryEntity(categoryId = "transport", name = "Transport")
    )

    @Test
    fun analyticsGroupsByConfirmedCategoryAndExcludesDuplicatesAndCredits() {
        val breakdown = buildCategoryBreakdown(
            aggregates = listOf(
                aggregate("food-1", 2500, TransactionDirection.DEBIT, "food", "Cafe"),
                aggregate("food-2", 500, TransactionDirection.DEBIT, "food", "Market"),
                aggregate("ride", 1000, TransactionDirection.DEBIT, "transport", "Cab"),
                aggregate("uncategorized", 1000, TransactionDirection.DEBIT, null, "Shop"),
                aggregate("duplicate", 5000, TransactionDirection.DEBIT, "food", "Cafe", true),
                aggregate("income", 10000, TransactionDirection.CREDIT, "food", "Employer")
            ),
            categories = categories
        )

        assertEquals(listOf("Food", "Transport", "Uncategorized"), breakdown.map { it.category })
        assertEquals(listOf(3000L, 1000L, 1000L), breakdown.map { it.amount })
        assertEquals(60f, breakdown.first().percentage, 0.001f)
        assertFalse(breakdown.any { it.category == "Cafe" })
    }

    @Test
    fun dashboardGroupsCurrentMonthSpendingByCategory() {
        val chips = buildDashboardCategories(
            aggregates = listOf(
                aggregate("food-1", 2500, TransactionDirection.DEBIT, "food", "Cafe"),
                aggregate("food-2", 500, TransactionDirection.DEBIT, "food", "Market"),
                aggregate("salary", 50000, TransactionDirection.CREDIT, null, "Employer"),
                aggregate(
                    "last-month",
                    900,
                    TransactionDirection.DEBIT,
                    "transport",
                    "Cab",
                    timestamp = 999
                ),
                aggregate(
                    "future",
                    700,
                    TransactionDirection.DEBIT,
                    "transport",
                    "Cab",
                    timestamp = 3000
                ),
                aggregate("duplicate", 5000, TransactionDirection.DEBIT, "food", "Cafe", true)
            ),
            categories = categories,
            monthStartMillis = 1000,
            nextMonthStartMillis = 3000
        )

        assertEquals(listOf("Income", "Food"), chips.map { it.name })
        assertEquals(listOf(50000L, 3000L), chips.map { it.amount })
        assertEquals(true, chips.first().isIncome)
    }

    @Test
    fun nestedCategoriesDisplayTheirPersonalParent() {
        val personal = CategoryEntity(categoryId = "personal", name = "Personal")
        val fuel = CategoryEntity(
            categoryId = "fuel",
            name = "Fuel expenses",
            parentCategoryId = personal.categoryId
        )

        assertEquals("Personal / Fuel expenses", fuel.displayName(listOf(personal, fuel)))
    }

    private fun aggregate(
        id: String,
        amount: Long,
        direction: TransactionDirection,
        categoryId: String?,
        counterparty: String,
        isDuplicate: Boolean = false,
        timestamp: Long = 2_000
    ) = AggregateEntity(
        aggregateId = id,
        canonicalAmountMinor = amount,
        canonicalCurrency = "INR",
        canonicalTimestamp = timestamp,
        canonicalDirection = direction,
        canonicalReference = null,
        canonicalCounterparty = counterparty,
        canonicalAccountHint = null,
        confidenceScore = 90,
        categoryId = categoryId,
        userNotes = null,
        isDuplicate = isDuplicate
    )
}
