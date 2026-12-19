package com.example.arthone

import com.example.arthone.ingestion.sms.buildTimestampFilter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmsReaderTest {
    @Test
    fun incrementalFilterIncludesMessagesAtTheLastScanTimestamp() {
        val (selection, args) = buildTimestampFilter(1_700_000_000_000L)

        assertEquals("date >= ?", selection)
        assertArrayEquals(arrayOf("1700000000000"), args)
    }

    @Test
    fun fullScanHasNoTimestampFilter() {
        val (selection, args) = buildTimestampFilter(null)

        assertNull(selection)
        assertNull(args)
    }
}
