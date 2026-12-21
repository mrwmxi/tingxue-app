package com.tingxue.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayerController.connect(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent { TingXueRoot() }
    }
}

/** 底部悬浮 Tab（空间版）：首页 / 搜索 / 歌单 / 收藏 / 设置。下载并入收藏，登录并入设置。 */
private enum class Tab(val label: String) {
    HOME("首页"), SEARCH("搜索"), PLAYLISTS("歌单"), FAVORITES("收藏"), SETTINGS("设置")
}

/** 通用曲目集合页（每日推荐 / 私人 FM / 心动模式 / 听歌排行 / 查看全部）。 */
private data class CollectionState(
    val title: String,
    val subtitle: String,
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = false,
    val emptyText: String = "",
    val needLogin: Boolean = false,
)

@Composable
private fun TingXueRoot() {
    var darkTheme by remember { mutableStateOf(Store.darkTheme) }
    val resolvedDark = darkTheme ?: isSystemInDarkTheme()
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !resolvedDark
        controller.isAppearanceLightNavigationBars = !resolvedDark
    }
    TingXueTheme(dark = darkTheme) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
        TingXueApp(
            darkTheme = darkTheme,
            onThemeChange = { darkTheme = it; Store.darkTheme = it },
        )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TingXueApp(darkTheme: Boolean?, onThemeChange: (Boolean?) -> Unit) {
    val scope = rememberCoroutineScope()
    val playback by PlaybackState.state.collectAsState()
    val downloads by Downloads.entries.collectAsState()
    val downloadProgress by Downloads.progress.collectAsState()
    val downloadMessage by Downloads.message.collectAsState()

    var tab by remember { mutableStateOf(Tab.HOME) }
    var showPlayer by remember { mutableStateOf(false) }
    var playerLyrics by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var snow by remember { mutableStateOf(Store.snowEnabled) }
    var showMenu by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }

    var profile by remember { mutableStateOf(Store.profile) }
    var likedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var playlists by remember { mutableStateOf<List<PlaylistInfo>>(emptyList()) }
    var daily by remember { mutableStateOf<List<Track>>(emptyList()) }
    var accountLoading by remember { mutableStateOf(false) }
    var showLogin by remember { mutableStateOf(false) }
    var openPlaylist by remember { mutableStateOf<PlaylistInfo?>(null) }
    var christmasPlaylists by remember { mutableStateOf<List<PlaylistInfo>>(emptyList()) }
    LaunchedEffect(Unit) {
        christmasPlaylists = try { Api.fetchChristmasPlaylists() } catch (e: Exception) { emptyList() }
    }
    var playlistTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var playlistLoading by remember { mutableStateOf(false) }
    var collection by remember { mutableStateOf<CollectionState?>(null) }
    var showChristmasList by remember { mutableStateOf(false) }

    // 搜索状态
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val searchResults = remember { mutableStateMapOf<Source, Api.SourceResult>() }
    var sourceFilter by remember { mutableStateOf<Source?>(null) }

    // 本地文件
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }

    fun showToast(msg: String) { toast = msg }
    LaunchedEffect(toast) {
        if (toast != null) { delay(3200); toast = null }
    }
    LaunchedEffect(playback.error) {
        playback.error?.let { showToast(it); PlaybackState.consumeError() }
    }
    LaunchedEffect(downloadMessage) {
        downloadMessage?.let { showToast(it); Downloads.consumeMessage() }
    }

    fun refreshAccount() {
        val p = profile ?: return
        accountLoading = true
        scope.launch {
            try {
                likedIds = try { Api.fetchLikedIds(p.userId) } catch (e: Exception) { likedIds }
                playlists = Api.fetchUserPlaylists(p.userId)
            } catch (e: Exception) {
                showToast("歌单同步失败：${e.message}")
            }
            try {
                daily = Api.fetchDailyRecommend()
            } catch (e: Exception) {
                showToast("每日推荐失败：${e.message}")
            }
            accountLoading = false
        }
    }
    LaunchedEffect(profile?.userId) { if (profile != null) refreshAccount() }

    fun doSearch(kw: String) {
        if (kw.isBlank()) return
        query = kw
        tab = Tab.SEARCH
        collection = null
        searching = true
        searchResults.clear()
        scope.launch {
            Api.searchAll(kw.trim()) { src, result ->
                scope.launch(Dispatchers.Main) { searchResults[src] = result }
            }
            searching = false
        }
    }

    fun playFromList(list: List<Track>, track: Track) {
        if (!track.playable) { showToast(track.reason.ifEmpty { "不可播" }); return }
        val playable = list.filter { it.playable }
        val idx = playable.indexOfFirst { it.key == track.key }
        if (idx < 0) return
        PlayerController.playQueue(playable, idx)
    }

    fun playAllShuffled(list: List<Track>) {
        val playable = list.filter { it.playable }
        if (playable.isEmpty()) { showToast("没有可播的歌曲"); return }
        PlayerController.setMode(PlayMode.SHUFFLE)
        PlayerController.playQueue(playable.shuffled(), 0)
        showToast("随机播放 ${playable.size} 首")
    }

    fun openPlaylistDetail(p: PlaylistInfo) {
        openPlaylist = p
        showChristmasList = false
        collection = null
        tab = Tab.PLAYLISTS
        playlistLoading = true
        playlistTracks = emptyList()
        scope.launch {
            try {
                playlistTracks = Api.fetchPlaylistTracks(p.id)
            } catch (e: Exception) {
                showToast("歌单加载失败：${e.message}")
            }
            playlistLoading = false
        }
    }

    fun onLike(track: Track) {
        if (track.source != Source.NETEASE) { showToast("红心只支持网易云歌曲"); return }
        if (profile == null) { showToast("先扫码登录网易云"); showLogin = true; return }
        val id = track.sid.toLongOrNull() ?: return
        val like = !likedIds.contains(id)
        scope.launch {
            try {
                Api.likeSong(track.sid, like)
                likedIds = if (like) likedIds + id else likedIds - id
                showToast(if (like) "已红心 ♥" else "已取消红心")
            } catch (e: Exception) {
                showToast(e.message ?: "红心失败")
            }
        }
    }

    // ---- 四白卡 / 查看全部 ----
    fun openDailyCollection() {
        if (profile == null) {
            collection = CollectionState(
                "每日推荐", "每天更新 · 网易云为你挑的",
                needLogin = true, emptyText = "扫码登录网易云后，这里是你的每日推荐。",
            )
            return
        }
        collection = CollectionState(
            "每日推荐", "每天更新 · 今天为你推荐",
            tracks = daily, loading = accountLoading && daily.isEmpty(),
            emptyText = "暂无推荐（可能需要刷新登录态）",
        )
        if (daily.isEmpty() && !accountLoading) refreshAccount()
    }

    fun openFm() {
        collection = CollectionState("私人 FM", "为你随机电台 · 点开就播", loading = true)
        scope.launch {
            var tracks = try { Api.fetchPersonalFm() } catch (e: Exception) { emptyList() }
            if (tracks.none { it.playable }) {
                tracks = daily.filter { it.playable }.shuffled()
                if (tracks.isNotEmpty()) showToast("私人 FM 暂不可用，已随机播放每日推荐")
            }
            collection = CollectionState(
                "私人 FM", "为你随机电台 · 点开就播",
                tracks = tracks,
                emptyText = "FM 暂时没拿到歌，登录或稍后再试",
                needLogin = profile == null && tracks.isEmpty(),
            )
            tracks.firstOrNull { it.playable }?.let { playFromList(tracks, it) }
        }
    }

    fun openHeart() {
        val p = profile
        val liked = playlists.firstOrNull { it.isLiked }
        if (p == null || liked == null) {
            collection = CollectionState(
                "心动模式", "从你红心的歌出发",
                needLogin = p == null,
                emptyText = if (p == null) "扫码登录后，从你喜欢的音乐生成心动队列。"
                else "还没同步到「我喜欢的音乐」，稍等歌单同步完成再试。",
            )
            return
        }
        collection = CollectionState("心动模式", "从你红心的歌出发", loading = true)
        scope.launch {
            val seed = playback.current?.takeIf { it.source == Source.NETEASE }?.sid
                ?: daily.firstOrNull()?.sid
                ?: likedIds.firstOrNull()?.toString()
            var tracks: List<Track> = emptyList()
            var fallbackNote: String? = null
            if (seed != null) {
                tracks = try {
                    Api.fetchIntelligence(seed, liked.id)
                } catch (e: Exception) {
                    fallbackNote = "心动接口暂不可用，已随机播放红心歌曲"
                    emptyList()
                }
            }
            if (tracks.none { it.playable }) {
                val likedTracks = try {
                    Api.fetchPlaylistTracks(liked.id)
                } catch (e: Exception) { emptyList() }
                tracks = likedTracks.filter { it.playable }.shuffled().take(50)
                if (tracks.isNotEmpty() && fallbackNote != null) showToast(fallbackNote)
            }
            collection = CollectionState(
                "心动模式", "从你红心的歌出发",
                tracks = tracks, emptyText = "心动队列暂时生成不了，稍后再试",
            )
            tracks.firstOrNull { it.playable }?.let { playFromList(tracks, it) }
        }
    }

    fun openRank() {
        val p = profile
        if (p == null) {
            collection = CollectionState(
                "听歌排行", "本周你听得最多的歌",
                needLogin = true, emptyText = "扫码登录后，这里是你本周的听歌排行。",
            )
            return
        }
        collection = CollectionState("听歌排行", "本周你听得最多的歌", loading = true)
        scope.launch {
            try {
                val tracks = Api.fetchPlayRecord(p.userId, weekly = true)
                collection = CollectionState(
                    "听歌排行", "本周你听得最多的歌",
                    tracks = tracks, emptyText = "本周还没有听歌记录",
                )
            } catch (e: Exception) {
                collection = CollectionState(
                    "听歌排行", "本周你听得最多的歌",
                    emptyText = "排行拉取失败：${e.message ?: "稍后再试"}",
                )
            }
        }
    }

    fun openChristmas() {
        if (christmasPlaylists.isNotEmpty()) {
            showChristmasList = true
            return
        }
        scope.launch {
            christmasPlaylists = try { Api.fetchChristmasPlaylists() } catch (e: Exception) { emptyList() }
            if (christmasPlaylists.isNotEmpty()) showChristmasList = true
            else doSearch("圣诞")
        }
    }

    BackHandler(enabled = showPlayer || collection != null || showChristmasList ||
        openPlaylist != null || tab != Tab.HOME) {
        when {
            showPlayer -> showPlayer = false
            collection != null -> collection = null
            showChristmasList -> showChristmasList = false
            openPlaylist != null -> openPlaylist = null
            else -> tab = Tab.HOME
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // 内容区（底部留悬浮条空间）
        Box(
            Modifier.fillMaxSize()
                .padding(bottom = if (playback.current != null) 182.dp else 104.dp)
        ) {
            when {
                collection != null -> CollectionScreen(
                    state = collection!!,
                    playback = playback,
                    downloads = downloads,
                    downloadProgress = downloadProgress,
                    onBack = { collection = null },
                    onLogin = { showLogin = true },
                    onPlay = { list, t -> playFromList(list, t) },
                    onShuffle = { playAllShuffled(it) },
                    onDownload = { Downloads.download(it) },
                    onAddNext = { PlayerController.addNext(it); showToast("下一首播放：${it.title}") },
                )
                showChristmasList -> ChristmasListScreen(
                    playlists = christmasPlaylists,
                    onBack = { showChristmasList = false },
                    onOpen = { openPlaylistDetail(it) },
                )
                else -> when (tab) {
                    Tab.HOME -> HomeScreen(
                        profile = profile,
                        daily = daily,
                        accountLoading = accountLoading,
                        playback = playback,
                        downloads = downloads,
                        downloadProgress = downloadProgress,
                        onMenu = { showMenu = true },
                        onMore = { showMore = true },
                        onAvatar = { tab = Tab.SETTINGS },
                        onSearch = { doSearch(it) },
                        onChristmas = { openChristmas() },
                        onDailyCard = { openDailyCollection() },
                        onFm = { openFm() },
                        onHeart = { openHeart() },
                        onRank = { openRank() },
                        onViewAll = { openDailyCollection() },
                        onLogin = { showLogin = true },
                        onOpenPlayer = { playerLyrics = false; showPlayer = true },
                        onPlay = { list, t -> playFromList(list, t) },
                        onDownload = { Downloads.download(it) },
                        onAddNext = { PlayerController.addNext(it); showToast("下一首播放：${it.title}") },
                    )
                    Tab.SEARCH -> SearchScreen(
                        profile = profile,
                        query = query,
                        onQueryChange = { query = it },
                        searching = searching,
                        results = searchResults,
                        filter = sourceFilter,
                        onFilter = { sourceFilter = it },
                        onSearch = { doSearch(query) },
                        onHot = { doSearch(it) },
                        onAvatar = { tab = Tab.SETTINGS },
                        playback = playback,
                        downloads = downloads,
                        downloadProgress = downloadProgress,
                        onPlay = { list, t -> playFromList(list, t) },
                        onDownload = { Downloads.download(it) },
                        onAddNext = { PlayerController.addNext(it); showToast("下一首播放：${it.title}") },
                    )
                    Tab.PLAYLISTS -> PlaylistsScreen(
                        profile = profile,
                        playlists = playlists,
                        accountLoading = accountLoading,
                        openPlaylist = openPlaylist,
                        tracks = playlistTracks,
                        tracksLoading = playlistLoading,
                        playback = playback,
                        downloads = downloads,
                        downloadProgress = downloadProgress,
                        onLogin = { showLogin = true },
                        onAvatar = { tab = Tab.SETTINGS },
                        onOpen = { openPlaylistDetail(it) },
                        onBack = { openPlaylist = null },
                        onPlay = { list, t -> playFromList(list, t) },
                        onShuffle = { playAllShuffled(it) },
                        onDownload = { Downloads.download(it) },
                        onAddNext = { PlayerController.addNext(it); showToast("下一首播放：${it.title}") },
                    )
                    Tab.FAVORITES -> FavoritesScreen(
                        profile = profile,
                        playlists = playlists,
                        entries = downloads,
                        localTracks = localTracks,
                        playback = playback,
                        onLogin = { showLogin = true },
                        onAvatar = { tab = Tab.SETTINGS },
                        onOpenLiked = {
                            playlists.firstOrNull { it.isLiked }
                                ?.let { openPlaylistDetail(it) }
                                ?: showToast("还没同步到「我喜欢的音乐」")
                        },
                        onDaily = { openDailyCollection() },
                        onPlay = { list, t -> playFromList(list, t) },
                        onDelete = { Downloads.delete(it) },
                        onLocalTracks = { localTracks = it },
                        onToast = { showToast(it) },
                    )
                    Tab.SETTINGS -> SettingsScreen(
                        profile = profile,
                        darkTheme = darkTheme,
                        snow = snow,
                        downloadCount = downloads.size,
                        downloadSize = Downloads.totalSize(),
                        onThemeChange = onThemeChange,
                        onSnowChange = { snow = it; Store.snowEnabled = it },
                        onLogin = { showLogin = true },
                        onLogout = {
                            Store.logout()
                            profile = null; playlists = emptyList(); daily = emptyList(); likedIds = emptySet()
                            showToast("已退出登录")
                        },
                        onOpenDownloads = { tab = Tab.FAVORITES },
                    )
                }
            }
        }

        SnowOverlay(snow, Modifier.fillMaxSize())

        // 底部悬浮：迷你播放条 + Tab 白胶囊
        Column(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 12.dp),
        ) {
            playback.current?.let {
                MiniPlayer(
                    state = playback,
                    onOpen = { playerLyrics = false; showPlayer = true },
                    onLyrics = { playerLyrics = true; showPlayer = true },
                    onQueue = { showQueue = true },
                    onToggle = { PlayerController.toggle() },
                    onNext = { PlayerController.next() },
                )
                Spacer(Modifier.height(10.dp))
            }
            TabCapsule(tab = tab, onSelect = { t ->
                tab = t
                collection = null
                showChristmasList = false
                if (t != Tab.PLAYLISTS) openPlaylist = null
            })
        }

        // Toast
        toast?.let { msg ->
            Box(
                Modifier.fillMaxSize()
                    .padding(bottom = if (playback.current != null) 196.dp else 118.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Text(
                    msg,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }

        if (showPlayer && playback.current != null) {
            PlayerScreen(
                state = playback,
                likedIds = likedIds,
                initialLyrics = playerLyrics,
                onClose = { showPlayer = false },
                onLike = { onLike(it) },
                onToast = { showToast(it) },
            )
            SnowOverlay(snow, Modifier.fillMaxSize())
        }

        if (showQueue) {
            QueueSheet(state = playback, onDismiss = { showQueue = false })
        }

        if (showMenu) {
            ModalBottomSheet(onDismissRequest = { showMenu = false }) {
                MenuSheetContent(
                    profile = profile,
                    onGo = { t ->
                        showMenu = false
                        tab = t
                        collection = null; showChristmasList = false
                        if (t != Tab.PLAYLISTS) openPlaylist = null
                    },
                    onLogin = { showMenu = false; showLogin = true },
                )
            }
        }
        if (showMore) {
            ModalBottomSheet(onDismissRequest = { showMore = false }) {
                MoreSheetContent(
                    darkTheme = darkTheme,
                    snow = snow,
                    queueSize = playback.queue.size,
                    onThemeChange = onThemeChange,
                    onSnowChange = { snow = it; Store.snowEnabled = it },
                    onQueue = { showMore = false; showQueue = true },
                )
            }
        }

        if (showLogin) {
            LoginDialog(
                onDismiss = { showLogin = false },
                onSuccess = { p ->
                    profile = p
                    showLogin = false
                    showToast("登录成功")
                },
            )
        }
    }
}

// ---------------- 底部悬浮条 ----------------

@Composable
private fun MiniPlayer(
    state: PlaybackUiState,
    onOpen: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    val track = state.current ?: return
    val dark = MaterialTheme.colorScheme.background == InkBg
    val fraction = if (state.durationMs > 0)
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    Box(
        Modifier.fillMaxWidth()
            .shadow(if (dark) 0.dp else 10.dp, RoundedCornerShape(28.dp), clip = false)
            .then(frostedGlassModifier(RoundedCornerShape(28.dp)))
            .clickable { onOpen() }
    ) {
        // 毛玻璃色晕：模糊封面铺底（API 31+ RenderEffect 真模糊，低版本
        // blur 自动无操作、靠上方半透明渐变兜底，不崩不黑）
        if (track.cover.isNotEmpty()) {
            AsyncImage(
                model = if (track.cover.startsWith("/")) File(track.cover) else track.cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(28.dp),
                alpha = if (dark) 0.30f else 0.22f,
            )
            Box(
                Modifier.matchParentSize().background(
                    MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.55f else 0.62f)
                )
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 11.dp, end = 10.dp, top = 11.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(track.cover, Modifier.size(54.dp), cornerDp = 15)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    track.artist.ifEmpty { track.album },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            // 玫红大圆播放键
            Box(
                Modifier.size(52.dp)
                    .shadow(8.dp, CircleShape, clip = false)
                    .clip(CircleShape).background(Rose)
                    .clickable { onToggle() },
                contentAlignment = Alignment.Center,
            ) {
                if (state.loading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Filled.SkipNext, contentDescription = "下一首",
                    modifier = Modifier.size(28.dp),
                )
            }
            // 「词」按钮
            Column(
                Modifier.size(width = 32.dp, height = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onLyrics() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Outlined.Lyrics, contentDescription = "歌词",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(21.dp),
                )
                Text("词", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            // 队列 + 角标
            Box(
                Modifier.size(width = 38.dp, height = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onQueue() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.QueueMusic, contentDescription = "播放队列",
                    modifier = Modifier.size(25.dp),
                )
                if (state.queue.isNotEmpty()) {
                    Box(
                        Modifier.align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .clip(RoundedCornerShape(50))
                            .background(Rose)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            "${state.queue.size}",
                            color = Color.White, fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        // 底部进度线
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Box(
            Modifier.align(Alignment.BottomStart)
                .fillMaxWidth(fraction.coerceAtLeast(0.001f)).height(3.dp)
                .background(Rose)
        )
    }
}

@Composable
private fun TabCapsule(tab: Tab, onSelect: (Tab) -> Unit) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    val icons: Map<Tab, Pair<ImageVector, ImageVector>> = mapOf(
        Tab.HOME to (Icons.Outlined.Home to Icons.Filled.Home),
        Tab.SEARCH to (Icons.Outlined.Search to Icons.Filled.Search),
        Tab.PLAYLISTS to (Icons.Outlined.Album to Icons.Outlined.Album),
        Tab.FAVORITES to (Icons.Outlined.FavoriteBorder to Icons.Filled.Favorite),
        Tab.SETTINGS to (Icons.Outlined.WbSunny to Icons.Outlined.WbSunny),
    )
    Row(
        Modifier.fillMaxWidth().height(72.dp)
            .shadow(if (dark) 0.dp else 10.dp, RoundedCornerShape(32.dp), clip = false)
            .then(frostedGlassModifier(RoundedCornerShape(32.dp)))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val selected = tab == t
            val tint = if (selected) Rose else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).height(60.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onSelect(t) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    if (selected) icons[t]!!.second else icons[t]!!.first,
                    contentDescription = t.label,
                    tint = tint,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    t.label, fontSize = 12.sp, color = tint,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier.size(5.dp).clip(CircleShape)
                        .background(if (selected) Rose else Color.Transparent)
                )
            }
        }
    }
}

// ---------------- 菜单 / 更多 ----------------

@Composable
private fun SheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape)
                .background(
                    if (MaterialTheme.colorScheme.background == InkBg)
                        Rose.copy(alpha = 0.18f) else PinkSoft
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Rose, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle, fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun MenuSheetContent(
    profile: Profile?,
    onGo: (Tab) -> Unit,
    onLogin: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 30.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarCircle(profile?.avatar ?: "", sizeDp = 46)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    profile?.nickname ?: "听雪",
                    fontSize = 17.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    if (profile != null) "雪落的时候，歌声最清楚" else "扫码登录，同步你的歌单与红心",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        SheetRow(Icons.Outlined.Album, "我的歌单", "网易云同步的歌单") { onGo(Tab.PLAYLISTS) }
        SheetRow(Icons.Outlined.FavoriteBorder, "收藏", "喜欢的音乐 · 离线下载 · 本地音乐") { onGo(Tab.FAVORITES) }
        SheetRow(Icons.Outlined.Search, "多源搜索", "网易云 / 酷狗 / 酷我 / B站 / QQ") { onGo(Tab.SEARCH) }
        SheetRow(Icons.Outlined.WbSunny, "设置", "外观 · 飘雪 · 登录") { onGo(Tab.SETTINGS) }
        if (profile == null) {
            SheetRow(Icons.Filled.QrCode2, "网易云扫码登录", "二维码本地生成，登录态只存本机") { onLogin() }
        }
    }
}

@Composable
private fun MoreSheetContent(
    darkTheme: Boolean?,
    snow: Boolean,
    queueSize: Int,
    onThemeChange: (Boolean?) -> Unit,
    onSnowChange: (Boolean) -> Unit,
    onQueue: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 30.dp)) {
        Text(
            "外观与播放",
            fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
        SheetRow(
            Icons.Filled.LightMode, "浅色",
            trailing = { if (darkTheme == false) Icon(Icons.Filled.Check, null, tint = Rose) },
        ) { onThemeChange(false) }
        SheetRow(
            Icons.Filled.DarkMode, "深色",
            trailing = { if (darkTheme == true) Icon(Icons.Filled.Check, null, tint = Rose) },
        ) { onThemeChange(true) }
        SheetRow(
            Icons.Outlined.WbSunny, "跟随系统",
            trailing = { if (darkTheme == null) Icon(Icons.Filled.Check, null, tint = Rose) },
        ) { onThemeChange(null) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .background(
                        if (MaterialTheme.colorScheme.background == InkBg)
                            Rose.copy(alpha = 0.18f) else PinkSoft
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.AcUnit, contentDescription = null, tint = Rose, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("细雪暖光", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "全屏细雪与暖光点缀",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = snow, onCheckedChange = onSnowChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Rose),
            )
        }
        SheetRow(
            Icons.Filled.QueueMusic, "播放队列",
            if (queueSize > 0) "当前 $queueSize 首" else "队列是空的",
        ) { onQueue() }
    }
}

// ---------------- 首页（空间版 1:1） ----------------

@Composable
private fun HomeScreen(
    profile: Profile?,
    daily: List<Track>,
    accountLoading: Boolean,
    playback: PlaybackUiState,
    downloads: List<Downloads.Entry>,
    downloadProgress: Map<String, Float>,
    onMenu: () -> Unit,
    onMore: () -> Unit,
    onAvatar: () -> Unit,
    onSearch: (String) -> Unit,
    onChristmas: () -> Unit,
    onDailyCard: () -> Unit,
    onFm: () -> Unit,
    onHeart: () -> Unit,
    onRank: () -> Unit,
    onViewAll: () -> Unit,
    onLogin: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onDownload: (Track) -> Unit,
    onAddNext: (Track) -> Unit,
) {
    var homeQuery by remember { mutableStateOf("") }
    // 节日倒计时每分钟复核，跨午夜（如 12/21 深夜挂到冬至当天）自动更新文案
    var fest by remember { mutableStateOf(festivalCards()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            val fresh = festivalCards()
            if (fresh != fest) fest = fresh
        }
    }
    val current = playback.current
    val dark = MaterialTheme.colorScheme.background == InkBg
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                // 顶部：左汉堡圆钮 · 中间小头像（听雪雪花标）· 右「…」圆钮
                Box(Modifier.fillMaxWidth().height(52.dp)) {
                    CircleButton(onClick = onMenu, modifier = Modifier.align(Alignment.CenterStart)) {
                        HamburgerIcon()
                    }
                    SnowMark(
                        sizeDp = 48,
                        modifier = Modifier.align(Alignment.Center),
                        onClick = onAvatar,
                    )
                    CircleButton(onClick = onMore, modifier = Modifier.align(Alignment.CenterEnd)) {
                        DotsIcon()
                    }
                }
                Spacer(Modifier.height(26.dp))

                // 问候大标题 + 右侧用户头像
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.AcUnit, contentDescription = null,
                                tint = if (dark) Color(0xFFBFD9EA) else Color(0xFF5B7A94),
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Hi，${greetingWord()}",
                                fontSize = 34.sp, fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            dateLine(profile?.nickname),
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(7.dp))
                        // 双节倒计时（橙色，动态天数）
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(8.dp).clip(CircleShape)
                                    .background(WarmOrange)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                countdownLine(fest),
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                color = WarmOrange,
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        // 葡萄成熟时副文案
                        Text(
                            grapeLine(fest),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        // 正在播放 / 已暂停行，歌名玫红
                        Text(
                            nowPlayingLine(playback, MaterialTheme.colorScheme.onSurfaceVariant),
                            fontSize = 15.5.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (current != null)
                                        Modifier.clickable { onOpenPlayer() } else Modifier
                                ),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    AvatarCircle(profile?.avatar ?: "", sizeDp = 56, onClick = onAvatar)
                }
                Spacer(Modifier.height(22.dp))

                // 大圆角搜索框
                SearchPill(
                    value = homeQuery,
                    onValueChange = { homeQuery = it },
                    placeholder = "搜歌曲、歌单、歌手、专辑…",
                    onSearch = { onSearch(homeQuery) },
                )
                Spacer(Modifier.height(22.dp))

                // 圣诞歌单深绿大卡
                ChristmasCard(fest = fest, onClick = onChristmas)
                Spacer(Modifier.height(18.dp))

                // 四白卡
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuickCard(Icons.Outlined.CalendarMonth, "每日推荐", Modifier.weight(1f), onDailyCard)
                    QuickCard(Icons.Outlined.Radio, "私人 FM", Modifier.weight(1f), onFm)
                    QuickCard(Icons.Outlined.FavoriteBorder, "心动模式", Modifier.weight(1f), onHeart)
                    QuickCard(Icons.Outlined.BarChart, "听歌排行", Modifier.weight(1f), onRank)
                }
                Spacer(Modifier.height(28.dp))

                // 今日推荐标题行
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("今日推荐", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "每天更新", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "查看全部 ›",
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Rose,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onViewAll() }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                when {
                    profile == null -> WhiteCard {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                "扫码登录网易云后，这里是你的每日推荐、歌单和红心。",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 22.sp,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onLogin,
                                colors = ButtonDefaults.buttonColors(containerColor = Rose),
                                shape = RoundedCornerShape(28.dp),
                            ) {
                                Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("网易云扫码登录")
                            }
                        }
                    }
                    accountLoading && daily.isEmpty() -> Row(
                        Modifier.padding(vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(color = Rose, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "正在同步 ${profile.nickname} 的推荐…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    daily.isEmpty() -> Text(
                        "暂无推荐（可能需要刷新登录态）",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                }
            }
        }
        items(daily.take(12), key = { it.key }) { track ->
            TrackRow(
                track = track,
                isCurrent = playback.current?.key == track.key,
                downloadProgress = downloadProgress[track.key],
                isDownloaded = downloads.any { it.track.key == track.key },
                onPlay = { onPlay(daily, track) },
                onDownload = { onDownload(track) },
                onAddNext = { onAddNext(track) },
            )
        }
    }
}

/** 双节倒计时一行：冬至 2026-12-22、圣诞 12-25，动态算（12/20 = 2 天 / 5 天）。 */
private fun countdownLine(fest: FestivalCards): String {
    val winter = when {
        fest.winterDiff > 0 -> "距冬至还有 ${fest.winterDiff} 天"
        fest.winterDiff == 0 -> "今天冬至"
        else -> "冬至已过"
    }
    val christmas = when {
        fest.christmasDiff > 1 -> "距圣诞还有 ${fest.christmasDiff} 天"
        fest.christmasDiff == 1 -> "今晚平安夜"
        fest.christmasDiff == 0 -> "圣诞快乐"
        else -> "圣诞已过"
    }
    return "$winter · $christmas"
}

/** 葡萄成熟时副文案（保留，但只作副文案，不再占首页大标题）。 */
private fun grapeLine(fest: FestivalCards): String = when {
    fest.winterDiff > 0 -> "葡萄成熟时还有 ${fest.winterDiff} 天 · 冬至大如年，听首暖的"
    fest.winterDiff == 0 -> "今天冬至，葡萄成熟时 · 记得吃点暖的"
    else -> "葡萄已经成熟啦 · 雪落有声，歌声最清楚"
}

private fun nowPlayingLine(playback: PlaybackUiState, muted: Color): androidx.compose.ui.text.AnnotatedString {
    val current = playback.current
    return buildAnnotatedString {
        if (current == null) {
            withStyle(SpanStyle(color = muted)) {
                append("还没开始播放 · 搜一首想听的吧")
            }
        } else {
            append(if (playback.isPlaying) "正在播放 · " else "已暂停 · ")
            withStyle(SpanStyle(color = Rose, fontWeight = FontWeight.Bold)) {
                append(current.title)
            }
            if (current.artist.isNotEmpty()) append(" — ${current.artist}")
        }
    }
}

@Composable
private fun ChristmasCard(fest: FestivalCards, onClick: () -> Unit) {
    val title = when {
        fest.christmasDiff > 1 -> "圣诞歌单 · 还有 ${fest.christmasDiff} 天"
        fest.christmasDiff == 1 -> "圣诞歌单 · 今晚平安夜"
        fest.christmasDiff == 0 -> "圣诞歌单 · 圣诞快乐"
        else -> "圣诞歌单 · 余温还在"
    }
    Box(
        Modifier.fillMaxWidth().height(118.dp)
            .shadow(8.dp, RoundedCornerShape(28.dp), clip = false)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF073B2A), Color(0xFF0E4D33), Color(0xFF3A2E1F))
                )
            )
            .clickable { onClick() }
    ) {
        // 暖光小点（圣诞灯串感）
        Canvas(Modifier.fillMaxSize()) {
            val dots = listOf(
                Triple(0.08f, 0.22f, WarmGold), Triple(0.22f, 0.78f, Color(0xFFFF9E4D)),
                Triple(0.42f, 0.18f, Color(0xFFE85D5D)), Triple(0.55f, 0.82f, WarmGold),
                Triple(0.70f, 0.25f, Color(0xFFFF9E4D)), Triple(0.84f, 0.72f, Color(0xFFE85D5D)),
                Triple(0.94f, 0.30f, WarmGold), Triple(0.33f, 0.55f, WarmGold),
            )
            dots.forEach { (x, y, c) ->
                drawCircle(c.copy(alpha = 0.35f), radius = 9f, center = Offset(size.width * x, size.height * y))
                drawCircle(c.copy(alpha = 0.95f), radius = 3.4f, center = Offset(size.width * x, size.height * y))
            }
        }
        Row(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Park, contentDescription = "圣诞树",
                    tint = WarmGold, modifier = Modifier.size(31.dp),
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title, color = Color.White,
                    fontSize = 19.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "汤圆 · 苹果 · 圣诞的歌",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp,
                )
            }
            Row(
                Modifier.clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.20f))
                    .padding(horizontal = 15.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.PlayArrow, contentDescription = null,
                    tint = Color.White, modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("去听", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun QuickCard(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Column(
        modifier.height(112.dp)
            .shadow(if (dark) 0.dp else 5.dp, RoundedCornerShape(22.dp), clip = false)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(54.dp).clip(CircleShape)
                .background(if (dark) Rose.copy(alpha = 0.18f) else PinkSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = Rose, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WhiteCard(content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Box(
        Modifier.fillMaxWidth()
            .shadow(if (dark) 0.dp else 5.dp, RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
    ) { content() }
}

// ---------------- 集合页 / 圣诞歌单列表 ----------------

@Composable
private fun CollectionScreen(
    state: CollectionState,
    playback: PlaybackUiState,
    downloads: List<Downloads.Entry>,
    downloadProgress: Map<String, Float>,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onDownload: (Track) -> Unit,
    onAddNext: (Track) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回", modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(state.title, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            state.subtitle, fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (state.tracks.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                state.tracks.firstOrNull { it.playable }
                                    ?.let { onPlay(state.tracks, it) }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Rose),
                            shape = RoundedCornerShape(28.dp),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("播放全部")
                        }
                        OutlinedButton(
                            onClick = { onShuffle(state.tracks) },
                            shape = RoundedCornerShape(28.dp),
                        ) { Text("随机播放") }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                when {
                    state.loading -> Row(
                        Modifier.padding(vertical = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(color = Rose, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在为你挑歌…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    state.tracks.isEmpty() -> WhiteCard {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                state.emptyText.ifEmpty { "这里暂时是空的" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 22.sp,
                            )
                            if (state.needLogin) {
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = onLogin,
                                    colors = ButtonDefaults.buttonColors(containerColor = Rose),
                                    shape = RoundedCornerShape(28.dp),
                                ) {
                                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("网易云扫码登录")
                                }
                            }
                        }
                    }
                }
            }
        }
        items(state.tracks, key = { it.key }) { track ->
            TrackRow(
                track = track,
                isCurrent = playback.current?.key == track.key,
                downloadProgress = downloadProgress[track.key],
                isDownloaded = downloads.any { it.track.key == track.key },
                onPlay = { onPlay(state.tracks, track) },
                onDownload = { onDownload(track) },
                onAddNext = { onAddNext(track) },
            )
        }
    }
}

@Composable
private fun ChristmasListScreen(
    playlists: List<PlaylistInfo>,
    onBack: () -> Unit,
    onOpen: (PlaylistInfo) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回", modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("圣诞歌单", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "汤圆 · 苹果 · 圣诞的歌，点开就能播公开曲目",
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        PlaylistGrid(playlists = playlists, onOpen = onOpen)
    }
}

@Composable
private fun PlaylistGrid(playlists: List<PlaylistInfo>, onOpen: (PlaylistInfo) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(playlists, key = { it.id }) { p ->
            Column(
                Modifier.clip(RoundedCornerShape(18.dp)).clickable { onOpen(p) }
            ) {
                CoverImage(
                    p.cover,
                    Modifier.fillMaxWidth().aspectRatio(1f),
                    cornerDp = 18,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    (if (p.isLiked) "♥ " else "") + p.name,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp, lineHeight = 17.sp,
                    color = if (p.isLiked) Rose else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${p.trackCount} 首",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------- 搜索 ----------------

@Composable
private fun ChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Box(
        Modifier
            .shadow(if (dark || selected) 0.dp else 3.dp, RoundedCornerShape(50), clip = false)
            .clip(RoundedCornerShape(50))
            .background(if (selected) Rose else MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (selected) Rose else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                RoundedCornerShape(50),
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            label, fontSize = 13.5.sp,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun SearchScreen(
    profile: Profile?,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    results: Map<Source, Api.SourceResult>,
    filter: Source?,
    onFilter: (Source?) -> Unit,
    onSearch: () -> Unit,
    onHot: (String) -> Unit,
    onAvatar: () -> Unit,
    playback: PlaybackUiState,
    downloads: List<Downloads.Entry>,
    downloadProgress: Map<String, Float>,
    onPlay: (List<Track>, Track) -> Unit,
    onDownload: (Track) -> Unit,
    onAddNext: (Track) -> Unit,
) {
    val sources = listOf(Source.NETEASE, Source.KUGOU, Source.KUWO, Source.BILIBILI, Source.QQ)
    val merged = sources
        .filter { filter == null || filter == it }
        .flatMap { results[it]?.tracks ?: emptyList() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Spacer(Modifier.height(14.dp))
            PageHeader("搜索", "五源一起搜，只播公开可播", profile?.avatar ?: "", onAvatar)
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                SearchPill(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = "搜歌曲、歌单、歌手、专辑…",
                    onSearch = onSearch,
                    trailing = {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Rose)
                                .clickable { onSearch() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Search, contentDescription = "搜索",
                                tint = Color.White, modifier = Modifier.size(21.dp),
                            )
                        }
                    },
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    sources.joinToString(" · ") { src ->
                        val r = results[src]
                        when {
                            r == null -> if (searching) "${src.label}…" else src.label
                            r.ok -> "${src.label} ${r.tracks.size} 首"
                            else -> "${src.label} 不可用（${r.error}）"
                        }
                    },
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                item { ChipPill("全部", filter == null) { onFilter(null) } }
                items(sources) { src ->
                    ChipPill(src.label, filter == src) { onFilter(src) }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (searching) {
                    Row(
                        Modifier.padding(vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(color = Rose, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("五源并行搜索中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (results.isEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    Text("大家都在搜", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        listOf("Nightwish", "周杰伦", "林俊杰", "陈奕迅").forEach { kw ->
                            ChipPill(kw, false) { onHot(kw) }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "网易云 / 酷狗 / 酷我 / B站 / QQ 五源并行搜索。\n只播公开可播，VIP 歌曲会如实标注。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp,
                    )
                } else if (merged.isEmpty()) {
                    Text(
                        "没有结果，换个关键词试试",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        items(merged, key = { it.key }) { track ->
            TrackRow(
                track = track,
                isCurrent = playback.current?.key == track.key,
                downloadProgress = downloadProgress[track.key],
                isDownloaded = downloads.any { it.track.key == track.key },
                onPlay = { onPlay(merged, track) },
                onDownload = { onDownload(track) },
                onAddNext = { onAddNext(track) },
            )
        }
    }
}

// ---------------- 歌单 ----------------

@Composable
private fun PlaylistsScreen(
    profile: Profile?,
    playlists: List<PlaylistInfo>,
    accountLoading: Boolean,
    openPlaylist: PlaylistInfo?,
    tracks: List<Track>,
    tracksLoading: Boolean,
    playback: PlaybackUiState,
    downloads: List<Downloads.Entry>,
    downloadProgress: Map<String, Float>,
    onLogin: () -> Unit,
    onAvatar: () -> Unit,
    onOpen: (PlaylistInfo) -> Unit,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onDownload: (Track) -> Unit,
    onAddNext: (Track) -> Unit,
) {
    if (openPlaylist != null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(14.dp))
                    CircleButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回歌单", modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CoverImage(openPlaylist.cover, Modifier.size(92.dp), cornerDp = 22)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                (if (openPlaylist.isLiked) "♥ " else "") + openPlaylist.name,
                                fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = if (openPlaylist.isLiked) Rose
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "${openPlaylist.trackCount} 首",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    if (tracks.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { tracks.firstOrNull { it.playable }?.let { onPlay(tracks, it) } },
                                colors = ButtonDefaults.buttonColors(containerColor = Rose),
                                shape = RoundedCornerShape(28.dp),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("播放全部")
                            }
                            OutlinedButton(
                                onClick = { onShuffle(tracks) },
                                shape = RoundedCornerShape(28.dp),
                            ) { Text("随机播放") }
                        }
                    }
                    if (tracksLoading) {
                        Row(
                            Modifier.padding(vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(color = Rose, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("加载歌单…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
            items(tracks, key = { it.key }) { track ->
                TrackRow(
                    track = track,
                    isCurrent = playback.current?.key == track.key,
                    downloadProgress = downloadProgress[track.key],
                    isDownloaded = downloads.any { it.track.key == track.key },
                    onPlay = { onPlay(tracks, track) },
                    onDownload = { onDownload(track) },
                    onAddNext = { onAddNext(track) },
                )
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(14.dp))
        PageHeader(
            "歌单",
            if (profile != null) "${profile.nickname} · ${playlists.size} 个歌单"
            else "登录后同步你的歌单",
            profile?.avatar ?: "", onAvatar,
        )
        Spacer(Modifier.height(18.dp))
        when {
            profile == null -> Column(Modifier.padding(horizontal = 20.dp)) {
                WhiteCard {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "扫码登录网易云，同步你的歌单、喜欢的音乐和每日推荐。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 22.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onLogin,
                            colors = ButtonDefaults.buttonColors(containerColor = Rose),
                            shape = RoundedCornerShape(28.dp),
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("网易云扫码登录")
                        }
                    }
                }
            }
            accountLoading && playlists.isEmpty() -> Row(
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(color = Rose, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("正在同步歌单…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            playlists.isEmpty() -> Text(
                "暂无歌单",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            else -> PlaylistGrid(playlists = playlists, onOpen = onOpen)
        }
    }
}

// ---------------- 收藏（喜欢的音乐 + 离线下载 + 本地音乐） ----------------

@Composable
private fun FavoritesScreen(
    profile: Profile?,
    playlists: List<PlaylistInfo>,
    entries: List<Downloads.Entry>,
    localTracks: List<Track>,
    playback: PlaybackUiState,
    onLogin: () -> Unit,
    onAvatar: () -> Unit,
    onOpenLiked: () -> Unit,
    onDaily: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onDelete: (Downloads.Entry) -> Unit,
    onLocalTracks: (List<Track>) -> Unit,
    onToast: (String) -> Unit,
) {
    val liked = playlists.firstOrNull { it.isLiked }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(14.dp))
        PageHeader("收藏", "喜欢的音乐 · 离线下载 · 本地音乐", profile?.avatar ?: "", onAvatar)
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FavoriteEntryCard(
                icon = Icons.Filled.Favorite,
                title = "我喜欢的音乐",
                subtitle = when {
                    profile == null -> "登录后同步红心"
                    liked != null -> "${liked.trackCount} 首红心"
                    else -> "同步中…"
                },
                modifier = Modifier.weight(1f),
                onClick = { if (profile == null) onLogin() else onOpenLiked() },
            )
            FavoriteEntryCard(
                icon = Icons.Outlined.CalendarMonth,
                title = "每日推荐",
                subtitle = "每天更新",
                modifier = Modifier.weight(1f),
                onClick = onDaily,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f)) {
            DownloadsScreen(
                entries = entries,
                localTracks = localTracks,
                playback = playback,
                onPlay = onPlay,
                onDelete = onDelete,
                onLocalTracks = onLocalTracks,
                onToast = onToast,
            )
        }
    }
}

@Composable
private fun FavoriteEntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Row(
        modifier.height(84.dp)
            .shadow(if (dark) 0.dp else 5.dp, RoundedCornerShape(22.dp), clip = false)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .background(if (dark) Rose.copy(alpha = 0.18f) else PinkSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = title, tint = Rose, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                title, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle, fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------- 下载 / 本地（并入收藏页） ----------------

@Composable
private fun DownloadsScreen(
    entries: List<Downloads.Entry>,
    localTracks: List<Track>,
    playback: PlaybackUiState,
    onPlay: (List<Track>, Track) -> Unit,
    onDelete: (Downloads.Entry) -> Unit,
    onLocalTracks: (List<Track>) -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val tracks = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    } catch (e: Exception) { /* 部分来源不支持持久授权 */ }
                    localTrackFromUri(context, uri)
                }
            }
            onLocalTracks(localTracks + tracks)
            onToast("已添加 ${tracks.size} 首本地歌曲")
        }
    }
    val audioPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                val tracks = withContext(Dispatchers.IO) { scanMediaStore(context) }
                onLocalTracks(tracks)
                onToast("扫描到 ${tracks.size} 首本地歌曲")
            }
        } else {
            onToast("未授权，可用「导入文件」手动选歌")
        }
    }

    val downloadedTracks = entries.map { e ->
        e.track.copy(cover = e.coverFile.ifEmpty { e.track.cover })
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("离线下载", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (entries.isEmpty()) "没网也能听"
                        else "${entries.size} 首 · ${fmtSize(entries.sumOf { it.sizeBytes })}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (entries.isNotEmpty()) {
                    Button(
                        onClick = { downloadedTracks.firstOrNull()?.let { onPlay(downloadedTracks, it) } },
                        colors = ButtonDefaults.buttonColors(containerColor = Rose),
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("播放全部下载")
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (entries.isEmpty()) {
                    Text(
                        "还没有下载。在搜索/歌单里点歌曲右侧的下载图标即可，歌词也会一起存下来。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
        }
        items(entries, key = { it.track.key }) { entry ->
            val track = entry.track.copy(cover = entry.coverFile.ifEmpty { entry.track.cover })
            Box {
                TrackRow(
                    track = track,
                    isCurrent = playback.current?.key == track.key,
                    hideMeta = true,
                    onPlay = { onPlay(downloadedTracks, track) },
                )
                Row(
                    Modifier.align(Alignment.CenterEnd).padding(end = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        fmtSize(entry.sizeBytes), fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(onClick = { onDelete(entry) }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Filled.Delete, contentDescription = "删除下载",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(26.dp))
                Text("本地音乐", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("audio/*")) },
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("导入文件")
                    }
                    OutlinedButton(
                        onClick = {
                            val perm = if (Build.VERSION.SDK_INT >= 33)
                                Manifest.permission.READ_MEDIA_AUDIO
                            else Manifest.permission.READ_EXTERNAL_STORAGE
                            if (ContextCompat.checkSelfPermission(context, perm)
                                == PackageManager.PERMISSION_GRANTED
                            ) {
                                scope.launch {
                                    val tracks = withContext(Dispatchers.IO) { scanMediaStore(context) }
                                    onLocalTracks(tracks)
                                    onToast("扫描到 ${tracks.size} 首本地歌曲")
                                }
                            } else {
                                audioPermission.launch(perm)
                            }
                        },
                        shape = RoundedCornerShape(28.dp),
                    ) { Text("扫描手机音乐") }
                }
                if (localTracks.isEmpty()) {
                    Text(
                        "导入手机里的音频文件，或扫描媒体库后在这里播放。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        items(localTracks, key = { it.key }) { track ->
            TrackRow(
                track = track,
                isCurrent = playback.current?.key == track.key,
                onPlay = { onPlay(localTracks, track) },
            )
        }
    }
}

private fun localTrackFromUri(context: android.content.Context, uri: Uri): Track {
    var title = ""
    var artist = ""
    var durationSec = 0
    try {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: ""
        artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: ""
        durationSec = ((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L) / 1000).toInt()
        retriever.release()
    } catch (e: Exception) { /* 元数据读不到用文件名 */ }
    if (title.isEmpty()) {
        title = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                ?.substringBeforeLast('.') ?: "本地歌曲"
        } catch (e: Exception) {
            "本地歌曲"
        }
    }
    return Track(
        source = Source.LOCAL,
        sid = uri.toString(),
        title = title,
        artist = artist.ifEmpty { "本地文件" },
        album = "本地音乐",
        durationSec = durationSec,
    )
}

private fun scanMediaStore(context: android.content.Context): List<Track> {
    val tracks = mutableListOf<Track>()
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.DURATION,
    )
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        "${MediaStore.Audio.Media.IS_MUSIC} != 0",
        null,
        "${MediaStore.Audio.Media.TITLE} ASC",
    )?.use { c ->
        val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        while (c.moveToNext() && tracks.size < 1000) {
            val uri = Uri.withAppendedPath(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(idCol).toString(),
            )
            tracks += Track(
                source = Source.LOCAL,
                sid = uri.toString(),
                title = c.getString(titleCol) ?: "未知歌曲",
                artist = c.getString(artistCol) ?: "",
                album = c.getString(albumCol) ?: "",
                durationSec = (c.getLong(durCol) / 1000).toInt(),
            )
        }
    }
    return tracks
}

// ---------------- 设置（登录 / 外观 / 音源 / 关于） ----------------

@Composable
private fun SettingsScreen(
    profile: Profile?,
    darkTheme: Boolean?,
    snow: Boolean,
    downloadCount: Int,
    downloadSize: Long,
    onThemeChange: (Boolean?) -> Unit,
    onSnowChange: (Boolean) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        item {
            Text("设置", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "登录 · 外观 · 飘雪 · 音源",
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))

            // 账号卡
            WhiteCard {
                Row(
                    Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarCircle(profile?.avatar ?: "", sizeDp = 58)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            profile?.nickname ?: "未登录",
                            fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            if (profile != null) "网易云已登录 · 歌单/红心/每日推荐已同步"
                            else "扫码登录网易云，同步歌单与红心",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                        )
                    }
                    if (profile == null) {
                        Button(
                            onClick = onLogin,
                            colors = ButtonDefaults.buttonColors(containerColor = Rose),
                            shape = RoundedCornerShape(28.dp),
                        ) { Text("扫码登录") }
                    } else {
                        OutlinedButton(onClick = onLogout, shape = RoundedCornerShape(28.dp)) {
                            Text("退出")
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // 外观卡：浅色默认，深色可切换
            WhiteCard {
                Column(Modifier.padding(18.dp)) {
                    Text("外观", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "默认浅色（空间版同款），深色随时可切",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp),
                    ) {
                        ThemeOption("浅色", Icons.Filled.LightMode, darkTheme == false, Modifier.weight(1f)) {
                            onThemeChange(false)
                        }
                        ThemeOption("深色", Icons.Filled.DarkMode, darkTheme == true, Modifier.weight(1f)) {
                            onThemeChange(true)
                        }
                        ThemeOption("跟随系统", Icons.Outlined.WbSunny, darkTheme == null, Modifier.weight(1f)) {
                            onThemeChange(null)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape)
                                .background(
                                    if (MaterialTheme.colorScheme.background == InkBg)
                                        Rose.copy(alpha = 0.18f) else PinkSoft
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.AcUnit, contentDescription = null, tint = Rose, modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("细雪暖光", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "全屏细雪与暖光点缀，冬至圣诞更有感觉",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = snow, onCheckedChange = onSnowChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White, checkedTrackColor = Rose,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // 离线下载入口
            WhiteCard {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { onOpenDownloads() }
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape)
                            .background(
                                if (MaterialTheme.colorScheme.background == InkBg)
                                    Rose.copy(alpha = 0.18f) else PinkSoft
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = Rose, modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("离线下载", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "$downloadCount 首 · ${fmtSize(downloadSize)}（存在手机本地，没网也能听）",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))

            WhiteCard {
                Column(Modifier.padding(18.dp)) {
                    Text("音源状态", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "网易云 / 酷我 / B站：公开接口可播\n" +
                            "酷狗：搜索可用，播放接口风控中（标灰，点播如实报错）\n" +
                            "QQ：公开搜索不可用，该源暂标不可用\n" +
                            "只播公开可播内容，不解锁 VIP。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.5.sp,
                        lineHeight = 22.sp,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "听雪 1.0.6 · 原生版（Kotlin + Compose + Media3）\n" +
                    "2026 冬至 12月22日 · 平安夜 12月24日 · 圣诞 12月25日\n" +
                    "雪落的时候，歌声最清楚。",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ThemeOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier.height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) Rose else Color.Transparent)
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            label, fontSize = 13.5.sp,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

// ---------------- 扫码登录 ----------------

/** 网易云扫码登录：二维码本地生成（ZXing），unikey 不发第三方；登录态只存本地。 */
@Composable
private fun LoginDialog(onDismiss: () -> Unit, onSuccess: (Profile) -> Unit) {
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("正在生成二维码…") }
    var generation by remember { mutableStateOf(0) }

    LaunchedEffect(generation) {
        qrBitmap = null
        status = "正在生成二维码…"
        try {
            val key = Api.qrUnikey()
            qrBitmap = withContext(Dispatchers.Default) {
                makeQrBitmap("https://music.163.com/login?codekey=$key", 640)
            }
            status = "请用网易云音乐 App 扫码"
            var done = false
            for (i in 0 until 90) {
                delay(2000)
                val r = Api.qrCheck(key)
                when (r.code) {
                    800 -> { status = "二维码已过期，点「重新生成」"; done = true }
                    801 -> status = "等待扫码…"
                    802 -> status = "已扫码，请在手机上确认"
                    803 -> {
                        if (r.musicU.isEmpty()) {
                            status = "授权成功但未拿到登录凭证，请重新扫码"
                        } else {
                            Store.saveSession(r.musicU, r.profile)
                            val prof = r.profile ?: try { Api.fetchProfile() } catch (e: Exception) { null }
                            if (prof != null) {
                                Store.saveSession(r.musicU, prof)
                                onSuccess(prof)
                            } else {
                                status = "登录成功但资料拉取失败，请重试"
                            }
                        }
                        done = true
                    }
                    else -> if (r.message.isNotEmpty()) status = r.message
                }
                if (done) break
            }
            if (!done) status = "扫码超时，请重新生成"
        } catch (e: Exception) {
            status = "生成失败：${e.message ?: "网络错误"}"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("网易云扫码登录", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(220.dp).clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = qrBitmap
                    if (bmp != null) {
                        androidx.compose.foundation.Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "登录二维码",
                            modifier = Modifier.size(204.dp),
                        )
                    } else {
                        CircularProgressIndicator(color = Rose)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(
                    "二维码在本地生成，登录态只存这台手机",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { generation++ }) { Text("重新生成", color = Rose) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun makeQrBitmap(content: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    return bmp
}
