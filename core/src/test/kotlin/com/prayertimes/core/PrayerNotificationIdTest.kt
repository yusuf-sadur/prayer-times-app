package com.prayertimes.core

import com.prayertimes.core.model.NotificationConfig
import com.prayertimes.core.model.PrayerNotificationId
import com.prayertimes.core.model.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrayerNotificationIdTest {

    @Test
    fun mirrorToWatchDefaultsToFalse() {
        assertFalse(NotificationConfig().mirrorToWatch)
    }

    @Test
    fun dismissalIdIsDeterministicAcrossDevices() {
        val phoneId = PrayerNotificationId.dismissalId(
            cityId = "colombo",
            dateIso = "2027-01-01",
            prayer = PrayerType.FAJR,
            isReminder = false,
        )
        val watchId = PrayerNotificationId.dismissalId(
            cityId = " colombo ",
            dateIso = " 2027-01-01 ",
            prayer = PrayerType.FAJR,
            isReminder = false,
        )
        assertEquals("prayer:colombo:2027-01-01:FAJR:exact", phoneId)
        assertEquals(phoneId, watchId)
    }

    @Test
    fun dismissalIdDiffersByKindDateAndCity() {
        val exact = PrayerNotificationId.dismissalId("colombo", "2027-01-01", PrayerType.MAGHRIB, false)
        val reminder = PrayerNotificationId.dismissalId("colombo", "2027-01-01", PrayerType.MAGHRIB, true)
        val nextDay = PrayerNotificationId.dismissalId("colombo", "2027-01-02", PrayerType.MAGHRIB, false)
        val otherCity = PrayerNotificationId.dismissalId("vitebsk", "2027-01-01", PrayerType.MAGHRIB, false)

        assertNotEquals(exact, reminder)
        assertNotEquals(exact, nextDay)
        assertNotEquals(exact, otherCity)
    }

    @Test
    fun dismissalIdReturnsNullWhenDateMissing() {
        assertNull(PrayerNotificationId.dismissalId("colombo", null, PrayerType.ISHA, false))
        assertNull(PrayerNotificationId.dismissalId("colombo", "   ", PrayerType.ISHA, true))
    }
}
