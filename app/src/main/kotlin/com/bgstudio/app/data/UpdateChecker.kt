package com.bgstudio.app.data

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val latestVersion: String,
        val title: String,
        val notes: String,
        val releaseUrl: String,
        val apkDownloadUrl: String?
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object UpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/luckyyjdev/KabeStudio/releases/latest"
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KabeStudio/$currentVersion")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateCheckResult.Error("服务器返回状态码 $code")
            }
            val bodyText = conn.inputStream.bufferedReader().use { it.readText() }

            val release = json.decodeFromString<GitHubReleaseDto>(bodyText)
            val latestTag = release.tagName.trim()
            if (latestTag.isEmpty()) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }

            if (isNewerVersion(latestTag, currentVersion)) {
                val apkAssets = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
                val apkUrl = selectBestApkAsset(apkAssets, Build.SUPPORTED_ABIS.toList())
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = latestTag,
                    title = release.name.ifBlank { "KabeStudio $latestTag" },
                    notes = release.body.trim().ifBlank { "前往 GitHub Releases 查看详细更新日志。" },
                    releaseUrl = release.htmlUrl.ifBlank { "https://github.com/luckyyjdev/KabeStudio/releases/latest" },
                    apkDownloadUrl = apkUrl
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "网络连接失败，请稍后重试")
        } finally {
            conn?.disconnect()
        }
    }

    private fun selectBestApkAsset(
        apkAssets: List<GitHubAssetDto>,
        supportedAbis: List<String>
    ): String? {
        if (apkAssets.isEmpty()) return null
        for (abi in supportedAbis) {
            apkAssets.firstOrNull { it.name.contains(abi, ignoreCase = true) }?.let {
                return it.downloadUrl
            }
        }
        return apkAssets.firstOrNull { it.name.contains("universal", ignoreCase = true) }?.downloadUrl
            ?: apkAssets.first().downloadUrl
    }

    private data class ParsedVersion(
        val numbers: List<Int>,
        val preRelease: String?
    )

    private fun parseVersion(raw: String): ParsedVersion {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("+")
        val dashIdx = cleaned.indexOf('-')
        val core = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
        val pre = if (dashIdx >= 0) cleaned.substring(dashIdx + 1).ifBlank { null } else null
        val nums = core.split(".").map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
        return ParsedVersion(nums, pre)
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        val lVer = parseVersion(latest)
        val cVer = parseVersion(current)
        val maxLen = maxOf(lVer.numbers.size, cVer.numbers.size)
        for (i in 0 until maxLen) {
            val l = lVer.numbers.getOrElse(i) { 0 }
            val c = cVer.numbers.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        // Same numeric core: stable release > pre-release; compare pre-release identifiers if both present
        val lPre = lVer.preRelease
        val cPre = cVer.preRelease
        if (lPre == null && cPre == null) return false
        if (lPre == null) return true
        if (cPre == null) return false
        val lTokens = lPre.split(".")
        val cTokens = cPre.split(".")
        val preLen = maxOf(lTokens.size, cTokens.size)
        for (i in 0 until preLen) {
            val lt = lTokens.getOrNull(i) ?: return false
            val ct = cTokens.getOrNull(i) ?: return true
            val lNum = lt.toIntOrNull()
            val cNum = ct.toIntOrNull()
            val cmp = if (lNum != null && cNum != null) lNum.compareTo(cNum) else lt.compareTo(ct, ignoreCase = true)
            if (cmp != 0) return cmp > 0
        }
        return false
    }
}
