package com.sky.chaser.update

import com.sky.chaser.config.FallbackEnvConfig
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
    val hasUpdate: Boolean,
    val assets: List<ReleaseAsset>
)

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long
)

sealed class UpdateResult {
    data class Success(val info: UpdateInfo) : UpdateResult()
    data class Error(val message: String) : UpdateResult()
}

object UpdateChecker {

    private const val MIRROR_API =
        "https://api.github.com/repos/OneStarZero/SkyChaser/releases/latest"

    fun check(currentVersion: String, useMirror: Boolean = false): UpdateResult {
        var conn: HttpURLConnection? = null
        return try {
            val apiUrl = if (useMirror) MIRROR_API else FallbackEnvConfig.FALLBACK_UPDATE_URL
            val url = URL(apiUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", FallbackEnvConfig.FALLBACK_USER_AGENT)
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return UpdateResult.Error("网络请求失败 ($code)")
            }

            val body = BufferedReader(conn.inputStream.reader()).use { it.readText() }
            val obj = JSONObject(body)

            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
                return UpdateResult.Error("当前没有正式版本")
            }

            val tag = obj.optString("tag_name", "")
            val htmlUrl = obj.optString("html_url", "")
            val notes = obj.optString("body", "")

            val assets = mutableListOf<ReleaseAsset>()
            val arr = obj.optJSONArray("assets")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val a = arr.getJSONObject(i)
                    assets.add(
                        ReleaseAsset(
                            name = a.optString("name", ""),
                            downloadUrl = a.optString("browser_download_url", ""),
                            size = a.optLong("size", 0L)
                        )
                    )
                }
            }

            val hasUpdate = compareVersion(currentVersion, tag) > 0
            UpdateResult.Success(
                UpdateInfo(
                    latestTag = tag,
                    currentVersion = currentVersion,
                    releaseUrl = htmlUrl,
                    releaseNotes = notes,
                    hasUpdate = hasUpdate,
                    assets = assets
                )
            )
        } catch (t: Throwable) {
            UpdateResult.Error("检测更新失败，请检查网络连接")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun checkList(currentVersion: String, useMirror: Boolean = false): UpdateResult {
        var conn: HttpURLConnection? = null
        return try {
            val listUrl = if (useMirror) {
                "https://api.github.com/repos/OneStarZero/SkyChaser/releases"
            } else {
                "https://api.github.com/repos/OneStarZero/SkyChaser/releases"
            }
            val url = URL(listUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", FallbackEnvConfig.FALLBACK_USER_AGENT)
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return UpdateResult.Error("网络请求失败 ($code)")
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
            if (latest == null) return UpdateResult.Error("暂未找到正式版本发行")

            val tag = latest.optString("tag_name", "")
            val htmlUrl = latest.optString("html_url", "")
            val notes = latest.optString("body", "")
            val assets = mutableListOf<ReleaseAsset>()
            val arr = latest.optJSONArray("assets")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val a = arr.getJSONObject(i)
                    assets.add(
                        ReleaseAsset(
                            name = a.optString("name", ""),
                            downloadUrl = a.optString("browser_download_url", ""),
                            size = a.optLong("size", 0L)
                        )
                    )
                }
            }

            val hasUpdate = compareVersion(currentVersion, tag) > 0
            UpdateResult.Success(
                UpdateInfo(
                    latestTag = tag,
                    currentVersion = currentVersion,
                    releaseUrl = htmlUrl,
                    releaseNotes = notes,
                    hasUpdate = hasUpdate,
                    assets = assets
                )
            )
        } catch (t: Throwable) {
            UpdateResult.Error("检测更新失败，请检查网络连接")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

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