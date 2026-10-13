package com.tavi.douban.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tavi.douban.data.Photo
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

sealed interface Block {
    data class Text(val text: AnnotatedString, val quote: Boolean, val heading: Boolean) : Block
    data class Img(val photo: Photo, val caption: String) : Block
}

/** 豆瓣长评 / 帖子正文 HTML → 原生段落。图片 <img id="img_xxx"> 没有 src，按 photos 里的 tag_name 对回去。 */
fun parseDoubanHtml(html: String, photos: Map<String, Photo>, linkColor: Color): List<Block> {
    val w = Walker(photos, linkColor)
    w.walk(Jsoup.parseBodyFragment(html, "https://www.douban.com/").body())
    w.flush()
    return w.blocks
}

private class Walker(val photos: Map<String, Photo>, val linkColor: Color) {
    val blocks = mutableListOf<Block>()
    var sb = AnnotatedString.Builder()
    var quote = false
    var heading = false

    fun flush() {
        val t = sb.toAnnotatedString()
        val s = t.text.indexOfFirst { !it.isWhitespace() }
        if (s >= 0) {
            val e = t.text.indexOfLast { !it.isWhitespace() } + 1
            blocks += Block.Text(t.subSequence(s, e), quote, heading)
        }
        sb = AnnotatedString.Builder()
    }

    fun walk(el: Element) {
        for (n in el.childNodes()) when (n) {
            is TextNode -> sb.append(n.text().replace('\u00a0', ' '))
            is Element -> element(n)
        }
    }

    fun element(e: Element) {
        when (e.tagName()) {
            "br" -> sb.append('\n')
            "p", "li" -> { flush(); walk(e); flush() }
            "h1", "h2", "h3", "h4" -> { flush(); heading = true; walk(e); flush(); heading = false }
            "blockquote" -> { flush(); val q = quote; quote = true; walk(e); flush(); quote = q }
            "strong", "b" -> { sb.pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold)); walk(e); sb.pop() }
            "em", "i" -> { sb.pushStyle(SpanStyle(fontStyle = FontStyle.Italic)); walk(e); sb.pop() }
            "a" -> {
                val href = e.absUrl("href")
                if (href.isBlank()) walk(e) else {
                    sb.pushLink(LinkAnnotation.Url(href, TextLinkStyles(SpanStyle(color = linkColor))))
                    walk(e); sb.pop()
                }
            }
            "img" -> {
                val p = photos[e.id()] ?: e.absUrl("src").takeIf { it.isNotBlank() }?.let { Photo(e.id(), it, it, 0, 0) }
                if (p != null) { flush(); blocks += Block.Img(p, "") }
            }
            "div" -> when {
                e.hasClass("image-caption") -> {
                    val last = blocks.lastOrNull()
                    val c = e.text().trim()
                    if (last is Block.Img && c.isNotEmpty()) blocks[blocks.lastIndex] = last.copy(caption = c)
                }
                e.hasClass("introduction") || e.hasClass("image-caption-wrapper") || e.hasClass("image-container") || e.hasClass("image-wrapper") -> walk(e)
                else -> { flush(); walk(e); flush() }
            }
            "script", "style" -> Unit
            else -> walk(e)
        }
    }
}

/** 舒适的长文排版；fontSp / lineSp 可调（长评阅读页三档字号） */
@Composable
fun ArticleBody(
    blocks: List<Block>,
    onImage: (Photo) -> Unit,
    modifier: Modifier = Modifier,
    fontSp: androidx.compose.ui.unit.TextUnit = 17.sp,
    lineSp: androidx.compose.ui.unit.TextUnit = 30.sp,
) {
    val cs = MaterialTheme.colorScheme
    SelectionContainer(modifier) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for (b in blocks) when (b) {
                is Block.Text -> {
                    val style = if (b.heading) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    else MaterialTheme.typography.bodyLarge.copy(fontSize = fontSp, lineHeight = lineSp, letterSpacing = 0.2.sp)
                    if (b.quote) Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(cs.outlineVariant))
                        Spacer(Modifier.width(12.dp))
                        Text(b.text, style = style, color = cs.onSurfaceVariant)
                    } else Text(b.text, style = style, color = cs.onSurface)
                }
                is Block.Img -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val ratio = if (b.photo.width > 0 && b.photo.height > 0) b.photo.width.toFloat() / b.photo.height else 1.5f
                    AsyncImage(
                        b.photo.large, b.caption.ifBlank { "图片" },
                        Modifier.fillMaxWidth(if (b.photo.width in 1..360) 0.6f else 1f).aspectRatio(ratio.coerceIn(0.4f, 3f))
                            .clip(RoundedCornerShape(8.dp)).clickable { onImage(b.photo) },
                        contentScale = ContentScale.Fit,
                    )
                    if (b.caption.isNotBlank()) Text(b.caption, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

