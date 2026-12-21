package com.example.arthone.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.data.db.entity.ObservationEntity
import com.example.arthone.data.db.entity.OpsLogEntity
import com.example.arthone.data.repository.AggregateRepository
import com.example.arthone.data.repository.CategoryRepository
import com.example.arthone.data.repository.ObservationRepository
import com.example.arthone.data.db.entity.CategoryEntity
import com.example.arthone.domain.usecase.TransactionOperationsUseCase
import com.example.arthone.domain.usecase.ExpenseCategorySuggester
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * UI state for the Transaction Detail screen.
 */
data class TransactionDetailUiState(
    val aggregate: AggregateEntity? = null,
    val observations: List<ObservationEntity> = emptyList(),
    val opsHistory: List<OpsLogEntity> = emptyList(),
    val isEditing: Boolean = false,
    val editNotes: String = "",
    val editCounterparty: String = "",
    val showSplitDialog: Boolean = false,
    val showMergeDialog: Boolean = false,
    val mergeCandidates: List<AggregateEntity> = emptyList(),
    val selectedMergeId: String? = null,
    val isLoadingMergeCandidates: Boolean = false,
    val isMerging: Boolean = false,
    val selectedObservationIds: Set<String> = emptySet(),
    val categories: List<CategoryEntity> = emptyList(),
    val suggestedCategory: CategoryEntity? = null,
    val showCategoryPicker: Boolean = false,
    val message: String? = null
)

/**
 * ViewModel for the Transaction Detail screen.
 *
 * Loads the aggregate, its linked observations, and the operation history
 * as reactive flows. Provides edit, split, and duplicate-marking actions
 * that delegate to [TransactionOperationsUseCase].
 */
@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val aggregateRepository: AggregateRepository,
    private val observationRepository: ObservationRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionOps: TransactionOperationsUseCase
) : ViewModel() {

    private val aggregateId: String = savedStateHandle.get<String>("aggregateId") ?: ""

    private val _uiState = MutableStateFlow(TransactionDetailUiState())
    val uiState: StateFlow<TransactionDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val defaults = listOf(
                "Food", "Groceries", "Transport", "Shopping",
                "Bills", "Health", "Education", "Entertainment",
                "Income", "Transfer", "Other", "Personal"
            ).map { name ->
                CategoryEntity(name = name, isDefault = true)
            }
            categoryRepository.insertAll(defaults)
            val personalCategory = categoryRepository.getByName("Personal")
            if (personalCategory != null) {
                categoryRepository.insert(
                    CategoryEntity(
                        name = "Fuel expenses",
                        parentCategoryId = personalCategory.categoryId,
                        isDefault = true
                    )
                )
            }
            categoryRepository.getAllFlow().collect { categories ->
                _uiState.update { it.copy(categories = categories) }
                refreshCategorySuggestion()
            }
        }
        // Collect aggregate updates
        viewModelScope.launch {
            aggregateRepository.getByIdFlow(aggregateId).collect { agg ->
                _uiState.update {
                    it.copy(
                        aggregate = agg,
                        editNotes = if (!it.isEditing) agg?.userNotes.orEmpty() else it.editNotes,
                        editCounterparty = if (!it.isEditing) {
                            agg?.canonicalCounterparty.orEmpty()
                        } else {
                            it.editCounterparty
                        }
                    )
                }
                refreshCategorySuggestion()
            }
        }
        // Collect linked observations
        viewModelScope.launch {
            observationRepository.getObservationsForAggregate(aggregateId).collect { obs ->
                _uiState.update { it.copy(observations = obs) }
                refreshCategorySuggestion()
            }
        }
        // Collect operation history
        viewModelScope.launch {
            transactionOps.getOpsHistory(aggregateId).collect { ops ->
                _uiState.update { it.copy(opsHistory = ops) }
            }
        }
    }

    /** Enter edit mode for counterparty and notes fields. */
    fun startEditing() {
        _uiState.update { it.copy(isEditing = true) }
    }

    /** Cancel editing and restore original values from the aggregate. */
    fun cancelEditing() {
        val agg = _uiState.value.aggregate
        _uiState.update {
            it.copy(
                isEditing = false,
                editNotes = agg?.userNotes.orEmpty(),
                editCounterparty = agg?.canonicalCounterparty.orEmpty()
            )
        }
    }

    fun updateEditNotes(notes: String) {
        _uiState.update { it.copy(editNotes = notes) }
    }

    fun updateEditCounterparty(counterparty: String) {
        _uiState.update { it.copy(editCounterparty = counterparty) }
    }

    /** Persist edits via [TransactionOperationsUseCase.editField] with audit logging. */
    fun saveEdits() {
        val state = _uiState.value
        val agg = state.aggregate ?: return

        viewModelScope.launch {
            if (state.editNotes != agg.userNotes.orEmpty()) {
                transactionOps.editField(
                    aggregateId,
                    "userNotes",
                    agg.userNotes,
                    state.editNotes.ifBlank { null }
                )
            }
            if (state.editCounterparty != agg.canonicalCounterparty.orEmpty()) {
                transactionOps.editField(
                    aggregateId,
                    "canonicalCounterparty",
                    agg.canonicalCounterparty,
                    state.editCounterparty.ifBlank { null }
                )
            }
            _uiState.update { it.copy(isEditing = false, message = "Changes saved") }
        }
    }

    /** Toggle observation selection for the split dialog. */
    fun toggleObservationSelection(observationId: String) {
        _uiState.update {
            val current = it.selectedObservationIds
            val updated = if (observationId in current) current - observationId else current + observationId
            it.copy(selectedObservationIds = updated)
        }
    }

    fun showSplitDialog() {
        _uiState.update { it.copy(showSplitDialog = true) }
    }

    fun dismissSplitDialog() {
        _uiState.update { it.copy(showSplitDialog = false, selectedObservationIds = emptySet()) }
    }

    /** Execute a split, moving selected observations into a new aggregate. */
    fun confirmSplit() {
        val selected = _uiState.value.selectedObservationIds.toList()
        if (selected.isEmpty()) return

        viewModelScope.launch {
            try {
                transactionOps.split(aggregateId, selected)
                _uiState.update {
                    it.copy(
                        showSplitDialog = false,
                        selectedObservationIds = emptySet(),
                        message = "Split complete"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(message = "Split failed: ${e.message}") }
            }
        }
    }

    fun showMergeDialog() {
        val aggregate = _uiState.value.aggregate ?: return
        _uiState.update {
            it.copy(
                showMergeDialog = true,
                mergeCandidates = emptyList(),
                selectedMergeId = null,
                isLoadingMergeCandidates = true
            )
        }

        viewModelScope.launch {
            try {
                val observations =
                    observationRepository.getObservationsForAggregateOnce(aggregate.aggregateId)
                val candidates = observations.flatMap { observation ->
                    buildList {
                        observation.fpRef?.let {
                            addAll(aggregateRepository.findAggregatesByFpRef(it))
                        }
                        observation.fpAmtDay?.let {
                            addAll(aggregateRepository.findAggregatesByFpAmtDay(it))
                        }
                    }
                }
                    .asSequence()
                    .filter {
                        it.aggregateId != aggregate.aggregateId &&
                            it.canonicalCurrency == aggregate.canonicalCurrency
                    }
                    .distinctBy { it.aggregateId }
                    .sortedWith(
                        compareBy<AggregateEntity> {
                            if (
                                aggregate.canonicalReference != null &&
                                it.canonicalReference == aggregate.canonicalReference
                            ) 0 else 1
                        }.thenByDescending { it.canonicalTimestamp ?: Long.MIN_VALUE }
                    )
                    .toList()

                _uiState.update {
                    it.copy(
                        mergeCandidates = candidates,
                        isLoadingMergeCandidates = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        showMergeDialog = false,
                        isLoadingMergeCandidates = false,
                        message = "Could not load possible matches: ${e.message}"
                    )
                }
            }
        }
    }

    fun selectMergeCandidate(aggregateId: String) {
        if (_uiState.value.mergeCandidates.any { it.aggregateId == aggregateId }) {
            _uiState.update { it.copy(selectedMergeId = aggregateId) }
        }
    }

    fun dismissMergeDialog() {
        _uiState.update {
            it.copy(
                showMergeDialog = false,
                mergeCandidates = emptyList(),
                selectedMergeId = null,
                isLoadingMergeCandidates = false
            )
        }
    }

    fun confirmMerge() {
        val state = _uiState.value
        val sourceAggregateId = state.selectedMergeId ?: return
        if (state.isMerging || sourceAggregateId == aggregateId) return

        viewModelScope.launch {
            _uiState.update { it.copy(isMerging = true) }
            try {
                transactionOps.forceMerge(aggregateId, sourceAggregateId)
                _uiState.update {
                    it.copy(
                        showMergeDialog = false,
                        mergeCandidates = emptyList(),
                        selectedMergeId = null,
                        message = "Transactions merged"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(message = "Merge failed: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isMerging = false) }
            }
        }
    }

    /** Mark a selected observation as duplicate, or mark its aggregate when it is the only one. */
    fun markDuplicate(observationId: String) {
        viewModelScope.launch {
            try {
                transactionOps.markDuplicate(aggregateId, observationId)
                _uiState.update {
                    it.copy(message = "Marked duplicate and excluded it from totals")
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(message = "Failed: ${e.message}") }
            }
        }
    }

    fun restoreDuplicate() {
        viewModelScope.launch {
            try {
                transactionOps.restoreDuplicate(aggregateId)
                _uiState.update { it.copy(message = "Transaction restored to totals") }
            } catch (e: Exception) {
                _uiState.update { it.copy(message = "Restore failed: ${e.message}") }
            }
        }
    }

    fun showCategoryPicker() {
        _uiState.update { it.copy(showCategoryPicker = true) }
    }

    fun dismissCategoryPicker() {
        _uiState.update { it.copy(showCategoryPicker = false) }
    }

    fun confirmCategory(categoryId: String) {
        val aggregate = _uiState.value.aggregate ?: return
        viewModelScope.launch {
            transactionOps.editField(
                aggregateId,
                "categoryId",
                aggregate.categoryId,
                categoryId
            )
            _uiState.update {
                it.copy(showCategoryPicker = false, message = "Category confirmed")
            }
        }
    }

    private fun refreshCategorySuggestion() {
        _uiState.update { state ->
            val aggregate = state.aggregate
            val suggestion = if (aggregate != null && aggregate.categoryId == null) {
                ExpenseCategorySuggester.suggest(
                    direction = aggregate.canonicalDirection,
                    counterparty = aggregate.canonicalCounterparty,
                    rawMessages = state.observations.map { it.rawPayload },
                    categories = state.categories
                )
            } else {
                null
            }
            state.copy(suggestedCategory = suggestion)
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
