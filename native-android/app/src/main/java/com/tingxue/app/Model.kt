package com.tingxue.app

import org.json.JSONObject

/** 音乐来源。实测 2026-12-20：网易云/酷我/B站可播；酷狗播放接口风控(err 30020)标灰；
 *  QQ 公开搜索无结果，标该源不可用。只播公开可播，不解锁 VIP。 */
enum class Source(val id: String, val label: String) {
    NETEASE("netease", "网易云"),
    KUGOU("kugou", "酷狗"),
    KUWO("kuwo", "酷我"),
    BILIBILI("bilibili", "B站"),
    QQ("qq", "QQ"),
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
    val albumId: String = "",      // 酷狗播放参数
    val albumAudioId: String = "",
) {
    val key: String get() = "${source.id}:$sid"

    fun toJson(): JSONObject = JSONObject().apply {
        put("source", source.id); put("sid", sid); put("title", title)
        put("artist", artist); put("album", album); put("cover", cover)
        put("durationSec", durationSec); put("playable", playable)
        put("reason", reason); put("greyed", greyed)
        put("albumId", albumId); put("albumAudioId", albumAudioId)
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
        )
    }
}

data class PlaylistInfo(
    val id: Long,
    val name: String,
    val cover: String,
    val trackCount: Int,
    val isLiked: Boolean = false, // specialType==5 「我喜欢的音乐」
)

data class Profile(val userId: Long, val nickname: String, val avatar: String)

data class LyricWord(val startSec: Float, val durSec: Float, val text: String)
data class LyricLine(val startSec: Float, val text: String, val words: List<LyricWord>? = null)

enum class PlayMode(val label: String) {
    SEQUENCE("顺序"), SHUFFLE("随机"), REPEAT_ONE("单曲循环");

    fun next() = entries[(ordinal + 1) % entries.size]
}

fun fmtTime(sec: Long): String {
    if (sec < 0) return "0:00"
    return "%d:%02d".format(sec / 60, sec % 60)
}

fun fmtSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
