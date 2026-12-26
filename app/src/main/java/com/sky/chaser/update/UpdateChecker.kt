package com.sky.chaser.update

import com.sky.chaser.config.FallbackEnvConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val latestTag: String,
    val currentVersion: String,
    val releaseUrl: String,
    val releaseNotes: String,
    val hasUpdate: Boolean
)

sealed class UpdateResult {
    data class Success(val info: UpdateInfo) : UpdateResult()
    data class Error(val message: String) : UpdateResult()
}

object UpdateChecker {

    suspend fun check(currentVersion: String): UpdateResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(FallbackEnvConfig.FALLBACK_UPDATE_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", FallbackEnvConfig.FALLBACK_USER_AGENT)
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext UpdateResult.Error("网络请求失败 ($code)")
            }

            val body = BufferedReader(conn.inputStream.reader()).use { it.readText() }
            val array = JSONArray(body)

            var latest: JSONObject? = null
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                if (item.optBoolean("draft", false)) continue
                if (item.optBoolean("prerelease", false)) continue
                latest = item
                break
            }
            if (latest == null) {
                return@withContext UpdateResult.Error("暂未找到正式版本发行")
            }

            val tag = latest.optString("tag_name", "")
            val htmlUrl = latest.optString("html_url", "")
            val notes = latest.optString("body", "")

            val hasUpdate = compareVersion(currentVersion, tag) > 0
            UpdateResult.Success(
                UpdateInfo(
                    latestTag = tag,
                    currentVersion = currentVersion,
                    releaseUrl = htmlUrl,
                    releaseNotes = notes,
                    hasUpdate = hasUpdate
                )
            )
        } catch (t: Throwable) {
            UpdateResult.Error("检测更新失败，请检查网络连接")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /**
     * 比较版本：返回 >0 表示 latest 比 current 新
     */
    private fun compareVersion(current: String, latest: String): Int {
        val a = parseVersion(current)
        val b = parseVersion(latest)
        val max = maxOf(a.size, b.size)
        for (i in 0 until max) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (y > x) return 1
            if (y < x) return -1
        }
        return 0
    }

    private fun parseVersion(v: String): List<Int> {
        if (v.isBlank()) return listOf(0, 0, 0)
        val clean = v.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return clean.split(".").map { it.toIntOrNull() ?: 0 }
    }
}