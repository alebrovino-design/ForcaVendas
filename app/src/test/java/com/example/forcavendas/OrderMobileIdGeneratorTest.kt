package com.example.forcavendas

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class OrderMobileIdGeneratorTest {
    @Test
    fun includesTwoDigitYearAndKeepsLeadingDayZero() {
        val calendar = Calendar.getInstance(TimeZone.getDefault()).apply {
            clear()
            set(2026, Calendar.DECEMBER, 3, 14, 25)
        }

        assertEquals(2603121425L, OrderMobileIdGenerator.format(calendar.time))
    }
}
