package com.example.arthone

import com.example.arthone.ui.dashboard.formatAmount
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class CurrencyFormattingTest {
    @Test
    fun formatsInrAsRupeesEvenWhenDeviceLocaleIsUs() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)

            assertEquals("₹1,234.50", formatAmount(123450, "INR"))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
