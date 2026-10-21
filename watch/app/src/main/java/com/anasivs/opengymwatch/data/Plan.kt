package com.anasivs.opengymwatch.data

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Which routines a day opens with. Mirrors `effectiveRoutineIds` in the upstream
 * frontend/src/lib/history.js for the two sources the watch knows: a per-date override
 * (`dayPlan`, "rest" wins over everything) and the weekly plan (`week`).
 *
 * Not yet mirrored: the planner's floating queue (`queue`) and pinned days. A profile that
 * uses the planner shows its weekday routines here until that lands.
 */
object Plan {
    fun routinesFor(s: Snapshot, date: LocalDate): List<Routine> {
        val byId = s.routines.associateBy { it.id }
        val override = s.dayPlan[date.toString()]
        if (override == "rest") return emptyList()
        if (override != null) byId[override]?.let { return listOf(it) }
        return (s.week[weekdayOf(date)] ?: emptyList()).mapNotNull { byId[it] }
    }

    /** openGym counts weekdays like JavaScript: Sunday is 0. java.time counts Monday as 1, Sunday as 7. */
    fun weekdayOf(date: LocalDate): Int = if (date.dayOfWeek == DayOfWeek.SUNDAY) 0 else date.dayOfWeek.value
}
