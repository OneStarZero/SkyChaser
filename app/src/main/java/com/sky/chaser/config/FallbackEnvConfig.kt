package com.sky.chaser.config

/**
 * 浏览器/外部环境兜底数据集中管理。
 * 所有硬编码的兜底版本、URL、UA、能力探测默认值统一在此维护。
 */
object FallbackEnvConfig {

    // 兜底版本号（仅在 version.properties 读取失败时使用）
    const val FALLBACK_VERSION_NAME = "0.1.0"
    const val FALLBACK_VERSION_CODE = 1

    // 更新检查兜底 URL（GitHub Releases API）
    const val FALLBACK_UPDATE_URL =
        "https://api.github.com/repos/OneStarZero/SkyChaser/releases/latest"

    // 浏览器兜底 UA
    const val FALLBACK_USER_AGENT = "SkyChaser/0.1.0 (Android)"

    // 能力探测默认值
    const val DEFAULT_SUPPORTS_MEDIAPROJECTION = true
    const val DEFAULT_SUPPORTS_OVERLAY = true
}