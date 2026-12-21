package com.example.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure calculation utilities for daily mastery percentage, streak progression,
 * and date formatting so JUnit can verify core tracking rules deterministically.
 */
object MasteryCalculator {

    /**
     * Computes mastery percentage (0..100) from today's memorization and review progress
     * against daily targets, with a small bounded penalty for unresolved forgetting points.
     *
     * Formula:
     * - Memorization ratio weighted 55% (capped at 1.0)
     * - Review ratio weighted 45% (capped at 1.0)
     * - If one target is 0, the other receives 100% weight
     * - Each unresolved forgetting point deducts 4 points, capped at 20 points max
     */
    fun calculateMasteryPercent(
        memDone: Int,
        memTarget: Int,
        revDone: Int,
        revTarget: Int,
        unresolvedForgettingCount: Int
    ): Int {
        val safeMemDone = memDone.coerceAtLeast(0)
        val safeRevDone = revDone.coerceAtLeast(0)
        val safeMemTarget = memTarget.coerceAtLeast(0)
        val safeRevTarget = revTarget.coerceAtLeast(0)

        if (safeMemTarget == 0 && safeRevTarget == 0) return 0

        val memRatio = if (safeMemTarget > 0) min(1.0, safeMemDone.toDouble() / safeMemTarget) else 0.0
        val revRatio = if (safeRevTarget > 0) min(1.0, safeRevDone.toDouble() / safeRevTarget) else 0.0

        val baseScore = when {
            safeMemTarget > 0 && safeRevTarget > 0 -> (memRatio * 55.0) + (revRatio * 45.0)
            safeMemTarget > 0 -> memRatio * 100.0
            else -> revRatio * 100.0
        }

        val penalty = if (baseScore > 0.0) {
            min(20.0, unresolvedForgettingCount.coerceAtLeast(0) * 4.0)
        } else {
            0.0
        }

        return (baseScore - penalty).roundToInt().coerceIn(0, 100)
    }

    /**
     * Updates a person's daily streak when progress is logged on [todayEpochDay].
     */
    fun calculateUpdatedStreak(
        currentStreak: Int,
        lastActivityEpochDay: Long,
        todayEpochDay: Long
    ): Int {
        if (currentStreak <= 0 || lastActivityEpochDay <= 0L) return 1
        return when {
            todayEpochDay == lastActivityEpochDay -> currentStreak.coerceAtLeast(1)
            todayEpochDay == lastActivityEpochDay + 1L -> currentStreak + 1
            todayEpochDay > lastActivityEpochDay + 1L -> 1
            else -> currentStreak.coerceAtLeast(1)
        }
    }

    fun currentEpochDay(nowMillis: Long = System.currentTimeMillis()): Long =
        nowMillis / 86_400_000L

    fun formatArabicDate(nowMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        return formatter.format(Date(nowMillis))
    }

    fun formatReadableDate(nowMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ar"))
        return formatter.format(Date(nowMillis))
    }
}
