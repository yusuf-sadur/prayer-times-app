package com.prayertimes.core

import com.prayertimes.core.engine.HijriCalendarConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HijriCalendarConverterTest {

    @Test
    fun `converts 2027-01-01 to rajab 1448`() {
        val info = HijriCalendarConverter.fromGregorian(LocalDate.of(2027, 1, 1))
        assertEquals(1448, info.year)
        assertEquals(7, info.month)
        assertTrue(info.day in 21..23)
        assertEquals("Rajab", info.monthNameEn)
        assertEquals("رجب", info.monthNameAr)
        assertTrue(info.formattedAr().contains("هـ"))
    }
}
