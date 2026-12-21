package com.example.arthone.domain.usecase

import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.data.db.entity.ObservationEntity
import com.example.arthone.domain.model.SourceType
import com.example.arthone.domain.model.TransactionDirection
import java.time.Instant

internal object CanonicalProjection {
    fun compute(
        aggregateId: String,
        observations: List<ObservationEntity>
    ): AggregateEntity {
        require(observations.isNotEmpty()) { "Cannot project from empty observations" }

        val amountGroups = observations.groupBy { it.amountMinor }.entries
        val canonicalAmount = amountGroups.minWithOrNull(
            compareByDescending<Map.Entry<Long, List<ObservationEntity>>> { it.value.size }
                .thenByDescending { group -> group.value.maxOf { sourcePriority(it.sourceType) } }
                .thenBy { it.key }
        )?.key ?: error("Amount groups cannot be empty")

        val canonicalCurrency = observations
            .groupBy { it.currency }
            .entries
            .minWithOrNull(
                compareByDescending<Map.Entry<String, List<ObservationEntity>>> { it.value.size }
                    .thenBy { it.key }
            )?.key ?: error("Currency groups cannot be empty")

        val timestamps = observations.mapNotNull { it.timestamp }.sorted()
        val canonicalTimestamp = timestamps.getOrNull(timestamps.size / 2)

        val directions = observations.map { it.direction }.distinct()
            .filter { it != TransactionDirection.UNKNOWN }
        val canonicalDirection = when {
            directions.isEmpty() -> TransactionDirection.UNKNOWN
            TransactionDirection.MIXED in directions ||
                (TransactionDirection.DEBIT in directions &&
                    TransactionDirection.CREDIT in directions) -> TransactionDirection.MIXED
            else -> directions.first()
        }

        val references = observations.mapNotNull { it.reference?.trim() }
            .filter { it.isNotBlank() }
        val canonicalReference = references.minWithOrNull(
            compareByDescending<String> { it.length }.thenBy { it }
        )

        val counterpartyGroups = observations.mapNotNull { it.counterparty?.trim() }
            .filter { it.isNotBlank() }
            .groupBy { it.lowercase() }
        val canonicalCounterparty = counterpartyGroups.entries
            .minWithOrNull(
                compareByDescending<Map.Entry<String, List<String>>> { it.value.size }
                    .thenBy { it.key }
            )
            ?.value
            ?.minOrNull()

        val canonicalAccountHint = observations
            .mapNotNull { it.accountHint?.trim() }
            .filter { it.isNotBlank() }
            .groupBy { it }
            .entries
            .minWithOrNull(
                compareByDescending<Map.Entry<String, List<String>>> { it.value.size }
                    .thenBy { it.key }
            )?.key

        return AggregateEntity(
            aggregateId = aggregateId,
            canonicalAmountMinor = canonicalAmount,
            canonicalCurrency = canonicalCurrency,
            canonicalTimestamp = canonicalTimestamp,
            isApproxTime = observations.all { it.timestampDateOnly },
            canonicalDirection = canonicalDirection,
            canonicalReference = canonicalReference,
            canonicalCounterparty = canonicalCounterparty,
            canonicalAccountHint = canonicalAccountHint,
            confidenceScore = computeConfidence(observations),
            categoryId = null,
            userNotes = null,
            observationCount = observations.size,
            updatedAt = Instant.now().toEpochMilli()
        )
    }

    fun computeConfidence(observations: List<ObservationEntity>): Int {
        if (observations.isEmpty()) return 0

        var score = 0.0
        val sourceTypes = observations.map { it.sourceType }.distinct().size
        score += minOf(30.0, sourceTypes * 15.0)

        val refs = observations.mapNotNull { it.reference?.trim() }.filter { it.isNotBlank() }
        if (refs.distinct().size == 1 && refs.isNotEmpty()) score += 20.0

        val timestamps = observations.mapNotNull { it.timestamp }
        if (timestamps.size >= 2) {
            val dispersionMinutes = (timestamps.max() - timestamps.min()) / 60_000.0
            score += when {
                dispersionMinutes < 5 -> 20.0
                dispersionMinutes < 60 -> 15.0
                dispersionMinutes < 1440 -> 10.0
                else -> 5.0
            }
        } else if (timestamps.size == 1) {
            score += 10.0
        }

        score += observations.map { it.parseConfidence }.average() * 20.0
        if (observations.map { it.amountMinor }.distinct().size == 1) score += 10.0

        return minOf(100, score.toInt())
    }

    private fun sourcePriority(sourceType: SourceType): Int =
        if (sourceType == SourceType.SMS) 1 else 0
}
