package com.example.arthone.ingestion.sms

import android.content.Context
import android.database.Cursor
import android.provider.Telephony
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads SMS messages from the device inbox via the [Telephony.Sms] content
 * provider. Requires the `android.permission.READ_SMS` runtime permission.
 *
 * Results can be filtered by sender address and/or minimum timestamp to
 * support both full and incremental scans.
 */
@Singleton
class SmsReader @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    /**
     * Reads inbox messages in bounded pages and invokes [onBatch] for each page.
     * The keyset cursor prevents newly arriving messages from shifting later pages.
     */
    suspend fun readMessagesInBatches(
        senderAddresses: List<String> = emptyList(),
        afterTimestamp: Long? = null,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: suspend (List<SmsMessage>) -> Unit
    ): Long? {
        require(batchSize > 0) { "Batch size must be positive" }

        var lastDate: Long? = null
        var lastId: Long? = null
        var latestScannedDate: Long? = null

        while (true) {
            val page = readPage(senderAddresses, afterTimestamp, lastDate, lastId, batchSize)
            if (page.rowCount == 0) break

            page.latestDate?.let { date ->
                latestScannedDate = maxOf(latestScannedDate ?: date, date)
            }
            if (page.messages.isNotEmpty()) onBatch(page.messages)

            if (page.rowCount < batchSize) break
            val nextDate = page.lastDate ?: break
            val nextId = page.lastId ?: break
            check(nextDate != lastDate || nextId != lastId) {
                "SMS inbox pagination did not advance"
            }
            lastDate = nextDate
            lastId = nextId
        }

        return latestScannedDate
    }

    private fun readPage(
        senderAddresses: List<String>,
        afterTimestamp: Long?,
        lastDate: Long?,
        lastId: Long?,
        batchSize: Int
    ): SmsPage {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val (selection, args) = buildSmsPageSelection(afterTimestamp, lastDate, lastId)
        val sortOrder =
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC LIMIT $batchSize"
        val cursor: Cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            args,
            sortOrder
        ) ?: error("SMS inbox query returned no cursor")

        val messages = mutableListOf<SmsMessage>()
        var rowCount = 0
        var latestDate: Long? = null
        var pageLastDate: Long? = null
        var pageLastId: Long? = null
        try {
            val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addressIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val date = cursor.getLong(dateIdx)
                rowCount++
                latestDate = maxOf(latestDate ?: date, date)
                pageLastDate = date
                pageLastId = id

                val address = cursor.getString(addressIdx) ?: continue
                val body = cursor.getString(bodyIdx) ?: continue
                if (senderAddresses.isNotEmpty() && senderAddresses.none { sender ->
                        address.equals(sender, ignoreCase = true) ||
                            address.contains(sender, ignoreCase = true)
                    }
                ) continue

                messages.add(SmsMessage(id, address, body, date))
            }
        } finally {
            cursor.close()
        }

        return SmsPage(messages, rowCount, latestDate, pageLastDate, pageLastId)
    }

    /**
     * Returns the deduplicated list of sender addresses from all built-in
     * profiles, useful for pre-filtering the inbox query.
     */
    fun getKnownSenders(): List<String> {
        return DefaultProfiles.getAll()
            .flatMap { it.senderAddresses }
            .distinct()
    }
}

private data class SmsPage(
    val messages: List<SmsMessage>,
    val rowCount: Int,
    val latestDate: Long?,
    val lastDate: Long?,
    val lastId: Long?
)

internal fun buildSmsPageSelection(
    afterTimestamp: Long?,
    lastDate: Long?,
    lastId: Long?
): Pair<String?, Array<String>?> {
    require((lastDate == null) == (lastId == null)) {
        "Date and ID pagination keys must be provided together"
    }

    val clauses = mutableListOf<String>()
    val args = mutableListOf<String>()
    if (afterTimestamp != null) {
        clauses += "${Telephony.Sms.DATE} >= ?"
        args += afterTimestamp.toString()
    }
    if (lastDate != null && lastId != null) {
        clauses += "(${Telephony.Sms.DATE} < ? OR " +
            "(${Telephony.Sms.DATE} = ? AND ${Telephony.Sms._ID} < ?))"
        args += lastDate.toString()
        args += lastDate.toString()
        args += lastId.toString()
    }

    val selection = clauses.takeIf { it.isNotEmpty() }?.joinToString(" AND ")
    val selectionArgs = args.takeIf { it.isNotEmpty() }?.toTypedArray()
    return selection to selectionArgs
}

private const val DEFAULT_BATCH_SIZE = 500
