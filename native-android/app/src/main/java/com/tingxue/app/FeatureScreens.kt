package com.tingxue.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 1.0.16 功能页：听歌报告（含听歌足迹）/ 歌单导入导出 / 心情选歌。
 * 数据全部来自本机（最近播放/收藏/播放计数），无数据如实空态，不编数字。
 */

@Composable
internal fun FeatureHeader(title: String, sub: String, onBack: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 20.dp).statusBarsPadding().padding(top = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleButton(onClick = onBack, sizeDp = 44) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(Tx.iconBar),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                title, fontSize = 28.sp, lineHeight = 33.6.sp,
                fontWeight = FontWeight(750), maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (sub.isNotEmpty()) Text(
                sub, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun FeatureCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .shadow(
                if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight,
                RoundedCornerShape(Tx.radiusLarge), clip = false,
            )
            .clip(RoundedCornerShape(Tx.radiusLarge))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
    ) { content() }
}

@Composable
internal fun FeatureSection(title: String) {
    Spacer(Modifier.height(24.dp))
    Text(
        title, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

/** 横向占比条（报告页歌手/来源分布）。 */
@Composable
internal fun StatBar(label: String, valueText: String, fraction: Float) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label, fontSize = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                valueText, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier.fillMaxWidth().height(7.dp).clip(Tx.pillShape).background(txFill()),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0.03f, 1f)).height(7.dp)
                    .clip(Tx.pillShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

// ---------------- 听歌报告 + 听歌足迹 ----------------

@Composable
fun ListeningReportScreen(
    recent: List<Track>,
    collection: List<Track>,
    playCounts: Map<String, Int>,
    playDays: Map<String, Int>,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onAnnual: () -> Unit = {},
) {
    // 本机曲目全集（最近+收藏去重），统计只用真实本地数据
    val union = remember(recent, collection) {
        (recent + collection).distinctBy { it.key }
    }
    val totalPlays = remember(playCounts) { playCounts.values.sum() }
    val topArtists = remember(union) {
        union.flatMap { t ->
            t.artist.split('/', '、', ',', '，', '&')
                .map { it.trim() }.filter { it.isNotEmpty() }
        }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(5)
    }
    val sourceDist = remember(union) {
        union.groupingBy { it.source }.eachCount()
            .entries.sortedByDescending { it.value }
    }
    val topSongs = remember(union, playCounts) {
        union.mapNotNull { t -> playCounts[t.key]?.let { t to it } }
            .sortedByDescending { it.second }.take(5)
    }
    // 足迹：最近 14 天（含今天），无记录的日子为 0，如实画
    val last14 = remember(playDays) {
        val today = LocalDate.now()
        (13 downTo 0).map { back ->
            val day = today.minusDays(back.toLong())
            day to (playDays[day.toString()] ?: 0)
        }
    }
    val streak = remember(playDays) {
        var n = 0
        var day = LocalDate.now()
        if ((playDays[day.toString()] ?: 0) == 0) day = day.minusDays(1)
        while ((playDays[day.toString()] ?: 0) > 0) { n++; day = day.minusDays(1) }
        n
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FeatureHeader("听歌报告", "只统计这台手机里的数据，不上传", onBack)
        Column(Modifier.padding(horizontal = 20.dp)) {
            // 年度报告入口（1.0.17）：账号排行 + 本机足迹 + 分享海报
            Spacer(Modifier.height(20.dp))
            FeatureCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "年度报告", fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "听歌时长、Top 歌曲与歌手、12 个月热力、年度关键词",
                            fontSize = 12.sp, lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    PillButton("查看", filled = true, small = true, onClick = onAnnual)
                }
            }
            if (union.isEmpty() && totalPlays == 0) {
                Spacer(Modifier.height(24.dp))
                FeatureCard {
                    Text(
                        "还没有听歌数据", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "点一首歌开始听，或把喜欢的歌加进收藏，这里就会长出你的报告。",
                        fontSize = 13.sp, lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Spacer(Modifier.height(20.dp))
                FeatureCard {
                    Row(Modifier.fillMaxWidth()) {
                        ReportStat(
                            if (totalPlays > 0) "$totalPlays" else "${recent.size}",
                            if (totalPlays > 0) "累计播放（次）" else "最近播放（首）",
                            Modifier.weight(1f),
                        )
                        ReportStat("${recent.size}", "最近播放", Modifier.weight(1f))
                        ReportStat("${collection.size}", "我的收藏", Modifier.weight(1f))
                        ReportStat("${union.size}", "听过曲目", Modifier.weight(1f))
                    }
                    if (totalPlays == 0) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "播放次数自 1.0.16 起在本机累计，之前的听歌不计入次数。",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (topSongs.isNotEmpty()) {
                    FeatureSection("常听歌曲 Top 5（本机播放次数）")
                    FeatureCard {
                        topSongs.forEachIndexed { i, (track, count) ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .pressRowClickable { onPlay(union, track) }
                                    .padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${i + 1}", fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(28.dp),
                                )
                                CoverImage(track.cover, 40.dp, radius = Tx.radiusCover)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        track.title, fontSize = 14.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        track.artist, fontSize = 12.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    "$count 次", fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (topArtists.isNotEmpty()) {
                    FeatureSection("常听歌手 Top 5（按最近+收藏首数）")
                    FeatureCard {
                        val max = topArtists.maxOf { it.value }.toFloat()
                        topArtists.forEach { (artist, count) ->
                            StatBar(artist, "$count 首", count / max)
                        }
                    }
                }

                if (sourceDist.isNotEmpty()) {
                    FeatureSection("来源分布（按最近+收藏首数）")
                    FeatureCard {
                        val max = sourceDist.maxOf { it.value }.toFloat()
                        sourceDist.forEach { (source, count) ->
                            StatBar(
                                source.label,
                                "$count 首 · ${count * 100 / union.size.coerceAtLeast(1)}%",
                                count / max,
                            )
                        }
                    }
                }
            }

            // 听歌足迹：按日统计（1.0.16 起记录）
            FeatureSection("听歌足迹（最近 14 天）")
            FeatureCard {
                if (playDays.isEmpty()) {
                    Text(
                        "足迹自 1.0.16 起记录，今天听的第一首歌会成为第一格。",
                        fontSize = 13.sp, lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(Modifier.fillMaxWidth()) {
                        ReportStat(
                            "${playDays[LocalDate.now().toString()] ?: 0}",
                            "今天（次）", Modifier.weight(1f),
                        )
                        ReportStat("$streak", "连续听歌（天）", Modifier.weight(1f))
                        ReportStat("${playDays.size}", "有记录天数", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    val maxDay = last14.maxOf { it.second }.coerceAtLeast(1)
                    Row(
                        Modifier.fillMaxWidth().height(92.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        last14.forEach { (day, count) ->
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (count > 0) Text(
                                    "$count", fontSize = 9.sp, maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    Modifier.fillMaxWidth()
                                        .height((8 + 52f * count / maxDay).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (day == LocalDate.now())
                                                MaterialTheme.colorScheme.primary
                                            else txAccentSoft()
                                        ),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${day.dayOfMonth}", fontSize = 9.sp, maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}

@Composable
internal fun ReportStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value, fontSize = 20.sp, lineHeight = 25.sp,
            fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------- 歌单导入导出 ----------------

@Composable
fun ImportExportScreen(
    collection: List<Track>,
    recent: List<Track>,
    onBack: () -> Unit,
    onImportTracks: (List<Track>) -> Int,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportSource by remember { mutableStateOf(0) } // 0=收藏 1=最近
    var paste by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var importLog by remember { mutableStateOf("") }
    val exportTracks = if (exportSource == 0) collection else recent
    val exportName = if (exportSource == 0) "我的收藏" else "最近播放"
    val parsed = remember(paste) { PlaylistTransfer.parseImport(paste) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FeatureHeader("歌单导入导出", "导出分享给朋友，粘贴文本一键导入", onBack)
        Column(Modifier.padding(horizontal = 20.dp)) {
            FeatureSection("导出")
            FeatureCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("我的收藏 ${collection.size} 首", "最近播放 ${recent.size} 首")
                        .forEachIndexed { i, label ->
                            val selected = exportSource == i
                            Box(
                                Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else txFill()
                                    )
                                    .pressClickable { exportSource = i }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label, fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium, maxLines = 1,
                                    color = if (selected)
                                        MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                }
                Spacer(Modifier.height(14.dp))
                if (exportTracks.isEmpty()) {
                    Text(
                        "「$exportName」还是空的，先收藏或听几首歌再导出。",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("分享 TXT", Icons.Filled.Share, filled = true, small = true) {
                            if (!PlaylistTransfer.shareText(
                                    context, "听雪歌单：$exportName",
                                    PlaylistTransfer.exportTxt(exportName, exportTracks),
                                )
                            ) onToast("分享失败，换个方式试试复制")
                        }
                        PillButton("分享 JSON", Icons.Filled.Share, filled = false, small = true) {
                            if (!PlaylistTransfer.shareText(
                                    context, "听雪歌单：$exportName",
                                    PlaylistTransfer.exportJson(exportName, exportTracks),
                                )
                            ) onToast("分享失败，歌单太长时建议复制 TXT")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("复制 TXT", Icons.Filled.ContentCopy, filled = false, small = true) {
                            onToast(
                                if (PlaylistTransfer.copyText(
                                        context, exportName,
                                        PlaylistTransfer.exportTxt(exportName, exportTracks),
                                    )
                                ) "已复制 $exportName（${exportTracks.size} 首）"
                                else "复制失败"
                            )
                        }
                        PillButton("复制 JSON", Icons.Filled.ContentCopy, filled = false, small = true) {
                            onToast(
                                if (PlaylistTransfer.copyText(
                                        context, exportName,
                                        PlaylistTransfer.exportJson(exportName, exportTracks),
                                    )
                                ) "已复制 JSON（导入时粘贴即可还原）"
                                else "复制失败"
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "TXT 是「歌名 - 歌手」清单，人人看得懂；JSON 带完整曲目信息，" +
                            "粘回听雪导入可原样还原到收藏。",
                        fontSize = 12.sp, lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FeatureSection("导入（粘贴到下面）")
            FeatureCard {
                OutlinedTextField(
                    value = paste,
                    onValueChange = { paste = it; importLog = "" },
                    placeholder = {
                        Text("每行一首：歌名 - 歌手\n或粘贴听雪导出的 JSON")
                    },
                    colors = txTextFieldColors(),
                    shape = RoundedCornerShape(Tx.radiusCard),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp),
                )
                Spacer(Modifier.height(12.dp))
                when {
                    paste.isBlank() -> Text(
                        "支持「歌名 - 歌手」、带序号的清单、听雪 JSON。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    parsed.tracks.isNotEmpty() -> Text(
                        "识别到 JSON 完整曲目 ${parsed.tracks.size} 首，可直接加入收藏。",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                    )
                    parsed.songs.isNotEmpty() -> {
                        Text(
                            "识别到 ${parsed.songs.size} 首，将逐首搜索匹配后加入收藏" +
                                if (parsed.songs.size > 50) "（单次最多处理 50 首）" else "",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        parsed.songs.take(6).forEach { s ->
                            Text(
                                "· ${s.title}" +
                                    if (s.artist.isNotEmpty()) " - ${s.artist}" else "",
                                fontSize = 12.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (parsed.songs.size > 6) Text(
                            "· …还有 ${parsed.songs.size - 6} 首",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> Text(
                        "没识别出歌曲，检查一下格式（每行：歌名 - 歌手）。",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                PillButton(
                    if (importing) "导入中…" else "导入到我的收藏",
                    Icons.Filled.Check, filled = true, small = true,
                    enabled = !importing &&
                        (parsed.tracks.isNotEmpty() || parsed.songs.isNotEmpty()),
                ) {
                    if (parsed.tracks.isNotEmpty()) {
                        val added = onImportTracks(parsed.tracks)
                        importLog = "JSON 导入完成：新增 $added 首到收藏" +
                            if (added < parsed.tracks.size)
                                "（${parsed.tracks.size - added} 首已在收藏里）" else ""
                        onToast(importLog)
                    } else {
                        importing = true
                        importLog = "正在逐首搜索匹配…"
                        val songs = parsed.songs.take(50)
                        scope.launch {
                            val found = mutableListOf<Track>()
                            val missed = mutableListOf<String>()
                            songs.forEachIndexed { idx, song ->
                                importLog = "搜索匹配 ${idx + 1}/${songs.size}：《${song.title}》"
                                val match = searchBestMatch(song)
                                if (match != null) found += match
                                else missed += song.title
                            }
                            val added = onImportTracks(found)
                            importLog = "导入完成：匹配 ${found.size} 首，新增 $added 首到收藏" +
                                if (missed.isNotEmpty())
                                    "；没找到：${missed.take(5).joinToString("、")}" +
                                        if (missed.size > 5) " 等 ${missed.size} 首" else ""
                                else ""
                            onToast("导入完成，新增 $added 首到收藏")
                            importing = false
                        }
                    }
                }
                if (importLog.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        importLog, fontSize = 12.sp, lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}

/** 按歌名+歌手在启用的音乐源里找最像的一首（标题/歌手命中打分）。 */
private suspend fun searchBestMatch(song: ParsedSong): Track? {
    val keyword = listOf(song.title, song.artist).filter { it.isNotBlank() }
        .joinToString(" ")
    val candidates = mutableListOf<Track>()
    try {
        Api.searchAll(keyword, Store.enabledSources) { _, result ->
            candidates += result.tracks
        }
    } catch (e: Exception) {
        return null
    }
    if (candidates.isEmpty()) return null
    fun score(t: Track): Int {
        var s = 0
        val title = t.title.lowercase()
        val want = song.title.lowercase()
        if (title == want) s += 6 else if (want in title || title in want) s += 3
        if (song.artist.isNotBlank() &&
            song.artist.lowercase() in t.artist.lowercase()
        ) s += 4
        if (t.playable) s += 1
        return s
    }
    return candidates.maxByOrNull { score(it) }?.takeIf { score(it) >= 3 }
}

// ---------------- 心情选歌 ----------------

@Composable
fun MoodScreen(
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Mood?>(null) }
    var loading by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var round by remember { mutableStateOf(0) }

    fun pick(mood: Mood) {
        selected = mood
        loading = true
        tracks = emptyList()
        val keyword = mood.keywords[round % mood.keywords.size]
        round++
        scope.launch {
            val found = mutableListOf<Track>()
            try {
                Api.searchAll(keyword, Store.enabledSources) { _, result ->
                    found += result.tracks.filter { it.playable }
                }
            } catch (e: Exception) { /* 下面统一空态提示 */ }
            val mix = found.distinctBy { it.key }.shuffled().take(30)
            tracks = mix
            loading = false
            if (mix.isEmpty()) {
                onToast("「${mood.label}」暂时没搜到可播的歌，换个心情或检查音乐源")
            } else {
                onPlay(mix, mix.first())
                onToast("心情选歌 · ${mood.label}，已开播 ${mix.size} 首")
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FeatureHeader("心情选歌", "选个心情，听雪按心情词搜歌成单开播", onBack)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(20.dp))
            // 两列心情卡
            MOODS.chunked(2).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { mood ->
                        val isSel = selected?.label == mood.label
                        Column(
                            Modifier.weight(1f)
                                .shadow(
                                    if (txDark()) Tx.shadowCardDark
                                    else Tx.shadowCardLight,
                                    RoundedCornerShape(Tx.radiusLarge), clip = false,
                                )
                                .clip(RoundedCornerShape(Tx.radiusLarge))
                                .background(
                                    if (isSel) txAccentSoft()
                                    else MaterialTheme.colorScheme.surface
                                )
                                .pressClickable(enabled = !loading) { pick(mood) }
                                .padding(16.dp),
                        ) {
                            Text(
                                mood.label, fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSel) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                mood.sub, fontSize = 12.sp, lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
            }
            if (loading) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "正在按「${selected?.label}」搜歌…", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (tracks.isNotEmpty()) {
                FeatureSection("「${selected?.label}」歌单 · ${tracks.size} 首（已开播）")
                FeatureCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("播放全部", Icons.Filled.PlayArrow, filled = true, small = true) {
                            tracks.firstOrNull()?.let { onPlay(tracks, it) }
                        }
                        PillButton("换一批", Icons.Filled.Shuffle, filled = false, small = true) {
                            selected?.let { pick(it) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    tracks.take(15).forEach { track ->
                        Row(
                            Modifier.fillMaxWidth()
                                .pressRowClickable { onPlay(tracks, track) }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(track.cover, 40.dp, radius = Tx.radiusCover)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title, fontSize = 14.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    track.artist, fontSize = 12.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            SourceBadge(track.source)
                        }
                    }
                    if (tracks.size > 15) Text(
                        "…队列里还有 ${tracks.size - 15} 首",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}
