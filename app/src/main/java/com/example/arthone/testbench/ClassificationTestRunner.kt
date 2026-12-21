package com.example.arthone.testbench

import com.example.arthone.data.db.entity.CategoryEntity
import com.example.arthone.domain.model.TransactionDirection
import com.example.arthone.domain.usecase.ExpenseCategorySuggester
import com.example.arthone.ingestion.sms.SmsMessage
import com.example.arthone.ingestion.sms.SmsParser
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import javax.inject.Inject

class ClassificationTestRunner @Inject constructor(
    private val smsParser: SmsParser
) {
    fun run(cases: List<ClassificationTestCase>): ClassificationTestRun {
        val results = cases.mapIndexed { index, testCase ->
            val parsed = smsParser.parse(
                sms = SmsMessage(
                    id = index.toLong() + 1,
                    sender = testCase.smsSender,
                    body = testCase.smsBody,
                    dateMillis = TEST_TIMESTAMP_MILLIS + index * 60_000L
                ),
                importSessionId = TEST_IMPORT_SESSION
            )
            val observation = parsed.observation
            val suggestion = observation?.let {
                ExpenseCategorySuggester.suggest(
                    direction = it.direction,
                    counterparty = it.counterparty,
                    rawMessages = listOf(testCase.smsBody),
                    categories = TestCategoryCatalog.categories
                )
            }
            val categoryParent = suggestion?.parentCategoryId?.let { parentId ->
                TestCategoryCatalog.categories.firstOrNull { it.categoryId == parentId }
            }
            val extractedFields = parsed.extractedFields
            val actualDirection = (observation?.direction ?: extractedFields?.direction)?.name
            val actualAmount = (observation?.amountMinor ?: extractedFields?.amountMinor)?.let { minor ->
                BigDecimal.valueOf(minor, 2).setScale(2).toPlainString()
            }
            val actualRawCounterparty = (observation?.counterparty ?: extractedFields?.rawCounterparty)
                ?.trim()
                ?.ifEmpty { null }
            val actualNormalizedMerchant = extractedFields?.normalizedMerchant
                ?.trim()
                ?.ifEmpty { null }
            val actualCategory = categoryParent?.name ?: suggestion?.name
            val actualSubcategory = suggestion?.takeIf { categoryParent != null }?.name
            val checks = buildList {
                add(check("direction", testCase.expectedDirection, actualDirection))
                add(check("event_type", testCase.expectedEventType, null, supported = false))
                add(check("amount", normalizeAmount(testCase.expectedAmount), actualAmount))
                add(
                    check(
                        "merchant",
                        normalizeText(testCase.expectedMerchant),
                        normalizeText(actualNormalizedMerchant)
                    )
                )
                add(check("category", normalizeText(testCase.expectedCategory), normalizeText(actualCategory)))
                add(check("subcategory", normalizeText(testCase.expectedSubcategory), normalizeText(actualSubcategory)))
                add(check("income_category", normalizeText(testCase.expectedIncomeCategory), null, supported = false))
                add(
                    check(
                        "income_subcategory",
                        normalizeText(testCase.expectedIncomeSubcategory),
                        null,
                        supported = false
                    )
                )
                add(
                    check(
                        "reporting_treatment",
                        testCase.expectedReportingTreatment,
                        null,
                        supported = false
                    )
                )
                add(
                    check(
                        "review_required",
                        testCase.expectedReviewRequired?.toString(),
                        null,
                        supported = false
                    )
                )
                add(
                    check(
                        "duplicate_status",
                        testCase.expectedDuplicateStatus?.toString(),
                        null,
                        supported = false
                    )
                )
            }

            ClassificationTestCaseResult(
                testCase = testCase,
                actualDirection = actualDirection,
                actualEventType = null,
                actualAmount = actualAmount,
                actualRawCounterparty = actualRawCounterparty,
                actualNormalizedMerchant = actualNormalizedMerchant,
                actualCategory = actualCategory,
                actualSubcategory = actualSubcategory,
                actualIncomeCategory = null,
                actualIncomeSubcategory = null,
                actualReportingTreatment = null,
                actualReviewRequired = null,
                actualDuplicateStatus = null,
                parserDisposition = parsed.disposition,
                parserProfile = parsed.matchedProfile,
                parserPattern = parsed.matchedPattern,
                extractionConfidencePercent = observation?.parseConfidence?.let { (it * 100).toInt() },
                parseError = parsed.error,
                fieldChecks = checks
            )
        }
        return ClassificationTestRun(results = results, metrics = metrics(results))
    }

    private fun metrics(results: List<ClassificationTestCaseResult>): List<TestMetric> {
        fun fieldMetric(
            name: String,
            fields: Set<String>,
            selector: (ClassificationTestCaseResult) -> Boolean = { true }
        ): TestMetric {
            val checks = results.filter(selector).flatMap { result ->
                result.fieldChecks.filter { it.field in fields && it.expected != null }
            }
            return TestMetric(
                name = name,
                expectedCount = checks.size,
                matchedCount = checks.count { it.status == FieldCheckStatus.MATCH },
                mismatchCount = checks.count { it.status == FieldCheckStatus.MISMATCH },
                unsupportedCount = checks.count { it.status == FieldCheckStatus.UNSUPPORTED }
            )
        }

        fun caseMetric(
            name: String,
            fields: Set<String>,
            selector: (ClassificationTestCaseResult) -> Boolean
        ): TestMetric {
            val cases = results.filter { result ->
                selector(result) && result.fieldChecks.any { it.field in fields && it.expected != null }
            }
            val checksByCase = cases.map { result ->
                result.fieldChecks.filter { it.field in fields && it.expected != null }
            }
            return TestMetric(
                name = name,
                expectedCount = checksByCase.size,
                matchedCount = checksByCase.count { checks ->
                    checks.all {
                        it.status == FieldCheckStatus.MATCH || it.status == FieldCheckStatus.NOT_ASSERTED
                    }
                },
                mismatchCount = checksByCase.count { checks ->
                    checks.none { it.status == FieldCheckStatus.UNSUPPORTED } &&
                        checks.any { it.status == FieldCheckStatus.MISMATCH }
                },
                unsupportedCount = checksByCase.count { checks ->
                    checks.any { it.status == FieldCheckStatus.UNSUPPORTED }
                }
            )
        }

        return listOf(
            fieldMetric("Direction detection", setOf("direction")),
            fieldMetric("Amount extraction", setOf("amount")),
            fieldMetric("Merchant extraction", setOf("merchant")),
            fieldMetric("Event detection", setOf("event_type")),
            fieldMetric("Category accuracy", setOf("category", "income_category")),
            fieldMetric("Subcategory accuracy", setOf("subcategory", "income_subcategory")),
            caseMetric("Expense classification accuracy", setOf("category", "subcategory")) {
                it.testCase.expectedCategory != null
            },
            caseMetric("Income classification accuracy", setOf("income_category", "income_subcategory")) {
                it.testCase.testCaseId.startsWith("INC-")
            },
            caseMetric("Special-event classification accuracy", setOf("event_type", "reporting_treatment")) {
                it.testCase.testCaseId.startsWith("EVT-")
            },
            fieldMetric("Reporting treatment accuracy", setOf("reporting_treatment")),
            fieldMetric("Review decision accuracy", setOf("review_required")),
            fieldMetric("Duplicate detection accuracy", setOf("duplicate_status"))
        )
    }

    private fun check(
        field: String,
        expected: String?,
        actual: String?,
        supported: Boolean = true
    ): FieldCheck {
        val status = when {
            expected == null -> FieldCheckStatus.NOT_ASSERTED
            actual == null -> {
                if (!supported) FieldCheckStatus.UNSUPPORTED
                else FieldCheckStatus.MISMATCH
            }
            !supported -> FieldCheckStatus.UNSUPPORTED
            expected == actual -> FieldCheckStatus.MATCH
            else -> FieldCheckStatus.MISMATCH
        }
        return FieldCheck(field = field, expected = expected, actual = actual, status = status)
    }

    private fun normalizeAmount(amount: String?): String? = amount?.let {
        BigDecimal(it).setScale(2, RoundingMode.UNNECESSARY).toPlainString()
    }

    private fun normalizeText(value: String?): String? = value
        ?.trim()
        ?.replace(Regex("\\s+"), " ")
        ?.lowercase(Locale.ROOT)
        ?.ifEmpty { null }

    companion object {
        private const val TEST_IMPORT_SESSION = "classification-test-bench-in-memory"
        private const val TEST_TIMESTAMP_MILLIS = 1_700_000_000_000L
    }
}

object TestCategoryCatalog {
    private const val PERSONAL_ID = "test-category-personal"

    val categories = listOf(
        CategoryEntity(categoryId = "test-category-food", name = "Food"),
        CategoryEntity(categoryId = "test-category-groceries", name = "Groceries"),
        CategoryEntity(categoryId = "test-category-transport", name = "Transport"),
        CategoryEntity(categoryId = "test-category-shopping", name = "Shopping"),
        CategoryEntity(categoryId = "test-category-bills", name = "Bills"),
        CategoryEntity(categoryId = "test-category-health", name = "Health"),
        CategoryEntity(categoryId = "test-category-education", name = "Education"),
        CategoryEntity(categoryId = "test-category-entertainment", name = "Entertainment"),
        CategoryEntity(categoryId = "test-category-income", name = "Income"),
        CategoryEntity(categoryId = "test-category-transfer", name = "Transfer"),
        CategoryEntity(categoryId = "test-category-other", name = "Other"),
        CategoryEntity(categoryId = PERSONAL_ID, name = "Personal"),
        CategoryEntity(
            categoryId = "test-category-fuel",
            name = "Fuel expenses",
            parentCategoryId = PERSONAL_ID
        )
    )
}
