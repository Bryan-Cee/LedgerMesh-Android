package com.example.arthone.domain.usecase

import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.data.db.entity.ObservationEntity
import com.example.arthone.data.repository.AggregateRepository
import com.example.arthone.data.repository.ObservationRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Core reconciliation logic that links [ObservationEntity] records to
 * [AggregateEntity] records.
 *
 * Each unlinked observation gets its own aggregate. This deliberately avoids
 * inferring duplicates; users decide when observations should be merged.
 *
 * The algorithm is deterministic: given the same set of unlinked observations
 * processed in sorted order, it always produces the same result.
 */
@Singleton
class ReconciliationEngine @Inject constructor(
    private val observationRepository: ObservationRepository,
    private val aggregateRepository: AggregateRepository
) {

    /** Link an observation to its existing aggregate or create a new aggregate. */
    suspend fun reconcileObservation(observation: ObservationEntity): String {
        val existingLink = aggregateRepository.getLinksForObservation(observation.observationId)
        if (existingLink.isNotEmpty()) return existingLink.first().aggregateId
        return createNewAggregate(observation)
    }

    /**
     * Reconcile all unlinked observations. Idempotent -- observations that
     * are already linked to an aggregate are skipped.
     */
    suspend fun reconcileAll() {
        val unlinked = observationRepository.getUnlinkedObservations()
        // Sort deterministically for consistent results regardless of DB order
        val sorted = unlinked.sortedBy { it.observationId }
        for (obs in sorted) {
            reconcileObservation(obs)
        }
    }

    private suspend fun createNewAggregate(observation: ObservationEntity): String {
        val aggregate = AggregateEntity(
            canonicalAmountMinor = observation.amountMinor,
            canonicalCurrency = observation.currency,
            canonicalTimestamp = observation.timestamp,
            isApproxTime = observation.timestampDateOnly,
            canonicalDirection = observation.direction,
            canonicalReference = observation.reference,
            canonicalCounterparty = observation.counterparty,
            canonicalAccountHint = observation.accountHint,
            confidenceScore = computeConfidence(listOf(observation)),
            categoryId = null,
            userNotes = null,
            observationCount = 1
        )

        aggregateRepository.insert(aggregate)
        aggregateRepository.linkObservation(aggregate.aggregateId, observation.observationId)
        return aggregate.aggregateId
    }

    /**
     * Deterministic canonical projection from a set of observations.
     *
     * Each canonical field is derived by a voting/priority scheme so that
     * the result is stable regardless of observation insertion order.
     */
    fun computeCanonicalProjection(
        aggregateId: String,
        observations: List<ObservationEntity>
    ): AggregateEntity = CanonicalProjection.compute(aggregateId, observations)

    /**
     * Confidence score in the range 0-100 based on weighted factors:
     *
     * - Number of distinct source types (max 30 pts)
     * - Exact reference match across all observations (20 pts)
     * - Timestamp agreement / dispersion (20 pts)
     * - Average parse confidence (20 pts)
     * - Amount agreement (10 pts)
     */
    fun computeConfidence(observations: List<ObservationEntity>): Int =
        CanonicalProjection.computeConfidence(observations)
}
