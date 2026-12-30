package com.prayertimes.core

import com.prayertimes.core.engine.ScheduleDiffer
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleDifferTest {

    private val day1 = DailyPrayerTimes("colombo", "2027-01-01", "05:07", "06:22", "12:15", "15:36", "18:06", "19:21")
    private val day2 = DailyPrayerTimes("colombo", "2027-01-02", "05:08", "06:22", "12:15", "15:36", "18:06", "19:21")

    @Test
    fun `identical schedules produce no changes`() {
        val diff = ScheduleDiffer.diff(listOf(day1, day2), listOf(day1, day2))
        assertFalse(diff.hasChanges)
        assertEquals(2, diff.unchangedCount)
        assertTrue(diff.allToUpsert.isEmpty())
    }

    @Test
    fun `detects modified prayer and added day without deleting cached days`() {
        val day2Updated = day2.copy(maghrib = "18:07", isha = "19:22")
        val day3 = DailyPrayerTimes("colombo", "2027-01-03", "05:08", "06:22", "12:16", "15:37", "18:07", "19:22")

        // Partial fetch only contains day2 (modified) and day3 (new); day1 must remain untouched
        val diff = ScheduleDiffer.diff(listOf(day1, day2), listOf(day2Updated, day3))
        assertTrue(diff.hasChanges)
        assertEquals(1, diff.added.size)
        assertEquals("2027-01-03", diff.added.first().dateIso)
        assertEquals(1, diff.updated.size)
        assertEquals(setOf(PrayerType.MAGHRIB, PrayerType.ISHA), diff.updated.first().changedPrayers)
        assertEquals(0, diff.unchangedCount)
        assertEquals(2, diff.allToUpsert.size)
    }
}
