package com.tuneq.app

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Checks GitHub Releases for a newer Tuneq build.
 * Same applicationId + higher versionCode ⇒ install over the old APK.
 */
object UpdateChecker {

    /** owner/repo on GitHub */
    const val REPO = "himadrickit/Tuneq"
    const val RELEASES_URL = "https://github.com/$REPO/releases"
    const val LATEST_URL = "https://github.com/$REPO/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class Release(
        val tag_name: String = "",
        val html_url: String = "",
        val name: String = "",
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    data class Asset(
        val name: String = "",
        val browser_download_url: String = "",
    )

    data class Result(
        /** Normalized version from tag (v0.1.2 → 0.1.2) */
        val version: String,
        val pageUrl: String,
        /** Direct .apk download if the release attached one */
        val apkUrl: String?,
    )

    /** Fetch latest published release (null if offline / none / rate-limited). */
    fun fetchLatest(): Result? = runCatching {
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest")
            .openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 5_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "Tuneq-Updater")
        val code = conn.responseCode
        if (code !in 200..299) return null
        val body = conn.inputStream.bufferedReader().readText()
        val release = json.decodeFromString<Release>(body)
        // Tags: "Delta 3", "v3", or "3" — keep raw for display, compare via digits
        val version = release.tag_name.trim().removePrefix("refs/tags/")
        if (version.isEmpty()) return null
        val apk = release.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true)
        }?.browser_download_url
        Result(
            version = version,
            pageUrl = release.html_url.ifEmpty { LATEST_URL },
            apkUrl = apk,
        )
    }.getOrNull()

    /**
     * Delta versioning: extract the first integer from strings like
     * "Delta 3", "v3", "3". True when [latest] > [current].
     */
    fun isNewer(current: String, latest: String): Boolean {
        val a = deltaNumber(current) ?: return false
        val b = deltaNumber(latest) ?: return false
        return b > a
    }

    private fun deltaNumber(v: String): Int? =
        Regex("""\d+""").find(v)?.value?.toIntOrNull()

    /** Convenience: fetch + compare in one call for a background check. */
    fun checkForUpdate(currentVersionName: String): Result? {
        val latest = fetchLatest() ?: return null
        return if (isNewer(currentVersionName, latest.version)) latest else null
    }
}
