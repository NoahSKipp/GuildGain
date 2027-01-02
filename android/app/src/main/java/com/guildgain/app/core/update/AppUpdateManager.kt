package com.guildgain.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.guildgain.app.BuildConfig
import com.guildgain.app.core.auth.TokenStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    val digest: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val checkedAtIso: String) : AppUpdateState
    data class Available(val info: ReleaseUpdateInfo) : AppUpdateState
    data class Downloading(
        val info: ReleaseUpdateInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : AppUpdateState
    data class ReadyToInstall(
        val info: ReleaseUpdateInfo,
        val apkFilePath: String,
        val needsInstallPermission: Boolean,
    ) : AppUpdateState
    data class Error(
        val message: String,
        val info: ReleaseUpdateInfo? = null,
    ) : AppUpdateState
}

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val tokenStorage: TokenStorage,
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private val _promptVisible = MutableStateFlow(false)
    val promptVisible: StateFlow<Boolean> = _promptVisible.asStateFlow()

    private var hasAutoChecked = false

    suspend fun checkForUpdates(manual: Boolean = false) {
        if (!manual && hasAutoChecked) return
        if (_state.value is AppUpdateState.Downloading || _state.value is AppUpdateState.Checking) return
        if (!manual) hasAutoChecked = true

        _state.value = AppUpdateState.Checking
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val release = fetchLatestRelease()
                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: error("No APK asset attached to ${release.tagName}")

                val meta = parseMetadataFromNotes(release.body)
                val expectedSha = apkAsset.digest
                    ?.removePrefix("sha256:")
                    ?.takeIf { it.length == 64 }
                    ?.lowercase()
                    ?: meta.sha256

                val versionName = release.tagName.removePrefix("v").removePrefix("V").ifBlank { release.tagName }
                val updatedAt = apkAsset.updatedAt ?: release.publishedAt
                val releaseKey = "${release.tagName}:${meta.buildCode ?: meta.commitSha ?: updatedAt ?: apkAsset.size}"

                ReleaseUpdateInfo(
                    tagName = release.tagName.ifBlank { "latest" },
                    versionName = versionName,
                    remoteBuildCode = meta.buildCode,
                    remoteCommitSha = meta.commitSha,
                    downloadUrl = apkAsset.browserDownloadUrl,
                    assetName = apkAsset.name,
                    assetSizeBytes = apkAsset.size,
                    expectedSha256 = expectedSha,
                    updatedAtIso = updatedAt,
                    releaseNotes = release.body,
                    htmlUrl = release.htmlUrl,
                    releaseKey = releaseKey,
                )
            }
        }

        result.onSuccess { info ->
            val newer = isUpdateNewer(
                remote = info,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentCommitSha = BuildConfig.GIT_SHA,
                currentBuildEpochSec = BuildConfig.BUILD_TIME_EPOCH,
            )
            if (newer) {
                _state.value = AppUpdateState.Available(info)
                val dismissed = tokenStorage.getDismissedUpdateKey()
                if (manual || dismissed != info.releaseKey) {
                    _promptVisible.value = true
                }
            } else {
                _state.value = AppUpdateState.UpToDate(Instant.now().toString())
                if (manual) {
                    _promptVisible.value = false
                }
            }
        }.onFailure { err ->
            if (manual) {
                _state.value = AppUpdateState.Error(err.message ?: "Unable to check for updates")
            } else {
                _state.value = AppUpdateState.Idle
            }
        }
    }

    /**
     * Every release carries a copy of its own details as a plain download. GitHub's API allows
     * only 60 calls an hour per internet connection, so it is just the fallback.
     */
    private fun fetchLatestRelease(): GitHubReleaseDto {
        val repo = BuildConfig.GITHUB_REPO
        runCatching { fetchRelease("https://github.com/$repo/releases/latest/download/latest.json") }
            .onSuccess { return it }
        return fetchRelease("https://api.github.com/repos/$repo/releases/latest")
    }

    private fun fetchRelease(url: String): GitHubReleaseDto {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "GuildGain-Android/${BuildConfig.VERSION_NAME}")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error(updateCheckError(response.code))
            json.decodeFromString<GitHubReleaseDto>(response.body?.string() ?: error("Empty release response"))
        }
    }

    fun dismissPrompt() {
        val current = _state.value
        val key = when (current) {
            is AppUpdateState.Available -> current.info.releaseKey
            is AppUpdateState.ReadyToInstall -> current.info.releaseKey
            is AppUpdateState.Error -> current.info?.releaseKey
            else -> null
        }
        if (key != null) {
            tokenStorage.setDismissedUpdateKey(key)
        }
        _promptVisible.value = false
    }

    suspend fun downloadUpdate(info: ReleaseUpdateInfo) {
        if (_state.value is AppUpdateState.Downloading) return
        _promptVisible.value = true
        _state.value = AppUpdateState.Downloading(info, 0L, info.assetSizeBytes)

        val downloadResult = withContext(Dispatchers.IO) {
            runCatching {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val partFile = File(updatesDir, "GuildGain-update.apk.part")
                val targetFile = File(updatesDir, "GuildGain-update.apk")
                if (partFile.exists()) partFile.delete()

                val request = Request.Builder()
                    .url(info.downloadUrl)
                    .header("User-Agent", "GuildGain-Android/${BuildConfig.VERSION_NAME}")
                    .build()

                val digest = MessageDigest.getInstance("SHA-256")
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Download failed (HTTP ${response.code})")
                    }
                    val body = response.body ?: error("Empty download response")
                    val total = if (body.contentLength() > 0L) body.contentLength() else info.assetSizeBytes
                    var downloaded = 0L
                    var lastEmitMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 100L || downloaded == total) {
                                    lastEmitMs = now
                                    _state.value = AppUpdateState.Downloading(info, downloaded, total)
                                }
                            }
                            output.flush()
                        }
                    }
                }

                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (info.expectedSha256 != null && !actualSha256.equals(info.expectedSha256, ignoreCase = true)) {
                    partFile.delete()
                    error("Downloaded APK failed SHA-256 verification.")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                targetFile
            }
        }

        downloadResult.onSuccess { apkFile ->
            val canInstall = context.packageManager.canRequestPackageInstalls()
            _state.value = AppUpdateState.ReadyToInstall(
                info = info,
                apkFilePath = apkFile.absolutePath,
                needsInstallPermission = !canInstall,
            )
            if (canInstall) {
                launchInstaller(apkFile)
            }
        }.onFailure { err ->
            _state.value = AppUpdateState.Error(
                message = err.message ?: "Failed to download update",
                info = info,
            )
        }
    }

    fun installReadyApk() {
        val current = _state.value as? AppUpdateState.ReadyToInstall ?: return
        val canInstall = context.packageManager.canRequestPackageInstalls()
        if (!canInstall) {
            _state.value = current.copy(needsInstallPermission = true)
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(settingsIntent) }
            return
        }

        val file = File(current.apkFilePath)
        if (!file.exists()) {
            _state.value = AppUpdateState.Error(
                message = "Downloaded APK is no longer available. Please retry.",
                info = current.info,
            )
            return
        }

        _state.value = current.copy(needsInstallPermission = false)
        launchInstaller(file)
    }

    private fun launchInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(installIntent) }.onFailure { err ->
            val currentInfo = (_state.value as? AppUpdateState.ReadyToInstall)?.info
            _state.value = AppUpdateState.Error(
                message = err.message ?: "Unable to launch package installer",
                info = currentInfo,
            )
        }
    }
}
