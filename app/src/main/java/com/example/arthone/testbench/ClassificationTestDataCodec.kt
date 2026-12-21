package com.example.arthone.testbench

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

object ClassificationTestDataCodec {
    val csvHeaders = listOf(
        "test_case_id",
        "sms_sender",
        "sms_body",
        "expected_direction",
        "expected_event_type",
        "expected_amount",
        "expected_merchant",
        "expected_category",
        "expected_subcategory",
        "expected_income_category",
        "expected_income_subcategory",
        "expected_reporting_treatment",
        "expected_review_required",
        "expected_duplicate_status",
        "test_description"
    )

    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = true
    }

    fun parseJson(text: String): DatasetValidation {
        val root = try {
            json.parseToJsonElement(text.removePrefix("\uFEFF"))
        } catch (_: Exception) {
            return DatasetValidation(errors = listOf("Invalid JSON. Check the file syntax and try again."))
        }
        val array = root as? JsonArray
            ?: return DatasetValidation(errors = listOf("JSON root must be an array of test records."))

        val errors = mutableListOf<String>()
        val parsed = mutableListOf<ClassificationTestCase>()
        var invalidCount = 0
        array.forEachIndexed { index, element ->
            val rowNumber = index + 1
            val obj = element as? JsonObject
            if (obj == null) {
                invalidCount++
                errors += "Record $rowNumber is not a JSON object."
                return@forEachIndexed
            }
            val missingFields = csvHeaders.filterNot(obj::containsKey)
            if (missingFields.isNotEmpty()) {
                invalidCount++
                errors += "Record $rowNumber is missing required fields: ${missingFields.joinToString()}."
                return@forEachIndexed
            }
            val record = try {
                json.decodeFromJsonElement<ClassificationTestCase>(obj)
            } catch (_: Exception) {
                invalidCount++
                errors += "Record $rowNumber has an invalid field value or unsupported field."
                return@forEachIndexed
            }
            val recordErrors = validateRecord(record)
            if (recordErrors.isNotEmpty()) {
                invalidCount++
                errors += recordErrors.map { "Record $rowNumber: $it" }
            } else {
                parsed += record
            }
        }
        val duplicates = duplicateIndexes(parsed)
        if (duplicates.isNotEmpty()) {
            errors += "${duplicates.size} duplicate test record(s) found by ID or identical sender/message."
        }
        val nonDuplicates = parsed.filterIndexed { index, _ -> index !in duplicates }
        return DatasetValidation(
            totalCount = array.size,
            validRecords = nonDuplicates,
            invalidCount = invalidCount,
            duplicateCount = duplicates.size,
            errors = errors
        )
    }

    fun parseCsv(text: String): DatasetValidation {
        val rows = try {
            parseCsvRows(text.removePrefix("\uFEFF"))
        } catch (_: IllegalArgumentException) {
            return DatasetValidation(errors = listOf("CSV quoting is invalid. Check commas and quote marks."))
        }
        val nonBlankRows = rows.filter { row -> row.any { it.isNotBlank() } }
        if (nonBlankRows.isEmpty()) {
            return DatasetValidation(errors = listOf("CSV contains no header or records."))
        }
        val headers = nonBlankRows.first().map { it.trim() }
        if (headers != csvHeaders) {
            return DatasetValidation(
                totalCount = (nonBlankRows.size - 1).coerceAtLeast(0),
                invalidCount = (nonBlankRows.size - 1).coerceAtLeast(0),
                errors = listOf("CSV headers do not match the required test dataset columns.")
            )
        }

        val errors = mutableListOf<String>()
        val parsed = mutableListOf<ClassificationTestCase>()
        var invalidCount = 0
        nonBlankRows.drop(1).forEachIndexed { index, row ->
            val rowNumber = index + 2
            if (row.size != headers.size) {
                invalidCount++
                errors += "Row $rowNumber has ${row.size} columns; expected ${headers.size}."
                return@forEachIndexed
            }
            val values = headers.zip(row).toMap()
            val record = try {
                values.toTestCase()
            } catch (_: IllegalArgumentException) {
                invalidCount++
                errors += "Row $rowNumber has an invalid boolean or required field."
                return@forEachIndexed
            }
            val recordErrors = validateRecord(record)
            if (recordErrors.isNotEmpty()) {
                invalidCount++
                errors += recordErrors.map { "Row $rowNumber: $it" }
            } else {
                parsed += record
            }
        }
        val duplicates = duplicateIndexes(parsed)
        if (duplicates.isNotEmpty()) {
            errors += "${duplicates.size} duplicate test record(s) found by ID or identical sender/message."
        }
        val nonDuplicates = parsed.filterIndexed { index, _ -> index !in duplicates }
        return DatasetValidation(
            totalCount = (nonBlankRows.size - 1).coerceAtLeast(0),
            validRecords = nonDuplicates,
            invalidCount = invalidCount,
            duplicateCount = duplicates.size,
            errors = errors
        )
    }

    fun encodeCsv(cases: List<ClassificationTestCase>): String = buildString {
        appendLine(csvHeaders.joinToString(","))
        cases.forEach { case ->
            val values = case.toCsvValues()
            appendLine(csvHeaders.joinToString(",") { header -> csvEscape(values.getValue(header)) })
        }
    }

    fun encodeResultsCsv(results: List<ClassificationTestCaseResult>): String {
        val resultHeaders = csvHeaders + listOf(
            "actual_direction",
            "actual_event_type",
            "actual_amount",
            "actual_raw_counterparty",
            "actual_normalized_merchant",
            "actual_category",
            "actual_subcategory",
            "actual_income_category",
            "actual_income_subcategory",
            "actual_reporting_treatment",
            "actual_review_required",
            "actual_duplicate_status",
            "parser_disposition",
            "parser_profile",
            "parser_pattern",
            "extraction_confidence_percent",
            "case_status",
            "mismatches",
            "unsupported_fields",
            "parse_error"
        )
        return buildString {
            appendLine(resultHeaders.joinToString(","))
            results.forEach { result ->
                val testCase = result.testCase
                val values = testCase.toCsvValues() + mapOf(
                    "actual_direction" to result.actualDirection.orEmpty(),
                    "actual_event_type" to result.actualEventType.orEmpty(),
                    "actual_amount" to result.actualAmount.orEmpty(),
                    "actual_raw_counterparty" to result.actualRawCounterparty.orEmpty(),
                    "actual_normalized_merchant" to result.actualNormalizedMerchant.orEmpty(),
                    "actual_category" to result.actualCategory.orEmpty(),
                    "actual_subcategory" to result.actualSubcategory.orEmpty(),
                    "actual_income_category" to result.actualIncomeCategory.orEmpty(),
                    "actual_income_subcategory" to result.actualIncomeSubcategory.orEmpty(),
                    "actual_reporting_treatment" to result.actualReportingTreatment.orEmpty(),
                    "actual_review_required" to result.actualReviewRequired?.toString().orEmpty(),
                    "actual_duplicate_status" to result.actualDuplicateStatus?.toString().orEmpty(),
                    "parser_disposition" to result.parserDisposition.name,
                    "parser_profile" to result.parserProfile.orEmpty(),
                    "parser_pattern" to result.parserPattern.orEmpty(),
                    "extraction_confidence_percent" to result.extractionConfidencePercent?.toString().orEmpty(),
                    "case_status" to if (!result.hasAssertions) "UNSCORED" else if (result.passed) "PASS" else "FAIL",
                    "mismatches" to result.fieldChecks
                        .filter { it.status == FieldCheckStatus.MISMATCH }
                        .joinToString("|") { it.field },
                    "unsupported_fields" to result.fieldChecks
                        .filter { it.status == FieldCheckStatus.UNSUPPORTED }
                        .joinToString("|") { it.field },
                    "parse_error" to result.parseError.orEmpty()
                )
                appendLine(resultHeaders.joinToString(",") { header -> csvEscape(values[header].orEmpty()) })
            }
        }
    }

    fun validatePaste(lines: List<Pair<String, String>>): DatasetValidation {
        val parsed = lines.mapIndexed { index, (sender, body) ->
            ClassificationTestCase(
                testCaseId = "PASTE-${(index + 1).toString().padStart(3, '0')}",
                smsSender = sender,
                smsBody = body,
                testDescription = "Unscored pasted SMS"
            )
        }
        val errors = parsed.flatMapIndexed { index, record ->
            validateRecord(record).map { "Message ${index + 1}: $it" }
        }
        val invalidIndexes = parsed.indices.filter { index -> validateRecord(parsed[index]).isNotEmpty() }.toSet()
        val duplicates = duplicateIndexes(parsed.filterIndexed { index, _ -> index !in invalidIndexes })
        val usable = parsed.filterIndexed { index, _ -> index !in invalidIndexes }
            .filterIndexed { index, _ -> index !in duplicates }
        return DatasetValidation(
            totalCount = parsed.size,
            validRecords = usable,
            invalidCount = invalidIndexes.size,
            duplicateCount = duplicates.size,
            errors = errors + if (duplicates.isNotEmpty()) {
                listOf("${duplicates.size} duplicate pasted message(s) found.")
            } else {
                emptyList()
            }
        )
    }

    fun hasSensitiveContent(record: ClassificationTestCase): Boolean =
        sensitivePattern.containsMatchIn(record.smsBody)

    fun expectedAmountMinor(amount: String?): Long? = amount?.let {
        BigDecimal(it)
            .setScale(2, RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()
    }

    private fun validateRecord(record: ClassificationTestCase): List<String> = buildList {
        if (record.testCaseId.isBlank()) add("Test case ID cannot be blank.")
        if (record.smsSender.isBlank()) add("SMS sender cannot be blank.")
        if (record.smsBody.isBlank()) add("SMS body cannot be blank.")
        if (record.testDescription.isBlank()) add("Test description cannot be blank.")
        record.expectedDirection?.let {
            if (it !in setOf("DEBIT", "CREDIT", "UNKNOWN")) add("Expected direction is not supported.")
        }
        record.expectedAmount?.let {
            try {
                val value = BigDecimal(it)
                if (value.signum() <= 0) add("Expected amount must be greater than zero.")
                if (value.scale() > 2) add("Expected amount can have at most two decimal places.")
                value.movePointRight(2).longValueExact()
            } catch (_: Exception) {
                add("Expected amount is not a valid INR amount.")
            }
        }
        if (hasSensitiveContent(record)) {
            add("Message appears to contain an OTP, credential, government ID, or long personal identifier; synthetic data only.")
        }
    }

    private fun duplicateIndexes(cases: List<ClassificationTestCase>): Set<Int> {
        val seenIds = mutableSetOf<String>()
        val seenMessages = mutableSetOf<String>()
        val duplicates = mutableSetOf<Int>()
        cases.forEachIndexed { index, record ->
            val id = record.testCaseId.trim().lowercase(Locale.ROOT)
            val message = record.smsSender.trim().lowercase(Locale.ROOT) + "\u0000" +
                record.smsBody.trim().lowercase(Locale.ROOT)
            if (!seenIds.add(id) || !seenMessages.add(message)) duplicates += index
        }
        return duplicates
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var afterQuote = false
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (quoted) {
                if (char == '"') {
                    if (index + 1 < text.length && text[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else {
                        quoted = false
                        afterQuote = true
                    }
                } else {
                    field.append(char)
                }
            } else {
                when (char) {
                    '"' -> {
                        if (field.isNotEmpty() || afterQuote) {
                            throw IllegalArgumentException("Unexpected quote.")
                        }
                        quoted = true
                    }
                    ',' -> {
                        row += field.toString()
                        field.clear()
                        afterQuote = false
                    }
                    '\r' -> {
                        if (index + 1 < text.length && text[index + 1] == '\n') index++
                        row += field.toString()
                        rows += row
                        row = mutableListOf()
                        field.clear()
                        afterQuote = false
                    }
                    '\n' -> {
                        row += field.toString()
                        rows += row
                        row = mutableListOf()
                        field.clear()
                        afterQuote = false
                    }
                    else -> {
                        if (afterQuote) throw IllegalArgumentException("Unexpected data after quote.")
                        field.append(char)
                    }
                }
            }
            index++
        }
        if (quoted) throw IllegalArgumentException("Unclosed quoted field.")
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            rows += row
        }
        return rows
    }

    private fun Map<String, String>.toTestCase(): ClassificationTestCase {
        fun optional(name: String): String? = getValue(name).trim().ifEmpty { null }
        fun optionalBoolean(name: String): Boolean? = optional(name)?.let {
            when (it.lowercase(Locale.ROOT)) {
                "true" -> true
                "false" -> false
                else -> throw IllegalArgumentException("Invalid boolean.")
            }
        }
        return ClassificationTestCase(
            testCaseId = getValue("test_case_id").trim(),
            smsSender = getValue("sms_sender").trim(),
            smsBody = getValue("sms_body"),
            expectedDirection = optional("expected_direction"),
            expectedEventType = optional("expected_event_type"),
            expectedAmount = optional("expected_amount"),
            expectedMerchant = optional("expected_merchant"),
            expectedCategory = optional("expected_category"),
            expectedSubcategory = optional("expected_subcategory"),
            expectedIncomeCategory = optional("expected_income_category"),
            expectedIncomeSubcategory = optional("expected_income_subcategory"),
            expectedReportingTreatment = optional("expected_reporting_treatment"),
            expectedReviewRequired = optionalBoolean("expected_review_required"),
            expectedDuplicateStatus = optionalBoolean("expected_duplicate_status"),
            testDescription = getValue("test_description").trim()
        )
    }

    private fun ClassificationTestCase.toCsvValues(): Map<String, String> = mapOf(
        "test_case_id" to testCaseId,
        "sms_sender" to smsSender,
        "sms_body" to smsBody,
        "expected_direction" to expectedDirection.orEmpty(),
        "expected_event_type" to expectedEventType.orEmpty(),
        "expected_amount" to expectedAmount.orEmpty(),
        "expected_merchant" to expectedMerchant.orEmpty(),
        "expected_category" to expectedCategory.orEmpty(),
        "expected_subcategory" to expectedSubcategory.orEmpty(),
        "expected_income_category" to expectedIncomeCategory.orEmpty(),
        "expected_income_subcategory" to expectedIncomeSubcategory.orEmpty(),
        "expected_reporting_treatment" to expectedReportingTreatment.orEmpty(),
        "expected_review_required" to expectedReviewRequired?.toString().orEmpty(),
        "expected_duplicate_status" to expectedDuplicateStatus?.toString().orEmpty(),
        "test_description" to testDescription
    )

    private fun csvEscape(value: String): String {
        return if (value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private val sensitivePattern = Regex(
        pattern = """(?i)\b(?:otp|one[- ]time password|password|aadhaar|aadhar|pan(?: number| no\.?)?)\b|\b\d{10,}\b"""
    )
}
