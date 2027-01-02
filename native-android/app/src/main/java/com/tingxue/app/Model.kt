package com.tingxue.app

import org.json.JSONObject

/** 音乐来源，顺序/文案与空间版 SOURCE_ORDER/SOURCE_LABELS 一致：
 *  网易云 / QQ音乐 / B站 / 酷狗 / 酷我 / 咪咕 / 波点 / 汽水（+本地）。只播公开可播，不解锁 VIP；
 *  汽水/波点会员歌未登录只给试听片段，preview=true 标「试听」。 */
enum class Source(val id: String, val label: String) {
    NETEASE("netease", "网易云"),
    QQ("qq", "QQ音乐"),
    BILIBILI("bilibili", "B站"),
    KUGOU("kugou", "酷狗"),
    KUWO("kuwo", "酷我"),
    MIGU("migu", "咪咕"),
    BODIAN("bodian", "波点"),
    QISHUI("qishui", "汽水"),
    APPLE("apple", "Apple Music"),
    YTMUSIC("ytmusic", "YT Music"),
    LOCAL("local", "本地");

    companion object {
        fun from(id: String) = entries.firstOrNull { it.id == id } ?: LOCAL
    }
}

data class Track(
    val source: Source,
    val sid: String,               // 源内 id（网易云数字 id / 酷狗 hash / 酷我 rid / B站 bvid / 本地 uri）
    val title: String,
    val artist: String = "",
    val album: String = "",
    val cover: String = "",
    val durationSec: Int = 0,
    val playable: Boolean = true,
    val reason: String = "",       // 不可播原因，如实展示
    val greyed: Boolean = false,   // 标灰但可点重试（如酷狗风控）
    val albumId: String = "",      // 酷狗播放参数 / 网易云专辑 id（字符串存）
    val albumAudioId: String = "",
    val fee: Int = 0,              // 网易云 fee（1=VIP 标），与空间版一致
    val artistId: Long = 0,        // 网易云歌手 id（歌手页）
    val mvId: Long = 0,
    val playCount: Int = 0,        // 听歌排行次数（1.0.13 独立字段，固定右列展示，不再拼进专辑名）
    val preview: Boolean = false,  // 汽水/波点试听片段（完整版需会员），行内标「试听」
    val previewStartMs: Long = 0,  // 片段在全曲中的起始偏移（歌词对齐用）
) {
    val key: String get() = "${source.id}:$sid"

    fun toJson(): JSONObject = JSONObject().apply {
        put("source", source.id); put("sid", sid); put("title", title)
        put("artist", artist); put("album", album); put("cover", cover)
        put("durationSec", durationSec); put("playable", playable)
        put("reason", reason); put("greyed", greyed)
        put("albumId", albumId); put("albumAudioId", albumAudioId)
        put("fee", fee); put("artistId", artistId); put("mvId", mvId)
        put("playCount", playCount)
        put("preview", preview); put("previewStartMs", previewStartMs)
    }

    companion object {
        fun fromJson(o: JSONObject) = Track(
            source = Source.from(o.optString("source")),
            sid = o.optString("sid"),
            title = o.optString("title"),
            artist = o.optString("artist"),
            album = o.optString("album"),
            cover = o.optString("cover"),
            durationSec = o.optInt("durationSec"),
            playable = o.optBoolean("playable", true),
            reason = o.optString("reason"),
            greyed = o.optBoolean("greyed"),
            albumId = o.optString("albumId"),
            albumAudioId = o.optString("albumAudioId"),
            fee = o.optInt("fee"),
            artistId = o.optLong("artistId"),
            mvId = o.optLong("mvId"),
            playCount = o.optInt("playCount"),
            preview = o.optBoolean("preview"),
            previewStartMs = o.optLong("previewStartMs"),
        )
    }
}

data class PlaylistInfo(
    val id: Long,
    val name: String,
    val cover: String,
    val trackCount: Int,
    val isLiked: Boolean = false, // specialType==5 「我喜欢的音乐」
    val playCount: Long = 0,
    val creator: String = "",
    val description: String = "",
    val mine: Boolean = false,
    val creatorId: Long = 0,
    val subscribed: Boolean = false,
)

data class ArtistInfo(
    val id: Long, val name: String, val cover: String, val brief: String = "",
    val musicSize: Int = 0, val albumSize: Int = 0, val mvSize: Int = 0,
    val fans: Long = 0, val followed: Boolean = false,
)
data class AlbumInfo(
    val id: Long, val name: String, val cover: String, val artist: String = "",
    val artistId: Long = 0, val publishTime: Long = 0, val trackCount: Int = 0,
    val description: String = "",
)
data class SongComment(
    val id: Long, val content: String, val time: Long, val likedCount: Int,
    val liked: Boolean, val nickname: String, val avatarUrl: String,
    val userId: Long, val beReplied: String = "",
)

data class Profile(val userId: Long, val nickname: String, val avatar: String)

data class LyricWord(val startSec: Float, val durSec: Float, val text: String)
data class LyricLine(val startSec: Float, val text: String, val words: List<LyricWord>? = null, val trans: String = "")

enum class PlayMode(val label: String) {
    SEQUENCE("顺序播放"), SHUFFLE("随机播放"), REPEAT_ONE("单曲循环");

    fun next() = entries[(ordinal + 1) % entries.size]
}

fun fmtTime(sec: Long): String {
    if (sec < 0) return "0:00"
    return "%d:%02d".format(sec / 60, sec % 60)
}

/** 时长正文（1.0.25 抽出）：只累加已知时长，有未知时 approx=true 显示「约」。 */
fun fmtDuration(sec: Long, approx: Boolean): String {
    if (sec <= 0) return ""
    val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
    val body = when {
        h > 0 && m > 0 -> "$h 小时 $m 分"
        h > 0 -> "$h 小时"
        m > 0 && s > 0 -> "$m 分 $s 秒"
        m > 0 -> "$m 分"
        else -> "$s 秒"
    }
    return (if (approx) "约 " else "") + body
}

/** 队列总时长（1.0.19）：口径同 fmtDuration，前缀「总时长」。 */
fun fmtQueueDuration(sec: Long, approx: Boolean): String {
    val body = fmtDuration(sec, approx)
    if (body.isEmpty()) return ""
    return if (approx) "总时长$body" else "总时长 $body"
}

fun fmtSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

/** 与空间版 fmtCount 一致：亿/万保留一位小数。 */
fun fmtCount(n: Long): String = when {
    n >= 100_000_000 -> "%.1f亿".format(n / 100_000_000.0)
    n >= 10_000 -> "%.1f万".format(n / 10_000.0)
    else -> n.toString()
}
