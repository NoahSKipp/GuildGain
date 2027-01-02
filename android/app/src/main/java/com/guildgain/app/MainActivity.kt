package com.guildgain.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.guildgain.app.core.notifications.PhoneNotifications
import com.guildgain.app.core.notifications.validPostId
import com.guildgain.app.core.prefs.AppSettingsStore
import com.guildgain.app.core.prefs.ThemeMode
import com.guildgain.app.core.theme.GuildGainTheme
import com.guildgain.app.ui.navigation.GuildGainNavHost
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appSettingsStore: AppSettingsStore

    private var pendingInviteCode by mutableStateOf<String?>(null)

    /** The post a tapped phone notification is about. */
    private var pendingPostId by mutableStateOf<String?>(null)

    /** The challenge a tapped phone notification is about. */
    private var pendingCompetitionId by mutableStateOf<String?>(null)

    /** The guild whose recap a tapped roast notification is about. */
    private var pendingRecapGuildId by mutableStateOf<String?>(null)
    private var pendingRecapDate by mutableStateOf<String?>(null)

    /** The guild whose late entries a tapped phone notification is about. */
    private var pendingApprovalsGuildId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingInviteCode = extractInviteCode(intent)
        // Not after a rotation or restore: the post was already opened then.
        if (savedInstanceState == null) {
            pendingPostId = extractPostId(intent)
            pendingCompetitionId = extractCompetitionId(intent)
            pendingRecapGuildId = extractRecapGuildId(intent)
            pendingRecapDate = intent?.getStringExtra(PhoneNotifications.EXTRA_RECAP_DATE)
            pendingApprovalsGuildId = extractApprovalsGuildId(intent)
        }

        setContent {
            val settings by appSettingsStore.settings.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val darkMode = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            LaunchedEffect(darkMode) {
                val style = if (darkMode) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            GuildGainTheme(
                darkTheme = darkMode,
                useSystemAccent = settings.useSystemAccent,
                look = settings.look,
            ) {
                GuildGainNavHost(
                    pendingInviteCode = pendingInviteCode,
                    onInviteConsumed = { pendingInviteCode = null },
                    pendingPostId = pendingPostId,
                    onPostConsumed = { pendingPostId = null },
                    pendingCompetitionId = pendingCompetitionId,
                    onCompetitionConsumed = { pendingCompetitionId = null },
                    pendingRecapGuildId = pendingRecapGuildId,
                    pendingRecapDate = pendingRecapDate,
                    onRecapConsumed = { pendingRecapGuildId = null },
                    pendingApprovalsGuildId = pendingApprovalsGuildId,
                    onApprovalsConsumed = { pendingApprovalsGuildId = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractInviteCode(intent)?.let { pendingInviteCode = it }
        extractPostId(intent)?.let { pendingPostId = it }
        extractCompetitionId(intent)?.let { pendingCompetitionId = it }
        extractApprovalsGuildId(intent)?.let { pendingApprovalsGuildId = it }
        extractRecapGuildId(intent)?.let {
            pendingRecapGuildId = it
            pendingRecapDate = intent.getStringExtra(PhoneNotifications.EXTRA_RECAP_DATE)
        }
    }

    private fun extractPostId(intent: Intent?): String? =
        validPostId(intent?.getStringExtra(PhoneNotifications.EXTRA_POST_ID))

    private fun extractCompetitionId(intent: Intent?): String? =
        validPostId(intent?.getStringExtra(PhoneNotifications.EXTRA_COMPETITION_ID))

    private fun extractRecapGuildId(intent: Intent?): String? =
        validPostId(intent?.getStringExtra(PhoneNotifications.EXTRA_GUILD_ID))

    private fun extractApprovalsGuildId(intent: Intent?): String? =
        validPostId(intent?.getStringExtra(PhoneNotifications.EXTRA_APPROVALS_GUILD_ID))

    private fun extractInviteCode(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        val segments = uri.pathSegments
        return if (segments.size >= 2 && segments[0] == "join") {
            segments[1]
        } else if (uri.host == "guild" && segments.size >= 2 && segments[0] == "join") {
            segments[1]
        } else if (uri.path?.startsWith("/join/") == true) {
            uri.lastPathSegment
        } else {
            null
        }
    }
}
