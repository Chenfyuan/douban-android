package com.tavi.douban.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.tavi.douban.MainActivity
import com.tavi.douban.data.DailyPick
import com.tavi.douban.data.Subject
import org.json.JSONArray

/** 桌面小组件：每日一部 + 想看清单前几部，点一下进详情。只读本地数据，不发网络请求。 */
class QingBanWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val want = loadWant(context)
        provideContent { GlanceTheme { Content(context, want) } }
    }

    private fun loadWant(ctx: Context): List<Subject> {
        val raw = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("want", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Subject(o.getString("id"), o.getString("type"), o.getString("title"), null,
                    o.optDouble("rating", 0.0).takeIf { !o.isNull("rating") && it > 0 }, 0, o.optString("subtitle"))
            }
        }.getOrDefault(emptyList())
    }

    private fun open(ctx: Context, s: Subject?): Intent {
        val i = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SOURCE, "widget")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (s != null) i.setAction(Intent.ACTION_VIEW).setData(Uri.parse("https://m.douban.com/${s.type}/subject/${s.id}/"))
        else i.setAction(Intent.ACTION_MAIN).setComponent(ComponentName(ctx, MainActivity::class.java))
        return i
    }

    @Composable
    private fun Content(ctx: Context, want: List<Subject>) {
        val daily = DailyPick.pick(want, emptyList())?.first
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp).padding(14.dp)
        ) {
            Text("每日一部", style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            if (daily == null) {
                Text("想看清单还是空的，在清瓣里点「想看」加几部吧", style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
                    modifier = GlanceModifier.padding(top = 6.dp).clickable(actionStartActivity(open(ctx, null))))
                return@Column
            }
            Text(daily.title + (daily.rating?.let { "  %.1f".format(it) } ?: ""), maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.padding(top = 2.dp).clickable(actionStartActivity(open(ctx, daily))))
            if (daily.subtitle.isNotBlank()) Text(daily.subtitle, maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp))
            Spacer(GlanceModifier.height(8.dp))
            Text("想看 · ${want.size}", style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            want.filter { it != daily }.take(4).forEach { s ->
                Text("· " + s.title, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                    modifier = GlanceModifier.fillMaxWidth().padding(top = 3.dp).clickable(actionStartActivity(open(ctx, s))))
            }
        }
    }
}

class QingBanWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QingBanWidget()
}
