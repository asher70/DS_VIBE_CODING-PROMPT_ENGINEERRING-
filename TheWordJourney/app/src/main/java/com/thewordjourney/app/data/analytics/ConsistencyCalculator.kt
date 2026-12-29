package com.thewordjourney.app.data.analytics

import com.thewordjourney.app.data.db.DailyConsistency
import com.thewordjourney.app.data.model.BibleCanon
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

data class ConsistencyStats(
    val readToday: Boolean,
    val plannedCompletedToday: Boolean,
    val chaptersReadToday: Int,
    val durationMinutesToday: Int?,
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val totalReadingDays: Int,
    val missedDaysInCurrentMonth: Int,
    val readingDaysThisWeek: Int,
    val weeklyGoalDays: Int,
    val weeklyConsistencyPercent: Float,
    val readingDaysThisMonth: Int,
    val averageChaptersPerReadingDay: Float,
    val estimatedOtCompletionDate: LocalDate?,
    val estimatedBibleCompletionDate: LocalDate?
)

/**
 * Computes all reading habit streaks, weekly consistency, monthly stats, and pace-based ETAs
 * strictly from real [DailyConsistency] records. Never fabricates a completed day.
 */
object ConsistencyCalculator {

    fun calculate(
        records: List<DailyConsistency>,
        weeklyGoalDays: Int,
        otCompletedChapters: Int,
        totalCompletedChapters: Int,
        today: LocalDate = LocalDate.now()
    ): ConsistencyStats {
        val safeGoal = weeklyGoalDays.coerceIn(1, 7)
        val byDate = records.filter { it.hasReading }
            .associateBy { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .filterKeys { it != null }
            .mapKeys { it.key!! }

        val activeDatesSorted = byDate.keys.sorted()
        val todayRec = byDate[today]

        // Current consecutive reading-day streak:
        // If user has read today, count backward from today.
        // If not yet read today, preserve streak if they read yesterday (grace until end of today).
        val currentStreak = run {
            var anchor = when {
                byDate.containsKey(today) -> today
                byDate.containsKey(today.minusDays(1)) -> today.minusDays(1)
                else -> return@run 0
            }
            var count = 0
            while (byDate.containsKey(anchor)) {
                count++
                anchor = anchor.minusDays(1)
            }
            count
        }

        // Longest streak across all recorded dates
        val longestStreak = run {
            var best = 0
            var cur = 0
            var prev: LocalDate? = null
            for (d in activeDatesSorted) {
                cur = if (prev != null && prev.plusDays(1) == d) cur + 1 else 1
                if (cur > best) best = cur
                prev = d
            }
            best
        }

        // Current week (Mon..Sun)
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val daysThisWeek = activeDatesSorted.count { !it.isBefore(weekStart) && !it.isAfter(weekEnd) }
        val weeklyPct = ((daysThisWeek.toFloat() / safeGoal.toFloat()) * 100f).coerceIn(0f, 100f)

        // Current month
        val ym = YearMonth.from(today)
        val monthStart = ym.atDay(1)
        val daysThisMonth = activeDatesSorted.count { !it.isBefore(monthStart) && !it.isAfter(today) }

        // Missed days in current month ONLY starting from user's first recorded reading day (never before they started!)
        val firstEverDay = activeDatesSorted.firstOrNull()
        val missedThisMonth = if (firstEverDay == null || firstEverDay.isAfter(today)) {
            0
        } else {
            val startCheck = if (firstEverDay.isAfter(monthStart)) firstEverDay else monthStart
            // Do not penalize today if the day is still in progress
            val endCheck = today.minusDays(1)
            if (endCheck.isBefore(startCheck)) {
                0
            } else {
                var missed = 0
                var d = startCheck
                while (!d.isAfter(endCheck)) {
                    if (!byDate.containsKey(d)) missed++
                    d = d.plusDays(1)
                }
                missed
            }
        }

        val totalReadingDays = activeDatesSorted.size
        val totalNewUniqueOverHistory = byDate.values.sumOf { it.newUniqueChapters }
        val avgChapters = if (totalReadingDays > 0) {
            totalNewUniqueOverHistory.toFloat() / totalReadingDays.toFloat()
        } else 0f

        // Pace-based ETAs: ONLY display when >= 3 reading days exist (avoid wild single-day guesses!)
        val recentCutoff = today.minusDays(29)
        val recentDays = activeDatesSorted.filter { !it.isBefore(recentCutoff) && !it.isAfter(today) }
        val otEta: LocalDate?
        val bibleEta: LocalDate?

        if (totalReadingDays >= 3 && avgChapters > 0.05f) {
            val effectiveDaysSpan = if (recentDays.size >= 3) {
                val earliest = recentDays.first()
                java.time.temporal.ChronoUnit.DAYS.between(earliest, today).toFloat().coerceAtLeast(3f)
            } else {
                java.time.temporal.ChronoUnit.DAYS.between(activeDatesSorted.first(), today).toFloat().coerceAtLeast(3f)
            }
            val recentNewChapters = if (recentDays.size >= 3) {
                recentDays.sumOf { byDate[it]?.newUniqueChapters ?: 0 }.toFloat()
            } else {
                totalNewUniqueOverHistory.toFloat()
            }
            val dailyPace = (recentNewChapters / effectiveDaysSpan).coerceAtLeast(0.05f)
            val otRemaining = (BibleCanon.OT_TOTAL_CHAPTERS - otCompletedChapters).coerceAtLeast(0)
            val totalRemaining = (BibleCanon.BIBLE_TOTAL_CHAPTERS - totalCompletedChapters).coerceAtLeast(0)
            otEta = if (otRemaining == 0) today else today.plusDays(kotlin.math.ceil(otRemaining / dailyPace).toLong().coerceAtMost(36500L))
            bibleEta = if (totalRemaining == 0) today else today.plusDays(kotlin.math.ceil(totalRemaining / dailyPace).toLong().coerceAtMost(36500L))
        } else {
            otEta = null
            bibleEta = null
        }

        return ConsistencyStats(
            readToday = todayRec != null,
            plannedCompletedToday = todayRec?.plannedCompleted == true,
            chaptersReadToday = todayRec?.totalChaptersRead ?: 0,
            durationMinutesToday = todayRec?.durationMinutes,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            totalReadingDays = totalReadingDays,
            missedDaysInCurrentMonth = missedThisMonth,
            readingDaysThisWeek = daysThisWeek,
            weeklyGoalDays = safeGoal,
            weeklyConsistencyPercent = weeklyPct,
            readingDaysThisMonth = daysThisMonth,
            averageChaptersPerReadingDay = avgChapters,
            estimatedOtCompletionDate = otEta,
            estimatedBibleCompletionDate = bibleEta
        )
    }
}
