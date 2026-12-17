package com.java.myapplication.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject

internal sealed interface ReleaseCheckResult {
    data class Newer(val version: String) : ReleaseCheckResult
    data object NoUpdate : ReleaseCheckResult
    data object Unavailable : ReleaseCheckResult
    data object TimedOut : ReleaseCheckResult
}

private const val SOCKET_TIMEOUT_MS = 5_000
private const val TOTAL_TIMEOUT_MS = 10_000L
private const val MAX_RESPONSE_BYTES = 512 * 1024

internal suspend fun checkLatestRelease(currentVersion: String): ReleaseCheckResult =
    checkLatestRelease(currentVersion, TOTAL_TIMEOUT_MS, ::fetchLatestTag)

// 版本名只用于本机比较；网络请求不用它，也不读取设备或应用数据。
internal suspend fun checkLatestRelease(
    currentVersion: String,
    timeoutMillis: Long,
    fetchTag: suspend () -> String?,
): ReleaseCheckResult {
    val installed = StableVersion.parse(currentVersion) ?: return ReleaseCheckResult.Unavailable
    return try {
        withTimeoutOrNull(timeoutMillis) {
            val latest = fetchTag()?.let(StableVersion::parse)
                ?: return@withTimeoutOrNull ReleaseCheckResult.Unavailable
            if (latest > installed) ReleaseCheckResult.Newer(latest.toString())
            else ReleaseCheckResult.NoUpdate
        } ?: ReleaseCheckResult.TimedOut
    } catch (_: SocketTimeoutException) {
        ReleaseCheckResult.TimedOut
    } catch (_: IOException) {
        ReleaseCheckResult.Unavailable
    } catch (_: SecurityException) {
        ReleaseCheckResult.Unavailable
    }
}

private suspend fun fetchLatestTag(): String? = suspendCancellableCoroutine { continuation ->
    // DNS 等阻塞调用不一定响应协程取消；把等待与网络线程分开，保证总超时可以返回界面。
    Dispatchers.IO.dispatch(continuation.context, Runnable {
        if (!continuation.isActive) return@Runnable
        val result = runCatching {
            val connection = URL(AppInfo.LATEST_RELEASE_API_URL).openConnection() as HttpsURLConnection
            try {
                continuation.invokeOnCancellation {
                    Dispatchers.IO.dispatch(continuation.context, Runnable { connection.disconnect() })
                }
                if (!continuation.isActive) return@Runnable
                connection.connectTimeout = SOCKET_TIMEOUT_MS
                connection.readTimeout = SOCKET_TIMEOUT_MS
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "EyeCare")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null

                val body = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                connection.inputStream.use { input ->
                    while (continuation.isActive) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        if (count > MAX_RESPONSE_BYTES - body.size()) return@runCatching null
                        body.write(buffer, 0, count)
                    }
                }
                if (!continuation.isActive) return@Runnable
                parseLatestTag(body.toString(Charsets.UTF_8.name()))
            } finally {
                connection.disconnect()
            }
        }
        continuation.resumeWith(result)
    })
}

private fun parseLatestTag(body: String): String? = try {
    val release = JSONObject(body)
    // 不接受草稿或预发行版，也不读取响应内的下载地址或跳转地址。
    if (release.opt("draft") == false && release.opt("prerelease") == false) {
        release.opt("tag_name") as? String
    } else {
        null
    }
} catch (_: JSONException) {
    null
}

private data class StableVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<StableVersion> {
    override fun compareTo(other: StableVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val pattern = Regex("[vV]?(0|[1-9][0-9]{0,9})\\.(0|[1-9][0-9]{0,9})\\.(0|[1-9][0-9]{0,9})")

        fun parse(value: String): StableVersion? {
            val (major, minor, patch) = pattern.matchEntire(value)?.destructured ?: return null
            return StableVersion(
                major.toIntOrNull() ?: return null,
                minor.toIntOrNull() ?: return null,
                patch.toIntOrNull() ?: return null,
            )
        }
    }
}
