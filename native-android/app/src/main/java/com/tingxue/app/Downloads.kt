package com.tingxue.app

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 离线下载缓存：歌曲音频 + 封面 + 歌词下载到应用私有存储（filesDir/downloads），
 * 没网也能播已下载歌曲与歌词。只下载公开可播内容，不解锁 VIP。
 */
object Downloads {
    data class Entry(
        val track: Track,
        val audioFile: String,
        val coverFile: String,
        val sizeBytes: Long,
        val downloadedAt: Long,
    )

    private lateinit var dir: File
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    /** 下载中进度 key -> 0..1（-1 表示解析地址中） */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun init(context: Context) {
        dir = File(context.filesDir, "downloads").apply { mkdirs() }
        _entries.value = loadIndex().filter { File(it.audioFile).exists() }
    }

    fun isDownloaded(track: Track) = _entries.value.any { it.track.key == track.key }
    fun entryFor(track: Track) = _entries.value.firstOrNull { it.track.key == track.key }
    fun totalSize() = _entries.value.sumOf { it.sizeBytes }

    fun consumeMessage() { _message.value = null }

    private fun safeName(track: Track) =
        track.key.replace(Regex("[^A-Za-z0-9._-]"), "_")

    fun download(track: Track) {
        if (isDownloaded(track)) { _message.value = "已经下载过了"; return }
        if (_progress.value.containsKey(track.key)) return
        if (!track.playable) { _message.value = track.reason.ifEmpty { "不可播，无法下载" }; return }
        if ((track.source == Source.QISHUI || track.source == Source.BODIAN) && track.preview) {
            _message.value = "${track.source.label}这首只有试听片段，不能下载冒充完整版（完整版需${track.source.label}会员）"; return
        }
        if (track.source == Source.APPLE && track.preview) {
            _message.value = "Apple Music 只有 30 秒试听，不能下载冒充完整版（完整版需订阅）"; return
        }
        if (track.greyed) {
            _message.value = track.reason.ifEmpty { "这首暂时不可播，无法下载" }; return
        }
        _progress.value = _progress.value + (track.key to -1f)
        scope.launch {
            try {
                val resolved = Api.resolvePlayUrl(track)
                if ((track.source == Source.QISHUI || track.source == Source.BODIAN) &&
                    resolved.note.contains("试听")) {
                    throw Exception("${track.source.label}这首只有试听片段，不能下载冒充完整版（完整版需${track.source.label}会员）")
                }
                if (track.source == Source.APPLE && resolved.note.contains("试听")) {
                    throw Exception("Apple Music 只有 30 秒试听，不能下载冒充完整版（完整版需订阅）")
                }
                val audio = File(dir, safeName(track) + ".audio")
                downloadFile(resolved.url, resolved.headers, audio) { p ->
                    _progress.value = _progress.value + (track.key to p)
                }
                // 封面（失败不挡音频）
                var coverPath = ""
                if (track.cover.isNotEmpty()) {
                    try {
                        val cf = File(dir, safeName(track) + ".cover")
                        downloadFile(track.cover, emptyMap(), cf) {}
                        coverPath = cf.absolutePath
                    } catch (e: Exception) { /* 封面失败用占位 */ }
                }
                // 歌词（网易云 yrc/lrc 原文存本地，离线可看）
                try {
                    Api.fetchLyrics(track)?.let { d ->
                        File(dir, safeName(track) + ".lyrics.json").writeText(
                            JSONObject().put("yrc", d.yrc).put("lrc", d.lrc).put("tlyric", d.tlyric).toString()
                        )
                    }
                } catch (e: Exception) { /* 无歌词不挡下载 */ }

                val entry = Entry(track, audio.absolutePath, coverPath, audio.length(), System.currentTimeMillis())
                _entries.value = listOf(entry) + _entries.value.filter { it.track.key != track.key }
                saveIndex()
                _message.value = "已下载「${track.title}」，没网也能听"
            } catch (e: Exception) {
                _message.value = "下载失败：${e.message ?: "未知错误"}"
            } finally {
                _progress.value = _progress.value - track.key
            }
        }
    }

    private fun downloadFile(
        url: String,
        headers: Map<String, String>,
        dest: File,
        onProgress: (Float) -> Unit,
    ) {
        val b = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36")
        headers.forEach { (k, v) -> b.header(k, v) }
        Api.http.newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful) throw Exception("HTTP ${r.code}")
            val body = r.body ?: throw Exception("空响应")
            val total = body.contentLength()
            val tmp = File(dest.absolutePath + ".part")
            var done = 0L
            try {
                body.byteStream().use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
                if (tmp.length() == 0L) throw Exception("下载内容为空")
                // 断流/截断不能当成功存下，否则离线播放到一半坏掉还查不出原因
                if (total > 0 && done < total) throw Exception("下载中断（$done/$total 字节），请重试")
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) throw Exception("保存下载文件失败")
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
        }
    }

    fun delete(entry: Entry) {
        scope.launch {
            listOf(entry.audioFile, entry.coverFile).forEach { if (it.isNotEmpty()) File(it).delete() }
            File(dir, safeName(entry.track) + ".lyrics.json").delete()
            _entries.value = _entries.value.filter { it.track.key != entry.track.key }
            saveIndex()
            _message.value = "已删除下载「${entry.track.title}」"
        }
    }

    /** 离线歌词（下载时存的原文），没有返回 null。 */
    suspend fun localLyrics(track: Track): Api.LyricsData? = withContext(Dispatchers.IO) {
        val f = File(dir, safeName(track) + ".lyrics.json")
        if (!f.exists()) return@withContext null
        try {
            val o = JSONObject(f.readText())
            Api.LyricsData(o.optString("yrc"), o.optString("lrc"), o.optString("tlyric"))
        } catch (e: Exception) {
            null
        }
    }

    private fun saveIndex() {
        val arr = JSONArray()
        _entries.value.forEach { e ->
            arr.put(
                JSONObject()
                    .put("track", e.track.toJson())
                    .put("audioFile", e.audioFile)
                    .put("coverFile", e.coverFile)
                    .put("sizeBytes", e.sizeBytes)
                    .put("downloadedAt", e.downloadedAt)
            )
        }
        Store.downloadsJson = arr.toString()
    }

    private fun loadIndex(): List<Entry> = try {
        val arr = JSONArray(Store.downloadsJson)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Entry(
                track = Track.fromJson(o.getJSONObject("track")),
                audioFile = o.optString("audioFile"),
                coverFile = o.optString("coverFile"),
                sizeBytes = o.optLong("sizeBytes"),
                downloadedAt = o.optLong("downloadedAt"),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}
