package com.tingxue.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * 本地存储：登录态/主题/飘雪/播放模式只存本机（MODE_PRIVATE），不上传任何服务器。
 * allowBackup=false，登录凭证不进云备份。
 */
object Store {
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("tingxue", Context.MODE_PRIVATE)
        Api.musicU = prefs.getString("musicU", "") ?: ""
    }

    // ---- 网易云登录态 ----
    var profile: Profile?
        get() {
            val raw = prefs.getString("profile", null) ?: return null
            return try {
                val o = JSONObject(raw)
                Profile(o.optLong("userId"), o.optString("nickname"), o.optString("avatar"))
            } catch (e: Exception) {
                null
            }
        }
        set(v) {
            if (v == null) prefs.edit().remove("profile").apply()
            else prefs.edit().putString(
                "profile",
                JSONObject().put("userId", v.userId).put("nickname", v.nickname)
                    .put("avatar", v.avatar).toString(),
            ).apply()
        }

    val isLoggedIn: Boolean get() = Api.musicU.isNotEmpty() && profile != null

    fun saveSession(musicU: String, profile: Profile?) {
        Api.musicU = musicU
        prefs.edit().putString("musicU", musicU).apply()
        this.profile = profile
    }

    fun logout() {
        Api.musicU = ""
        prefs.edit().remove("musicU").remove("profile").apply()
    }

    // ---- 偏好 ----
    /**
     * null=跟随系统（用户明确选择时），true=深色，false=浅色。
     * 未设置过时默认浅色（空间版同款），不再默认跟随系统。
     */
    var darkTheme: Boolean?
        get() = when (prefs.getString("theme", null)) {
            "dark" -> true; "light" -> false; "system" -> null; else -> false
        }
        set(v) = prefs.edit().putString(
            "theme", when (v) { true -> "dark"; false -> "light"; null -> "system" }
        ).apply()

    var snowEnabled: Boolean
        get() = prefs.getBoolean("snow", true)
        set(v) = prefs.edit().putBoolean("snow", v).apply()

    var playMode: PlayMode
        get() = PlayMode.entries.firstOrNull { it.name == prefs.getString("mode", null) }
            ?: PlayMode.SEQUENCE
        set(v) = prefs.edit().putString("mode", v.name).apply()

    // ---- 下载索引（JSON 数组字符串，Downloads 管理） ----
    var downloadsJson: String
        get() = prefs.getString("downloads", "[]") ?: "[]"
        set(v) = prefs.edit().putString("downloads", v).apply()
}
