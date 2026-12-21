package com.tingxue.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
 * 全屏播放页（对齐网页版）：封面取色背景 + 黑胶转动/唱针/呼吸光晕 + 逐字歌词。
 * 点封面/歌词区切换；歌词手动滚动不抢，停手 2.5s 回位，点行跳转。
 */
@Composable
fun PlayerScreen(
    state: PlaybackUiState,
    likedIds: Set<Long>,
    initialLyrics: Boolean = false,
    onClose: () -> Unit,
    onLike: (Track) -> Unit,
    onToast: (String) -> Unit,
) {
    val track = state.current ?: return
    var showLyrics by remember { mutableStateOf(initialLyrics) }
    var showQueue by remember { mutableStateOf(false) }
    val downloads by Downloads.entries.collectAsState()
    val progress by Downloads.progress.collectAsState()
    val isDownloaded = downloads.any { it.track.key == track.key }
    val coverModel: Any = downloads.firstOrNull { it.track.key == track.key }
        ?.coverFile?.takeIf { it.isNotEmpty() }?.let { File(it) } ?: track.cover

    // 歌词：已下载优先本地（离线），否则在线拉取
    var lyricLines by remember(track.key) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsLoaded by remember(track.key) { mutableStateOf(false) }
    LaunchedEffect(track.key) {
        val local = Downloads.localLyrics(track)
        val raw = local ?: try { Api.fetchLyrics(track) } catch (e: Exception) { null }
        lyricLines = raw?.let { LyricsParser.parse(it.first, it.second) } ?: emptyList()
        lyricsLoaded = true
    }

    val coverColor = rememberCoverColor(coverModel)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // 封面取色氛围背景（上部取色渐隐到底色）
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        coverColor.copy(alpha = 0.38f),
                        coverColor.copy(alpha = 0.12f),
                        Color.Transparent,
                    )
                )
            )
        )
        // 模糊封面背景（封面主导氛围）
        if (track.cover.isNotEmpty() || coverModel is File) {
            AsyncImage(
                model = coverModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(60.dp).alpha(0.45f),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
                    )
                )
            )
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(36.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CircleButton(onClick = onClose, sizeDp = 44) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "收起", modifier = Modifier.size(26.dp))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        track.title, style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(track.artist, track.album).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                SourceBadge(track.source)
            }

            Box(
                Modifier.weight(1f).fillMaxWidth().clickable { showLyrics = !showLyrics },
                contentAlignment = Alignment.Center,
            ) {
                if (showLyrics) {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(track.cover, Modifier.size(52.dp), cornerDp = 12)
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            LyricsView(
                        lines = lyricLines,
                        loaded = lyricsLoaded,
                        positionSec = state.positionMs / 1000f,
                                onSeek = { PlayerController.seekTo((it * 1000).toLong()) },
                            )
                        }
                    }
                } else {
                    Vinyl(coverModel, state.isPlaying, Modifier.fillMaxWidth(0.86f), glowColor = coverColor)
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
                    thumbColor = Rose,
                    activeTrackColor = Rose,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmtTime(state.positionMs / 1000), style = MaterialTheme.typography.bodySmall)
                Text(
                    if (showLyrics) "点歌词区回封面" else "点封面看歌词",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(fmtTime(duration / 1000), style = MaterialTheme.typography.bodySmall)
            }

            // 控制行
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    val next = state.mode.next()
                    PlayerController.setMode(next)
                    onToast("播放模式：${next.label}")
                }) {
                    Icon(
                        when (state.mode) {
                            PlayMode.SEQUENCE -> Icons.Filled.Repeat
                            PlayMode.SHUFFLE -> Icons.Filled.Shuffle
                            PlayMode.REPEAT_ONE -> Icons.Filled.RepeatOne
                        },
                        contentDescription = "播放模式 ${state.mode.label}",
                        tint = if (state.mode == PlayMode.SEQUENCE)
                            MaterialTheme.colorScheme.onSurfaceVariant else Rose,
                    )
                }
                IconButton(onClick = { PlayerController.previous() }) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首", modifier = Modifier.size(36.dp))
                }
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(Rose)
                        .clickable { PlayerController.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp))
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (state.isPlaying) "暂停" else "播放",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                IconButton(onClick = { PlayerController.next() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "下一首", modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列")
                }
            }

            // 红心 / 歌词 / 下载：白胶囊操作行
            Row(
                Modifier.fillMaxWidth().padding(bottom = 26.dp, top = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val liked = track.source == Source.NETEASE &&
                    likedIds.contains(track.sid.toLongOrNull() ?: -1L)
                ActionCapsule(
                    label = if (liked) "已红心" else "红心",
                    active = liked,
                    onClick = { onLike(track) },
                ) {
                    Icon(
                        if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "红心",
                        tint = if (liked) Rose else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.size(12.dp))
                ActionCapsule(
                    label = if (showLyrics) "封面" else "歌词",
                    active = showLyrics,
                    onClick = { showLyrics = !showLyrics },
                ) {
                    Icon(
                        Icons.Outlined.Lyrics,
                        contentDescription = "歌词",
                        tint = if (showLyrics) Rose else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (track.source != Source.LOCAL) {
                    Spacer(Modifier.size(12.dp))
                    val p = progress[track.key]
                    when {
                        p != null -> ActionCapsule(label = "下载中", active = false, onClick = {}) {
                            CircularProgressIndicator(
                                progress = { if (p < 0) 0f else p },
                                color = Rose, modifier = Modifier.size(18.dp), strokeWidth = 2.dp,
                            )
                        }
                        isDownloaded -> ActionCapsule(label = "已下载", active = true, onClick = {}) {
                            Icon(
                                Icons.Filled.Download, contentDescription = "已下载",
                                tint = Rose, modifier = Modifier.size(20.dp),
                            )
                        }
                        else -> ActionCapsule(
                            label = "下载", active = false,
                            onClick = { Downloads.download(track) },
                        ) {
                            Icon(
                                Icons.Filled.Download, contentDescription = "下载离线听",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQueue) {
        QueueSheet(state = state, onDismiss = { showQueue = false })
    }
}

@Composable
private fun LyricsView(
    lines: List<LyricLine>,
    loaded: Boolean,
    positionSec: Float,
    onSeek: (Float) -> Unit,
) {
    if (lines.isEmpty()) {
        Text(
            if (loaded) "暂无歌词\n这首歌还没有歌词，听个纯享版" else "歌词加载中…",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val listState = rememberLazyListState()
    val current = LyricsParser.currentIndex(lines, positionSec)
    var holdUntil by remember { mutableLongStateOf(0L) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            holdUntil = System.currentTimeMillis() + 2500
        }
    }
    // 当前行平滑居中：仅行变化时滚动，手动滚动期间不抢，停手 2.5s 后回位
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

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { Spacer(Modifier.height(120.dp)) }
        itemsIndexed(lines) { i, line ->
            val isCurrent = i == current
            val text = if (isCurrent && line.words != null) {
                buildAnnotatedString {
                    line.words.forEach { w ->
                        val sung = positionSec >= w.startSec
                        withStyle(
                            SpanStyle(
                                color = if (sung) Rose else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                fontWeight = FontWeight.Bold,
                            )
                        ) { append(w.text) }
                    }
                }
            } else {
                buildAnnotatedString { append(line.text) }
            }
            Text(
                text,
                fontSize = if (isCurrent) 22.sp else 16.sp,
                lineHeight = if (isCurrent) 31.sp else 23.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (kotlin.math.abs(i - current) <= 1) 0.8f else 0.5f
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek(line.startSec) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        item { Spacer(Modifier.height(160.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(state: PlaybackUiState, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "播放队列",
                    fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    "${state.queue.size} 首 · ${state.mode.label}",
                    fontSize = 12.sp, color = Rose, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (MaterialTheme.colorScheme.background == InkBg)
                                Rose.copy(alpha = 0.18f) else PinkSoft
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "清空",
                    color = Rose,
                    modifier = Modifier.clickable { PlayerController.clearQueue(); onDismiss() }
                        .padding(8.dp),
                )
            }
            if (state.queue.isEmpty()) {
                Text(
                    "队列是空的",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
                itemsIndexed(state.queue) { i, track ->
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (i == state.index) {
                                    if (MaterialTheme.colorScheme.background == InkBg)
                                        Rose.copy(alpha = 0.16f) else PinkSoft
                                } else Color.Transparent
                            )
                            .clickable { PlayerController.playAt(i) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(track.cover, Modifier.size(46.dp), cornerDp = 13)
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title,
                                color = if (i == state.index) Rose else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (i == state.index) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        SourceBadge(track.source)
                        IconButton(onClick = { PlayerController.removeAt(i) }) {
                            Icon(Icons.Filled.Close, contentDescription = "移出队列", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 播放页底部白胶囊操作键（红心 / 歌词 / 下载）。 */
@Composable
private fun ActionCapsule(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Row(
        Modifier
            .shadow(if (dark) 0.dp else 4.dp, RoundedCornerShape(50), clip = false)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            .border(
                1.dp,
                if (active) Rose.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                RoundedCornerShape(50),
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.size(7.dp))
        Text(
            label, fontSize = 13.5.sp,
            color = if (active) Rose else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}
