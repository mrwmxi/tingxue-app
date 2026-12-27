package com.tingxue.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/**
 * 本地存储：登录态/主题/氛围/音质/音乐源/收藏/最近/搜索历史只存本机
 * （MODE_PRIVATE），不上传。allowBackup=false，登录凭证不进云备份。
 * 键名与空间版 localStorage 对齐语义（xy-theme/xy-sources/ncm-br 等）。
 */
object Store {
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("tingxue", Context.MODE_PRIVATE)
        // 旧版只存 MUSIC_U；新版存完整 session cookie（含 __csrf 等），
        // 与 actions.ts 一致：写操作需完整 cookie + PC 客户端 cookie。
        Api.sessionCookie = prefs.getString("sessionCookie", null)
            ?: prefs.getString("musicU", "")?.takeIf { it.isNotEmpty() }
                ?.let { "MUSIC_U=$it" } ?: ""
        Api.deviceId = prefs.getString("deviceId", null) ?: run {
            val bytes = ByteArray(16); SecureRandom().nextBytes(bytes)
            val id = bytes.joinToString("") { "%02x".format(it) }
            prefs.edit().putString("deviceId", id).apply(); id
        }
        Api.br = br
    }

    var profile: Profile?
        get() {
            val raw = prefs.getString("profile", null) ?: return null
            return try {
                val o = JSONObject(raw)
                Profile(o.optLong("userId"), o.optString("nickname"), o.optString("avatar"))
            } catch (e: Exception) { null }
        }
        set(v) {
            if (v == null) prefs.edit().remove("profile").apply()
            else prefs.edit().putString(
                "profile",
                JSONObject().put("userId", v.userId).put("nickname", v.nickname)
                    .put("avatar", v.avatar).toString(),
            ).apply()
        }

    val isLoggedIn: Boolean get() = Api.sessionCookie.contains("MUSIC_U=") && profile != null

    /** 保存完整 cookie（803 时先存凭证再取 profile，见 actions.ts qrCheckCore）。 */
    fun saveSession(cookie: String, profile: Profile?) {
        Api.sessionCookie = cookie
        prefs.edit().putString("sessionCookie", cookie).remove("musicU").apply()
        if (profile != null) this.profile = profile
    }

    fun logout() {
        Api.sessionCookie = ""
        prefs.edit().remove("sessionCookie").remove("musicU").remove("profile").apply()
    }

    /** null=跟随系统（空间版默认 auto），true=深色，false=浅色。 */
    var darkTheme: Boolean?
        get() = when (prefs.getString("theme", null)) {
            "dark" -> true; "light" -> false; else -> null
        }
        set(v) = prefs.edit().putString(
            "theme", when (v) { true -> "dark"; false -> "light"; null -> "system" }
        ).apply()

    // 氛围三开关（空间版 xy-atmosphere，默认全开）
    var snowEnabled: Boolean
        get() = prefs.getBoolean("snow", true)
        set(v) = prefs.edit().putBoolean("snow", v).apply()
    var vinylEnabled: Boolean
        get() = prefs.getBoolean("vinyl", true)
        set(v) = prefs.edit().putBoolean("vinyl", v).apply()
    var glowEnabled: Boolean
        get() = prefs.getBoolean("glow", true)
        set(v) = prefs.edit().putBoolean("glow", v).apply()

    /** 锁屏/通知栏副行显示当前歌词行（默认开，与 iOS 同步）。 */
    var lockLyricsEnabled: Boolean
        get() = prefs.getBoolean("lockLyrics", true)
        set(v) = prefs.edit().putBoolean("lockLyrics", v).apply()

    /** 均衡器预设 id（1.0.16，见 Features.kt EqPreset；默认平坦=关）。 */
    var eqPreset: String
        get() = prefs.getString("eqPreset", "flat") ?: "flat"
        set(v) = prefs.edit().putString("eqPreset", v).apply()

    /** 播放倍速（1.0.19：安卓此前重启回 1x，对齐 iOS xy-rate 记忆；
     *  只接受播放页提供的 0.75–2 档位范围，脏值回 1x）。 */
    var playRate: Float
        get() = prefs.getFloat("playRate", 1f).takeIf { it in 0.75f..2f } ?: 1f
        set(v) = prefs.edit()
            .putFloat("playRate", v.coerceIn(0.75f, 2f)).apply()

    /** 大字歌词模式（1.0.16，播放页歌词字号放大，默认关）。 */
    var bigLyrics: Boolean
        get() = prefs.getBoolean("bigLyrics", false)
        set(v) = prefs.edit().putBoolean("bigLyrics", v).apply()

    /** 炫彩特效总开关（1.0.16：封面取色流动背景/频谱律动条/
     *  歌词页粒子飘雪/节日彩蛋；默认开，低帧节流，设置可关）。 */
    var fxEnabled: Boolean
        get() = prefs.getBoolean("fx", true)
        set(v) = prefs.edit().putBoolean("fx", v).apply()

    /** 播放音质 br（空间版 ncm-br，默认 320000；128/192/320/999k）。 */
    var br: Int
        get() = prefs.getInt("br", 320000)
        set(v) { prefs.edit().putInt("br", v).apply(); Api.br = v }

    /** 启用的音乐源（空间版 xy-sources，至少留一个）。
     *  新源默认开：sourcesKnown 记「已见过的源」；老用户没有这个键，
     *  按加汽水之前的六源算已见，汽水自动启用一次并落盘；
     *  之后用户关掉不会再被打开。 */
    var enabledSources: List<Source>
        get() {
            val all = Source.entries.filter { it != Source.LOCAL }
            val raw = prefs.getString("sources", null) ?: return all
            val saved = raw.split(",").map { it.trim() }
            val valid = all.filter { it.id in saved }
            if (valid.isEmpty()) return all
            val legacy = listOf("netease", "qq", "bilibili", "kugou", "kuwo", "migu")
            val known = prefs.getString("sourcesKnown", null)
                ?.split(",")?.map { it.trim() } ?: legacy
            val fresh = all.filter { it.id !in known }
            if (fresh.isEmpty()) return valid
            val merged = all.filter { it in valid || it in fresh }
            prefs.edit()
                .putString("sources", merged.joinToString(",") { it.id })
                .putString("sourcesKnown", all.joinToString(",") { it.id })
                .apply()
            return merged
        }
        set(v) {
            val all = Source.entries.filter { it != Source.LOCAL }
            prefs.edit()
                .putString("sources", v.joinToString(",") { it.id })
                .putString("sourcesKnown", all.joinToString(",") { it.id })
                .apply()
        }

    var playMode: PlayMode
        get() = PlayMode.entries.firstOrNull { it.name == prefs.getString("mode", null) }
            ?: PlayMode.SEQUENCE
        set(v) = prefs.edit().putString("mode", v.name).apply()

    // 我的收藏（本机，不依赖登录；空间版存服务端 collection 表）
    var collection: List<Track>
        get() = loadTracks("collection")
        set(v) = saveTracks("collection", v)

    // 最近播放（本机，空间版 xy-recent，上限 50）
    var recent: List<Track>
        get() = loadTracks("recent")
        set(v) = saveTracks("recent", v.take(50))

    fun rememberRecent(track: Track) {
        recent = listOf(track) + recent.filter { it.key != track.key }
        // 1.0.16 听歌报告/足迹：本机播放次数 + 按日计数（只存本机；
        // 此前版本没有次数数据，报告页如实标注「自 1.0.16 起累计」）
        try {
            val counts = JSONObject(prefs.getString("playCounts", "{}") ?: "{}")
            counts.put(track.key, counts.optInt(track.key) + 1)
            if (counts.length() > 600) {
                // 防无限膨胀：只留次数最高的 500 首
                val keep = counts.keys().asSequence()
                    .sortedByDescending { counts.optInt(it) }.take(500).toSet()
                counts.keys().asSequence().toList()
                    .filter { it !in keep }.forEach { counts.remove(it) }
            }
            val days = JSONObject(prefs.getString("playDays", "{}") ?: "{}")
            val today = java.time.LocalDate.now().toString()
            days.put(today, days.optInt(today) + 1)
            if (days.length() > 400) {
                days.keys().asSequence().toList().sorted()
                    .dropLast(366).forEach { days.remove(it) }
            }
            prefs.edit()
                .putString("playCounts", counts.toString())
                .putString("playDays", days.toString())
                .apply()
        } catch (e: Exception) { /* 统计失败不影响播放 */ }
    }

    /** 本机每首歌播放次数（key=Track.key，1.0.16 起累计）。 */
    fun playCounts(): Map<String, Int> = try {
        val o = JSONObject(prefs.getString("playCounts", "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optInt(it) }.filterValues { it > 0 }
    } catch (e: Exception) { emptyMap() }

    /** 本机按日播放次数（yyyy-MM-dd -> 次数，1.0.16 起累计）。 */
    fun playDays(): Map<String, Int> = try {
        val o = JSONObject(prefs.getString("playDays", "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optInt(it) }.filterValues { it > 0 }
    } catch (e: Exception) { emptyMap() }

    // 搜索历史（空间版 xy-search-history，上限 12）
    var searchHistory: List<String>
        get() = try {
            val a = JSONArray(prefs.getString("searchHistory", "[]"))
            (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }
        } catch (e: Exception) { emptyList() }
        set(v) {
            val a = JSONArray(); v.take(12).forEach { a.put(it) }
            prefs.edit().putString("searchHistory", a.toString()).apply()
        }

    fun rememberSearch(word: String) {
        val w = word.trim(); if (w.isEmpty()) return
        searchHistory = listOf(w) + searchHistory.filter { it != w }
    }

    private fun loadTracks(key: String): List<Track> = try {
        val a = JSONArray(prefs.getString(key, "[]"))
        (0 until a.length()).mapNotNull {
            try { Track.fromJson(a.getJSONObject(it)) } catch (e: Exception) { null }
        }
    } catch (e: Exception) { emptyList() }

    private fun saveTracks(key: String, tracks: List<Track>) {
        val a = JSONArray(); tracks.forEach { a.put(it.toJson()) }
        prefs.edit().putString(key, a.toString()).apply()
    }

    var downloadsJson: String
        get() = prefs.getString("downloads", "[]") ?: "[]"
        set(v) = prefs.edit().putString("downloads", v).apply()
}
