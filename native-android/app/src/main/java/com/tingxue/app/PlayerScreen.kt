package com.tingxue.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import java.io.File

/**
 * 全屏播放页（空间版 mobile 数值）：
 * 封面 min(80vw,342) r28 / 黑胶中心封面 62% 16s 转；
 * 歌名 22 extrabold，歌手 15 medium dim；播放钮 64，上下首 48，模式/队列 44；
 * 歌词预览卡 r20，歌词行 21，译文 14。
 */
@Composable
fun PlayerScreen(
    state: PlaybackUiState,
    likedIds: Set<Long>,
    collectionKeys: Set<String> = emptySet(),
    profile: Profile? = null,
    vinyl: Boolean = true,
    glow: Boolean = true,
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
    val track = state.current ?: return
    var showLyrics by remember { mutableStateOf(initialLyrics) }
    var showQueue by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showTrans by remember { mutableStateOf(true) }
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
    val coverColor = rememberCoverColor(coverModel)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (glow && (track.cover.isNotEmpty() || coverModel is File)) {
            AsyncImage(
                model = coverModel, contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(60.dp).alpha(0.40f),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.25f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                        )
                    )
                )
            )
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(48.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CircleButton(onClick = onClose, sizeDp = 44) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "收起",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(Tx.iconMain))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        track.source.label + " · " + when (br) {
                            128000 -> "128k"; 192000 -> "192k"
                            999000 -> "无损"; else -> "320k"
                        },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CircleButton(onClick = { showLyrics = !showLyrics }, sizeDp = 44) {
                    Icon(
                        Icons.Outlined.Lyrics,
                        contentDescription = if (showLyrics) "回封面" else "看歌词",
                        tint = if (showLyrics) accent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(Tx.iconBar),
                    )
                }
            }

            if (showLyrics) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LyricsView(
                        lines = lyricLines, loaded = lyricsLoaded, error = lyricsError,
                        track = track, positionSec = positionSec, showTrans = showTrans,
                        onSeek = { PlayerController.seekTo((it * 1000).toLong()) },
                        onRetry = { reloadTick++ },
                    )
                }
                if (hasTrans) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(
                            if (showTrans) "隐藏译文" else "显示译文",
                            fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            color = accent,
                            modifier = Modifier.pressClickable { showTrans = !showTrans }
                                .padding(8.dp),
                        )
                    }
                }
            } else {
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val side = minOf(maxWidth * 0.80f, 342.dp, maxHeight)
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
                                        if (txDark()) Tx.shadowCoverDark else Tx.shadowCoverLight,
                                        RoundedCornerShape(Tx.radiusLarge), clip = false,
                                    ),
                                cornerDp = 24,
                            )
                        }
                    }
                }
                // 歌名 / 歌手 / 红心
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            track.title, fontSize = 22.sp, lineHeight = 28.sp,
                            fontWeight = FontWeight.ExtraBold, maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            track.artist, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.pressClickable(enabled = track.artistId > 0) {
                                onArtist(track.artistId)
                            },
                        )
                    }
                    val hearted = if (profile != null && track.source == Source.NETEASE)
                        likedIds.contains(track.sid.toLongOrNull() ?: -1L)
                    else collectionKeys.contains(track.key)
                    CircleButton(onClick = { onLike(track) }, sizeDp = 44) {
                        Icon(
                            if (hearted) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (hearted) "取消红心" else "红心",
                            tint = if (hearted) accent
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(Tx.iconBar),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                // 歌词预览卡
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Tx.radiusCard))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .border(1.dp, txBorder(), RoundedCornerShape(Tx.radiusCard))
                        .pressClickable { showLyrics = true }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val cur = lyricLines.getOrNull(currentIdx)
                            val next = lyricLines.getOrNull(currentIdx + 1)
                            Text(
                                cur?.text ?: if (!lyricsLoaded) "歌词加载中…"
                                    else "这首歌没有歌词",
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (next != null) {
                                Text(
                                    next.text, fontSize = 13.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text("歌词", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = accent)
                    }
                }
            }

            // 进度
            var scrubbing by remember { mutableStateOf<Float?>(null) }
            val duration = state.durationMs.coerceAtLeast(1)
            val fraction = scrubbing ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
            Slider(
                value = fraction,
                onValueChange = { scrubbing = it },
                onValueChangeFinished = {
                    scrubbing?.let { PlayerController.seekTo((it * duration).toLong()) }
                    scrubbing = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = accent, activeTrackColor = accent,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmtTime(state.positionMs / 1000), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(fmtTime(duration / 1000), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // 控制行：模式44 上一首48 播放64 下一首48 队列44
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TxIconButton(
                    onClick = {
                        val next = state.mode.next()
                        PlayerController.setMode(next)
                        onToast(next.label)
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
                        modifier = Modifier.size(Tx.iconMain),
                    )
                }
                TxIconButton(onClick = { PlayerController.previous() },
                    modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(34.dp))
                }
                Box(
                    Modifier.size(64.dp)
                        .shadow(
                            14.dp, CircleShape, clip = false,
                            ambientColor = accent.copy(alpha = 0.45f),
                            spotColor = accent.copy(alpha = 0.55f),
                        )
                        .clip(CircleShape).background(accent)
                        .pressClickable(scale = 0.93f) { PlayerController.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(color = Color.White,
                            modifier = Modifier.size(28.dp))
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (state.isPlaying) "暂停" else "播放",
                            tint = Color.White, modifier = Modifier.size(Tx.touchSmall),
                        )
                    }
                }
                TxIconButton(onClick = { PlayerController.next() },
                    modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "下一首",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(34.dp))
                }
                Box {
                    TxIconButton(onClick = { showQueue = true }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp))
                    }
                    if (state.queue.size > 1) {
                        Text(
                            if (state.queue.size > 999) "999+" else "${state.queue.size}",
                            fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White,
                            modifier = Modifier.align(Alignment.TopEnd)
                                .clip(Tx.pillShape).background(accent)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            // 操作行：评论 / 相似 / MV / 更多（倍速·睡眠·音质·下载）
            Row(
                Modifier.fillMaxWidth().padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (track.source == Source.NETEASE) {
                    PlayerAction("评论", Icons.Outlined.Comment) { onComments(track) }
                    PlayerAction("相似", Icons.Filled.Shuffle) { onSimilar(track) }
                    if (track.mvId > 0) {
                        PlayerAction("MV", Icons.Outlined.SmartDisplay) { onMv(track) }
                    }
                }
                PlayerAction("更多", Icons.Filled.QueueMusic) { showMore = true }
            }
        }
    }

    if (showQueue) QueueSheet(state = state, onDismiss = { showQueue = false })
    if (showMore) {
        PlayerMoreSheet(
            state = state, track = track, br = br,
            isDownloaded = isDownloaded, downloadProgress = progress[track.key],
            onBrChange = onBrChange, onToast = onToast,
            onDismiss = { showMore = false },
        )
    }
}

@Composable
private fun PlayerAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(Tx.radiusCard)).pressClickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Tx.iconBar))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    onBrChange: (Int) -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = Tx.radiusLarge, topEnd = Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("倍速", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { r ->
                    val selected = kotlin.math.abs(state.rate - r) < 0.01f
                    Box(
                        Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else txFill()
                            )
                            .then(if (selected) Modifier else Modifier.border(1.dp, txBorder(), Tx.pillShape))
                            .pressClickable {
                                PlayerController.setRate(r)
                                onToast("倍速 ${r}x")
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${r}x", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            color = if (selected) Color.White
                                else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("睡眠定时", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val options = listOf(0 to "关", -1 to "播完这首", 15 to "15 分",
                    30 to "30 分", 45 to "45 分", 60 to "60 分")
                options.forEach { (mins, label) ->
                    val selected = when (mins) {
                        0 -> state.sleepEndMs == 0L && !state.sleepAfterTrack
                        -1 -> state.sleepAfterTrack
                        else -> state.sleepEndMs > System.currentTimeMillis()
                    }
                    Box(
                        Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                            .background(
                                if (selected && (mins == 0 || mins == -1))
                                    MaterialTheme.colorScheme.primary
                                else txFill()
                            )
                            .then(if (selected) Modifier else Modifier.border(1.dp, txBorder(), Tx.pillShape))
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
                    Modifier.fillMaxWidth().height(48.dp)
                        .pressRowClickable { onBrChange(value) },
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
            if (track.source != Source.LOCAL) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().height(52.dp)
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
    onSeek: (Float) -> Unit,
    onRetry: () -> Unit,
) {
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
        return
    }
    val listState = rememberLazyListState()
    val current = LyricsParser.currentIndex(lines, positionSec)
    var holdUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) holdUntil = System.currentTimeMillis() + 2500
    }
    LaunchedEffect(current) {
        if (current >= 0 && System.currentTimeMillis() > holdUntil) {
            val viewport = listState.layoutInfo.viewportSize.height
            listState.animateScrollToItem(current, scrollOffset = -viewport / 3)
        }
    }
    LaunchedEffect(holdUntil) {
        if (holdUntil > 0) {
            delay(2600)
            if (current >= 0 && !listState.isScrollInProgress) {
                val viewport = listState.layoutInfo.viewportSize.height
                listState.animateScrollToItem(current, scrollOffset = -viewport / 3)
            }
        }
    }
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
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text(
                    text, fontSize = 21.sp, lineHeight = 29.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (kotlin.math.abs(i - current) <= 1) 0.85f else 0.55f
                        ),
                )
                if (showTrans && line.trans.isNotBlank()) {
                    Text(
                        line.trans, fontSize = 14.sp, lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(160.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(state: PlaybackUiState, onDismiss: () -> Unit) {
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
                    "${state.queue.size} 首 · ${state.mode.label}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(Tx.pillShape)
                        .background(txAccentSoft())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "清空", color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.pressClickable {
                        PlayerController.clearQueue(); onDismiss()
                    }.padding(8.dp),
                )
            }
            if (state.queue.isEmpty()) {
                Text(
                    "队列是空的，点任意一首歌开始",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().height(440.dp)) {
                itemsIndexed(state.queue, key = { _, t -> t.key }) { i, track ->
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
                            Text(
                                track.artist, fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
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
