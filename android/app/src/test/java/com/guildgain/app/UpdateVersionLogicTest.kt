package com.guildgain.app

import com.guildgain.app.core.update.ReleaseUpdateInfo
import com.guildgain.app.core.update.compareSemVer
import com.guildgain.app.core.update.isUpdateNewer
import com.guildgain.app.core.update.parseMetadataFromNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionLogicTest {

    private fun releaseInfo(
        tagName: String = "v1.0.0",
        versionName: String = "1.0.0",
        remoteBuildCode: Int? = null,
        remoteCommitSha: String? = null,
        updatedAtIso: String? = null,
    ) = ReleaseUpdateInfo(
        tagName = tagName,
        versionName = versionName,
        remoteBuildCode = remoteBuildCode,
        remoteCommitSha = remoteCommitSha,
        downloadUrl = "https://github.com/NoahSKipp/GuildGain/releases/download/$tagName/GuildGain-$tagName.apk",
        assetName = "GuildGain-$tagName.apk",
        assetSizeBytes = 23_000_000L,
        expectedSha256 = null,
        updatedAtIso = updatedAtIso,
        releaseNotes = "",
        htmlUrl = "https://github.com/NoahSKipp/GuildGain/releases/tag/$tagName",
        releaseKey = "$tagName:${remoteBuildCode ?: remoteCommitSha ?: updatedAtIso ?: "0"}",
    )

    @Test
    fun `compareSemVer handles prefixes and multi-digit segments`() {
        assertTrue(compareSemVer("1.0.1", "1.0.0") > 0)
        assertTrue(compareSemVer("v1.10.0", "v1.2.0") > 0)
        assertTrue(compareSemVer("1.0.0", "1.1.0") < 0)
        assertEquals(0, compareSemVer("v1.0.0", "1.0.0"))
    }

    @Test
    fun `parseMetadataFromNotes extracts build code, commit sha, and sha256`() {
        val notes = """
            ## GuildGain v1.0.0 — Self-Hosted Companion APK

            ### Release Metadata
            - **Build:** `42`
            - **Commit:** `2949c71`
            - **File:** `GuildGain-v1.0.0.apk` (23492989 bytes)
            - **SHA-256:** `640fedd3a026d78a8259d7738c45b86a0d36dc5c30528f836b2226cbc268661d`
        """.trimIndent()

        val meta = parseMetadataFromNotes(notes)
        assertEquals(42, meta.buildCode)
        assertEquals("2949c71", meta.commitSha)
        assertEquals("640fedd3a026d78a8259d7738c45b86a0d36dc5c30528f836b2226cbc268661d", meta.sha256)
    }

    @Test
    fun `isUpdateNewer compares semver, build code, commit sha, and timestamp fallback`() {
        val baseEpoch = 1_766_150_000L

        // Higher SemVer wins immediately
        assertTrue(
            isUpdateNewer(
                remote = releaseInfo(tagName = "v1.0.1", versionName = "1.0.1", remoteBuildCode = 10),
                currentVersionName = "1.0.0",
                currentVersionCode = 50,
                currentCommitSha = "abc1234",
                currentBuildEpochSec = baseEpoch,
            ),
        )

        // Lower SemVer never triggers
        assertFalse(
            isUpdateNewer(
                remote = releaseInfo(tagName = "v0.9.9", versionName = "0.9.9", remoteBuildCode = 999),
                currentVersionName = "1.0.0",
                currentVersionCode = 10,
                currentCommitSha = "abc1234",
                currentBuildEpochSec = baseEpoch,
            ),
        )

        // Same tag compares monotonic build code
        assertTrue(
            isUpdateNewer(
                remote = releaseInfo(remoteBuildCode = 45),
                currentVersionName = "1.0.0",
                currentVersionCode = 44,
                currentCommitSha = "abc1234",
                currentBuildEpochSec = baseEpoch,
            ),
        )
        assertFalse(
            isUpdateNewer(
                remote = releaseInfo(remoteBuildCode = 44),
                currentVersionName = "1.0.0",
                currentVersionCode = 44,
                currentCommitSha = "abc1234",
                currentBuildEpochSec = baseEpoch,
            ),
        )

        // Same tag without build code falls back to commit SHA
        assertTrue(
            isUpdateNewer(
                remote = releaseInfo(remoteCommitSha = "def5678"),
                currentVersionName = "1.0.0",
                currentVersionCode = 44,
                currentCommitSha = "abc1234",
                currentBuildEpochSec = baseEpoch,
            ),
        )
        assertFalse(
            isUpdateNewer(
                remote = releaseInfo(remoteCommitSha = "abc1234"),
                currentVersionName = "1.0.0",
                currentVersionCode = 44,
                currentCommitSha = "abc1234",
                currentBuildEpochSec = baseEpoch,
            ),
        )

        // Timestamp fallback applies 10-minute grace buffer
        val withinBuffer = java.time.Instant.ofEpochSecond(baseEpoch + 300L).toString()
        val pastBuffer = java.time.Instant.ofEpochSecond(baseEpoch + 900L).toString()
        assertFalse(
            isUpdateNewer(
                remote = releaseInfo(updatedAtIso = withinBuffer),
                currentVersionName = "1.0.0",
                currentVersionCode = 44,
                currentCommitSha = "dev",
                currentBuildEpochSec = baseEpoch,
            ),
        )
        assertTrue(
            isUpdateNewer(
                remote = releaseInfo(updatedAtIso = pastBuffer),
                currentVersionName = "1.0.0",
                currentVersionCode = 44,
                currentCommitSha = "dev",
                currentBuildEpochSec = baseEpoch,
            ),
        )
    }

    @Test
    fun `a turned down update check says when to try again`() {
        val limited = "GitHub is limiting update checks on this network. Try again in an hour."
        assertEquals(limited, com.guildgain.app.core.update.updateCheckError(403))
        assertEquals(limited, com.guildgain.app.core.update.updateCheckError(429))
        assertEquals("Couldn't check for updates (GitHub error 500)", com.guildgain.app.core.update.updateCheckError(500))
    }
}
