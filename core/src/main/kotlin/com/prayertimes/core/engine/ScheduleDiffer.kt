package com.prayertimes.core.engine

import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.DayChange
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.ScheduleDiff

object ScheduleDiffer {

    /**
     * Compares [existing] cached days against freshly [fetched] days by `dateIso`.
     * Never marks cached days as deleted when they are simply absent from a partial fetch.
     */
    fun diff(
        existing: List<DailyPrayerTimes>,
        fetched: List<DailyPrayerTimes>,
    ): ScheduleDiff {
        val existingByDate = existing.associateBy { it.dateIso }
        val added = mutableListOf<DailyPrayerTimes>()
        val updated = mutableListOf<DayChange>()
        var unchanged = 0

        for (candidate in fetched) {
            val current = existingByDate[candidate.dateIso]
            if (current == null) {
                added.add(candidate)
            } else {
                val changed = PrayerType.entries.filterTo(linkedSetOf()) { type ->
                    current.timeStringFor(type) != candidate.timeStringFor(type)
                }
                if (changed.isEmpty()) {
                    unchanged++
                } else {
                    updated.add(
                        DayChange(
                            dateIso = candidate.dateIso,
                            old = current,
                            updated = candidate,
                            changedPrayers = changed,
                        ),
                    )
                }
            }
        }

        return ScheduleDiff(
            added = added.sortedBy { it.dateIso },
            updated = updated.sortedBy { it.dateIso },
            unchangedCount = unchanged,
        )
    }
}
