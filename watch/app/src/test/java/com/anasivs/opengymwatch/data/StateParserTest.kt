package com.anasivs.opengymwatch.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StateParserTest {
    private val doc = """
        {
          "_ts": 1760000000000, "unit": "lb", "restSec": 120,
          "routines": [
            {"id": "push", "name": "Push", "emoji": "💪", "ex": [{"id": "1"}, {"id": "2"}, {"id": "3"}]},
            {"id": "pull", "name": "Pull", "ex": [{"id": "4"}]},
            {"id": "legs", "name": "Legs", "ex": []}
          ],
          "week": {"1": "push", "3": ["pull", "legs"], "5": "gone", "6": ""},
          "dayPlan": {"2026-10-22": "rest", "2026-10-23": "legs"},
          "workouts": [{"id": "a", "d": "2026-10-13"}, {"id": "b", "d": "2026-10-20"}, {"id": "c", "d": "2026-10-06"}],
          "queue": null, "coach": null
        }
    """.trimIndent()

    @Test
    fun parsesTheFieldsTheWatchUses() {
        val s = StateParser.parse(doc)
        assertEquals(listOf("push", "pull", "legs"), s.routines.map { it.id })
        assertEquals(3, s.routines[0].exerciseCount)
        assertEquals("💪", s.routines[0].emoji)
        assertNull(s.routines[1].emoji)
        assertEquals(listOf("push"), s.week[1])
        assertEquals(listOf("pull", "legs"), s.week[3])
        assertEquals(emptyList<String>(), s.week[6])
        assertEquals("rest", s.dayPlan["2026-10-22"])
        assertEquals(3, s.workoutCount)
        assertEquals("2026-10-20", s.lastWorkoutDay)
        assertEquals(120, s.restSec)
        assertEquals("lb", s.unit)
    }

    @Test
    fun toleratesAnEmptyProfile() {
        val s = StateParser.parse("""{"unit":"kg"}""")
        assertEquals(0, s.routines.size)
        assertEquals(90, s.restSec)
        assertNull(s.lastWorkoutDay)
    }

    @Test
    fun weekdayPicksTheWeeklyPlan() {
        val s = StateParser.parse(doc)
        // 2026-10-19 is a Monday (JS weekday 1), 2026-10-21 a Wednesday (3), 2026-10-25 a Sunday (0).
        assertEquals(listOf("push"), Plan.routinesFor(s, LocalDate.of(2026, 10, 19)).map { it.id })
        assertEquals(listOf("pull", "legs"), Plan.routinesFor(s, LocalDate.of(2026, 10, 21)).map { it.id })
        assertEquals(emptyList<String>(), Plan.routinesFor(s, LocalDate.of(2026, 10, 25)).map { it.id })
        assertEquals(0, Plan.weekdayOf(LocalDate.of(2026, 10, 25)))
    }

    @Test
    fun dayPlanOverridesTheWeek() {
        val s = StateParser.parse(doc)
        assertEquals(emptyList<String>(), Plan.routinesFor(s, LocalDate.of(2026, 10, 22)).map { it.id })
        assertEquals(listOf("legs"), Plan.routinesFor(s, LocalDate.of(2026, 10, 23)).map { it.id })
    }

    @Test
    fun unknownRoutineIdsAreDropped() {
        val s = StateParser.parse(doc)
        // Friday points at a routine that no longer exists.
        assertEquals(emptyList<String>(), Plan.routinesFor(s, LocalDate.of(2026, 10, 30)).map { it.id })
    }
}
