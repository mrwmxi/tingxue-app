package com.tingxue.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 多源公开接口（免登录搜索；只播公开可播内容，不解锁 VIP）。
 * 逐源实测 2026-12-20（本地逐源请求 + Range 探流）：
 *  - 网易云 cloudsearch / 歌词 / 扫码 unikey：通；外链 302 跳 http://m7|m801.music.126.net
 *    （明文只放行该域名）；封面 http://p*.music.126.net 可升级 HTTPS，已升级
 *  - 酷狗搜索只有 HTTP（mobilecdn 的 HTTPS 直接断连）；封面在 trans_param.union_cover
 *    （旧代码读不存在的 imgurl，封面一直为空，已修）；播放 getdata err_code 30020
 *    （风控/付费）：标灰，点播如实报错
 *  - 酷我搜索 + anti.s 取流 HTTPS 均通（已切 HTTPS），流为 https://kw-lw.kuwo.cn
 *  - B站 search/all/v2（需 buvid3）+ view + playurl dash：通；选最高码率音频流，
 *    优先 bilivideo 备用节点，流带 Referer 头；封面升级 HTTPS
 *  - QQ 歌曲搜索：HTTP 500 空响应：该源标不可用，保留代码路径
 */
object Api {
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        // 网易云外链 https -> http://*.music.126.net 必须跟跨协议重定向
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    /** 实测可升级 HTTPS 的封面域名，避免无谓明文请求。 */
    private val httpsCoverHosts = listOf(
        "music.126.net", "hdslb.com", "kugou.com", "kuwo.cn", "gtimg.cn",
    )

    fun httpsUpgrade(url: String): String {
        if (!url.startsWith("http://")) return url
        val host = url.removePrefix("http://").substringBefore("/").substringBefore(":")
        return if (httpsCoverHosts.any { host == it || host.endsWith(".$it") }) {
            "https://" + url.removePrefix("http://")
        } else url
    }

    @Volatile var musicU: String = ""

    private fun neteaseCookie() =
        "appver=2.9.7; os=pc; channel=netease; osver=Microsoft-Windows-10-Professional-build-19045-64bit" +
            if (musicU.isNotEmpty()) "; MUSIC_U=$musicU" else ""

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun strip(s: String) = s.replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&amp;", "&").trim()

    private data class Resp(val body: String, val setCookie: String)

    private fun request(
        url: String,
        headers: Map<String, String> = emptyMap(),
        form: Map<String, String>? = null,
    ): Resp {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        if (form != null) {
            val fb = FormBody.Builder()
            form.forEach { (k, v) -> fb.add(k, v) }
            b.post(fb.build())
        }
        http.newCall(b.build()).execute().use { r ->
            val body = r.body?.string() ?: ""
            val sc = r.headers("Set-Cookie").joinToString(";")
            if (!r.isSuccessful && body.isEmpty()) throw Exception("HTTP ${r.code}")
            return Resp(body, sc)
        }
    }

    private fun neteaseHeaders() = mapOf(
        "Referer" to "https://music.163.com/",
        "Cookie" to neteaseCookie(),
    )

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    // ---------------- 搜索 ----------------

    data class SourceResult(val ok: Boolean, val tracks: List<Track>, val error: String = "")

    /** 逐源并行，单源失败只标该源；onSource 在每源返回时回调（主线程外，调用方切回）。 */
    suspend fun searchAll(keyword: String, onSource: (Source, SourceResult) -> Unit) = coroutineScope {
        val jobs = listOf(Source.NETEASE, Source.KUGOU, Source.KUWO, Source.BILIBILI, Source.QQ).map { src ->
            async {
                val r = try {
                    SourceResult(true, searchOne(src, keyword))
                } catch (e: Exception) {
                    SourceResult(false, emptyList(), e.message ?: "请求失败")
                }
                onSource(src, r)
                r
            }
        }
        jobs.awaitAll()
    }

    private suspend fun searchOne(src: Source, kw: String): List<Track> = io {
        when (src) {
            Source.NETEASE -> searchNetease(kw)
            Source.KUGOU -> searchKugou(kw)
            Source.KUWO -> searchKuwo(kw)
            Source.BILIBILI -> searchBilibili(kw)
            Source.QQ -> searchQQ(kw)
            Source.LOCAL -> emptyList()
        }
    }

    private fun neteaseTrack(s: JSONObject): Track {
        val fee = s.optInt("fee")
        val st = s.optJSONObject("privilege")?.optInt("st", 0) ?: 0
        val ar = s.optJSONArray("ar") ?: s.optJSONArray("artists")
        val al = s.optJSONObject("al") ?: s.optJSONObject("album")
        return Track(
            source = Source.NETEASE,
            sid = s.optLong("id").toString(),
            title = s.optString("name"),
            artist = ar?.let { a -> (0 until a.length()).joinToString(" / ") { a.getJSONObject(it).optString("name") } } ?: "",
            album = al?.optString("name") ?: "",
            cover = httpsUpgrade(al?.optString("picUrl") ?: ""),
            durationSec = ((s.optLong("dt").takeIf { it > 0 } ?: s.optLong("duration")) / 1000).toInt(),
            playable = fee != 1 && st != -100,
            reason = when {
                fee == 1 -> "VIP/付费歌曲，公开接口不可播"
                st == -100 -> "无版权/已下架"
                else -> ""
            },
        )
    }

    private fun searchNetease(kw: String): List<Track> {
        val r = request(
            "https://music.163.com/api/cloudsearch/pc?s=${enc(kw)}&type=1&offset=0&limit=30",
            neteaseHeaders(),
        )
        val songs = JSONObject(r.body).optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        return (0 until songs.length()).map { neteaseTrack(songs.getJSONObject(it)) }
    }

    private fun searchKugou(kw: String): List<Track> {
        // 酷狗搜索只有 HTTP（HTTPS 实测断连），明文只放行 kugou.com 域名
        val r = request(
            "http://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=${enc(kw)}&page=1&pagesize=30&showtype=1",
            mapOf("Referer" to "https://www.kugou.com/"),
        )
        val info = JSONObject(r.body).optJSONObject("data")?.optJSONArray("info") ?: return emptyList()
        return (0 until info.length()).map { i ->
            val s = info.getJSONObject(i)
            Track(
                source = Source.KUGOU,
                sid = s.optString("hash"),
                title = strip(s.optString("songname")),
                artist = s.optString("singername"),
                album = s.optString("album_name"),
                // 封面在 trans_param.union_cover（无 imgurl 字段，旧读法一直为空）
                cover = httpsUpgrade(
                    s.optJSONObject("trans_param")?.optString("union_cover")
                        ?.replace("{size}", "400") ?: s.optString("imgurl").replace("{size}", "400")
                ),
                durationSec = s.optInt("duration"),
                playable = true,
                greyed = true, // 播放接口风控，标灰；点播仍尝试并如实报错
                reason = "酷狗播放接口风控中，可能不可播",
                albumId = s.optString("album_id"),
                albumAudioId = s.optString("album_audio_id"),
            )
        }
    }

    private fun searchKuwo(kw: String): List<Track> {
        val r = request(
            "https://search.kuwo.cn/r.s?all=${enc(kw)}&ft=music&itemset=web_2013&client=kt&pn=0&rn=30&rformat=json&encoding=utf8",
            mapOf("Referer" to "https://www.kuwo.cn/"),
        )
        // 酷我返回单引号伪 JSON
        val d = JSONObject(r.body.replace('\'', '"'))
        val list = d.optJSONArray("abslist") ?: return emptyList()
        return (0 until list.length()).map { i ->
            val s = list.getJSONObject(i)
            val rid = s.optString("MUSICRID").removePrefix("MUSIC_").ifEmpty { s.optString("DC_TARGETID") }
            val picShort = s.optString("web_albumpic_short")
            Track(
                source = Source.KUWO,
                sid = rid,
                title = strip(s.optString("SONGNAME").ifEmpty { s.optString("NAME") }),
                artist = s.optString("ARTIST"),
                album = s.optString("ALBUM"),
                cover = if (picShort.isNotEmpty()) "https://img1.kuwo.cn/star/albumcover/$picShort" else "",
                durationSec = s.optString("DURATION").toIntOrNull() ?: 0,
            )
        }
    }

    private val biliHeaders = mapOf(
        "Referer" to "https://www.bilibili.com/",
        "Cookie" to "buvid3=tingxue-android-client",
    )

    private fun searchBilibili(kw: String): List<Track> {
        val r = request(
            "https://api.bilibili.com/x/web-interface/search/all/v2?keyword=${enc(kw)}&page=1",
            biliHeaders,
        )
        val results = JSONObject(r.body).optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
        var vids: org.json.JSONArray? = null
        for (i in 0 until results.length()) {
            val o = results.getJSONObject(i)
            if (o.optString("result_type") == "video") vids = o.optJSONArray("data")
        }
        vids ?: return emptyList()
        return (0 until vids.length()).map { i ->
            val v = vids.getJSONObject(i)
            val pic = v.optString("pic")
            Track(
                source = Source.BILIBILI,
                sid = v.optString("bvid"),
                title = strip(v.optString("title")),
                artist = v.optString("author"),
                album = "B站视频音频",
                cover = httpsUpgrade(if (pic.startsWith("//")) "https:$pic" else pic),
            )
        }
    }

    private fun searchQQ(kw: String): List<Track> {
        val r = request(
            "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?ct=24&qqmusic_ver=1298&new_json=1" +
                "&remoteplace=txt.yqq.song&t=0&aggr=1&cr=1&p=1&n=30&w=${enc(kw)}&format=json",
            mapOf("Referer" to "https://y.qq.com/"),
        )
        if (r.body.isBlank()) throw Exception("QQ 源不可用（公开搜索无响应）")
        val list = JSONObject(r.body).optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list")
        if (list == null || list.length() == 0) throw Exception("QQ 源不可用（公开搜索无结果）")
        return (0 until list.length()).map { i ->
            val s = list.getJSONObject(i)
            val albumMid = s.optJSONObject("album")?.optString("mid") ?: ""
            Track(
                source = Source.QQ,
                sid = s.optString("mid"),
                title = s.optString("name").ifEmpty { s.optString("songname") },
                artist = s.optJSONArray("singer")?.let { a ->
                    (0 until a.length()).joinToString(" / ") { a.getJSONObject(it).optString("name") }
                } ?: "",
                album = s.optJSONObject("album")?.optString("name") ?: "",
                cover = if (albumMid.isNotEmpty())
                    "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg" else "",
                durationSec = s.optInt("interval"),
                playable = false,
                reason = "QQ 播放需 vkey，公开接口暂不可播",
            )
        }
    }

    // ---------------- 播放地址 ----------------

    data class Resolved(val url: String, val headers: Map<String, String> = emptyMap())

    suspend fun resolvePlayUrl(track: Track): Resolved = io {
        when (track.source) {
            Source.NETEASE -> {
                if (!track.playable) throw Exception(track.reason.ifEmpty { "不可播" })
                // 外链会 302 到 http://*.music.126.net，数据源需允许跨协议重定向
                Resolved(
                    "https://music.163.com/song/media/outer/url?id=${track.sid}.mp3",
                    mapOf("Referer" to "https://music.163.com/", "User-Agent" to UA),
                )
            }
            Source.KUWO -> {
                val r = request(
                    "https://antiserver.kuwo.cn/anti.s?type=convert_url&rid=${track.sid}&format=mp3&response=url",
                    mapOf("Referer" to "https://www.kuwo.cn/"),
                )
                val url = r.body.trim()
                if (!url.startsWith("http")) throw Exception("酷我未返回播放地址")
                Resolved(url)
            }
            Source.KUGOU -> {
                val mid = "tingxue" + (10000000..99999999).random()
                val r = request(
                    "https://wwwapi.kugou.com/yy/index.php?r=play/getdata&hash=${track.sid}" +
                        "&album_id=${track.albumId.ifEmpty { "0" }}&album_audio_id=${track.albumAudioId.ifEmpty { "0" }}" +
                        "&mid=$mid&platid=4",
                    mapOf("Referer" to "https://www.kugou.com/", "Cookie" to "kg_mid=$mid"),
                )
                val d = JSONObject(r.body)
                val url = d.optJSONObject("data")?.optString("play_url")
                    ?.ifEmpty { d.optJSONObject("data")?.optString("play_backup_url") } ?: ""
                if (url.isEmpty()) {
                    val err = d.optInt("err_code", -1)
                    throw Exception("酷狗不可播（err $err，多为付费/风控）")
                }
                Resolved(url)
            }
            Source.BILIBILI -> {
                val view = JSONObject(
                    request("https://api.bilibili.com/x/web-interface/view?bvid=${track.sid}", biliHeaders).body
                )
                val cid = view.optJSONObject("data")?.optLong("cid") ?: 0L
                if (cid == 0L) throw Exception("B站视频信息获取失败")
                val play = JSONObject(
                    request(
                        "https://api.bilibili.com/x/player/playurl?bvid=${track.sid}&cid=$cid&qn=16&fnval=16&fourk=1",
                        biliHeaders,
                    ).body
                )
                val data = play.optJSONObject("data")
                // 选最高码率的公开音频流（默认第一条是最低码率 64k）
                val audios = data?.optJSONObject("dash")?.optJSONArray("audio")
                var best: JSONObject? = null
                if (audios != null) {
                    for (i in 0 until audios.length()) {
                        val a = audios.optJSONObject(i) ?: continue
                        if (best == null || a.optInt("bandwidth") > best.optInt("bandwidth")) best = a
                    }
                }
                val baseUrl = best?.optString("baseUrl")?.ifEmpty { null }
                    ?: best?.optString("base_url")?.ifEmpty { null }
                // 备用节点优先 bilivideo 域名（国内直连通常更稳），无则用主地址
                val backups = best?.optJSONArray("backupUrl") ?: best?.optJSONArray("backup_url")
                var backup: String? = null
                if (backups != null) {
                    for (i in 0 until backups.length()) {
                        val u = backups.optString(i)
                        if (u.contains("bilivideo.com")) { backup = u; break }
                        if (backup == null && u.isNotEmpty()) backup = u
                    }
                }
                val audio = backup ?: baseUrl
                    ?: data?.optJSONArray("durl")?.optJSONObject(0)?.optString("url")
                    ?: ""
                if (audio.isEmpty()) throw Exception("B站未返回音频流")
                // B站流需 Referer，ExoPlayer 数据源带头（原生版可设头，不再 403）
                Resolved(audio, mapOf("Referer" to "https://www.bilibili.com/", "User-Agent" to UA))
            }
            Source.QQ -> throw Exception(track.reason.ifEmpty { "QQ 源暂不可播" })
            Source.LOCAL -> Resolved(track.sid)
        }
    }

    // ---------------- 歌词 ----------------

    /** 网易云逐字 yrc 优先；其余源暂无公开歌词，返回 null 优雅空状态。 */
    suspend fun fetchLyrics(track: Track): Pair<String, String>? = io {
        if (track.source != Source.NETEASE) return@io null
        val r = request(
            "https://music.163.com/api/song/lyric/v1?id=${track.sid}&cp=false&tv=0&lv=0&rv=0&kv=0&yv=0&ytv=0&yrv=0",
            neteaseHeaders(),
        )
        val d = JSONObject(r.body)
        val yrc = d.optJSONObject("yrc")?.optString("lyric") ?: ""
        val lrc = d.optJSONObject("lrc")?.optString("lyric") ?: ""
        if (yrc.isEmpty() && lrc.isEmpty()) null else yrc to lrc
    }

    // ---------------- 网易云账号（扫码登录） ----------------

    suspend fun qrUnikey(): String = io {
        val r = request(
            "https://music.163.com/api/login/qrcode/unikey",
            neteaseHeaders(), form = mapOf("type" to "1"),
        )
        val key = JSONObject(r.body).optString("unikey")
        if (key.isEmpty()) throw Exception("二维码 key 获取失败")
        key // 二维码在本地生成（ZXing），unikey 不发第三方
    }

    data class QrStatus(val code: Int, val message: String, val musicU: String, val profile: Profile?)

    suspend fun qrCheck(key: String): QrStatus = io {
        val r = request(
            "https://music.163.com/api/login/qrcode/client/login",
            neteaseHeaders(), form = mapOf("type" to "1", "key" to key),
        )
        val d = JSONObject(r.body)
        // 800 过期 / 801 等待扫码 / 802 已扫待确认 / 803 成功（cookie 在 Set-Cookie 或 body）
        var cookie = d.optString("cookie")
        if (cookie.isEmpty()) cookie = r.setCookie
        val m = Regex("MUSIC_U=([^;]+)").find(cookie)
        QrStatus(
            code = d.optInt("code"),
            message = d.optString("message"),
            musicU = m?.groupValues?.get(1) ?: "",
            profile = d.optJSONObject("profile")?.let { parseProfile(it) },
        )
    }

    private fun parseProfile(p: JSONObject) = Profile(
        userId = p.optLong("userId"),
        nickname = p.optString("nickname"),
        avatar = httpsUpgrade(p.optString("avatarUrl")),
    )

    suspend fun fetchProfile(): Profile? = io {
        val r = request("https://music.163.com/api/nuser/account/get", neteaseHeaders())
        JSONObject(r.body).optJSONObject("profile")?.let { parseProfile(it) }
    }

    suspend fun fetchUserPlaylists(uid: Long): List<PlaylistInfo> = io {
        val r = request(
            "https://music.163.com/api/user/playlist/?offset=0&limit=200&uid=$uid",
            neteaseHeaders(),
        )
        val list = JSONObject(r.body).optJSONArray("playlist") ?: return@io emptyList()
        (0 until list.length()).map { i ->
            val p = list.getJSONObject(i)
            PlaylistInfo(
                id = p.optLong("id"),
                name = p.optString("name"),
                cover = httpsUpgrade(p.optString("coverImgUrl")),
                trackCount = p.optInt("trackCount"),
                isLiked = p.optInt("specialType") == 5,
            )
        }
    }

    suspend fun fetchPlaylistTracks(id: Long): List<Track> = io {
        val r = request("https://music.163.com/api/v6/playlist/detail?id=$id&n=1000", neteaseHeaders())
        val tracks = JSONObject(r.body).optJSONObject("playlist")?.optJSONArray("tracks")
            ?: return@io emptyList()
        (0 until tracks.length()).map { neteaseTrack(tracks.getJSONObject(it)) }
    }

    /** 圣诞歌单卡：公开歌单搜索（免登录），首页展示真实封面，点击进歌单。 */
    suspend fun fetchChristmasPlaylists(): List<PlaylistInfo> = io {
        val r = request(
            "https://music.163.com/api/cloudsearch/pc?s=${enc("圣诞")}&type=1000&offset=0&limit=8",
            neteaseHeaders(),
        )
        val list = JSONObject(r.body).optJSONObject("result")?.optJSONArray("playlists")
            ?: return@io emptyList()
        (0 until list.length()).map { i ->
            val p = list.getJSONObject(i)
            PlaylistInfo(
                id = p.optLong("id"),
                name = p.optString("name"),
                cover = httpsUpgrade(p.optString("coverImgUrl")),
                trackCount = p.optInt("trackCount"),
            )
        }
    }

    suspend fun fetchDailyRecommend(): List<Track> = io {
        val r = request("https://music.163.com/api/v1/discovery/recommend/songs", neteaseHeaders())
        val list = JSONObject(r.body).optJSONArray("recommend") ?: return@io emptyList()
        (0 until list.length()).map { neteaseTrack(list.getJSONObject(it)) }
    }

    /** 红心：写操作带 PC cookie 防风控，错误显形（不吞）。 */
    suspend fun likeSong(songId: String, like: Boolean) = io {
        val r = request(
            "https://music.163.com/api/song/like?alg=itembased&trackId=$songId&like=$like&time=3",
            neteaseHeaders(), form = emptyMap(),
        )
        val d = JSONObject(r.body)
        if (d.optInt("code") != 200) {
            throw Exception(d.optString("message").ifEmpty { "红心失败 code=${d.optInt("code")}" })
        }
    }

    suspend fun fetchLikedIds(uid: Long): Set<Long> = io {
        val r = request("https://music.163.com/api/song/like/get?uid=$uid", neteaseHeaders())
        val ids = JSONObject(r.body).optJSONArray("ids") ?: return@io emptySet()
        (0 until ids.length()).map { ids.optLong(it) }.toSet()
    }

    /**
     * 私人 FM：/api/v1/radio/get（2026-12-20 未登录实测 code=200，data 为旧式歌曲对象，
     * 单次常只回 1 首）。连取数次去重凑成队列；登录后为个人口味。
     */
    suspend fun fetchPersonalFm(): List<Track> = io {
        val out = LinkedHashMap<String, Track>()
        repeat(8) {
            val r = request("https://music.163.com/api/v1/radio/get", neteaseHeaders())
            val d = JSONObject(r.body)
            val data = d.optJSONArray("data") ?: return@repeat
            var added = 0
            for (i in 0 until data.length()) {
                val t = neteaseTrack(data.getJSONObject(i))
                if (t.sid.isNotEmpty() && t.sid != "0" && !out.containsKey(t.key)) {
                    out[t.key] = t; added++
                }
            }
            if (out.size >= 20 || added == 0) return@io out.values.toList()
        }
        out.values.toList()
    }

    /**
     * 听歌排行：/api/v1/play/record?type=1 本周 / type=0 全部（需本人登录态，
     * 未登录/他人 uid 实测 code=-2 无权限）。按播放次数降序如实展示。
     */
    suspend fun fetchPlayRecord(uid: Long, weekly: Boolean = true): List<Track> = io {
        val type = if (weekly) 1 else 0
        val r = request(
            "https://music.163.com/api/v1/play/record?uid=$uid&type=$type",
            neteaseHeaders(),
        )
        val d = JSONObject(r.body)
        if (d.optInt("code") != 200) {
            throw Exception(d.optString("msg").ifEmpty { "听歌排行不可用 code=${d.optInt("code")}" })
        }
        val list = d.optJSONArray(if (weekly) "weekData" else "allData")
            ?: return@io emptyList()
        (0 until list.length()).map { i ->
            val item = list.getJSONObject(i)
            val song = item.optJSONObject("song") ?: item
            val playCount = item.optInt("playCount")
            val t = neteaseTrack(song)
            if (playCount > 0) t.copy(album = listOf(t.album, "听过 $playCount 次")
                .filter { it.isNotEmpty() }.joinToString(" · ")) else t
        }
    }

    /**
     * 心动模式：/api/playmode/intelligence/list，以红心歌单里一首为种子生成相似队列
     * （需登录 + 有效歌单 id）。失败抛错，UI 回退为红心随机并如实提示。
     */
    suspend fun fetchIntelligence(songId: String, playlistId: Long): List<Track> = io {
        val r = request(
            "https://music.163.com/api/playmode/intelligence/list" +
                "?songId=$songId&playlistId=$playlistId&startMusicId=$songId&count=30",
            neteaseHeaders(),
        )
        val d = JSONObject(r.body)
        val data = d.optJSONArray("data")
        if (data == null || data.length() == 0) {
            throw Exception(d.optString("message").ifEmpty { "心动模式暂不可用" })
        }
        (0 until data.length()).map { i ->
            val item = data.getJSONObject(i)
            neteaseTrack(item.optJSONObject("songInfo") ?: item)
        }
    }
}
