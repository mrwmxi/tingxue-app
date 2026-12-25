package com.tingxue.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * 1.0.16 新增功能（学 Coda 的功能思路、原创实现，不抄代码）：
 * 均衡器预设 / 歌单导入导出 / 歌曲信息 / 心情选歌词表。
 * 听歌报告、足迹、导入导出、心情选歌的页面在 FeatureScreens.kt。
 */

// ---------------- 均衡器预设 ----------------

/**
 * 预设增益锚点：60 / 230 / 910 / 3600 / 14000 Hz 五个频点（dB）。
 * 应用时按设备实际频段中心频率在对数轴上插值，钳制到设备允许范围。
 */
enum class EqPreset(val id: String, val label: String, val gainsDb: FloatArray) {
    FLAT("flat", "平坦", floatArrayOf(0f, 0f, 0f, 0f, 0f)),
    POP("pop", "流行", floatArrayOf(3f, 1f, -1f, 2f, 4f)),
    ROCK("rock", "摇滚", floatArrayOf(5f, 2f, -2f, 3f, 5f)),
    VOCAL("vocal", "人声", floatArrayOf(-2f, 1f, 5f, 4f, 1f)),
    BASS("bass", "低音", floatArrayOf(7f, 5f, 1f, 0f, -1f)),
    TREBLE("treble", "高音", floatArrayOf(-1f, 0f, 1f, 5f, 7f)),
    CLASSICAL("classical", "古典", floatArrayOf(4f, 2f, -1f, 3f, 4f)),
    JAZZ("jazz", "爵士", floatArrayOf(4f, 2f, 1f, 2f, 4f)),
    NIGHT("night", "夜晚", floatArrayOf(2f, 1f, 2f, 0f, -3f));

    companion object {
        fun from(id: String) = entries.firstOrNull { it.id == id } ?: FLAT
    }
}

private val EQ_ANCHOR_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

private fun eqGainDbAt(preset: EqPreset, hz: Float): Float {
    val x = ln(hz.coerceIn(EQ_ANCHOR_HZ.first(), EQ_ANCHOR_HZ.last()))
    for (i in 0 until EQ_ANCHOR_HZ.size - 1) {
        val x0 = ln(EQ_ANCHOR_HZ[i])
        val x1 = ln(EQ_ANCHOR_HZ[i + 1])
        if (x in x0..x1) {
            val f = if (x1 > x0) (x - x0) / (x1 - x0) else 0f
            return preset.gainsDb[i] + (preset.gainsDb[i + 1] - preset.gainsDb[i]) * f
        }
    }
    return preset.gainsDb.last()
}

/**
 * Android 系统 Equalizer 挂到 ExoPlayer 的 audioSession 上。
 * 失败如实返回原因（显形到设置/播放页），不假装生效；
 * 还没开始播放（session=0）时只保存预设，播放时由服务自动应用。
 */
object EqualizerEngine {
    private var eq: Equalizer? = null
    private var sessionId: Int = 0

    @Volatile var status: String = "均衡器未启用（平坦）"
        private set

    @Synchronized
    fun apply(audioSessionId: Int, preset: EqPreset): String {
        status = try {
            if (preset == EqPreset.FLAT) {
                eq?.enabled = false
                "均衡器已关（平坦）"
            } else if (audioSessionId == 0) {
                "预设「${preset.label}」已保存，开始播放后自动应用"
            } else {
                if (eq == null || sessionId != audioSessionId) {
                    eq?.release()
                    eq = Equalizer(0, audioSessionId)
                    sessionId = audioSessionId
                }
                val e = eq!!
                val range = e.bandLevelRange // [min, max] 毫贝尔
                for (band in 0 until e.numberOfBands) {
                    val hz = e.getCenterFreq(band.toShort()) / 1000f
                    val mb = (eqGainDbAt(preset, hz) * 100).roundToInt()
                        .coerceIn(range[0].toInt(), range[1].toInt())
                    e.setBandLevel(band.toShort(), mb.toShort())
                }
                e.enabled = true
                "均衡器「${preset.label}」已应用（${e.numberOfBands} 段）"
            }
        } catch (ex: Exception) {
            // 部分机型/模拟器不支持系统均衡器：显形，不崩、不假装
            eq = null; sessionId = 0
            "这台设备均衡器不可用：${ex.message ?: ex.javaClass.simpleName}（预设已保存）"
        }
        return status
    }

    @Synchronized
    fun release() {
        try { eq?.release() } catch (e: Exception) { /* 忽略 */ }
        eq = null; sessionId = 0
    }
}

/** 均衡器预设 chips（设置页与播放页更多菜单共用）+ 状态显形行。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqPresetChips(
    selectedId: String,
    status: String,
    onSelect: (EqPreset) -> Unit,
) {
    Column {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EqPreset.entries.forEach { preset ->
                val selected = preset.id == selectedId
                Box(
                    Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else txFill()
                        )
                        .then(
                            if (selected) Modifier
                            else Modifier.border(0.5.dp, txBorder(), Tx.pillShape)
                        )
                        .pressClickable { onSelect(preset) }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        preset.label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        color = if (selected) Color.White
                            else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                status, fontSize = 12.sp, lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------- 歌单导入导出 ----------------

data class ParsedSong(val title: String, val artist: String)

data class ParsedImport(
    val tracks: List<Track>,       // JSON 完整曲目（可直接入收藏）
    val songs: List<ParsedSong>,   // 纯文本歌名-歌手（需搜索匹配）
)

object PlaylistTransfer {

    fun exportJson(name: String, tracks: List<Track>): String {
        val arr = JSONArray()
        tracks.forEach { arr.put(it.toJson()) }
        return JSONObject()
            .put("app", "tingxue")
            .put("type", "playlist")
            .put("version", 1)
            .put("name", name)
            .put(
                "exportedAt",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
            )
            .put("tracks", arr)
            .toString(2)
    }

    fun exportTxt(name: String, tracks: List<Track>): String = buildString {
        appendLine("# 听雪歌单：$name（共 ${tracks.size} 首）")
        tracks.forEach { t ->
            append(t.title)
            if (t.artist.isNotBlank()) append(" - ").append(t.artist)
            appendLine()
        }
    }.trimEnd()

    /**
     * 解析粘贴文本：
     * - 听雪导出的 JSON（或 tracks 数组）→ 完整曲目；
     * - 每行「歌名 - 歌手」（也认 — / – / 制表符 / 「歌手 - 歌名」不猜顺序，
     *   按导出格式歌名在前）；行首序号、「《歌名》」、# 注释行自动处理；
     * - 只有歌名也收（歌手留空，搜索时只按歌名匹配）。
     */
    fun parseImport(raw: String): ParsedImport {
        val text = raw.trim()
        if (text.isEmpty()) return ParsedImport(emptyList(), emptyList())
        if (text.startsWith("{") || text.startsWith("[")) {
            val tracks = try {
                val arr = if (text.startsWith("[")) JSONArray(text)
                    else JSONObject(text).optJSONArray("tracks") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    try {
                        Track.fromJson(arr.getJSONObject(i))
                            .takeIf { it.title.isNotBlank() && it.sid.isNotBlank() }
                    } catch (e: Exception) { null }
                }
            } catch (e: Exception) { emptyList() }
            if (tracks.isNotEmpty()) {
                return ParsedImport(tracks.distinctBy { it.key }, emptyList())
            }
            // JSON 解析不出曲目时落到逐行解析，不直接报错丢弃
        }
        val songs = mutableListOf<ParsedSong>()
        val seen = mutableSetOf<String>()
        text.lineSequence().forEach { lineRaw ->
            var line = lineRaw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@forEach
            line = line.replace(Regex("^\\d{1,4}\\s*[.、)）]\\s*"), "")
            line = line.trim().trim('《', '》')
            if (line.isEmpty()) return@forEach
            val parts = when {
                " - " in line -> line.split(" - ", limit = 2)
                " — " in line -> line.split(" — ", limit = 2)
                " – " in line -> line.split(" – ", limit = 2)
                "\t" in line -> line.split("\t", limit = 2)
                else -> listOf(line)
            }
            val title = parts[0].trim().trim('《', '》')
            val artist = parts.getOrNull(1)?.trim()?.trim('《', '》') ?: ""
            if (title.isEmpty()) return@forEach
            val key = "$title|$artist".lowercase()
            if (seen.add(key)) songs += ParsedSong(title, artist)
        }
        return ParsedImport(emptyList(), songs)
    }

    /** 系统分享面板分享文本（JSON/TXT 都走文本，任何 App 都能接）。 */
    fun shareText(context: Context, subject: String, text: String): Boolean = try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, subject))
        true
    } catch (e: Exception) { false }

    fun copyText(context: Context, label: String, text: String): Boolean = try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        true
    } catch (e: Exception) { false }
}

// ---------------- 歌曲信息 ----------------

fun brLabel(br: Int): String = when (br) {
    128000 -> "标准 128k"; 192000 -> "较高 192k"
    999000 -> "无损（账号支持时）"; else -> "极高 320k"
}

/** 歌曲信息弹窗：歌名/歌手/专辑/来源/时长/音质/状态，如实标注。 */
@Composable
fun SongInfoDialog(track: Track, br: Int, onDismiss: () -> Unit) {
    val rows = mutableListOf<Pair<String, String>>()
    rows += "歌名" to track.title.ifBlank { "（未知）" }
    rows += "歌手" to track.artist.ifBlank { "（未知）" }
    rows += "专辑" to track.album.ifBlank { "（未知）" }
    rows += "来源" to track.source.label
    rows += "时长" to if (track.durationSec > 0) fmtTime(track.durationSec.toLong()) else "未知"
    rows += "音质" to when {
        track.source == Source.LOCAL -> "本地文件（原文件音质）"
        track.preview -> "试听片段（完整版需会员）"
        else -> "${brLabel(br)}（实际以账号与来源为准）"
    }
    if (track.fee == 1) rows += "标记" to "VIP 歌曲（按账号权限播放）"
    if (!track.playable) rows += "状态" to track.reason.ifEmpty { "当前账号不可播" }
    else if (track.greyed) rows += "状态" to "标灰（可点重试）"
    rows += "来源 ID" to track.sid

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(track.cover, 52.dp, radius = Tx.radiusCover)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        track.artist, fontSize = 13.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                Modifier.heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                rows.forEach { (label, value) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            label, fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(64.dp),
                        )
                        Text(
                            value, fontSize = 14.sp, lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Text(
                "好", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.pressClickable { onDismiss() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        },
    )
}

// ---------------- 心情选歌词表 ----------------

/** 心情 → 搜索关键词（轮换取词，避免每次同一批歌）。 */
data class Mood(val label: String, val sub: String, val keywords: List<String>)

val MOODS = listOf(
    Mood("开心", "蹦蹦跳跳的那种", listOf("快乐 流行", "夏日 欢快", "好心情")),
    Mood("治愈", "慢慢把心放平", listOf("治愈 民谣", "温暖 抒情", "晚安 治愈")),
    Mood("失眠", "夜里陪你醒着", listOf("深夜 钢琴", "失眠 夜晚", "凌晨 抒情")),
    Mood("想家", "听着听着就想回去了", listOf("想家 民谣", "故乡", "异乡人")),
    Mood("热血", "燃起来", listOf("热血 摇滚", "燃 战斗", "励志 摇滚")),
    Mood("难过", "哭完就好了", listOf("伤感 情歌", "emo", "失恋")),
    Mood("专注", "学习工作背景音", listOf("专注 轻音乐", "学习 钢琴", "纯音乐 放松")),
    Mood("浪漫", "粉红色泡泡", listOf("浪漫 情歌", "甜甜的恋爱", "告白")),
)
