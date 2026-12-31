package com.tunecloud.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tunecloud.app.BuildConfig
import com.tunecloud.app.data.local.AppPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
    @SerialName("content_type") val contentType: String = "",
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState
    data class Available(val release: AppReleaseInfo) : AppUpdateState
    data class Downloading(
        val release: AppReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFile: File,
    ) : AppUpdateState

    data class Error(
        val message: String,
        val release: AppReleaseInfo? = null,
    ) : AppUpdateState
}

/**
 * Pure SemVer comparator for GitHub release tags (e.g. `v1.2.0` vs `1.0.0-debug`).
 */
object ReleaseVersionComparator {
    fun isNewer(remoteTag: String, currentVersionName: String): Boolean {
        val remote = parseSegments(remoteTag)
        val current = parseSegments(currentVersionName)
        if (remote.isEmpty() || current.isEmpty()) return false
        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseSegments(raw: String): List<Int> {
        val clean = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return clean.split('.').mapNotNull { it.toIntOrNull() }
    }
}

/**
 * GitHub Releases OTA updater (similar to Spicy Lyrics Mobile):
 * - Checks `GET https://api.github.com/repos/skippingclass/TuneCloud-Android/releases/latest`.
 * - Compares SemVer against `BuildConfig.VERSION_NAME`, respecting user's skipped tag on silent checks.
 * - Downloads the release `.apk` into `cacheDir/updates/` with live byte progress and triggers
 *   Android's native package installer via `FileProvider`.
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("raw") private val httpClient: OkHttpClient,
    private val json: Json,
    private val preferences: AppPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private val _sheetVisible = MutableStateFlow(false)
    val sheetVisible: StateFlow<Boolean> = _sheetVisible.asStateFlow()

    private var downloadJob: Job? = null
    private var didAutoCheckThisSession = false

    val currentVersionDisplay: String
        get() = "v${BuildConfig.VERSION_NAME}"

    fun checkForUpdatesIfNeeded() {
        if (didAutoCheckThisSession) return
        didAutoCheckThisSession = true
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean) {
        if (_state.value is AppUpdateState.Downloading) {
            if (manual) _sheetVisible.value = true
            return
        }
        scope.launch {
            if (manual) _state.value = AppUpdateState.Checking
            val result = runCatching { fetchLatestRelease() }
            result.fold(
                onSuccess = { release ->
                    if (release == null || !ReleaseVersionComparator.isNewer(release.tagName, BuildConfig.VERSION_NAME)) {
                        _state.value = if (manual) AppUpdateState.UpToDate else AppUpdateState.Idle
                        return@fold
                    }
                    val skippedTag = preferences.getSkippedUpdateTag()
                    if (!manual && skippedTag == release.tagName) {
                        _state.value = AppUpdateState.Idle
                        return@fold
                    }
                    val cachedApk = cachedApkFile(release)
                    if (cachedApk != null && cachedApk.exists() && cachedApk.length() > 100_000L &&
                        (release.apkSizeBytes <= 0L || cachedApk.length() == release.apkSizeBytes)
                    ) {
                        _state.value = AppUpdateState.ReadyToInstall(release, cachedApk)
                    } else {
                        _state.value = AppUpdateState.Available(release)
                    }
                    _sheetVisible.value = true
                },
                onFailure = { e ->
                    _state.value = if (manual) {
                        AppUpdateState.Error(e.message ?: "Failed to check updates")
                    } else {
                        AppUpdateState.Idle
                    }
                },
            )
        }
    }

    fun openUpdateSheet() {
        _sheetVisible.value = true
    }

    fun dismissSheet() {
        _sheetVisible.value = false
    }

    fun skipRelease(tagName: String) {
        scope.launch {
            preferences.setSkippedUpdateTag(tagName)
        }
        _sheetVisible.value = false
    }

    fun downloadRelease(release: AppReleaseInfo) {
        val url = release.apkDownloadUrl ?: return
        downloadJob?.cancel()
        downloadJob = scope.launch {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = (release.apkFileName ?: "TuneCloud-${release.tagName}.apk")
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(updatesDir, safeName)
            val temp = File(updatesDir, "$safeName.part")

            _state.value = AppUpdateState.Downloading(release, 0L, release.apkSizeBytes)

            try {
                // Clean old APKs so cache stays tidy
                updatesDir.listFiles()?.forEach { f ->
                    if (f != target && f != temp) runCatching { f.delete() }
                }

                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val body = resp.body
                    val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                    val buffer = ByteArray(32 * 1024)
                    var downloaded = 0L
                    var lastEmitAt = 0L

                    body.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitAt >= 90L || downloaded == total) {
                                    lastEmitAt = now
                                    _state.value = AppUpdateState.Downloading(release, downloaded, total)
                                }
                            }
                        }
                    }
                }

                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                _state.value = AppUpdateState.ReadyToInstall(release, target)
            } catch (e: CancellationException) {
                runCatching { temp.delete() }
                _state.value = AppUpdateState.Available(release)
                throw e
            } catch (e: Throwable) {
                runCatching { temp.delete() }
                _state.value = AppUpdateState.Error(
                    message = e.message ?: "Download failed",
                    release = release,
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    /**
     * Launches Android's package installer for the downloaded APK, or prompts for
     * "Install unknown apps" permission on Android 8+ if not yet granted.
     * Returns `true` if installer was opened, `false` if permission settings were opened instead.
     */
    fun launchApkInstaller(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    fun openReleasePageInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun cachedApkFile(release: AppReleaseInfo): File? {
        val name = release.apkFileName ?: return null
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(File(context.cacheDir, "updates"), safeName)
    }

    private suspend fun fetchLatestRelease(): AppReleaseInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return@withContext null // No releases published yet
            if (!resp.isSuccessful) throw IllegalStateException("GitHub HTTP ${resp.code}")
            val body = resp.body.string()
            if (body.isBlank()) return@withContext null
            val dto = json.decodeFromString(GitHubReleaseDto.serializer(), body)
            if (dto.draft || dto.tagName.isBlank()) return@withContext null

            val apkAsset = dto.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) &&
                    !it.name.contains("debug", ignoreCase = true)
            } ?: dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }

            AppReleaseInfo(
                tagName = dto.tagName,
                title = dto.name.ifBlank { dto.tagName },
                changelog = dto.body.trim(),
                htmlUrl = dto.htmlUrl.ifBlank { RELEASES_PAGE_URL },
                apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
                apkFileName = apkAsset?.name?.takeIf { it.isNotBlank() },
                apkSizeBytes = apkAsset?.size ?: 0L,
            )
        }
    }

    companion object {
        private const val REPO = "skippingclass/TuneCloud-Android"
        private const val LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO/releases/latest"
        private const val RELEASES_PAGE_URL = "https://github.com/$REPO/releases"
        private const val USER_AGENT = "TuneCloud-Android/${BuildConfig.VERSION_NAME}"
    }
}
