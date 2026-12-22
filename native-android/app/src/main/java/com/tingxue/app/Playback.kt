package com.tingxue.app

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/** 播放状态（服务与 UI 同进程，StateFlow 直达；通知栏/锁屏走 MediaSession）。 */
data class PlaybackUiState(
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val mode: PlayMode = PlayMode.SEQUENCE,
    val loading: Boolean = false,
    val error: String? = null,
    val rate: Float = 1f,
    val sleepEndMs: Long = 0,
    val sleepAfterTrack: Boolean = false,
) {
    val current: Track? get() = queue.getOrNull(index)
}

object PlaybackState {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state
    fun update(transform: (PlaybackUiState) -> PlaybackUiState) {
        _state.value = transform(_state.value)
    }
    fun consumeError() = update { it.copy(error = null) }
}

object Commands {
    const val PLAY_QUEUE = "com.tingxue.PLAY_QUEUE"
    const val PLAY_AT = "com.tingxue.PLAY_AT"
    const val REMOVE_AT = "com.tingxue.REMOVE_AT"
    const val ADD_NEXT = "com.tingxue.ADD_NEXT"
    const val SET_MODE = "com.tingxue.SET_MODE"
    const val CLEAR_QUEUE = "com.tingxue.CLEAR_QUEUE"
    const val ADD_QUEUE = "com.tingxue.ADD_QUEUE"
    const val MOVE = "com.tingxue.MOVE"
    const val SET_RATE = "com.tingxue.SET_RATE"
    const val SET_SLEEP = "com.tingxue.SET_SLEEP"
    const val APPEND_QUEUE = "com.tingxue.APPEND_QUEUE"
}

/** UI 侧控制器：通过 MediaController 连 PlaybackService，标准播放控制 + 自定义队列命令。 */
object PlayerController {
    private var future: ListenableFuture<MediaController>? = null
    @Volatile private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()

    fun connect(context: Context) {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        future = MediaController.Builder(context.applicationContext, token).buildAsync().also { f ->
            f.addListener({
                try {
                    controller = f.get()
                    val actions = pending.toList(); pending.clear()
                    actions.forEach { it(controller!!) }
                } catch (e: Exception) {
                    PlaybackState.update { it.copy(error = "播放服务连接失败：${e.message}") }
                }
            }, MoreExecutors.directExecutor())
        }
    }

    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) action(c) else pending += action
    }

    private fun send(command: String, args: Bundle = Bundle()) = withController { c ->
        c.sendCustomCommand(SessionCommand(command, Bundle.EMPTY), args)
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        // 大歌单截取窗口，避免 Binder 事务过大（队列以当前曲为中心保留 300 首）
        var list = tracks
        var index = startIndex.coerceIn(0, tracks.lastIndex)
        if (tracks.size > 300) {
            val from = (index - 50).coerceAtLeast(0)
            val to = (from + 300).coerceAtMost(tracks.size)
            list = tracks.subList(from, to)
            index -= from
        }
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        send(Commands.PLAY_QUEUE, Bundle().apply {
            putString("tracks", arr.toString())
            putInt("index", index)
        })
    }

    fun playAt(index: Int) = send(Commands.PLAY_AT, Bundle().apply { putInt("index", index) })
    fun removeAt(index: Int) = send(Commands.REMOVE_AT, Bundle().apply { putInt("index", index) })
    fun addNext(track: Track) = send(Commands.ADD_NEXT, Bundle().apply {
        putString("track", track.toJson().toString())
    })
    fun setMode(mode: PlayMode) = send(Commands.SET_MODE, Bundle().apply { putString("mode", mode.name) })
    fun clearQueue() = send(Commands.CLEAR_QUEUE)
    fun addToQueue(track: Track) = send(Commands.ADD_QUEUE, Bundle().apply {
        putString("track", track.toJson().toString())
    })
    fun appendQueue(tracks: List<Track>) {
        val arr = JSONArray(); tracks.forEach { arr.put(it.toJson()) }
        send(Commands.APPEND_QUEUE, Bundle().apply { putString("tracks", arr.toString()) })
    }
    fun move(from: Int, to: Int) = send(Commands.MOVE, Bundle().apply {
        putInt("from", from); putInt("to", to)
    })
    fun setRate(rate: Float) = send(Commands.SET_RATE, Bundle().apply { putFloat("rate", rate) })
    /** mins: 0=关，-1=播完这首，其余=分钟数（空间版睡眠定时）。 */
    fun setSleep(mins: Int) = send(Commands.SET_SLEEP, Bundle().apply { putInt("mins", mins) })

    fun toggle() = withController { c -> if (c.isPlaying) c.pause() else c.play() }
    fun play() = withController { it.play() }
    fun pause() = withController { it.pause() }
    fun next() = withController { it.seekToNext() }
    fun previous() = withController { it.seekToPrevious() }
    fun seekTo(ms: Long) = withController { it.seekTo(ms) }
}
