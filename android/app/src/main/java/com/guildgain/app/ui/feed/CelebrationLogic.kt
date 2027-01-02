package com.guildgain.app.ui.feed

import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.TotalDto
import java.time.LocalDate
import kotlin.math.floor

/** What the challenge says about the player right after posting; null where it says nothing. */
data class CelebrationStats(
    val rank: Int? = null,
    val players: Int? = null,
    val percent: Int? = null,
    val reached: Boolean = false,
    val daily: Boolean = false,
)

/** The screen shown after posting today. [loaded] turns true once the figures have been asked for. */
data class Celebration(
    val competitionId: String,
    val postId: String,
    val totals: List<TotalDto>,
    val sessionCount: Int,
    val name: String = "",
    val streak: Int? = null,
    val stats: CelebrationStats = CelebrationStats(),
    val loaded: Boolean = false,
)

fun celebrationStats(detail: CompetitionDetailDto?, userId: String?): CelebrationStats {
    if (detail == null) return CelebrationStats()
    val mine = detail.participants.find { it.userId == userId }
    val period = detail.currentPeriod
    val done = period?.myValue ?: mine?.currentValue
    val target = period?.effectiveTarget ?: detail.targetValue
    val share = if (done != null && target != null && target > 0) done / target else null
    val ranked = mine?.takeIf { detail.participants.size > 1 }
    return CelebrationStats(
        rank = ranked?.rank,
        players = ranked?.let { detail.participants.size },
        // Rounded down, so 99.9% never reads as done. The nudge absorbs floating point error.
        percent = share?.let { floor(it * 100 + 1e-6).toInt() },
        reached = targetReached(detail, userId),
        daily = period != null && detail.rulesConfig?.cadence == "DAILY",
    )
}

fun celebrationHeadline(name: String): String {
    val first = name.trim().substringBefore(' ')
    return if (first.isEmpty()) "Nicely done" else "Nicely done, $first"
}

fun celebrationLine(stats: CelebrationStats): String = when {
    !stats.reached -> "Another day logged"
    stats.daily -> "Today's target is in the bag"
    else -> "Your target is in the bag"
}

/** How far round the ring goes: all the way when there is no target to fall short of. */
fun ringFraction(stats: CelebrationStats): Float =
    stats.percent?.let { (it / 100f).coerceIn(0f, 1f) } ?: 1f

enum class DayMark { DONE, TODAY, EMPTY }

/** Monday to Sunday. Only the days the current [streak] reaches back to are known to be done. */
fun weekMarks(today: LocalDate, streak: Int): List<DayMark> {
    val todayIndex = today.dayOfWeek.value - 1
    return List(7) { day ->
        when {
            day == todayIndex -> DayMark.TODAY
            day < todayIndex && todayIndex - day < streak -> DayMark.DONE
            else -> DayMark.EMPTY
        }
    }
}
