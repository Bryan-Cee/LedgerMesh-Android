package com.example.arthone.domain.usecase

import com.example.arthone.data.db.entity.CategoryEntity
import com.example.arthone.domain.model.TransactionDirection
import java.util.Locale

/**
 * Suggests a category from transaction text using local merchant and keyword rules.
 * Suggestions are not persisted; the user must confirm them.
 */
object ExpenseCategorySuggester {
    private data class Rule(val categoryName: String, val keywords: List<String>)

    private val rules = listOf(
        Rule("Groceries", listOf("grocery", "groceries", "supermarket", "bigbasket", "blinkit", "zepto", "dmart")),
        Rule("Fuel expenses", listOf("petrol", "fuel", "diesel", "gas station")),
        Rule("Transport", listOf("uber", "ola", "rapido", "metro", "parking", "toll")),
        Rule("Bills", listOf("electricity", "water bill", "bill payment", "recharge", "broadband", "mobile bill", "gas bill")),
        Rule("Health", listOf("pharmacy", "medical", "hospital", "clinic", "medplus", "pharmeasy", "netmeds")),
        Rule("Education", listOf("school", "college", "tuition", "education")),
        Rule("Entertainment", listOf("cinema", "movie", "netflix", "spotify", "hotstar", "pvr", "bookmyshow")),
        Rule("Shopping", listOf("amazon", "flipkart", "myntra", "shopping", "retail")),
        Rule("Food", listOf("swiggy", "zomato", "restaurant", "cafe", "food", "dining"))
    )

    fun suggest(
        direction: TransactionDirection,
        counterparty: String?,
        rawMessages: List<String>,
        categories: List<CategoryEntity>
    ): CategoryEntity? {
        if (direction != TransactionDirection.DEBIT) return null

        val text = normalize(listOfNotNull(counterparty).plus(rawMessages).joinToString(" "))
        if (text.isBlank()) return null

        val categoryByName = categories.associateBy { normalize(it.name) }
        return rules.firstNotNullOfOrNull { rule ->
            val matched = rule.keywords.any { keyword ->
                " ${normalize(keyword)} " in " $text "
            }
            if (matched) categoryByName[normalize(rule.categoryName)] else null
        }
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
}
