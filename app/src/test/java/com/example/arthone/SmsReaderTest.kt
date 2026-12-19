package com.example.arthone

import com.example.arthone.ingestion.sms.buildSmsPageSelection
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmsReaderTest {
    @Test
    fun incrementalFilterIncludesMessagesAtTheLastScanTimestamp() {
        val (selection, args) = buildSmsPageSelection(1_700_000_000_000L, null, null)

        assertEquals("date >= ?", selection)
        assertArrayEquals(arrayOf("1700000000000"), args)
    }

    @Test
    fun fullScanHasNoTimestampFilter() {
        val (selection, args) = buildSmsPageSelection(null, null, null)

        assertNull(selection)
        assertNull(args)
    }

    @Test
    fun subsequentPageContinuesAtEqualTimestampsUsingMessageId() {
        val (selection, args) = buildSmsPageSelection(100L, 200L, 42L)

        assertEquals("date >= ? AND (date < ? OR (date = ? AND _id < ?))", selection)
        assertArrayEquals(arrayOf("100", "200", "200", "42"), args)
    }
}
