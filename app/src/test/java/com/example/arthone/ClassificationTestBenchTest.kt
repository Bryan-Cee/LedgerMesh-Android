package com.example.arthone

import com.example.arthone.domain.usecase.FingerprintGenerator
import com.example.arthone.ingestion.sms.SmsParser
import com.example.arthone.testbench.ClassificationTestDataCodec
import com.example.arthone.testbench.ClassificationTestRunner
import com.example.arthone.testbench.FieldCheckStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ClassificationTestBenchTest {

    @Test
    fun baselineHasExactlyFiftyUniqueMessagesInRequiredGroups() {
        val validation = ClassificationTestDataCodec.parseJson(baselineJson())

        assertTrue(validation.errors.toString(), validation.isValid)
        assertEquals(50, validation.totalCount)
        assertEquals(50, validation.validCount)
        assertEquals(0, validation.invalidCount)
        assertEquals(0, validation.duplicateCount)
        assertEquals(20, validation.validRecords.count { it.testCaseId.startsWith("EXP-") })
        assertEquals(10, validation.validRecords.count { it.testCaseId.startsWith("INC-") })
        assertEquals(10, validation.validRecords.count { it.testCaseId.startsWith("EVT-") })
        assertEquals(10, validation.validRecords.count { it.testCaseId.startsWith("EDGE-") })
        assertEquals(50, validation.validRecords.map { it.smsBody }.toSet().size)
        assertEquals(1, validation.validRecords.count { it.expectedDuplicateStatus == true })
    }

    @Test
    fun csvDatasetRoundTripsAllFiftyCasesAndExactPaiseAmounts() {
        val jsonValidation = ClassificationTestDataCodec.parseJson(baselineJson())
        val csv = ClassificationTestDataCodec.encodeCsv(jsonValidation.validRecords)
        val csvValidation = ClassificationTestDataCodec.parseCsv(csv)

        assertTrue(csvValidation.errors.toString(), csvValidation.isValid)
        assertEquals(50, csvValidation.validCount)
        val originalAmounts = jsonValidation.validRecords.map { it.expectedAmount }
        val csvAmounts = csvValidation.validRecords.map { it.expectedAmount }
        assertEquals(
            originalAmounts.map { ClassificationTestDataCodec.expectedAmountMinor(it) },
            csvAmounts.map { ClassificationTestDataCodec.expectedAmountMinor(it) }
        )
        assertEquals(
            jsonValidation.validRecords.map { it.smsBody },
            csvValidation.validRecords.map { it.smsBody }
        )
    }

    @Test
    fun checkedInCsvAssetMatchesCanonicalJsonBaseline() {
        val jsonValidation = ClassificationTestDataCodec.parseJson(baselineJson())
        val csvValidation = ClassificationTestDataCodec.parseCsv(
            File("src/main/assets/SMS-TEST-DATASET-50.csv").readText(Charsets.UTF_8)
        )

        assertTrue(csvValidation.errors.toString(), csvValidation.isValid)
        assertEquals(jsonValidation.validRecords, csvValidation.validRecords)
    }

    @Test
    fun realParserAndCategorySuggesterRunWithoutInventingUnsupportedFields() {
        val cases = ClassificationTestDataCodec.parseJson(baselineJson()).validRecords
        val run = ClassificationTestRunner(SmsParser(FingerprintGenerator())).run(cases)
        val grocery = run.results.first { it.testCase.testCaseId == "EXP-001" }
        val income = run.results.first { it.testCase.testCaseId == "INC-001" }
        val eventMetric = run.metrics.first { it.name == "Event detection" }
        val incomeMetric = run.metrics.first { it.name == "Income classification accuracy" }
        val duplicateMetric = run.metrics.first { it.name == "Duplicate detection accuracy" }
        assertEquals(50, run.results.size)
        assertEquals("DEBIT", grocery.actualDirection)
        assertEquals("1240.50", grocery.actualAmount)
        assertEquals("CREDIT", income.actualDirection)
        assertEquals("82000.00", income.actualAmount)
        assertTrue(grocery.fieldChecks.any { it.status == FieldCheckStatus.UNSUPPORTED })
        assertEquals(50, eventMetric.unsupportedCount)
        assertNull(eventMetric.accuracyPercent)
        assertEquals(incomeMetric.expectedCount, incomeMetric.unsupportedCount)
        assertEquals(10, incomeMetric.expectedCount)
        assertNull(incomeMetric.accuracyPercent)
        assertEquals(50, duplicateMetric.unsupportedCount)
        assertNull(duplicateMetric.accuracyPercent)
        assertFalse(run.results.any { it.passed })
    }

    @Test
    fun importValidationRejectsDuplicateRecordsAndPersonalIdentifiers() {
        val sensitive = "[${jsonRecord("SYN-001", "Rs. 100 credited; one-time password 123456", "sensitive")}]"
        val duplicate = "[${jsonRecord("SYN-001", "Rs. 100 debited", "first")}," +
            "${jsonRecord("SYN-001", "Rs. 200 debited", "duplicate ID")}]"

        val sensitiveValidation = ClassificationTestDataCodec.parseJson(sensitive)
        val duplicateValidation = ClassificationTestDataCodec.parseJson(duplicate)

        assertEquals(0, sensitiveValidation.validCount)
        assertEquals(1, sensitiveValidation.invalidCount)
        assertEquals(1, duplicateValidation.duplicateCount)
        assertFalse(duplicateValidation.isValid)
    }

    private fun baselineJson(): String =
        File("src/main/assets/SMS-TEST-DATASET-50.json").readText(Charsets.UTF_8)

    private fun jsonRecord(id: String, body: String, description: String): String = """
        {
          "test_case_id":"$id",
          "sms_sender":"SYN",
          "sms_body":"$body",
          "expected_direction":null,
          "expected_event_type":null,
          "expected_amount":null,
          "expected_merchant":null,
          "expected_category":null,
          "expected_subcategory":null,
          "expected_income_category":null,
          "expected_income_subcategory":null,
          "expected_reporting_treatment":null,
          "expected_review_required":null,
          "expected_duplicate_status":null,
          "test_description":"$description"
        }
    """.trimIndent()
}
