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
