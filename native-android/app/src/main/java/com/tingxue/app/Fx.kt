package com.tingxue.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * 炫彩特效（1.0.16，慕容要「花里胡哨、炫但有度」）：
 * 封面取色流动背景 / 频谱律动条 / 歌词页粒子飘雪 / 节日彩蛋纸屑。
 * 全部低帧节流（背景 10fps、律动条 20fps、粒子 ~15fps）、粒子数克制、
 * 不拦截触摸（Canvas 无点击处理）；设置「炫彩特效」总开关默认开、可关。
 * 律动条是按播放状态驱动的律动动画，不是真实频谱分析
 * （真 Visualizer 需录音权限，不为装饰向用户要这个权限）。
 */

/** 封面取色流动背景：三团封面色/玫红/暖橙柔光缓慢漂移交融。 */
@Composable
fun FlowingCoverBackground(
    enabled: Boolean,
    coverColor: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    var phase by remember { mutableStateOf(0f) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        // 10fps 节流：漂移很慢，肉眼无感，省电不卡
        while (true) {
            delay(100)
            phase += 0.011f
            if (phase > 628f) phase -= 628f
        }
    }
    if (enabled) Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val blobs = listOf(
            Triple(coverColor, 0.30f + 0.16f * sin(phase * 0.7f), 0.22f + 0.10f * sin(phase * 0.53f + 1.7f)),
            Triple(Rose, 0.78f + 0.14f * sin(phase * 0.61f + 3.1f), 0.55f + 0.14f * sin(phase * 0.47f)),
            Triple(WarmOrange, 0.45f + 0.20f * sin(phase * 0.43f + 5.2f), 0.88f + 0.07f * sin(phase * 0.59f + 2.3f)),
        )
        val alpha = if (dark) 0.34f else 0.26f
        blobs.forEachIndexed { i, (color, fx, fy) ->
            val center = Offset(fx * w, fy * h)
            val radius = w * (0.62f - i * 0.07f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(color.copy(alpha = alpha), Color.Transparent),
                    center = center, radius = radius,
                ),
                radius = radius, center = center,
            )
        }
    }
}

/** 频谱律动条：播放时律动、暂停时缓缓落回低位（20fps 节流）。 */
@Composable
fun SpectrumBars(
    enabled: Boolean,
    playing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val bars = 28
    var tick by remember { mutableLongStateOf(0L) }
    var energy by remember { mutableStateOf(0f) }
    LaunchedEffect(enabled, playing) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            delay(50) // 20fps
            tick++
            energy += ((if (playing) 1f else 0f) - energy) * 0.08f
            if (!playing && energy < 0.01f) break
        }
    }
    if (enabled) Canvas(modifier.fillMaxWidth().height(30.dp)) {
        val gap = size.width / bars
        val barW = gap * 0.52f
        val t = tick * 0.16f
        for (i in 0 until bars) {
            // 多正弦叠加出不规则律动，中间高两边低
            val envelope = 1f - abs(i - bars / 2f) / (bars / 2f) * 0.45f
            val v = (0.55f + 0.45f * sin(t * 1.9f + i * 0.85f) *
                sin(t * 0.77f + i * 0.31f)) * envelope
            val hgt = (size.height * (0.10f + 0.90f * v * energy)).coerceAtLeast(3f)
            val x = i * gap + (gap - barW) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.35f)),
                    startY = size.height - hgt, endY = size.height,
                ),
                topLeft = Offset(x, size.height - hgt),
                size = Size(barW, hgt),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

/** 歌词页粒子飘雪：比全局细雪更密一点 + 闪烁星点（~15fps 节流）。 */
@Composable
fun LyricsSnowParticles(
    enabled: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    data class P(var x: Float, var y: Float, val r: Float, val speed: Float, var phase: Float)
    val parts = remember {
        List(72) {
            P(
                Random.nextFloat(), Random.nextFloat(),
                1.0f + Random.nextFloat() * 2.8f,
                0.012f + Random.nextFloat() * 0.030f,
                Random.nextFloat() * 6.28f,
            )
        }
    }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var last = System.currentTimeMillis()
        while (true) {
            delay(66) // ~15fps
            val now = System.currentTimeMillis()
            val dt = (now - last) / 1000f
            last = now
            parts.forEach { p ->
                p.y += p.speed * dt * 3f
                p.phase += dt * 1.6f
                p.x += sin(p.phase) * 0.0009f
                if (p.y > 1.02f) { p.y = -0.02f; p.x = Random.nextFloat() }
            }
            frame = now
        }
    }
    if (enabled) Canvas(modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") frame // 触发重绘
        parts.forEach { p ->
            val twinkle = 0.55f + 0.45f * sin(p.phase * 2.2f)
            val base = if (dark) Color.White else Color(0xFF8FA8C8)
            drawCircle(
                color = base.copy(alpha = (if (dark) 0.60f else 0.50f) * twinkle),
                radius = p.r,
                center = Offset(p.x * size.width, p.y * size.height),
            )
            if (p.r > 3.1f) { // 大粒子带十字星芒
                val c = Offset(p.x * size.width, p.y * size.height)
                val len = p.r * 3.2f * twinkle
                val star = base.copy(alpha = 0.35f * twinkle)
                drawLine(star, Offset(c.x - len, c.y), Offset(c.x + len, c.y), strokeWidth = 1.2f)
                drawLine(star, Offset(c.x, c.y - len), Offset(c.x, c.y + len), strokeWidth = 1.2f)
            }
        }
    }
}

/** 节日彩蛋：节日当天播放页飘彩色纸屑（~15fps，数量克制）。 */
@Composable
fun FestivalConfetti(enabled: Boolean, modifier: Modifier = Modifier) {
    data class C(
        var x: Float, var y: Float, val w: Float, val speed: Float,
        var phase: Float, val color: Color,
    )
    val palette = listOf(Rose, WarmOrange, XmasGreen, Color(0xFF4EA8DE), Color(0xFFB388FF))
    val pieces = remember {
        List(46) { i ->
            C(
                Random.nextFloat(), Random.nextFloat(),
                5f + Random.nextFloat() * 6f,
                0.020f + Random.nextFloat() * 0.035f,
                Random.nextFloat() * 6.28f,
                palette[i % palette.size],
            )
        }
    }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var last = System.currentTimeMillis()
        while (true) {
            delay(66)
            val now = System.currentTimeMillis()
            val dt = (now - last) / 1000f
            last = now
            pieces.forEach { c ->
                c.y += c.speed * dt * 3f
                c.phase += dt * 2.4f
                c.x += sin(c.phase) * 0.0012f
                if (c.y > 1.03f) { c.y = -0.03f; c.x = Random.nextFloat() }
            }
            frame = now
        }
    }
    if (enabled) Canvas(modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") frame
        pieces.forEach { c ->
            // 翻转感：宽度随相位呼吸
            val wdt = c.w * (0.35f + 0.65f * abs(sin(c.phase)))
            drawRoundRect(
                color = c.color.copy(alpha = 0.75f),
                topLeft = Offset(c.x * size.width, c.y * size.height),
                size = Size(wdt, c.w * 0.55f),
                cornerRadius = CornerRadius(2f, 2f),
            )
        }
    }
}

/** 节日当天问候（复用 festivalCards 的判定；无节日返回 null）。 */
fun festivalGreetingToday(): String? = festivalCards().todayGreeting

