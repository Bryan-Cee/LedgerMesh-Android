package com.example.arthone.domain.usecase

import androidx.room.withTransaction
import com.example.arthone.data.db.ArthOneDatabase
import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.data.db.entity.OpsLogEntity
import com.example.arthone.data.repository.AggregateRepository
import com.example.arthone.data.repository.ObservationRepository
import com.example.arthone.data.repository.OpsLogRepository
import com.example.arthone.domain.model.OperationType
import com.example.arthone.domain.model.ReviewStatus
import com.example.arthone.domain.model.TransactionDirection
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides manual transaction operations (merge, split, mark duplicate, edit)
 * with full audit logging via [OpsLogEntity].
 *
 * Every mutation records an immutable ops-log entry so that the user can
 * review (and eventually undo) their manual adjustments.
 */
@Singleton
class TransactionOperationsUseCase @Inject constructor(
    private val aggregateRepository: AggregateRepository,
    private val observationRepository: ObservationRepository,
    private val opsLogRepository: OpsLogRepository,
    private val reconciliationEngine: ReconciliationEngine,
    private val database: ArthOneDatabase
) {

    /**
     * Force-merge two aggregates into one.
     *
     * All observations from [sourceAggregateId] are moved to [targetAggregateId].
     * The source aggregate is deleted after the merge. The target aggregate's
     * canonical projection is recomputed, preserving any user-edited fields
     * (category, notes) from the target.
     *
     * @param targetAggregateId the surviving aggregate
     * @param sourceAggregateId the aggregate to absorb and delete
     * @return the updated target [AggregateEntity]
     */
    suspend fun forceMerge(targetAggregateId: String, sourceAggregateId: String): AggregateEntity =
        database.withTransaction {
            require(targetAggregateId != sourceAggregateId) {
                "Cannot merge a transaction into itself"
            }
            val targetAggregate = requireNotNull(aggregateRepository.getById(targetAggregateId)) {
                "Target transaction not found"
            }
            val sourceAggregate = requireNotNull(aggregateRepository.getById(sourceAggregateId)) {
                "Source transaction not found"
            }
            require(targetAggregate.canonicalCurrency == sourceAggregate.canonicalCurrency) {
                "Transactions in different currencies cannot be merged"
            }
            require(!targetAggregate.isDuplicate && !sourceAggregate.isDuplicate) {
                "Restore duplicate transactions before merging them"
            }

            val sourceObservations =
                observationRepository.getObservationsForAggregateOnce(sourceAggregateId)
            for (observation in sourceObservations) {
                aggregateRepository.unlinkObservation(sourceAggregateId, observation.observationId)
                aggregateRepository.linkObservation(targetAggregateId, observation.observationId)
            }
            aggregateRepository.delete(sourceAggregate)

            val allObservations =
                observationRepository.getObservationsForAggregateOnce(targetAggregateId)
            val updated =
                reconciliationEngine.computeCanonicalProjection(targetAggregateId, allObservations)
            val finalAggregate = updated.copy(
                categoryId = targetAggregate.categoryId ?: updated.categoryId,
                userNotes = targetAggregate.userNotes ?: updated.userNotes
            )
            aggregateRepository.update(finalAggregate)

            opsLogRepository.insert(
                OpsLogEntity(
                    operationType = OperationType.MERGE,
                    targetAggregateId = targetAggregateId,
                    secondaryAggregateId = sourceAggregateId,
                    affectedObservationIds = sourceObservations.joinToString(",") {
                        it.observationId
                    }
                )
            )

            finalAggregate
        }

    /**
     * Split one or more observations out of an aggregate into a new aggregate.
     *
     * The selected observations are detached from the source and a brand-new
     * aggregate is created for them. Both aggregates are recomputed.
     * User-edited fields on the source aggregate are preserved.
     *
     * @param sourceAggregateId the aggregate to split from
     * @param observationIdsToSplit observation IDs to move into the new aggregate
     * @return a [Pair] of (updated source aggregate, newly created aggregate)
     * @throws IllegalArgumentException if the split list is empty, would leave the
     *         source empty, or none of the IDs belong to the source aggregate
     */
    suspend fun split(
        sourceAggregateId: String,
        observationIdsToSplit: List<String>
    ): Pair<AggregateEntity, AggregateEntity> = database.withTransaction {
        require(observationIdsToSplit.isNotEmpty()) {
            "Must specify at least one observation to split"
        }
        val sourceAggregate = requireNotNull(aggregateRepository.getById(sourceAggregateId)) {
            "Transaction not found"
        }
        require(!sourceAggregate.isDuplicate) {
            "Restore duplicate transactions before splitting them"
        }

        val allObservations = observationRepository.getObservationsForAggregateOnce(sourceAggregateId)
        val splitIdSet = observationIdsToSplit.toSet()
        val remaining = allObservations.filter { it.observationId !in splitIdSet }
        require(remaining.isNotEmpty()) { "Cannot split all observations - at least one must remain" }

        val splitObs = allObservations.filter { it.observationId in splitIdSet }
        require(splitObs.isNotEmpty()) { "None of the specified observations belong to this aggregate" }

        // Create new aggregate for the split observations
        val newAggregateId = UUID.randomUUID().toString()
        val newAggregate = reconciliationEngine.computeCanonicalProjection(newAggregateId, splitObs)
        aggregateRepository.insert(newAggregate)

        // Move observations to new aggregate
        for (obs in splitObs) {
            aggregateRepository.unlinkObservation(sourceAggregateId, obs.observationId)
            aggregateRepository.linkObservation(newAggregate.aggregateId, obs.observationId)
        }

        // Recompute source aggregate, preserving user-edited fields
        val updatedSource = reconciliationEngine.computeCanonicalProjection(sourceAggregateId, remaining)
        val finalSource = updatedSource.copy(
            categoryId = sourceAggregate.categoryId,
            userNotes = sourceAggregate.userNotes
        )
        aggregateRepository.update(finalSource)

        // Record operation
        opsLogRepository.insert(
            OpsLogEntity(
                operationType = OperationType.SPLIT,
                targetAggregateId = sourceAggregateId,
                secondaryAggregateId = newAggregate.aggregateId,
                affectedObservationIds = observationIdsToSplit.joinToString(",")
            )
        )

        Pair(finalSource, newAggregate)
    }

    /** Mark an observation as duplicate, excluding its transaction from totals. */
    suspend fun markDuplicate(aggregateId: String, observationId: String): Boolean =
        database.withTransaction {
            val aggregate = requireNotNull(aggregateRepository.getById(aggregateId)) {
                "Transaction not found"
            }
            require(!aggregate.isDuplicate) { "Transaction is already marked as duplicate" }
            val observation = requireNotNull(observationRepository.getById(observationId)) {
                "Observation not found"
            }
            val linkedObservations =
                observationRepository.getObservationsForAggregateOnce(aggregateId)
            require(linkedObservations.any { it.observationId == observationId }) {
                "Observation does not belong to this transaction"
            }
            val remaining = linkedObservations.filter { it.observationId != observationId }

            if (remaining.isEmpty()) {
                aggregateRepository.update(
                    aggregate.copy(isDuplicate = true, updatedAt = Instant.now().toEpochMilli())
                )
                opsLogRepository.insert(
                    OpsLogEntity(
                        operationType = OperationType.MARK_DUPLICATE,
                        targetAggregateId = aggregateId,
                        affectedObservationIds = observationId,
                        oldValue = "false",
                        newValue = "true"
                    )
                )
                return@withTransaction true
            }

            aggregateRepository.unlinkObservation(aggregateId, observationId)
            val updatedSource =
                reconciliationEngine.computeCanonicalProjection(aggregateId, remaining)
            aggregateRepository.update(
                updatedSource.copy(
                    categoryId = aggregate.categoryId,
                    userNotes = aggregate.userNotes
                )
            )

            val separateAggregate = reconciliationEngine.computeCanonicalProjection(
                UUID.randomUUID().toString(),
                listOf(observation)
            ).copy(isDuplicate = true)
            aggregateRepository.insert(separateAggregate)
            aggregateRepository.linkObservation(separateAggregate.aggregateId, observationId)

            opsLogRepository.insert(
                OpsLogEntity(
                    operationType = OperationType.MARK_DUPLICATE,
                    targetAggregateId = aggregateId,
                    secondaryAggregateId = separateAggregate.aggregateId,
                    affectedObservationIds = observationId,
                    oldValue = "false",
                    newValue = "true"
                )
            )
            true
        }

    suspend fun restoreDuplicate(aggregateId: String): Boolean = database.withTransaction {
        val aggregate = requireNotNull(aggregateRepository.getById(aggregateId)) {
            "Transaction not found"
        }
        if (!aggregate.isDuplicate) return@withTransaction false

        aggregateRepository.update(
            aggregate.copy(isDuplicate = false, updatedAt = Instant.now().toEpochMilli())
        )
        opsLogRepository.insert(
            OpsLogEntity(
                operationType = OperationType.MARK_DUPLICATE,
                targetAggregateId = aggregateId,
                fieldName = "isDuplicate",
                oldValue = "true",
                newValue = "false"
            )
        )
        true
    }

    suspend fun markReviewed(aggregateId: String, status: ReviewStatus) = database.withTransaction {
        require(status != ReviewStatus.PENDING) { "A review decision must be final" }
        val aggregate = requireNotNull(aggregateRepository.getById(aggregateId)) {
            "Transaction not found"
        }
        require(!aggregate.isDuplicate) { "Restore duplicate transactions before reviewing them" }
        if (aggregate.reviewStatus == status) return@withTransaction
        val now = Instant.now().toEpochMilli()
        aggregateRepository.update(
            aggregate.copy(
                reviewStatus = status,
                updatedAt = now
            )
        )
        opsLogRepository.insert(
            OpsLogEntity(
                operationType = OperationType.EDIT_FIELD,
                targetAggregateId = aggregateId,
                fieldName = "reviewStatus",
                oldValue = aggregate.reviewStatus.name,
                newValue = status.name
            )
        )
    }

    /**
     * Edit a canonical field on an aggregate with last-write-wins (LWW) semantics.
     *
     * Supported fields: `categoryId`, `userNotes`, `canonicalCounterparty`,
     * `canonicalDirection`. Unsupported field names are silently ignored.
     *
     * @param aggregateId the aggregate to edit
     * @param fieldName the canonical field name to change
     * @param oldValue the previous value (recorded for audit, not enforced)
     * @param newValue the new value to set
     */
    suspend fun editField(
        aggregateId: String,
        fieldName: String,
        oldValue: String?,
        newValue: String?
    ) = database.withTransaction {
        val aggregate = aggregateRepository.getById(aggregateId) ?: return@withTransaction

        val now = Instant.now().toEpochMilli()
        val updated = when (fieldName) {
            "categoryId" -> aggregate.copy(categoryId = newValue, updatedAt = now)
            "userNotes" -> aggregate.copy(userNotes = newValue, updatedAt = now)
            "canonicalCounterparty" -> aggregate.copy(canonicalCounterparty = newValue, updatedAt = now)
            "canonicalDirection" -> {
                val direction = try {
                    TransactionDirection.valueOf(newValue ?: "UNKNOWN")
                } catch (_: IllegalArgumentException) {
                    TransactionDirection.UNKNOWN
                }
                aggregate.copy(canonicalDirection = direction, updatedAt = now)
            }
            else -> return@withTransaction
        }

        aggregateRepository.update(updated)

        opsLogRepository.insert(
            OpsLogEntity(
                operationType = OperationType.EDIT_FIELD,
                targetAggregateId = aggregateId,
                fieldName = fieldName,
                oldValue = oldValue,
                newValue = newValue
            )
        )
    }

    /**
     * Retrieve the full operation history for a given aggregate as a reactive [Flow].
     *
     * @param aggregateId the aggregate whose history to fetch
     * @return a [Flow] emitting the list of [OpsLogEntity] entries
     */
    fun getOpsHistory(aggregateId: String) = opsLogRepository.getForAggregate(aggregateId)
}
