package com.example.arthone

import com.example.arthone.ui.ledger.MonthFilter
import com.example.arthone.ui.ledger.toMillisRange
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerMonthFilterTest {
    @Test
    fun monthRangeUsesIndiaLocalMidnightBoundaries() {
        val month = YearMonth.of(2026, 1)

        val (start, end) = MonthFilter.SpecificMonth(month)
            .toMillisRange(ZoneId.of("Asia/Kolkata"))

        assertEquals(
            month.atDay(1).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(),
            start
        )
        assertEquals(
            month.plusMonths(1).atDay(1).atStartOfDay(ZoneId.of("Asia/Kolkata"))
                .toInstant()
                .toEpochMilli() - 1,
            end
        )
    }

    @Test
    fun allTimeFilterHasNoDateBounds() {
        assertEquals(null to null, MonthFilter.AllTime.toMillisRange())
    }
}
