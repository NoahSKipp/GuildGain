package com.guildgain.app

import com.guildgain.app.core.network.dto.LogRequestDto
import com.guildgain.app.core.network.dto.PersonDto

fun lateEntry(
    id: String = "r",
    status: String = "PENDING",
    mine: Boolean = false,
    canVote: Boolean = false,
    myVote: Boolean? = null,
    localDate: String = "2026-12-30",
    closesAt: String = "2027-01-01T00:00:00Z",
    from: String = "alex",
) = LogRequestDto(
    id = id,
    guildId = "g1",
    competitionId = "c",
    competitionName = "Push-up Ladder",
    metricType = "REPS",
    value = 40.0,
    localDate = localDate,
    status = status,
    createdAt = "2026-12-31T20:00:00Z",
    closesAt = closesAt,
    requester = PersonDto(from, from, from),
    mine = mine,
    canVote = canVote,
    myVote = myVote,
)
