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
 *  - 六源顺序：网易云/QQ音乐/B站/酷狗/酷我/咪咕，参数照 actions.ts 多源段。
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

    private fun searchMigu(kw: String): List<Track> {
        val switch = enc("{\"song\":1,\"album\":0,\"singer\":0,\"tagSong\":1,\"mvSong\":0,\"songlist\":0,\"bestShow\":1}")
        val r = request(
            "https://app.c.nf.migu.cn/MIGUM3.0/v1.0/content/search_all.do?text=${enc(kw)}&pageNo=1&pageSize=20&searchSwitch=$switch",
            mapOf("Referer" to "https://music.migu.cn", "channel" to "0146951", "uid" to "12345678"),
        )
        val songs = JSONObject(r.body).optJSONObject("songResultData")?.optJSONArray("result")
        if (songs == null || songs.length() == 0) {
            throw Exception("咪咕搜索从当前网络返回为空，暂时不可用")
        }
        return (0 until songs.length()).map { i ->
            val s = songs.getJSONObject(i)
            val singers = s.optJSONArray("singers")
            Track(
                source = Source.MIGU,
                sid = s.optString("copyrightId").ifEmpty { s.optString("songId") },
                title = strip(s.optString("name")).ifEmpty { "未知歌曲" },
                artist = singers?.let { a ->
                    (0 until a.length()).map { a.getJSONObject(it).optString("name") }
                        .filter { it.isNotEmpty() }.joinToString(" / ")
                }?.ifEmpty { "未知歌手" } ?: "未知歌手",
                album = s.optJSONObject("album")?.optString("name") ?: "",
                cover = httpsUpgrade(
                    s.optJSONArray("imgItems")?.optJSONObject(0)?.optString("img") ?: ""
                ),
                durationSec = s.optString("duration").toDoubleOrNull()?.toInt() ?: 0,
            )
        }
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
            Source.MIGU -> {
                val r = request(
                    "https://app.c.nf.migu.cn/MIGUM3.0/strategy/listen-url/v2.4?netType=01&resourceType=E&songId=${enc(track.sid)}&toneFlag=PQ",
                    mapOf("Referer" to "https://music.migu.cn", "channel" to "0146951", "uid" to "12345678"),
                )
                val url = JSONObject(r.body).optJSONObject("data")?.optString("url") ?: ""
                if (url.isEmpty()) throw Exception("咪咕这首暂时取不到播放地址（可能需要登录或 VIP）")
                Resolved(url)
            }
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
            sources.map { src ->
                async {
                    try { searchOne(src, "圣诞快乐") }
                    catch (e: Exception) { synchronized(failed) { failed += src.label }; emptyList() }
                }
            }.awaitAll().forEach { all += it }
        }
        val seen = HashSet<String>()
        val filtered = all.filter { t ->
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
