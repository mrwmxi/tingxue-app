package com.tingxue.app

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.view.KeyEvent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.FlagSet
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.random.Random

/**
 * 原生播放服务：Media3 ExoPlayer + MediaSessionService 前台服务。
 * - 后台播放、通知栏/锁屏控制（切歌/暂停/进度/封面）
 * - 音频焦点（ExoPlayer handleAudioFocus）、耳机拔出自动暂停（handleAudioBecomingNoisy）
 * - 混源队列：每首播前解析地址（已下载优先本地文件，没网可播）；B站流带 Referer 头
 */
class PlaybackService : MediaSessionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var exo: ExoPlayer
    private var session: MediaSession? = null

    private var queue: List<Track> = emptyList()
    private var index: Int = -1
    private var mode: PlayMode = PlayMode.SEQUENCE
    private var consecutiveErrors = 0
    private var rate = 1f
    private var sleepEndMs = 0L
    private var sleepAfterTrack = false
    private var sleepJob: Job? = null
    private var resolveJob: Job? = null
    private var eqPresetId: String = "flat" // 均衡器预设（1.0.16）
    private var eqStatus: String = ""

    // ---- 锁屏/通知栏歌词（与 iOS 同步，默认开）----
    // 当前曲歌词行注入 QueuePlayer 对外报的 MediaMetadata.artist
    // （副行），albumTitle 挪放「歌手 · 专辑」；关/无歌词/前奏恢复
    // 原 artist。注入只改 session 对外元数据，完全不碰 ExoPlayer
    // 的 MediaSource/timeline，播放零打断（见 QueuePlayer 注释）。
    private lateinit var queuePlayer: QueuePlayer
    private var lyricsJob: Job? = null
    private var lyricsKey: String? = null // 已加载/已尝试拉歌词的 track key
    private var lyricLines: List<LyricLine> = emptyList()
    private var shownLyricLine: String? = null // 当前注入副行的歌词行
    private var shownLyricKey: String? = null // 该行所属 track key（防串话）

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Downloads.init(this)
        mode = Store.playMode
        rate = Store.playRate // 1.0.19：倍速跨重启记忆（对齐 iOS）

        exo = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // 耳机拔出暂停
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exo.repeatMode = if (mode == PlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exo.addListener(playerListener)
        // 均衡器：恢复上次预设（session 可能尚未初始化，播放时再应用一次）
        eqPresetId = Store.eqPreset
        applyEq()

        queuePlayer = QueuePlayer(exo)
        val sessionActivity = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, queuePlayer)
            .setCallback(SessionCallback())
            .setSessionActivity(sessionActivity)
            .build()

        // 通知栏：Media3 默认媒体通知（封面/标题/切歌/暂停/进度），换雪花小图标
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setNotificationId(NOTIFICATION_ID)
                .build()
                .apply { setSmallIcon(R.drawable.ic_stat_snow) }
        )

        PlaybackState.update { it.copy(mode = mode, rate = rate) }
        startTicker()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // 划掉任务时若已暂停则停服务；播放中保留后台播放
        if (!exo.playWhenReady || exo.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        resolveJob?.cancel()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        EqualizerEngine.release()
        super.onDestroy()
    }

    // ---------------- 队列逻辑 ----------------

    private fun playQueue(tracks: List<Track>, start: Int) {
        queue = tracks
        index = start.coerceIn(0, tracks.lastIndex.coerceAtLeast(0))
        consecutiveErrors = 0
        publish()
        playCurrent()
    }

    private fun playAt(i: Int) {
        if (i !in queue.indices) return
        index = i
        consecutiveErrors = 0
        publish()
        playCurrent()
    }

    private fun playCurrent() {
        val track = queue.getOrNull(index) ?: return
        // 切歌先撤下上一首的锁屏歌词行，再异步拉这首的（本地缓存优先）
        resetLockLyrics()
        ensureLockLyrics(track)
        resolveJob?.cancel()
        PlaybackState.update { it.copy(loading = true, positionMs = 0, durationMs = track.durationSec * 1000L) }
        resolveJob = scope.launch {
            try {
                val downloaded = Downloads.entryFor(track)
                val (uri, headers, coverUri) = when {
                    downloaded != null -> Triple(
                        Uri.fromFile(File(downloaded.audioFile)),
                        emptyMap(),
                        if (downloaded.coverFile.isNotEmpty())
                            Uri.fromFile(File(downloaded.coverFile)) else track.cover.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) },
                    )
                    track.source == Source.LOCAL -> Triple(
                        Uri.parse(track.sid), emptyMap(),
                        track.cover.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) },
                    )
                    else -> {
                        val r = Api.resolvePlayUrl(track)
                        Triple(Uri.parse(r.url), r.headers, track.cover.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) })
                    }
                }
                val item = MediaItem.Builder()
                    .setUri(uri)
                    .setMediaId(track.key)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setAlbumTitle(track.album)
                            .setArtworkUri(coverUri)
                            .build()
                    )
                    .build()
                val dataSourceFactory = if (uri.scheme == "http" || uri.scheme == "https") {
                    DefaultHttpDataSource.Factory()
                        .setUserAgent(
                            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Edg/124.0.0.0"
                        )
                        // 网易云外链 https -> http://*.music.126.net，必须允许跨协议重定向
                        // （明文范围由 network_security_config 限定在音乐源域名）
                        .setAllowCrossProtocolRedirects(true)
                        .setConnectTimeoutMs(15_000)
                        .setReadTimeoutMs(30_000)
                        .apply { if (headers.isNotEmpty()) setDefaultRequestProperties(headers) }
                } else {
                    DefaultDataSource.Factory(this@PlaybackService)
                }
                val source = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                exo.setMediaSource(source)
                exo.prepare()
                applyEq() // audioSession 就绪后确保预设挂上（换曲不重复建 EQ）
                exo.playbackParameters = PlaybackParameters(rate)
                exo.play()
                consecutiveErrors = 0
                Store.rememberRecent(track)
                if (downloaded == null && track.source != Source.LOCAL) {
                    // 试听等提示在 resolve 时已带 note，这里不重复弹窗
                }
            } catch (e: Exception) {
                PlaybackState.update {
                    it.copy(loading = false, error = "「${track.title}」${e.message ?: "不可播"}")
                }
                autoSkipAfterError()
            }
            publish()
        }
    }

    private fun autoSkipAfterError() {
        consecutiveErrors++
        if (queue.size > 1 && consecutiveErrors < queue.size && mode != PlayMode.REPEAT_ONE) {
            index = nextIndex()
            publish()
            playCurrent()
        }
    }

    private fun nextIndex(): Int = when {
        queue.isEmpty() -> -1
        mode == PlayMode.SHUFFLE && queue.size > 1 -> {
            var n = index
            while (n == index) n = Random.nextInt(queue.size)
            n
        }
        else -> (index + 1) % queue.size
    }

    private fun next() {
        if (queue.isEmpty()) return
        index = nextIndex()
        consecutiveErrors = 0
        publish()
        playCurrent()
    }

    private fun previous() {
        if (queue.isEmpty()) return
        if (exo.currentPosition > 3000) {
            exo.seekTo(0)
            updateLockLyricLine()
            publish()
            return
        }
        index = if (mode == PlayMode.SHUFFLE && queue.size > 1) nextIndex()
        else (index - 1 + queue.size) % queue.size
        consecutiveErrors = 0
        publish()
        playCurrent()
    }

    // ---- 播放控制统一入口（1.0.11）：App 内自定义命令、系统媒体
    // 控件/通知栏/锁屏/耳机键的标准 Player 命令、媒体按钮事件
    // 全部走这里，与迷你条/播放页同一条命令链路，不再各走各的。
    private fun playInternal() {
        if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
        exo.play()
        publish()
    }

    private fun pauseInternal() {
        exo.pause()
        publish()
    }

    private fun toggleInternal() {
        // 以 playWhenReady 为准：缓冲中 isPlaying=false 但用户点
        // 暂停应取消播放意图，不能误判成继续 play（1.0.10 结论）
        if (exo.playWhenReady) pauseInternal() else playInternal()
    }

    private fun seekInternal(ms: Long) {
        exo.seekTo(ms.coerceAtLeast(0))
        updateLockLyricLine() // 拖进度后副行立刻跟到新位置的歌词行
        publish()
    }

    private fun removeAt(i: Int) {
        if (i !in queue.indices) return
        val wasCurrent = i == index
        queue = queue.toMutableList().apply { removeAt(i) }
        when {
            queue.isEmpty() -> {
                index = -1
                exo.stop(); exo.clearMediaItems()
            }
            i < index -> index--
            wasCurrent -> {
                index = index.coerceAtMost(queue.lastIndex)
                publish(); playCurrent(); return
            }
        }
        publish()
    }

    /** 队列去重（1.0.21）：同 key 只留一首；当前正在播的那首必留，
     *  其余重复项（含排在当前之前的同曲）移除，播放不中断。 */
    private fun dedupeQueue() {
        if (queue.size < 2) return
        val currentKey = queue.getOrNull(index)?.key
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<Track>()
        var newIndex = -1
        queue.forEachIndexed { i, t ->
            val isCurrent = i == index
            if (isCurrent || (t.key != currentKey && seen.add(t.key))) {
                if (isCurrent) newIndex = kept.size
                kept += t
            }
        }
        if (kept.size == queue.size) return
        queue = kept
        index = if (newIndex >= 0) newIndex else index.coerceIn(0, queue.lastIndex)
        publish()
    }

    // 队列倒序（1.0.22）：整队反转，当前正在播的那首位置同步换算，播放不中断
    private fun reverseQueue() {
        if (queue.size < 2) return
        queue = queue.reversed()
        if (index in queue.indices) index = queue.lastIndex - index
        publish()
    }

    // 队列打乱（1.0.23）：当前正在播的那首留在原位，其余打乱，播放不中断
    private fun shuffleQueue() {
        if (queue.size < 3) return
        if (index in queue.indices) {
            val current = queue[index]
            val others = queue.filterIndexed { i, _ -> i != index }.shuffled().toMutableList()
            others.add(index, current)
            queue = others
        } else {
            queue = queue.shuffled()
        }
        publish()
    }

    // 清已播（1.0.23）：移除当前歌之前的曲目，当前歌变队首，播放不中断
    private fun clearPlayed() {
        if (index <= 0 || index !in queue.indices) return
        queue = queue.drop(index)
        index = 0
        publish()
    }

    // 清后续（1.0.24）：移除当前歌之后的曲目，只留已播与当前歌，播放不中断
    private fun clearUpcoming() {
        if (index !in queue.indices || index >= queue.lastIndex) return
        queue = queue.take(index + 1)
        publish()
    }

    private fun addNext(track: Track) {
        val list = queue.toMutableList()
        val at = if (index in list.indices) index + 1 else list.size
        list.add(at, track)
        queue = list
        if (index < 0) { index = 0; publish(); playCurrent() } else publish()
    }

    private fun setMode(m: PlayMode) {
        mode = m
        Store.playMode = m
        exo.repeatMode = if (m == PlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        publish()
    }

    private fun addToQueue(track: Track) {
        queue = queue + track
        if (index < 0) { index = 0; publish(); playCurrent() } else publish()
    }

    private fun appendQueue(tracks: List<Track>) {
        val seen = queue.map { it.key }.toSet()
        queue = queue + tracks.filter { it.key !in seen }
        publish()
    }

    private fun move(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val list = queue.toMutableList()
        val item = list.removeAt(from); list.add(to, item)
        queue = list
        index = when {
            index == from -> to
            from < index && to >= index -> index - 1
            from > index && to <= index -> index + 1
            else -> index
        }
        publish()
    }

    /** 均衡器预设应用到 ExoPlayer audioSession（1.0.16）；失败显形到 eqStatus。 */
    private fun applyEq() {
        eqStatus = EqualizerEngine.apply(exo.audioSessionId, EqPreset.from(eqPresetId))
    }

    private fun setEqPreset(id: String) {
        eqPresetId = EqPreset.from(id).id
        Store.eqPreset = eqPresetId
        applyEq()
        publish()
    }

    private fun setRate(r: Float) {
        rate = r.coerceIn(0.75f, 2f)
        Store.playRate = rate
        exo.playbackParameters = PlaybackParameters(rate); publish()
    }

    private fun setSleep(mins: Int) {
        sleepJob?.cancel()
        when {
            mins == 0 -> { sleepEndMs = 0; sleepAfterTrack = false }
            mins == -1 -> { sleepEndMs = 0; sleepAfterTrack = true }
            else -> {
                sleepAfterTrack = false
                sleepEndMs = System.currentTimeMillis() + mins * 60_000L
                sleepJob = scope.launch {
                    delay(mins * 60_000L)
                    sleepEndMs = 0; exo.pause()
                    PlaybackState.update { it.copy(error = "睡眠定时到，先停了，晚安", sleepEndMs = 0) }
                    publish()
                }
            }
        }
        publish()
    }

    private fun publish() {
        PlaybackState.update {
            it.copy(
                queue = queue,
                index = index,
                mode = mode,
                rate = rate,
                sleepEndMs = sleepEndMs,
                sleepAfterTrack = sleepAfterTrack,
                eqPreset = eqPresetId,
                eqStatus = eqStatus,
                isPlaying = exo.isPlaying,
                durationMs = if (exo.duration > 0) exo.duration
                else (queue.getOrNull(index)?.durationSec ?: 0) * 1000L,
            )
        }
    }

    // ---------------- 锁屏/通知栏歌词 ----------------

    /** 切歌/清队列：撤下已注入的歌词行，作废上一首的歌词与拉取任务。 */
    private fun resetLockLyrics() {
        lyricsJob?.cancel(); lyricsJob = null
        lyricsKey = null
        lyricLines = emptyList()
        if (shownLyricLine != null) {
            shownLyricLine = null; shownLyricKey = null
            if (::queuePlayer.isInitialized) queuePlayer.notifyMediaMetadataChanged()
        } else {
            shownLyricKey = null
        }
    }

    /**
     * 异步拉当前曲歌词：已下载的本地缓存优先，否则走 Api.fetchLyrics
     * （与播放页同一条路）。开关关时不拉（不白耗流量）；ticker 每拍
     * 都调，中途把开关打开也能补拉。同一首只尝试一次，无歌词/拉取
     * 失败不反复重试，副行保持歌手。
     */
    private fun ensureLockLyrics(track: Track) {
        if (!Store.lockLyricsEnabled) return
        if (lyricsKey == track.key) return
        lyricsKey = track.key
        lyricLines = emptyList()
        lyricsJob?.cancel()
        lyricsJob = scope.launch {
            val lines = try {
                val raw = Downloads.localLyrics(track) ?: Api.fetchLyrics(track)
                raw?.let { LyricsParser.parse(it.yrc, it.lrc, it.tlyric) } ?: emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            // 防切歌串话：歌词回来时当前曲已换了就丢弃，不上别人的行
            if (lyricsKey != track.key || queue.getOrNull(index)?.key != track.key) {
                return@launch
            }
            lyricLines = lines
            updateLockLyricLine() // 歌词到手立刻上副行，不等下一拍 ticker
        }
    }

    /**
     * 按当前进度算当前歌词行，与已注入的行不同才派发元数据变更
     * （逐行更新，不跟着 500ms ticker 一直刷通知）。开关关、无歌词、
     * 前奏/空行、解析流地址期间（Exo 里还是上一首）都恢复歌手行。
     * 单曲循环/拖进度由 ticker 与 seek 入口反复调这里自然跟随。
     */
    private fun updateLockLyricLine() {
        val track = queue.getOrNull(index)
        val line: String? = if (track != null && Store.lockLyricsEnabled &&
            lyricsKey == track.key && exo.currentMediaItem?.mediaId == track.key
        ) {
            val idx = LyricsParser.currentIndex(lyricLines, exo.currentPosition / 1000f)
            lyricLines.getOrNull(idx)?.text?.trim()?.takeIf { it.isNotEmpty() }
        } else null
        val key = if (line != null) track?.key else null
        if (line == shownLyricLine && key == shownLyricKey) return
        shownLyricLine = line
        shownLyricKey = key
        if (::queuePlayer.isInitialized) queuePlayer.notifyMediaMetadataChanged()
    }

    private fun startTicker() {
        scope.launch {
            while (isActive) {
                if (queue.isNotEmpty()) {
                    PlaybackState.update {
                        it.copy(
                            positionMs = exo.currentPosition.coerceAtLeast(0),
                            durationMs = if (exo.duration > 0) exo.duration else it.durationMs,
                            isPlaying = exo.isPlaying,
                            loading = exo.playbackState == Player.STATE_BUFFERING && exo.playWhenReady,
                        )
                    }
                }
                // 锁屏歌词：补拉（开关中途打开）+ 逐行跟随，行没变不派发
                queue.getOrNull(index)?.let { ensureLockLyrics(it) }
                updateLockLyricLine()
                delay(500)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = publish()
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED && mode != PlayMode.REPEAT_ONE) {
                if (sleepAfterTrack) {
                    sleepAfterTrack = false
                    PlaybackState.update { it.copy(error = "睡眠定时到，这首播完先停了，晚安", sleepAfterTrack = false) }
                    exo.pause()
                } else next()
            }
            publish()
        }
        override fun onPlayerError(error: PlaybackException) {
            val track = queue.getOrNull(index)
            PlaybackState.update {
                it.copy(
                    loading = false,
                    error = "播放失败：${track?.title ?: ""}（流地址失效或需登录/VIP）",
                )
            }
            autoSkipAfterError()
        }
    }

    /**
     * 把 ExoPlayer 单曲播放包装成队列播放器（1.0.11 系统媒体控件修复）。
     *
     * 根因：此前只覆写 getAvailableCommands 宣称支持上下曲，但
     * ForwardingPlayer.isCommandAvailable 直接转发给 ExoPlayer——
     * Exo 实际只有单曲 timeline，COMMAND_SEEK_TO_NEXT/PREVIOUS
     * （及 _MEDIA_ITEM 版）恒为不可用。系统媒体卡/控制中心/锁屏
     * 走标准 Player 命令，Media3 legacy stub 在 onSkipToNext/
     * onSkipToPrevious 里先查 isCommandAvailable、通知栏动作也按
     * 可用命令生成，于是外部上下首被判不可用、点了没反应；
     * App 内走自定义 SessionCommand 绕过了这道检查，所以只有
     * 外部控件坏。hasNext/hasPrevious 同理被转发成单曲的 false。
     *
     * 修复：isCommandAvailable 与 getAvailableCommands 对齐；
     * play/pause/seekTo/seekBack/seekForward/stop 等标准命令
     * 全部覆写转发到与 App 内相同的服务队列逻辑（playInternal
     * 等统一入口），系统控件与迷你条/播放页行为一致。
     *
     * 锁屏歌词也注入在这一层：getMediaMetadata/getCurrentMediaItem
     * 把 artist 副行换成当前歌词行、albumTitle 挪放「歌手 · 专辑」，
     * 并向注册的监听者派发 EVENT_MEDIA_METADATA_CHANGED，通知栏
     * （DefaultMediaNotificationProvider 读 session.player 的
     * mediaMetadata.artist 作副行）、锁屏/控制中心（legacy 平台
     * MediaSession 同步同一份元数据）随之逐行更新。选这条路而非
     * exo.replaceMediaItem：官方虽说同 uri 只改元数据可无缝续播，
     * 但本服务是 setMediaSource(自定义 ProgressiveMediaSource，
     * 带 B站 Referer 等请求头）喂的单曲，replace 会经 Exo 默认
     * MediaSourceFactory 重建 source、靠 canUpdateMediaSource 的
     * uri 相等才保留旧 source，任一源的 uri 形态不合就会逐行
     * 重新缓冲甚至丢请求头；自定义通知 provider 只改通知文字
     * 又管不到锁屏媒体卡。注入层完全不碰 Exo 的 source/timeline，
     * 播放零打断，代价是自己维护监听者名单手动派发事件。
     */
    private inner class QueuePlayer(player: Player) : androidx.media3.common.ForwardingPlayer(player) {
        override fun getAvailableCommands(): Player.Commands =
            super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_PLAY_PAUSE)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_BACK)
                .add(Player.COMMAND_SEEK_FORWARD)
                .build()

        // 关键：不能让 ForwardingPlayer 把可用性查询转发给单曲
        // ExoPlayer，否则上面宣称的上下曲命令对外仍是不可用。
        override fun isCommandAvailable(command: Int): Boolean =
            getAvailableCommands().contains(command)

        // ---- 锁屏歌词元数据注入 ----
        // ForwardingPlayer 不公开监听者名单，自己记一份才能在歌词行
        // 变化时手动派发 EVENT_MEDIA_METADATA_CHANGED；注册仍走
        // super.addListener，Exo 的事件照常转发且 player 实例是本层。
        private val metadataListeners = mutableListOf<Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            if (listener !in metadataListeners) metadataListeners.add(listener)
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            metadataListeners.remove(listener)
            super.removeListener(listener)
        }

        override fun getMediaMetadata(): MediaMetadata {
            val base = super.getMediaMetadata()
            val line = shownLyricLine ?: return base
            // 双重防串话：注入行所属 key 必须正是 Exo 当前曲的 mediaId
            if (super.getCurrentMediaItem()?.mediaId != shownLyricKey) return base
            val album = listOf(base.artist, base.albumTitle)
                .mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
                .joinToString(" · ")
            return base.buildUpon()
                .setArtist(line)
                .setAlbumTitle(album.ifEmpty { null })
                .build()
        }

        // legacy 平台会话/Android Auto 有的读 currentMediaItem 的
        // 元数据而非 getMediaMetadata，一并注入，保持两处一致。
        override fun getCurrentMediaItem(): MediaItem? =
            super.getCurrentMediaItem()?.let { injectLyric(it) }

        override fun getMediaItemAt(index: Int): MediaItem {
            val item = super.getMediaItemAt(index)
            return if (index == super.getCurrentMediaItemIndex()) injectLyric(item) else item
        }

        private fun injectLyric(item: MediaItem): MediaItem {
            if (shownLyricLine == null || item.mediaId != shownLyricKey) return item
            return item.buildUpon().setMediaMetadata(mediaMetadata).build()
        }

        /** 歌词行变化后通知所有监听者（通知栏/锁屏/控制器）刷新元数据。 */
        @androidx.annotation.OptIn(UnstableApi::class)
        fun notifyMediaMetadataChanged() {
            val metadata = mediaMetadata
            val events = Player.Events(
                FlagSet.Builder().add(Player.EVENT_MEDIA_METADATA_CHANGED).build()
            )
            // 拷贝名单再派发，防监听者在回调里增删监听者
            val listeners = metadataListeners.toList()
            listeners.forEach { it.onMediaMetadataChanged(metadata) }
            listeners.forEach { it.onEvents(this, events) }
        }

        override fun play() = playInternal()
        override fun pause() = pauseInternal()
        override fun seekTo(positionMs: Long) = seekInternal(positionMs)
        override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
            // Exo timeline 只有当前单曲（下标恒 0），外部控制器
            // 的下标不对应服务队列下标；只按位置 seek，不误切歌。
            seekInternal(positionMs)
        }
        override fun seekToDefaultPosition() = seekInternal(0)
        override fun seekBack() {
            exo.seekBack()
            publish()
        }
        override fun seekForward() {
            exo.seekForward()
            publish()
        }
        override fun stop() {
            exo.stop()
            publish()
        }

        override fun seekToNext() = next()
        override fun seekToNextMediaItem() = next()
        override fun seekToPrevious() = previous()
        override fun seekToPreviousMediaItem() = previous()
        override fun hasNextMediaItem() = queue.size > 1
        override fun hasPreviousMediaItem() = queue.size > 1
        @Deprecated("Deprecated in Java")
        override fun hasNext() = queue.size > 1
        @Deprecated("Deprecated in Java")
        override fun hasPrevious() = queue.size > 1
        // 不再伪造 getMediaItemCount/getCurrentMediaItemIndex 等下标：
        // Exo 实际只有单曲 timeline，伪造的队列下标会让 MediaSession
        // 同步给 controller 的状态自相矛盾（暂停键无反应嫌疑之一，
        // 1.0.10 移除；队列上下曲仍由 seek 覆写走队列逻辑）
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(Commands.PLAY_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(Commands.PLAY_AT, Bundle.EMPTY))
                .add(SessionCommand(Commands.REMOVE_AT, Bundle.EMPTY))
                .add(SessionCommand(Commands.ADD_NEXT, Bundle.EMPTY))
                .add(SessionCommand(Commands.SET_MODE, Bundle.EMPTY))
                .add(SessionCommand(Commands.CLEAR_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(Commands.DEDUPE_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(Commands.REVERSE_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(Commands.SHUFFLE_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(Commands.CLEAR_PLAYED, Bundle.EMPTY))
                .add(SessionCommand(Commands.ADD_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(Commands.APPEND_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(Commands.SET_SLEEP, Bundle.EMPTY))
                .add(SessionCommand(Commands.SET_RATE, Bundle.EMPTY))
                .add(SessionCommand(Commands.MOVE, Bundle.EMPTY))
                .add(SessionCommand(Commands.TOGGLE, Bundle.EMPTY))
                .add(SessionCommand(Commands.PLAY, Bundle.EMPTY))
                .add(SessionCommand(Commands.PAUSE, Bundle.EMPTY))
                .add(SessionCommand(Commands.NEXT, Bundle.EMPTY))
                .add(SessionCommand(Commands.PREVIOUS, Bundle.EMPTY))
                .add(SessionCommand(Commands.SEEK, Bundle.EMPTY))
                .add(SessionCommand(Commands.SET_EQ, Bundle.EMPTY))
                .build()
            // 标准 Player 命令对所有控制器全放行（系统媒体卡/控制
            // 中心/锁屏/耳机键走这条，1.0.11 显式声明，不靠默认）；
            // 自定义队列命令只给自家 App 的 controller，外部控制器
            // 拿不到 PLAY_QUEUE 等私有命令（此前一并给了所有人）。
            val isOwnApp = controller.packageName == packageName ||
                controller.uid == Process.myUid()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    if (isOwnApp) sessionCommands
                    else MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                )
                .setAvailablePlayerCommands(
                    Player.Commands.Builder().addAllCommands().build()
                )
                .build()
        }

        /**
         * 标准 Player 命令一律放行（返回 RESULT_SUCCESS=0 即不拦截）：
         * 系统控件的 play/pause/seek/上下首最终落到 QueuePlayer
         * 覆写、转发服务队列逻辑。显式写出，避免以后误加拦截又把
         * 外部控件堵死（1.0.11）。
         */
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int,
        ): Int = SessionResult.RESULT_SUCCESS

        /**
         * 媒体按钮（耳机线控/蓝牙/系统媒体键）直接接管并转发同一
         * 统一入口，返回 true 表示已处理、legacy stub 不再重复
         * 分发；不认识的键返回 false 交回 Media3 默认处理。
         */
        override fun onMediaButtonEvent(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                ?: return false
            if (event.action != KeyEvent.ACTION_DOWN) return true
            return when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> { next(); true }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { previous(); true }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { playInternal(); true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { pauseInternal(); true }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_HEADSETHOOK -> { toggleInternal(); true }
                KeyEvent.KEYCODE_MEDIA_STOP -> { exo.stop(); publish(); true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { exo.seekForward(); publish(); true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { exo.seekBack(); publish(); true }
                else -> false
            }
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                Commands.PLAY_QUEUE -> {
                    val arr = JSONArray(args.getString("tracks") ?: "[]")
                    val tracks = (0 until arr.length()).map { Track.fromJson(arr.getJSONObject(it)) }
                    if (tracks.isNotEmpty()) playQueue(tracks, args.getInt("index", 0))
                }
                Commands.PLAY_AT -> playAt(args.getInt("index", -1))
                Commands.REMOVE_AT -> removeAt(args.getInt("index", -1))
                Commands.ADD_NEXT -> args.getString("track")?.let {
                    addNext(Track.fromJson(JSONObject(it)))
                }
                Commands.SET_MODE -> PlayMode.entries
                    .firstOrNull { it.name == args.getString("mode") }?.let { setMode(it) }
                Commands.CLEAR_QUEUE -> {
                    queue = emptyList(); index = -1
                    resetLockLyrics()
                    exo.stop(); exo.clearMediaItems(); publish()
                }
                Commands.DEDUPE_QUEUE -> dedupeQueue()
                Commands.REVERSE_QUEUE -> reverseQueue()
                Commands.SHUFFLE_QUEUE -> shuffleQueue()
                Commands.CLEAR_PLAYED -> clearPlayed()
                Commands.CLEAR_UPCOMING -> clearUpcoming()
                Commands.ADD_QUEUE -> args.getString("track")?.let {
                    addToQueue(Track.fromJson(JSONObject(it)))
                }
                Commands.APPEND_QUEUE -> {
                    val arr = JSONArray(args.getString("tracks") ?: "[]")
                    appendQueue((0 until arr.length()).map { Track.fromJson(arr.getJSONObject(it)) })
                }
                Commands.MOVE -> move(args.getInt("from", -1), args.getInt("to", -1))
                Commands.TOGGLE -> toggleInternal()
                Commands.PLAY -> playInternal()
                Commands.PAUSE -> pauseInternal()
                Commands.NEXT -> next()
                Commands.PREVIOUS -> previous()
                Commands.SEEK -> seekInternal(args.getLong("ms", 0))
                Commands.SET_RATE -> setRate(args.getFloat("rate", 1f))
                Commands.SET_SLEEP -> setSleep(args.getInt("mins", 0))
                Commands.SET_EQ -> setEqPreset(args.getString("preset") ?: "flat")
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
