package com.guildgain.app.ui.recap

import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapMemberDto
import com.guildgain.app.core.network.dto.RoastDto
import com.guildgain.app.ui.home.formatTimeRemaining
import java.time.Duration
import java.time.Instant

enum class RecapStamp(val label: String) { WELL_DONE("Well done"), NOT_DONE("Not done"), NO_SHOW("No-show"), STILL_GOING("Still going") }

/** One person's card. [rank] is their finishing place; [roasts] are the ones to list on this card. */
data class RecapEntry(
    val member: RecapMemberDto,
    val stamp: RecapStamp,
    val rank: Int?,
    val phrase: String,
    val roasts: List<RoastDto>,
)

data class RecapSection(val challenge: RecapChallengeDto, val entries: List<RecapEntry>)

/** The amount to reach that day, if the challenge sets one. */
fun dailyGoal(challenge: RecapChallengeDto): Double? =
    challenge.goal?.takeIf { it.period == "DAY" }?.value

/** What they had logged by [position] on the 6am to 10pm line; daily totals count from the start. */
fun totalAt(member: RecapMemberDto, window: DayWindowDto, position: Float): Double =
    member.sessions
        .filter { it.recordedAt == null || timelinePosition(it.recordedAt, window) <= position }
        .sumOf { it.value }

/** When the goal was reached, or the last set when there is none to reach. Null if no time is known. */
private fun finishedAt(member: RecapMemberDto, goal: Double?): Instant? {
    var running = member.sessions.filter { it.recordedAt == null }.sumOf { it.value }
    if (goal != null && running >= goal) return null
    val timed = member.sessions
        .mapNotNull { set -> set.recordedAt?.let { Instant.parse(it) to set.value } }
        .sortedBy { it.first }
    if (goal != null) {
        for ((time, value) in timed) {
            running += value
            if (running >= goal) return time
        }
    }
    // A weekend multiplier can finish someone below the written goal.
    return timed.lastOrNull()?.first
}

private fun phrase(member: RecapMemberDto, goal: Double?, finished: Instant?, window: DayWindowDto): String {
    val share = goal?.takeIf { it > 0 }?.let { member.total / it }
    return when (member.status) {
        "NONE" -> "Never showed up"
        "SHORT" -> when {
            share != null && share >= 0.8 -> "So close"
            share != null && share >= 0.4 -> "Halfway hero"
            else -> "Barely warmed up"
        }
        else -> when {
            "CUTTING_IT_CLOSE" in member.tags -> "Cutting it close"
            share != null && share >= 1.5 -> "Overachiever"
            "ONE_GO" in member.tags -> "Done in one go"
            goal != null && finished != null &&
                Duration.between(Instant.parse(window.dayStart), finished).toHours() < 9 -> "Early bird"
            "FIRST_IN" in member.tags -> "First in"
            else -> "Got it done"
        }
    }
}

/**
 * The cards for each challenge: finishers in the order they finished, then the rest.
 * Someone with nothing logged gets one card for the day, and roasts are listed once.
 */
fun recapSections(challenges: List<RecapChallengeDto>, window: DayWindowDto): List<RecapSection> {
    val absent = mutableSetOf<String>()
    val roasted = mutableSetOf<String>()
    return challenges.mapNotNull { challenge ->
        val goal = dailyGoal(challenge)
        val (going, closed) = challenge.members.map { it to finishedAt(it, goal) }.partition { it.first.stillGoing }
        val timed = closed
        val done = timed.filter { it.first.status == "DONE" }
            .sortedWith(compareBy<Pair<RecapMemberDto, Instant?>, Instant?>(nullsLast()) { it.second }
                .thenByDescending { it.first.total })
        val short = timed.filter { it.first.status == "SHORT" }.sortedByDescending { it.first.total }
        val none = timed.filter { it.first.status == "NONE" && absent.add(it.first.user.id) }
        val open = going.sortedByDescending { it.first.total }
        val entries = (done + open + short + none).mapIndexed { index, (member, finished) ->
            val stamp = when {
                member.stillGoing -> RecapStamp.STILL_GOING
                member.status == "DONE" -> RecapStamp.WELL_DONE
                member.status == "SHORT" -> RecapStamp.NOT_DONE
                else -> RecapStamp.NO_SHOW
            }
            RecapEntry(
                member = member,
                stamp = stamp,
                rank = (index + 1).takeIf { stamp == RecapStamp.WELL_DONE },
                phrase = if (member.stillGoing) {
                    member.dayEndsAt?.let { formatTimeRemaining(it) }.orEmpty()
                } else {
                    phrase(member, goal, finished, window)
                },
                roasts = if (member.roasts.isNotEmpty() && roasted.add(member.user.id)) member.roasts else emptyList(),
            )
        }
        entries.takeIf { it.isNotEmpty() }?.let { RecapSection(challenge, it) }
    }
}
