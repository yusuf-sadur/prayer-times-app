package com.prayertimes.core.engine

import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.PrayerInstantEvent
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.PrayerWindowState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object PrayerTimeCalculator {

    private val twelveHourFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    private val twentyFourHourFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    /**
     * Resolves a single prayer time on [schedule] into an exact UTC [Instant]
     * in the city's [zone].
     *
     * Handles high-latitude summer nights (e.g., Vitebsk in June) where Isha
     * occurs after local midnight (e.g. Maghrib 21:45, Isha 01:00 on the next day).
     */
    fun resolveInstant(
        schedule: DailyPrayerTimes,
        prayer: PrayerType,
        zone: ZoneId,
    ): Instant {
        val baseDate = schedule.localDate()
        val time = schedule.timeFor(prayer)
        val effectiveDate = if (
            prayer == PrayerType.ISHA && time.isBefore(schedule.timeFor(PrayerType.MAGHRIB))
        ) {
            baseDate.plusDays(1)
        } else {
            baseDate
        }
        return effectiveDate.atTime(time).atZone(zone).toInstant()
    }

    /**
     * Builds a chronologically sorted event timeline from the supplied daily schedules.
     *
     * When two events share the exact same instant (e.g., Vitebsk June solstice where
     * yesterday's midnight-wrapped Isha equals today's Fajr at 01:00), the newer day's
     * prayer (Fajr) supersedes the previous day's Isha so progression moves cleanly to Sunrise.
     */
    fun buildTimeline(
        schedules: List<DailyPrayerTimes>,
        zone: ZoneId,
    ): List<PrayerInstantEvent> {
        val raw = schedules
            .distinctBy { it.dateIso }
            .flatMap { day ->
                val date = day.localDate()
                PrayerType.entries.map { type ->
                    PrayerInstantEvent(
                        prayer = type,
                        scheduleDate = date,
                        instant = resolveInstant(day, type, zone),
                    )
                }
            }
            .sortedWith(
                compareBy<PrayerInstantEvent> { it.instant }
                    .thenBy { it.scheduleDate }
                    .thenBy { it.prayer.ordinal },
            )

        // Collapse exact-instant duplicates keeping the later scheduleDate (e.g. today's Fajr over yesterday's Isha)
        val collapsed = mutableListOf<PrayerInstantEvent>()
        for (event in raw) {
            if (collapsed.isNotEmpty() && collapsed.last().instant == event.instant) {
                collapsed[collapsed.lastIndex] = event
            } else {
                collapsed.add(event)
            }
        }
        return collapsed
    }

    fun computeWindow(
        now: Instant,
        city: CityConfig,
        yesterday: DailyPrayerTimes?,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes?,
    ): PrayerWindowState {
        val zone = ZoneId.of(city.zoneId)
        val currentDate = now.atZone(zone).toLocalDate()
        val schedules = listOfNotNull(yesterday, today, tomorrow)
        val timeline = buildTimeline(schedules, zone)

        val currentEvent = timeline.lastOrNull { !it.instant.isAfter(now) }
            ?: run {
                val prevIshaTime = today.timeFor(PrayerType.ISHA)
                val prevIshaDate = if (prevIshaTime.isBefore(today.timeFor(PrayerType.MAGHRIB))) {
                    today.localDate()
                } else {
                    today.localDate().minusDays(1)
                }
                PrayerInstantEvent(
                    prayer = PrayerType.ISHA,
                    scheduleDate = today.localDate().minusDays(1),
                    instant = prevIshaDate.atTime(prevIshaTime).atZone(zone).toInstant(),
                )
            }

        val nextEvent = timeline.firstOrNull { it.instant.isAfter(now) }
            ?: PrayerInstantEvent(
                prayer = PrayerType.FAJR,
                scheduleDate = today.localDate().plusDays(1),
                instant = today.localDate().plusDays(1)
                    .atTime(today.timeFor(PrayerType.FAJR))
                    .atZone(zone)
                    .toInstant(),
            )

        val totalMs = Duration.between(currentEvent.instant, nextEvent.instant).toMillis()
            .coerceAtLeast(1L)
        val elapsedMs = Duration.between(currentEvent.instant, now).toMillis()
        val progress = (elapsedMs.toDouble() / totalMs.toDouble()).toFloat().coerceIn(0f, 1f)
        val remaining = Duration.between(now, nextEvent.instant).let {
            if (it.isNegative) Duration.ZERO else it
        }

        return PrayerWindowState(
            city = city,
            currentDate = currentDate,
            todaySchedule = today,
            currentPrayer = currentEvent.prayer,
            currentPrayerStart = currentEvent.instant,
            nextPrayer = nextEvent.prayer,
            nextPrayerTime = nextEvent.instant,
            progressFraction = progress,
            remaining = remaining,
        )
    }

    /**
     * Computes the exact next instant at which widgets, tiles, or transition alarms
     * should refresh: whichever comes first between the next prayer transition and
     * the next local midnight in [city]'s timezone.
     */
    fun computeNextRefreshInstant(
        now: Instant,
        city: CityConfig,
        yesterday: DailyPrayerTimes?,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes?,
    ): Instant {
        val zone = ZoneId.of(city.zoneId)
        val window = computeWindow(now, city, yesterday, today, tomorrow)
        val nextMidnight = now.atZone(zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
        return if (window.nextPrayerTime.isBefore(nextMidnight)) {
            window.nextPrayerTime
        } else {
            nextMidnight
        }
    }

    /**
     * Finds the next enabled prayer event strictly after [now] across the supplied timeline.
     */
    fun findNextEnabledEvent(
        now: Instant,
        city: CityConfig,
        schedules: List<DailyPrayerTimes>,
        isEnabled: (PrayerType) -> Boolean,
    ): PrayerInstantEvent? {
        val zone = ZoneId.of(city.zoneId)
        return buildTimeline(schedules, zone)
            .firstOrNull { it.instant.isAfter(now) && isEnabled(it.prayer) }
    }

    fun formatCountdown(duration: Duration): String {
        val totalSeconds = duration.seconds.coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatCompactCountdown(duration: Duration): String {
        val totalMinutes = ((duration.seconds.coerceAtLeast(0L) + 59) / 60)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatTime(hhmm: String, use24Hour: Boolean): String {
        val time = LocalTime.parse(hhmm, DailyPrayerTimes.HH_MM)
        return formatTime(time, use24Hour)
    }

    fun formatTime(time: LocalTime, use24Hour: Boolean): String =
        if (use24Hour) {
            time.format(twentyFourHourFormatter)
        } else {
            time.format(twelveHourFormatter)
        }

    fun formatInstant(instant: Instant, zoneId: String, use24Hour: Boolean): String =
        formatTime(instant.atZone(ZoneId.of(zoneId)).toLocalTime(), use24Hour)

    fun currentDateInZone(now: Instant, city: CityConfig): LocalDate =
        now.atZone(ZoneId.of(city.zoneId)).toLocalDate()
}
