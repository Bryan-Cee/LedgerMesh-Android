package com.example.arthone.testbench

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.jsonPrimitive
import com.example.arthone.ingestion.sms.SmsParseDisposition

@Serializable
data class ClassificationTestCase(
    @SerialName("test_case_id")
    val testCaseId: String,
    @SerialName("sms_sender")
    val smsSender: String,
    @SerialName("sms_body")
    val smsBody: String,
    @SerialName("expected_direction")
    val expectedDirection: String? = null,
    @SerialName("expected_event_type")
    val expectedEventType: String? = null,
    @Serializable(with = DecimalStringSerializer::class)
    @SerialName("expected_amount")
    val expectedAmount: String? = null,
    @SerialName("expected_merchant")
    val expectedMerchant: String? = null,
    @SerialName("expected_category")
    val expectedCategory: String? = null,
    @SerialName("expected_subcategory")
    val expectedSubcategory: String? = null,
    @SerialName("expected_income_category")
    val expectedIncomeCategory: String? = null,
    @SerialName("expected_income_subcategory")
    val expectedIncomeSubcategory: String? = null,
    @SerialName("expected_reporting_treatment")
    val expectedReportingTreatment: String? = null,
    @SerialName("expected_review_required")
    val expectedReviewRequired: Boolean? = null,
    @SerialName("expected_duplicate_status")
    val expectedDuplicateStatus: Boolean? = null,
    @SerialName("test_description")
    val testDescription: String
)

object DecimalStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("DecimalAmount", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw SerializationException("Expected a JSON decimal amount")
        return jsonDecoder.decodeJsonElement().jsonPrimitive.content
    }

    override fun serialize(encoder: Encoder, value: String) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: throw SerializationException("Expected a JSON decimal amount")
        jsonEncoder.encodeJsonElement(Json.parseToJsonElement(value))
    }
}

data class DatasetValidation(
    val totalCount: Int = 0,
    val validRecords: List<ClassificationTestCase> = emptyList(),
    val invalidCount: Int = 0,
    val duplicateCount: Int = 0,
    val errors: List<String> = emptyList()
) {
    val validCount: Int get() = validRecords.size
    val isValid: Boolean get() = totalCount > 0 && invalidCount == 0 && duplicateCount == 0
}

@Serializable
enum class FieldCheckStatus {
    MATCH,
    MISMATCH,
    UNSUPPORTED,
    NOT_ASSERTED
}

@Serializable
data class FieldCheck(
    val field: String,
    val expected: String?,
    val actual: String?,
    val status: FieldCheckStatus
)

@Serializable
data class ClassificationTestCaseResult(
    val testCase: ClassificationTestCase,
    val actualDirection: String?,
    val actualEventType: String?,
    val actualAmount: String?,
    @SerialName("actual_raw_counterparty")
    val actualRawCounterparty: String?,
    @SerialName("actual_normalized_merchant")
    val actualNormalizedMerchant: String?,
    val actualCategory: String?,
    val actualSubcategory: String?,
    val actualIncomeCategory: String?,
    val actualIncomeSubcategory: String?,
    val actualReportingTreatment: String?,
    val actualReviewRequired: Boolean?,
    val actualDuplicateStatus: Boolean?,
    val parserDisposition: SmsParseDisposition,
    val parserProfile: String?,
    val parserPattern: String?,
    val extractionConfidencePercent: Int?,
    val parseError: String?,
    val fieldChecks: List<FieldCheck>
) {
    val passed: Boolean
        get() = fieldChecks.all {
            it.status == FieldCheckStatus.MATCH || it.status == FieldCheckStatus.NOT_ASSERTED
        }

    val hasAssertions: Boolean
        get() = fieldChecks.any { it.expected != null }
}

@Serializable
data class TestMetric(
    val name: String,
    val expectedCount: Int,
    val matchedCount: Int,
    val mismatchCount: Int,
    val unsupportedCount: Int
) {
    val accuracyPercent: Int?
        get() {
            val supportedCount = expectedCount - unsupportedCount
            return if (supportedCount == 0) null else (matchedCount * 100) / supportedCount
        }

    val coveragePercent: Int?
        get() = if (expectedCount == 0) null else ((expectedCount - unsupportedCount) * 100) / expectedCount
}

@Serializable
data class ClassificationTestRun(
    val results: List<ClassificationTestCaseResult>,
    val metrics: List<TestMetric>
) {
    val passedCount: Int get() = results.count { it.hasAssertions && it.passed }
    val failedCount: Int get() = results.count { it.hasAssertions && !it.passed }
    val unscoredCount: Int get() = results.count { !it.hasAssertions }
    val overallAccuracyPercent: Int?
        get() {
            val scoredCount = results.count { it.hasAssertions }
            return if (scoredCount == 0) null else (passedCount * 100) / scoredCount
        }
}
