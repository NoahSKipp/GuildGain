package com.guildgain.app.ui.feed

import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.DayStatusDto
import com.guildgain.app.core.network.dto.DayWindowDto
import java.time.Instant
import java.time.ZoneId

/** The local calendar day containing [now]; 23 or 25 hours long when the clocks change. */
fun dayWindow(now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): DayWindowDto {
    val date = now.atZone(zone).toLocalDate()
    return DayWindowDto(
        localDate = date.toString(),
        dayStart = date.atStartOfDay(zone).toInstant().toString(),
        dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toString(),
    )
}

/** Whether what counts today is reached: the period's quota, or else the whole goal. */
fun targetReached(detail: CompetitionDetailDto?, userId: String?): Boolean {
    if (detail == null) return false
    detail.currentPeriod?.let { return it.myValue >= it.effectiveTarget }
    val target = detail.targetValue ?: return false
    val mine = detail.participants.find { it.userId == userId } ?: return false
    return mine.currentValue >= target
}

enum class FinishState { HIDDEN, DISABLED, ENABLED, FINISHED }

/** Only guild challenges can be finished, and only once per day after logging something. */
fun finishState(hasGuild: Boolean, status: DayStatusDto?): FinishState = when {
    !hasGuild -> FinishState.HIDDEN
    status == null -> FinishState.DISABLED
    status.finished -> FinishState.FINISHED
    status.canFinish -> FinishState.ENABLED
    else -> FinishState.DISABLED
}
