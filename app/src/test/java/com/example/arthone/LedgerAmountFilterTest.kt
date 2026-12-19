package com.example.arthone

import com.example.arthone.ui.ledger.parseMinorUnits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerAmountFilterTest {
    @Test
    fun parsesRupeesAsExactPaise() {
        assertEquals(12345L, parseMinorUnits("123.45"))
        assertEquals(120L, parseMinorUnits("1.2"))
        assertEquals(100L, parseMinorUnits("1"))
    }

    @Test
    fun rejectsFractionsSmallerThanOnePaiseAndOverflow() {
        assertNull(parseMinorUnits("1.001"))
        assertNull(parseMinorUnits("999999999999999999999999"))
    }
}
