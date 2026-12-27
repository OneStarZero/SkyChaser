package com.sky.chaser.update

import com.sky.chaser.core.AppLogger
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val hasUpdate: Boolean,
    val currentVersion: String,
    val latestTag: String,
    val releaseUrl: String,
    val releaseNotes: String
)

sealed class UpdateResult {
    data class Success(val info: UpdateInfo) : UpdateResult()
    data class Error(val message: String) : UpdateResult()
}

object UpdateChecker {

    private const val TAG = "UpdateChecker"
    private const val API_URL = "https://api.github.com/repos/OneStarZero/SkyChaser/releases/latest"

    fun check(currentVersion: String): UpdateResult {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "SkyChaser")
            }
            val code = conn.responseCode
            if (code != 200) {
                AppLogger.w(TAG, "HTTP $code")
                return UpdateResult.Error("HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim().removePrefix("v")
            val htmlUrl = json.optString("html_url")
            val notes = json.optString("body")
            if (tag.isEmpty()) return UpdateResult.Error("解析版本失败")

            val hasUpdate = compareVersion(tag, currentVersion) > 0
            return UpdateResult.Success(
                UpdateInfo(
                    hasUpdate = hasUpdate,
                    currentVersion = currentVersion,
                    latestTag = tag,
                    releaseUrl = htmlUrl,
                    releaseNotes = notes
                )
            )
        } catch (t: Throwable) {
            AppLogger.e(TAG, "检查更新失败: ${t.message}")
            return UpdateResult.Error(t.message ?: "网络错误")
        } finally {
            conn?.disconnect()
        }
    }

    private fun compareVersion(a: String, b: String): Int {
        val pa = a.split("-", ".").mapNotNull { it.toIntOrNull() }
        val pb = b.split("-", ".").mapNotNull { it.toIntOrNull() }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
