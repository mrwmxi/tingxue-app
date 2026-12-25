package com.tingxue.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/**
 * 年度报告（1.0.17）。
 *
 * 数据口径（如实标注，不编造）：
 * - 网易云没有开放「按年」听歌接口。账号侧用真实接口：
 *   /v1/play/record type=0 累计排行（每首真实播放次数）+
 *   /v1/user/detail 累计听歌首数/等级。听歌时长 = 排行次数 ×
 *   歌曲时长求和，是估算值，页面与海报都写明「估算」。
 * - 本机侧用听歌足迹（1.0.16 起记录的按日次数 playDays 与
 *   每首次数 playCounts）：12 个月热力只画今年本机记录，
 *   无记录月份为 0 并注明不代表没听歌。
 * - 年度关键词全部由上面真实数字派生，每条带证据数字；
 *   没有数据就空状态，不生成关键词、不生成海报数字。
 * 文案不写死任何人名字：昵称取账号真实昵称，没有就用通用说法。
 * 全局寒蝉圆黑（Theme 提供），卡片去硬描边只留柔影。
 */

data class AnnualKeyword(val word: String, val evidence: String)

data class AnnualData(
    val year: Int,
    val nickname: String,
    // 账号侧（网易云累计排行，登录且接口成功才有）
    val accountTracks: List<Track>,
    val accountPlays: Int,
    val accountSecondsEst: Long,
    val accountListenSongs: Int?,   // user/detail 累计听歌首数
    val accountLevel: Int?,
    // 本机侧（足迹/次数/收藏/最近）
    val localPlays: Int,
    val localYearPlays: Int,
    val localSecondsEst: Long,
    val localTopSongs: List<Pair<Track, Int>>,
    val collectionSize: Int,
    val unionSize: Int,
    val sourceCount: Int,
    val months: List<Int>,          // 今年 1..12 月本机播放次数
    val activeDaysYear: Int,
    val streak: Int,
    // 派生展示（账号优先，无账号用本机；scope 写明口径）
    val topSongs: List<Pair<Track, Int>>,
    val topSongsScope: String,
    val topArtists: List<Pair<String, Int>>,
    val topArtistsScope: String,
    val durationSeconds: Long,
    val durationScope: String,
    val keywords: List<AnnualKeyword>,
) {
    val hasAny: Boolean
        get() = accountTracks.isNotEmpty() || localPlays > 0 ||
            collectionSize > 0 || unionSize > 0
    val topSong: Track? get() = topSongs.firstOrNull()?.first
    val topArtist: String? get() = topArtists.firstOrNull()?.first
}

private fun splitArtists(raw: String): List<String> =
    raw.split('/', '、', ',', '，', '&')
        .map { it.trim() }.filter { it.isNotEmpty() }

fun buildAnnualData(
    nickname: String,
    accountTracks: List<Track>,
    stats: Api.UserStats?,
    recent: List<Track>,
    collection: List<Track>,
    playCounts: Map<String, Int>,
    playDays: Map<String, Int>,
    today: LocalDate = LocalDate.now(),
): AnnualData {
    val year = today.year
    val union = (recent + collection).distinctBy { it.key }

    // 账号侧：累计排行次数 × 时长估算（时长缺失的歌不计入时长、不编）
    val accountPlays = accountTracks.sumOf { it.playCount.coerceAtLeast(0) }
    val accountSeconds = accountTracks.sumOf {
        it.playCount.coerceAtLeast(0).toLong() * it.durationSec.coerceAtLeast(0)
    }
    val accountArtists = accountTracks
        .flatMap { t -> splitArtists(t.artist).map { it to t.playCount.coerceAtLeast(0) } }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.sum() }
        .entries.sortedByDescending { it.value }
        .map { it.key to it.value }

    // 本机侧
    val localPlays = playCounts.values.sum()
    val localTopSongs = union.mapNotNull { t -> playCounts[t.key]?.let { t to it } }
        .sortedByDescending { it.second }
    val localSeconds = localTopSongs.sumOf {
        it.second.toLong() * it.first.durationSec.coerceAtLeast(0)
    }
    val localArtists = localTopSongs
        .flatMap { (t, c) -> splitArtists(t.artist).map { it to c } }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.sum() }
        .entries.sortedByDescending { it.value }
        .map { it.key to it.value }
        .ifEmpty {
            // 本机还没次数时退到最近+收藏的首数分布（口径在 scope 写明）
            union.flatMap { splitArtists(it.artist) }
                .groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }
                .map { it.key to it.value }
        }

    // 今年 12 个月热力（本机足迹；未来月份保持 0，UI 标「未到」）
    val months = MutableList(12) { 0 }
    var activeDaysYear = 0
    var localYearPlays = 0
    playDays.forEach { (day, count) ->
        val d = try { LocalDate.parse(day) } catch (e: Exception) { null }
        if (d != null && d.year == year && count > 0) {
            months[d.monthValue - 1] += count
            activeDaysYear++
            localYearPlays += count
        }
    }
    var streak = 0
    var cursor = today
    if ((playDays[cursor.toString()] ?: 0) == 0) cursor = cursor.minusDays(1)
    while ((playDays[cursor.toString()] ?: 0) > 0) {
        streak++; cursor = cursor.minusDays(1)
    }

    val useAccount = accountTracks.isNotEmpty()
    val topSongs = if (useAccount) {
        accountTracks.map { it to it.playCount }.take(10)
    } else {
        localTopSongs.take(10)
    }
    val topArtists = (if (useAccount) accountArtists else localArtists).take(5)
    val durationSeconds = if (useAccount && accountSeconds > 0) accountSeconds
        else localSeconds
    val durationScope = when {
        useAccount && accountSeconds > 0 ->
            "账号累计排行估算（次数 × 歌曲时长）"
        localSeconds > 0 -> "本机播放估算（次数 × 歌曲时长）"
        else -> "暂无可估算的时长数据"
    }

    // 年度关键词：只由真实数字派生，每条带证据
    val keywords = mutableListOf<AnnualKeyword>()
    val artistTotal = (if (useAccount) accountArtists else localArtists)
        .sumOf { it.second }
    val topArtistPair = topArtists.firstOrNull()
    if (topArtistPair != null && artistTotal > 0) {
        val pct = topArtistPair.second * 100 / artistTotal
        if (pct >= 25 && topArtistPair.second >= 20) {
            keywords += AnnualKeyword(
                "本命歌手",
                "${topArtistPair.first} 占${if (useAccount) "排行" else "本机"}播放 $pct%",
            )
        }
    }
    val topSongPair = topSongs.firstOrNull()
    if (topSongPair != null && topSongPair.second >= 30) {
        keywords += AnnualKeyword(
            "单曲循环",
            "《${topSongPair.first.title}》听了 ${topSongPair.second} 次",
        )
    }
    val distinctArtists = (if (useAccount) accountArtists else localArtists).size
    if (distinctArtists >= 30) {
        keywords += AnnualKeyword("探索者", "常听歌手就有 $distinctArtists 位")
    } else if (distinctArtists >= 15) {
        keywords += AnnualKeyword("涉猎广", "常听歌手 $distinctArtists 位")
    }
    if (collection.size >= 200) {
        keywords += AnnualKeyword("收藏家", "本机收藏 ${collection.size} 首")
    } else if (collection.size >= 50) {
        keywords += AnnualKeyword("爱收藏", "本机收藏 ${collection.size} 首")
    }
    if (streak >= 7) {
        keywords += AnnualKeyword("全勤听歌", "已连续听歌 $streak 天")
    }
    val maxMonthIdx = months.indices.maxByOrNull { months[it] } ?: -1
    if (maxMonthIdx >= 0 && months[maxMonthIdx] > 0) {
        keywords += AnnualKeyword(
            "${maxMonthIdx + 1}月最上头",
            "本机 ${maxMonthIdx + 1} 月听了 ${months[maxMonthIdx]} 次",
        )
    }
    val sourceCount = union.map { it.source }.distinct().size
    if (sourceCount >= 3) {
        keywords += AnnualKeyword("多源听歌", "最近与收藏来自 $sourceCount 个音乐源")
    }
    val listenSongs = stats?.listenSongs?.takeIf { it > 0 }
    if (listenSongs != null && listenSongs >= 1000) {
        keywords += AnnualKeyword(
            "老听众", "账号累计听歌 ${fmtCount(listenSongs.toLong())} 首",
        )
    }
    // 数据太少凑不满时，用真实 Top 歌手/月份兜底（仍是派生，不编）
    if (keywords.isEmpty() && topArtistPair != null) {
        keywords += AnnualKeyword(
            topArtistPair.first,
            "你最常听的歌手（${topArtistPair.second} ${if (useAccount || localPlays > 0) "次" else "首"}）",
        )
    }

    return AnnualData(
        year = year,
        nickname = nickname,
        accountTracks = accountTracks,
        accountPlays = accountPlays,
        accountSecondsEst = accountSeconds,
        accountListenSongs = listenSongs,
        accountLevel = stats?.level?.takeIf { it > 0 },
        localPlays = localPlays,
        localYearPlays = localYearPlays,
        localSecondsEst = localSeconds,
        localTopSongs = localTopSongs,
        collectionSize = collection.size,
        unionSize = union.size,
        sourceCount = sourceCount,
        months = months,
        activeDaysYear = activeDaysYear,
        streak = streak,
        topSongs = topSongs,
        topSongsScope = if (useAccount) "网易云账号累计排行" else "本机播放次数",
        topArtists = topArtists,
        topArtistsScope = when {
            useAccount -> "网易云账号累计排行 · 按播放次数"
            localPlays > 0 -> "本机播放次数"
            else -> "本机最近+收藏 · 按首数"
        },
        durationSeconds = durationSeconds,
        durationScope = durationScope,
        keywords = keywords.take(6),
    )
}

/** 时长展示：≥1 小时用「约 X.X 小时」，否则分钟；0 如实「—」。 */
fun fmtDurationEst(seconds: Long): String = when {
    seconds <= 0 -> "—"
    seconds >= 3600 -> "约 %.1f 小时".format(seconds / 3600.0)
    seconds >= 60 -> "约 ${seconds / 60} 分钟"
    else -> "约 $seconds 秒"
}

fun fmtDurationDetail(seconds: Long): String {
    if (seconds <= 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return if (h > 0) "合 ${h} 小时 ${m} 分" else "合 ${m} 分钟"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnualReportScreen(
    profile: Profile?,
    recent: List<Track>,
    collection: List<Track>,
    playCounts: Map<String, Int>,
    playDays: Map<String, Int>,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onLogin: () -> Unit,
    onToast: (String) -> Unit,
) {
    // remember/effect 无条件前置（禁提前 return，分支翻转不改槽位结构）
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf("") }
    var accountTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var stats by remember { mutableStateOf<Api.UserStats?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var posterBusy by remember { mutableStateOf(false) }

    LaunchedEffect(profile?.userId, reloadKey) {
        val p = profile
        if (p == null) {
            accountTracks = emptyList(); stats = null
            loading = false; loadError = ""
        } else {
            loading = true; loadError = ""
            stats = try { Api.fetchUserStats(p.userId) } catch (e: Exception) { null }
            try {
                accountTracks = Api.fetchPlayRecord(p.userId, weekly = false)
            } catch (e: Exception) {
                accountTracks = emptyList()
                loadError = e.message ?: "账号排行拉取失败"
            }
            loading = false
        }
    }

    val nickname = stats?.nickname?.takeIf { it.isNotBlank() }
        ?: profile?.nickname?.takeIf { it.isNotBlank() } ?: ""
    val data = remember(
        nickname, accountTracks, stats, recent, collection, playCounts, playDays,
    ) {
        buildAnnualData(
            nickname, accountTracks, stats, recent, collection, playCounts, playDays,
        )
    }
    val currentMonth = remember { LocalDate.now().monthValue }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FeatureHeader(
            "${data.year} 年度报告",
            "账号排行 + 本机足迹，口径逐项标注",
            onBack,
        )
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(20.dp))

            if (loading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "正在同步账号听歌排行…", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            if (profile == null) {
                FeatureCard {
                    Text(
                        "未登录：只统计这台手机里的数据", fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "扫码登录后会同步网易云账号累计排行与累计听歌，报告更完整。",
                        fontSize = 13.sp, lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    PillButton("扫码登录", filled = true, small = true, onClick = onLogin)
                }
                Spacer(Modifier.height(16.dp))
            }
            if (loadError.isNotEmpty()) {
                FeatureCard {
                    Text(
                        "账号排行没拉下来：$loadError", fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "下面先按本机数据展示，不拿估算冒充账号数据。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    PillButton(
                        "重新同步", Icons.Filled.Refresh,
                        filled = false, small = true,
                    ) { reloadKey++ }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (!data.hasAny && !loading) {
                FeatureCard {
                    Text(
                        "还没有能生成报告的数据", fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "登录账号同步听歌排行，或先在这台手机里听几首、收藏几首，" +
                            "这里就会长出你的年度报告。",
                        fontSize = 13.sp, lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                // 听歌时长（估算口径写明）
                FeatureCard {
                    Text(
                        if (data.nickname.isNotEmpty()) "${data.nickname} 的听歌时长"
                        else "你的听歌时长",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        fmtDurationEst(data.durationSeconds),
                        fontSize = 34.sp, lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        listOf(
                            fmtDurationDetail(data.durationSeconds),
                            data.durationScope,
                        ).filter { it.isNotEmpty() }.joinToString(" · "),
                        fontSize = 12.sp, lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth()) {
                        ReportStat(
                            data.accountListenSongs?.let {
                                fmtCount(it.toLong())
                            } ?: "—",
                            "账号累计听歌（首）", Modifier.weight(1f),
                        )
                        ReportStat(
                            if (data.accountPlays > 0) "${data.accountPlays}"
                            else "${data.localPlays}",
                            if (data.accountPlays > 0) "排行总播放（次）"
                            else "本机播放（次）",
                            Modifier.weight(1f),
                        )
                        ReportStat(
                            "${data.collectionSize}", "我的收藏",
                            Modifier.weight(1f),
                        )
                        ReportStat(
                            "${data.activeDaysYear}", "今年活跃（天）",
                            Modifier.weight(1f),
                        )
                    }
                    if (data.accountLevel != null || data.streak > 0) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            listOfNotNull(
                                data.accountLevel?.let { "账号 Lv.$it" },
                                data.streak.takeIf { it > 0 }
                                    ?.let { "本机连续听歌 $it 天" },
                                data.localYearPlays.takeIf { it > 0 }
                                    ?.let { "今年本机播放 $it 次" },
                            ).joinToString(" · "),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 年度关键词（真实数据派生 + 证据）
                if (data.keywords.isNotEmpty()) {
                    FeatureSection("年度关键词（由真实数据派生）")
                    FeatureCard {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            data.keywords.forEach { kw ->
                                Box(
                                    Modifier.clip(Tx.pillShape)
                                        .background(txAccentSoft())
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        "# ${kw.word}", fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        data.keywords.forEach { kw ->
                            Text(
                                "· ${kw.word}：${kw.evidence}",
                                fontSize = 12.sp, lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Top 歌曲
                if (data.topSongs.isNotEmpty()) {
                    FeatureSection("Top 歌曲（${data.topSongsScope}）")
                    FeatureCard {
                        val list = data.topSongs.map { it.first }
                        data.topSongs.forEachIndexed { i, (track, count) ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .pressRowClickable { onPlay(list, track) }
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
                                if (count > 0) Text(
                                    "$count 次", fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Top 歌手
                if (data.topArtists.isNotEmpty()) {
                    FeatureSection("Top 歌手（${data.topArtistsScope}）")
                    FeatureCard {
                        val max = data.topArtists.maxOf { it.second }
                            .coerceAtLeast(1).toFloat()
                        val unit = if (data.accountTracks.isNotEmpty() ||
                            data.localPlays > 0
                        ) "次" else "首"
                        data.topArtists.forEach { (artist, count) ->
                            StatBar(artist, "$count $unit", count / max)
                        }
                    }
                }

                // 12 个月热力（本机足迹）
                FeatureSection("${data.year} 年 12 个月热力（本机足迹）")
                FeatureCard {
                    val maxMonth = data.months.maxOrNull()?.coerceAtLeast(1) ?: 1
                    data.months.chunked(4).forEachIndexed { rowIdx, row ->
                        if (rowIdx > 0) Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEachIndexed { colIdx, count ->
                                val month = rowIdx * 4 + colIdx + 1
                                val future = month > currentMonth
                                val alpha = if (count <= 0) 0f
                                    else 0.18f + 0.82f * count / maxMonth
                                Column(
                                    Modifier.weight(1f).height(64.dp)
                                        .clip(RoundedCornerShape(Tx.radiusCard))
                                        .background(
                                            if (count > 0) {
                                                MaterialTheme.colorScheme.primary
                                                    .copy(alpha = alpha)
                                            } else {
                                                txFill()
                                            }
                                        )
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        "${month}月", fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        color = if (count > 0 && alpha > 0.55f) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        when {
                                            future -> "未到"
                                            count > 0 -> "$count 次"
                                            else -> "0 次"
                                        },
                                        fontSize = 11.sp, maxLines = 1,
                                        color = if (count > 0 && alpha > 0.55f) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "足迹自 1.0.16 起在本机记录；无记录的月份为 0，" +
                            "不代表那个月没听歌（账号听歌见上面的排行）。",
                        fontSize = 12.sp, lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 分享海报
                FeatureSection("分享海报")
                FeatureCard {
                    Text(
                        "把今年的报告做成一张图，存相册或发给朋友。" +
                            "海报数字与本页一致，估算口径也写在图上。",
                        fontSize = 13.sp, lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            if (posterBusy) "生成中…" else "保存到相册",
                            Icons.Filled.Download,
                            filled = true, small = true, enabled = !posterBusy,
                        ) {
                            posterBusy = true
                            scope.launch {
                                onToast(
                                    try {
                                        saveAnnualPoster(context, data)
                                    } catch (e: Exception) {
                                        "海报保存失败：${e.message ?: "稍后再试"}"
                                    }
                                )
                                posterBusy = false
                            }
                        }
                        PillButton(
                            "分享海报", Icons.Filled.Share,
                            filled = false, small = true, enabled = !posterBusy,
                        ) {
                            posterBusy = true
                            scope.launch {
                                val msg = try {
                                    shareAnnualPoster(context, data)
                                } catch (e: Exception) {
                                    "分享失败：${e.message ?: "稍后再试"}"
                                }
                                if (msg.isNotEmpty()) onToast(msg)
                                posterBusy = false
                            }
                        }
                    }
                }

                // 数据口径
                FeatureSection("数据口径")
                FeatureCard {
                    Text(
                        "网易云未开放按年听歌接口：账号排行与累计听歌是账号累计值，" +
                            "不是只算今年；听歌时长按「播放次数 × 歌曲时长」估算，" +
                            "跳过/切歌会让真实时长略有出入。12 个月热力与连续天数" +
                            "只来自这台手机的足迹记录。所有数据只在本机生成报告，不上传。",
                        fontSize = 12.sp, lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}

// ---------------- 年度海报（1080×1440，版式同歌词海报深底） ----------------

suspend fun saveAnnualPoster(context: Context, data: AnnualData): String =
    withContext(Dispatchers.IO) {
        val poster = drawAnnualPoster(context, data)
        try {
            val name = "听雪-${data.year}年度报告-" +
                SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".jpg"
            savePosterImage(context, poster, name)
        } finally {
            poster.recycle()
        }
    }

/** 生成海报写 cache 并拉系统分享面板；成功返回空串（面板本身即反馈）。 */
suspend fun shareAnnualPoster(context: Context, data: AnnualData): String =
    withContext(Dispatchers.IO) {
        val poster = drawAnnualPoster(context, data)
        val file = try {
            val dir = File(context.cacheDir, "annual").apply { mkdirs() }
            File(dir, "tingxue-annual-${data.year}.jpg").also { f ->
                FileOutputStream(f).use { out ->
                    if (!poster.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                        throw IllegalStateException("海报编码失败")
                    }
                }
            }
        } finally {
            poster.recycle()
        }
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "我的 ${data.year} 年度听歌报告 · 听雪",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(
                Intent.createChooser(intent, "分享年度报告"),
            )
        }
        ""
    }

private suspend fun drawAnnualPoster(
    context: Context,
    data: AnnualData,
): Bitmap {
    val cover = data.topSong?.cover?.takeIf { it.isNotBlank() }
        ?.let { loadCoverBitmap(context, it) }
    val w = 1080
    val h = 1440
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.color = 0xFF0F1013.toInt()
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    if (cover != null) {
        paint.alpha = (0.38f * 255).toInt()
        canvas.drawBitmap(cover, centerCropSrc(cover, w, h), Rect(0, 0, w, h), paint)
        paint.alpha = 255
        paint.color = 0x8C000000.toInt() // 黑 alpha .55 压暗保文字可读
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    }

    val bold = posterTypeface(context, bold = true)
    val regular = posterTypeface(context, bold = false)
    val white = 0xFFFFFFFF.toInt()
    val dim = 0xB3FFFFFF.toInt()
    val rose = 0xFFFB4D6D.toInt()

    var y = 120f
    fun center(text: String, size: Float, color: Int, face: android.graphics.Typeface,
               maxLines: Int = 1, gap: Float = 26f) {
        val layout = textLayout(text, size, color, face, width = 900, maxLines = maxLines)
        canvas.save(); canvas.translate(90f, y); layout.draw(canvas); canvas.restore()
        y += layout.height + gap
    }

    center("${data.year} 年度报告", 64f, white, bold, gap = 14f)
    center(
        if (data.nickname.isNotEmpty()) "${data.nickname} 的听歌这一年"
        else "你的听歌这一年",
        32f, dim, regular, gap = 56f,
    )
    center("听歌时长", 30f, dim, regular, gap = 10f)
    center(fmtDurationEst(data.durationSeconds), 92f, rose, bold, gap = 12f)
    center(
        listOf(fmtDurationDetail(data.durationSeconds), data.durationScope)
            .filter { it.isNotEmpty() }.joinToString(" · "),
        27f, dim, regular, maxLines = 2, gap = 54f,
    )

    data.topSong?.let { song ->
        center("Top 歌曲", 30f, dim, regular, gap = 10f)
        center("《${song.title}》", 46f, white, bold, maxLines = 2, gap = 8f)
        val count = data.topSongs.firstOrNull()?.second ?: 0
        center(
            listOf(song.artist, if (count > 0) "听了 $count 次" else "")
                .filter { it.isNotEmpty() }.joinToString(" · "),
            30f, dim, regular, gap = 44f,
        )
    }
    data.topArtist?.let { artist ->
        center("Top 歌手", 30f, dim, regular, gap = 10f)
        center(artist, 46f, white, bold, gap = 44f)
    }
    if (data.keywords.isNotEmpty()) {
        center(
            data.keywords.joinToString("  ") { "#${it.word}" },
            34f, rose, bold, maxLines = 2, gap = 44f,
        )
    }

    // 12 个月热力小图（本机足迹；与页面同一份 months）
    val maxMonth = data.months.maxOrNull()?.coerceAtLeast(1) ?: 1
    val cellW = 62f
    val gapX = 12f
    val totalW = cellW * 12 + gapX * 11
    var x = (w - totalW) / 2f
    val barTop = y + 8f
    data.months.forEach { count ->
        val barH = if (count <= 0) 10f else 14f + 66f * count / maxMonth
        paint.color = if (count <= 0) 0x33FFFFFF else rose
        paint.alpha = if (count <= 0) 255
            else (90 + 165f * count / maxMonth).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(
            RectF(x, barTop + (80f - barH), x + cellW, barTop + 80f),
            8f, 8f, paint,
        )
        x += cellW + gapX
    }
    paint.alpha = 255
    y = barTop + 96f
    center("12 个月热力 · 本机足迹", 26f, dim, regular, gap = 30f)

    // 底部品牌（固定底边，不随内容漂移）
    val footer = textLayout("听雪", 30f, 0xFFF43F5E.toInt(), bold,
        width = 900, maxLines = 1)
    canvas.save(); canvas.translate(90f, 1340f); footer.draw(canvas); canvas.restore()
    return bitmap
}
