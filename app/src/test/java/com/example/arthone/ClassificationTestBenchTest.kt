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
        assertNull(validation.validRecords.first { it.testCaseId == "EVT-010" }.expectedMerchant)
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
        val duplicateAlert = run.results.first { it.testCase.testCaseId == "EDGE-047" }
        val cashDeposit = run.results.first { it.testCase.testCaseId == "EVT-010" }
        val refund = run.results.first { it.testCase.testCaseId == "EDGE-041" }
        val income = run.results.first { it.testCase.testCaseId == "INC-001" }
        val eventMetric = run.metrics.first { it.name == "Event detection" }
        val incomeMetric = run.metrics.first { it.name == "Income classification accuracy" }
        val duplicateMetric = run.metrics.first { it.name == "Duplicate detection accuracy" }
        val directionMetric = run.metrics.first { it.name == "Direction detection" }
        val amountMetric = run.metrics.first { it.name == "Amount extraction" }
        val merchantMetric = run.metrics.first { it.name == "Merchant extraction" }
        assertEquals(50, run.results.size)
        assertEquals(0, run.passedCount)
        assertEquals(50, run.failedCount)
        assertEquals(48, directionMetric.matchedCount)
        assertEquals(0, directionMetric.mismatchCount)
        assertEquals(48, amountMetric.matchedCount)
        assertEquals(0, amountMetric.mismatchCount)
        assertEquals(39, merchantMetric.matchedCount)
        assertEquals(9, merchantMetric.mismatchCount)
        assertEquals("DEBIT", grocery.actualDirection)
        assertEquals("1240.50", grocery.actualAmount)
        assertEquals("RAVI GROCERY via UPI", grocery.actualRawCounterparty)
        assertEquals("RAVI GROCERY", grocery.actualNormalizedMerchant)
        assertEquals("RAVI GROCERY for UPI purchase", duplicateAlert.actualRawCounterparty)
        assertEquals("RAVI GROCERY", duplicateAlert.actualNormalizedMerchant)
        assertEquals(
            FieldCheckStatus.MATCH,
            duplicateAlert.fieldChecks.first { it.field == "merchant" }.status
        )
        assertEquals("own bank account", cashDeposit.actualRawCounterparty)
        assertEquals("own bank account", cashDeposit.actualNormalizedMerchant)
        assertEquals("AMAZON", refund.actualNormalizedMerchant)
        assertEquals(
            FieldCheckStatus.NOT_ASSERTED,
            cashDeposit.fieldChecks.first { it.field == "merchant" }.status
        )
        val resultHeaders = ClassificationTestDataCodec.encodeResultsCsv(run.results)
            .lineSequence()
            .first()
        assertTrue(resultHeaders.contains("actual_raw_counterparty"))
        assertTrue(resultHeaders.contains("actual_normalized_merchant"))
        assertEquals("CREDIT", income.actualDirection)
        assertEquals("82000.00", income.actualAmount)
        assertEquals(
            "PENDING_TRANSACTION",
            run.results.first { it.testCase.testCaseId == "EDGE-048" }.parserDisposition.name
        )
        assertEquals(
            "FAILED_PAYMENT",
            run.results.first { it.testCase.testCaseId == "EDGE-049" }.parserDisposition.name
        )
        assertEquals(
            "NON_FINANCIAL",
            run.results.first { it.testCase.testCaseId == "EDGE-050" }.parserDisposition.name
        )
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
