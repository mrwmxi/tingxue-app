package com.tingxue.app

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * 封面取色：把封面缩到小图后取「饱和像素」的平均色，
 * 用作播放页/首页 hero 的氛围背景与呼吸光晕颜色（无封面时回退玫红）。
 * 结果按封面地址缓存，同一首歌不重复解码。
 */
private val coverColorCache = mutableMapOf<String, Color>()

@Composable
fun rememberCoverColor(cover: Any?): Color {
    val context = LocalContext.current
    val key = cover?.toString() ?: ""
    var color by remember(key) { mutableStateOf(coverColorCache[key] ?: Rose) }
    LaunchedEffect(key) {
        if (key.isEmpty() || coverColorCache.containsKey(key)) return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(cover)
                    .size(72)
                    .allowHardware(false)
                    .build()
                val result = ImageLoader(context).execute(request)
                val bitmap = (result as? SuccessResult)?.drawable
                    ?.let { (it as? BitmapDrawable)?.bitmap }
                bitmap?.let { dominantColor(it) }
            } catch (e: Exception) {
                null
            }
        }
        if (extracted != null) {
            coverColorCache[key] = extracted
            color = extracted
        }
    }
    return color
}

/** 取饱和度较高的像素平均色；全灰封面则退回整体平均色。 */
private fun dominantColor(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w == 0 || h == 0) return null
    var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
    var rAll = 0L; var gAll = 0L; var bAll = 0L; var all = 0L
    val stepX = max(1, w / 36)
    val stepY = max(1, h / 36)
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = bitmap.getPixel(x, y)
            val r = android.graphics.Color.red(px)
            val g = android.graphics.Color.green(px)
            val b = android.graphics.Color.blue(px)
            rAll += r; gAll += g; bAll += b; all++
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            // 饱和且不太暗不太亮的像素才算「封面色」
            if (mx - mn > 42 && mx in 48..248) {
                rSum += r; gSum += g; bSum += b; count++
            }
            x += stepX
        }
        y += stepY
    }
    if (all == 0L) return null
    return if (count > 12) {
        Color(
            red = (rSum / count).toInt() / 255f,
            green = (gSum / count).toInt() / 255f,
            blue = (bSum / count).toInt() / 255f,
        )
    } else {
        Color(
            red = (rAll / all).toInt() / 255f,
            green = (gAll / all).toInt() / 255f,
            blue = (bAll / all).toInt() / 255f,
        )
    }
}

/** 本地下载封面优先，否则用网络封面地址（与播放页一致）。 */
fun coverModelFor(track: Track, downloadedCoverFile: String?): Any =
    downloadedCoverFile?.takeIf { it.isNotEmpty() }?.let { File(it) } ?: track.cover
