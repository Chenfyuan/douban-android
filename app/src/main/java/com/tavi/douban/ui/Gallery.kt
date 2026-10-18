package com.tavi.douban.ui

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.tavi.douban.data.DoubanApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 把网络图片保存到系统相册「清瓣」目录。API 29+ 不需存储权限；更低版本需 WRITE_EXTERNAL_STORAGE。 */
object GallerySave {
    private val client by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    fun needsWritePermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    suspend fun saveUrl(context: Context, url: String, nameHint: String = "qingban"): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url)
                .header("Referer", DoubanApi.REFERER).header("User-Agent", DoubanApi.UA).build()
            val bytes = client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw IllegalStateException("下载失败 ${r.code}")
                r.body?.bytes() ?: throw IllegalStateException("空内容")
            }
            val mime = when {
                url.contains(".png", true) -> "image/png"
                url.contains(".webp", true) -> "image/webp"
                else -> "image/jpeg"
            }
            val ext = when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }
            val name = "${nameHint}_${System.currentTimeMillis()}.$ext"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= 29) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/清瓣")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法写入相册")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("无法打开输出流")
            if (Build.VERSION.SDK_INT >= 29) {
                values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "保存失败：${e.message}", Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

    suspend fun saveUrlWithToast(context: Context, url: String, nameHint: String = "qingban") {
        val ok = saveUrl(context, url, nameHint)
        if (ok) withContext(Dispatchers.Main) {
            Toast.makeText(context, "已保存到相册", Toast.LENGTH_SHORT).show()
        }
    }
}
