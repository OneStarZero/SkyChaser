package com.sky.chaser.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {

    private const val LOG_DIR_NAME = "SkyFurryChaser"
    private const val LOG_FILE_NAME = "app.log"
    private const val MAX_SIZE_BYTES = 2 * 1024 * 1024L

    private val lock = Any()

    // SimpleDateFormat 不是线程安全的，多个线程同时写日志会导致崩溃
    private val dateFmt = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    @Volatile
    private var logFile: File? = null

    fun init(context: Context) {
        synchronized(lock) {
            if (logFile != null) return
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            val dir = File(base, LOG_DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val f = File(dir, LOG_FILE_NAME)
            logFile = f
            rotateIfNeeded(f)
            append("==== SkyChaser 日志启动 ====\n")
        }
    }

    private fun rotateIfNeeded(file: File) {
        runCatching {
            if (file.exists() && file.length() > MAX_SIZE_BYTES) {
                val backup = File(file.parentFile, "${LOG_FILE_NAME}.old")
                if (backup.exists()) backup.delete()
                file.renameTo(backup)
            }
        }
    }

    fun d(tag: String, msg: String) = write("D", tag, msg, null)
    fun i(tag: String, msg: String) = write("I", tag, msg, null)
    fun w(tag: String, msg: String) = write("W", tag, msg, null)
    fun e(tag: String, msg: String, t: Throwable? = null) = write("E", tag, msg, t)

    private fun write(level: String, tag: String, msg: String, t: Throwable?) {
        val time = dateFmt.get()?.format(Date()) ?: ""
        val sb = StringBuilder(64 + msg.length)
        sb.append(time).append(" [").append(level).append("] ")
            .append(tag).append(": ").append(msg).append('\n')
        if (t != null) {
            runCatching { sb.append(t.stackTraceToString()).append('\n') }
        }
        append(sb.toString())
    }

    private fun append(line: String) {
        synchronized(lock) {
            val f = logFile ?: return
            runCatching {
                if (!f.parentFile.exists()) f.parentFile.mkdirs()
                f.appendText(line)
            }
        }
    }

    fun logFilePath(context: Context): String {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(File(base, LOG_DIR_NAME), LOG_FILE_NAME).absolutePath
    }
}
