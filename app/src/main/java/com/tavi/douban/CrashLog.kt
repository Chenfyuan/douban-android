package com.tavi.douban

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 崩溃日志：未捕获异常写到 App 私有目录，只存手机、不上传，保留最近 [KEEP] 条 */
object CrashLog {
    const val KEEP = 20
    private fun dir(ctx: Context) = File(ctx.filesDir, "crash")

    /** 在 Application.attachBaseContext 里调用，尽早安装，启动阶段的崩溃也能记下 */
    fun install(ctx: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        if (prev is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(ctx.applicationContext ?: ctx, prev))
    }

    private class Handler(val ctx: Context, val prev: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching { write(ctx, t, e) }
            prev?.uncaughtException(t, e)
        }
    }

    fun write(ctx: Context, t: Thread, e: Throwable) {
        val d = dir(ctx).apply { mkdirs() }
        val now = Date()
        val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
        val ver = runCatching {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "${pi.versionName} (${if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()})"
        }.getOrDefault("?")
        val text = buildString {
            appendLine("时间：" + SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(now))
            appendLine("清瓣：$ver")
            appendLine("设备：${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("线程：${t.name}")
            appendLine()
            append(sw.toString())
        }
        File(d, "crash_${now.time}.txt").writeText(text)
        list(ctx).drop(KEEP).forEach { it.file.delete() }
    }

    data class Entry(val file: File, val at: Long, val text: String) {
        val headline get() = text.lineSequence().dropWhile { it.isNotBlank() }.drop(1).firstOrNull()?.take(200) ?: ""
    }

    /** 新的在前 */
    fun list(ctx: Context): List<Entry> = (dir(ctx).listFiles { f -> f.name.startsWith("crash_") } ?: emptyArray())
        .mapNotNull { f -> val at = f.name.removePrefix("crash_").removeSuffix(".txt").toLongOrNull() ?: return@mapNotNull null
            Entry(f, at, runCatching { f.readText() }.getOrDefault("")) }
        .sortedByDescending { it.at }

    fun clear(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }
}
