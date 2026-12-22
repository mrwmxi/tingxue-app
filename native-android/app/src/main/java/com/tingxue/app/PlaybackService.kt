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

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Downloads.init(this)
        mode = Store.playMode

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

        val queuePlayer = QueuePlayer(exo)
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

        PlaybackState.update { it.copy(mode = mode) }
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

    private fun setRate(r: Float) {
        rate = r; exo.playbackParameters = PlaybackParameters(r); publish()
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
                isPlaying = exo.isPlaying,
                durationMs = if (exo.duration > 0) exo.duration
                else (queue.getOrNull(index)?.durationSec ?: 0) * 1000L,
            )
        }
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
                    exo.stop(); exo.clearMediaItems(); publish()
                }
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
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
