package com.example.arthone.ingestion.sms

import com.example.arthone.data.db.entity.ImportSessionEntity
import com.example.arthone.data.db.entity.ObservationEntity
import com.example.arthone.data.repository.ImportSessionRepository
import com.example.arthone.data.repository.ObservationRepository
import com.example.arthone.domain.model.ImportStatus
import com.example.arthone.domain.model.SourceType
import com.example.arthone.domain.usecase.ReconciliationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Summary of a completed SMS import operation.
 *
 * @property sessionId The import session identifier for tracking in the UI.
 * @property totalScanned Total SMS messages read from the inbox.
 * @property importedCount Observations successfully inserted (new records).
 * @property skippedCount Observations skipped because they already exist
 *   (deduplicated via content hash unique constraint).
 * @property excludedCount Pending, failed, and non-financial messages identified
 *   by the parser and intentionally not inserted as transactions.
 * @property unmatchedCount Messages that could not be parsed by any profile.
 * @property errors Human-readable error messages for diagnostic display.
 */
data class SmsImportResult(
    val sessionId: String,
    val totalScanned: Int,
    val importedCount: Int,
    val skippedCount: Int,
    val excludedCount: Int,
    val unmatchedCount: Int,
    val errors: List<String>,
    val lastScannedTimestamp: Long? = null
)

/**
 * Orchestrates the full SMS import workflow:
 *
 * 1. Reads matching SMS messages from the device inbox via [SmsReader].
 * 2. Parses each message into an [ObservationEntity] via [SmsParser].
 * 3. Batch-inserts observations (duplicates silently skipped by Room's
 *    `OnConflictStrategy.IGNORE` on the content hash unique index).
 * 4. Updates the [ImportSessionEntity] with final counts.
 * 5. Runs [ReconciliationEngine.reconcileAll] to link new observations
 *    into aggregates.
 */
@Singleton
class SmsImportUseCase @Inject constructor(
    private val smsReader: SmsReader,
    private val smsParser: SmsParser,
    private val observationRepository: ObservationRepository,
    private val importSessionRepository: ImportSessionRepository,
    private val reconciliationEngine: ReconciliationEngine
) {

    /**
     * Full inbox scan -- reads all SMS matching known sender profiles.
     */
    suspend fun importAll(): SmsImportResult =
        processMessages("SMS inbox (full scan)", afterTimestamp = null)

    /**
     * Incremental scan -- includes SMS at the [afterTimestamp] boundary.
     */
    suspend fun importSince(afterTimestamp: Long): SmsImportResult =
        processMessages("SMS inbox (incremental)", afterTimestamp)

    private suspend fun processMessages(
        sourceDescription: String,
        afterTimestamp: Long?
    ): SmsImportResult {
        val session = ImportSessionEntity(
            sourceType = SourceType.SMS,
            sourceLocator = sourceDescription,
            status = ImportStatus.PROCESSING,
            totalRecords = 0
        )
        importSessionRepository.insert(session)

        var totalScanned = 0
        var importedCount = 0
        var skippedCount = 0
        var excludedCount = 0
        var unmatchedCount = 0
        try {
            val lastScannedTimestamp = withContext(Dispatchers.IO) {
                smsReader.readMessagesInBatches(afterTimestamp = afterTimestamp) { batch ->
                    totalScanned += batch.size

                    val observations = mutableListOf<ObservationEntity>()
                    for (sms in batch) {
                        val result = smsParser.parse(sms, session.sessionId)
                        when (result.disposition) {
                            SmsParseDisposition.POSTED_TRANSACTION -> {
                                result.observation?.let(observations::add) ?: run {
                                    unmatchedCount++
                                }
                            }
                            SmsParseDisposition.PENDING_TRANSACTION,
                            SmsParseDisposition.FAILED_PAYMENT,
                            SmsParseDisposition.NON_FINANCIAL -> excludedCount++
                            SmsParseDisposition.UNMATCHED -> unmatchedCount++
                        }
                    }

                    val insertResults = observationRepository.insertAll(observations)
                    importedCount += insertResults.count { it != -1L }
                    skippedCount += insertResults.count { it == -1L }
                    reconciliationEngine.reconcileAll()
                }
            }

            importSessionRepository.update(
                session.copy(
                    status = ImportStatus.COMPLETED,
                    totalRecords = totalScanned,
                    importedRecords = importedCount,
                    skippedRecords = skippedCount,
                    failedRecords = unmatchedCount,
                    completedAt = Instant.now().toEpochMilli()
                )
            )

            return SmsImportResult(
                sessionId = session.sessionId,
                totalScanned = totalScanned,
                importedCount = importedCount,
                skippedCount = skippedCount,
                excludedCount = excludedCount,
                unmatchedCount = unmatchedCount,
                errors = emptyList(),
                lastScannedTimestamp = lastScannedTimestamp
            )
        } catch (e: Exception) {
            try {
                importSessionRepository.update(
                    session.copy(
                        status = ImportStatus.FAILED,
                        totalRecords = totalScanned,
                        importedRecords = importedCount,
                        skippedRecords = skippedCount,
                        failedRecords = unmatchedCount,
                        completedAt = Instant.now().toEpochMilli()
                    )
                )
            } catch (statusUpdateError: Exception) {
                e.addSuppressed(statusUpdateError)
            }
            throw e
        }
    }
}
