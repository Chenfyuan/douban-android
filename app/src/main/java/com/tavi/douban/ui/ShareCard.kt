package com.tavi.douban.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.tavi.douban.data.DoubanApi
import com.tavi.douban.data.Subject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/** 按分数给评语：≥9 神作勿扰 / 7–9 值得一看 / 5–7 随便看看 / ＜5 劝退 */
fun ratingSlogan(rating: Double?): String = when {
    rating == null -> "暂无评分"
    rating >= 9.0 -> "神作勿扰"
    rating >= 7.0 -> "值得一看"
    rating >= 5.0 -> "随便看看"
    else -> "劝退"
}

/**
 * 分享卡片：标题一行片名；中间海报、评分、一句话；底下一句「来清瓣，没广告也能看豆瓣」。
 * 用 Canvas 直接画，不依赖 Compose 离屏渲染。
 */
suspend fun renderShareCard(
    context: Context,
    subject: Subject,
    oneLiner: String,
): Bitmap = withContext(Dispatchers.IO) {
    val w = 1080
    val h = 1520
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.drawColor(0xFF11140F.toInt())

    // 背景柔光
    val glow = Paint().apply { color = 0xFF235024.toInt(); isAntiAlias = true }
    c.drawCircle(w * 0.85f, h * 0.18f, 420f, glow)
    glow.color = 0xFF3B6939.toInt()
    c.drawCircle(w * 0.1f, h * 0.85f, 360f, glow)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE1E4D9.toInt(); textSize = 64f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFC2C9BB.toInt(); textSize = 36f
    }
    val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA1D39A.toInt(); textSize = 72f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE1E4D9.toInt(); textSize = 40f
    }
    val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA1D39A.toInt(); textSize = 34f
    }

    // 标题
    val title = "《${subject.title}》"
    c.drawText(ellipsize(title, titlePaint, w - 120f), 60f, 120f, titlePaint)

    // 海报
    val poster = loadPoster(context, subject.cover)
    val pw = 420f; val ph = 600f
    val px = (w - pw) / 2f; val py = 180f
    val round = RectF(px, py, px + pw, py + ph)
    if (poster != null) {
        val src = android.graphics.Rect(0, 0, poster.width, poster.height)
        c.drawBitmap(poster, src, round, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    } else {
        c.drawRoundRect(round, 24f, 24f, Paint().apply { color = 0xFF282B25.toInt() })
    }

    // 评分 + 评语
    val ratingText = subject.rating?.let { "%.1f".format(it) } ?: "—"
    val slogan = ratingSlogan(subject.rating)
    val midY = py + ph + 100f
    c.drawText(ratingText, 60f, midY, accent)
    c.drawText(slogan, 60f + accent.measureText(ratingText) + 36f, midY, titlePaint.apply { textSize = 52f })

    // 一句话
    val line = oneLiner.ifBlank { subject.subtitle }.ifBlank { "来自豆瓣的书影音" }
    var ty = midY + 80f
    for (ln in wrapText(line, body, w - 120f).take(4)) {
        c.drawText(ln, 60f, ty, body)
        ty += 56f
    }

    // 底栏
    c.drawText("来清瓣，没广告也能看豆瓣", 60f, h - 80f, foot)
    bmp
}

private fun ellipsize(s: String, p: Paint, max: Float): String {
    if (p.measureText(s) <= max) return s
    var end = s.length
    while (end > 1 && p.measureText(s.take(end) + "…") > max) end--
    return s.take(end) + "…"
}

private fun wrapText(s: String, p: Paint, max: Float): List<String> {
    val out = mutableListOf<String>()
    var cur = ""
    for (ch in s.replace('\n', ' ')) {
        val next = cur + ch
        if (p.measureText(next) > max && cur.isNotEmpty()) { out += cur; cur = ch.toString() } else cur = next
    }
    if (cur.isNotEmpty()) out += cur
    return out
}

private fun loadPoster(context: Context, url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val client = OkHttpClient()
        val req = Request.Builder().url(url)
            .header("Referer", DoubanApi.REFERER).header("User-Agent", DoubanApi.UA).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@use null
            val bytes = r.body?.bytes() ?: return@use null
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.getOrNull()
}

suspend fun shareOrSaveCard(context: Context, subject: Subject, oneLiner: String, saveOnly: Boolean = false) {
    val bmp = renderShareCard(context, subject, oneLiner)
    try {
        val name = "qingban_${subject.id}"
        if (saveOnly) {
            withContext(Dispatchers.IO) { savePngToGallery(context, bmp, name) }
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "已保存到相册", Toast.LENGTH_SHORT).show()
            }
        } else {
            val uri = withContext(Dispatchers.IO) { writeShareCachePng(context, bmp, name) }
            withContext(Dispatchers.Main) {
                val intent = Intent(Intent.ACTION_SEND).setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_TEXT, "《${subject.title}》 ${subject.rating?.let { "%.1f".format(it) } ?: ""} · ${ratingSlogan(subject.rating)}\n来清瓣，没广告也能看豆瓣")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(intent, "分享卡片").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    } catch (e: Exception) {
        withContext(Dispatchers.Main) {
            val action = if (saveOnly) "保存" else "分享"
            Toast.makeText(context, "${action}失败：${e.message ?: "请检查权限或存储空间"}", Toast.LENGTH_SHORT).show()
        }
    } finally {
        bmp.recycle()
    }
}

/** 仅写入应用 cache 目录并返回 FileProvider Uri，普通分享不污染用户相册 */
internal fun writeShareCachePng(context: Context, bmp: Bitmap, name: String): Uri {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "$name.png")
    FileOutputStream(file).use { out ->
        if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            throw java.io.IOException("写入分享图片失败")
        }
    }
    return FileProvider.getUriForFile(context, context.packageName + ".files", file)
}

/** 显式保存到系统相册；任何一步失败都会清理占位项并抛出真实异常 */
internal fun savePngToGallery(context: Context, bmp: Bitmap, name: String): Uri {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/清瓣")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw java.io.IOException("无法在相册中创建图片文件")
    try {
        val out = resolver.openOutputStream(uri) ?: throw java.io.IOException("无法打开相册输出流")
        out.use {
            if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                throw java.io.IOException("图片编码失败")
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    } catch (e: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw e
    }
}
