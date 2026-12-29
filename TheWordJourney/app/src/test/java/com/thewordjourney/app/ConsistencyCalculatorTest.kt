package com.thewordjourney.app

import com.thewordjourney.app.data.analytics.ConsistencyCalculator
import com.thewordjourney.app.data.db.DailyConsistency
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ConsistencyCalculatorTest {

    private fun rec(date: LocalDate, planned: Boolean = true, newCh: Int = 3, totalCh: Int = 3, sessions: Int = 1): DailyConsistency =
        DailyConsistency(
            date = date.toString(),
            hasReading = true,
            plannedCompleted = planned,
            additionalReading = !planned,
            partialOnly = false,
            totalChaptersRead = totalCh,
            newUniqueChapters = newCh,
            durationMinutes = 20,
            sessionCount = sessions,
            isScheduledDay = true,
            updatedAtEpochMs = 0L
        )

    @Test
    fun `computes consecutive streaks and never counts multiple sessions as multiple days`() {
        val today = LocalDate.of(2026, 12, 28)
        val records = listOf(
            rec(today.minusDays(4), sessions = 3),
            rec(today.minusDays(3), sessions = 2),
            rec(today.minusDays(2)),
            rec(today.minusDays(1)),
            rec(today, sessions = 2)
        )
        val stats = ConsistencyCalculator.calculate(records, weeklyGoalDays = 5, otCompletedChapters = 15, totalCompletedChapters = 15, today = today)
        assertEquals(5, stats.currentStreakDays)
        assertEquals(5, stats.longestStreakDays)
        assertEquals(5, stats.totalReadingDays)
        assertEquals(0, stats.missedDaysInCurrentMonth)
        assertTrue(stats.readToday)
    }

    @Test
    fun `preserves streak during grace window if not yet read today`() {
        val today = LocalDate.of(2026, 12, 28)
        val records = listOf(
            rec(today.minusDays(3)),
            rec(today.minusDays(2)),
            rec(today.minusDays(1))
        )
        val stats = ConsistencyCalculator.calculate(records, weeklyGoalDays = 4, otCompletedChapters = 9, totalCompletedChapters = 9, today = today)
        assertEquals(3, stats.currentStreakDays)
        assertFalse(stats.readToday)
        assertEquals(0, stats.missedDaysInCurrentMonth)
    }

    @Test
    fun `tracks missed days strictly after first reading day and handles custom weekly goals`() {
        val today = LocalDate.of(2026, 12, 28)
        // Read on Dec 24, skipped Dec 25 & Dec 26, read Dec 27 & Dec 28
        val records = listOf(
            rec(LocalDate.of(2026, 12, 24)),
            rec(LocalDate.of(2026, 12, 27)),
            rec(LocalDate.of(2026, 12, 28))
        )
        val stats = ConsistencyCalculator.calculate(records, weeklyGoalDays = 3, otCompletedChapters = 9, totalCompletedChapters = 9, today = today)
        assertEquals(2, stats.currentStreakDays)
        assertEquals(2, stats.longestStreakDays)
        assertEquals(2, stats.missedDaysInCurrentMonth) // Dec 25, Dec 26
        assertEquals(3, stats.readingDaysThisMonth)
        // Dec 28 is Monday -> 1 day this week out of 3
        assertEquals(1, stats.readingDaysThisWeek)
        assertEquals(33.33f, stats.weeklyConsistencyPercent, 0.5f)
    }

    @Test
    fun `omits ETA when fewer than 3 reading days exist`() {
        val today = LocalDate.of(2026, 12, 28)
        val stats = ConsistencyCalculator.calculate(
            listOf(rec(today.minusDays(1)), rec(today)),
            weeklyGoalDays = 5,
            otCompletedChapters = 6,
            totalCompletedChapters = 6,
            today = today
        )
        assertNull(stats.estimatedOtCompletionDate)
        assertNull(stats.estimatedBibleCompletionDate)
    }

    @Test
    fun `calculates reasonable ETAs with 3 or more reading days`() {
        val today = LocalDate.of(2026, 12, 28)
        val records = listOf(
            rec(today.minusDays(4), newCh = 3),
            rec(today.minusDays(3), newCh = 3),
            rec(today.minusDays(2), newCh = 3),
            rec(today.minusDays(1), newCh = 3),
            rec(today, newCh = 3)
        )
        val stats = ConsistencyCalculator.calculate(records, weeklyGoalDays = 6, otCompletedChapters = 15, totalCompletedChapters = 15, today = today)
        assertNotNull(stats.estimatedOtCompletionDate)
        assertNotNull(stats.estimatedBibleCompletionDate)
        assertTrue(stats.estimatedBibleCompletionDate!!.isAfter(stats.estimatedOtCompletionDate))
    }
}
