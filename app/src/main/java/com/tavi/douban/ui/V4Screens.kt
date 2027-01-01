package com.tavi.douban.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tavi.douban.CrashLog
import com.tavi.douban.ReleaseReminder
import com.tavi.douban.data.Recap
import com.tavi.douban.data.RecapCalc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

// —— 上映提醒开关（想看页 / 设置共用）——

/** 返回一个「切换提醒」的函数：开启时在 Android 13+ 才申请通知权限，拒绝则保持关闭 */
@Composable
fun rememberReleaseToggle(nav: Navigator): (Boolean) -> Unit {
    val ctx = LocalContext.current
    val prefs = nav.prefs
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { prefs.updateReleaseRemind(true); runCatching { ReleaseReminder.sync(ctx, true) } }
        else Toast.makeText(ctx, "没有通知权限，提醒发不出来。可以到系统设置里给清瓣开通知", Toast.LENGTH_LONG).show()
    }
    return { on ->
        if (!on) { prefs.updateReleaseRemind(false); runCatching { ReleaseReminder.sync(ctx, false) } }
        else if (Build.VERSION.SDK_INT >= 33 && !ReleaseReminder.canNotify(ctx)) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else { prefs.updateReleaseRemind(true); runCatching { ReleaseReminder.sync(ctx, true) } }
    }
}

@Composable
fun ReleaseRemindItem(nav: Navigator) {
    val toggle = rememberReleaseToggle(nav)
    ListItem(
        headlineContent = { Text("上映提醒") },
        supportingContent = { Text("想看里的电影和剧集临近上映（3 天内）时发通知，每天检查一次") },
        trailingContent = { Switch(nav.prefs.releaseRemind, { toggle(it) }) },
        modifier = Modifier.clickable { toggle(!nav.prefs.releaseRemind) },
    )
}

// —— 年度观影回顾 ——

@Composable
fun RecapScreen(nav: Navigator) {
    val watched = nav.prefs.watched
    val years = remember(watched) { RecapCalc.years(watched).ifEmpty { listOf(LocalDate.now().year) } }
    var year by remember { mutableIntStateOf(years.first()) }
    val recap = remember(watched, year, nav.prefs.genres) { RecapCalc.compute(watched, year, nav.prefs.genres) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    DetailScaffold(nav, "年度观影回顾", actions = {
        if (recap.total > 0) TextButton({ scope.launch { shareRecap(ctx, recap) } }) { Text("分享卡片") }
    }) { pad ->
        LazyColumn(contentPadding = pad) {
            if (years.size > 1) item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                    years.forEach { y -> FilterChip(y == year, { year = y }, { Text("$y") }, Modifier.padding(4.dp)) }
                }
            }
            if (recap.total == 0) {
                item {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$year 年还没有「看过」记录", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text("在详情页点「看过」，记几部之后这里就会有你的年度回顾。记录只存在手机里。",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                    }
                }
                return@LazyColumn
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Text("$year 年你看过", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("${recap.total} 部", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        val extra = listOfNotNull(
                            recap.avgRating?.let { "豆瓣均分 %.1f".format(it) },
                            recap.notes.takeIf { it > 0 }?.let { "写了 $it 句短评" },
                            recap.topRated?.let { "最高分《${it.title}》" },
                        )
                        if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { SectionTitle("按月分布") }
            item { BarRows((1..12).map { "$it 月" to recap.byMonth[it - 1] }, hideZero = false) }
            if (recap.genres.isNotEmpty()) {
                item { SectionTitle("类型分布") }
                item { BarRows(recap.genres.take(8)) }
                if (recap.genreKnown < recap.total) item {
                    Text("有 ${recap.total - recap.genreKnown} 部没有类型信息（打开过详情页的才有），没算进来",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            if (recap.ratings.isNotEmpty()) {
                item { SectionTitle("豆瓣评分分布") }
                item { BarRows(recap.ratings, hideZero = false) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun BarRows(rows: List<Pair<String, Int>>, hideZero: Boolean = true) {
    val max = (rows.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    Column(Modifier.padding(horizontal = 16.dp)) {
        rows.filter { !hideZero || it.second > 0 }.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(k, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(72.dp))
                Box(Modifier.weight(1f).height(14.dp)) {
                    if (v > 0) Box(Modifier.fillMaxWidth(v.toFloat() / max).fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(7.dp)))
                }
                Text("$v", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(36.dp).padding(start = 8.dp))
            }
        }
    }
}

/** 年度回顾分享卡：和单片分享卡同一套配色、同一个写图/分享通道 */
suspend fun renderRecapCard(r: Recap): Bitmap = withContext(Dispatchers.Default) {
    val w = 1080; val h = 1520
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.drawColor(0xFF11140F.toInt())
    val glow = Paint().apply { color = 0xFF235024.toInt(); isAntiAlias = true }
    c.drawCircle(w * 0.85f, h * 0.18f, 420f, glow)
    glow.color = 0xFF3B6939.toInt(); c.drawCircle(w * 0.1f, h * 0.85f, 360f, glow)
    val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE1E4D9.toInt(); textSize = 60f; typeface = bold }
    val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFA1D39A.toInt(); textSize = 160f; typeface = bold }
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE1E4D9.toInt(); textSize = 38f }
    val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC2C9BB.toInt(); textSize = 32f }
    val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFA1D39A.toInt() }
    val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFA1D39A.toInt(); textSize = 34f }

    c.drawText("我的 ${r.year} 观影回顾", 60f, 130f, title)
    c.drawText("${r.total}", 60f, 320f, big)
    c.drawText("部", 80f + big.measureText("${r.total}"), 320f, body)
    var y = 390f
    listOfNotNull(r.avgRating?.let { "豆瓣均分 %.1f".format(it) }, r.topRated?.let { "最高分《${it.title}》" })
        .forEach { c.drawText(it, 60f, y, sub); y += 48f }

    // 按月柱状图
    y += 30f
    c.drawText("按月", 60f, y, body); y += 30f
    val maxM = (r.byMonth.maxOrNull() ?: 0).coerceAtLeast(1)
    val chartH = 260f; val slot = (w - 120f) / 12f
    for (i in 0 until 12) {
        val bh = chartH * r.byMonth[i] / maxM
        val x = 60f + i * slot
        if (r.byMonth[i] > 0) c.drawRoundRect(RectF(x + 10f, y + chartH - bh, x + slot - 10f, y + chartH), 10f, 10f, bar)
        c.drawText("${i + 1}", x + slot / 2 - sub.measureText("${i + 1}") / 2, y + chartH + 40f, sub)
    }
    y += chartH + 110f

    if (r.genres.isNotEmpty()) {
        c.drawText("最常看的类型", 60f, y, body); y += 56f
        val maxG = r.genres.first().second.coerceAtLeast(1)
        r.genres.take(5).forEach { (g, n) ->
            c.drawText(g, 60f, y, sub)
            c.drawRoundRect(RectF(240f, y - 26f, 240f + 600f * n / maxG, y + 2f), 12f, 12f, bar)
            c.drawText("$n", 860f, y, sub)
            y += 52f
        }
    }
    c.drawText("来清瓣，没广告也能看豆瓣", 60f, h - 80f, foot)
    bmp
}

suspend fun shareRecap(context: Context, r: Recap) {
    val bmp = renderRecapCard(r)
    withContext(Dispatchers.Main) {
        try {
            val uri = withContext(Dispatchers.IO) { writeShareCachePng(context, bmp, "qingban_recap_${r.year}") }
            val intent = Intent(Intent.ACTION_SEND).setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, "我的 ${r.year} 观影回顾：看过 ${r.total} 部\n来清瓣，没广告也能看豆瓣")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "分享年度回顾").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(context, "分享失败：${e.message}", Toast.LENGTH_SHORT).show()
        } finally { bmp.recycle() }
    }
}

// —— 崩溃日志 ——

@Composable
fun CrashLogScreen(nav: Navigator) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val entries = remember(version) { runCatching { CrashLog.list(ctx) }.getOrDefault(emptyList()) }
    var open by remember { mutableStateOf<CrashLog.Entry?>(null) }
    fun copy(text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("清瓣崩溃日志", text))
        Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
    }
    DetailScaffold(nav, "崩溃日志", actions = {
        if (entries.isNotEmpty()) {
            TextButton({ copy(entries.joinToString("\n\n========\n\n") { it.text }) }) { Text("全部复制") }
            TextButton({ CrashLog.clear(ctx); version++ }) { Text("清空") }
        }
    }) { pad ->
        if (entries.isEmpty()) { CenterMessage("没有崩溃记录。\n日志只存在这台手机上，不会上传。", Modifier.padding(pad)); return@DetailScaffold }
        val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
        LazyColumn(contentPadding = pad) {
            item {
                Text("最近 ${entries.size} 条（最多保留 ${CrashLog.KEEP} 条），只存在这台手机上。出问题时复制发给开发者即可。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(16.dp))
            }
            items(entries, key = { it.at }) { e ->
                ListItem(
                    headlineContent = { Text(fmt.format(Date(e.at))) },
                    supportingContent = { Text(e.headline, maxLines = 2) },
                    trailingContent = { TextButton({ copy(e.text) }) { Text("复制") } },
                    modifier = Modifier.clickable { open = e },
                )
            }
        }
    }
    open?.let { e ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(fmt0(e.at)) },
            text = { SelectionContainer { LazyColumn { item { Text(e.text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) } } } },
            confirmButton = { TextButton({ copy(e.text) }) { Text("复制") } },
            dismissButton = { TextButton({ open = null }) { Text("关闭") } },
        )
    }
}

private fun fmt0(at: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(at))
