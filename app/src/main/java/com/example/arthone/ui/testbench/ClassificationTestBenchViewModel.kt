package com.example.arthone.ui.testbench

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.arthone.testbench.ClassificationTestCase
import com.example.arthone.testbench.ClassificationTestDataCodec
import com.example.arthone.testbench.ClassificationTestRun
import com.example.arthone.testbench.ClassificationTestRunner
import com.example.arthone.testbench.DatasetValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject

private val testRunJsonFormat = Json {
    prettyPrint = true
    explicitNulls = true
}

data class ClassificationTestBenchUiState(
    val validation: DatasetValidation? = null,
    val run: ClassificationTestRun? = null,
    val pastedMessages: String = "",
    val syntheticDataConfirmed: Boolean = false,
    val isBusy: Boolean = false,
    val message: String? = null
)

enum class TestBenchFileFormat {
    JSON,
    CSV
}

@HiltViewModel
class ClassificationTestBenchViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val testRunner: ClassificationTestRunner
) : ViewModel() {

    private val _uiState = MutableStateFlow(ClassificationTestBenchUiState())
    val uiState: StateFlow<ClassificationTestBenchUiState> = _uiState.asStateFlow()

    fun setSyntheticDataConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(syntheticDataConfirmed = confirmed) }
    }

    fun loadBuiltInDataset() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            try {
                val validation = withContext(Dispatchers.IO) {
                    context.assets.open(BUILT_IN_DATASET).bufferedReader().use {
                        ClassificationTestDataCodec.parseJson(it.readText())
                    }
                }
                if (!validation.isValid || validation.validCount != BASELINE_COUNT) {
                    throw IllegalStateException(
                        "Built-in baseline validation failed: ${validation.validCount} valid of " +
                            "${validation.totalCount} records."
                    )
                }
                _uiState.update {
                    it.copy(
                        validation = validation,
                        run = null,
                        syntheticDataConfirmed = true,
                        isBusy = false,
                        message = "Loaded the synthetic 50-message baseline."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        message = "Could not load built-in dataset: ${e.message ?: "unknown error"}"
                    )
                }
            }
        }
    }

    fun importFile(uri: Uri, format: TestBenchFileFormat) {
        if (!_uiState.value.syntheticDataConfirmed) {
            _uiState.update {
                it.copy(message = "Confirm that the file contains synthetic test messages only.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            try {
                val text = withContext(Dispatchers.IO) { readText(uri) }
                val validation = withContext(Dispatchers.Default) {
                    when (format) {
                        TestBenchFileFormat.JSON -> ClassificationTestDataCodec.parseJson(text)
                        TestBenchFileFormat.CSV -> ClassificationTestDataCodec.parseCsv(text)
                    }
                }
                _uiState.update {
                    it.copy(
                        validation = validation,
                        run = null,
                        isBusy = false,
                        message = validation.errors.firstOrNull()
                            ?: "Validated ${validation.validCount} test message(s)."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        message = "Import failed: ${e.message ?: "could not read the selected file"}"
                    )
                }
            }
        }
    }

    fun updatePastedMessages(value: String) {
        _uiState.update { it.copy(pastedMessages = value) }
    }

    fun addPastedMessages() {
        if (!_uiState.value.syntheticDataConfirmed) {
            _uiState.update {
                it.copy(message = "Confirm that pasted messages are synthetic test data only.")
            }
            return
        }
        val blocks = _uiState.value.pastedMessages
            .lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map { line ->
                val delimiter = line.indexOf('|')
                if (delimiter > 0) {
                    line.substring(0, delimiter).trim() to line.substring(delimiter + 1).trim()
                } else {
                    "SYNTHETIC-PASTE" to line
                }
            }
            .toList()
        if (blocks.isEmpty()) {
            _uiState.update { it.copy(message = "Paste one synthetic SMS per line before adding.") }
            return
        }
        val validation = ClassificationTestDataCodec.validatePaste(blocks)
        _uiState.update {
            it.copy(
                validation = validation,
                run = null,
                message = validation.errors.firstOrNull() ?: "Added ${validation.validCount} unscored message(s)."
            )
        }
    }

    fun runClassificationTest() {
        val state = _uiState.value
        val validation = state.validation
        if (!state.syntheticDataConfirmed) {
            _uiState.update { it.copy(message = "Confirm synthetic-only data before running tests.") }
            return
        }
        if (validation == null || !validation.isValid) {
            _uiState.update { it.copy(message = "Load or import a valid dataset before running tests.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null, run = null) }
            try {
                val run = withContext(Dispatchers.Default) {
                    testRunner.run(validation.validRecords)
                }
                _uiState.update {
                    it.copy(
                        run = run,
                        isBusy = false,
                        message = "Processed ${run.results.size} message(s) in memory; no ledger data was written."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        message = "Classification run failed: ${e.message ?: "unknown error"}"
                    )
                }
            }
        }
    }

    fun exportResults(uri: Uri, format: TestBenchFileFormat) {
        val run = _uiState.value.run
        if (run == null) {
            _uiState.update { it.copy(message = "Run the test dataset before exporting results.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            try {
                val output = when (format) {
                    TestBenchFileFormat.CSV -> ClassificationTestDataCodec.encodeResultsCsv(run.results)
                    TestBenchFileFormat.JSON -> testRunJsonFormat.encodeToString(run)
                }
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: throw IOException("Could not open the selected destination.")
                    stream.bufferedWriter().use { it.write(output) }
                }
                _uiState.update { it.copy(isBusy = false, message = "Test results exported.") }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        message = "Export failed: ${e.message ?: "could not write results"}"
                    )
                }
            }
        }
    }

    fun resetTestData() {
        _uiState.value = ClassificationTestBenchUiState()
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun readText(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected file.")
        return stream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8_192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_IMPORT_BYTES) {
                    throw IOException("Test dataset exceeds the 1 MB import limit.")
                }
                output.write(buffer, 0, read)
            }
            output.toByteArray().toString(Charsets.UTF_8)
        }
    }

    companion object {
        private const val BUILT_IN_DATASET = "SMS-TEST-DATASET-50.json"
        private const val BASELINE_COUNT = 50
        private const val MAX_IMPORT_BYTES = 1_000_000
    }
}
