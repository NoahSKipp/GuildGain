package com.guildgain.app.ui.feed

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** The look of a challenge on the feed. To add one, add a line here and, if it needs words, one in [NAME_WORDS]. */
enum class ChallengeKind(val icon: ImageVector, val color: Color) {
    PUSHUP(PushUpIcon, Color(0xFFE5604D)),
    PULLUP(PullUpIcon, Color(0xFF9B7BEA)),
    SQUAT(SquatIcon, Color(0xFFD9679C)),
    RUN(Icons.AutoMirrored.Rounded.DirectionsRun, Color(0xFFF59E0B)),
    WALK(Icons.AutoMirrored.Rounded.DirectionsWalk, Color(0xFF4CAF6D)),
    CYCLE(Icons.AutoMirrored.Rounded.DirectionsBike, Color(0xFF2FB5A8)),
    SWIM(Icons.Rounded.Pool, Color(0xFF3D9BE0)),
    STRETCH(Icons.Rounded.SelfImprovement, Color(0xFF7FA8C9)),
    STRENGTH(Icons.Rounded.FitnessCenter, Color(0xFFE5854D)),
    TIME(Icons.Rounded.Timer, Color(0xFF6C8CFF)),
    BURN(Icons.Rounded.LocalFireDepartment, Color(0xFFFF7043)),
    OTHER(Icons.Rounded.EmojiEvents, Color(0xFFD4A72C)),
}

/** Checked in order against the challenge's name and unit; whole words only. */
private val NAME_WORDS = listOf(
    ChallengeKind.PUSHUP to """(push|press)[- ]?ups?""",
    ChallengeKind.PULLUP to """(pull|chin)[- ]?ups?""",
    ChallengeKind.SQUAT to """squat\w*""",
    ChallengeKind.SWIM to """swim\w*|pool""",
    ChallengeKind.CYCLE to """bike|biking|cycl\w*|ride|riding""",
    ChallengeKind.WALK to """walk\w*|hik(e|es|ing)""",
    ChallengeKind.RUN to """run|runs|running|jog\w*|marathon""",
    ChallengeKind.STRETCH to """plank\w*|yoga|stretch\w*""",
).map { (kind, words) -> kind to Regex("""\b($words)\b""", RegexOption.IGNORE_CASE) }

fun challengeKind(
    name: String,
    unitLabel: String?,
    metricType: String?,
    sportCategory: String? = null,
): ChallengeKind {
    val words = "$name ${unitLabel.orEmpty()}"
    NAME_WORDS.firstOrNull { (_, regex) -> regex.containsMatchIn(words) }?.let { return it.first }
    // Running is what the creation form starts on, so only the other sports are a real choice.
    when (sportCategory) {
        "SWIMMING" -> return ChallengeKind.SWIM
        "CYCLING" -> return ChallengeKind.CYCLE
        "WALKING" -> return ChallengeKind.WALK
        "STRENGTH" -> return ChallengeKind.STRENGTH
    }
    return when (metricType) {
        "DISTANCE_KM" -> ChallengeKind.RUN
        "STEPS" -> ChallengeKind.WALK
        "VOLUME_KG", "REPS", "WORKOUT_COUNT" -> ChallengeKind.STRENGTH
        "ACTIVE_MINUTES", "DURATION_SECONDS" -> ChallengeKind.TIME
        "CALORIES_KCAL" -> ChallengeKind.BURN
        else -> ChallengeKind.OTHER
    }
}
