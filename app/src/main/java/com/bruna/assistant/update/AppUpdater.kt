package com.bruna.assistant.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.bruna.assistant.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val versionTag: String,
    val title: String,
    val notes: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val percent: Int) : UpdateState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

class AppUpdater(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    suspend fun checkForUpdates(silentIfUpToDate: Boolean = false): UpdateState = withContext(Dispatchers.IO) {
        if (!silentIfUpToDate) {
            _state.value = UpdateState.Checking
        }

        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "BrunaAssistant/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404) {
                    val res = if (silentIfUpToDate) UpdateState.Idle else UpdateState.UpToDate
                    _state.value = res
                    return@withContext res
                }
                if (!response.isSuccessful) {
                    val res = if (silentIfUpToDate) UpdateState.Idle else UpdateState.Error("Não consegui verificar atualizações (HTTP ${response.code}).")
                    _state.value = res
                    return@withContext res
                }

                val release = parseReleaseJson(body)
                if (release != null && isNewerVersion(release.versionTag, BuildConfig.VERSION_NAME)) {
                    val res = UpdateState.Available(release)
                    _state.value = res
                    return@withContext res
                } else {
                    val res = if (silentIfUpToDate) UpdateState.Idle else UpdateState.UpToDate
                    _state.value = res
                    return@withContext res
                }
            }
        } catch (e: Exception) {
            val res = if (silentIfUpToDate) {
                UpdateState.Idle
            } else {
                UpdateState.Error("Erro ao checar atualização: ${e.message ?: "sem conexão"}")
            }
            _state.value = res
            return@withContext res
        }
    }

    suspend fun downloadAndInstall(release: ReleaseInfo) = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Downloading(release, 0)
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "bruna-${release.versionTag.replace(Regex("[^a-zA-Z0-9._-]"), "")}.apk")

            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "BrunaAssistant/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    _state.value = UpdateState.Error("Falha ao baixar atualização (HTTP ${response.code}).")
                    return@withContext
                }
                val body = response.body ?: run {
                    _state.value = UpdateState.Error("Arquivo de atualização vazio.")
                    return@withContext
                }
                val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                var downloaded = 0L
                var lastReportedPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReportedPct) {
                                    lastReportedPct = pct
                                    _state.value = UpdateState.Downloading(release, pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            _state.value = UpdateState.ReadyToInstall(release, apkFile)
            withContext(Dispatchers.Main) {
                launchInstaller(apkFile)
            }
        } catch (e: Exception) {
            _state.value = UpdateState.Error("Erro no download: ${e.message ?: "tente novamente"}")
        }
    }

    fun launchInstaller(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    fun dismissBanner() {
        _state.value = UpdateState.Idle
    }

    companion object {
        const val REPO_SLUG = "eddysillvaa007-beep/bruna-assistant"
        const val LATEST_RELEASE_URL = "https://raw.githubusercontent.com/$REPO_SLUG/releases/latest.json"

        internal fun parseReleaseJson(rawJson: String): ReleaseInfo? {
            val root = JSONObject(rawJson)

            // Primary lightweight manifest format (releases/latest.json)
            if (root.has("version") && root.has("apkUrl")) {
                val ver = root.optString("version", "").trim()
                val url = root.optString("apkUrl", "").trim()
                if (ver.isBlank() || url.isBlank()) return null
                val tag = if (ver.startsWith("v", ignoreCase = true)) ver else "v$ver"
                return ReleaseInfo(
                    versionTag = tag,
                    title = root.optString("title", "Bruna $tag").ifBlank { "Bruna $tag" },
                    notes = root.optString("notes", "").trim(),
                    apkDownloadUrl = url,
                    apkSizeBytes = root.optLong("sizeBytes", 0L)
                )
            }

            // Secondary GitHub Releases API JSON format
            val tag = root.optString("tag_name", "").trim()
            if (tag.isBlank()) return null

            val assets = root.optJSONArray("assets") ?: return null
            var apkUrl = ""
            var apkSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl.isBlank()) return null

            return ReleaseInfo(
                versionTag = tag,
                title = root.optString("name", tag).ifBlank { tag },
                notes = root.optString("body", "").trim(),
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize
            )
        }

        internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val remoteParts = parseVersionNumbers(remoteTag)
            val currentParts = parseVersionNumbers(currentVersion)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun parseVersionNumbers(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            return cleaned.split(".")
                .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        }
    }
}
