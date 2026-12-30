package com.prayertimes.core

import com.prayertimes.core.engine.QiblahCalculator
import com.prayertimes.core.model.SupportedCities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblahCalculatorTest {

    @Test
    fun `colombo bearing and distance are accurate`() {
        val info = QiblahCalculator.calculate(
            SupportedCities.COLOMBO.latitude,
            SupportedCities.COLOMBO.longitude,
        )
        // Colombo -> Kaaba is ~294.7 deg (WNW), ~4605 km
        assertEquals(294.7, info.bearingDeg, 0.5)
        assertEquals("WNW", info.cardinal)
        assertEquals(4605.0, info.distanceKm, 25.0)
        assertFalse(info.isAtKaaba)
    }

    @Test
    fun `vitebsk bearing and distance are accurate`() {
        val info = QiblahCalculator.calculate(
            SupportedCities.VITEBSK.latitude,
            SupportedCities.VITEBSK.longitude,
        )
        // Vitebsk -> Kaaba is ~164.1 deg (SSE), ~3840 km
        assertEquals(164.1, info.bearingDeg, 0.5)
        assertEquals("SSE", info.cardinal)
        assertEquals(3840.0, info.distanceKm, 25.0)
    }

    @Test
    fun `makkah edge case reports at kaaba`() {
        val info = QiblahCalculator.calculate(
            QiblahCalculator.KAABA_LATITUDE,
            QiblahCalculator.KAABA_LONGITUDE,
        )
        assertTrue(info.isAtKaaba)
        assertEquals(0.0, info.distanceKm, 0.01)
    }

    @Test
    fun `major global cities compute expected bearings`() {
        // London (51.5074, -0.1278) -> ~119.0 deg (ESE)
        assertEquals(119.0, QiblahCalculator.initialBearingDeg(51.5074, -0.1278), 0.5)
        // New York (40.7128, -74.0060) -> ~58.5 deg (ENE)
        assertEquals(58.5, QiblahCalculator.initialBearingDeg(40.7128, -74.0060), 0.5)
        // Tokyo (35.6762, 139.6503) -> ~293.0 deg (WNW)
        assertEquals(293.0, QiblahCalculator.initialBearingDeg(35.6762, 139.6503), 0.5)
    }

    @Test
    fun `equator and antimeridian remain normalized`() {
        val eq = QiblahCalculator.initialBearingDeg(0.0, 0.0)
        assertTrue(eq in 0.0..360.0)
        assertEquals(58.5, eq, 0.5)

        val antiEast = QiblahCalculator.initialBearingDeg(0.0, 179.9)
        val antiWest = QiblahCalculator.initialBearingDeg(0.0, -179.9)
        assertTrue(antiEast in 0.0..360.0)
        assertTrue(antiWest in 0.0..360.0)
        assertEquals(antiEast, antiWest, 1.0)
    }

    @Test
    fun `signed angle diff and alignment handle 359 to 0 wraparound`() {
        assertEquals(2.0, QiblahCalculator.signedAngleDiff(359.0, 1.0), 0.001)
        assertEquals(-2.0, QiblahCalculator.signedAngleDiff(1.0, 359.0), 0.001)
        assertTrue(QiblahCalculator.isAligned(359.0, 1.0, toleranceDeg = 3.0))
        assertFalse(QiblahCalculator.isAligned(350.0, 1.0, toleranceDeg = 3.0))
    }
}
