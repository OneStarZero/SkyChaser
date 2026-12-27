package com.sky.chaser.core

import android.graphics.Color

object Theme {

    // 背景层次
    val BG_DEEP = Color.parseColor("#050A14")
    val BG_SURFACE = Color.parseColor("#0B1324")
    val BG_ELEVATED = Color.parseColor("#131F36")

    // 主色与辅助色
    val ACCENT_ICE = Color.parseColor("#5CC8FF")
    val ACCENT_LIGHT = Color.parseColor("#9BE5FF")
    val ACCENT_BLUE = Color.parseColor("#3B82F6")
    val ACCENT_VIOLET = Color.parseColor("#A78BFA")
    val SECONDARY_DEEP = Color.parseColor("#1B2B4A")

    // 状态色
    val SUCCESS = Color.parseColor("#34D399")
    val WARNING = Color.parseColor("#FBBF24")
    val ERROR = Color.parseColor("#FB7185")

    // 文本
    val TEXT_PRIMARY = Color.parseColor("#EEF4FF")
    val TEXT_SECONDARY = Color.parseColor("#A3B4D0")
    val TEXT_MUTED = Color.parseColor("#6F82A0")

    // 圆角
    const val R2 = 2f
    const val R3 = 3f
    const val R4 = 4f
    const val R6 = 6f
    const val R8 = 8f
    const val R10 = 10f
    const val R12 = 12f
    const val R14 = 14f
    const val R16 = 16f
    const val R18 = 18f
    const val R20 = 20f
    const val R24 = 24f
    const val R999 = 999f

    // 动画时长
    const val DUR_FAST = 160L
    const val DUR_NORMAL = 220L
    const val DUR_MAX = 280L
}
