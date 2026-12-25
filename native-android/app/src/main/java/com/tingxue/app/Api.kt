package com.tingxue.app

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 与空间版 server/src/actions.ts 对齐的接口层（1.0.7）：
 *  - 网易云走 weapi（AES-128-CBC 双层 + RSA raw，参数/路径照 actions.ts 抄），
 *    PC 客户端 cookie：os=pc; appver=3.0.0; deviceId=<稳定>; channel=netease;
 *    osver=Microsoft-Windows-10-Professional-build-22631-64bit；
 *    QR 用 os=pc; appver=3.0.0; deviceId，type=3；csrf_token 取 __csrf + timestamp 防缓存。
 *  - 只播账号有权/公开可播内容，不解锁 VIP；写操作错误显形（message+code）。
 *  - 多源顺序：网易云/QQ音乐/B站/酷狗/酷我/咪咕/波点/汽水，前六源参数照 actions.ts 多源段；
 *    汽水走车机开放搜索 + 公开元数据（seo_track），未登录免费曲完整 m4a、
 *    会员曲只有试听片段，如实标「试听」，不解密、不冒充完整。
 */
object Api {
    private const val UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Edg/124.0.0.0"

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile var sessionCookie: String = ""
    @Volatile var deviceId: String = ""
    @Volatile var br: Int = 320000
    val loggedIn: Boolean get() = sessionCookie.contains("MUSIC_U=")

    private val httpsHosts = listOf(
        "music.126.net", "hdslb.com", "kugou.com", "kuwo.cn", "gtimg.cn", "migu.cn",
    )

    fun httpsUpgrade(url: String): String {
        if (!url.startsWith("http://")) return url
        val host = url.removePrefix("http://").substringBefore("/").substringBefore(":")
        return if (httpsHosts.any { host == it || host.endsWith(".$it") }) {
            "https://" + url.removePrefix("http://")
        } else url
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun strip(s: String) = s.replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").trim()

    private data class Resp(val body: String, val setCookies: List<String>, val code: Int)

    private fun request(
        url: String,
        headers: Map<String, String> = emptyMap(),
        form: Map<String, String>? = null,
        jsonBody: String? = null,
    ): Resp {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        when {
            form != null -> {
                val fb = FormBody.Builder(); form.forEach { (k, v) -> fb.add(k, v) }
                b.post(fb.build())
            }
            jsonBody != null -> b.post(jsonBody.toRequestBody("application/json".toMediaType()))
        }
        http.newCall(b.build()).execute().use { r ->
            return Resp(r.body?.string() ?: "", r.headers("Set-Cookie"), r.code)
        }
    }

    /** 原始字节版（咪咕 listen-url 响应是混淆字节，不能先转 String）。 */
    private fun requestBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        headers.forEach { (k, v) -> b.header(k, v) }
        http.newCall(b.build()).execute().use { r -> return r.body?.bytes() ?: ByteArray(0) }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    // ---------------- weapi（照 actions.ts） ----------------

    private const val IV = "0102030405060708"
    private const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
    private val RSA_MODULUS = BigInteger(
        "e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7",
        16,
    )

    private fun aesEncrypt(text: String, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(IV.toByteArray(Charsets.UTF_8)),
        )
        return Base64.encodeToString(cipher.doFinal(text.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun rsaEncryptRaw(secret: String): String {
        val reversed = secret.reversed()
        var message = BigInteger.ZERO
        for (ch in reversed) message = message.shiftLeft(8).add(BigInteger.valueOf(ch.code.toLong()))
        return message.modPow(BigInteger.valueOf(65537), RSA_MODULUS)
            .toString(16).padStart(256, '0')
    }

    private fun weapiEncrypt(data: JSONObject): Map<String, String> {
        val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val random = ByteArray(16); SecureRandom().nextBytes(random)
        val secret = random.map { alphabet[(it.toInt() and 0xFF) % alphabet.length] }.joinToString("")
        val params = aesEncrypt(aesEncrypt(data.toString(), PRESET_KEY), secret)
        return mapOf("params" to params, "encSecKey" to rsaEncryptRaw(secret))
    }

    private fun clientCookies(): Map<String, String> = linkedMapOf(
        "os" to "pc", "appver" to "3.0.0", "deviceId" to deviceId,
        "channel" to "netease",
        "osver" to "Microsoft-Windows-10-Professional-build-22631-64bit",
    )

    private fun withClientCookies(cookie: String): String {
        if (cookie.isEmpty()) return cookie
        val present = cookie.split(";").map { it.trim().substringBefore("=") }.toSet()
        val extra = clientCookies().filterKeys { it !in present }
            .map { "${it.key}=${it.value}" }
        return if (extra.isEmpty()) cookie else "$cookie; ${extra.joinToString("; ")}"
    }

    private fun qrClientCookie() = "os=pc; appver=3.0.0; deviceId=$deviceId"

    /** weapi POST；cookie 空=未登录（不带客户端 cookie，与 actions.ts 一致）。 */
    private fun weapi(path: String, data: JSONObject, cookie: String = sessionCookie): Resp {
        val full = withClientCookies(cookie)
        val csrf = Regex("(?:^|;\\s*)__csrf=([^;]+)").find(full)?.groupValues?.get(1) ?: ""
        val url = "https://music.163.com/weapi$path?csrf_token=${enc(csrf)}&timestamp=${System.currentTimeMillis()}"
        val headers = mutableMapOf(
            "Content-Type" to "application/x-www-form-urlencoded",
            "Referer" to "https://music.163.com",
        )
        if (full.isNotEmpty()) headers["Cookie"] = full
        val r = try {
            request(url, headers, form = weapiEncrypt(data))
        } catch (e: Exception) {
            throw Exception(
                if (e.message?.contains("timeout", true) == true) "接口响应超时，检查一下网络再重试"
                else "连不上音乐服务（${e.message}）"
            )
        }
        try { JSONObject(r.body) } catch (e: Exception) {
            throw Exception("音乐服务返回异常（HTTP ${r.code}），稍后再试")
        }
        return r
    }

    private fun weapiJson(path: String, data: JSONObject, cookie: String = sessionCookie): JSONObject =
        JSONObject(weapi(path, data, cookie).body)

    private fun writeResult(body: JSONObject, okMessage: String): String {
        if (body.optInt("code") == 200) return okMessage
        val msg = body.optString("message").ifEmpty { body.optString("msg") }
            .ifEmpty { "操作失败" }
        throw Exception("$msg（code ${body.opt("code") ?: "?"}），稍后再试")
    }

    // ---------------- 归一化（normalizeTrack/Playlist） ----------------

    fun neteaseTrack(s: JSONObject): Track {
        val priv = s.optJSONObject("privilege")
        val fee = s.optInt("fee")
        val pl = priv?.optInt("pl", -1) ?: -1
        val st = priv?.optInt("st", s.optInt("st")) ?: s.optInt("st")
        var playable = true; var reason = ""
        if (pl == 0) {
            playable = false
            reason = when {
                loggedIn -> "当前账号不可播（无版权或需要更高会员等级）"
                st < 0 && fee != 1 -> "暂无版权，当前账号不可播"
                fee == 1 -> "VIP 歌曲，登录后按你的账号权限播放"
                else -> "当前账号不可播（可能需要 VIP 或已下架）"
            }
        }
        val ar = s.optJSONArray("ar") ?: s.optJSONArray("artists")
        val al = s.optJSONObject("al") ?: s.optJSONObject("album")
        return Track(
            source = Source.NETEASE,
            sid = s.optLong("id").toString(),
            title = s.optString("name").ifEmpty { "未知歌曲" },
            artist = ar?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it).optString("name") }
                    .filter { it.isNotEmpty() }.joinToString(" / ")
            }?.ifEmpty { "未知歌手" } ?: "未知歌手",
            album = al?.optString("name") ?: "",
            // 封面多字段兜底（1.0.13 排行修复）：排行/歌手等接口的 song
            // 有时 al 只有 id/name、图在 album.picUrl / blurPicUrl /
            // song.picUrl / cover，只取 al.picUrl 会整列没封面。
            cover = httpsUpgrade(
                listOf(
                    al?.optString("picUrl") ?: "",
                    al?.optString("blurPicUrl") ?: "",
                    s.optJSONObject("album")?.optString("picUrl") ?: "",
                    s.optJSONObject("album")?.optString("blurPicUrl") ?: "",
                    s.optString("picUrl"),
                    s.optString("cover"),
                    s.optString("img1v1Url"),
                ).firstOrNull { it.isNotEmpty() } ?: ""
            ),
            durationSec = ((s.optLong("dt").takeIf { it > 0 } ?: s.optLong("duration")) / 1000).toInt(),
            playable = playable, reason = reason,
            albumId = (al?.optLong("id") ?: 0).takeIf { it > 0 }?.toString() ?: "",
            fee = fee,
            artistId = ar?.optJSONObject(0)?.optLong("id") ?: 0,
            mvId = s.optLong("mv").takeIf { it > 0 } ?: s.optLong("mvid"),
        )
    }

    private fun normalizePlaylist(p: JSONObject, myUid: Long = 0): PlaylistInfo {
        val creator = p.optJSONObject("creator")
        return PlaylistInfo(
            id = p.optLong("id"),
            name = p.optString("name").ifEmpty { "未命名歌单" },
            cover = httpsUpgrade(p.optString("coverImgUrl").ifEmpty { p.optString("picUrl") }),
            trackCount = p.optInt("trackCount"),
            isLiked = p.optInt("specialType") == 5,
            playCount = p.optLong("playCount"),
            creator = creator?.optString("nickname") ?: "",
            description = p.optString("description"),
            mine = myUid > 0 && p.optLong("userId") == myUid,
            creatorId = p.optLong("userId"),
            subscribed = p.optBoolean("subscribed"),
        )
    }

    private fun fetchTracksByIds(ids: List<Long>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val byId = HashMap<Long, Track>()
        ids.chunked(500).forEach { slice ->
            val c = slice.joinToString(",", "[", "]") { "{\"id\":$it}" }
            val body = weapiJson("/v3/song/detail", JSONObject().put("c", c))
            val privs = body.optJSONArray("privileges")
            val privMap = HashMap<Long, JSONObject>()
            if (privs != null) for (i in 0 until privs.length()) {
                val pr = privs.getJSONObject(i); privMap[pr.optLong("id")] = pr
            }
            val songs = body.optJSONArray("songs") ?: return@forEach
            for (i in 0 until songs.length()) {
                val s = songs.getJSONObject(i)
                privMap[s.optLong("id")]?.let { s.put("privilege", it) }
                val t = neteaseTrack(s); byId[t.sid.toLong()] = t
            }
        }
        return ids.mapNotNull { byId[it] }
    }

    suspend fun fetchSongDetail(ids: List<Long>): List<Track> = io { fetchTracksByIds(ids) }

    // ---------------- 搜索（多源） ----------------

    data class SourceResult(val ok: Boolean, val tracks: List<Track>, val error: String = "")

    suspend fun searchAll(
        keyword: String,
        sources: List<Source> = Source.entries.filter { it != Source.LOCAL },
        onSource: (Source, SourceResult) -> Unit,
    ) = coroutineScope {
        sources.map { src ->
            async {
                val r = try {
                    val tracks = searchOne(src, keyword)
                    SourceResult(true, tracks, if (tracks.isEmpty()) "没有结果" else "")
                } catch (e: Exception) {
                    SourceResult(false, emptyList(), e.message ?: "暂时不可用")
                }
                onSource(src, r); r
            }
        }.awaitAll()
    }

    private suspend fun searchOne(src: Source, kw: String): List<Track> = io {
        when (src) {
            Source.NETEASE -> searchNetease(kw)
            Source.QQ -> searchQq(kw)
            Source.BILIBILI -> searchBilibili(kw)
            Source.KUGOU -> searchKugou(kw)
            Source.KUWO -> searchKuwo(kw)
            Source.MIGU -> searchMigu(kw)
            Source.BODIAN -> searchBodian(kw)
            Source.QISHUI -> searchQishui(kw)
            Source.APPLE -> searchApple(kw)
            Source.YTMUSIC -> searchYtMusic(kw)
            Source.LOCAL -> emptyList()
        }
    }

    /** 网易云歌曲搜索：/cloudsearch/pc {s,type:1,limit:30,offset:0,total:true} */
    private fun searchNetease(kw: String): List<Track> =
        neteaseSearch(kw, 1, 0).first

    data class NeteaseSearchResult(
        val tracks: List<Track>, val playlists: List<PlaylistInfo>,
        val artists: List<ArtistInfo>, val albums: List<AlbumInfo>, val total: Int,
    )

    suspend fun searchNeteaseKind(kind: String, kw: String, offset: Int = 0): NeteaseSearchResult = io {
        val type = when (kind) { "playlist" -> 1000; "album" -> 10; "artist" -> 100; else -> 1 }
        val (tracks, body) = neteaseSearch(kw, type, offset)
        val result = body.optJSONObject("result") ?: JSONObject()
        val playlists = result.optJSONArray("playlists")?.let { a ->
            (0 until a.length()).map { normalizePlaylist(a.getJSONObject(it)) }
        } ?: emptyList()
        val artists = result.optJSONArray("artists")?.let { a ->
            (0 until a.length()).map { i ->
                val x = a.getJSONObject(i)
                ArtistInfo(
                    id = x.optLong("id"), name = x.optString("name"),
                    cover = httpsUpgrade(x.optString("picUrl").ifEmpty { x.optString("img1v1Url") }),
                    musicSize = x.optInt("musicSize"), albumSize = x.optInt("albumSize"),
                )
            }
        } ?: emptyList()
        val albums = result.optJSONArray("albums")?.let { a ->
            (0 until a.length()).map { normalizeAlbum(a.getJSONObject(it)) }
        } ?: emptyList()
        val total = listOf("songCount", "playlistCount", "artistCount", "albumCount")
            .firstNotNullOfOrNull { result.optInt(it).takeIf { v -> v > 0 } } ?: 0
        NeteaseSearchResult(tracks, playlists, artists, albums, total)
    }

    private fun neteaseSearch(kw: String, type: Int, offset: Int): Pair<List<Track>, JSONObject> {
        val body = weapiJson(
            "/cloudsearch/pc",
            JSONObject().put("s", kw).put("type", type).put("limit", 30)
                .put("offset", offset).put("total", true),
        )
        val result = body.optJSONObject("result")
        if (body.optInt("code") != 200 && result == null) {
            throw Exception("搜索失败（code ${body.opt("code") ?: "?"}），稍后再试")
        }
        val songs = result?.optJSONArray("songs") ?: return emptyList<Track>() to body
        return (0 until songs.length()).map { neteaseTrack(songs.getJSONObject(it)) } to body
    }

    private fun normalizeAlbum(a: JSONObject): AlbumInfo {
        val artist = a.optJSONObject("artist")
        val artists = a.optJSONArray("artists")
        return AlbumInfo(
            id = a.optLong("id"),
            name = a.optString("name").ifEmpty { "未命名专辑" },
            cover = httpsUpgrade(a.optString("picUrl").ifEmpty { a.optString("blurPicUrl") }),
            artist = artist?.optString("name")?.takeIf { it.isNotEmpty() }
                ?: artists?.let { arr ->
                    (0 until arr.length()).map { arr.getJSONObject(it).optString("name") }
                        .filter { it.isNotEmpty() }.joinToString(" / ")
                } ?: "",
            artistId = artist?.optLong("id") ?: 0,
            publishTime = a.optLong("publishTime"),
            trackCount = a.optInt("size").takeIf { it > 0 } ?: a.optInt("trackCount"),
            description = a.optString("description").take(600),
        )
    }

    // QQ音乐 smartbox（照 actions.ts searchQq）
    private fun searchQq(kw: String): List<Track> {
        val r = request(
            "https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg?key=${enc(kw)}&g_tk=5381&format=json",
            mapOf("Referer" to "https://y.qq.com"),
        )
        val data = JSONObject(r.body).optJSONObject("data") ?: return emptyList()
        val songs = data.optJSONObject("song")?.optJSONArray("itemlist") ?: return emptyList()
        val albums = data.optJSONObject("album")?.optJSONArray("itemlist")
        val albumPic = HashMap<String, String>()
        if (albums != null) for (i in 0 until albums.length()) {
            val a = albums.getJSONObject(i); albumPic[a.optString("name")] = a.optString("pic")
        }
        return (0 until songs.length()).mapNotNull { i ->
            val s = songs.getJSONObject(i)
            val mid = s.optString("mid"); if (mid.isEmpty()) return@mapNotNull null
            Track(
                source = Source.QQ, sid = mid,
                title = strip(s.optString("name")).ifEmpty { "未知歌曲" },
                artist = strip(s.optString("singer")).ifEmpty { "未知歌手" },
                cover = httpsUpgrade(albumPic[s.optString("name")] ?: ""),
            )
        }
    }

    // B站：finger/spi 取 buvid3/4 缓存 6h，412 刷新重试（照 actions.ts biliGet）
    @Volatile private var biliCookie = ""
    @Volatile private var biliCookieAt = 0L

    private fun getBiliCookie(): String {
        if (biliCookie.isNotEmpty() && System.currentTimeMillis() - biliCookieAt < 6 * 3600_000) {
            return biliCookie
        }
        val r = request(
            "https://api.bilibili.com/x/frontend/finger/spi",
            mapOf("Referer" to "https://www.bilibili.com"),
        )
        val data = JSONObject(r.body).optJSONObject("data")
        biliCookie = "buvid3=${data?.optString("b_3") ?: ""}; buvid4=${data?.optString("b_4") ?: ""}"
        biliCookieAt = System.currentTimeMillis()
        return biliCookie
    }

    private fun biliGet(path: String): JSONObject {
        var last: Exception? = null
        for (attempt in 0 until 3) {
            try {
                val r = request(
                    "https://api.bilibili.com$path",
                    mapOf(
                        "Referer" to "https://search.bilibili.com/all?keyword=music",
                        "Cookie" to getBiliCookie(),
                    ),
                )
                val body = JSONObject(r.body)
                if (body.optInt("code") != 0) {
                    throw Exception(body.optString("message").ifEmpty { "code ${body.optInt("code")}" })
                }
                return body
            } catch (e: Exception) {
                last = e; biliCookie = ""
                if (attempt < 2) Thread.sleep(900L * (attempt + 1))
            }
        }
        val msg = last?.message ?: ""
        throw Exception(
            if (Regex("^HTTP \\d+$").matches(msg)) "B站风控拦截，稍后再搜一次"
            else msg.ifEmpty { "B站接口异常" }
        )
    }

    private fun searchBilibili(kw: String): List<Track> {
        val body = biliGet("/x/web-interface/search/type?search_type=video&keyword=${enc(kw)}&page=1")
        val list = body.optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val v = list.getJSONObject(i)
            val bvid = v.optString("bvid"); if (bvid.isEmpty()) return@mapNotNull null
            val pic = v.optString("pic")
            Track(
                source = Source.BILIBILI, sid = bvid,
                title = strip(v.optString("title")).ifEmpty { "未知歌曲" },
                artist = strip(v.optString("author")).ifEmpty { "B站UP主" },
                album = "B站视频音轨",
                cover = httpsUpgrade(if (pic.startsWith("//")) "https:$pic" else pic),
                durationSec = v.optString("duration").split(":")
                    .mapNotNull { it.toIntOrNull() }
                    .fold(0) { acc, n -> acc * 60 + n },
            )
        }.take(20)
    }

    private fun searchKugou(kw: String): List<Track> {
        val r = request(
            "http://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=${enc(kw)}&page=1&pagesize=20&showtype=1",
        )
        val info = JSONObject(r.body).optJSONObject("data")?.optJSONArray("info") ?: return emptyList()
        return (0 until info.length()).mapNotNull { i ->
            val s = info.getJSONObject(i)
            val hash = s.optString("hash"); if (hash.isEmpty()) return@mapNotNull null
            Track(
                source = Source.KUGOU, sid = hash,
                title = strip(s.optString("songname")).ifEmpty { "未知歌曲" },
                artist = strip(s.optString("singername")).ifEmpty { "未知歌手" },
                album = strip(s.optString("album_name")),
                cover = httpsUpgrade(
                    s.optJSONObject("trans_param")?.optString("union_cover")
                        ?.replace("{size}", "400") ?: s.optString("imgurl").replace("{size}", "400")
                ),
                durationSec = s.optInt("duration"),
                fee = if (s.optInt("pay_type") > 0) 1 else 0,
                albumId = s.optString("album_id"),
                albumAudioId = s.optString("album_audio_id"),
            )
        }
    }

    private fun searchKuwo(kw: String): List<Track> {
        val r = request(
            "http://search.kuwo.cn/r.s?all=${enc(kw)}&ft=music&itemset=web_2013&client=kt&pn=0&rn=20&rformat=json&encoding=utf8",
        )
        val d = JSONObject(r.body.replace('\'', '"'))
        val list = d.optJSONArray("abslist") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val s = list.getJSONObject(i)
            val rid = s.optString("MUSICRID").removePrefix("MUSIC_")
            if (rid.isEmpty()) return@mapNotNull null
            val pic = s.optString("web_albumpic_short")
            Track(
                source = Source.KUWO, sid = rid,
                title = strip(s.optString("SONGNAME")).ifEmpty { "未知歌曲" },
                artist = strip(s.optString("ARTIST")).ifEmpty { "未知歌手" },
                album = strip(s.optString("ALBUM")),
                cover = if (pic.isNotEmpty()) "https://img1.kuwo.cn/star/albumcover/500/$pic" else "",
                durationSec = s.optString("DURATION").toDoubleOrNull()?.toInt() ?: 0,
            )
        }
    }

    // 咪咕：旧 app.c.nf.migu.cn/MIGUM3.0 搜索在当前网络恒返回
    // {"code":"000000","info":"success"} 无数据（境外出口被过滤，波点接口
    // 同网络明确回 407「仅限中国大陆」可佐证）；改走现行 H5 路由
    // c.musicapp.migu.cn + isCopyright/sort + H5 头，播放走
    // strategy/listen-url/h5（响应为 signature 混淆字节，需解码），
    // sid 存 contentId|copyrightId（播放/歌词都要两个 id），
    // albumId 借存搜索结果的 lyricUrl。只播未登录公开可播，不解锁 VIP。
    private val miguHeaders = mapOf(
        "Accept" to "application/json, text/plain, */*",
        "Origin" to "https://h5.nf.migu.cn", "Referer" to "https://h5.nf.migu.cn/",
        "ua" to "Android_migu", "version" to "6.8.8",
        "channel" to "014021I", "subchannel" to "014021I",
    )

    private fun searchMigu(kw: String): List<Track> {
        val switch = enc("{\"song\":1,\"album\":0,\"singer\":0,\"tagSong\":1,\"mvSong\":0,\"bestShow\":1}")
        val r = request(
            "https://c.musicapp.migu.cn/v1.0/content/search_all.do?text=${enc(kw)}&pageNo=1&pageSize=20&isCopyright=1&sort=1&searchSwitch=$switch",
            miguHeaders,
        )
        val body = JSONObject(r.body)
        val songs = body.optJSONObject("songResultData")?.optJSONArray("result")
        if (songs == null || songs.length() == 0) {
            val info = body.optString("info")
            throw Exception(
                if (info.isEmpty() || info == "success")
                    "咪咕搜索返回为空（当前网络可能不在中国大陆，或接口暂时不可用）"
                else "咪咕搜索失败（$info）"
            )
        }
        return (0 until songs.length()).mapNotNull { i ->
            val s = songs.getJSONObject(i)
            val contentId = s.optString("contentId")
            val copyrightId = s.optString("copyrightId").ifEmpty { s.optString("songId") }
            if (contentId.isEmpty() && copyrightId.isEmpty()) return@mapNotNull null
            val singers = s.optJSONArray("singers") ?: s.optJSONArray("singerList")
            val albumName = s.optJSONObject("album")?.optString("name")
                ?.ifEmpty { s.optString("album") } ?: s.optString("album")
            val imgs = s.optJSONArray("imgItems")
            var cover = imgs?.optJSONObject(imgs.length() - 1)?.optString("img") ?: ""
            if (cover.startsWith("/")) cover = "https://d.musicapp.migu.cn$cover"
            // duration 可能是秒数，也可能是 "03:25"
            val durText = s.optString("duration")
            val durationSec = durText.toDoubleOrNull()?.toInt()
                ?: durText.split(":").mapNotNull { it.toIntOrNull() }
                    .fold(0) { acc, n -> acc * 60 + n }
            Track(
                source = Source.MIGU,
                sid = if (contentId.isEmpty()) copyrightId else "$contentId|$copyrightId",
                title = strip(s.optString("name").ifEmpty { s.optString("songName") })
                    .ifEmpty { "未知歌曲" },
                artist = singers?.let { a ->
                    (0 until a.length()).map { a.getJSONObject(it).optString("name") }
                        .filter { it.isNotEmpty() }.joinToString(" / ")
                }?.ifEmpty { "未知歌手" } ?: "未知歌手",
                album = strip(albumName),
                cover = httpsUpgrade(cover),
                durationSec = durationSec,
                fee = if (s.optInt("vipType") > 0 || s.optString("isVip") == "1") 1 else 0,
                albumId = s.optString("lyricUrl"),
            )
        }
    }

    /** 咪咕 listen-url 响应混淆解码：魔数 AB CD 01 + seed，
     *  plain[i] = raw[4+i] + seed - key[i % 32]（mod 256）；明文 JSON 原样解析。 */
    private fun miguDecodeJson(raw: ByteArray): JSONObject {
        val bytes = if (raw.size > 4 && raw[0] == 0xAB.toByte() &&
            raw[1] == 0xCD.toByte() && raw[2] == 0x01.toByte()
        ) {
            val key = "Jk8qzuePiJ1qE3mDYhLQ3T73DtDoAhLP".toByteArray(Charsets.UTF_8)
            val seed = raw[3].toInt() and 0xFF
            ByteArray(raw.size - 4) { i ->
                ((raw[4 + i].toInt() and 0xFF) + seed - (key[i % key.size].toInt() and 0xFF))
                    .toByte()
            }
        } else raw
        return try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (e: Exception) { JSONObject() }
    }

    private fun miguResolved(track: Track): Resolved {
        val parts = track.sid.split("|")
        var lastInfo = ""
        if (parts.size == 2) {
            // 未登录只试普通音质档（PQ/HQ），不碰无损/VIP 档
            for ((resourceType, toneFlag) in listOf("E" to "PQ", "E" to "HQ", "2" to "PQ")) {
                val url = "https://c.musicapp.migu.cn/strategy/listen-url/h5/v2.4" +
                    "?contentId=${enc(parts[0])}&copyrightId=${enc(parts[1])}" +
                    "&resourceType=$resourceType&netType=01&toneFlag=$toneFlag&scene=" +
                    "&lowerQualityContentId=${enc(parts[0])}"
                val raw = try {
                    requestBytes(url, miguHeaders + mapOf(
                        "Content-Type" to "application/json;charset=UTF-8",
                        "birth" to "h5page", "signature" to "1",
                    ))
                } catch (e: Exception) { continue }
                val body = miguDecodeJson(raw)
                val play = body.optJSONObject("data")?.optString("url") ?: ""
                if (play.isNotEmpty()) {
                    return Resolved(httpsUpgrade(play), mapOf("Referer" to "https://h5.nf.migu.cn/"))
                }
                val info = body.optString("info")
                if (info.isNotEmpty()) lastInfo = info
            }
        }
        // 旧存档 sid 只有 copyrightId / H5 路由失败时，老接口兜底
        val songId = if (parts.size == 2) parts[1] else track.sid
        try {
            val r = request(
                "https://app.c.nf.migu.cn/MIGUM3.0/strategy/listen-url/v2.4?netType=01&resourceType=E&songId=${enc(songId)}&toneFlag=PQ",
                mapOf("Referer" to "https://music.migu.cn", "channel" to "0146951", "uid" to "12345678"),
            )
            val body = JSONObject(r.body)
            val play = body.optJSONObject("data")?.optString("url") ?: ""
            if (play.isNotEmpty()) {
                return Resolved(httpsUpgrade(play), mapOf("Referer" to "https://music.migu.cn"))
            }
            val info = body.optString("info")
            if (info.isNotEmpty() && info != "success") lastInfo = info
        } catch (e: Exception) { /* 落到统一报错 */ }
        throw Exception(
            if (lastInfo.isEmpty()) "咪咕这首暂时取不到播放地址（可能需要登录或 VIP）"
            else "咪咕这首暂时不能播（$lastInfo）"
        )
    }

    private fun miguLyric(track: Track): String {
        var lyricUrl = track.albumId
        if (!lyricUrl.startsWith("http")) {
            val parts = track.sid.split("|")
            if (parts.size == 2) {
                val r = request(
                    "https://app.c.nf.migu.cn/MIGUM3.0/strategy/pc/listen/v1.0?scene=&netType=01&resourceType=2&copyrightId=${enc(parts[1])}&contentId=${enc(parts[0])}&toneFlag=PQ",
                    miguHeaders,
                )
                lyricUrl = JSONObject(r.body).optJSONObject("data")?.optString("lrcUrl") ?: ""
            }
        }
        if (!lyricUrl.startsWith("http")) return ""
        val r = request(httpsUpgrade(lyricUrl), mapOf("Referer" to "https://y.migu.cn/"))
        return if (r.body.contains("[")) r.body else ""
    }

    // 波点音乐（酷我旗下，bd-api.kuwo.cn）：未登录 uid=-1 可搜、可取歌词；
    // 会员歌 checkRight 只给约 29 秒试听片段并标「试听」，免费歌 status=1，
    // 完整地址走 audioUrl（签名 GET；境外网络回 407 仅限中国大陆，
    // 此时用同 rid 的酷我公开 convert_url3 兜底，/nf/ 片段如实标试听）。
    // 实测 2026-12-25（境外出口）：搜索/歌词/checkRight 试听均通，
    // audioUrl 407、antiserver 免费曲完整 mp3 / 会员曲试听片段。
    private fun bodianHeaders() = mapOf(
        "User-Agent" to "Dart/3.3 (dart:io)", "plat" to "win",
        "api-ver" to "application/json", "channel" to "W1",
        "brand" to "Windows 11 Pro", "net" to "wifi",
        "content-type" to "application/json", "ver" to "1.1.5", "svrver" to "13",
        "devid" to deviceId, "qimei36" to deviceId,
    )

    private fun md5Hex(text: String): String =
        java.security.MessageDigest.getInstance("MD5")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** 波点签名：md5("kuwotest" + 参数键值中字母数字字符排序串 + path) */
    private fun bodianSignedUrl(path: String, params: List<Pair<String, String>>): String {
        val chars = params.flatMap { (k, v) -> (k + v).toList() }
            .filter { it.isLetterOrDigit() }.sorted()
        val sign = md5Hex("kuwotest" + chars.joinToString("") + path)
        val query = (params + ("sign" to sign))
            .joinToString("&") { "${it.first}=${enc(it.second)}" }
        return "https://bd-api.kuwo.cn$path?$query"
    }

    private fun searchBodian(kw: String): List<Track> {
        val r = request(
            "https://bd-api.kuwo.cn/api/search/music/list?pn=0&rn=20&keyword=${enc(kw)}&correct=1&uid=-1&token=",
            bodianHeaders(),
        )
        val body = JSONObject(r.body)
        if (body.optInt("code") != 200) {
            throw Exception("波点搜索失败（${body.optString("msg")}），稍后再试")
        }
        val list = body.optJSONObject("data")?.optJSONArray("resultList") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val s = list.getJSONObject(i)
            val sid = s.optString("id"); if (sid.isEmpty()) return@mapNotNull null
            val pay = s.optJSONObject("payInfo")
            val isVip = pay?.optJSONObject("feeType")?.optString("vip") == "1"
            val isPreview = isVip && pay?.optString("listen_fragment") == "1"
            val cannotPlay = pay?.optInt("cannotOnlinePlay") == 1
            val artists = s.optJSONArray("artists")?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it).optString("name") }
                    .filter { it.isNotEmpty() }.joinToString(" / ")
            } ?: ""
            Track(
                source = Source.BODIAN, sid = sid,
                title = strip(s.optString("name").ifEmpty { s.optString("songName") })
                    .ifEmpty { "未知歌曲" },
                artist = artists.ifEmpty { strip(s.optString("artist")) }
                    .ifEmpty { "未知歌手" },
                album = strip(s.optString("album")),
                cover = httpsUpgrade(s.optString("albumPic")),
                durationSec = s.optInt("duration"),
                playable = !cannotPlay,
                reason = when {
                    cannotPlay -> "波点这首当前不可在线播放"
                    isPreview -> "试听片段（完整版需波点会员）"
                    else -> ""
                },
                fee = if (isVip) 1 else 0,
                preview = isPreview,
            )
        }
    }

    private fun bodianResolved(sid: String): Resolved {
        val ts = System.currentTimeMillis().toString()
        // 先查权益：会员歌直接拿官方试听片段，不冒充完整版
        try {
            val url = bodianSignedUrl("/api/play/music/v2/checkRight", listOf(
                "uid" to "-1", "token" to "", "timestamp" to ts,
                "musicId" to sid, "freeSign" to "",
            ))
            val audition = JSONObject(request(url, bodianHeaders()).body)
                .optJSONObject("data")?.optJSONObject("audition")
            val preview = audition?.let {
                it.optString("https").ifEmpty { it.optString("url") }
            } ?: ""
            if (preview.isNotEmpty()) {
                val secs = Math.round(
                    (audition?.optDouble("end", 0.0) ?: 0.0) -
                        (audition?.optDouble("start", 0.0) ?: 0.0)
                ).toInt()
                return Resolved(
                    httpsUpgrade(preview),
                    note = if (secs > 0) "正在试听片段（约 $secs 秒，完整版需波点会员）"
                    else "正在试听片段（完整版需波点会员）",
                )
            }
        } catch (e: Exception) { /* 继续试完整地址 */ }
        // 免费歌：官方 audioUrl 按音质档取（320k/128k mp3）
        var lastMsg = ""
        val qualities = if (br >= 320000) listOf("320kmp3", "128kmp3")
        else listOf("128kmp3", "320kmp3")
        for (quality in qualities) {
            try {
                val url = bodianSignedUrl("/api/play/music/v2/audioUrl", listOf(
                    "uid" to "-1", "token" to "", "timestamp" to ts,
                    "devId" to deviceId, "musicId" to sid,
                    "format" to "mp3", "br" to quality, "freeSign" to "",
                ))
                val body = JSONObject(
                    request(url, bodianHeaders() + mapOf("uid" to "-1", "token" to "")).body
                )
                val data = body.optJSONObject("data")
                val play = data?.let {
                    it.optString("audioHttpsUrl").ifEmpty { it.optString("audioUrl") }
                } ?: ""
                if (play.isNotEmpty()) return Resolved(httpsUpgrade(play))
                val msg = body.optString("msg")
                if (msg.isNotEmpty() && msg != "success") lastMsg = msg
            } catch (e: Exception) { /* 试下一档/兜底 */ }
        }
        // audioUrl 境外 407 等失败时：同 rid 酷我公开地址兜底（与酷我源同一路径）
        try {
            val r = request(
                "https://antiserver.kuwo.cn/anti.s?type=convert_url3&rid=MUSIC_${enc(sid)}&format=mp3&response=url",
            )
            val play = JSONObject(r.body).optString("url")
            if (play.isNotEmpty()) {
                return Resolved(
                    play,
                    note = if (play.contains("/nf/")) "正在试听片段（完整版需波点会员）" else "",
                )
            }
        } catch (e: Exception) { /* 落到统一报错 */ }
        throw Exception(
            if (lastMsg.isEmpty()) "波点这首暂时取不到播放地址（可能需要会员）"
            else "波点这首暂时不能播（$lastMsg）"
        )
    }

    private fun bodianLyric(sid: String): String {
        val raw = "type=lyric&req=2&lrcx=1&rid=$sid&songname=&artist=&corp=kuwo&fromchannel=bodian"
        val q = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val r = request(
            "http://mlyric.kuwo.cn/mobi.s?f=bodian&q=${enc(q)}&uid=-1&token=",
            bodianHeaders(),
        )
        val content = JSONObject(r.body).optJSONObject("data")?.optString("content") ?: ""
        if (content.isEmpty()) return ""
        // lrcx 逐字标签 <off,dur> 去掉，留逐行 lrc
        return String(Base64.decode(content, Base64.DEFAULT), Charsets.UTF_8)
            .replace(Regex("<-?\\d+,-?\\d+>"), "")
    }

    // 汽水音乐：车机开放搜索（open.douyin.com，未登录可搜）+
    // 公开元数据 seo_track（beta-luna.douyin.com，未登录可取详情/歌词/播放）。
    // 实测（2026-12-25）：免费曲 player_type=1，seo 给完整 m4a（明文 ftyp，
    // 无 spade 加密）；会员曲 player_type=2，seo 只给 30–60 秒试听片段
    // （audition_info 有起始偏移），标「试听」不冒充完整。
    private fun searchQishui(kw: String): List<Track> {
        val query = listOf(
            "aid" to "765213", "app_id" to "765213",
            "app_name" to "luna_music_car", "version_code" to "101035",
            "version_name" to "1.1.35", "channel" to "byd",
            "sdk_aid" to "753999", "caller_name" to "luna_open_sdk",
            "luna_sdk_version_code" to "101033", "sdk_version_name" to "1.1.33",
            "sdk_channel" to "byd", "device_platform" to "android",
            "_timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "_nonce" to (0 until 65535).random().toString(),
        ).joinToString("&") { "${it.first}=${enc(it.second)}" }
        val payload = JSONObject()
            .put("common_params", JSONObject().put("user_id", ""))
            .put("q", kw).put("search_type", "track").put("cursor", "0")
            .put("search_method", "input")
            .put("search_id", java.util.UUID.randomUUID().toString())
            .put("from_search_id", "").put("search_scene", "main")
            .put("scene_name", "search")
        val r = request(
            "https://open.douyin.com/api/luna/v1/platform/search/?$query",
            mapOf(
                "User-Agent" to "com.luna.music.car/1.1.33",
                "x-luna-teen-mode" to "0",
                "x-luna-is-background-req" to "0",
                "x-luna-background-type" to "0",
            ),
            jsonBody = payload.toString(),
        )
        val body = JSONObject(r.body)
        if (body.optInt("err_no") != 0) {
            throw Exception("汽水搜索失败（err_no ${body.opt("err_no") ?: "?"}），稍后再试")
        }
        val groups = body.optJSONObject("data")?.optJSONArray("result_groups")
            ?: return emptyList()
        val out = mutableListOf<Track>()
        for (gi in 0 until groups.length()) {
            val items = groups.optJSONObject(gi)?.optJSONArray("data") ?: continue
            for (ii in 0 until items.length()) {
                val track = items.optJSONObject(ii)?.optJSONObject("entity")
                    ?.optJSONObject("track") ?: continue
                val base = track.optJSONObject("base_info") ?: continue
                val sid = base.optString("id"); if (sid.isEmpty()) continue
                val related = track.optJSONObject("related_info")
                val links = related?.optJSONArray("artist_links")
                val artist = links?.let { a ->
                    (0 until a.length()).map {
                        a.optJSONObject(it)?.optString("name")
                            ?.ifEmpty { a.optJSONObject(it)?.optString("simple_display_name") ?: "" }
                            ?: ""
                    }.filter { it.isNotEmpty() }.joinToString(" / ")
                } ?: ""
                val coverInfo = track.optJSONObject("display_info")
                    ?.optJSONObject("cover_url")
                val coverBase = coverInfo?.optJSONArray("urls")?.let { a ->
                    (0 until a.length()).map { a.optString(it) }
                        .firstOrNull { it.isNotEmpty() }
                } ?: ""
                val coverUri = coverInfo?.optString("uri") ?: ""
                val template = coverInfo?.optString("template_prefix") ?: ""
                // 裸 urls+uri 返回 400，必须带图片模板后缀（实测 400x400 jpeg 可用）
                val cover = if (coverBase.isEmpty() || coverUri.isEmpty()) ""
                    else coverBase + coverUri +
                        if (template.isEmpty()) ""
                        else "~$template-crop-center:400:400.jpeg"
                val player = track.optJSONObject("player_info")
                val full = player?.optJSONObject("full")
                val previewInfo = player?.optJSONObject("preview")
                val isPreview = player?.optInt("player_type") == 2 ||
                    (full?.has("video_model_info") != true &&
                        previewInfo?.has("video_model_info") == true)
                out += Track(
                    source = Source.QISHUI, sid = sid,
                    title = strip(base.optString("name")).ifEmpty { "未知歌曲" },
                    artist = artist.ifEmpty { "未知歌手" },
                    album = strip(related?.optJSONObject("album_link")
                        ?.optString("name") ?: ""),
                    cover = cover,
                    durationSec = (base.optLong("duration_ms") / 1000).toInt(),
                    reason = if (isPreview) "试听片段（完整版需汽水会员）" else "",
                    preview = isPreview,
                    previewStartMs = if (isPreview)
                        previewInfo?.optJSONObject("duration")
                            ?.optLong("start_ms") ?: 0 else 0,
                )
                if (out.size >= 20) return out
            }
        }
        return out
    }

    // seo_track 短缓存：播放解析与歌词同首歌共用一份详情
    @Volatile private var qishuiSeoCache: Triple<String, Long, JSONObject>? = null

    private fun qishuiSeoTrack(sid: String): JSONObject {
        qishuiSeoCache?.let { (id, at, body) ->
            if (id == sid && System.currentTimeMillis() - at < 180_000) return body
        }
        var lastError = "汽水这首暂时取不到详情，稍后再试"
        repeat(2) { attempt ->
            try {
                val r = request(
                    "https://beta-luna.douyin.com/luna/h5/seo_track" +
                        "?track_id=${enc(sid)}&device_platform=web",
                )
                val body = JSONObject(r.body)
                val id = body.optJSONObject("seo_track")
                    ?.optJSONObject("track")?.optString("id") ?: ""
                if (id == sid) {
                    qishuiSeoCache = Triple(sid, System.currentTimeMillis(), body)
                    return body
                }
            } catch (e: Exception) {
                lastError = e.message ?: lastError
            }
            if (attempt == 0) Thread.sleep(600)
        }
        throw Exception(lastError)
    }

    private fun qishuiResolved(sid: String): Resolved {
        val seo = qishuiSeoTrack(sid)
        val track = seo.optJSONObject("seo_track")?.optJSONObject("track")
        val player = seo.optJSONObject("track_player")
        val model = try {
            JSONObject(player?.optString("video_model") ?: "")
        } catch (e: Exception) { JSONObject() }
        val list = model.optJSONArray("video_list")
        val entries = mutableListOf<JSONObject>()
        if (list != null) for (i in 0 until list.length()) {
            val e = list.optJSONObject(i) ?: continue
            if (e.optString("main_url").isNotEmpty() ||
                e.optString("backup_url").isNotEmpty()) entries += e
        }
        entries.sortBy { it.optJSONObject("video_meta")?.optLong("bitrate") ?: 0 }
        // 按音质档选最接近的码率（medium≈65k / higher≈129k / highest≈257k）
        val cap = maxOf(br, 128000) * 1.1
        val chosen = entries.lastOrNull {
            (it.optJSONObject("video_meta")?.optLong("bitrate") ?: 0) <= cap
        } ?: entries.firstOrNull()
        val url = chosen?.let {
            it.optString("main_url").ifEmpty { it.optString("backup_url") }
        } ?: ""
        if (url.isEmpty()) throw Exception("汽水这首暂时取不到播放地址（可能需要会员）")
        val auditionMs = track?.optJSONObject("audition_info")
            ?.optLong("duration_ms") ?: 0
        val fullMs = track?.optLong("duration") ?: 0
        val playSec = model.optDouble("video_duration", 0.0)
        val trial = auditionMs > 0 || player?.optInt("video_model_type") == 2 ||
            (playSec > 0 && fullMs > 0 && playSec * 1000 < fullMs * 0.8)
        return Resolved(
            url, mapOf("User-Agent" to UA),
            note = if (!trial) "" else if (auditionMs > 0)
                "正在试听片段（约 ${Math.round(auditionMs / 1000.0)} 秒，完整版需汽水会员）"
                else "正在试听片段（完整版需汽水会员）",
        )
    }

    /** 汽水歌词逐字格式 [startMs,durMs]<offMs,durMs,0>字… 转 yrc 同构格式；
     *  试听片段按起始偏移平移对齐。非逐字格式返回 null，调用方按 lrc 兜底。 */
    private fun qishuiLyricToYrc(content: String, shiftMs: Long): String? {
        val head = Regex("""^\[(\d+),(\d+)\](.*)$""")
        val word = Regex("""<(\d+),(\d+),\d+>([^<]*)""")
        val out = mutableListOf<String>()
        for (raw in content.split('\n')) {
            val m = head.find(raw) ?: continue
            val start = m.groupValues[1].toLong()
            val dur = m.groupValues[2].toLong()
            val rest = m.groupValues[3]
            val newStart = start - shiftMs
            if (newStart + dur <= 0) continue
            val words = StringBuilder()
            for (w in word.findAll(rest)) {
                val at = start + w.groupValues[1].toLong() - shiftMs
                val wd = w.groupValues[2].toLong()
                if (at + wd <= 0) continue
                words.append("(${maxOf(0, at)},$wd,0)${w.groupValues[3]}")
            }
            if (words.isEmpty()) {
                val text = rest.replace(Regex("<[^>]+>"), "").trim()
                if (text.isEmpty()) continue
                words.append("(${maxOf(0, newStart)},$dur,0)$text")
            }
            out += "[${maxOf(0, newStart)},$dur]$words"
        }
        return out.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    // Apple Music：iTunes Search API 公开搜索 + 官方 30 秒试听（previewUrl）。
    // 实测（2026-12-25）：country=CN 曲库为空，TW 中英文都全，US 兜底；
    // 试听直链 audio/x-m4p 可播。完整版需订阅，不解锁；无试听的歌标灰。
    private fun searchApple(kw: String): List<Track> {
        for (country in listOf("TW", "US")) {
            val r = request(
                "https://itunes.apple.com/search?term=${enc(kw)}&media=music&entity=song&limit=20&country=$country",
            )
            val results = JSONObject(r.body).optJSONArray("results") ?: continue
            val tracks = (0 until results.length()).mapNotNull { i ->
                val s = results.getJSONObject(i)
                if (s.optString("kind") != "song") return@mapNotNull null
                val sid = s.optLong("trackId").toString()
                if (sid == "0") return@mapNotNull null
                val hasPreview = s.optString("previewUrl").isNotEmpty()
                Track(
                    source = Source.APPLE, sid = sid,
                    title = s.optString("trackName").ifEmpty { "未知歌曲" },
                    artist = s.optString("artistName").ifEmpty { "未知歌手" },
                    album = s.optString("collectionName"),
                    cover = s.optString("artworkUrl100").replace("100x100bb", "600x600bb"),
                    durationSec = if (hasPreview) 30 else (s.optLong("trackTimeMillis") / 1000).toInt(),
                    playable = hasPreview,
                    reason = if (hasPreview) "" else "没有公开试听片段（完整版需订阅）",
                    preview = hasPreview,
                )
            }
            if (tracks.isNotEmpty()) return tracks
        }
        return emptyList()
    }

    private fun appleResolved(sid: String): Resolved {
        for (country in listOf("TW", "US")) {
            val r = request("https://itunes.apple.com/lookup?id=${enc(sid)}&country=$country")
            val results = JSONObject(r.body).optJSONArray("results") ?: continue
            for (i in 0 until results.length()) {
                val url = results.getJSONObject(i).optString("previewUrl")
                if (url.isNotEmpty()) {
                    return Resolved(url, note = "Apple Music 30 秒试听（完整版需订阅）")
                }
            }
        }
        throw Exception("Apple Music 这首没有公开试听片段（完整版需订阅）")
    }

    // YouTube Music：InnerTube 未登录搜索可用（实测 2026-12-25，WEB_REMIX +
    // 首页取 visitorData/apiKey）；播放 player 未登录被登录验证/机器人检查
    // 拦下（LOGIN_REQUIRED/UNPLAYABLE），故搜索结果标灰、点播时真试一次
    // ANDROID_VR 客户端，取不到如实报错，不绕验证、不解锁 Premium。
    @Volatile private var ytmKey = ""
    @Volatile private var ytmVisitor = ""
    @Volatile private var ytmAt = 0L

    private fun ytmSession(): Pair<String, String> {
        if (ytmKey.isNotEmpty() && System.currentTimeMillis() - ytmAt < 6 * 3600_000) {
            return ytmKey to ytmVisitor
        }
        val r = request(
            "https://music.youtube.com/",
            mapOf("Accept-Language" to "zh-CN,zh;q=0.9"),
        )
        val key = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(r.body)?.groupValues?.get(1) ?: ""
        val visitor = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(r.body)?.groupValues?.get(1) ?: ""
        if (key.isEmpty()) {
            ytmKey = ""
            throw Exception("YouTube Music 暂时连不上（当前网络可能需要代理）")
        }
        ytmKey = key; ytmVisitor = visitor; ytmAt = System.currentTimeMillis()
        return key to visitor
    }

    private fun searchYtMusic(kw: String): List<Track> {
        val (key, visitor) = ytmSession()
        val payload = JSONObject()
            .put("context", JSONObject().put("client", JSONObject()
                .put("clientName", "WEB_REMIX").put("clientVersion", "1.20241202.01.00")
                .put("hl", "zh-CN").put("gl", "TW").put("visitorData", visitor)))
            .put("query", kw)
            .put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA==") // 只搜歌曲
        val r = request(
            "https://music.youtube.com/youtubei/v1/search?key=$key&prettyPrint=false",
            mapOf(
                "Referer" to "https://music.youtube.com/",
                "Origin" to "https://music.youtube.com",
                "Accept-Language" to "zh-CN,zh;q=0.9",
                "X-Goog-Visitor-Id" to visitor,
            ),
            jsonBody = payload.toString(),
        )
        if (r.code == 403) {
            ytmKey = ""
            throw Exception("YouTube Music 搜索被 Google 验证拦下，稍后再试")
        }
        val items = mutableListOf<JSONObject>()
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> {
                    o.optJSONObject("musicResponsiveListItemRenderer")?.let { items += it }
                    val keys = o.keys()
                    while (keys.hasNext()) walk(o.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
            }
        }
        walk(JSONObject(r.body))
        val seen = HashSet<String>()
        return items.mapNotNull { it ->
            val vid = it.optJSONObject("playlistItemData")?.optString("videoId") ?: ""
            if (vid.isEmpty() || !seen.add(vid)) return@mapNotNull null
            val cols = it.optJSONArray("flexColumns")?.let { a ->
                (0 until a.length()).map { i ->
                    val runs = a.getJSONObject(i)
                        .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.optJSONObject("text")?.optJSONArray("runs")
                    if (runs == null) "" else (0 until runs.length())
                        .joinToString("") { j -> runs.getJSONObject(j).optString("text") }
                }
            } ?: emptyList()
            val parts = (cols.getOrNull(1) ?: "").split(" • ").map { p -> p.trim() }
            val durParts = (parts.lastOrNull() ?: "").split(":").mapNotNull { p -> p.toIntOrNull() }
            val hasDur = durParts.size in 2..3 &&
                (parts.lastOrNull() ?: "").matches(Regex("\\d+(:\\d{2})+"))
            val thumbs = it.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            val cover = if (thumbs != null && thumbs.length() > 0) {
                thumbs.getJSONObject(thumbs.length() - 1).optString("url")
                    .replace(Regex("=w\\d+-h\\d+.*$"), "=w544-h544-l90-rj")
            } else ""
            Track(
                source = Source.YTMUSIC, sid = vid,
                title = (cols.getOrNull(0) ?: "").ifEmpty { "未知歌曲" },
                artist = (parts.getOrNull(0) ?: "").ifEmpty { "未知歌手" },
                album = parts.drop(1).dropLast(if (hasDur) 1 else 0).joinToString(" • "),
                cover = cover,
                durationSec = if (hasDur) durParts.fold(0) { acc, n -> acc * 60 + n } else 0,
                greyed = true,
                reason = "未登录暂不可播（YouTube 登录验证）",
            )
        }.take(20)
    }

    private fun ytMusicResolved(sid: String): Resolved {
        val (key, visitor) = ytmSession()
        val vrUa = "com.google.android.apps.youtube.vr.oculus/1.62.27 " +
            "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        val payload = JSONObject()
            .put("context", JSONObject().put("client", JSONObject()
                .put("clientName", "ANDROID_VR").put("clientVersion", "1.62.27")
                .put("deviceMake", "Oculus").put("deviceModel", "Quest 3")
                .put("osName", "Android").put("osVersion", "12L")
                .put("hl", "zh-CN").put("gl", "TW").put("visitorData", visitor)))
            .put("videoId", sid)
        val r = request(
            "https://www.youtube.com/youtubei/v1/player?key=$key&prettyPrint=false",
            mapOf("User-Agent" to vrUa, "X-Goog-Visitor-Id" to visitor),
            jsonBody = payload.toString(),
        )
        val body = try { JSONObject(r.body) } catch (e: Exception) { JSONObject() }
        val formats = body.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
        var best: JSONObject? = null
        if (formats != null) for (i in 0 until formats.length()) {
            val f = formats.getJSONObject(i)
            if (!f.optString("mimeType").startsWith("audio/mp4")) continue
            if (f.optString("url").isEmpty()) continue
            if (best == null || f.optInt("bitrate") > best.optInt("bitrate")) best = f
        }
        val url = best?.optString("url") ?: ""
        if (url.isNotEmpty()) return Resolved(url, mapOf("User-Agent" to vrUa))
        val status = body.optJSONObject("playabilityStatus")?.optString("status") ?: ""
        throw Exception(
            if (status == "LOGIN_REQUIRED") "YouTube 要求登录验证，未登录暂不可播"
            else "YouTube Music 这首未登录暂不可播（${status.ifEmpty { "无公开音轨" }}）"
        )
    }

    // ---------------- 播放地址 ----------------

    data class Resolved(val url: String, val headers: Map<String, String> = emptyMap(), val note: String = "")

    suspend fun resolvePlayUrl(track: Track): Resolved = io {
        when (track.source) {
            Source.NETEASE -> {
                // /song/enhance/player/url {ids:"[id]", br}（照 actions.ts songUrl）
                val body = weapiJson(
                    "/song/enhance/player/url",
                    JSONObject().put("ids", "[${track.sid}]").put("br", br),
                )
                val item = body.optJSONArray("data")?.optJSONObject(0)
                val url = item?.optString("url") ?: ""
                if (url.isEmpty()) {
                    throw Exception(
                        if (loggedIn) "这首歌当前账号不可播（无版权或需要更高会员等级）"
                        else "这首歌需要登录/VIP 才能播，扫码登录后再试"
                    )
                }
                val trial = item?.has("freeTrialInfo") == true && !item.isNull("freeTrialInfo")
                Resolved(
                    httpsUpgrade(url),
                    mapOf("Referer" to "https://music.163.com/", "User-Agent" to UA),
                    note = if (trial) "正在试听片段（完整版需要 VIP）" else "",
                )
            }
            Source.QQ -> {
                // 本机直连 vkey（空间版由浏览器 JSONP，本机网络同理）
                val payload = JSONObject()
                    .put("req_1", JSONObject()
                        .put("module", "vkey.GetVkeyServer").put("method", "CgiGetVkey")
                        .put("param", JSONObject()
                            .put("guid", "1234567890")
                            .put("songmid", JSONArray().put(track.sid))
                            .put("songtype", JSONArray().put(0))
                            .put("uin", "0").put("loginflag", 1).put("platform", "20")))
                    .put("comm", JSONObject().put("uin", 0).put("format", "json")
                        .put("ct", 24).put("cv", 0))
                val r = request(
                    "https://u.y.qq.com/cgi-bin/musicu.fcg",
                    mapOf("Content-Type" to "application/json", "Referer" to "https://y.qq.com"),
                    jsonBody = payload.toString(),
                )
                val data = JSONObject(r.body).optJSONObject("req_1")?.optJSONObject("data")
                val purl = data?.optJSONArray("midurlinfo")?.optJSONObject(0)?.optString("purl") ?: ""
                if (purl.isEmpty()) {
                    throw Exception(
                        if (data?.optInt("retcode") == 104009)
                            "QQ音乐播放地址被地域限制，当前网络取不到（可能需要登录或 VIP）"
                        else "QQ音乐这首暂时取不到播放地址（可能需要登录或 VIP）"
                    )
                }
                val sip = data?.optJSONArray("sip")?.let { a ->
                    (0 until a.length()).map { a.optString(it) }.firstOrNull { it.isNotEmpty() }
                } ?: "https://ws.stream.qqmusic.qq.com/"
                Resolved(sip + purl)
            }
            Source.BILIBILI -> {
                val view = biliGet("/x/web-interface/view?bvid=${enc(track.sid)}")
                val cid = view.optJSONObject("data")?.optLong("cid") ?: 0
                if (cid == 0L) throw Exception("这个B站视频暂时取不到音轨")
                val play = biliGet("/x/player/playurl?bvid=${enc(track.sid)}&cid=$cid&qn=64&fnval=16&fourk=1")
                val audios = play.optJSONObject("data")?.optJSONObject("dash")?.optJSONArray("audio")
                var best: JSONObject? = null
                if (audios != null) for (i in 0 until audios.length()) {
                    val a = audios.getJSONObject(i)
                    if (best == null || a.optInt("bandwidth") > best.optInt("bandwidth")) best = a
                }
                val url = best?.optString("baseUrl")?.ifEmpty { best.optString("base_url") } ?: ""
                if (url.isEmpty()) throw Exception("这个B站视频没有可单独播放的音轨")
                Resolved(url, mapOf("Referer" to "https://www.bilibili.com/", "User-Agent" to UA))
            }
            Source.KUGOU -> {
                val r = request(
                    "http://m.kugou.com/app/i/getSongInfo.php?cmd=playInfo&hash=${enc(track.sid)}",
                    mapOf("Referer" to "http://m.kugou.com/"),
                )
                val d = JSONObject(r.body)
                val url = httpsUpgrade(d.optString("url"))
                if (url.isEmpty()) {
                    val err = d.optString("error")
                    throw Exception(
                        if (err.contains("付费")) "酷狗这首需要付费/VIP，当前不能播"
                        else "酷狗这首暂时不能播${if (err.isNotEmpty()) "（$err）" else ""}"
                    )
                }
                Resolved(url)
            }
            Source.KUWO -> {
                val r = request(
                    "https://antiserver.kuwo.cn/anti.s?type=convert_url3&rid=MUSIC_${enc(track.sid)}&format=mp3&response=url",
                )
                val url = try { JSONObject(r.body).optString("url") } catch (e: Exception) { "" }
                if (url.isEmpty()) throw Exception("酷我这首暂时取不到播放地址（可能需要 VIP）")
                Resolved(url)
            }
            Source.MIGU -> miguResolved(track)
            Source.BODIAN -> bodianResolved(track.sid)
            Source.QISHUI -> qishuiResolved(track.sid)
            Source.APPLE -> appleResolved(track.sid)
            Source.YTMUSIC -> ytMusicResolved(track.sid)
            Source.LOCAL -> Resolved(track.sid)
        }
    }

    // ---------------- 歌词 ----------------

    data class LyricsData(val yrc: String, val lrc: String, val tlyric: String)

    suspend fun fetchLyrics(track: Track): LyricsData? = io {
        when (track.source) {
            Source.NETEASE -> {
                val body = weapiJson(
                    "/song/lyric/v1",
                    JSONObject().put("id", track.sid.toLongOrNull() ?: 0)
                        .put("cp", false).put("tv", 0).put("lv", 0).put("rv", 0)
                        .put("kv", 0).put("yv", 0).put("ytv", 0).put("yrv", 0),
                    cookie = "",
                )
                val yrc = body.optJSONObject("yrc")?.optString("lyric") ?: ""
                val lrc = body.optJSONObject("lrc")?.optString("lyric") ?: ""
                val tlyric = body.optJSONObject("tlyric")?.optString("lyric") ?: ""
                if (yrc.isEmpty() && lrc.isEmpty()) null else LyricsData(yrc, lrc, tlyric)
            }
            Source.QQ -> {
                val r = request(
                    "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=${enc(track.sid)}&format=json&nobase64=1&g_tk=5381",
                    mapOf("Referer" to "https://y.qq.com"),
                )
                val lrc = JSONObject(r.body).optString("lyric")
                if (lrc.isEmpty()) null else LyricsData("", lrc, "")
            }
            Source.KUGOU -> {
                val search = request(
                    "http://krcs.kugou.com/search?ver=1&man=yes&client=mobi&hash=${enc(track.sid)}",
                )
                val cand = JSONObject(search.body).optJSONArray("candidates")?.optJSONObject(0)
                val id = cand?.optString("id") ?: ""; val key = cand?.optString("accesskey") ?: ""
                if (id.isEmpty() || key.isEmpty()) return@io null
                val r = request(
                    "http://lyrics.kugou.com/download?ver=1&client=pc&id=${enc(id)}&accesskey=${enc(key)}&fmt=lrc&charset=utf8",
                )
                val content = JSONObject(r.body).optString("content")
                if (content.isEmpty()) return@io null
                val lrc = String(Base64.decode(content, Base64.DEFAULT), Charsets.UTF_8)
                    .removePrefix("\uFEFF")
                if (lrc.isEmpty()) null else LyricsData("", lrc, "")
            }
            Source.BODIAN -> {
                val lrc = bodianLyric(track.sid)
                if (lrc.isEmpty()) null else LyricsData("", lrc, "")
            }
            Source.MIGU -> {
                val lrc = miguLyric(track)
                if (lrc.isEmpty()) null else LyricsData("", lrc, "")
            }
            Source.QISHUI -> {
                val seo = qishuiSeoTrack(track.sid)
                val content = seo.optJSONObject("lyric")
                    ?.optString("content") ?: ""
                if (content.isEmpty()) return@io null
                val audition = seo.optJSONObject("seo_track")
                    ?.optJSONObject("track")?.optJSONObject("audition_info")
                val shiftMs = if ((audition?.optLong("duration_ms") ?: 0) > 0)
                    audition?.optLong("start_time_ms") ?: 0 else 0
                val yrc = qishuiLyricToYrc(content, shiftMs)
                if (yrc != null) LyricsData(yrc, "", "")
                else LyricsData("", content, "")
            }
            else -> null
        }
    }

    // ---------------- 扫码登录（type=3，照 actions.ts） ----------------

    suspend fun qrUnikey(): String = io {
        val body = weapiJson("/login/qrcode/unikey", JSONObject().put("type", 3), qrClientCookie())
        val key = body.optString("unikey")
        if (key.isEmpty()) throw Exception("二维码生成失败，稍后再试")
        key
    }

    data class QrStatus(val code: Int, val message: String, val cookie: String, val profile: Profile?)

    private val cookieAttrs = setOf(
        "expires", "max-age", "path", "domain", "samesite", "secure", "httponly", "partitioned",
    )

    /** extractCookiePairs：Set-Cookie 数组 + body cookie 双路提取，属性段丢弃。 */
    private fun extractCookiePairs(setCookies: List<String>, bodyCookie: String): Map<String, String> {
        val pairs = LinkedHashMap<String, String>()
        fun scan(text: String) {
            Regex("(?:^|;\\s*|,\\s*)([A-Za-z0-9_]+)=([^;,]*)").findAll(text).forEach { m ->
                val name = m.groupValues[1]; val value = m.groupValues[2].trim()
                if (name.isEmpty() || value.isEmpty()) return@forEach
                if (name.lowercase() in cookieAttrs) return@forEach
                pairs[name] = value
            }
        }
        setCookies.forEach { scan(it) }
        if (bodyCookie.isNotEmpty()) scan(bodyCookie)
        return pairs
    }

    suspend fun qrCheck(key: String): QrStatus = io {
        val r = weapi(
            "/login/qrcode/client/login",
            JSONObject().put("key", key).put("type", 3), qrClientCookie(),
        )
        val body = JSONObject(r.body)
        val code = body.optInt("code")
        val messages = mapOf(
            800 to "二维码已过期，重新生成一个",
            801 to "等待扫码…",
            802 to "已扫码，在手机上点确认登录",
        )
        if (code != 803) {
            return@io QrStatus(
                code,
                messages[code] ?: body.optString("message").ifEmpty { "登录状态异常（$code）" },
                "", null,
            )
        }
        val pairs = extractCookiePairs(r.setCookies, body.optString("cookie"))
        if (!pairs.containsKey("MUSIC_U")) {
            return@io QrStatus(805, "手机已授权，但没拿到登录凭证，请刷新二维码重新扫一次", "", null)
        }
        val cookie = pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
        // 先交凭证（调用方先存 session），profile 懒解析
        val profile = try { fetchProfileWith(cookie) } catch (e: Exception) { null }
        QrStatus(803, "登录成功", cookie, profile)
    }

    private fun parseProfile(p: JSONObject) = Profile(
        userId = p.optLong("userId"),
        nickname = p.optString("nickname").ifEmpty { "已登录用户" },
        avatar = httpsUpgrade(p.optString("avatarUrl")),
    )

    private fun fetchProfileWith(cookie: String): Profile? {
        val body = weapiJson("/w/nuser/account/get", JSONObject(), cookie)
        val profile = body.optJSONObject("profile") ?: return null
        if (profile.optLong("userId") == 0L) return null
        return parseProfile(profile)
    }

    suspend fun fetchProfile(): Profile? = io { fetchProfileWith(sessionCookie) }

    // ---------------- 歌单 / 账号 ----------------

    suspend fun fetchUserPlaylists(uid: Long): List<PlaylistInfo> = io {
        val body = weapiJson(
            "/user/playlist",
            JSONObject().put("uid", uid).put("limit", 1000).put("offset", 0)
                .put("includeVideo", true),
        )
        val list = body.optJSONArray("playlist") ?: return@io emptyList()
        (0 until list.length()).map {
            val pl = normalizePlaylist(list.getJSONObject(it), uid)
            pl.copy(description = pl.description.take(120))
        }
    }

    data class PlaylistPage(val playlist: PlaylistInfo, val tracks: List<Track>, val total: Int)

    /** /v6/playlist/detail {id,n:100000,s:8} 取 trackIds，再分页取详情（每页 200）。 */
    suspend fun fetchPlaylistPage(id: Long, offset: Int = 0, limit: Int = 200, q: String = ""): PlaylistPage = io {
        val body = weapiJson(
            "/v6/playlist/detail",
            JSONObject().put("id", id).put("n", 100000).put("s", 8),
        )
        val raw = body.optJSONObject("playlist")
        if (raw == null || raw.optLong("id") == 0L) {
            throw Exception("歌单不存在或暂时打不开（可能是私密歌单）")
        }
        val playlist = normalizePlaylist(raw).copy(
            description = raw.optString("description").take(300)
        )
        val trackIdsArr = raw.optJSONArray("trackIds")
        val trackIds = if (trackIdsArr != null) {
            (0 until trackIdsArr.length()).map { trackIdsArr.getJSONObject(it).optLong("id") }
        } else emptyList()
        if (q.isNotBlank()) {
            val all = fetchTracksByIds(trackIds)
            val kw = q.lowercase()
            val hits = all.filter {
                it.title.lowercase().contains(kw) || it.artist.lowercase().contains(kw) ||
                    it.album.lowercase().contains(kw)
            }
            return@io PlaylistPage(playlist, hits.drop(offset).take(limit), hits.size)
        }
        val pageIds = trackIds.drop(offset).take(limit)
        PlaylistPage(
            playlist,
            if (pageIds.isNotEmpty()) fetchTracksByIds(pageIds) else emptyList(),
            trackIds.size.takeIf { it > 0 } ?: playlist.trackCount,
        )
    }

    /** 兼容旧调用：取第一页 500 首（大歌单请用 fetchPlaylistPage 分页）。 */
    suspend fun fetchPlaylistTracks(id: Long): List<Track> =
        fetchPlaylistPage(id, 0, 500).tracks

    suspend fun fetchChristmasPlaylists(): List<PlaylistInfo> = io {
        val body = weapiJson(
            "/cloudsearch/pc",
            JSONObject().put("s", "圣诞").put("type", 1000).put("limit", 30)
                .put("offset", 0).put("total", true),
        )
        val list = body.optJSONObject("result")?.optJSONArray("playlists") ?: return@io emptyList()
        (0 until list.length()).map { normalizePlaylist(list.getJSONObject(it)) }
            .filter { it.trackCount >= 10 }.take(10)
    }

    /** 圣诞歌曲多源现搜（空间版 ChristmasView：圣诞快乐，过滤短/长、去重、可播优先、30 首）。 */
    suspend fun fetchChristmasSongs(sources: List<Source>): Pair<List<Track>, List<String>> {
        val failed = mutableListOf<String>()
        val all = mutableListOf<Track>()
        coroutineScope {
            // Apple 试听/YT Music 标灰不参与圣诞聚合，免得失败提示刷屏
            sources.filter { it != Source.APPLE && it != Source.YTMUSIC }.map { src ->
                async {
                    try { searchOne(src, "圣诞快乐") }
                    catch (e: Exception) { synchronized(failed) { failed += src.label }; emptyList() }
                }
            }.awaitAll().forEach { all += it }
        }
        val seen = HashSet<String>()
        val filtered = all.filter { t ->
            // Apple 只有 30 秒试听、YT Music 未登录标灰，都不进圣诞歌单
            if (t.source == Source.APPLE || t.source == Source.YTMUSIC) return@filter false
            if (t.durationSec > 0 && (t.durationSec < 60 || t.durationSec > 12 * 60)) return@filter false
            seen.add("${t.title.trim().lowercase()}|${t.artist.trim().lowercase()}")
        }.sortedByDescending { it.playable }.take(30)
        return filtered to failed
    }

    suspend fun fetchDailyRecommend(): List<Track> = io {
        val body = weapiJson("/v3/discovery/recommend/songs", JSONObject())
        val songs = body.optJSONObject("data")?.optJSONArray("dailySongs")
            ?: body.optJSONArray("recommend") ?: return@io emptyList()
        (0 until songs.length()).map { neteaseTrack(songs.getJSONObject(it)) }
    }

    suspend fun fetchDiscoverPlaylists(uid: Long): List<PlaylistInfo> = io {
        if (loggedIn) {
            try {
                val body = weapiJson("/v1/discovery/recommend/resource", JSONObject())
                val rec = body.optJSONArray("recommend")
                if (rec != null && rec.length() > 0) {
                    return@io (0 until rec.length())
                        .map { normalizePlaylist(rec.getJSONObject(it), uid) }.take(12)
                }
            } catch (e: Exception) { /* 回退热门精选 */ }
        }
        val body = weapiJson(
            "/personalized/playlist",
            JSONObject().put("limit", 12).put("total", true).put("n", 1000),
            cookie = "",
        )
        val list = body.optJSONArray("result") ?: return@io emptyList()
        (0 until list.length()).map { normalizePlaylist(list.getJSONObject(it), uid) }
    }

    /** 红心：/radio/like {alg:itembased,trackId,like:"true"/"false",time:"3"}，错误显形。 */
    suspend fun likeSong(songId: String, like: Boolean): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        val body = weapiJson(
            "/radio/like",
            JSONObject().put("alg", "itembased").put("trackId", songId.toLong())
                .put("like", like.toString()).put("time", "3"),
        )
        if (body.optInt("code") == 200) {
            if (like) "已红心" else "已取消红心"
        } else {
            throw Exception(
                "红心失败（${body.optString("message").ifEmpty { "code ${body.opt("code") ?: "?"}" }}），稍后再试"
            )
        }
    }

    suspend fun fetchLikedIds(uid: Long): Set<Long> = io {
        val body = weapiJson("/song/like/get", JSONObject().put("uid", uid))
        val ids = body.optJSONArray("ids") ?: return@io emptySet()
        (0 until ids.length()).map { ids.optLong(it) }.filter { it > 0 }.toSet()
    }

    suspend fun addToPlaylist(pid: Long, trackId: Long): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        val body = weapiJson(
            "/playlist/manipulate/tracks",
            JSONObject().put("op", "add").put("pid", pid)
                .put("trackIds", JSONArray().put(trackId.toString()).toString())
                .put("imme", "true"),
        )
        if (body.optInt("code") == 200) "已收藏到歌单"
        else throw Exception(
            body.optString("message")
                .ifEmpty { "收藏失败（code ${body.opt("code") ?: "?"}），稍后再试" }
        )
    }

    suspend fun removeFromPlaylist(pid: Long, trackId: Long): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        val body = weapiJson(
            "/playlist/manipulate/tracks",
            JSONObject().put("op", "del").put("pid", pid)
                .put("trackIds", JSONArray().put(trackId.toString()).toString())
                .put("imme", "true"),
        )
        writeResult(body, "已从歌单移除")
    }

    suspend fun playlistCreate(name: String, privacy: Boolean): Pair<String, Long> = io {
        if (!loggedIn) throw Exception("先扫码登录")
        val body = weapiJson(
            "/playlist/create",
            JSONObject().put("name", name).put("privacy", if (privacy) 10 else 0)
                .put("type", "NORMAL"),
        )
        val msg = writeResult(body, "歌单「$name」已创建")
        msg to (body.optJSONObject("playlist")?.optLong("id") ?: body.optLong("id"))
    }

    suspend fun playlistDelete(id: Long): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        writeResult(
            weapiJson("/playlist/remove", JSONObject().put("ids", "[$id]")),
            "歌单已删除",
        )
    }

    suspend fun playlistRename(id: Long, name: String, description: String = ""): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        val body = weapiJson(
            "/playlist/update/name",
            JSONObject().put("id", id).put("name", name),
        )
        if (description.isNotEmpty()) {
            weapiJson(
                "/playlist/desc/update",
                JSONObject().put("id", id).put("desc", description),
            )
        }
        writeResult(body, "歌单已改名")
    }

    suspend fun playlistSubscribe(id: Long, subscribe: Boolean): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        writeResult(
            weapiJson(
                if (subscribe) "/playlist/subscribe" else "/playlist/unsubscribe",
                JSONObject().put("id", id),
            ),
            if (subscribe) "已收藏歌单" else "已取消收藏歌单",
        )
    }

    // ---------------- 歌手 / 专辑 / 评论 / 相似 / MV ----------------

    data class ArtistDetail(val artist: ArtistInfo, val hotSongs: List<Track>, val albums: List<AlbumInfo>)

    suspend fun fetchArtistDetail(id: Long): ArtistDetail = io {
        val head = try {
            weapiJson("/artist/head/info/get", JSONObject().put("id", id))
        } catch (e: Exception) { null }
        val top = weapiJson("/artist/top/song", JSONObject().put("id", id))
        val albumsRes = try {
            weapiJson("/artist/albums/$id", JSONObject().put("limit", 60).put("offset", 0).put("total", true))
        } catch (e: Exception) { null }
        val hotArr = top.optJSONArray("songs")
        val hot = if (hotArr != null) (0 until hotArr.length())
            .map { neteaseTrack(hotArr.getJSONObject(it)) } else emptyList()
        val data = head?.optJSONObject("data")
        val a = data?.optJSONObject("artist") ?: head?.optJSONObject("artist") ?: JSONObject()
        val identify = data?.optJSONObject("identify")
        val artist = ArtistInfo(
            id = id,
            name = a.optString("name").ifEmpty {
                hot.firstOrNull()?.artist?.split(" / ")?.firstOrNull() ?: "歌手"
            },
            cover = httpsUpgrade(
                a.optString("cover").ifEmpty { a.optString("picUrl") }
                    .ifEmpty { a.optString("img1v1Url") }
            ),
            brief = a.optString("briefDesc").ifEmpty { identify?.optString("imageDesc") ?: "" }.take(1200),
            musicSize = a.optInt("musicSize"), albumSize = a.optInt("albumSize"),
            mvSize = a.optInt("mvSize"),
            fans = a.optLong("fansCount").takeIf { it > 0 }
                ?: data?.optJSONObject("user")?.optLong("followeds") ?: 0,
            followed = a.optBoolean("followed") ||
                (data?.optJSONObject("user")?.optBoolean("followed") ?: false),
        )
        val hotAlbums = albumsRes?.optJSONArray("hotAlbums")
        val albums = if (hotAlbums != null) (0 until hotAlbums.length())
            .map { normalizeAlbum(hotAlbums.getJSONObject(it)) } else emptyList()
        ArtistDetail(artist, hot, albums)
    }

    suspend fun artistFollow(id: Long, follow: Boolean): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        val body = weapiJson(
            if (follow) "/artist/sub" else "/artist/unsub",
            JSONObject().put("artistId", id).put("artistIds", "[$id]"),
        )
        writeResult(body, if (follow) "已关注歌手" else "已取消关注")
    }

    suspend fun fetchAlbumDetail(id: Long): Pair<AlbumInfo, List<Track>> = io {
        val body = weapiJson("/v1/album/$id", JSONObject())
        val albumRaw = body.optJSONObject("album")
        if (albumRaw == null || albumRaw.optLong("id") == 0L) throw Exception("专辑不存在或暂时打不开")
        val songs = body.optJSONArray("songs")
        val album = normalizeAlbum(albumRaw).copy(trackCount = songs?.length() ?: 0)
        val tracks = if (songs != null) (0 until songs.length())
            .map { neteaseTrack(songs.getJSONObject(it)) } else emptyList()
        // 专辑内曲目 al 常不带图，用专辑封面兜底（同类列表排查，1.0.13）
        album to tracks.map { t ->
            if (t.cover.isEmpty() && album.cover.isNotEmpty()) t.copy(cover = album.cover) else t
        }
    }

    data class CommentsPage(val hot: List<SongComment>, val comments: List<SongComment>, val total: Int)

    private fun normalizeComment(c: JSONObject): SongComment {
        val user = c.optJSONObject("user")
        val replied = c.optJSONArray("beReplied")?.optJSONObject(0)
        return SongComment(
            id = c.optLong("commentId"),
            content = c.optString("content"),
            time = c.optLong("time"),
            likedCount = c.optInt("likedCount"),
            liked = c.optBoolean("liked"),
            nickname = user?.optString("nickname")?.ifEmpty { "网易云用户" } ?: "网易云用户",
            avatarUrl = httpsUpgrade(user?.optString("avatarUrl") ?: ""),
            userId = user?.optLong("userId") ?: 0,
            beReplied = if (replied != null && replied.optString("content").isNotEmpty())
                "${replied.optJSONObject("user")?.optString("nickname") ?: ""}：${replied.optString("content")}"
            else "",
        )
    }

    suspend fun fetchComments(songId: Long, offset: Int = 0, limit: Int = 30): CommentsPage = io {
        val body = weapiJson(
            "/v1/resource/comments/R_SO_4_$songId",
            JSONObject().put("rid", "R_SO_4_$songId").put("limit", limit)
                .put("offset", offset).put("beforeTime", 0),
        )
        fun parse(key: String): List<SongComment> {
            val a = body.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { normalizeComment(a.getJSONObject(it)) }
        }
        CommentsPage(
            hot = if (offset == 0) parse("hotComments") else emptyList(),
            comments = parse("comments"),
            total = body.optInt("total"),
        )
    }

    suspend fun commentAdd(songId: Long, content: String): String = io {
        if (!loggedIn) throw Exception("先扫码登录再评论")
        val body = weapiJson(
            "/resource/comments/add",
            JSONObject().put("threadId", "R_SO_4_$songId").put("content", content)
                .put("resourceType", "0").put("expressionPicId", "-1").put("bubbleId", "-1"),
        )
        writeResult(body, "评论已发布")
    }

    suspend fun commentLike(songId: Long, commentId: Long, like: Boolean): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        val body = weapiJson(
            if (like) "/v1/comment/like" else "/v1/comment/unlike",
            JSONObject().put("threadId", "R_SO_4_$songId").put("commentId", commentId),
        )
        writeResult(body, if (like) "已点赞" else "已取消点赞")
    }

    suspend fun fetchSimilar(songId: Long): List<Track> = io {
        val body = weapiJson("/v1/discovery/simiSong", JSONObject().put("songid", songId))
        val raw = body.optJSONArray("songs") ?: return@io emptyList()
        val ids = (0 until raw.length()).map { raw.getJSONObject(it).optLong("id") }
            .filter { it > 0 }
        val detailed = fetchTracksByIds(ids)
        detailed.ifEmpty {
            (0 until raw.length()).map { neteaseTrack(raw.getJSONObject(it)) }
        }
    }

    data class MvInfo(val url: String, val name: String, val artist: String, val cover: String, val playCount: Long)

    suspend fun fetchMvInfo(mvId: Long): MvInfo = io {
        val detail = try {
            weapiJson("/v1/mv/detail", JSONObject().put("id", mvId))
        } catch (e: Exception) { null }
        val play = weapiJson(
            "/song/enhance/play/mv/url",
            JSONObject().put("id", mvId).put("r", 720),
        )
        val url = play.optJSONObject("data")?.optString("url") ?: ""
        if (url.isEmpty()) throw Exception("这个 MV 当前账号播不了（可能需要 VIP 或已下架）")
        val data = detail?.optJSONObject("data")
        MvInfo(
            url = url.replaceFirst("http:", "https:"),
            name = data?.optString("name") ?: "",
            artist = data?.optString("artistName") ?: "",
            cover = httpsUpgrade(data?.optString("cover") ?: ""),
            playCount = data?.optLong("playCount") ?: 0,
        )
    }

    // ---------------- FM / 心动 / 排行 / 最近 / 热搜 ----------------

    suspend fun fetchPersonalFm(): List<Track> = io {
        if (!loggedIn) throw Exception("私人 FM 要先扫码登录")
        val body = weapiJson("/v1/radio/get", JSONObject())
        val raw = body.optJSONArray("data") ?: return@io emptyList()
        val ids = (0 until raw.length()).map { raw.getJSONObject(it).optLong("id") }
            .filter { it > 0 }
        val detailed = fetchTracksByIds(ids)
        detailed.ifEmpty { (0 until raw.length()).map { neteaseTrack(raw.getJSONObject(it)) } }
    }

    suspend fun fmTrash(songId: Long): String = io {
        if (!loggedIn) throw Exception("先扫码登录")
        writeResult(
            weapiJson(
                "/radio/trash/add",
                JSONObject().put("songId", songId).put("alg", "RT").put("time", 25),
            ),
            "已减少这类推荐",
        )
    }

    suspend fun fetchIntelligence(songId: String, playlistId: Long): List<Track> = io {
        if (!loggedIn) throw Exception("心动模式要先扫码登录")
        val body = weapiJson(
            "/playmode/intelligence/list",
            JSONObject().put("songId", songId.toLong()).put("playlistId", playlistId)
                .put("startMusicId", songId.toLong()).put("type", "fromPlayOne")
                .put("count", 30),
        )
        val items = body.optJSONArray("data")
        val ids = if (items != null) (0 until items.length()).map { i ->
            val item = items.getJSONObject(i)
            item.optJSONObject("songInfo")?.optLong("id")?.takeIf { it > 0 }
                ?: item.optLong("id")
        }.filter { it > 0 } else emptyList()
        val tracks = fetchTracksByIds(ids)
        if (tracks.isEmpty()) {
            throw Exception(
                body.optString("message")
                    .ifEmpty { "心动模式没返回歌曲（code ${body.opt("code") ?: "?"}）" }
            )
        }
        tracks
    }

    suspend fun fetchPlayRecord(uid: Long, weekly: Boolean = true): List<Track> = io {
        val type = if (weekly) 1 else 0
        val body = weapiJson(
            "/v1/play/record",
            JSONObject().put("uid", uid).put("type", type),
        )
        if (body.optInt("code") != 200) {
            throw Exception(
                body.optString("msg")
                    .ifEmpty { "听歌排行不可用 code=${body.optInt("code")}" }
            )
        }
        val list = body.optJSONArray(if (weekly) "weekData" else "allData")
            ?: return@io emptyList()
        val tracks = (0 until list.length()).map { i ->
            val item = list.getJSONObject(i)
            val t = neteaseTrack(item.optJSONObject("song") ?: item)
            // 次数走独立字段，UI 固定右列；不再拼进专辑名挤歌名（1.0.13）
            t.copy(playCount = item.optInt("playCount"))
        }
        // 排行接口的 song 常缺 al.picUrl：缺封面的用歌曲详情回填真实封面
        // （顺带补专辑/时长），回填失败保留原行不整页报错。
        val missingIds = tracks.filter { it.cover.isEmpty() }
            .mapNotNull { it.sid.toLongOrNull() }.filter { it > 0 }
        if (missingIds.isEmpty()) return@io tracks
        val detailed = try {
            fetchTracksByIds(missingIds).associateBy { it.sid }
        } catch (e: Exception) { emptyMap() }
        tracks.map { t ->
            val d = detailed[t.sid] ?: return@map t
            t.copy(
                cover = t.cover.ifEmpty { d.cover },
                album = t.album.ifEmpty { d.album },
                durationSec = if (t.durationSec > 0) t.durationSec else d.durationSec,
            )
        }
    }

    suspend fun fetchRecentSongs(limit: Int = 50): List<Track> = io {
        if (!loggedIn) return@io emptyList()
        val body = weapiJson("/play-record/song/list", JSONObject().put("limit", limit))
        val data = body.optJSONObject("data")
        val list = data?.optJSONArray("list") ?: body.optJSONArray("data")
            ?: return@io emptyList()
        val ids = (0 until list.length()).map { i ->
            val item = list.getJSONObject(i)
            item.optJSONObject("data")?.optLong("id")?.takeIf { it > 0 } ?: item.optLong("id")
        }.filter { it > 0 }.take(limit)
        fetchTracksByIds(ids)
    }

    suspend fun fetchHotSearch(): List<String> = io {
        val body = weapiJson("/search/hot", JSONObject().put("type", 1111), cookie = "")
        val hots = body.optJSONObject("result")?.optJSONArray("hots") ?: return@io emptyList()
        (0 until hots.length()).map { hots.getJSONObject(it).optString("first") }
            .filter { it.isNotEmpty() }.take(15)
    }

    suspend fun fetchSearchSuggest(kw: String): List<String> = io {
        try {
            val body = weapiJson("/search/suggest/web", JSONObject().put("s", kw), cookie = "")
            val result = body.optJSONObject("result") ?: return@io emptyList()
            val out = mutableListOf<String>()
            for (key in listOf("songs", "artists", "albums", "playlists")) {
                val a = result.optJSONArray(key) ?: continue
                for (i in 0 until a.length()) {
                    val name = a.getJSONObject(i).optString("name")
                    if (name.isNotEmpty() && name !in out) out += name
                }
            }
            out.take(8)
        } catch (e: Exception) { emptyList() }
    }

    data class UserStats(
        val level: Int, val listenSongs: Int, val follows: Int,
        val followeds: Int, val signature: String,
        // 个人主页（1.0.13）：detail 里的真实昵称/头像/歌单数，
        // 与 account/get 的 Profile 互为兜底，文案不写死任何人名字。
        val nickname: String = "", val avatar: String = "",
        val playlistCount: Int = 0,
    )

    suspend fun fetchUserStats(uid: Long): UserStats? = io {
        if (!loggedIn) return@io null
        val body = weapiJson("/v1/user/detail/$uid", JSONObject())
        val profile = body.optJSONObject("profile")
        UserStats(
            level = body.optInt("level"),
            listenSongs = body.optInt("listenSongs"),
            follows = profile?.optInt("follows") ?: 0,
            followeds = profile?.optInt("followeds") ?: 0,
            signature = profile?.optString("signature") ?: "",
            nickname = profile?.optString("nickname") ?: "",
            avatar = httpsUpgrade(profile?.optString("avatarUrl") ?: ""),
            playlistCount = profile?.optInt("playlistCount") ?: 0,
        )
    }
}
