package com.guildgain.app.core.network.dto

import kotlinx.serialization.Serializable

/** Decides who takes 1st when a challenge ends in a tie. Phases: CONSENT, SUGGEST, VOTE, PLAY, JUDGE, DONE. */
@Serializable
data class TiebreakerDto(
    val phase: String,
    val round: Int = 1,
    val maxRounds: Int = 3,
    val deadline: String,
    val playerIds: List<String> = emptyList(),
    val isPlayer: Boolean = false,
    val needed: Int = 0,
    val answeredIds: List<String> = emptyList(),
    val myChoices: List<String> = emptyList(),
    val options: List<TiebreakerOptionDto> = emptyList(),
    val chosen: String? = null,
    val metricType: String? = null,
    val exercise: String? = null,
    val playStart: String? = null,
    val playEnd: String? = null,
    val todayTarget: Double? = null,
    val standings: List<TiebreakerStandingDto> = emptyList(),
    val outcome: String? = null,
    val winnerIds: List<String> = emptyList(),
)

@Serializable
data class TiebreakerOptionDto(
    val id: String,
    val userId: String? = null,
    val label: String,
    val active: Boolean = true,
    val votes: Int? = null,
)

@Serializable
data class TiebreakerStandingDto(val userId: String, val value: Double = 0.0, val out: Boolean = false)

@Serializable
data class TiebreakerVoteRequestDto(val phase: String, val round: Int, val choices: List<String>)

/** What a player suggests; only the fields its [type] needs are set. */
@Serializable
data class TiebreakerRuleDto(
    val type: String,
    val metricType: String? = null,
    val exercise: String? = null,
    val days: Int? = null,
    val weekend: Boolean? = null,
    val target: Double? = null,
    val step: Double? = null,
    val text: String? = null,
)

@Serializable
data class TiebreakerSuggestionRequestDto(val rule: TiebreakerRuleDto? = null)

@Serializable
data class TiebreakerToggleRequestDto(val enabled: Boolean)
