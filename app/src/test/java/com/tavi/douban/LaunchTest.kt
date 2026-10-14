package com.tavi.douban

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 模拟从 0.2 覆盖安装后的启动：旧数据在，App + MainActivity 能正常走完 onCreate/onResume */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LaunchTest {
    private fun seed02() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit()
            .putString("want", """[{"id":"1292052","type":"movie","title":"肖申克的救赎","cover":"","rating":9.7,"ratingCount":1,"subtitle":"1994","year":"1994"}]""")
            .putString("history", """[{"kind":"subject","id":"1292052","type":"movie","title":"肖申克的救赎","at":1}]""")
            .putString("saved_subjects", "[]").putInt("theme", 0).commit()
    }

    /** 0.3 用户的数据：看过、统计（含已去掉的 widget 计数）、提醒已开 */
    private fun seed03() {
        seed02()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit()
            .putString("watched", """[{"id":"1292052","type":"movie","title":"肖申克的救赎","cover":"","rating":9.7,"ratingCount":1,"subtitle":"1994 / 美国 / 剧情 犯罪 / a / b","year":"1994","note":"好","at":1760000000000}]""")
            .putString("stats", """{"open":{"2026-10-13":1},"widget":{"2026-10-13":3}}""")
            .putBoolean("release_remind", true).commit()
    }

    /** 1.0 用户：0.3 数据 + 1.0 的旧磁盘接口缓存目录；1.1 新增 search_history 读写 */
    @Test fun coldLaunchWith10Data() {
        seed03()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        java.io.File(ctx.cacheDir, "api").apply { mkdirs() }.resolve("deadbeef").writeText("{}")
        Robolectric.buildActivity(MainActivity::class.java).setup()
        val prefs = com.tavi.douban.data.Prefs(ctx)
        prefs.addSearch("省钱"); prefs.addSearch("沙丘"); prefs.addSearch("省钱")
        org.junit.Assert.assertEquals(listOf("省钱", "沙丘"), com.tavi.douban.data.Prefs(ctx).searchHistory)
    }

    @Test fun coldLaunchWith03Data() {
        seed03()
        Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    @Test fun launchFromReleaseNotification() {
        seed03()
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://movie.douban.com/subject/1292052/")).putExtra(MainActivity.EXTRA_SOURCE, "release_notify")
        val a = Robolectric.buildActivity(MainActivity::class.java, i).setup().get()
        org.junit.Assert.assertEquals(1, (a.application as App).prefs.stats.count7(com.tavi.douban.data.Stats.RELEASE_NOTIFY))
    }

    @Test fun crashLogWritesAndTrims() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        CrashLog.clear(ctx)
        repeat(CrashLog.KEEP + 3) { CrashLog.write(ctx, Thread.currentThread(), IllegalStateException("boom $it")); Thread.sleep(2) }
        val l = CrashLog.list(ctx)
        org.junit.Assert.assertEquals(CrashLog.KEEP, l.size)
        org.junit.Assert.assertTrue(l.first().text.contains("boom ${CrashLog.KEEP + 2}"))
        CrashLog.clear(ctx); org.junit.Assert.assertTrue(CrashLog.list(ctx).isEmpty())
    }

    @Test fun coldLaunchAfterUpgrade() {
        seed02()
        Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    @Test fun launchFromDeepLink() {
        seed02()
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://movie.douban.com/subject/1292052/"))
        Robolectric.buildActivity(MainActivity::class.java, i).setup()
    }
}
