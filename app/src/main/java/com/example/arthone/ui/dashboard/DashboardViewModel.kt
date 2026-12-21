package com.example.arthone.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.arthone.data.AppPreferences
import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.data.db.entity.CategoryEntity
import com.example.arthone.data.db.entity.displayName
import com.example.arthone.data.repository.AggregateRepository
import com.example.arthone.data.repository.CategoryRepository
import com.example.arthone.domain.model.TransactionDirection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Represents a spending category chip on the dashboard.
 *
 * @property name Display label (counterparty or "Income").
 * @property amount Total amount in minor units for this category.
 * @property isIncome True if this represents aggregated income rather than spending.
 */
data class CategoryChip(
    val name: String,
    val amount: Long,
    val isIncome: Boolean = false
)

/**
 * UI state for the Dashboard screen.
 *
 * @property monthlyIncome Total CREDIT amount (in minor units) for the current month.
 * @property monthlyExpense Total DEBIT amount (in minor units) for the current month.
 * @property previousMonthIncome Total CREDIT amount for the previous month.
 * @property previousMonthExpense Total DEBIT amount for the previous month.
 * @property currency ISO 4217 currency code used for display formatting.
 * @property categories Category chips for the horizontal scroll row.
 * @property recentTransactions The most recent reconciled aggregates.
 * @property reviewCount Number of low-confidence aggregates awaiting manual review.
 * @property isLoading Whether the dashboard data is still loading.
 */
data class DashboardUiState(
    val monthlyIncome: Long = 0,
    val monthlyExpense: Long = 0,
    val previousMonthIncome: Long = 0,
    val previousMonthExpense: Long = 0,
    val currency: String = "INR",
    val categories: List<CategoryChip> = emptyList(),
    val recentTransactions: List<AggregateEntity> = emptyList(),
    val reviewCount: Int = 0,
    val isLoading: Boolean = true
) {
    /** Net balance for the current month (income - expense). */
    val netBalance: Long get() = monthlyIncome - monthlyExpense

    /** Previous month's net balance. */
    val previousNetBalance: Long get() = previousMonthIncome - previousMonthExpense

    /**
     * Month-over-month trend percentage based on net balance.
     * Null when there is no previous month data to compare against.
     */
    val trendPercentage: Double?
        get() {
            if (previousMonthIncome == 0L && previousMonthExpense == 0L) return null
            val prevNet = previousNetBalance
            if (prevNet == 0L) return null
            return ((netBalance - prevNet).toDouble() / kotlin.math.abs(prevNet.toDouble())) * 100.0
        }
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val aggregateRepository: AggregateRepository,
    private val categoryRepository: CategoryRepository,
    private val appPreferences: AppPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        loadDashboard()
    }

    fun loadDashboard() {
        viewModelScope.launch {
            val now = LocalDate.now()

            // Current month boundaries
            val startOfMonth = now.withDayOfMonth(1)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            val endOfMonth = now.plusMonths(1).withDayOfMonth(1)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli() - 1

            // Previous month boundaries
            val startOfPrevMonth = now.minusMonths(1).withDayOfMonth(1)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            val endOfPrevMonth = startOfMonth - 1

            val income = aggregateRepository.totalIncomeForPeriod(startOfMonth, endOfMonth)
            val expense = aggregateRepository.totalExpenseForPeriod(startOfMonth, endOfMonth)
            val prevIncome = aggregateRepository.totalIncomeForPeriod(startOfPrevMonth, endOfPrevMonth)
            val prevExpense = aggregateRepository.totalExpenseForPeriod(startOfPrevMonth, endOfPrevMonth)

            _uiState.update {
                it.copy(
                    monthlyIncome = income,
                    monthlyExpense = expense,
                    previousMonthIncome = prevIncome,
                    previousMonthExpense = prevExpense,
                    isLoading = false
                )
            }
        }

        // Category chips from the user's assigned categories.
        viewModelScope.launch {
            combine(aggregateRepository.getAllFlow(), categoryRepository.getAllFlow()) {
                    allAggregates, categories ->
                val month = LocalDate.now()
                val startOfMonth = month.withDayOfMonth(1)
                    .atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
                val startOfNextMonth = month.plusMonths(1).withDayOfMonth(1)
                    .atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
                buildDashboardCategories(
                    allAggregates,
                    categories,
                    startOfMonth,
                    startOfNextMonth
                )
            }.collect { chips ->
                _uiState.update { it.copy(categories = chips) }
            }
        }

        // Recent transactions
        viewModelScope.launch {
            aggregateRepository.getRecentFlow(10).collect { recent ->
                _uiState.update { it.copy(recentTransactions = recent) }
            }
        }

        // Review queue count (low-confidence items at or below configurable threshold)
        viewModelScope.launch {
            val threshold = appPreferences.confidenceThreshold
            aggregateRepository.getLowConfidenceFlow(threshold)
                .collect { lowConfItems ->
                    _uiState.update { it.copy(reviewCount = lowConfItems.size) }
                }
        }
    }
}

internal fun buildDashboardCategories(
    aggregates: List<AggregateEntity>,
    categories: List<CategoryEntity>,
    monthStartMillis: Long,
    nextMonthStartMillis: Long
): List<CategoryChip> {
    val thisMonth = aggregates.filter { aggregate ->
        val timestamp = aggregate.canonicalTimestamp
        !aggregate.isDuplicate &&
            timestamp != null &&
            timestamp >= monthStartMillis &&
            timestamp < nextMonthStartMillis
    }
    val chips = mutableListOf<CategoryChip>()
    val totalIncome = thisMonth
        .filter { it.canonicalDirection == TransactionDirection.CREDIT }
        .sumOf { it.canonicalAmountMinor }
    if (totalIncome > 0) chips.add(CategoryChip("Income", totalIncome, isIncome = true))

    val namesById = categories.associate { it.categoryId to it.displayName(categories) }
    val expenses = thisMonth
        .filter { it.canonicalDirection == TransactionDirection.DEBIT }
        .groupBy { aggregate ->
            aggregate.categoryId?.let(namesById::get) ?: "Uncategorized"
        }
        .map { (name, transactions) ->
            CategoryChip(name, transactions.sumOf { it.canonicalAmountMinor })
        }
        .sortedWith(compareByDescending<CategoryChip> { it.amount }.thenBy { it.name })
    chips.addAll(expenses)
    return chips
}
