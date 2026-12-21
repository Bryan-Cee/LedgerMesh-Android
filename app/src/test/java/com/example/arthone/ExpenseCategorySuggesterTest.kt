package com.example.arthone

import com.example.arthone.data.db.entity.CategoryEntity
import com.example.arthone.domain.model.TransactionDirection
import com.example.arthone.domain.usecase.ExpenseCategorySuggester
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpenseCategorySuggesterTest {
    private val categories = listOf(
        CategoryEntity(categoryId = "food", name = "Food"),
        CategoryEntity(categoryId = "groceries", name = "Groceries"),
        CategoryEntity(categoryId = "transport", name = "Transport"),
        CategoryEntity(categoryId = "shopping", name = "Shopping"),
        CategoryEntity(categoryId = "personal", name = "Personal"),
        CategoryEntity(
            categoryId = "fuel",
            name = "Fuel expenses",
            parentCategoryId = "personal"
        )
    )

    @Test
    fun suggestsCategoriesFromOfflineMerchantRules() {
        val cases = listOf(
            "Swiggy" to "food",
            "BigBasket" to "groceries",
            "Uber" to "transport",
            "Demo Fuel Station" to "fuel",
            "Flipkart" to "shopping"
        )

        cases.forEach { (merchant, expectedCategoryId) ->
            val suggestion = ExpenseCategorySuggester.suggest(
                direction = TransactionDirection.DEBIT,
                counterparty = merchant,
                rawMessages = emptyList(),
                categories = categories
            )
            assertEquals(expectedCategoryId, suggestion?.categoryId)
        }
    }

    @Test
    fun doesNotSuggestForCreditsOrUnrecognizedMerchants() {
        assertNull(
            ExpenseCategorySuggester.suggest(
                direction = TransactionDirection.CREDIT,
                counterparty = "Swiggy",
                rawMessages = emptyList(),
                categories = categories
            )
        )
        assertNull(
            ExpenseCategorySuggester.suggest(
                direction = TransactionDirection.DEBIT,
                counterparty = "Unknown Merchant",
                rawMessages = emptyList(),
                categories = categories
            )
        )
    }

    @Test
    fun usesSmsBodyWhenCounterpartyWasNotParsed() {
        val suggestion = ExpenseCategorySuggester.suggest(
            direction = TransactionDirection.DEBIT,
            counterparty = null,
            rawMessages = listOf("Rs. 350 paid to Zomato for dinner"),
            categories = categories
        )

        assertEquals("food", suggestion?.categoryId)
    }

    @Test
    fun doesNotSuggestCategoryThatIsNotConfigured() {
        val suggestion = ExpenseCategorySuggester.suggest(
            direction = TransactionDirection.DEBIT,
            counterparty = "Netflix",
            rawMessages = emptyList(),
            categories = categories
        )

        assertNull(suggestion)
    }
}
