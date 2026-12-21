package com.example.arthone.ui.testbench

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.arthone.testbench.ClassificationTestCase
import com.example.arthone.testbench.ClassificationTestCaseResult
import com.example.arthone.testbench.ClassificationTestRun
import com.example.arthone.testbench.FieldCheck
import com.example.arthone.testbench.FieldCheckStatus
import com.example.arthone.testbench.TestMetric

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ClassificationTestBenchScreen(
    onNavigateBack: () -> Unit,
    viewModel: ClassificationTestBenchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingImportFormat by remember { mutableStateOf(TestBenchFileFormat.JSON) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.importFile(it, pendingImportFormat) }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let { viewModel.exportResults(it, TestBenchFileFormat.CSV) }
    }
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let { viewModel.exportResults(it, TestBenchFileFormat.JSON) }
    }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Classification Test Bench") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Synthetic test data only",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            "No device SMS are read. Runs stay in memory and never write to the ledger. " +
                                "Do not import or paste real customer messages, account numbers, OTPs, or identifiers.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            item {
                Text("Dataset", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Load the fixed baseline, import labeled JSON/CSV, or paste unlabeled messages for parser-only checks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isBusy,
                        onClick = viewModel::loadBuiltInDataset
                    ) {
                        Text("Load 50-message baseline")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isBusy,
                        onClick = {
                            pendingImportFormat = TestBenchFileFormat.JSON
                            importLauncher.launch(arrayOf("application/json", "text/*"))
                        }
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Text("Import JSON")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isBusy,
                        onClick = {
                            pendingImportFormat = TestBenchFileFormat.CSV
                            importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*"))
                        }
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Text("Import CSV")
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.setSyntheticDataConfirmed(!uiState.syntheticDataConfirmed)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = uiState.syntheticDataConfirmed,
                        onCheckedChange = viewModel::setSyntheticDataConfirmed
                    )
                    Text(
                        "I confirm imported or pasted messages are synthetic test data only.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.pastedMessages,
                    onValueChange = viewModel::updatePastedMessages,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Paste synthetic SMS messages") },
                    supportingText = { Text("One message per line. Optional format: SENDER|message body.") },
                    minLines = 3,
                    maxLines = 7,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.isBusy,
                    onClick = viewModel::addPastedMessages
                ) {
                    Text("Add pasted messages (unscored)")
                }
            }

            uiState.validation?.let { validation ->
                item {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Import validation", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${validation.totalCount} total  •  ${validation.validCount} valid  •  " +
                                    "${validation.invalidCount} invalid  •  ${validation.duplicateCount} duplicate records",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            validation.errors.take(5).forEach { error ->
                                Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isBusy &&
                            uiState.syntheticDataConfirmed &&
                            uiState.validation?.isValid == true,
                        onClick = viewModel::runClassificationTest
                    ) {
                        if (uiState.isBusy) {
                            CircularProgressIndicator()
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Text("Run Classification Test")
                        }
                    }
                    OutlinedButton(
                        enabled = !uiState.isBusy,
                        onClick = viewModel::resetTestData
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null)
                        Text("Reset")
                    }
                }
            }

            uiState.run?.let { run ->
                item {
                    RunSummary(run)
                }
                item {
                    FailureAnalysis(run)
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            enabled = !uiState.isBusy,
                            onClick = { exportLauncher.launch("classification-test-results.csv") }
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Text("Export CSV")
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            enabled = !uiState.isBusy,
                            onClick = { exportJsonLauncher.launch("classification-test-results.json") }
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Text("Export JSON")
                        }
                    }
                }
                item {
                    Text("Detailed results", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
                items(run.results, key = { it.testCase.testCaseId }) { result ->
                    ResultRow(result)
                }
            }
        }
    }
}

@Composable
private fun RunSummary(run: ClassificationTestRun) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Run results", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "${run.results.size} cases  •  ${run.passedCount} passed  •  ${run.failedCount} failed  •  " +
                    "${run.unscoredCount} unscored",
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                "End-to-end accuracy: ${run.overallAccuracyPercent?.let { "$it%" } ?: "N/A"}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            HorizontalDivider()
            run.metrics.forEach { metric -> MetricRow(metric) }
            Spacer(Modifier.height(2.dp))
            Text(
                "N/A means the production classifier does not currently return that field. " +
                    "It is not counted as a pass; unsupported expected fields keep the test case failing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricRow(metric: TestMetric) {
    val accuracy = metric.accuracyPercent?.let { "$it%" } ?: "N/A"
    val coverage = metric.coveragePercent?.let { "$it% coverage" } ?: "not applicable"
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(metric.name, style = MaterialTheme.typography.bodyMedium)
            Text(accuracy, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        Text(
            "${metric.matchedCount}/${metric.expectedCount} exact matches  •  $coverage  •  " +
                "${metric.mismatchCount} mismatches  •  ${metric.unsupportedCount} unsupported",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class FailureGroup(val name: String, val count: Int)

@Composable
private fun FailureAnalysis(run: ClassificationTestRun) {
    val results = run.results
    val groups = listOf(
        FailureGroup("Wrong debit/credit direction", results.count { it.check("direction")?.status == FieldCheckStatus.MISMATCH }),
        FailureGroup("Wrong transaction type", results.count { it.check("event_type")?.isIssue() == true }),
        FailureGroup("Wrong expense category", results.count { it.check("category")?.isIssue() == true }),
        FailureGroup("Wrong income category", results.count { it.check("income_category")?.isIssue() == true }),
        FailureGroup(
            "Wrong subcategory",
            results.count { it.check("subcategory")?.isIssue() == true || it.check("income_subcategory")?.isIssue() == true }
        ),
        FailureGroup(
            "Incorrect income / expense reporting",
            results.count { it.check("reporting_treatment")?.isIssue() == true }
        ),
        FailureGroup(
            "Missed refund",
            results.count {
                it.testCase.expectedEventType in setOf("REFUND", "TRANSACTION_REVERSAL") &&
                    it.check("event_type")?.isIssue() == true
            }
        ),
        FailureGroup(
            "Missed transfer",
            results.count {
                it.testCase.expectedEventType == "INTERNAL_ACCOUNT_TRANSFER" &&
                    it.check("event_type")?.isIssue() == true
            }
        ),
        FailureGroup("Incorrect duplicate handling", results.count { it.check("duplicate_status")?.isIssue() == true }),
        FailureGroup("Incorrect manual-review decision", results.count { it.check("review_required")?.isIssue() == true })
    )
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Failure analysis", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            groups.forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(group.name, style = MaterialTheme.typography.bodyMedium)
                    Text(group.count.toString(), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ResultRow(result: ClassificationTestCaseResult) {
    var expanded by remember(result.testCase.testCaseId) { mutableStateOf(false) }
    val failedChecks = result.fieldChecks.filter { it.isIssue() }
    val statusText = when {
        !result.hasAssertions -> "UNSCORED"
        result.passed -> "PASS"
        else -> "FAIL"
    }
    val statusColor = when (statusText) {
        "PASS" -> MaterialTheme.colorScheme.primary
        "FAIL" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${result.testCase.testCaseId} · ${result.testCase.testDescription}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    result.testCase.smsBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (statusText == "PASS") Icons.Default.CheckCircle else Icons.Default.Close,
                    contentDescription = statusText,
                    tint = statusColor
                )
                Text(statusText, color = statusColor, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (failedChecks.isNotEmpty()) {
            Text(
                failedChecks.joinToString { it.field },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            Text("Expected", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            result.testCase.expectedSummary().forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(4.dp))
            Text("Actual production output", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            result.actualSummary().forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            Text(
                "Parser profile / pattern: ${result.parserProfile ?: "none"} / ${result.parserPattern ?: "none"}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Extraction confidence: ${result.extractionConfidencePercent?.let { "$it%" } ?: "not produced"}; " +
                    "category confidence and classifier rule ID are not exposed by the current suggester.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            result.parseError?.let {
                Text("Parser result: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (failedChecks.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Suggested correction: expected values are shown above for comparison only; no transaction is changed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                failedChecks.forEach { FieldCheckLine(it) }
            }
        }
        HorizontalDivider(Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun FieldCheckLine(check: FieldCheck) {
    val actualValue = check.actual ?: if (check.status == FieldCheckStatus.UNSUPPORTED) "not exposed" else "null"
    Text(
        "${check.field}: expected ${check.expected ?: "null"}, actual $actualValue (${check.status.name.lowercase()})",
        style = MaterialTheme.typography.bodySmall,
        color = if (check.isIssue()) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun ClassificationTestCaseResult.check(field: String): FieldCheck? =
    fieldChecks.firstOrNull { it.field == field }

private fun FieldCheck.isIssue(): Boolean =
    status == FieldCheckStatus.MISMATCH || status == FieldCheckStatus.UNSUPPORTED

private fun ClassificationTestCase.expectedSummary(): List<String> = listOf(
    "Direction: ${expectedDirection ?: "null"}",
    "Event: ${expectedEventType ?: "null"}",
    "Amount: ${expectedAmount?.let { "₹$it" } ?: "null"}",
    "Merchant: ${expectedMerchant ?: "not applicable"}",
    "Expense category: ${expectedCategory ?: "null"} / ${expectedSubcategory ?: "null"}",
    "Income category: ${expectedIncomeCategory ?: "null"} / ${expectedIncomeSubcategory ?: "null"}",
    "Reporting: ${expectedReportingTreatment ?: "null"}; review: ${expectedReviewRequired ?: "null"}; " +
        "duplicate: ${expectedDuplicateStatus ?: "null"}"
)

private fun ClassificationTestCaseResult.actualSummary(): List<String> = listOf(
    "Direction: ${actualDirection ?: "null"}",
    "Event: ${actualEventType ?: "not supported"}",
    "Amount: ${actualAmount?.let { "₹$it" } ?: "null"}",
    "Raw counterparty: ${actualRawCounterparty ?: "null"}",
    "Normalized merchant: ${actualNormalizedMerchant ?: "null"}",
    "Expense category: ${actualCategory ?: "null"} / ${actualSubcategory ?: "null"}",
    "Income category: ${actualIncomeCategory ?: "not supported"} / ${actualIncomeSubcategory ?: "not supported"}",
    "Reporting: ${actualReportingTreatment ?: "not supported"}; review: ${actualReviewRequired ?: "not supported"}; " +
        "duplicate: ${actualDuplicateStatus ?: "not supported"}"
)
