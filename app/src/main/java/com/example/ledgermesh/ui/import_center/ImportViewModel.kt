package com.example.ledgermesh.ui.import_center

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ledgermesh.data.db.entity.ImportSessionEntity
import com.example.ledgermesh.data.repository.ImportSessionRepository
import com.example.ledgermesh.ingestion.sms.SmsImportResult
import com.example.ledgermesh.ingestion.sms.SmsImportUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class ImportStep {
    data object Idle : ImportStep()
    data class SmsImporting(val message: String = "Scanning SMS messages...") : ImportStep()
    data class SmsComplete(val result: SmsImportResult) : ImportStep()
    data class Error(val message: String) : ImportStep()
}

data class ImportUiState(
    val step: ImportStep = ImportStep.Idle,
    val recentSessions: List<ImportSessionEntity> = emptyList()
)

@HiltViewModel
class ImportViewModel @Inject constructor(
    private val smsImportUseCase: SmsImportUseCase,
    private val importSessionRepository: ImportSessionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            importSessionRepository.getRecentFlow(10).collect { sessions ->
                _uiState.update { it.copy(recentSessions = sessions) }
            }
        }
    }

    /**
     * Triggers a full SMS inbox scan. Transitions through SmsImporting -> SmsComplete/Error.
     * The caller is responsible for ensuring READ_SMS permission is granted before invoking.
     */
    fun importSms() {
        viewModelScope.launch {
            _uiState.update { it.copy(step = ImportStep.SmsImporting()) }
            try {
                val result = smsImportUseCase.importAll()
                _uiState.update { it.copy(step = ImportStep.SmsComplete(result)) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(step = ImportStep.Error(e.message ?: "SMS import failed"))
                }
            }
        }
    }

    fun reset() {
        _uiState.update { it.copy(step = ImportStep.Idle) }
    }
}
