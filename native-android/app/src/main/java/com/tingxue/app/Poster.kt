package com.tingxue.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * 歌词海报（1.0.14，补齐 iOS 已有、安卓此前未做的功能）：
 * 1080×1440，版式对齐 iOS NowPlayingView.makePoster——深底
 * #0F1013、封面放大作氛围底（alpha .45 + 黑 .45 压暗）、封面
 * 800×800 圆角居上；安卓多带当前歌词行前后各一行，拿不到歌词
 * 时只放歌名/歌手。底部「听雪」玫红字样，文案不写死任何人名字。
 *
 * 保存不新增危险权限：API 29+ 走 MediaStore 写 Pictures/听雪
 * （无需权限）；API 26–28 不申请 WRITE_EXTERNAL_STORAGE，改存
 * 应用专属外部 Pictures/听雪 并发媒体扫描广播让相册收录。
 * 绘制/保存全在 IO 线程；封面下载失败用玫红→墨色渐变兜底，不崩。
 */
suspend fun saveLyricPoster(
    context: Context,
    track: Track,
    coverModel: Any,
    lines: List<LyricLine>,
    currentIdx: Int,
): String = withContext(Dispatchers.IO) {
    val cover = loadCoverBitmap(context, coverModel)
    val poster = drawPoster(context, track, cover, lines, currentIdx)
    try {
        val name = "听雪-" + sanitizeFileName(track.title) + "-" +
            SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".jpg"
        savePosterImage(context, poster, name)
    } finally {
        poster.recycle()
    }
}

private data class PosterRow(
    val text: String, val size: Float, val color: Int, val face: Typeface,
)

/** 封面异步下载（本地下载封面 File 或网络地址）；失败返回 null 走渐变兜底。 */
internal suspend fun loadCoverBitmap(context: Context, coverModel: Any): Bitmap? {
    if (coverModel is String && coverModel.isBlank()) return null
    return try {
        val request = ImageRequest.Builder(context)
            .data(coverModel)
            .size(800)
            .allowHardware(false)
            .build()
        val result = ImageLoader(context).execute(request)
        (result as? SuccessResult)?.drawable
            ?.let { (it as? BitmapDrawable)?.bitmap }
            ?.takeIf { it.width > 0 && it.height > 0 }
    } catch (e: Exception) {
        null
    }
}

private fun drawPoster(
    context: Context,
    track: Track,
    cover: Bitmap?,
    lines: List<LyricLine>,
    currentIdx: Int,
): Bitmap {
    val w = 1080
    val h = 1440
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 深底（同 iOS #0F1013）
    paint.color = 0xFF0F1013.toInt()
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

    val coverRect = RectF(140f, 150f, 940f, 950f)
    if (cover != null) {
        // 氛围底：封面放大铺满（iOS -240,-240,1560×1560）+ 黑压暗
        paint.alpha = (0.45f * 255).toInt()
        canvas.drawBitmap(cover, centerCropSrc(cover, w, h), Rect(0, 0, w, h), paint)
        paint.alpha = 255
        paint.color = 0x73000000 // 黑 alpha .45
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        // 主封面：圆角裁切，无描边
        val path = Path().apply { addRoundRect(coverRect, 28f, 28f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(
            cover, centerCropSrc(cover, 800, 800),
            Rect(140, 150, 940, 950), paint,
        )
        canvas.restore()
    } else {
        // 无封面兜底：玫红→墨色渐变 + 同心圆（黑胶感），不留空白
        paint.shader = LinearGradient(
            coverRect.left, coverRect.top, coverRect.right, coverRect.bottom,
            intArrayOf(0xFFFB4D6D.toInt(), 0xFFF43F5E.toInt(), 0xFF2A1A22.toInt()),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(coverRect, 28f, 28f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.color = 0x33FFFFFF
        val cx = coverRect.centerX()
        val cy = coverRect.centerY()
        for (r in listOf(300f, 240f, 180f)) {
            paint.strokeWidth = 2f
            canvas.drawCircle(cx, cy, r, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = 0xE6FFFFFF.toInt()
        canvas.drawCircle(cx, cy, 56f, paint)
        paint.color = 0xFFF43F5E.toInt()
        canvas.drawCircle(cx, cy, 18f, paint)
    }

    val bold = posterTypeface(context, bold = true)
    val regular = posterTypeface(context, bold = false)
    val white = 0xFFFFFFFF.toInt()
    val dim = 0xA6FFFFFF.toInt() // 白 alpha .65，同 iOS

    val hasLyric = currentIdx in lines.indices && lines[currentIdx].text.isNotBlank()
    if (hasLyric) {
        // 当前行 + 前后各一行（翻译紧跟当前行），整块在封面下居中
        val rows = mutableListOf<PosterRow>()
        lines.getOrNull(currentIdx - 1)?.text?.takeIf { it.isNotBlank() }
            ?.let { rows += PosterRow(it, 34f, 0x80FFFFFF.toInt(), regular) }
        rows += PosterRow(lines[currentIdx].text, 52f, white, bold)
        lines[currentIdx].trans.takeIf { it.isNotBlank() }
            ?.let { rows += PosterRow(it, 32f, dim, regular) }
        lines.getOrNull(currentIdx + 1)?.text?.takeIf { it.isNotBlank() }
            ?.let { rows += PosterRow(it, 34f, 0x80FFFFFF.toInt(), regular) }

        val layouts = rows.map { row ->
            textLayout(row.text, row.size, row.color, row.face,
                width = 900, maxLines = if (row.size >= 52f) 2 else 1)
        }
        val gap = 18f
        val blockH = layouts.sumOf { it.height } + gap * (layouts.size - 1)
        var y = 990f + max(0f, (250f - blockH) / 2f)
        layouts.forEach { layout ->
            canvas.save()
            canvas.translate(90f, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + gap
        }
        // 歌名 — 歌手（同 iOS 位置/字号）
        drawCentered(canvas, "${track.title} — ${track.artist}", 1280f,
            32f, dim, regular, maxLines = 1)
    } else {
        // 拿不到歌词：只放歌名/歌手，放大居中在封面下
        drawCentered(canvas, track.title, 1060f, 48f, white, bold, maxLines = 2)
        if (track.artist.isNotBlank()) {
            drawCentered(canvas, track.artist, 1180f, 34f, dim, regular, maxLines = 1)
        }
    }
    // 「听雪」玫红字样（同 iOS）
    drawCentered(canvas, "听雪", 1350f, 28f, 0xFFF43F5E.toInt(), bold, maxLines = 1)
    return bitmap
}

/** 居中文字（x 90..990，宽 900），top 为文字块顶边 y。 */
private fun drawCentered(
    canvas: Canvas, text: String, top: Float, size: Float,
    color: Int, face: Typeface, maxLines: Int,
) {
    val layout = textLayout(text, size, color, face, width = 900, maxLines = maxLines)
    canvas.save()
    canvas.translate(90f, top)
    layout.draw(canvas)
    canvas.restore()
}

internal fun textLayout(
    text: String, size: Float, color: Int, face: Typeface,
    width: Int, maxLines: Int,
): StaticLayout {
    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = face
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, tp, width)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(0f, 1.15f)
        .setMaxLines(maxLines)
        .setEllipsize(android.text.TextUtils.TruncateAt.END)
        .build()
}

/** 与 App 一致的寒蝉圆黑（子集外字形由系统字体回退）；取不到回退系统粗/常规。 */
internal fun posterTypeface(context: Context, bold: Boolean): Typeface {
    val res = if (bold) R.font.chill_round_gothic_bold
        else R.font.chill_round_gothic_regular
    return try {
        ResourcesCompat.getFont(context, res)
    } catch (e: Exception) {
        null
    } ?: if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
}

/** 居中裁切源矩形（cover 填满目标宽高比，不拉伸）。 */
internal fun centerCropSrc(src: Bitmap, dstW: Int, dstH: Int): Rect {
    val srcRatio = src.width.toFloat() / src.height
    val dstRatio = dstW.toFloat() / dstH
    return if (srcRatio > dstRatio) {
        val cropW = (src.height * dstRatio).toInt().coerceIn(1, src.width)
        val left = (src.width - cropW) / 2
        Rect(left, 0, left + cropW, src.height)
    } else {
        val cropH = (src.width / dstRatio).toInt().coerceIn(1, src.height)
        val top = (src.height - cropH) / 2
        Rect(0, top, src.width, top + cropH)
    }
}

private fun sanitizeFileName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_')
        .take(40).ifEmpty { "poster" }

/**
 * 保存海报并返回 toast 文案。API 29+ MediaStore（Pictures/听雪，
 * 免权限）；API 26–28 存应用专属外部 Pictures/听雪 + 媒体扫描
 * 广播，不新增 WRITE_EXTERNAL_STORAGE 危险权限。
 */
internal fun savePosterImage(context: Context, bitmap: Bitmap, name: String): String {
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/听雪")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values,
        ) ?: throw IllegalStateException("相册写入失败")
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                    throw IllegalStateException("海报编码失败")
                }
            } ?: throw IllegalStateException("相册写入失败")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
        return "海报已保存到相册（Pictures/听雪）"
    }
    val dir = File(
        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "听雪",
    )
    if (!dir.exists() && !dir.mkdirs()) throw IllegalStateException("海报保存失败")
    val file = File(dir, name)
    FileOutputStream(file).use { out ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
            throw IllegalStateException("海报编码失败")
        }
    }
    // 旧系统通知媒体库扫描，让相册能看到（API 29+ 已走 MediaStore 不需要）
    @Suppress("DEPRECATION")
    context.sendBroadcast(
        Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(file)),
    )
    return "海报已保存到图片目录（听雪）"
}
