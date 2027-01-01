package com.tavi.douban

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tavi.douban.data.ReleaseDates
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * 上映提醒：每天检查一次「想看」里还没上映的电影/剧集，上映日在 3 天内就发一条本地通知。
 * 同一部片同一个上映日只提醒一次。请求量：即将上映列表 1 次 + 不在列表里的想看片按需查详情（每次最多 [MAX_DETAIL] 个，
 * 查到的日期缓存 7 天），都走 DoubanApi 同一个每秒一次的限速器。
 */
class ReleaseCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? App ?: return Result.success()
        if (!app.prefs.releaseRemind) return Result.success()
        return try {
            val ok = ReleaseReminder.check(app)
            if (ok || runAttemptCount >= 3) Result.success() else Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

object ReleaseReminder {
    private const val WORK = "release_check"
    private const val CHANNEL = "release"
    const val MAX_DETAIL = 5
    private const val RECHECK_DAYS = 7L

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** 开关打开时排期，关闭时取消 */
    fun sync(ctx: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!enabled) { wm.cancelUniqueWork(WORK); return }
        val req = PeriodicWorkRequestBuilder<ReleaseCheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** 返回是否成功完成本次检查；网络请求失败返回 false，由 Worker 触发退避重试 */
    suspend fun check(app: App, today: LocalDate = LocalDate.now()): Boolean {
        val sp = app.getSharedPreferences("release", Context.MODE_PRIVATE)
        val wants = app.prefs.wantList.filter { it.type == "movie" || it.type == "tv" }
        if (wants.isEmpty()) return true
        val soonResult = runCatching { ReleaseDates.parseSoon(app.api.get("subject_collection/movie_soon/items?start=0&count=20", force = true)) }
        val soon = soonResult.getOrDefault(emptyMap())
        var hadFailure = soonResult.isFailure
        var detailBudget = MAX_DETAIL
        val notified = sp.getStringSet("notified", emptySet())!!.toMutableSet()
        val edit = sp.edit()
        for (s in wants) {
            val date: LocalDate? = soon[s.id]?.let { ReleaseDates.inferDate(it, today) } ?: run {
                // 不在「即将上映」列表里：用缓存的详情日期，过期了再强制联网查详情（不读不过期的离线缓存）
                val cached = sp.getString("d_${s.type}_${s.id}", null)?.split('|')
                val checkedDay = cached?.getOrNull(1)?.toLongOrNull()
                if (cached?.getOrNull(0) == "released") return@run null
                if (cached != null && checkedDay != null && today.toEpochDay() - checkedDay < RECHECK_DAYS)
                    return@run cached[0].takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                if (detailBudget <= 0) return@run null
                detailBudget--
                val d = runCatching { app.api.subject(s.type, s.id, force = true) }.onFailure { hadFailure = true }.getOrNull() ?: return@run null
                val rel = d.releaseDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val mark = if (d.isReleased == true && (rel == null || rel.isBefore(today))) "released" else rel?.toString() ?: ""
                edit.putString("d_${s.type}_${s.id}", "$mark|${today.toEpochDay()}")
                rel
            }
            if (date == null || !ReleaseDates.shouldRemind(date, today)) continue
            val key = ReleaseDates.remindKey(s.id, date)
            if (key in notified) continue
            if (notify(app, s.type, s.id, s.title, date, today)) notified += key
        }
        edit.putStringSet("notified", notified).apply()
        return !hadFailure
    }

    private fun notify(ctx: Context, type: String, id: String, title: String, date: LocalDate, today: LocalDate): Boolean {
        if (!canNotify(ctx)) return false
        val nm = NotificationManagerCompat.from(ctx)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "上映提醒", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "想看的片子临近上映时提醒" })
        }
        val days = date.toEpochDay() - today.toEpochDay()
        val whenText = when (days) { 0L -> "今天上映"; 1L -> "明天上映"; else -> "${date.monthValue} 月 ${date.dayOfMonth} 日上映" }
        val url = if (type == "tv") "https://m.douban.com/tv/subject/$id/" else "https://movie.douban.com/subject/$id/"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url), ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_SOURCE, "release_notify")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, id.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_splash_logo)
            .setContentTitle("《$title》$whenText")
            .setContentText("在你的想看里 · 点开看详情")
            .setContentIntent(pi).setAutoCancel(true)
            .build()
        return runCatching { nm.notify(id.hashCode(), n); true }.getOrDefault(false)
    }
}
