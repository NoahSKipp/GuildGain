package com.guildgain.app.core.update

import java.time.Instant

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val remoteBuildCode: Int?,
    val remoteCommitSha: String?,
    val downloadUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val expectedSha256: String?,
    val updatedAtIso: String?,
    val releaseNotes: String,
    val htmlUrl: String,
    val releaseKey: String,
)

data class ParsedReleaseMetadata(
    val buildCode: Int? = null,
    val commitSha: String? = null,
    val sha256: String? = null,
)

private val BUILD_REGEX = Regex("""Build:\*\*\s*`(\d+)`|Build:\s*`(\d+)`""", RegexOption.IGNORE_CASE)
private val COMMIT_REGEX = Regex("""Commit:\*\*\s*`([0-9a-fA-F]{6,40})`|Commit:\s*`([0-9a-fA-F]{6,40})`""", RegexOption.IGNORE_CASE)
private val SHA256_REGEX = Regex("""SHA-256:\*\*\s*`([0-9a-fA-F]{64})`|SHA-256:\s*`([0-9a-fA-F]{64})`""", RegexOption.IGNORE_CASE)

fun compareSemVer(a: String, b: String): Int {
    val partsA = normalizeVersionParts(a)
    val partsB = normalizeVersionParts(b)
    val maxLen = maxOf(partsA.size, partsB.size)
    for (i in 0 until maxLen) {
        val va = partsA.getOrElse(i) { 0 }
        val vb = partsB.getOrElse(i) { 0 }
        if (va != vb) return va.compareTo(vb)
    }
    return 0
}

private fun normalizeVersionParts(raw: String): List<Int> {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")
    if (cleaned.isEmpty()) return listOf(0)
    return cleaned.split(".").map { it.toIntOrNull() ?: 0 }
}

fun parseMetadataFromNotes(notes: String): ParsedReleaseMetadata {
    val buildMatch = BUILD_REGEX.find(notes)
    val buildCode = (buildMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        ?: buildMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() })
        ?.toIntOrNull()

    val commitMatch = COMMIT_REGEX.find(notes)
    val commitSha = (commitMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        ?: commitMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() })

    val shaMatch = SHA256_REGEX.find(notes)
    val sha256 = (shaMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        ?: shaMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() })
        ?.lowercase()

    return ParsedReleaseMetadata(
        buildCode = buildCode,
        commitSha = commitSha,
        sha256 = sha256,
    )
}

fun isUpdateNewer(
    remote: ReleaseUpdateInfo,
    currentVersionName: String,
    currentVersionCode: Int,
    currentCommitSha: String,
    currentBuildEpochSec: Long,
): Boolean {
    val semVerCmp = compareSemVer(remote.versionName, currentVersionName)
    if (semVerCmp > 0) return true
    if (semVerCmp < 0) return false

    if (remote.remoteBuildCode != null) {
        return remote.remoteBuildCode > currentVersionCode
    }

    if (!remote.remoteCommitSha.isNullOrBlank() &&
        currentCommitSha.isNotBlank() &&
        !currentCommitSha.equals("dev", ignoreCase = true)
    ) {
        val remoteShort = remote.remoteCommitSha.take(7)
        val localShort = currentCommitSha.take(7)
        return !remoteShort.equals(localShort, ignoreCase = true)
    }

    val updatedEpoch = remote.updatedAtIso?.let {
        runCatching { Instant.parse(it).epochSecond }.getOrNull()
    }
    if (updatedEpoch != null) {
        return updatedEpoch > currentBuildEpochSec + 600L
    }

    return false
}

/** What to tell someone when GitHub turns an update check down. */
fun updateCheckError(httpCode: Int): String = when (httpCode) {
    403, 429 -> "GitHub is limiting update checks on this network. Try again in an hour."
    else -> "Couldn't check for updates (GitHub error $httpCode)"
}
