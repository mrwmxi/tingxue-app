package com.tingxue.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 封面图：网络 URL 或本地文件；失败/为空显示雪花占位（不用单字占位）。 */
@Composable
fun CoverImage(
    cover: String,
    modifier: Modifier = Modifier,
    cornerDp: Int = 10,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(cornerDp.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (cover.isNotEmpty()) {
            AsyncImage(
                model = if (cover.startsWith("/")) File(cover) else cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
fun CoverImage(cover: String, size: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    CoverImage(cover, modifier.size(size), cornerDp = radius.value.toInt())
}

/** 来源徽章（空间版）：fill 底 + dim 字，10px，圆角 4，px-1.5 leading-4。 */
@Composable
fun SourceBadge(source: Source) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Text(
        source.label,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (dark) Color.White.copy(alpha = 0.075f)
                else Color(0xFF17181C).copy(alpha = 0.055f)
            )
            .padding(horizontal = 6.dp),
    )
}

/**
 * 歌曲行（空间版白卡行）：白底大圆角 + 封面主导 + 来源徽章；
 * 正在播放的行粉底玫红描边，歌名玫红；不可播/标灰如实展示原因。
 */
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean = false,
    downloadProgress: Float? = null,
    isDownloaded: Boolean = false,
    hideMeta: Boolean = false,
    index: Int = -1,
    hearted: Boolean = false,
    onPlay: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onAddNext: (() -> Unit)? = null,
    onHeart: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
) {
    // 空间版 TrackRow：h-[60px] gap-3 px-1 hairline 下边框，当前行 rounded-xl accent-soft；
    // 封面 44 r8，歌名 t-song 15/500，副行 t-sub 13 dim，徽章 10px。
    val dark = MaterialTheme.colorScheme.background == InkBg
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(if (isCurrent) 12.dp else 0.dp))
            .background(
                if (isCurrent) accent.copy(alpha = if (dark) 0.15f else 0.10f)
                else Color.Transparent
            )
            .clickable { onPlay() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(track.cover, Modifier.size(44.dp), cornerDp = 8)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    track.title,
                    fontSize = 15.sp, lineHeight = 20.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        isCurrent -> accent
                        !track.playable -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.source != Source.NETEASE && track.source != Source.LOCAL) {
                    Spacer(Modifier.width(8.dp)); SourceBadge(track.source)
                }
                if (track.fee == 1 && track.playable && track.source == Source.NETEASE) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "VIP", color = accent, fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 16.sp,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp))
                            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp),
                    )
                }
                if (!track.playable) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "不可播", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 6.dp),
                    )
                }
            }
            Text(
                listOf(track.artist, track.album).filter { it.isNotEmpty() }
                    .joinToString(" · ") +
                    if (!track.playable && track.reason.isNotEmpty()) " · ${track.reason}" else "",
                fontSize = 13.sp, lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (!hideMeta && track.durationSec > 0 && onHeart == null && onMenu == null) {
            Spacer(Modifier.width(8.dp))
            Text(
                fmtTime(track.durationSec.toLong()), fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onHeart != null) {
            IconButton(onClick = onHeart, modifier = Modifier.size(width = 40.dp, height = 44.dp)) {
                Icon(
                    if (hearted) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (hearted) "取消红心" else "红心",
                    tint = if (hearted) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        if (onMenu != null) {
            IconButton(onClick = onMenu, modifier = Modifier.size(width = 40.dp, height = 44.dp)) {
                Icon(
                    Icons.Filled.MoreHoriz, contentDescription = "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (onAddNext != null && track.playable && onMenu == null) {
            IconButton(onClick = onAddNext, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.PlaylistAdd, contentDescription = "下一首播放",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (onDownload != null && track.source != Source.LOCAL && onMenu == null) {
            when {
                downloadProgress != null -> Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { if (downloadProgress < 0) 0f else downloadProgress },
                        modifier = Modifier.size(20.dp), color = accent, strokeWidth = 2.dp,
                    )
                }
                isDownloaded -> Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "已下载", tint = accent, modifier = Modifier.size(20.dp))
                }
                track.playable -> IconButton(onClick = onDownload, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Download, contentDescription = "下载离线听",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
    // hairline
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(1.dp)
            .background(
                if (dark) Color.White.copy(alpha = 0.065f)
                else Color(0xFF17181C).copy(alpha = 0.07f)
            )
    )
}

/**
 * 黑胶唱片（首页 hero 与播放页共用）：唱片纹路 + 中心封面转动，
 * 唱针播放时落下、暂停时抬起，背后呼吸光晕（封面取色，默认玫红）。
 */
@Composable
fun Vinyl(
    coverModel: Any?,
    playing: Boolean,
    modifier: Modifier = Modifier,
    glowColor: Color = Rose,
) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        if (playing) {
            while (true) {
                rotation.animateTo(
                    rotation.value + 360f,
                    animationSpec = tween(16_000, easing = LinearEasing),
                )
            }
        }
    }
    // 呼吸光晕：播放时呼吸，暂停时静止微光
    val transition = rememberInfiniteTransition(label = "vinyl-glow")
    val breath by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )
    val glowAlpha = if (playing) 0.34f * breath else 0.16f
    // 唱针角度：播放落针，暂停抬起
    val armAngle by animateFloatAsState(
        targetValue = if (playing) 0f else -26f,
        animationSpec = tween(650),
        label = "tonearm",
    )

    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        // 呼吸光晕
        Box(
            Modifier
                .fillMaxSize(1.04f)
                .background(
                    Brush.radialGradient(
                        listOf(glowColor.copy(alpha = glowAlpha), Color.Transparent),
                    ),
                    CircleShape,
                )
        )
        // 唱片本体
        Box(
            Modifier
                .fillMaxSize(0.94f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF17181C), Color(0xFF101116)),
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                .graphicsLayer { rotationZ = rotation.value % 360f },
            contentAlignment = Alignment.Center,
        ) {
            listOf(0.92f, 0.82f, 0.72f).forEach { f ->
                Box(
                    Modifier.fillMaxSize(f).clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.07f), CircleShape)
                )
            }
            Box(
                Modifier.fillMaxSize(0.62f).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val hasCover = coverModel is File ||
                    (coverModel as? String)?.isNotEmpty() == true
                if (hasCover) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Filled.AcUnit,
                        contentDescription = null,
                        tint = Rose,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            Box(
                Modifier.size(14.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .border(2.dp, Rose, CircleShape)
            )
        }
        // 唱针：右上支点，针臂落到唱片纹路上
        Canvas(Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.88f, size.height * 0.10f)
            val needle = Offset(size.width * 0.68f, size.height * 0.34f)
            withTransform({ rotate(armAngle, pivot) }) {
                drawLine(
                    color = Color(0xFFD8CBD6),
                    start = pivot,
                    end = needle,
                    strokeWidth = size.minDimension * 0.016f,
                    cap = StrokeCap.Round,
                )
                // 针头
                drawCircle(
                    color = Rose,
                    radius = size.minDimension * 0.022f,
                    center = needle,
                )
            }
            // 支点座
            drawCircle(
                color = Color(0xFF2A2030),
                radius = size.minDimension * 0.045f,
                center = pivot,
            )
            drawCircle(
                color = Rose,
                radius = size.minDimension * 0.045f,
                center = pivot,
                style = Stroke(width = size.minDimension * 0.008f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = size.minDimension * 0.014f,
                center = pivot,
            )
        }
    }
}

/**
 * 细雪 + 暖光氛围层（可关）：少量细雪点缓落 + 暖橙/玫红柔光点缓慢漂移，
 * 对齐空间版参考图（浅底上是淡淡的雪点与暖光）。不拦截触摸。
 */
@Composable
fun SnowOverlay(enabled: Boolean, modifier: Modifier = Modifier) {
    if (!enabled) return
    data class Flake(var x: Float, var y: Float, val r: Float, val speed: Float, var phase: Float)
    data class Glow(var x: Float, var y: Float, val r: Float, val warm: Boolean, var phase: Float)
    val flakes = remember {
        List(56) {
            Flake(
                Random.nextFloat(), Random.nextFloat(),
                1.2f + Random.nextFloat() * 2.4f,
                0.010f + Random.nextFloat() * 0.026f,
                Random.nextFloat() * 6.28f,
            )
        }
    }
    val glows = remember {
        List(14) { i ->
            Glow(
                Random.nextFloat(), Random.nextFloat(),
                5f + Random.nextFloat() * 13f,
                warm = true,
                phase = Random.nextFloat() * 6.28f,
            )
        }
    }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withInfiniteAnimationFrameMillis { ms ->
                if (last != 0L) {
                    val dt = (ms - last) / 1000f
                    flakes.forEach { f ->
                        f.y += f.speed * dt * 3f
                        f.phase += dt
                        f.x += sin(f.phase) * 0.0006f
                        if (f.y > 1.02f) { f.y = -0.02f; f.x = Random.nextFloat() }
                    }
                    glows.forEach { g ->
                        g.phase += dt * 0.35f
                        g.y -= dt * 0.004f
                        g.x += sin(g.phase) * 0.00035f
                        if (g.y < -0.04f) { g.y = 1.04f; g.x = Random.nextFloat() }
                    }
                }
                last = ms
                frame = ms
            }
        }
    }
    val dark = MaterialTheme.colorScheme.background == InkBg
    val flakeColor = if (dark) Color.White.copy(alpha = 0.55f)
        else Color(0xFF9FB2C9).copy(alpha = 0.45f)
    Canvas(modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") frame // 触发重绘
        glows.forEach { g ->
            val base = Color(0xFFF2B15C)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(base.copy(alpha = if (dark) 0.16f else 0.13f), Color.Transparent),
                    center = Offset(g.x * size.width, g.y * size.height),
                    radius = g.r * 2.6f,
                ),
                radius = g.r * 2.6f,
                center = Offset(g.x * size.width, g.y * size.height),
            )
            drawCircle(
                color = base.copy(alpha = if (dark) 0.35f else 0.28f),
                radius = g.r * 0.22f,
                center = Offset(g.x * size.width, g.y * size.height),
            )
        }
        flakes.forEach { f ->
            drawCircle(
                color = flakeColor,
                radius = f.r,
                center = Offset(f.x * size.width, f.y * size.height),
            )
        }
    }
}

// ---------------- 首页问候 + 双节倒计时 ----------------

/** 按时段问候词（慕容作息偏晚，深夜不说早安）。首页大标题「Hi，晚上好」用这个。 */
fun greetingWord(now: Calendar = Calendar.getInstance()): String =
    when (val h = now.get(Calendar.HOUR_OF_DAY)) {
        in 23..23, in 0..4 -> "夜深了"
        in 5..8 -> "早上好"
        in 9..11 -> "上午好"
        in 12..13 -> "中午好"
        in 14..17 -> "下午好"
        else -> "晚上好"
    }

/** 首页日期行：「12月20日 星期日 · 昵称」（未登录昵称处显示「听雪」）。 */
fun dateLine(nickname: String?, now: Calendar = Calendar.getInstance()): String {
    val week = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")
    val m = now.get(Calendar.MONTH) + 1
    val d = now.get(Calendar.DAY_OF_MONTH)
    val w = week[now.get(Calendar.DAY_OF_WEEK) - 1]
    val name = nickname?.takeIf { it.isNotEmpty() } ?: "扫码同步你的歌单"
    return "${m}月${d}日 $w · $name"
}

data class FestivalCards(
    val winterDiff: Int,
    val christmasDiff: Int,
    val showDual: Boolean,
    val winterTitle: String,
    val winterSub: String,
    val christmasTitle: String,
    val christmasSub: String,
    val todayGreeting: String? = null,
    val todaySub: String? = null,
    val countdown: String? = null,
    val showChristmasCard: Boolean = false,
)

/**
 * 节日文案照空间版 festivalInfo，冬至日期修正：2026 年冬至 12 月 22 日
 * （空间源码表里 2026 写 21 是错的，不抄）。平安夜 12/24、圣诞 12/25。
 * 倒计时只列 31 天内还没到的；12/1–25 显示圣诞歌单卡。
 */
fun festivalCards(now: Calendar = Calendar.getInstance()): FestivalCards {
    val year = now.get(Calendar.YEAR)
    val today = LocalDate.of(year, now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
    fun daysUntil(target: LocalDate) = ChronoUnit.DAYS.between(today, target).toInt()
    val solsticeDay = mapOf(
        2024 to 21, 2025 to 21, 2026 to 22, 2027 to 22, 2028 to 21, 2029 to 21, 2030 to 21,
    )[year] ?: 21
    val winter = LocalDate.of(year, 12, solsticeDay)
    val christmas = LocalDate.of(year, 12, 25)
    val winterDiff = daysUntil(winter)
    val christmasDiff = daysUntil(christmas)
    val m = now.get(Calendar.MONTH) + 1
    val d = now.get(Calendar.DAY_OF_MONTH)
    var todayGreeting: String? = null
    var todaySub: String? = null
    when {
        m == 12 && d == solsticeDay -> {
            todayGreeting = "冬至安康"; todaySub = "冬至大过年，记得吃汤圆，今晚听点暖的"
        }
        m == 12 && d == 24 -> {
            todayGreeting = "平安夜快乐"; todaySub = "苹果和歌都备好了，今晚慢慢听"
        }
        m == 12 && d == 25 -> {
            todayGreeting = "圣诞快乐"; todaySub = "Merry Christmas，今天的歌单全是圣诞味"
        }
    }
    val parts = mutableListOf<String>()
    if (winterDiff in 1..31) parts += "距冬至还有 $winterDiff 天"
    if (christmasDiff in 1..31) parts += "距圣诞还有 $christmasDiff 天"
    return FestivalCards(
        winterDiff = winterDiff,
        christmasDiff = christmasDiff,
        showDual = parts.isNotEmpty() || todayGreeting != null,
        winterTitle = when {
            winterDiff > 0 -> "距冬至还有 $winterDiff 天"
            winterDiff == 0 -> "冬至安康"
            else -> "冬至已过"
        },
        winterSub = todaySub ?: "",
        christmasTitle = when {
            christmasDiff > 0 -> "距圣诞还有 $christmasDiff 天"
            christmasDiff == 0 -> "圣诞快乐"
            else -> "圣诞已过"
        },
        christmasSub = "",
        todayGreeting = todayGreeting,
        todaySub = todaySub,
        countdown = if (todayGreeting != null) null else parts.joinToString(" · ").ifEmpty { null },
        showChristmasCard = m == 12 && d <= 25,
    )
}

// ---------------- 空间版共享小组件 ----------------

/** 顶部白色圆形按钮（汉堡 / … / 返回）：白底 + 细边 + 柔影。 */
@Composable
fun CircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 48,
    content: @Composable () -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Box(
        modifier
            .size(sizeDp.dp)
            .shadow(if (dark) 0.dp else 5.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 汉堡图标：两条粗圆线（参考图样式，不是三条）。 */
@Composable
fun HamburgerIcon() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(2) { i ->
            if (i > 0) Spacer(Modifier.height(7.dp))
            Box(
                Modifier
                    .width(20.dp).height(2.6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface)
            )
        }
    }
}

/** 「…」三点图标。 */
@Composable
fun DotsIcon() {
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        repeat(3) {
            Box(
                Modifier.size(4.5.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface)
            )
        }
    }
}

/** 圆形头像：有头像图用真图，没有用粉底雪花/人物（不用单字占位）。 */
@Composable
fun AvatarCircle(
    avatar: String,
    sizeDp: Int = 48,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Box(
        modifier
            .size(sizeDp.dp)
            .shadow(if (dark) 0.dp else 5.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(if (dark) Rose.copy(alpha = 0.18f) else PinkSoft)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (avatar.isNotEmpty()) {
            AsyncImage(
                model = if (avatar.startsWith("/")) File(avatar) else avatar,
                contentDescription = "头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // 无真头像时用听雪雪花标（不用单字/通用人物占位头像）
            SnowflakeMark(Modifier.fillMaxSize(0.88f))
        }
    }
}

/**
 * 精致雪花标（Canvas 手绘，照空间版浅色风格）：六臂雪花 + 双层枝杈 +
 * 菱形臂尖，中心白圆玫红描边 + 玫红播放三角。无雪音头像素材时的
 * 「真实头像感」标识，顶部中间与无头像兜底共用，不用单字占位。
 */
@Composable
fun SnowflakeMark(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    val arm = MaterialTheme.colorScheme.onSurface
    val branch = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f
        val mainW = r * 0.085f
        val branchW = r * 0.062f
        fun pt(angleDeg: Float, dist: Float): Offset {
            val a = Math.toRadians(angleDeg.toDouble())
            return Offset(c.x + (cos(a) * dist).toFloat(), c.y + (sin(a) * dist).toFloat())
        }
        for (i in 0 until 6) {
            val ang = -90f + i * 60f
            // 主臂（中心圆外起笔，避免压住播放三角）
            drawLine(arm, pt(ang, r * 0.30f), pt(ang, r * 0.96f), mainW, StrokeCap.Round)
            // 双层枝杈：外层长、内层短，向臂尖方向斜出
            listOf(0.52f to 0.34f, 0.74f to 0.25f).forEach { (at, len) ->
                val base = pt(ang, r * at)
                listOf(-38f, 38f).forEach { off ->
                    val tip = pt(ang + off, r * len).let {
                        Offset(base.x + it.x - c.x, base.y + it.y - c.y)
                    }
                    drawLine(branch, base, tip, branchW, StrokeCap.Round)
                }
            }
            // 菱形臂尖
            val tipC = pt(ang, r * 0.96f)
            val d = r * 0.085f
            val diamond = Path().apply {
                moveTo(tipC.x, tipC.y - d); lineTo(tipC.x + d * 0.62f, tipC.y)
                lineTo(tipC.x, tipC.y + d); lineTo(tipC.x - d * 0.62f, tipC.y)
                close()
            }
            drawPath(diamond, arm)
        }
        // 中心白圆 + 玫红描边 + 玫红播放三角
        drawCircle(if (dark) Color(0xFF0F1013) else Color(0xFFF4F4F6), radius = r * 0.34f, center = c)
        drawCircle(Rose, radius = r * 0.34f, center = c, style = Stroke(width = r * 0.045f))
        val tri = Path().apply {
            moveTo(c.x - r * 0.11f, c.y - r * 0.17f)
            lineTo(c.x - r * 0.11f, c.y + r * 0.17f)
            lineTo(c.x + r * 0.19f, c.y)
            close()
        }
        drawPath(tri, Rose, style = Stroke(width = r * 0.03f, join = StrokeJoin.Round))
        drawPath(tri, Rose)
    }
}

/** 听雪雪花小标（顶部中间）：粉白渐变圆底 + 精致雪花标 + 玫红细环。 */
@Composable
fun SnowMark(sizeDp: Int = 48, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Box(
        modifier
            .size(sizeDp.dp)
            .shadow(if (dark) 0.dp else 5.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    if (dark) listOf(Color(0xFF3A2438), Color(0xFF241A26))
                    else listOf(Color.White, PinkSoft),
                )
            )
            .border(1.dp, Rose.copy(alpha = if (dark) 0.45f else 0.30f), CircleShape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        SnowflakeMark(Modifier.fillMaxSize(0.90f))
    }
}

/**
 * 毛玻璃底（迷你播放条 / Tab 胶囊共用，照空间版悬浮条）：
 * 半透明纵向渐变 + 顶部高光边。真 backdrop 模糊在 Compose 无现成 API，
 * 迷你条另叠一层模糊封面作色晕（API 31+ RenderEffect，低版本自动回退
 * 为半透明底，不崩）；Tab 用同款半透明渐变保证观感一致、文字可读。
 */
@Composable
fun frostedGlassModifier(shape: RoundedCornerShape): Modifier {
    val dark = MaterialTheme.colorScheme.background == InkBg
    val surface = MaterialTheme.colorScheme.surface
    val top = if (dark) Color(0xFF181A1F).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)
    val bottom = top
    val edge = if (dark) Color.White.copy(alpha = 0.10f) else Color(0xFF17181C).copy(alpha = 0.10f)
    return Modifier
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .border(1.dp, edge, shape)
}

/**
 * 大圆角搜索框（空间版）：白胶囊 + 放大镜 + 无边框输入。
 * 首页与搜索页共用；trailing 可放玫红圆形搜索键。
 */
@Composable
fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    val focusRequester = remember { FocusRequester() }
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable { focusRequester.requestFocus() }
            .shadow(if (dark) 0.dp else 6.dp, RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(start = 16.dp, end = if (trailing != null) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(Rose),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** 页面大标题行（搜索/歌单/收藏/设置统一）：标题 + 副文案 + 右侧头像。 */
@Composable
fun PageHeader(title: String, subtitle: String, avatar: String, onAvatar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 28.sp, lineHeight = 33.6.sp, fontWeight = FontWeight(750))
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle, fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AvatarCircle(avatar, sizeDp = 46, onClick = onAvatar)
    }
}
