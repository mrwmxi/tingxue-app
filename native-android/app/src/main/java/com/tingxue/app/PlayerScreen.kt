package com.tingxue.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import android.app.Activity
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * 全屏播放页（1.0.10 按空间版 App.tsx 播放页数值重排，与全 App 同一套
 * 令牌/玻璃面）：顶栏 px-3 玻璃钮 +「正在播放」；封面 min(80vw,342)
 * 在剩余空间居中，标题块 pt-3 歌名 22 extrabold 单行、歌手 15 + 专辑；
 * 歌词预览条 r20 半透明融合底（1.0.11）当前行 17 bold 最多两行/翻译 13、逐字只变字色；
 * 控制台 px-6：细进度条（轨 5、白钮 16 玫红描边，照空间版 seek-lg）、
 * 时间 12（右为剩余时长）、控制组居中紧凑（模式/队列 44、上下首 48、
 * 播放 64 渐变）、底部动作等分（图标 20 + 标签 11）。
 * 背景封面氛围 wash + veil 渐变延伸到状态栏/导航栏后（沉浸式），
 * 状态栏图标按顶部实际背景亮度切换深浅。
 */

/**
 * 1.0.12 崩溃修复：此前 PlayerScreen 开头 `state.current ?: return`
 * 提前 return，后面一串 remember/collectAsState 只在有当前曲目时
 * 才组合；播放中当前曲目变 null（清空队列/停止）或反之时，同一
 * 组合位置的 group/槽位结构突变，旧版 Compose runtime 在
 * recompose 时 Stack.pop 栈失衡崩溃（Index -1 out of bounds）。
 * 现在外层只做空判断、内容层 track 非空且 remember 无条件执行，
 * 分支结构对称，不再提前 return。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    state: PlaybackUiState,
    likedIds: Set<Long>,
    collectionKeys: Set<String> = emptySet(),
    profile: Profile? = null,
    vinyl: Boolean = true,
    glow: Boolean = true,
    fx: Boolean = true,
    br: Int = 320000,
    onBrChange: (Int) -> Unit = {},
    initialLyrics: Boolean = false,
    onClose: () -> Unit,
    onLike: (Track) -> Unit,
    onToast: (String) -> Unit,
    onComments: (Track) -> Unit = {},
    onSimilar: (Track) -> Unit = {},
    onArtist: (Long) -> Unit = {},
    onMv: (Track) -> Unit = {},
) {
    val track = state.current
    if (track != null) {
        PlayerScreenContent(
            state = state, track = track, likedIds = likedIds,
            collectionKeys = collectionKeys, profile = profile,
            vinyl = vinyl, glow = glow, fx = fx, br = br, onBrChange = onBrChange,
            initialLyrics = initialLyrics, onClose = onClose, onLike = onLike,
            onToast = onToast, onComments = onComments, onSimilar = onSimilar,
            onArtist = onArtist, onMv = onMv,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerScreenContent(
    state: PlaybackUiState,
    track: Track,
    likedIds: Set<Long>,
    collectionKeys: Set<String> = emptySet(),
    profile: Profile? = null,
    vinyl: Boolean = true,
    glow: Boolean = true,
    fx: Boolean = true,
    br: Int = 320000,
    onBrChange: (Int) -> Unit = {},
    initialLyrics: Boolean = false,
    onClose: () -> Unit,
    onLike: (Track) -> Unit,
    onToast: (String) -> Unit,
    onComments: (Track) -> Unit = {},
    onSimilar: (Track) -> Unit = {},
    onArtist: (Long) -> Unit = {},
    onMv: (Track) -> Unit = {},
) {
    var showLyrics by remember { mutableStateOf(initialLyrics) }
    // 海报生成中防重复点击（1.0.14）；remember 无条件前置
    var posterBusy by remember { mutableStateOf(false) }
    val posterScope = rememberCoroutineScope()
    val posterContext = LocalContext.current
    var showQueue by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showTrans by remember { mutableStateOf(true) }
    // 1.0.16：大字歌词（持久化）/ 歌曲信息弹窗 / 节日彩蛋判定
    var bigLyrics by remember { mutableStateOf(Store.bigLyrics) }
    var showInfo by remember { mutableStateOf(false) }
    val festival = remember { festivalGreetingToday() }
    val downloads by Downloads.entries.collectAsState()
    val progress by Downloads.progress.collectAsState()
    val isDownloaded = downloads.any { it.track.key == track.key }
    val coverModel: Any = downloads.firstOrNull { it.track.key == track.key }
        ?.coverFile?.takeIf { it.isNotEmpty() }?.let { File(it) } ?: track.cover

    var lyricLines by remember(track.key) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsLoaded by remember(track.key) { mutableStateOf(false) }
    var lyricsError by remember(track.key) { mutableStateOf("") }
    var reloadTick by remember { mutableStateOf(0) }
    LaunchedEffect(track.key, reloadTick) {
        lyricsLoaded = false; lyricsError = ""
        try {
            val local = Downloads.localLyrics(track)
            val raw = local ?: Api.fetchLyrics(track)
            lyricLines = raw?.let { LyricsParser.parse(it.yrc, it.lrc, it.tlyric) } ?: emptyList()
        } catch (e: Exception) {
            lyricLines = emptyList()
            lyricsError = e.message ?: "歌词加载失败"
        }
        lyricsLoaded = true
    }
    val hasTrans = lyricLines.any { it.trans.isNotBlank() }
    val positionSec = state.positionMs / 1000f
    val currentIdx = LyricsParser.currentIndex(lyricLines, positionSec)
    val accent = MaterialTheme.colorScheme.primary
    val dark = txDark()
    val bg = MaterialTheme.colorScheme.background
    val coverColor = rememberCoverColor(coverModel)
    val hearted = if (profile != null && track.source == Source.NETEASE)
        likedIds.contains(track.sid.toLongOrNull() ?: -1L)
    else collectionKeys.contains(track.key)

    // 状态栏图标随顶部背景（氛围 wash + veil 混合色）亮度切换；
    // 导航栏处背景已渐变回主题底色，按主题。离开播放页恢复主题设置。
    val view = LocalView.current
    val ambientAlpha = if (dark) 0.52f else 0.44f
    val topColor = if (glow && (track.cover.isNotEmpty() || coverModel is File))
        lerp(lerp(bg, coverColor, ambientAlpha), if (dark) InkBg else BgLight, 0.36f)
    else bg
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = topColor.luminance() > 0.45f
        controller.isAppearanceLightNavigationBars = !dark
    }
    DisposableEffect(dark) {
        onDispose {
            val window = (view.context as? Activity)?.window ?: return@onDispose
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        if (glow && (track.cover.isNotEmpty() || coverModel is File)) {
            AsyncImage(
                model = coverModel, contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(60.dp).alpha(ambientAlpha),
            )
            // veil 渐变照空间版：顶部压一层主题色、中段透出氛围、
            // 底部渐变回底色，背景与状态栏/导航栏融为一体
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to (if (dark) InkBg else BgLight).copy(alpha = if (dark) 0.34f else 0.36f),
                        0.30f to Color.Transparent,
                        0.52f to Color.Transparent,
                        0.82f to bg.copy(alpha = 0.72f),
                        1f to bg,
                    )
                )
            )
        }

        // 1.0.16 炫彩：封面取色流动背景（设置可关，低帧节流）
        FlowingCoverBackground(
            enabled = fx, coverColor = coverColor, dark = dark,
            modifier = Modifier.fillMaxSize(),
        )
        // 节日彩蛋：节日当天飘纸屑（fx 关则不飘）
        if (festival != null) {
            FestivalConfetti(enabled = fx, modifier = Modifier.fillMaxSize())
        }

        Column(Modifier.fillMaxSize()) {
            // 顶栏（空间版 px-3，安全区下 12，玻璃钮 44）
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).then(playerGlass(CircleShape))
                        .pressClickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "收起",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Tx.iconMain))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "正在播放", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 2.6.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        track.source.label + " · " + when (br) {
                            128000 -> "128k"; 192000 -> "192k"
                            999000 -> "无损"; else -> "320k"
                        },
                        fontSize = 11.sp, lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    )
                    if (festival != null) {
                        Text(
                            festival, fontSize = 11.sp, lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold, color = accent,
                            modifier = Modifier.padding(top = 3.dp)
                                .clip(Tx.pillShape).background(txAccentSoft())
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                }
                Row(
                    Modifier.height(44.dp).then(playerGlass(Tx.pillShape))
                        .pressClickable { showLyrics = !showLyrics }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Lyrics,
                        contentDescription = if (showLyrics) "回封面" else "看歌词",
                        tint = if (showLyrics) accent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "词", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (showLyrics) accent else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (showLyrics) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(track.cover, Modifier.size(44.dp), cornerDp = 10)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, fontSize = 17.sp, lineHeight = 21.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text(track.artist, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.height(36.dp).then(playerGlass(Tx.pillShape))
                                .pressClickable {
                                    bigLyrics = !bigLyrics
                                    Store.bigLyrics = bigLyrics
                                    onToast(if (bigLyrics) "大字歌词开" else "大字歌词关")
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "大字", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = if (bigLyrics) accent
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (hasTrans) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.height(36.dp).then(playerGlass(Tx.pillShape))
                                    .pressClickable { showTrans = !showTrans }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "译", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    color = if (showTrans) accent
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        // 歌词页粒子飘雪（fx 可关，~15fps 节流，不挡触摸）
                        LyricsSnowParticles(
                            enabled = fx, dark = dark,
                            modifier = Modifier.fillMaxSize(),
                        )
                        LyricsView(
                            lines = lyricLines, loaded = lyricsLoaded, error = lyricsError,
                            track = track, positionSec = positionSec, showTrans = showTrans,
                            big = bigLyrics,
                            onSeek = { PlayerController.seekTo((it * 1000).toLong()) },
                            onRetry = { reloadTick++ },
                        )
                    }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
                    // 封面区：剩余空间居中，边长 min(80vw, 342, 区高)
                    BoxWithConstraints(
                        Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val screenW = LocalConfiguration.current.screenWidthDp.dp
                        val side = minOf(screenW * 0.80f, 342.dp, maxHeight, maxWidth)
                        Box(
                            Modifier.size(side).pressClickable(scale = 0.98f) { showLyrics = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (vinyl) {
                                Vinyl(
                                    coverModel, state.isPlaying, Modifier.fillMaxSize(),
                                    glowColor = if (glow) coverColor else Color.Transparent,
                                )
                            } else {
                                CoverImage(
                                    track.cover,
                                    Modifier.fillMaxSize().aspectRatio(1f)
                                        .shadow(
                                            if (dark) Tx.shadowCoverDark else Tx.shadowCoverLight,
                                            RoundedCornerShape(28.dp), clip = false,
                                        ),
                                    cornerDp = 28,
                                )
                            }
                        }
                    }
                    // 标题块 pt-3：歌名 / 歌手·专辑 / 红心玻璃钮
                    Row(
                        Modifier.padding(top = 12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title, fontSize = 22.sp, lineHeight = 27.sp,
                                fontWeight = FontWeight.ExtraBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                Modifier.padding(top = 4.dp)
                                    .pressClickable(enabled = track.artistId > 0) {
                                        onArtist(track.artistId)
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    track.artist +
                                        if (track.album.isNotEmpty()) " · ${track.album}" else "",
                                    fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (track.artistId > 0) {
                                    Icon(
                                        Icons.Filled.ChevronRight, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            Modifier.size(44.dp).then(playerGlass(CircleShape))
                                .pressClickable { onLike(track) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (hearted) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (hearted) "取消红心" else "红心",
                                tint = if (hearted) accent
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Tx.iconBtn),
                            )
                        }
                    }
                    // 歌词预览条（1.0.11 照空间版 lyricPreview 重做）：
                    // 与氛围背景融合的半透明玻璃（浅色白 .30 / 深色
                    // 白 .06、极淡描边、无投影无实白底——此前
                    // playerGlass 白 .52 + shadow 在真机上显成突兀
                    // 白条、文字后露硬白块）；当前行逐字只变文字
                    // 颜色（唱完 accent / 正在唱 accent 压透 / 未唱
                    // 压暗，照空间版 renderWords，span 不加任何
                    // 背景）；当前行最多两行换行、英文不再行尾硬
                    // 截，翻译/下一行一行省略，列高固定 66dp 切行
                    // 不跳高；展开入口独立 48dp 柔色块，与歌词列
                    // 留 14dp，不再挤在行尾。
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (dark) Color.White.copy(alpha = 0.06f)
                                else Color.White.copy(alpha = 0.30f)
                            )
                            .border(
                                0.5.dp,
                                if (dark) Color.White.copy(alpha = 0.10f)
                                else InkLight.copy(alpha = 0.07f),
                                RoundedCornerShape(20.dp),
                            )
                            .pressClickable { showLyrics = true }
                            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f).heightIn(min = 66.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            val cur = lyricLines.getOrNull(currentIdx)
                            val next = lyricLines.getOrNull(currentIdx + 1)
                            val noLyric = lyricsLoaded && lyricLines.isEmpty()
                            val ink = MaterialTheme.colorScheme.onSurface
                            val headline = if (cur?.words != null) {
                                buildAnnotatedString {
                                    cur.words.forEach { w ->
                                        val color = when {
                                            positionSec >= w.startSec + w.durSec -> accent
                                            positionSec >= w.startSec ->
                                                accent.copy(alpha = 0.65f)
                                            else -> ink.copy(alpha = 0.38f)
                                        }
                                        withStyle(SpanStyle(color = color)) { append(w.text) }
                                    }
                                }
                            } else {
                                buildAnnotatedString {
                                    append(
                                        cur?.text ?: when {
                                            !lyricsLoaded -> "歌词加载中…"
                                            lyricsError.isNotEmpty() -> "歌词拉取失败"
                                            track.source == Source.LOCAL -> "本地音乐没有在线歌词"
                                            currentIdx < 0 && lyricLines.isNotEmpty() -> "前奏中…"
                                            else -> "纯音乐，请欣赏"
                                        }
                                    )
                                }
                            }
                            Text(
                                headline,
                                fontSize = when {
                                    bigLyrics && cur != null -> 20.sp
                                    cur != null -> 17.sp
                                    else -> 16.sp
                                },
                                lineHeight = if (bigLyrics) 27.sp else 23.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = if (cur != null) ink
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                (if (showTrans) cur?.trans?.takeIf { it.isNotBlank() } else null)
                                    ?: next?.text
                                    ?: if (noLyric) "没有词，也一样好听" else " ",
                                fontSize = 13.sp, lineHeight = 17.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                    .copy(alpha = 0.9f),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(
                            Modifier.width(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    accent.copy(alpha = if (dark) 0.14f else 0.08f)
                                )
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowUp, contentDescription = "打开歌词页",
                                tint = accent, modifier = Modifier.size(18.dp),
                            )
                            Text(
                                "歌词", fontSize = 11.sp, lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold, color = accent,
                            )
                        }
                    }
                }
            }

            // 控制台（空间版 px-6 pb-3，导航栏 inset 之上）
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 12.dp)
            ) {
                // 频谱律动条（fx 可关；律动动画非真实频谱，见 Fx.kt 注）
                SpectrumBars(
                    enabled = fx, playing = state.isPlaying, color = accent,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                )
                var scrubbing by remember { mutableStateOf<Float?>(null) }
                val duration = state.durationMs.coerceAtLeast(1)
                val fraction = scrubbing
                    ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                Slider(
                    value = fraction,
                    onValueChange = { scrubbing = it },
                    onValueChangeFinished = {
                        scrubbing?.let { PlayerController.seekTo((it * duration).toLong()) }
                        scrubbing = null
                    },
                    modifier = Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 5.dp),
                    thumb = {
                        Box(
                            Modifier.size(if (scrubbing != null) 20.dp else 16.dp)
                                .shadow(2.dp, CircleShape, clip = false)
                                .clip(CircleShape).background(Color.White)
                                .border(2.dp, accent, CircleShape)
                        )
                    },
                    track = {
                        Box(
                            Modifier.fillMaxWidth().height(5.dp).clip(Tx.pillShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
                        ) {
                            Box(
                                Modifier.fillMaxHeight().fillMaxWidth(fraction)
                                    .clip(Tx.pillShape)
                                    .background(
                                        Brush.horizontalGradient(listOf(accent, RoseStrong))
                                    )
                            )
                        }
                    },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmtTime(state.positionMs / 1000), fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "-" + fmtTime(((duration - state.positionMs).coerceAtLeast(0)) / 1000),
                        fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 控制组居中紧凑：模式44 上一首48 播放64(mx-6) 下一首48 队列44
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TxIconButton(
                        onClick = {
                            val nextMode = state.mode.next()
                            PlayerController.setMode(nextMode)
                            onToast(nextMode.label)
                        },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            when (state.mode) {
                                PlayMode.SEQUENCE -> Icons.Filled.Repeat
                                PlayMode.SHUFFLE -> Icons.Filled.Shuffle
                                PlayMode.REPEAT_ONE -> Icons.Filled.RepeatOne
                            },
                            contentDescription = state.mode.label,
                            tint = if (state.mode == PlayMode.SEQUENCE)
                                MaterialTheme.colorScheme.onSurfaceVariant else accent,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    TxIconButton(onClick = { PlayerController.previous() },
                        modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(64.dp)
                            .shadow(
                                10.dp, CircleShape, clip = false,
                                ambientColor = accent.copy(alpha = 0.45f),
                                spotColor = accent.copy(alpha = 0.55f),
                            )
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(RoseStrong, accent))
                            )
                            .pressClickable(scale = 0.93f) { PlayerController.toggle() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.loading) {
                            CircularProgressIndicator(color = Color.White,
                                modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        } else {
                            Icon(
                                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (state.isPlaying) "暂停" else "播放",
                                tint = Color.White, modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    TxIconButton(onClick = { PlayerController.next() },
                        modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "下一首",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Box {
                        TxIconButton(onClick = { showQueue = true },
                            modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Tx.iconBar))
                        }
                        if (state.queue.size > 1) {
                            Text(
                                if (state.queue.size > 999) "999+" else "${state.queue.size}",
                                fontSize = 9.sp, lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold, color = Color.White,
                                modifier = Modifier.align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = 2.dp)
                                    .clip(Tx.pillShape).background(accent)
                                    .padding(horizontal = 4.dp),
                            )
                        }
                    }
                }

                // 底部动作等分：评论 / 相似 / MV / 海报 / 更多
                // 海报常驻（非网易云也显示，同 iOS）；最多五等分不挤
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (track.source == Source.NETEASE) {
                        PlayerAction("评论", Icons.Outlined.Comment, Modifier.weight(1f)) {
                            onComments(track)
                        }
                        PlayerAction("相似", Icons.Filled.Shuffle, Modifier.weight(1f)) {
                            onSimilar(track)
                        }
                        if (track.mvId > 0) {
                            PlayerAction("MV", Icons.Outlined.SmartDisplay, Modifier.weight(1f)) {
                                onMv(track)
                            }
                        }
                    }
                    PlayerAction(
                        if (posterBusy) "生成中" else "海报",
                        Icons.Outlined.Image, Modifier.weight(1f),
                        enabled = !posterBusy,
                    ) {
                        posterBusy = true
                        val linesSnapshot = lyricLines
                        val idxSnapshot = currentIdx
                        posterScope.launch {
                            try {
                                onToast(saveLyricPoster(
                                    posterContext, track, coverModel,
                                    linesSnapshot, idxSnapshot,
                                ))
                            } catch (e: Exception) {
                                onToast("海报生成失败：${e.message ?: "请重试"}")
                            }
                            posterBusy = false
                        }
                    }
                    PlayerAction("更多", Icons.Filled.QueueMusic, Modifier.weight(1f)) {
                        showMore = true
                    }
                }
            }
        }
    }

    if (showQueue) QueueSheet(state = state, onDismiss = { showQueue = false })
    if (showMore) {
        PlayerMoreSheet(
            state = state, track = track, br = br,
            isDownloaded = isDownloaded, downloadProgress = progress[track.key],
            bigLyrics = bigLyrics,
            onBigLyricsChange = {
                bigLyrics = it; Store.bigLyrics = it
                onToast(if (it) "大字歌词开" else "大字歌词关")
            },
            onSongInfo = { showMore = false; showInfo = true },
            onBrChange = onBrChange, onToast = onToast,
            onDismiss = { showMore = false },
        )
    }
    if (showInfo) {
        SongInfoDialog(track = track, br = br, onDismiss = { showInfo = false })
    }
}

/** 播放页玻璃面（空间版 player-glass）：半透明底 + 极淡描边 + 柔影。 */
@Composable
private fun playerGlass(shape: RoundedCornerShape): Modifier {
    val dark = txDark()
    return Modifier
        .shadow(2.dp, shape, clip = false)
        .clip(shape)
        .background(if (dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.52f))
        .border(
            0.5.dp,
            if (dark) Color.White.copy(alpha = 0.12f) else InkLight.copy(alpha = 0.09f),
            shape,
        )
}

@Composable
private fun PlayerAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clip(RoundedCornerShape(14.dp))
            .alpha(if (enabled) 1f else 0.45f)
            .pressClickable(enabled = enabled) { onClick() }
            .padding(vertical = 4.dp),
    ) {
        Icon(icon, contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Tx.iconBtn))
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 11.sp, lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerMoreSheet(
    state: PlaybackUiState,
    track: Track,
    br: Int,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    bigLyrics: Boolean = false,
    onBigLyricsChange: (Boolean) -> Unit = {},
    onSongInfo: () -> Unit = {},
    onBrChange: (Int) -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 均衡器选中态本地镜像（服务状态回来前先亮起；remember 无条件前置）
    var eqSelected by remember { mutableStateOf(Store.eqPreset) }
    // 睡眠定时剩余（1.0.20）：每秒刷新，remember/effect 无条件前置
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.sleepEndMs) {
        nowMs = System.currentTimeMillis()
        while (state.sleepEndMs > System.currentTimeMillis()) {
            delay(1000)
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = Tx.radiusLarge, topEnd = Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("倍速", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            // chip 总宽超窄屏，横向滚动防挤压截断（1.0.10）
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { r ->
                    val selected = kotlin.math.abs(state.rate - r) < 0.01f
                    Box(
                        Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else txFill()
                            )
                            .then(if (selected) Modifier else Modifier.border(0.5.dp, txBorder(), Tx.pillShape))
                            .pressClickable {
                                PlayerController.setRate(r)
                                onToast("倍速 ${r}x")
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${r}x", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            color = if (selected) Color.White
                                else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("睡眠定时", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                val sleepRemainSec = (state.sleepEndMs - nowMs + 999) / 1000
                val sleepStatus = when {
                    state.sleepAfterTrack -> "播完这首就停"
                    sleepRemainSec > 0 ->
                        "还剩 ${sleepRemainSec / 60}:${"%02d".format(sleepRemainSec % 60)}"
                    else -> ""
                }
                if (sleepStatus.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    Text(sleepStatus, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f, fill = false).clip(Tx.pillShape)
                            .background(txAccentSoft())
                            .padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                val options = listOf(0 to "关", -1 to "播完这首", 15 to "15 分",
                    30 to "30 分", 45 to "45 分", 60 to "60 分")
                options.forEach { (mins, label) ->
                    val selected = when (mins) {
                        0 -> state.sleepEndMs == 0L && !state.sleepAfterTrack
                        -1 -> state.sleepAfterTrack
                        else -> false
                    }
                    Box(
                        Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                            .background(
                                if (selected && (mins == 0 || mins == -1))
                                    MaterialTheme.colorScheme.primary
                                else txFill()
                            )
                            .then(if (selected) Modifier else Modifier.border(0.5.dp, txBorder(), Tx.pillShape))
                            .pressClickable {
                                PlayerController.setSleep(mins)
                                onToast(
                                    when (mins) {
                                        0 -> "睡眠定时已关"
                                        -1 -> "播完这首就停"
                                        else -> "$mins 分钟后停止播放"
                                    }
                                )
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            color = if (selected && (mins == 0 || mins == -1)) Color.White
                                else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("播放音质", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            listOf(
                128000 to "标准 128k", 192000 to "较高 192k",
                320000 to "极高 320k", 999000 to "无损（账号支持时）",
            ).forEach { (value, label) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .pressRowClickable { onBrChange(value) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f))
                    if (br == value) {
                        Icon(Icons.Filled.Check, contentDescription = "已选",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(Tx.iconBtn))
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("均衡器", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            EqPresetChips(
                selectedId = eqSelected,
                status = state.eqStatus,
            ) { preset ->
                eqSelected = preset.id
                Store.eqPreset = preset.id
                PlayerController.setEqPreset(preset.id)
                onToast("均衡器：${preset.label}")
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("大字歌词", fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("歌词页字号放大，离远也看得清", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TxSwitch(checked = bigLyrics, onCheckedChange = onBigLyricsChange)
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .pressRowClickable { onSongInfo() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("歌曲信息", fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f))
                Icon(Icons.Filled.ChevronRight, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (track.source != Source.LOCAL) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .pressRowClickable(enabled = !isDownloaded && downloadProgress == null) {
                            Downloads.download(track); onDismiss()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null,
                        tint = if (isDownloaded) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Tx.iconBar))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        when {
                            downloadProgress != null -> "下载中…"
                            isDownloaded -> "已下载"
                            else -> "下载到本机"
                        },
                        fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsView(
    lines: List<LyricLine>,
    loaded: Boolean,
    error: String,
    track: Track,
    positionSec: Float,
    showTrans: Boolean,
    big: Boolean = false,
    onSeek: (Float) -> Unit,
    onRetry: () -> Unit,
) {
    val listState = rememberLazyListState()
    val current = LyricsParser.currentIndex(lines, positionSec)
    // 1.0.12 歌词拖动手感：此前 holdUntil 只在拖动开始时设一次
    // +2.5s，拖久了自动居中动画会跟手指抢滚动（卡顿/跳动/回弹
    // 奇怪）；且回位 effect 捕获旧 current。改：snapshotFlow 持续
    // 跟踪拖动状态，拖动期间 hold 无限延长、绝不自动滚；停手
    // 2.5s 后才平滑回位到当前行（照空间版手动不抢、停手回位）。
    var holdUntil by remember { mutableLongStateOf(0L) }
    val currentState = rememberUpdatedState(current)
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            holdUntil = if (scrolling) Long.MAX_VALUE
                else System.currentTimeMillis() + 2500
        }
    }
    LaunchedEffect(current) {
        if (current >= 0 && !listState.isScrollInProgress &&
            System.currentTimeMillis() > holdUntil
        ) {
            val viewport = listState.layoutInfo.viewportSize.height
            if (viewport > 0) listState.animateScrollToItem(current, scrollOffset = -viewport / 3)
        }
    }
    LaunchedEffect(holdUntil) {
        val until = holdUntil
        if (until in 1 until Long.MAX_VALUE) {
            delay((until - System.currentTimeMillis()).coerceAtLeast(0))
            val cur = currentState.value
            if (cur >= 0 && !listState.isScrollInProgress &&
                System.currentTimeMillis() >= holdUntil
            ) {
                val viewport = listState.layoutInfo.viewportSize.height
                if (viewport > 0) listState.animateScrollToItem(cur, scrollOffset = -viewport / 3)
            }
        }
    }
    if (lines.isEmpty()) {
        Column(
            Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                !loaded -> {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text("歌词加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error.isNotEmpty() -> {
                    Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text("重试", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.pressClickable { onRetry() }.padding(8.dp))
                }
                else -> {
                    Text(
                        when (track.source) {
                            Source.LOCAL -> "本地音乐没有在线歌词"
                            Source.NETEASE -> "这首歌没有歌词"
                            else -> "${track.source.label}这首没有歌词"
                        },
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("没有词，也一样好听",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    } else {
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        item { Spacer(Modifier.height(120.dp)) }
        itemsIndexed(lines) { i, line ->
            val isCurrent = i == current
            val accent = MaterialTheme.colorScheme.primary
            val text = if (isCurrent && line.words != null) {
                buildAnnotatedString {
                    line.words.forEach { w ->
                        val sung = positionSec >= w.startSec
                        withStyle(
                            SpanStyle(
                                color = if (sung) accent
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                fontWeight = FontWeight.Bold,
                            )
                        ) { append(w.text) }
                    }
                }
            } else buildAnnotatedString { append(line.text) }
            Column(
                Modifier.fillMaxWidth().pressRowClickable { onSeek(line.startSec) }
                    .padding(horizontal = 8.dp, vertical = if (big) 14.dp else 10.dp)
            ) {
                Text(
                    text,
                    fontSize = if (big) 30.sp else 21.sp,
                    lineHeight = if (big) 41.sp else 29.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (kotlin.math.abs(i - current) <= 1) 0.85f else 0.55f
                        ),
                )
                if (showTrans && line.trans.isNotBlank()) {
                    Text(
                        line.trans,
                        fontSize = if (big) 17.sp else 14.sp,
                        lineHeight = if (big) 24.sp else 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(160.dp)) }
    }
}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(state: PlaybackUiState, onDismiss: () -> Unit) {
    // 打开队列直接定位当前歌（1.0.20）：大队列不用从头翻；
    // remember 无条件前置，初始下标钳制在队列范围内
    val queueListState = rememberLazyListState(
        initialFirstVisibleItemIndex =
            state.index.coerceIn(0, (state.queue.size - 1).coerceAtLeast(0)),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = Tx.radiusLarge, topEnd = Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("播放队列", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(10.dp))
                Text(
                    "${state.queue.size} 首 · ${state.mode.label}" +
                        fmtQueueDuration(
                            state.queue.sumOf { it.durationSec.coerceAtLeast(0).toLong() },
                            approx = state.queue.any { it.durationSec <= 0 },
                        ).let { if (it.isEmpty()) "" else " · $it" },
                    fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(Tx.pillShape)
                        .background(txAccentSoft())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                if (state.queue.isNotEmpty()) {
                    Text(
                        "清空", color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.pressClickable {
                            PlayerController.clearQueue(); onDismiss()
                        }.padding(8.dp),
                    )
                }
            }
            // 队列整理操作单独一行（1.0.23，1.0.24 左侧加后面剩余首数）：
            // 倒序/打乱/去重/清已播/清后续右对齐，
            // 不再和标题信息胶囊挤同一行，窄屏也不压按钮
            if (state.queue.size > 1) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 后面剩余首数+时长（1.0.24/1.0.25）：当前歌之后还有
                    // 几首、还要播多久，未知时长标「约」，末首不显示；
                    // 文案占剩余宽度省略，窄屏不挤右侧操作按钮
                    if (state.index in state.queue.indices &&
                        state.index < state.queue.lastIndex) {
                        val upcoming = state.queue.drop(state.index + 1)
                        val remainDur = fmtDuration(
                            upcoming.sumOf { it.durationSec.coerceAtLeast(0).toLong() },
                            approx = upcoming.any { it.durationSec <= 0 },
                        )
                        Text(
                            "后面还有 ${upcoming.size} 首" +
                                if (remainDur.isEmpty()) "" else " · $remainDur",
                            fontSize = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        "倒序", color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.pressClickable {
                            PlayerController.reverseQueue()
                        }.padding(horizontal = 6.dp, vertical = 6.dp),
                    )
                    // 打乱至少 3 首才有意义（当前歌原位，其余打乱）
                    if (state.queue.size > 2) {
                        Text(
                            "打乱", color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.pressClickable {
                                PlayerController.shuffleQueue()
                            }.padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                    // 有重复才露出去重（1.0.21），没重复不占位
                    if (state.queue.size != state.queue.distinctBy { it.key }.size) {
                        Text(
                            "去重", color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.pressClickable {
                                PlayerController.dedupeQueue()
                            }.padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                    // 当前歌之前有已播曲目才露出清已播（1.0.23）
                    if (state.index > 0) {
                        Text(
                            "清已播", color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.pressClickable {
                                PlayerController.clearPlayed()
                            }.padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                    // 当前歌之后有曲目才露出清后续（1.0.24）
                    if (state.index in state.queue.indices &&
                        state.index < state.queue.lastIndex) {
                        Text(
                            "清后续", color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.pressClickable {
                                PlayerController.clearUpcoming()
                            }.padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            if (state.queue.isEmpty()) {
                Text(
                    "队列是空的，点任意一首歌开始",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(
                state = queueListState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
            ) {
                itemsIndexed(state.queue, key = { i, t -> "$i:${t.key}" }) { i, track ->
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(Tx.radiusCard))
                            .background(
                                if (i == state.index)
                                    txAccentSoft()
                                else Color.Transparent
                            )
                            .pressRowClickable { PlayerController.playAt(i) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(track.cover, Modifier.size(44.dp), cornerDp = 10)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title, fontSize = 15.sp,
                                color = if (i == state.index)
                                    MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (i == state.index) FontWeight.SemiBold
                                    else FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            // 歌手后带单曲时长（1.0.25），未知不显示不编造
                            Text(
                                track.artist +
                                    if (track.durationSec > 0)
                                        " · ${fmtTime(track.durationSec.toLong())}"
                                    else "",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        // 当前歌状态标识（1.0.25）：暂停/加载时也不只靠高亮猜
                        if (i == state.index) {
                            Text(
                                when {
                                    state.loading -> "加载中"
                                    state.isPlaying -> "正在播放"
                                    else -> "已暂停"
                                },
                                fontSize = 11.sp, maxLines = 1,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(Tx.pillShape)
                                    .background(txAccentSoft())
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        if (track.source != Source.NETEASE && track.source != Source.LOCAL) {
                            SourceBadge(track.source)
                        }
                        TxIconButton(
                            onClick = { if (i > 0) PlayerController.move(i, i - 1) },
                            enabled = i > 0, modifier = Modifier.size(Tx.touchSmall),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "上移",
                                modifier = Modifier.size(Tx.iconBtn))
                        }
                        TxIconButton(
                            onClick = {
                                if (i < state.queue.lastIndex) PlayerController.move(i, i + 1)
                            },
                            enabled = i < state.queue.lastIndex,
                            modifier = Modifier.size(Tx.touchSmall),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "下移",
                                modifier = Modifier.size(Tx.iconBtn))
                        }
                        TxIconButton(
                            onClick = { PlayerController.removeAt(i) },
                            modifier = Modifier.size(Tx.touchSmall),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "移出队列",
                                modifier = Modifier.size(Tx.iconMd))
                        }
                    }
                }
            }
        }
    }
}
