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
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.PersonOutline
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.rememberTextMeasurer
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸式 edge-to-edge（1.0.10）：内容延伸到状态栏/导航栏后，
        // 两栏透明且不强制对比度底色；图标深浅由 TingXueRoot 按主题、
        // 播放页按封面背景亮度分别设置；各页用 insets 避让交互元素。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
            ),
        )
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

/** 底部悬浮 Tab：首页 / 搜索 / 歌单 / 收藏 / 我的（1.0.13）。
 *  设置收进「我的」主页入口（二级页），下载并入收藏，登录在主页。 */
private enum class Tab(val label: String) {
    HOME("首页"), SEARCH("搜索"), PLAYLISTS("歌单"), FAVORITES("收藏"), ME("我的")
}

/**
 * 主页面（首页/搜索/歌单/收藏/我的）大标题顶部留白（1.0.11）：
 * 状态栏 inset 之外再留 20dp（空间版主列 pt-4 + 页头 pt-1）。
 * 此前写成 Spacer(Modifier.height(24.dp).statusBarsPadding())，
 * height 在外层把总高钉死 24dp、inset 被吞，沉浸式后大标题
 * 直接贴到状态栏（真机截图「冬至安康」与时间同排）；顺序
 * 反过来才是 inset + 20dp。底部迷你条/Tab 已是
 * navigationBarsPadding + 8dp（空间版 pb-safe + mb-2），
 * 内容预留 144/72dp + navBottom 与条高对齐，不贴手势条。
 */
@Composable
private fun TopSafeSpacer() {
    Spacer(Modifier.statusBarsPadding().height(20.dp))
}

/** 通用曲目集合页（每日推荐 / 私人 FM / 心动模式 / 听歌排行 / 查看全部）。 */
private data class CollectionState(
    val title: String,
    val subtitle: String,
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = false,
    val emptyText: String = "",
    val needLogin: Boolean = false,
    val kind: String = "",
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
    var vinyl by remember { mutableStateOf(Store.vinylEnabled) }
    var glow by remember { mutableStateOf(Store.glowEnabled) }
    var lockLyrics by remember { mutableStateOf(Store.lockLyricsEnabled) }
    var enabledSources by remember { mutableStateOf(Store.enabledSources) }
    var brState by remember { mutableStateOf(Store.br) }
    var collectionTracks by remember { mutableStateOf(Store.collection) }
    var recentTracks by remember { mutableStateOf(Store.recent) }
    var discoverPlaylists by remember { mutableStateOf<List<PlaylistInfo>>(emptyList()) }
    var christmasSongs by remember { mutableStateOf<List<Track>>(emptyList()) }
    var christmasFailed by remember { mutableStateOf<List<String>>(emptyList()) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var commentTrack by remember { mutableStateOf<Track?>(null) }
    var mvTrack by remember { mutableStateOf<Track?>(null) }
    var artistDetail by remember { mutableStateOf<Api.ArtistDetail?>(null) }
    var artistLoading by remember { mutableStateOf(false) }
    var albumDetail by remember { mutableStateOf<Pair<AlbumInfo, List<Track>>?>(null) }
    var albumLoading by remember { mutableStateOf(false) }
    var fmMode by remember { mutableStateOf(false) }
    var rankWeekly by remember { mutableStateOf(true) }
    var showQueue by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    // 1.0.16：炫彩特效开关 / 报告·导入导出·心情页 / 歌曲信息弹窗
    var fx by remember { mutableStateOf(Store.fxEnabled) }
    var showReport by remember { mutableStateOf(false) }
    var showAnnual by remember { mutableStateOf(false) } // 1.0.17 年度报告
    var showImportExport by remember { mutableStateOf(false) }
    var showMood by remember { mutableStateOf(false) }
    var infoTrack by remember { mutableStateOf<Track?>(null) }

    var profile by remember { mutableStateOf(Store.profile) }
    var likedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var playlists by remember { mutableStateOf<List<PlaylistInfo>>(emptyList()) }
    var daily by remember { mutableStateOf<List<Track>>(emptyList()) }
    var accountLoading by remember { mutableStateOf(false) }
    var showLogin by remember { mutableStateOf(false) }
    var openPlaylist by remember { mutableStateOf<PlaylistInfo?>(null) }
    var christmasPlaylists by remember { mutableStateOf<List<PlaylistInfo>>(emptyList()) }
    var hotKeywords by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        christmasPlaylists = try { Api.fetchChristmasPlaylists() } catch (e: Exception) { emptyList() }
        discoverPlaylists = try { Api.fetchDiscoverPlaylists(profile?.userId ?: 0) } catch (e: Exception) { emptyList() }
        hotKeywords = try { Api.fetchHotSearch() } catch (e: Exception) { emptyList() }
    }
    LaunchedEffect(playback.current?.key) {
        if (playback.current != null) recentTracks = Store.recent
    }
    // 私人 FM 续播：接近队尾自动补一批（空间版 onTimeUpdate 逻辑）
    LaunchedEffect(playback.index, playback.queue.size, fmMode) {
        if (fmMode && playback.queue.isNotEmpty() &&
            playback.index >= playback.queue.size - 2
        ) {
            try {
                val more = Api.fetchPersonalFm()
                if (more.isNotEmpty()) PlayerController.appendQueue(more)
            } catch (e: Exception) { /* 静默，下次再补 */ }
        }
    }
    var playlistTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var playlistLoading by remember { mutableStateOf(false) }
    var playlistTotal by remember { mutableStateOf(0) }
    var playlistQuery by remember { mutableStateOf("") }
    var collection by remember { mutableStateOf<CollectionState?>(null) }
    var showChristmasList by remember { mutableStateOf(false) }

    // 搜索状态
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val searchResults = remember { mutableStateMapOf<Source, Api.SourceResult>() }
    var sourceFilter by remember { mutableStateOf<Source?>(null) }
    var searchKind by remember { mutableStateOf("song") }
    var neteaseResult by remember { mutableStateOf<Api.NeteaseSearchResult?>(null) }
    var searchHistory by remember { mutableStateOf(Store.searchHistory) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }

    // 本地文件
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }

    fun showToast(msg: String) { toast = msg }
    LaunchedEffect(toast) {
        if (toast != null) { delay(3600); toast = null }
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
        artistDetail = null; albumDetail = null
        Store.rememberSearch(kw); searchHistory = Store.searchHistory
        searching = true
        searchResults.clear(); neteaseResult = null; suggestions = emptyList()
        scope.launch {
            if (searchKind == "song") {
                Api.searchAll(kw.trim(), enabledSources) { src, result ->
                    scope.launch(Dispatchers.Main) { searchResults[src] = result }
                }
            } else {
                try {
                    neteaseResult = Api.searchNeteaseKind(searchKind, kw.trim())
                } catch (e: Exception) {
                    showToast("搜索失败：${e.message ?: "稍后再试"}")
                }
            }
            searching = false
        }
    }

    fun toggleCollection(track: Track) {
        val exists = collectionTracks.any { it.key == track.key }
        collectionTracks = if (exists) collectionTracks.filter { it.key != track.key }
        else collectionTracks + track
        Store.collection = collectionTracks
        showToast(if (exists) "已移出我的收藏" else "已加入我的收藏")
    }

    fun openArtist(id: Long) {
        if (id <= 0) return
        artistLoading = true; collection = null; showChristmasList = false
        scope.launch {
            try { artistDetail = Api.fetchArtistDetail(id) }
            catch (e: Exception) { showToast("歌手页加载失败：${e.message}") }
            artistLoading = false
        }
    }

    fun openAlbum(id: Long) {
        if (id <= 0) return
        albumLoading = true; collection = null; showChristmasList = false
        scope.launch {
            try { albumDetail = Api.fetchAlbumDetail(id) }
            catch (e: Exception) { showToast("专辑加载失败：${e.message}") }
            albumLoading = false
        }
    }

    fun openSimilar(track: Track) {
        val id = track.sid.toLongOrNull() ?: return
        collection = CollectionState("相似歌曲", "和《${track.title}》相似的歌", loading = true, kind = "similar")
        scope.launch {
            try {
                val tracks = Api.fetchSimilar(id)
                collection = CollectionState(
                    "相似歌曲", "和《${track.title}》相似的歌",
                    tracks = tracks, emptyText = "暂时没找到相似的歌", kind = "similar",
                )
            } catch (e: Exception) {
                collection = CollectionState(
                    "相似歌曲", "和《${track.title}》相似的歌",
                    emptyText = "相似歌曲拉取失败：${e.message}", kind = "similar",
                )
            }
        }
    }

    fun openRecent() {
        val p = profile
        collection = CollectionState(
            "最近播放",
            if (p != null) "账号里最近听过的歌，和网易云同步"
            else "在这个空间里最近听过的歌（登录后和账号同步）",
            tracks = recentTracks, loading = p != null, kind = "recent",
            emptyText = "还没有播放记录，点一首歌开始听",
        )
        if (p != null) scope.launch {
            try {
                val tracks = Api.fetchRecentSongs(50)
                collection = collection?.copy(
                    tracks = tracks.ifEmpty { recentTracks }, loading = false,
                )
            } catch (e: Exception) {
                collection = collection?.copy(
                    loading = false,
                    emptyText = if (recentTracks.isEmpty()) "最近播放拉取失败：${e.message}" else "",
                )
            }
        }
    }

    fun playFromList(list: List<Track>, track: Track) {
        if (!track.playable) { showToast(track.reason.ifEmpty { "当前账号不可播（无版权或需要更高会员等级）" }); return }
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
        collection = null; artistDetail = null; albumDetail = null
        tab = Tab.PLAYLISTS
        playlistLoading = true
        playlistTracks = emptyList(); playlistTotal = p.trackCount; playlistQuery = ""
        scope.launch {
            try {
                val page = Api.fetchPlaylistPage(p.id, 0, 200)
                openPlaylist = page.playlist.copy(isLiked = p.isLiked, mine = p.mine)
                playlistTracks = page.tracks; playlistTotal = page.total
            } catch (e: Exception) {
                showToast("歌单打开失败：${e.message}")
            }
            playlistLoading = false
        }
    }

    fun loadMorePlaylist() {
        val p = openPlaylist ?: return
        if (playlistLoading || playlistTracks.size >= playlistTotal) return
        playlistLoading = true
        scope.launch {
            try {
                val page = Api.fetchPlaylistPage(p.id, playlistTracks.size, 200, playlistQuery)
                val seen = playlistTracks.map { it.key }.toSet()
                playlistTracks = playlistTracks + page.tracks.filter { it.key !in seen }
                playlistTotal = page.total
            } catch (e: Exception) {
                showToast("加载失败：${e.message}")
            }
            playlistLoading = false
        }
    }

    fun searchInPlaylist(q: String) {
        val p = openPlaylist ?: return
        playlistQuery = q
        playlistLoading = true
        scope.launch {
            try {
                val page = Api.fetchPlaylistPage(p.id, 0, 200, q)
                playlistTracks = page.tracks; playlistTotal = page.total
            } catch (e: Exception) {
                showToast("歌单内搜索失败：${e.message}")
            }
            playlistLoading = false
        }
    }

    fun onLike(track: Track) {
        // 红心同步只对已登录网易云；其他源/未登录进本地「我的收藏」（空间版 heartToggle）
        if (track.source != Source.NETEASE || profile == null) { toggleCollection(track); return }
        val id = track.sid.toLongOrNull() ?: return
        val like = !likedIds.contains(id)
        scope.launch {
            try {
                val msg = Api.likeSong(track.sid, like)
                likedIds = if (like) likedIds + id else likedIds - id
                showToast(msg)
            } catch (e: Exception) {
                showToast(e.message ?: "红心失败")
            }
        }
    }

    // ---- 快捷入口（文案照空间版） ----
    fun openDailyCollection() {
        if (profile == null) {
            collection = CollectionState(
                "每日推荐", "根据你的听歌口味，每天更新一份",
                needLogin = true, emptyText = "每日推荐要登录后才能同步", kind = "recommend",
            )
            return
        }
        collection = CollectionState(
            "每日推荐", "根据你的听歌口味，每天更新一份",
            tracks = daily, loading = accountLoading && daily.isEmpty(),
            emptyText = "今天还没有推荐，稍后再来", kind = "recommend",
        )
        if (daily.isEmpty() && !accountLoading) refreshAccount()
    }

    fun openFm() {
        if (profile == null) {
            showToast("私人 FM 要先扫码登录"); tab = Tab.ME; return
        }
        showToast("正在打开私人 FM…")
        scope.launch {
            try {
                val tracks = Api.fetchPersonalFm()
                if (tracks.isEmpty()) {
                    showToast("私人 FM 暂时没返回歌曲，稍后再试"); return@launch
                }
                fmMode = true
                tracks.firstOrNull { it.playable }?.let { playFromList(tracks, it) }
                showToast("私人 FM 已开始，不喜欢的歌在菜单里点「不感兴趣」")
            } catch (e: Exception) {
                showToast(e.message ?: "私人 FM 打开失败")
            }
        }
    }

    fun openHeart() {
        val liked = playlists.firstOrNull { it.isLiked }
        if (profile == null || liked == null) {
            showToast("心动模式要先扫码登录"); return
        }
        showToast("正在生成心动模式…")
        scope.launch {
            try {
                val first = Api.fetchPlaylistPage(liked.id, 0, 1)
                val seed = first.tracks.firstOrNull()
                if (seed == null) {
                    showToast("我喜欢的音乐是空的，先红心几首歌"); return@launch
                }
                val tracks = Api.fetchIntelligence(seed.sid, liked.id)
                if (tracks.isEmpty()) {
                    showToast("心动模式没返回歌曲，换一首红心歌再试"); return@launch
                }
                val queue = listOf(seed) + tracks.filter { it.key != seed.key }
                fmMode = false
                playFromList(queue, seed)
                showToast("心动模式 · 从《${seed.title}》出发")
            } catch (e: Exception) {
                showToast(e.message ?: "心动模式生成失败")
            }
        }
    }

    fun openRank(weekly: Boolean = rankWeekly) {
        rankWeekly = weekly
        val p = profile
        if (p == null) {
            collection = CollectionState(
                "听歌排行", if (weekly) "最近一周你听得最多的歌" else "有史以来你听得最多的歌",
                needLogin = true, emptyText = "听歌排行要登录后才能同步", kind = "record",
            )
            return
        }
        collection = CollectionState(
            "听歌排行", if (weekly) "最近一周你听得最多的歌" else "有史以来你听得最多的歌",
            loading = true, kind = "record",
        )
        scope.launch {
            try {
                val tracks = Api.fetchPlayRecord(p.userId, weekly = weekly)
                collection = CollectionState(
                    "听歌排行", if (weekly) "最近一周你听得最多的歌" else "有史以来你听得最多的歌",
                    tracks = tracks, emptyText = "这段时间还没有听歌记录", kind = "record",
                )
            } catch (e: Exception) {
                collection = CollectionState(
                    "听歌排行", if (weekly) "最近一周你听得最多的歌" else "有史以来你听得最多的歌",
                    emptyText = "排行拉取失败：${e.message ?: "稍后再试"}", kind = "record",
                )
            }
        }
    }

    fun openChristmas() {
        showChristmasList = true
        scope.launch {
            if (christmasPlaylists.isEmpty()) {
                christmasPlaylists = try { Api.fetchChristmasPlaylists() } catch (e: Exception) { emptyList() }
            }
            if (christmasSongs.isEmpty()) {
                try {
                    val (songs, failed) = Api.fetchChristmasSongs(enabledSources)
                    christmasSongs = songs; christmasFailed = failed
                } catch (e: Exception) {
                    showToast("圣诞歌搜索失败：${e.message}")
                }
            }
        }
    }

    fun hearted(track: Track): Boolean =
        if (profile != null && track.source == Source.NETEASE)
            likedIds.contains(track.sid.toLongOrNull() ?: -1L)
        else collectionTracks.any { it.key == track.key }

    /** 雪夜电台（1.0.16 原创）：本地收藏+最近+已下载混播洗牌开播。 */
    fun openSnowRadio() {
        val mix = (collectionTracks + recentTracks + downloads.map { it.track })
            .distinctBy { it.key }.filter { it.playable }
        if (mix.size < 3) {
            showToast("雪夜电台需要至少 3 首本地歌曲，先收藏或听几首歌")
            return
        }
        val shuffled = mix.shuffled()
        fmMode = false
        PlayerController.setMode(PlayMode.SEQUENCE)
        PlayerController.playQueue(shuffled, 0)
        playerLyrics = false
        showPlayer = true
        showToast("雪夜电台开播 · ${shuffled.size} 首本地混播")
    }

    /** 导入曲目合并进本地收藏（去重），返回新增数。 */
    fun importToCollection(tracks: List<Track>): Int {
        val existing = collectionTracks.map { it.key }.toSet()
        val fresh = tracks.distinctBy { it.key }.filter { it.key !in existing }
        if (fresh.isNotEmpty()) {
            collectionTracks = collectionTracks + fresh
            Store.collection = collectionTracks
        }
        return fresh.size
    }

    BackHandler(enabled = showPlayer || collection != null || showChristmasList ||
        openPlaylist != null || artistDetail != null || albumDetail != null ||
        showSettings || showReport || showAnnual || showImportExport || showMood ||
        tab != Tab.HOME) {
        when {
            showPlayer -> showPlayer = false
            showAnnual -> showAnnual = false
            showReport -> showReport = false
            showImportExport -> showImportExport = false
            showMood -> showMood = false
            showSettings -> showSettings = false
            artistDetail != null -> artistDetail = null
            albumDetail != null -> albumDetail = null
            collection != null -> collection = null
            showChristmasList -> showChristmasList = false
            openPlaylist != null -> openPlaylist = null
            else -> tab = Tab.HOME
        }
    }

    // 底部悬浮条总高 + 导航栏 inset，内容预留同步增减不被遮（1.0.10）
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(
            Modifier.fillMaxSize()
                .padding(bottom = (if (playback.current != null) 144.dp else 72.dp) + navBottom)
        ) {
            when {
                artistDetail != null || artistLoading -> ArtistScreen(
                    detail = artistDetail, loading = artistLoading, profile = profile,
                    playback = playback, hearted = { hearted(it) },
                    onBack = { artistDetail = null },
                    onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                    onShuffle = { playAllShuffled(it) },
                    onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                    onAlbum = { openAlbum(it) },
                    onFollow = { id, follow ->
                        scope.launch {
                            try {
                                showToast(Api.artistFollow(id, follow))
                                artistDetail = Api.fetchArtistDetail(id)
                            } catch (e: Exception) { showToast(e.message ?: "操作失败") }
                        }
                    },
                    onLogin = { showLogin = true },
                )
                albumDetail != null || albumLoading -> AlbumScreen(
                    detail = albumDetail, loading = albumLoading,
                    playback = playback, hearted = { hearted(it) },
                    onBack = { albumDetail = null },
                    onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                    onShuffle = { playAllShuffled(it) },
                    onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                    onArtist = { openArtist(it) },
                )
                collection != null -> CollectionScreen(
                    state = collection!!,
                    playback = playback,
                    downloads = downloads,
                    downloadProgress = downloadProgress,
                    hearted = { hearted(it) },
                    rankWeekly = rankWeekly,
                    onRankToggle = { openRank(it) },
                    onBack = { collection = null },
                    onLogin = { showLogin = true },
                    onPlay = { list, tr -> playFromList(list, tr) },
                    onShuffle = { playAllShuffled(it) },
                    onDownload = { Downloads.download(it) },
                    onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                )
                showChristmasList -> ChristmasListScreen(
                    playlists = christmasPlaylists,
                    songs = christmasSongs, failed = christmasFailed,
                    playback = playback, hearted = { hearted(it) },
                    onBack = { showChristmasList = false },
                    onOpen = { openPlaylistDetail(it) },
                    onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                    onShuffle = { playAllShuffled(it) },
                    onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                )
                showAnnual -> AnnualReportScreen(
                    profile = profile,
                    recent = recentTracks,
                    collection = collectionTracks,
                    playCounts = Store.playCounts(),
                    playDays = Store.playDays(),
                    onBack = { showAnnual = false },
                    onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                    onLogin = { showLogin = true },
                    onToast = { showToast(it) },
                )
                showReport -> ListeningReportScreen(
                    recent = recentTracks,
                    collection = collectionTracks,
                    playCounts = Store.playCounts(),
                    playDays = Store.playDays(),
                    onBack = { showReport = false },
                    onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                    onAnnual = { showAnnual = true },
                )
                showImportExport -> ImportExportScreen(
                    collection = collectionTracks,
                    recent = recentTracks,
                    onBack = { showImportExport = false },
                    onImportTracks = { importToCollection(it) },
                    onToast = { showToast(it) },
                )
                showMood -> MoodScreen(
                    onBack = { showMood = false },
                    onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                    onToast = { showToast(it) },
                )
                showSettings -> SettingsScreen(
                    profile = profile,
                    darkTheme = darkTheme,
                    snow = snow, vinyl = vinyl, glow = glow,
                    lockLyrics = lockLyrics,
                    enabledSources = enabledSources,
                    br = brState,
                    downloadCount = downloads.size,
                    downloadSize = Downloads.totalSize(),
                    onBack = { showSettings = false },
                    onThemeChange = onThemeChange,
                    onSnowChange = { snow = it; Store.snowEnabled = it },
                    onVinylChange = { vinyl = it; Store.vinylEnabled = it },
                    onGlowChange = { glow = it; Store.glowEnabled = it },
                    onLockLyricsChange = { lockLyrics = it; Store.lockLyricsEnabled = it },
                    onSourcesChange = { enabledSources = it; Store.enabledSources = it },
                    onBrChange = {
                        brState = it; Store.br = it
                        showToast("音质已切换，下一首生效")
                    },
                    onLogin = { showLogin = true },
                    onLogout = {
                        Store.logout()
                        profile = null; playlists = emptyList(); daily = emptyList(); likedIds = emptySet()
                        showSettings = false
                        showToast("已退出登录")
                    },
                    onOpenDownloads = { showSettings = false; tab = Tab.FAVORITES },
                    fx = fx,
                    onFxChange = { fx = it; Store.fxEnabled = it },
                    eqStatus = playback.eqStatus,
                    onOpenReport = { showSettings = false; showReport = true },
                    onOpenAnnual = { showSettings = false; showAnnual = true },
                    onOpenImportExport = {
                        showSettings = false; showImportExport = true
                    },
                    onToast = { showToast(it) },
                )
                else -> when (tab) {
                    Tab.HOME -> HomeScreen(
                        profile = profile,
                        daily = daily,
                        playlists = playlists,
                        discover = discoverPlaylists,
                        collectionTracks = collectionTracks,
                        recentTracks = recentTracks,
                        likedCount = likedIds.size,
                        accountLoading = accountLoading,
                        playback = playback,
                        hearted = { hearted(it) },
                        onAvatar = { tab = Tab.ME },
                        onSearchTab = { tab = Tab.SEARCH },
                        onChristmas = { openChristmas() },
                        onDailyCard = { openDailyCollection() },
                        onFm = { openFm() },
                        onHeartMode = { openHeart() },
                        onRank = { openRank() },
                        onViewAll = { openDailyCollection() },
                        onLogin = { showLogin = true },
                        onOpenPlayer = { playerLyrics = false; showPlayer = true },
                        onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                        onShuffle = { playAllShuffled(it) },
                        onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                        onOpenPlaylist = { openPlaylistDetail(it) },
                        onGoPlaylists = { tab = Tab.PLAYLISTS },
                        onGoCollection = { tab = Tab.FAVORITES },
                        onRecent = { openRecent() },
                        onGoLocal = { tab = Tab.FAVORITES },
                        onToast = { showToast(it) },
                        onQueueAdd = {
                            PlayerController.addToQueue(it)
                            showToast("《${it.title}》已加入队列")
                        },
                    )
                    Tab.SEARCH -> SearchScreen(
                        profile = profile,
                        query = query,
                        onQueryChange = { q ->
                            query = q
                            if (q.trim().isNotEmpty()) scope.launch {
                                suggestions = Api.fetchSearchSuggest(q.trim())
                            } else suggestions = emptyList()
                        },
                        searching = searching,
                        results = searchResults,
                        enabledSources = enabledSources,
                        filter = sourceFilter,
                        onFilter = { sourceFilter = it },
                        kind = searchKind,
                        onKind = { k -> searchKind = k; if (query.isNotBlank()) doSearch(query) },
                        neteaseResult = neteaseResult,
                        hotKeywords = hotKeywords,
                        history = searchHistory,
                        suggestions = suggestions,
                        onClearHistory = {
                            Store.searchHistory = emptyList(); searchHistory = emptyList()
                        },
                        onRemoveHistory = { word ->
                            searchHistory = searchHistory.filter { it != word }
                            Store.searchHistory = searchHistory
                        },
                        onSearch = { doSearch(query) },
                        onHot = { doSearch(it) },
                        onAvatar = { tab = Tab.ME },
                        playback = playback,
                        hearted = { hearted(it) },
                        onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                        onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                        onOpenPlaylist = { openPlaylistDetail(it) },
                        onArtist = { openArtist(it) },
                        onAlbum = { openAlbum(it) },
                    )
                    Tab.PLAYLISTS -> PlaylistsScreen(
                        profile = profile,
                        playlists = playlists,
                        accountLoading = accountLoading,
                        openPlaylist = openPlaylist,
                        tracks = playlistTracks,
                        tracksLoading = playlistLoading,
                        total = playlistTotal,
                        playlistQuery = playlistQuery,
                        playback = playback,
                        hearted = { hearted(it) },
                        onLogin = { showLogin = true },
                        onAvatar = { tab = Tab.ME },
                        onOpen = { openPlaylistDetail(it) },
                        onBack = { openPlaylist = null },
                        onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                        onShuffle = { playAllShuffled(it) },
                        onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                        onLoadMore = { loadMorePlaylist() },
                        onSearchIn = { searchInPlaylist(it) },
                        onToast = { showToast(it) },
                        onRefresh = { refreshAccount() },
                        onIntelligence = { openHeart() },
                    )
                    Tab.FAVORITES -> FavoritesScreen(
                        profile = profile,
                        playlists = playlists,
                        collectionTracks = collectionTracks,
                        entries = downloads,
                        localTracks = localTracks,
                        playback = playback,
                        hearted = { hearted(it) },
                        onLogin = { showLogin = true },
                        onAvatar = { tab = Tab.ME },
                        onOpenLiked = {
                            playlists.firstOrNull { it.isLiked }
                                ?.let { openPlaylistDetail(it) }
                                ?: showToast("还没同步到「我喜欢的音乐」")
                        },
                        onDaily = { openDailyCollection() },
                        onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                        onShuffle = { playAllShuffled(it) },
                        onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                        onDelete = { Downloads.delete(it) },
                        onLocalTracks = { localTracks = it },
                        onToast = { showToast(it) },
                    )
                    Tab.ME -> ProfileScreen(
                        profile = profile,
                        playlists = playlists,
                        likedCount = likedIds.size,
                        localRecent = recentTracks,
                        accountLoading = accountLoading,
                        playback = playback,
                        hearted = { hearted(it) },
                        onLogin = { showLogin = true },
                        onOpenSettings = { showSettings = true },
                        onSnowRadio = { openSnowRadio() },
                        onMood = { showMood = true },
                        onReport = { showReport = true },
                        onAnnual = { showAnnual = true },
                        onImportExport = { showImportExport = true },
                        onOpenPlaylist = { openPlaylistDetail(it) },
                        onGoPlaylists = { tab = Tab.PLAYLISTS },
                        onRecent = { openRecent() },
                        onRank = { openRank() },
                        onPlay = { list, tr -> fmMode = false; playFromList(list, tr) },
                        onHeart = { onLike(it) }, onMenu = { menuTrack = it },
                    )
                }
            }
        }

        SnowOverlay(snow, Modifier.fillMaxSize())

        // 底部：迷你播放条 h64 r22 mx12 mb2 + Tab h56 r22 mx12 mb2（空间版）
        Column(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 8.dp),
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
                Spacer(Modifier.height(8.dp))
            }
            TabCapsule(tab = tab, onSelect = { t ->
                tab = t
                showSettings = false
                showReport = false; showAnnual = false
                showImportExport = false; showMood = false
                collection = null
                showChristmasList = false
                artistDetail = null; albumDetail = null
                if (t != Tab.PLAYLISTS) openPlaylist = null
            })
        }

        // Toast 只占自身大小不铺满全屏挡触摸；播放页内的 Toast
        // 在 PlayerScreen 之后单独渲染，免得被播放页盖住（1.0.10）
        if (!showPlayer) toast?.let { msg ->
            Text(
                msg,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        bottom = (if (playback.current != null) 152.dp else 80.dp) + navBottom,
                        start = 24.dp, end = 24.dp,
                    )
                    .then(frostedGlassModifier(Tx.pillShape))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        if (showPlayer && playback.current != null) {
            PlayerScreen(
                state = playback,
                likedIds = likedIds,
                collectionKeys = collectionTracks.map { it.key }.toSet(),
                profile = profile,
                vinyl = vinyl, glow = glow, fx = fx, br = brState,
                onBrChange = {
                    brState = it; Store.br = it; showToast("音质已切换，下一首生效")
                },
                initialLyrics = playerLyrics,
                onClose = { showPlayer = false },
                onLike = { onLike(it) },
                onToast = { showToast(it) },
                onComments = { commentTrack = it },
                onSimilar = { showPlayer = false; openSimilar(it) },
                onArtist = { showPlayer = false; openArtist(it) },
                onMv = { mvTrack = it },
            )
            SnowOverlay(snow, Modifier.fillMaxSize())
        }

        if (showPlayer) toast?.let { msg ->
            Text(
                msg,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 100.dp, start = 24.dp, end = 24.dp)
                    .then(frostedGlassModifier(Tx.pillShape))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        if (showQueue) {
            QueueSheet(state = playback, onDismiss = { showQueue = false })
        }

        menuTrack?.let { track ->
            TrackMenuSheet(
                track = track, profile = profile,
                hearted = hearted(track),
                inCollection = collectionTracks.any { it.key == track.key },
                playlists = playlists,
                fmMode = fmMode,
                openPlaylist = openPlaylist,
                onDismiss = { menuTrack = null },
                onToast = { showToast(it) },
                onPlayNext = {
                    PlayerController.addNext(track)
                    showToast("《${track.title}》下一首播放")
                },
                onAddQueue = {
                    PlayerController.addToQueue(track)
                    showToast("《${track.title}》已加入队列")
                },
                onToggleCollection = { toggleCollection(track) },
                onHeart = { onLike(track) },
                onArtist = { openArtist(track.artistId) },
                onAlbum = { openAlbum(track.albumId.toLongOrNull() ?: 0) },
                onComments = { commentTrack = track },
                onSimilar = { openSimilar(track) },
                onMv = { mvTrack = track },
                onDownload = { Downloads.download(track) },
                onSongInfo = { infoTrack = track },
                onRefreshPlaylists = { refreshAccount() },
                onRemovedFromPlaylist = {
                    playlistTracks = playlistTracks.filter { it.key != track.key }
                    playlistTotal = (playlistTotal - 1).coerceAtLeast(0)
                },
            )
        }

        commentTrack?.let { track ->
            CommentsSheet(
                track = track, profile = profile,
                onDismiss = { commentTrack = null },
                onToast = { showToast(it) },
                onLogin = { showLogin = true },
            )
        }

        mvTrack?.let { track ->
            MvDialog(
                track = track,
                onDismiss = { mvTrack = null },
                onToast = { showToast(it) },
            )
        }

        infoTrack?.let { track ->
            SongInfoDialog(
                track = track, br = brState,
                onDismiss = { infoTrack = null },
            )
        }

        if (showLogin) {
            LoginDialog(
                onDismiss = { showLogin = false },
                onSuccess = { p ->
                    profile = p
                    showLogin = false
                    showToast("登录成功")
                    scope.launch {
                        discoverPlaylists = try {
                            Api.fetchDiscoverPlaylists(p.userId)
                        } catch (e: Exception) { discoverPlaylists }
                    }
                },
            )
        }
    }
}

// ---------------- 底部悬浮条（数值照空间版 mobile） ----------------

@Composable
private fun MiniPlayer(
    state: PlaybackUiState,
    onOpen: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    // 1.0.12：不再提前 return（见 PlayerScreen 注），空时不组合内容层
    val track = state.current
    if (track != null) {
        MiniPlayerContent(state, track, onOpen, onLyrics, onQueue, onToggle, onNext)
    }
}

@Composable
private fun MiniPlayerContent(
    state: PlaybackUiState,
    track: Track,
    onOpen: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    val fraction = if (state.durationMs > 0)
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    Box(
        Modifier.fillMaxWidth().height(64.dp)
            .then(frostedGlassModifier(RoundedCornerShape(Tx.radiusLarge)))
            .pressRowClickable { onOpen() }
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(track.cover, 44.dp, radius = Tx.radiusCover)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title, fontSize = 15.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    track.artist, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 播放 44 玫瑰圆钮
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .pressClickable { onToggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    tint = Color.White, modifier = Modifier.size(Tx.iconMain),
                )
            }
            Box(
                Modifier.width(36.dp).height(44.dp).pressClickable { onNext() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.SkipNext, contentDescription = "下一首",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(Tx.iconMain),
                )
            }
            Box(
                Modifier.width(36.dp).height(44.dp).pressClickable { onLyrics() },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Lyrics, contentDescription = "歌词",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(Tx.iconBtn),
                    )
                    Text(
                        "词", fontSize = 10.sp, lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                Modifier.width(40.dp).height(44.dp).pressClickable { onQueue() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.QueueMusic, contentDescription = "播放队列",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(Tx.iconBar),
                )
                if (state.queue.size > 1) {
                    Text(
                        if (state.queue.size > 999) "999+" else "${state.queue.size}",
                        fontSize = 9.sp, lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold, color = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd)
                            .clip(Tx.pillShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
        // 进度线 3px
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(fraction)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun TabCapsule(tab: Tab, onSelect: (Tab) -> Unit) {
    // 空间版 mobile tab: h56 r22, icon22, label11 medium, active dot 4
    val items = listOf(
        Tab.HOME to ("首页" to Icons.Filled.Home),
        Tab.SEARCH to ("搜索" to Icons.Filled.Search),
        Tab.PLAYLISTS to ("歌单" to Icons.Filled.Album),
        Tab.FAVORITES to ("收藏" to Icons.Filled.Favorite),
        Tab.ME to ("我的" to Icons.Filled.Person),
    )
    Row(
        Modifier.fillMaxWidth().height(56.dp)
            .then(frostedGlassModifier(RoundedCornerShape(Tx.radiusLarge)))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (t, labelIcon) ->
            val (label, icon) = labelIcon
            val active = t == tab
            val color = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(Tx.radiusCard))
                        .pressRowClickable { onSelect(t) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, contentDescription = label, tint = color,
                    modifier = Modifier.size(Tx.iconBar))
                Text(label, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium, color = color)
                Box(
                    Modifier.size(4.dp).clip(CircleShape)
                        .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                )
            }
        }
    }
}

// ---------------- 歌手 / 专辑详情 ----------------

@Composable
private fun ArtistScreen(
    detail: Api.ArtistDetail?,
    loading: Boolean,
    profile: Profile?,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onAlbum: (Long) -> Unit,
    onFollow: (Long, Boolean) -> Unit,
    onLogin: () -> Unit,
) {
    // 二级页单滚动（1.0.13）：整页一个 LazyColumn
    LazyColumn(Modifier.fillMaxSize()) {
      item(key = "artist-top") {
        Column {
        Row(
            Modifier.padding(start = 16.dp, end = 20.dp).statusBarsPadding().padding(top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(onClick = onBack, sizeDp = 44) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Tx.iconBar)) }
            Spacer(Modifier.weight(1f))
            Text("歌手", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (detail == null) {
            Box(Modifier.fillMaxWidth().padding(top = 80.dp), Alignment.Center) {
                if (loading) CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                else Text("歌手页加载失败", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
      }
      if (detail != null) {
        val a = detail.artist
        item(key = "artist-head-${a.id}") {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(a.cover, 96.dp, radius = 999.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name, fontSize = 24.sp, lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    Text(
                        "${a.musicSize} 首歌 · ${a.albumSize} 张专辑" +
                            if (a.fans > 0) " · ${fmtCount(a.fans)} 粉丝" else "",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    val followed = a.followed
                    PillButton(
                        if (followed) "已关注" else "关注歌手",
                        filled = !followed, small = true,
                    ) {
                        if (profile == null) onLogin() else onFollow(a.id, !followed)
                    }
                }
            }
            if (a.brief.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(a.brief, fontSize = 13.sp, lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        }
        if (detail.hotSongs.isNotEmpty()) {
            item(key = "artist-hot-head") {
                Column {
                    SectionHeader("热门歌曲", modifier = Modifier.padding(horizontal = 20.dp))
                    Row(Modifier.padding(horizontal = 20.dp)) {
                        PillButton("播放全部", Icons.Filled.PlayArrow, filled = true) {
                            detail.hotSongs.firstOrNull { it.playable }
                                ?.let { onPlay(detail.hotSongs, it) }
                        }
                        Spacer(Modifier.width(10.dp))
                        PillButton("随机", Icons.Filled.Shuffle, filled = false) {
                            onShuffle(detail.hotSongs)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            itemsIndexed(
                detail.hotSongs,
                key = { i, tr -> "artist-hot-$i-${tr.key}" },
            ) { i, tr ->
                Column {
                    TrackRow(
                        track = tr, index = i,
                        isCurrent = playback.current?.key == tr.key,
                        hearted = hearted(tr),
                        onPlay = { onPlay(detail.hotSongs, tr) },
                        onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                    )
                }
            }
        }
        if (detail.albums.isNotEmpty()) {
            item(key = "artist-albums") {
                Column {
            Spacer(Modifier.height(24.dp))
            SectionHeader("专辑", modifier = Modifier.padding(horizontal = 20.dp))
            PlaylistGrid(
                items = detail.albums.map { al ->
                    GridItem(al.id, al.name, al.cover,
                        listOfNotNull(
                            if (al.trackCount > 0) "${al.trackCount} 首" else null,
                            al.publishTime.takeIf { it > 0 }?.let {
                                java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                                    .format(java.util.Date(it))
                            },
                        ).joinToString(" · "))
                },
                onOpen = { onAlbum(it) },
            )
                }
            }
        }
        item(key = "artist-bottom") { Spacer(Modifier.height(28.dp)) }
      }
    }
}

@Composable
private fun AlbumScreen(
    detail: Pair<AlbumInfo, List<Track>>?,
    loading: Boolean,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onArtist: (Long) -> Unit,
) {
    // 二级页单滚动（1.0.13）：整页一个 LazyColumn
    LazyColumn(Modifier.fillMaxSize()) {
      item(key = "album-top") {
        Column {
        Row(
            Modifier.padding(start = 16.dp, end = 20.dp).statusBarsPadding().padding(top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(onClick = onBack, sizeDp = 44) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Tx.iconBar)) }
            Spacer(Modifier.weight(1f))
            Text("专辑", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (detail == null) {
            Box(Modifier.fillMaxWidth().padding(top = 80.dp), Alignment.Center) {
                if (loading) CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                else Text("专辑加载失败", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
      }
      if (detail != null) {
        val al = detail.first
        val albumTracks = detail.second
        item(key = "album-head-${al.id}") {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row {
                CoverImage(al.cover, 112.dp, radius = Tx.radiusCard)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(al.name, fontSize = 22.sp, lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 3,
                        overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        al.artist, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.pressClickable(enabled = al.artistId > 0) { onArtist(al.artistId) },
                    )
                    Text(
                        listOfNotNull(
                            "${albumTracks.size} 首",
                            al.publishTime.takeIf { it > 0 }?.let {
                                java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                                    .format(java.util.Date(it))
                            },
                        ).joinToString(" · "),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (al.description.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(al.description, fontSize = 13.sp, lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3,
                    overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(16.dp))
            Row {
                PillButton("播放全部", Icons.Filled.PlayArrow, filled = true) {
                    albumTracks.firstOrNull { it.playable }?.let { onPlay(albumTracks, it) }
                }
                Spacer(Modifier.width(10.dp))
                PillButton("随机", Icons.Filled.Shuffle, filled = false) { onShuffle(albumTracks) }
            }
        }
        }
        itemsIndexed(
            albumTracks,
            key = { i, tr -> "album-$i-${tr.key}" },
        ) { i, tr ->
            Column {
                TrackRow(
                    track = tr, index = i,
                    isCurrent = playback.current?.key == tr.key,
                    hearted = hearted(tr),
                    onPlay = { onPlay(albumTracks, tr) },
                    onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                )
            }
        }
        item(key = "album-bottom") { Spacer(Modifier.height(28.dp)) }
      }
    }
}

data class GridItem(val id: Long, val name: String, val cover: String, val sub: String)

@Composable
private fun PlaylistGrid(items: List<GridItem>, onOpen: (Long) -> Unit) {
    // 空间版：mobile 3 列，列距 16，行距 24，封面圆角 12，名 14 medium，副 12 dim
    // 长列表页请用 PlaylistGridRow 逐行进 LazyColumn（单滚动，1.0.13），
    // 本组件只给短网格（主页 Top6 / 歌手专辑 / 圣诞歌单）用。
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        items.chunked(3).forEach { row -> PlaylistGridRow(row, onOpen) }
    }
}

@Composable
private fun PlaylistGridRow(row: List<GridItem>, onOpen: (Long) -> Unit) {
    Row(
        Modifier.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        row.forEach { item ->
            Column(
                Modifier.weight(1f).pressClickable { onOpen(item.id) }
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    CoverImage(item.cover, 120.dp, radius = Tx.radiusCover,
                        modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(8.dp))
                Text(item.name, fontSize = 14.sp, lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface)
                if (item.sub.isNotEmpty()) {
                    Text(item.sub, fontSize = 12.sp, lineHeight = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    action: String? = null,
    modifier: Modifier = Modifier,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (action != null && onAction == null) {
            // 纯备注（「按你的口味」「N 首」等，照空间版 SectionHead note）：
            // 此前无 onAction 时整段不显示，备注凭空消失（1.0.10 修）
            Spacer(Modifier.width(12.dp))
            Text(action, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null && onAction != null) {
            Row(
                Modifier.clip(Tx.pillShape).pressClickable { onAction() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(action, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Filled.ChevronRight, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Tx.iconMd))
            }
        }
    }
}

// ---------------- 歌曲菜单 / 评论 / MV ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackMenuSheet(
    track: Track,
    profile: Profile?,
    hearted: Boolean,
    inCollection: Boolean,
    playlists: List<PlaylistInfo>,
    fmMode: Boolean,
    openPlaylist: PlaylistInfo?,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
    onPlayNext: () -> Unit,
    onAddQueue: () -> Unit,
    onToggleCollection: () -> Unit,
    onHeart: () -> Unit,
    onArtist: () -> Unit,
    onAlbum: () -> Unit,
    onComments: () -> Unit,
    onSimilar: () -> Unit,
    onMv: () -> Unit,
    onDownload: () -> Unit,
    onSongInfo: () -> Unit = {},
    onRefreshPlaylists: () -> Unit,
    onRemovedFromPlaylist: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var showCollect by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = Tx.radiusLarge, topEnd = Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(bottom = 28.dp)) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(track.cover, 52.dp, radius = Tx.radiusCover)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "${track.artist} · ${track.album}",
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (track.source != Source.NETEASE && track.source != Source.LOCAL) {
                        Text(
                            "${track.source.label}的歌，收藏存在本地「我的收藏」",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!showCollect) {
                MenuRow("下一首播放") { onPlayNext(); onDismiss() }
                MenuRow("加入播放队列") { onAddQueue(); onDismiss() }
                if (track.source == Source.NETEASE && profile != null) {
                    MenuRow(if (hearted) "取消红心" else "红心") { onHeart(); onDismiss() }
                    MenuRow("收藏到我的歌单") { showCollect = true }
                }
                MenuRow(if (inCollection) "移出我的收藏" else "加入我的收藏") {
                    onToggleCollection(); onDismiss()
                }
                if (track.artistId > 0) MenuRow("查看歌手") { onDismiss(); onArtist() }
                if (track.source == Source.NETEASE && (track.albumId.toLongOrNull() ?: 0) > 0) {
                    MenuRow("查看专辑") { onDismiss(); onAlbum() }
                }
                if (track.source == Source.NETEASE) {
                    MenuRow("评论") { onDismiss(); onComments() }
                    MenuRow("相似歌曲") { onDismiss(); onSimilar() }
                    if (track.mvId > 0) MenuRow("播放 MV") { onDismiss(); onMv() }
                }
                MenuRow("下载到本机") { onDownload(); onDismiss() }
                MenuRow("歌曲信息") { onDismiss(); onSongInfo() }
                if (fmMode && track.source == Source.NETEASE) {
                    MenuRow("不感兴趣") {
                        scope.launch {
                            try { onToast(Api.fmTrash(track.sid.toLongOrNull() ?: 0)) }
                            catch (e: Exception) { onToast(e.message ?: "操作失败") }
                        }
                        onDismiss()
                    }
                }
                if (openPlaylist?.mine == true && track.source == Source.NETEASE) {
                    MenuRow("从歌单移除", danger = true) {
                        scope.launch {
                            try {
                                onToast(Api.removeFromPlaylist(openPlaylist.id, track.sid.toLongOrNull() ?: 0))
                                onRemovedFromPlaylist()
                            } catch (e: Exception) { onToast(e.message ?: "移除失败") }
                        }
                        onDismiss()
                    }
                }
            } else {
                Text(
                    "收藏到我的歌单", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                playlists.filter { it.mine }.take(30).forEach { pl ->
                    MenuRow(pl.name) {
                        scope.launch {
                            try {
                                onToast(Api.addToPlaylist(pl.id, track.sid.toLongOrNull() ?: 0))
                                onRefreshPlaylists()
                            } catch (e: Exception) { onToast(e.message ?: "收藏失败") }
                        }
                        onDismiss()
                    }
                }
                MenuRow("返回") { showCollect = false }
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = if (danger) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().pressRowClickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(
    track: Track,
    profile: Profile?,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
    onLogin: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<Api.CommentsPage?>(null) }
    var error by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var posting by remember { mutableStateOf(false) }
    LaunchedEffect(track.key) {
        try { data = Api.fetchComments(track.sid.toLongOrNull() ?: 0) }
        catch (e: Exception) { error = e.message ?: "评论加载失败" }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = Tx.radiusLarge, topEnd = Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxHeight(0.85f).padding(horizontal = 20.dp).padding(bottom = 20.dp)
        ) {
            Text("《${track.title}》的评论", fontSize = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
            Text(
                data?.let { "共 ${it.total} 条" } ?: "加载中…",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when {
                    error.isNotEmpty() -> Text(error,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    data == null -> CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary)
                    data!!.hot.isEmpty() && data!!.comments.isEmpty() -> Text(
                        "还没有评论，来抢沙发",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        if (data!!.hot.isNotEmpty()) {
                            Text("热门评论", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface)
                            data!!.hot.forEach { c ->
                                CommentRow(c, profile != null) { like ->
                                    scope.launch {
                                        try { onToast(Api.commentLike(track.sid.toLongOrNull() ?: 0, c.id, like)) }
                                        catch (e: Exception) { onToast(e.message ?: "操作失败") }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("最新评论", fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                        data!!.comments.forEach { c ->
                            CommentRow(c, profile != null) { like ->
                                scope.launch {
                                    try { onToast(Api.commentLike(track.sid.toLongOrNull() ?: 0, c.id, like)) }
                                    catch (e: Exception) { onToast(e.message ?: "操作失败") }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (profile == null) {
                PillButton("扫码登录后评论", filled = true) { onDismiss(); onLogin() }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft, onValueChange = { draft = it },
                        placeholder = { Text("写下你的评论…") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(Tx.radiusCard), maxLines = 3,
                        colors = txTextFieldColors(),
                    )
                    Spacer(Modifier.width(10.dp))
                    PillButton(if (posting) "发送中…" else "发送", filled = true,
                        enabled = draft.isNotBlank() && !posting) {
                        posting = true
                        scope.launch {
                            try {
                                onToast(Api.commentAdd(track.sid.toLongOrNull() ?: 0, draft.trim()))
                                draft = ""
                                data = Api.fetchComments(track.sid.toLongOrNull() ?: 0)
                            } catch (e: Exception) {
                                onToast(e.message ?: "评论失败")
                            } finally { posting = false }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(c: SongComment, canLike: Boolean, onLike: (Boolean) -> Unit) {
    var liked by remember(c.id) { mutableStateOf(c.liked) }
    var count by remember(c.id) { mutableStateOf(c.likedCount) }
    Row(Modifier.padding(vertical = 10.dp)) {
        CoverImage(c.avatarUrl, 36.dp, radius = 999.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(c.nickname, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
            Text(c.content, fontSize = 14.sp, lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface)
            Text(
                listOfNotNull(
                    c.time.takeIf { it > 0 }?.let {
                        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                            .format(java.util.Date(it))
                    },
                ).joinToString(" · "),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.pressClickable(enabled = canLike) {
                liked = !liked
                count += if (liked) 1 else -1
                onLike(liked)
            }.padding(6.dp),
        ) {
            Icon(
                if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "赞",
                tint = if (liked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Tx.iconMd),
            )
            Text("$count", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MvDialog(track: Track, onDismiss: () -> Unit, onToast: (String) -> Unit) {
    var info by remember { mutableStateOf<Api.MvInfo?>(null) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(track.key) {
        PlayerController.pause()
        try { info = Api.fetchMvInfo(track.mvId) }
        catch (e: Exception) { error = e.message ?: "MV 加载失败" }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp)
                .shadow(if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight, RoundedCornerShape(Tx.radiusLarge), clip = false)
            .clip(RoundedCornerShape(Tx.radiusLarge))
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(info?.name ?: track.title, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(info?.artist ?: track.artist, fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                CircleButton(onClick = onDismiss, sizeDp = 40) { Icon(Icons.Filled.Close, contentDescription = "关闭", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Tx.iconBtn)) }
            }
            Spacer(Modifier.height(12.dp))
            when {
                error.isNotEmpty() -> Text(error,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                info == null -> Box(
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
                info!!.url.isEmpty() -> Text("MV 暂无可播放地址",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.widget.VideoView(ctx).apply {
                            setVideoPath(info!!.url)
                            setOnPreparedListener { it.start() }
                            setOnErrorListener { _, _, _ ->
                                onToast("MV 播放失败"); true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(Tx.radiusCard)),
                )
            }
        }
    }
}

// ---------------- 首页（空间版 mobile） ----------------

@Composable
private fun HomeScreen(
    profile: Profile?,
    daily: List<Track>,
    playlists: List<PlaylistInfo>,
    discover: List<PlaylistInfo>,
    collectionTracks: List<Track>,
    recentTracks: List<Track>,
    likedCount: Int,
    accountLoading: Boolean,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onAvatar: () -> Unit,
    onSearchTab: () -> Unit,
    onChristmas: () -> Unit,
    onDailyCard: () -> Unit,
    onFm: () -> Unit,
    onHeartMode: () -> Unit,
    onRank: () -> Unit,
    onViewAll: () -> Unit,
    onLogin: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onOpenPlaylist: (PlaylistInfo) -> Unit,
    onGoPlaylists: () -> Unit,
    onGoCollection: () -> Unit,
    onRecent: () -> Unit,
    onGoLocal: () -> Unit,
    onToast: (String) -> Unit,
    onQueueAdd: (Track) -> Unit,
) {
    var fest by remember { mutableStateOf(festivalCards()) }
    LaunchedEffect(Unit) {
        while (true) { delay(60_000); fest = festivalCards() }
    }
    var heroShift by remember { mutableIntStateOf(0) }
    var addLink by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dark = MaterialTheme.colorScheme.background == InkBg
    val warm = if (dark) Color(0xFFF2B15C) else Color(0xFFD98A2B)

    // 每日门面：按日期种子轮换，《maybe》永不做门面（仍在每日列表里）
    val heroCandidates = daily.filter {
        !(it.title.equals("maybe", ignoreCase = true) &&
            Regex("mixed matches|lukrative", RegexOption.IGNORE_CASE).containsMatchIn(it.artist))
    }
    val daySeed = remember {
        val c = Calendar.getInstance()
        c.get(Calendar.YEAR) * 372 + c.get(Calendar.DAY_OF_YEAR)
    }
    val hero = heroCandidates.takeIf { it.isNotEmpty() }
        ?.get((daySeed + heroShift).mod(heroCandidates.size))
    val heroRest = daily.filter { it.key != hero?.key }.take(5)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            TopSafeSpacer()
            Row(verticalAlignment = Alignment.CenterVertically) {
                SnowflakeMark(Modifier.size(Tx.iconBar))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        fest.todayGreeting ?: "Hi，${greetingWord()}",
                        fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight(750),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        dateLine(profile?.nickname),
                        fontSize = 13.sp, lineHeight = 18.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                AvatarCircle(profile?.avatar ?: "", sizeDp = 40, onClick = onAvatar)
            }
            val warmLine = fest.todaySub ?: fest.countdown
            if (!warmLine.isNullOrEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(warm))
                    Spacer(Modifier.width(8.dp))
                    Text(warmLine, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = warm,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            playback.current?.let { cur ->
                Spacer(Modifier.height(8.dp))
                Text(
                    buildAnnotatedString {
                        append(if (playback.isPlaying) "正在播放 " else "已暂停 ")
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold)) { append(cur.title) }
                    },
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.pressClickable { onOpenPlayer() },
                )
            }
            Spacer(Modifier.height(20.dp))
            // 搜索入口 h48 全胶囊
            Row(
                Modifier.fillMaxWidth().height(48.dp)
                    .shadow(if (txDark()) Tx.shadowCardDark else 2.dp, Tx.pillShape, clip = false)
                    .clip(Tx.pillShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .pressClickable { onSearchTab() }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tx.iconMd))
                Spacer(Modifier.width(10.dp))
                Text("搜歌曲、歌单、歌手、专辑…", fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (fest.showChristmasCard) {
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Tx.radiusLarge))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF173D2A), Color(0xFF1D5240), Color(0xFF5C2320))
                            )
                        )
                        .pressClickable { onChristmas() }
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(Tx.radiusCard))
                                .background(Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.AcUnit, contentDescription = null,
                                tint = Color(0xFFFFD9A0), modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("圣诞歌单", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                color = Color.White)
                            Text("汤圆 · 苹果 · 圣诞的歌", fontSize = 13.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = Color.White.copy(alpha = 0.75f))
                        }
                        Box(
                            Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                                .background(Color.White)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("去听", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF173D2A))
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickCard(Icons.Outlined.CalendarMonth, "每日推荐", "今天的歌单",
                    Modifier.weight(1f), onDailyCard)
                QuickCard(Icons.Outlined.Radio, "私人 FM", "一直播下去",
                    Modifier.weight(1f), onFm)
                QuickCard(Icons.Outlined.FavoriteBorder, "心动模式", "从红心出发",
                    Modifier.weight(1f), onHeartMode)
                QuickCard(Icons.Outlined.BarChart, "听歌排行", "你最常听的",
                    Modifier.weight(1f), onRank)
            }

            Spacer(Modifier.height(28.dp))
            if (profile != null && hero != null) {
                SectionHeader("今日推荐", action = "查看全部", onAction = onViewAll)
                Box(
                    Modifier.fillMaxWidth().shadow(if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight, RoundedCornerShape(Tx.radiusLarge), clip = false)
            .clip(RoundedCornerShape(Tx.radiusLarge))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp)
                ) {
                    Column {
                        Row {
                            Box(Modifier.size(104.dp).pressClickable { onPlay(daily, hero) }) {
                                CoverImage(hero.cover, 104.dp, radius = Tx.radiusCard)
                                Box(
                                    Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                        .size(36.dp).clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "播放",
                                        tint = Color.White, modifier = Modifier.size(Tx.iconBtn))
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("今日推荐 · 共 ${daily.size} 首", fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(6.dp))
                                Text(hero.title, fontSize = 21.sp, lineHeight = 27.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Text(hero.artist, fontSize = 14.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillButton("播放全部", Icons.Filled.PlayArrow, filled = true) {
                                daily.firstOrNull { it.playable }?.let { onPlay(daily, it) }
                            }
                            PillButton("随机", Icons.Filled.Shuffle, filled = false) {
                                onShuffle(daily)
                            }
                            PillButton("换一首", Icons.Filled.Refresh, filled = false) {
                                heroShift++
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                heroRest.forEachIndexed { i, tr ->
                    TrackRow(
                        track = tr, index = i,
                        isCurrent = playback.current?.key == tr.key,
                        hearted = hearted(tr),
                        onPlay = { onPlay(daily, tr) },
                        onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                    )
                }
            } else if (profile == null) {
                Box(
                    Modifier.fillMaxWidth().shadow(if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight, RoundedCornerShape(Tx.radiusLarge), clip = false)
            .clip(RoundedCornerShape(Tx.radiusLarge))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Column {
                        Text("扫码登录，同步你的音乐", fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "登录后歌单、红心和每日推荐都会同步过来；VIP 按你的账号权限。不登录也能免费搜歌播放。",
                            fontSize = 13.sp, lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        PillButton("扫码登录", Icons.Filled.QrCodeScanner, filled = true, onClick = onLogin)
                    }
                }
            } else if (accountLoading) {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            if (profile != null) {
                Spacer(Modifier.height(24.dp))
                Row(
                    Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val likedPl = playlists.firstOrNull { it.isLiked }
                    EntryCard(
                        title = "我喜欢的音乐",
                        sub = "$likedCount 首红心",
                        cover = likedPl?.cover ?: "",
                        heartTile = likedPl?.cover.isNullOrEmpty(),
                        modifier = Modifier.weight(1f),
                    ) { likedPl?.let { onOpenPlaylist(it) } }
                    EntryCard(
                        title = "我的歌单",
                        sub = "${playlists.size} 个已同步",
                        cover = playlists.getOrNull(1)?.cover ?: playlists.firstOrNull()?.cover ?: "",
                        heartTile = false,
                        modifier = Modifier.weight(1f),
                        onClick = onGoPlaylists,
                    )
                }
            }

            if (playlists.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                SectionHeader("我的歌单", action = "全部", onAction = onGoPlaylists)
            }
        }
        if (playlists.isNotEmpty()) {
            PlaylistGrid(
                items = playlists.take(6).map {
                    GridItem(it.id, it.name, it.cover, "${it.trackCount} 首")
                },
                onOpen = { id -> playlists.firstOrNull { it.id == id }?.let { onOpenPlaylist(it) } },
            )
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            if (discover.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                SectionHeader(
                    "推荐歌单",
                    action = if (profile != null) "按你的口味" else "热门精选",
                )
            }
        }
        if (discover.isNotEmpty()) {
            PlaylistGrid(
                items = discover.take(6).map {
                    GridItem(it.id, it.name, it.cover,
                        "${it.trackCount} 首" + if (it.playCount > 0) " · ${fmtCount(it.playCount)} 播放" else "")
                },
                onOpen = { id -> discover.firstOrNull { it.id == id }?.let { onOpenPlaylist(it) } },
            )
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            if (recentTracks.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                SectionHeader("最近听过", action = "全部", onAction = onRecent)
            }
        }
        recentTracks.take(5).forEachIndexed { i, tr ->
            TrackRow(
                track = tr, index = i,
                isCurrent = playback.current?.key == tr.key,
                hearted = hearted(tr),
                onPlay = { onPlay(recentTracks, tr) },
                onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
            )
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            if (collectionTracks.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                SectionHeader(
                    if (profile?.nickname.isNullOrBlank()) "我的收藏"
                    else "${profile!!.nickname}的收藏",
                    action = "全部", onAction = onGoCollection,
                )
            }
        }
        collectionTracks.take(5).forEachIndexed { i, tr ->
            TrackRow(
                track = tr, index = i,
                isCurrent = playback.current?.key == tr.key,
                hearted = hearted(tr),
                onPlay = { onPlay(collectionTracks, tr) },
                onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
            )
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(28.dp))
            SectionHeader("添加歌曲")
            Text("粘贴网易云歌曲链接或 ID，加入播放队列",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = addLink, onValueChange = { addLink = it },
                    placeholder = { Text("歌曲链接或 ID") },
                    singleLine = true, shape = RoundedCornerShape(Tx.radiusCard),
                    colors = txTextFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                PillButton(if (adding) "添加中…" else "加入队列", filled = true,
                    enabled = !adding && addLink.isNotBlank()) {
                    val id = parseSongId(addLink)
                    if (id == null) {
                        onToast("没认出歌曲 ID，粘贴歌曲链接或纯数字 ID")
                    } else {
                        adding = true
                        scope.launch {
                            try {
                                val tr = Api.fetchSongDetail(listOf(id.toLong())).firstOrNull()
                                if (tr == null) onToast("没找到这首歌，ID 可能不对")
                                else { onQueueAdd(tr); addLink = "" }
                            } catch (e: Exception) {
                                onToast(e.message ?: "添加失败")
                            } finally { adding = false }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth().shadow(if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight, RoundedCornerShape(Tx.radiusCard), clip = false)
            .clip(RoundedCornerShape(Tx.radiusCard))
                    .background(MaterialTheme.colorScheme.surface)
                    .pressClickable { onGoLocal() }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(txAccentSoft()),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.LibraryMusic, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Tx.iconBar))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("本地音乐", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("手机里的歌，离线也能听", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private fun parseSongId(text: String): String? {
    val s = text.trim()
    Regex("""song\?id=(\d+)""").find(s)?.let { return it.groupValues[1] }
    Regex("""song/(\d+)""").find(s)?.let { return it.groupValues[1] }
    Regex("""[?&]id=(\d+)""").find(s)?.let { return it.groupValues[1] }
    if (Regex("""^\d{4,}$""").matches(s)) return s
    return null
}

/**
 * 单行自适应字号文字（1.0.10）：先按上限字号实测宽度，装不下就等比
 * 缩小字号（下限兜底 + 省略号），保证短标题完整显示不截断——
 * 入口卡「我喜欢的音乐」在窄屏/大字体下此前被截成「我喜欢…」。
 * availDp 为文字可用宽度（dp），由调用方按版式算好传入。
 */
@Composable
private fun FitText(
    text: String,
    availDp: Float,
    maxSp: Float,
    minSp: Float,
    fontWeight: FontWeight,
    color: Color,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val sizeSp = remember(text, availDp, maxSp, minSp, fontScale) {
        val measuredPx = measurer.measure(
            text,
            TextStyle(fontSize = maxSp.sp, fontWeight = fontWeight),
            maxLines = 1,
        ).size.width
        val availPx = availDp * density.density
        if (measuredPx <= availPx || measuredPx == 0) maxSp
        else (maxSp * availPx / measuredPx).coerceAtLeast(minSp)
    }
    Text(
        text, fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.3f).sp,
        fontWeight = fontWeight, maxLines = 1,
        overflow = TextOverflow.Ellipsis, color = color,
    )
}

@Composable
private fun QuickCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    sub: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // 四卡等分：卡宽 = (屏宽 - 页边距 40 - 间距 30) / 4，文字区再减左右内边距
    val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
    val textAvail = ((screenW - 70f) / 4f - 8f).coerceAtLeast(40f)
    Column(
        modifier.fillMaxHeight().shadow(if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight, RoundedCornerShape(Tx.radiusCard), clip = false)
            .clip(RoundedCornerShape(Tx.radiusCard))
            .background(MaterialTheme.colorScheme.surface)
            .pressClickable { onClick() }
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(txAccentSoft()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Tx.iconBar))
        }
        Spacer(Modifier.height(8.dp))
        FitText(label, textAvail, maxSp = 13f, minSp = 10.5f,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface)
        FitText(sub, textAvail, maxSp = 11f, minSp = 9.5f,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EntryCard(
    title: String,
    sub: String,
    cover: String,
    heartTile: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // 照空间版入口卡（p-3 / gap-2.5 / 标题 13.5 nowrap）收窄一档适配手机：
    // 内边距 12、图块 44、间距 10，标题上限 14sp 自适应缩小保完整，
    // 副文案单行自适应不折行孤字（1.0.10 修「我喜欢…」截断+不等高）。
    // 两卡等分：卡宽 = (屏宽 - 页边距 40 - 间距 12) / 2
    val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
    val textAvail = ((screenW - 52f) / 2f - 24f - 44f - 10f).coerceAtLeast(48f)
    Row(
        modifier.fillMaxHeight().heightIn(min = 76.dp)
            .shadow(if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight, RoundedCornerShape(Tx.radiusCard), clip = false)
            .clip(RoundedCornerShape(Tx.radiusCard))
            .background(MaterialTheme.colorScheme.surface)
            .pressClickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (heartTile) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(Tx.radiusCover))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Favorite, contentDescription = null,
                    tint = Color.White, modifier = Modifier.size(24.dp))
            }
        } else {
            CoverImage(cover, 44.dp, radius = Tx.radiusCover)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            FitText(title, textAvail, maxSp = 14f, minSp = 11f,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(2.dp))
            FitText(sub, textAvail, maxSp = 12f, minSp = 10f,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------- 集合页（每日/排行/最近/相似） ----------------

@Composable
private fun CollectionScreen(
    state: CollectionState,
    playback: PlaybackUiState,
    downloads: List<Downloads.Entry>,
    downloadProgress: Map<String, Float>,
    hearted: (Track) -> Boolean,
    rankWeekly: Boolean,
    onRankToggle: (Boolean) -> Unit,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onDownload: (Track) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
) {
    // 二级页单滚动（1.0.13）：整页只有一个 LazyColumn，
    // 头部/状态/曲目都是它的 item，不再 Column(verticalScroll)+全量 forEach。
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "collection-head") {
            Column {
                Row(
                    Modifier.padding(start = 16.dp, end = 20.dp)
                        .statusBarsPadding().padding(top = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleButton(onClick = onBack, sizeDp = 44) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(Tx.iconBar))
                    }
                }
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text(state.title, fontSize = 28.sp, lineHeight = 34.sp,
                        fontWeight = FontWeight(750),
                        color = MaterialTheme.colorScheme.onSurface)
                    if (state.subtitle.isNotEmpty()) {
                        // 最近播放副标题带首数与总时长（1.0.22），随账号数据回来刷新
                        val sub = if (state.kind == "recent" && state.tracks.isNotEmpty()) {
                            val dur = fmtQueueDuration(
                                state.tracks.sumOf { it.durationSec.coerceAtLeast(0).toLong() },
                                approx = state.tracks.any { it.durationSec <= 0 },
                            )
                            state.subtitle + " · ${state.tracks.size} 首" +
                                if (dur.isEmpty()) "" else " · $dur"
                        } else state.subtitle
                        Text(sub, fontSize = 13.sp, lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (state.kind == "record") {
                        Spacer(Modifier.height(14.dp))
                        Segmented(
                            options = listOf("最近一周", "全部时间"),
                            selected = if (rankWeekly) 0 else 1,
                        ) { onRankToggle(it == 0) }
                    }
                    if (state.tracks.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillButton("播放全部", Icons.Filled.PlayArrow, filled = true) {
                                state.tracks.firstOrNull { it.playable }
                                    ?.let { onPlay(state.tracks, it) }
                            }
                            PillButton("随机", Icons.Filled.Shuffle, filled = false) {
                                onShuffle(state.tracks)
                            }
                        }
                    }
                }
            }
        }
        when {
            state.loading -> item(key = "collection-loading") {
                Box(
                    Modifier.fillMaxWidth().padding(top = 60.dp), Alignment.Center,
                ) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
            }
            state.needLogin -> item(key = "collection-login") {
                Column(
                    Modifier.padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.emptyText, fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    PillButton("扫码登录", Icons.Filled.QrCodeScanner,
                        filled = true, onClick = onLogin)
                }
            }
            state.tracks.isEmpty() -> item(key = "collection-empty") {
                Text(
                    state.emptyText, fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                )
            }
            else -> itemsIndexed(
                state.tracks,
                key = { i, tr -> "collection-${state.kind}-$i-${tr.key}" },
            ) { trackIndex, tr ->
                Column {
                    if (state.kind == "record") {
                        // 排行行（1.0.13）：真实封面 + 名次 + 固定右列次数，
                        // 无粉色横条；红心收进「更多」菜单，右列不被挤压。
                        TrackRow(
                            track = tr, index = trackIndex,
                            isCurrent = playback.current?.key == tr.key,
                            hearted = hearted(tr), showPlayCount = true,
                            onPlay = { onPlay(state.tracks, tr) },
                            onMenu = { onMenu(tr) },
                        )
                    } else {
                        TrackRow(
                            track = tr, index = trackIndex,
                            isCurrent = playback.current?.key == tr.key,
                            hearted = hearted(tr),
                            onPlay = { onPlay(state.tracks, tr) },
                            onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                        )
                    }
                }
            }
        }
        item(key = "collection-bottom") { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(Tx.radiusCover))
            .background(txFill())
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(Tx.radiusBadge))
                    .background(
                        if (i == selected) MaterialTheme.colorScheme.surface
                        else Color.Transparent
                    )
                    .pressClickable { onSelect(i) }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (i == selected) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------- 圣诞页 ----------------

@Composable
private fun ChristmasListScreen(
    playlists: List<PlaylistInfo>,
    songs: List<Track>,
    failed: List<String>,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onBack: () -> Unit,
    onOpen: (PlaylistInfo) -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
) {
    // 二级页单滚动（1.0.13）：整页一个 LazyColumn
    LazyColumn(Modifier.fillMaxSize()) {
      item(key = "christmas-head") {
        Column {
        Box(
            Modifier.fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF173D2A), Color(0xFF1D5240), Color(0xFF5C2320))
                    )
                )
                .padding(start = 16.dp, end = 20.dp, bottom = 24.dp).statusBarsPadding().padding(top = 24.dp)
        ) {
            Column {
                CircleButton(onClick = onBack, sizeDp = 44) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Tx.iconBar))
                }
                Spacer(Modifier.height(16.dp))
                Text("圣诞歌单", fontSize = 28.sp, fontWeight = FontWeight(750), color = Color.White)
                Text("汤圆 · 苹果 · 圣诞的歌", fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.8f))
                if (songs.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("播放全部", Icons.Filled.PlayArrow, filled = true) {
                            songs.firstOrNull { it.playable }?.let { onPlay(songs, it) }
                        }
                        PillButton("随机", Icons.Filled.Shuffle, filled = false) { onShuffle(songs) }
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(24.dp))
            SectionHeader("圣诞歌曲", action = "多源聚合")
            if (failed.isNotEmpty()) {
                Text(
                    "${failed.joinToString("、")}暂时不可用，其他来源不受影响。",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
            }
            if (songs.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        }
      }
        itemsIndexed(songs, key = { i, tr -> "christmas-$i-${tr.key}" }) { i, tr ->
            Column {
                TrackRow(
                    track = tr, index = i,
                    isCurrent = playback.current?.key == tr.key,
                    hearted = hearted(tr),
                    onPlay = { onPlay(songs, tr) },
                    onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                )
            }
        }
        item(key = "christmas-playlists") {
            Column {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(28.dp))
                    SectionHeader("圣诞歌单", action = "网易云现搜")
                }
                PlaylistGrid(
                    items = playlists.map {
                        GridItem(it.id, it.name, it.cover, "${it.trackCount} 首")
                    },
                    onOpen = { id ->
                        playlists.firstOrNull { it.id == id }?.let { onOpen(it) }
                    },
                )
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}


// ---------------- 搜索（空间版） ----------------

@Composable
private fun SearchScreen(
    profile: Profile?,
    query: String,
    onQueryChange: (String) -> Unit,
    searching: Boolean,
    results: Map<Source, Api.SourceResult>,
    enabledSources: List<Source>,
    filter: Source?,
    onFilter: (Source?) -> Unit,
    kind: String,
    onKind: (String) -> Unit,
    neteaseResult: Api.NeteaseSearchResult?,
    hotKeywords: List<String>,
    history: List<String>,
    suggestions: List<String>,
    onClearHistory: () -> Unit,
    onRemoveHistory: (String) -> Unit,
    onSearch: () -> Unit,
    onHot: (String) -> Unit,
    onAvatar: () -> Unit,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onPlay: (List<Track>, Track) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onOpenPlaylist: (PlaylistInfo) -> Unit,
    onArtist: (Long) -> Unit,
    onAlbum: (Long) -> Unit,
) {
    var showSuggest by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopSafeSpacer()
        PageHeader("搜索", "", profile?.avatar ?: "", onAvatar)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().height(48.dp)
                    .shadow(if (txDark()) Tx.shadowCardDark else 2.dp, Tx.pillShape, clip = false)
                    .clip(Tx.pillShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tx.iconMd))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("歌名、歌手、歌单、专辑…", fontSize = 15.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { onQueryChange(it); showSuggest = it.isNotBlank() },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            showSuggest = false; onSearch()
                        }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        Modifier.size(Tx.touchSmall).clip(CircleShape)
                            .pressClickable { onQueryChange(""); showSuggest = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "清空",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(Tx.iconMd))
                    }
                }
            }
            if (showSuggest && suggestions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.fillMaxWidth().shadow(if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight, RoundedCornerShape(Tx.radiusCard), clip = false)
            .clip(RoundedCornerShape(Tx.radiusCard))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 6.dp)
                ) {
                    suggestions.take(8).forEach { s ->
                        Row(
                            Modifier.fillMaxWidth()
                                .pressClickable { showSuggest = false; onHot(s) }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Tx.iconSm))
                            Spacer(Modifier.width(10.dp))
                            Text(s, fontSize = 14.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Segmented(
                options = listOf("歌曲", "歌单", "歌手", "专辑"),
                selected = listOf("song","playlist","artist","album").indexOf(kind).coerceAtLeast(0),
            ) { onKind(listOf("song","playlist","artist","album")[it]) }
        }

        val hasResults = results.values.any { it.tracks.isNotEmpty() } || neteaseResult != null
        when {
            searching -> Box(
                Modifier.fillMaxWidth().padding(top = 60.dp), Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text("多源并行搜索中…", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            !hasResults && query.isBlank() -> Column(Modifier.padding(horizontal = 20.dp)) {
                if (history.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索历史", fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f))
                        Text("清空", fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.pressClickable { onClearHistory() }
                                .padding(6.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowChips(history, onClick = { onHot(it) },
                        onRemove = onRemoveHistory)
                }
                Spacer(Modifier.height(24.dp))
                Text("热搜", fontSize = 19.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                if (hotKeywords.isEmpty()) {
                    Text("输入歌名、歌手或歌单名开始搜索", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    hotKeywords.take(15).forEachIndexed { i, kw ->
                        Row(
                            Modifier.fillMaxWidth().height(48.dp)
                                .pressClickable { onHot(kw) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${i + 1}", fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (i < 3) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(32.dp),
                            )
                            Text(kw, fontSize = 15.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            kind != "song" && neteaseResult != null -> {
                Spacer(Modifier.height(20.dp))
                when (kind) {
                    "playlist" -> PlaylistGrid(
                        items = neteaseResult.playlists.map {
                            GridItem(it.id, it.name, it.cover,
                                "${it.trackCount} 首" +
                                    if (it.creator.isNotEmpty()) " · ${it.creator}" else "")
                        },
                        onOpen = { id ->
                            neteaseResult.playlists.firstOrNull { it.id == id }
                                ?.let { onOpenPlaylist(it) }
                        },
                    )
                    "album" -> PlaylistGrid(
                        items = neteaseResult.albums.map {
                            GridItem(it.id, it.name, it.cover, it.artist)
                        },
                        onOpen = { onAlbum(it) },
                    )
                    "artist" -> Column(Modifier.padding(horizontal = 20.dp)) {
                        neteaseResult.artists.forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().height(64.dp)
                                    .pressClickable { onArtist(a.id) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CoverImage(a.cover, 48.dp, radius = 999.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(a.name, fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text("${a.musicSize} 首歌 · ${a.albumSize} 张专辑",
                                        fontSize = 13.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    else -> {}
                }
                if (neteaseResult.total == 0) {
                    Text("没有找到，换个关键词试试", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp))
                }
            }
            else -> {
                val failed = enabledSources.mapNotNull { src -> results[src]?.takeIf { !it.ok }?.let { src to it } }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(16.dp))
                    // 来源筛选
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SourceChip("全部来源", filter == null) { onFilter(null) }
                        enabledSources.forEach { src ->
                            SourceChip(src.label, filter == src) { onFilter(src) }
                        }
                    }
                    if (failed.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            failed.joinToString("；") { "${it.first.label}暂时不可用（${it.second.error}）" } +
                                "。其他来源不受影响，可在设置里开关各源。",
                            fontSize = 12.sp, lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(Tx.radiusCard))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(12.dp),
                        )
                    }
                    val all = enabledSources.filter { filter == null || it == filter }
                        .flatMap { results[it]?.tracks ?: emptyList() }
                    if (all.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        PillButton("播放全部（混源队列）", Icons.Filled.PlayArrow, filled = true) {
                            all.firstOrNull { it.playable }?.let { onPlay(all, it) }
                        }
                    }
                }
                val shown = enabledSources.filter { filter == null || it == filter }
                    .mapNotNull { src -> results[src]?.let { src to it } }
                if (shown.all { it.second.tracks.isEmpty() } && !searching) {
                    Text("没有找到，换个关键词试试", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp))
                }
                shown.forEach { (src, res) ->
                    if (res.tracks.isNotEmpty()) {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Spacer(Modifier.height(24.dp))
                            SectionHeader(src.label, action = "${res.tracks.size} 首")
                        }
                        res.tracks.forEachIndexed { i, tr ->
                            TrackRow(
                                track = tr, index = i,
                                isCurrent = playback.current?.key == tr.key,
                                hearted = hearted(tr),
                                onPlay = { onPlay(res.tracks, tr) },
                                onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SourceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp)
            .then(
                if (selected) Modifier.shadow(
                    Tx.shadowGlow, Tx.pillShape, clip = false,
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                ) else Modifier
            )
            .clip(Tx.pillShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary else txFill()
            )
            .then(if (selected) Modifier else Modifier.border(0.5.dp, txBorder(), Tx.pillShape))
            .pressClickable { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(
    items: List<String>,
    onClick: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { s ->
            // 1.0.19：历史词可单条删除（右侧小 ×），不用整表清空
            Row(
                Modifier.height(Tx.buttonHSmall).clip(Tx.pillShape)
                    .background(txFill())
                    .border(0.5.dp, txBorder(), Tx.pillShape)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(s, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.pressClickable { onClick(s) }
                        .padding(vertical = 10.dp))
                Icon(
                    Icons.Filled.Close, contentDescription = "删除这条搜索历史",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                        .pressClickable { onRemove(s) }
                        .padding(2.dp),
                )
            }
        }
    }
}

// ---------------- 我的歌单 / 歌单详情 ----------------

@Composable
private fun PlaylistsScreen(
    profile: Profile?,
    playlists: List<PlaylistInfo>,
    accountLoading: Boolean,
    openPlaylist: PlaylistInfo?,
    tracks: List<Track>,
    tracksLoading: Boolean,
    total: Int,
    playlistQuery: String,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onLogin: () -> Unit,
    onAvatar: () -> Unit,
    onOpen: (PlaylistInfo) -> Unit,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onLoadMore: () -> Unit,
    onSearchIn: (String) -> Unit,
    onToast: (String) -> Unit,
    onRefresh: () -> Unit,
    onIntelligence: () -> Unit,
) {
    // 1.0.12：remember 必须无条件在分支前执行。此前打开歌单时
    // 提前 return、q/showCreate 只在列表态组合，开/关歌单翻转时
    // 槽位结构突变，是 Stack.pop 崩溃的重点嫌疑，已消除。
    var q by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    if (openPlaylist != null) {
        PlaylistDetailScreen(
            playlist = openPlaylist, tracks = tracks, loading = tracksLoading,
            total = total, query = playlistQuery, profile = profile,
            playback = playback, hearted = hearted,
            onBack = onBack, onPlay = onPlay, onShuffle = onShuffle,
            onHeart = onHeart, onMenu = onMenu, onLoadMore = onLoadMore,
            onSearchIn = onSearchIn, onToast = onToast, onRefresh = onRefresh,
            onIntelligence = onIntelligence, onLogin = onLogin,
        )
        return
    }
    val shown = if (q.isBlank()) playlists else playlists.filter {
        it.name.contains(q.trim(), ignoreCase = true) ||
            it.creator.contains(q.trim(), ignoreCase = true)
    }
    // 单滚动（1.0.13）：数百个歌单逐行进 LazyColumn，不再全量组合
    LazyColumn(Modifier.fillMaxSize()) {
      item(key = "playlists-head") {
        Column {
        TopSafeSpacer()
        PageHeader("我的歌单", "", profile?.avatar ?: "", onAvatar)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(16.dp))
            if (profile == null) {
                Text("登录后这里会同步你的全部歌单，包括我喜欢的音乐",
                    fontSize = 14.sp, lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                PillButton("扫码登录", Icons.Filled.QrCodeScanner, filled = true, onClick = onLogin)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = q, onValueChange = { q = it },
                        placeholder = { Text("搜我的歌单") },
                        singleLine = true, shape = RoundedCornerShape(Tx.radiusCard),
                        colors = txTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    PillButton("新建", Icons.Filled.Add, filled = true) { showCreate = true }
                }
                Spacer(Modifier.height(8.dp))
                Text("共 ${playlists.size} 个歌单", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (accountLoading && playlists.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        }
      }
        if (profile != null && shown.isNotEmpty()) {
            item(key = "playlists-grid-top") { Spacer(Modifier.height(20.dp)) }
            val gridItems = shown.map {
                GridItem(it.id, it.name, it.cover,
                    listOfNotNull(
                        "${it.trackCount} 首",
                        it.playCount.takeIf { c -> c > 0 }?.let { c -> "${fmtCount(c)} 播放" },
                        it.creator.takeIf { c -> c.isNotEmpty() && !it.mine },
                    ).joinToString(" · "))
            }
            itemsIndexed(
                gridItems.chunked(3),
                key = { i, row -> "playlists-row-$i-${row.firstOrNull()?.id ?: 0}" },
            ) { _, row ->
                Column {
                    PlaylistGridRow(row) { id ->
                        shown.firstOrNull { it.id == id }?.let { onOpen(it) }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else if (profile != null && q.isNotBlank()) {
            item(key = "playlists-empty") {
                Text("没有匹配的歌单", fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp))
            }
        }
        item(key = "playlists-bottom") { Spacer(Modifier.height(28.dp)) }
    }
    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onToast = onToast, onRefresh = onRefresh,
        )
    }
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("新建歌单") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    placeholder = { Text("歌单名字") },
                    singleLine = true, shape = RoundedCornerShape(Tx.radiusCard),
                    colors = txTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = privacy, onCheckedChange = { privacy = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                            uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        ),
                    )
                    Text("设为隐私歌单", fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            TxTextButton(
                if (busy) "创建中…" else "创建", enabled = !busy,
            ) {
                if (name.isBlank()) { onToast("先给歌单起个名字"); return@TxTextButton }
                busy = true
                scope.launch {
                    try {
                        val (msg, _) = Api.playlistCreate(name.trim(), privacy)
                        onToast(msg); onRefresh(); onDismiss()
                    } catch (e: Exception) {
                        onToast(e.message ?: "创建失败")
                    } finally { busy = false }
                }
            }
        },
        dismissButton = {
            TxTextButton("取消", primary = false) { onDismiss() }
        },
    )
}

@Composable
private fun PlaylistDetailScreen(
    playlist: PlaylistInfo,
    tracks: List<Track>,
    loading: Boolean,
    total: Int,
    query: String,
    profile: Profile?,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onLoadMore: () -> Unit,
    onSearchIn: (String) -> Unit,
    onToast: (String) -> Unit,
    onRefresh: () -> Unit,
    onIntelligence: () -> Unit,
    onLogin: () -> Unit,
) {
    var q by remember(playlist.id) { mutableStateOf("") }
    var subscribed by remember(playlist.id) { mutableStateOf(playlist.subscribed) }
    var showManage by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // 自动加载更多（1.0.14，对齐 iOS footer onAppear）：记下已自动
    // 触发过的已加载数，同一页数只自动触发一次——加载失败/去重后
    // 数量没涨时不连环重试，靠底部按钮手动兜底。remember 无条件前置。
    var autoLoadAttemptedFor by remember(playlist.id) { mutableIntStateOf(-1) }
    // 二级页单滚动（1.0.13）：整页只有一个 LazyColumn，大歌单
    // （如红心数千首）只组合可见行；按钮行横滚是横向，不算嵌套纵滚。
    LazyColumn(Modifier.fillMaxSize()) {
      item(key = "playlist-head-${playlist.id}") {
        Column {
        Row(
            Modifier.padding(start = 16.dp, end = 20.dp).statusBarsPadding().padding(top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(onClick = onBack, sizeDp = 44) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Tx.iconBar))
            }
            Spacer(Modifier.weight(1f))
            if (playlist.mine && !playlist.isLiked) {
                Text("管理", fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.pressClickable { showManage = true }.padding(8.dp))
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row {
                CoverImage(playlist.cover, 112.dp, radius = Tx.radiusCard)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(playlist.name, fontSize = 24.sp, lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold, maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        listOfNotNull(
                            "${if (total > 0) total else playlist.trackCount} 首",
                            // 歌单总时长（1.0.20）：已加载曲目累加，
                            // 未加载完/有时长未知标「约」，不冒充全量
                            fmtQueueDuration(
                                tracks.sumOf { it.durationSec.coerceAtLeast(0).toLong() },
                                approx = tracks.any { it.durationSec <= 0 } ||
                                    (total > 0 && tracks.size < total),
                            ).takeIf { it.isNotEmpty() },
                            playlist.playCount.takeIf { it > 0 }?.let { "${fmtCount(it)} 播放" },
                            playlist.creator.takeIf { it.isNotEmpty() },
                        ).joinToString(" · "),
                        fontSize = 13.sp, lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (playlist.description.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(playlist.description, fontSize = 13.sp, lineHeight = 18.sp,
                            maxLines = 3, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PillButton("播放全部", Icons.Filled.PlayArrow, filled = true) {
                    tracks.firstOrNull { it.playable }?.let { onPlay(tracks, it) }
                }
                PillButton("随机", Icons.Filled.Shuffle, filled = false) { onShuffle(tracks) }
                if (playlist.isLiked) {
                    PillButton("心动模式", Icons.Filled.Favorite, filled = false,
                        onClick = onIntelligence)
                }
                if (!playlist.mine && profile != null) {
                    PillButton(
                        if (subscribed) "已收藏" else "收藏歌单",
                        if (subscribed) Icons.Filled.Check else Icons.Filled.Add,
                        filled = false,
                    ) {
                        scope.launch {
                            try {
                                onToast(Api.playlistSubscribe(playlist.id, !subscribed))
                                subscribed = !subscribed
                                onRefresh()
                            } catch (e: Exception) { onToast(e.message ?: "操作失败") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                placeholder = { Text("在歌单里搜歌名 / 歌手") },
                singleLine = true, shape = RoundedCornerShape(Tx.radiusCard),
                colors = txTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchIn(q) }),
                trailingIcon = {
                    if (q.isNotEmpty()) {
                        TxIconButton(onClick = { q = ""; onSearchIn("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "清空")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (query.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("「$query」共 ${tracks.size} 首", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
      }
        when {
            loading && tracks.isEmpty() -> item(key = "playlist-loading") {
                Box(Modifier.fillMaxWidth().padding(top = 40.dp), Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            tracks.isEmpty() -> item(key = "playlist-empty") {
                Text(
                    if (query.isNotEmpty()) "歌单里没有匹配的歌" else "这个歌单是空的",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                )
            }
            else -> {
                itemsIndexed(tracks, key = { i, tr -> "playlist-${playlist.id}-$i-${tr.key}" }) { trackIndex, tr ->
                    Column {
                        TrackRow(
                            track = tr, index = trackIndex,
                            isCurrent = playback.current?.key == tr.key,
                            hearted = hearted(tr),
                            onPlay = { onPlay(tracks, tr) },
                            onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                        )
                    }
                }
                if (query.isEmpty() && tracks.size < total) {
                    item(key = "playlist-more") {
                        // footer 滑入组合区即自动加载（搜索过滤态此
                        // footer 不存在、已加载完不出现、loading 中
                        // 不重复触发；loadMorePlaylist 内另有同款守卫）
                        LaunchedEffect(loading, tracks.size) {
                            if (!loading && autoLoadAttemptedFor != tracks.size) {
                                autoLoadAttemptedFor = tracks.size
                                onLoadMore()
                            }
                        }
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (loading) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "加载中…（已加载 ${tracks.size} / $total）",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                // 自动加载的兜底：自动触发失败/数量未涨时手动重试
                                PillButton(
                                    "继续加载更多（已加载 ${tracks.size} / $total）",
                                    filled = false, enabled = true, onClick = onLoadMore,
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "playlist-bottom") { Spacer(Modifier.height(28.dp)) }
    }
    if (showManage) {
        ManagePlaylistDialog(
            playlist = playlist,
            onDismiss = { showManage = false },
            onToast = onToast, onRefresh = onRefresh, onBack = onBack,
        )
    }
}

@Composable
private fun ManagePlaylistDialog(
    playlist: PlaylistInfo,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf(playlist.name) }
    var desc by remember { mutableStateOf(playlist.description) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("管理歌单") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("歌单名") }, singleLine = true,
                    shape = RoundedCornerShape(Tx.radiusCard), modifier = Modifier.fillMaxWidth(),
                    colors = txTextFieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = desc, onValueChange = { desc = it },
                    label = { Text("简介") }, shape = RoundedCornerShape(Tx.radiusCard),
                    modifier = Modifier.fillMaxWidth(), colors = txTextFieldColors(),
                )
                Spacer(Modifier.height(16.dp))
                if (!confirmDelete) {
                    Text("删除歌单", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.pressClickable { confirmDelete = true }.padding(6.dp))
                } else {
                    Text("确定删除「${playlist.name}」？删了就找不回来了。",
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        TxTextButton("再想想", primary = false) { confirmDelete = false }
                        TxTextButton("确定删除", enabled = !busy) {
                            busy = true
                            scope.launch {
                                try {
                                    onToast(Api.playlistDelete(playlist.id))
                                    onRefresh(); onDismiss(); onBack()
                                } catch (e: Exception) {
                                    onToast(e.message ?: "删除失败")
                                } finally { busy = false }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TxTextButton(
                if (busy) "保存中…" else "保存",
                enabled = !busy && name.isNotBlank(),
            ) {
                busy = true
                scope.launch {
                    try {
                        onToast(Api.playlistRename(playlist.id, name.trim(), desc.trim()))
                        onRefresh(); onDismiss()
                    } catch (e: Exception) {
                        onToast(e.message ?: "保存失败")
                    } finally { busy = false }
                }
            }
        },
        dismissButton = { TxTextButton("取消", primary = false) { onDismiss() } },
    )
}


// ---------------- 我的收藏 + 离线/本地 ----------------

/** 收藏页标题（1.0.9 通用化，不写死任何人名字）：未登录先引导登录，
 * 登录后用账号昵称，拿不到昵称用「我的收藏」。 */
private fun collectionTitle(profile: Profile?): String = when {
    profile == null -> "你好，请先登录"
    profile.nickname.isNotBlank() -> "${profile.nickname}的收藏"
    else -> "我的收藏"
}

@Composable
private fun FavoritesScreen(
    profile: Profile?,
    playlists: List<PlaylistInfo>,
    collectionTracks: List<Track>,
    entries: List<Downloads.Entry>,
    localTracks: List<Track>,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onLogin: () -> Unit,
    onAvatar: () -> Unit,
    onOpenLiked: () -> Unit,
    onDaily: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onDelete: (Downloads.Entry) -> Unit,
    onLocalTracks: (List<Track>) -> Unit,
    onToast: (String) -> Unit,
) {
    val liked = playlists.firstOrNull { it.isLiked }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopSafeSpacer()
        PageHeader(
            collectionTitle(profile),
            // 显式两行自然断行（1.0.10）：此前一整句在雪花标前硬折，
            // 尾巴「赖登录」孤行；两行都短于标题列宽，不贴右上角标。
            // 本地收藏带总时长（1.0.23），未知时长标「约」，与最近/下载口径一致
            run {
                val dur = fmtQueueDuration(
                    collectionTracks.sumOf { it.durationSec.coerceAtLeast(0).toLong() },
                    approx = collectionTracks.any { it.durationSec <= 0 },
                ).let { if (it.isEmpty()) "" else " · $it" }
                if (profile == null)
                    "登录后同步红心和歌单\n本地收藏 ${collectionTracks.size} 首$dur"
                else "本地收藏 ${collectionTracks.size} 首$dur\n存在这台手机里，不依赖登录"
            },
            profile?.avatar ?: "", onAvatar,
        )
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EntryCard(
                    title = "我喜欢的音乐",
                    sub = when {
                        profile == null -> "登录同步红心"
                        liked != null -> "${liked.trackCount} 首红心"
                        else -> "同步中…"
                    },
                    cover = liked?.cover ?: "",
                    heartTile = liked?.cover.isNullOrEmpty(),
                    modifier = Modifier.weight(1f),
                ) { if (profile == null) onLogin() else onOpenLiked() }
                EntryCard(
                    title = "每日推荐", sub = "今天的歌单", cover = "",
                    heartTile = false, modifier = Modifier.weight(1f), onClick = onDaily,
                )
            }
            if (collectionTracks.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("播放全部", Icons.Filled.PlayArrow, filled = true) {
                        collectionTracks.firstOrNull { it.playable }
                            ?.let { onPlay(collectionTracks, it) }
                    }
                    PillButton("随机", Icons.Filled.Shuffle, filled = false) {
                        onShuffle(collectionTracks)
                    }
                }
            } else {
                Spacer(Modifier.height(28.dp))
                Text("还没有收藏，搜到喜欢的歌点菜单加进来",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        collectionTracks.forEachIndexed { i, tr ->
            TrackRow(
                track = tr, index = i,
                isCurrent = playback.current?.key == tr.key,
                hearted = hearted(tr),
                onPlay = { onPlay(collectionTracks, tr) },
                onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
            )
        }
        Spacer(Modifier.height(12.dp))
        DownloadsScreen(
            entries = entries, localTracks = localTracks, playback = playback,
            onPlay = onPlay, onDelete = onDelete,
            onLocalTracks = onLocalTracks, onToast = onToast,
        )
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
    Column(Modifier.fillMaxWidth()) {
        run {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("离线下载", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (entries.isEmpty()) "没网也能听"
                        else "${entries.size} 首 · ${fmtSize(entries.sumOf { it.sizeBytes })}" +
                            fmtQueueDuration(
                                entries.sumOf { it.track.durationSec.coerceAtLeast(0).toLong() },
                                approx = entries.any { it.track.durationSec <= 0 },
                            ).let { if (it.isEmpty()) "" else " · $it" },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (entries.isNotEmpty()) {
                    PillButton("播放全部下载", Icons.Filled.PlayArrow, filled = true) {
                        downloadedTracks.firstOrNull()?.let { onPlay(downloadedTracks, it) }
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
        entries.forEach { entry ->
            val track = entry.track.copy(cover = entry.coverFile.ifEmpty { entry.track.cover })
            Box {
                TrackRow(
                    track = track,
                    isCurrent = playback.current?.key == track.key,
                    hideMeta = true,
                    // 给叠加的大小+删除钮留位，长歌名不再伸到按钮底下
                    endReserve = 88.dp,
                    onPlay = { onPlay(downloadedTracks, track) },
                )
                Row(
                    Modifier.align(Alignment.CenterEnd).padding(end = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        fmtSize(entry.sizeBytes), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TxIconButton(onClick = { onDelete(entry) }, modifier = Modifier.size(Tx.touchSmall)) {
                        Icon(
                            Icons.Filled.Delete, contentDescription = "删除下载",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(Tx.iconBtn),
                        )
                    }
                }
            }
        }
        run {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(26.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("本地音乐", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (localTracks.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${localTracks.size} 首" + fmtQueueDuration(
                                localTracks.sumOf { it.durationSec.coerceAtLeast(0).toLong() },
                                approx = localTracks.any { it.durationSec <= 0 },
                            ).let { if (it.isEmpty()) "" else " · $it" },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("导入文件", Icons.Filled.FolderOpen, filled = false) {
                        picker.launch(arrayOf("audio/*"))
                    }
                    PillButton("扫描手机音乐", filled = false) {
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
                    }
                }
                if (localTracks.isEmpty()) {
                    Text(
                        "选择 mp3 / m4a / flac 等音频文件，或扫描媒体库。文件只在本机播放，不上传。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        localTracks.forEach { track ->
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

// ---------------- 个人主页「我的」（1.0.13） ----------------

/**
 * 底部 Tab 第五格「我的」：头像/昵称/Lv/签名与累计听歌、红心、
 * 歌单数、关注、粉丝全部走真实接口（user/detail + 已同步歌单/
 * 红心），我的歌单、最近播放、听歌排行 Top5 在同一页；
 * 设置收进本页入口（二级页）。文案不写死任何人名字。
 * 单滚动容器：整页一个 LazyColumn，内层不再套滚动。
 */
@Composable
private fun ProfileScreen(
    profile: Profile?,
    playlists: List<PlaylistInfo>,
    likedCount: Int,
    localRecent: List<Track>,
    accountLoading: Boolean,
    playback: PlaybackUiState,
    hearted: (Track) -> Boolean,
    onLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onSnowRadio: () -> Unit = {},
    onMood: () -> Unit = {},
    onReport: () -> Unit = {},
    onAnnual: () -> Unit = {},
    onImportExport: () -> Unit = {},
    onOpenPlaylist: (PlaylistInfo) -> Unit,
    onGoPlaylists: () -> Unit,
    onRecent: () -> Unit,
    onRank: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onHeart: (Track) -> Unit,
    onMenu: (Track) -> Unit,
) {
    // remember/effect 无条件前置（1.0.12 闪退教训：分支翻转不改槽位结构）
    var stats by remember { mutableStateOf<Api.UserStats?>(null) }
    var statsLoading by remember { mutableStateOf(false) }
    var rankTop by remember { mutableStateOf<List<Track>>(emptyList()) }
    var accountRecent by remember { mutableStateOf<List<Track>>(emptyList()) }
    LaunchedEffect(profile?.userId) {
        val p = profile
        if (p == null) {
            stats = null; rankTop = emptyList(); accountRecent = emptyList()
            statsLoading = false
        } else {
            statsLoading = true
            stats = try { Api.fetchUserStats(p.userId) } catch (e: Exception) { null }
            rankTop = try {
                Api.fetchPlayRecord(p.userId, weekly = true).take(5)
            } catch (e: Exception) { emptyList() }
            accountRecent = try {
                Api.fetchRecentSongs(10)
            } catch (e: Exception) { emptyList() }
            statsLoading = false
        }
    }
    val recent = accountRecent.ifEmpty { localRecent }.take(5)
    val nickname = stats?.nickname?.takeIf { it.isNotBlank() }
        ?: profile?.nickname?.takeIf { it.isNotBlank() } ?: ""
    val avatar = stats?.avatar?.takeIf { it.isNotEmpty() } ?: profile?.avatar ?: ""
    // 歌单数：已同步列表优先（与歌单页一致），没同步完用 detail 的真实计数
    val playlistCount = if (playlists.isNotEmpty()) playlists.size
        else stats?.playlistCount ?: 0

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "profile-header") {
            Column {
                TopSafeSpacer()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "我的", fontSize = 28.sp, lineHeight = 33.6.sp,
                        fontWeight = FontWeight(750), maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    CircleButton(onClick = onOpenSettings, sizeDp = 44) {
                        Icon(Icons.Filled.Settings, contentDescription = "设置",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(Tx.iconBar))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        if (profile == null) {
            item(key = "profile-login") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    SettingsCard {
                        Column(
                            Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AvatarCircle("", sizeDp = 72)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "你好，请先登录", fontSize = 19.sp, lineHeight = 25.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "扫码登录后，这里会显示你的头像、等级、听歌统计、歌单和排行；不登录也能免费搜歌播放。",
                                fontSize = 13.sp, lineHeight = 19.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(16.dp))
                            PillButton("扫码登录", Icons.Filled.QrCodeScanner,
                                filled = true, onClick = onLogin)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    SettingsCard {
                        ProfileEntryRow("雪夜电台", "本地收藏与最近混播", onSnowRadio)
                        SettingsDivider()
                        ProfileEntryRow("心情选歌", "选个心情，搜歌成单开播", onMood)
                        SettingsDivider()
                        ProfileEntryRow("听歌报告", "常听歌手、来源与听歌足迹", onReport)
                        SettingsDivider()
                        ProfileEntryRow("年度报告", "听歌时长、Top 歌曲歌手与分享海报", onAnnual)
                        SettingsDivider()
                        ProfileEntryRow("歌单导入导出", "分享歌单，粘贴文本导入", onImportExport)
                        SettingsDivider()
                        ProfileEntryRow("设置", "音乐源、音质、外观与关于", onOpenSettings)
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }
        } else {
            item(key = "profile-card") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    SettingsCard {
                        Column(Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AvatarCircle(avatar, sizeDp = 72)
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            nickname.ifEmpty { "已登录用户" },
                                            fontSize = 20.sp, lineHeight = 26.sp,
                                            fontWeight = FontWeight.Bold, maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        stats?.level?.takeIf { it > 0 }?.let { lv ->
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "Lv.$lv",
                                                fontSize = 11.sp, lineHeight = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clip(Tx.pillShape)
                                                    .background(txAccentSoft())
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        when {
                                            statsLoading && stats == null -> "正在同步你的资料…"
                                            !stats?.signature.isNullOrBlank() -> stats!!.signature
                                            else -> "这个人还没有写签名"
                                        },
                                        fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            Row(Modifier.fillMaxWidth()) {
                                ProfileStat(
                                    stats?.listenSongs?.let { fmtCount(it.toLong()) } ?: "—",
                                    "累计听歌", Modifier.weight(1f),
                                )
                                ProfileStat(fmtCount(likedCount.toLong()), "红心收藏",
                                    Modifier.weight(1f))
                                ProfileStat(fmtCount(playlistCount.toLong()), "歌单",
                                    Modifier.weight(1f))
                                ProfileStat(
                                    stats?.follows?.let { fmtCount(it.toLong()) } ?: "—",
                                    "关注", Modifier.weight(1f),
                                )
                                ProfileStat(
                                    stats?.followeds?.let { fmtCount(it.toLong()) } ?: "—",
                                    "粉丝", Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    SettingsCard {
                        ProfileEntryRow(
                            "我的歌单",
                            if (accountLoading && playlists.isEmpty()) "正在同步…"
                            else "共 $playlistCount 个歌单",
                            onGoPlaylists,
                        )
                        SettingsDivider()
                        ProfileEntryRow("最近播放", "账号里最近听过的歌", onRecent)
                        SettingsDivider()
                        ProfileEntryRow("听歌排行", "你最常听的歌", onRank)
                        SettingsDivider()
                        ProfileEntryRow("雪夜电台", "本地收藏与最近混播", onSnowRadio)
                        SettingsDivider()
                        ProfileEntryRow("心情选歌", "选个心情，搜歌成单开播", onMood)
                        SettingsDivider()
                        ProfileEntryRow("听歌报告", "常听歌手、来源与听歌足迹", onReport)
                        SettingsDivider()
                        ProfileEntryRow("年度报告", "听歌时长、Top 歌曲歌手与分享海报", onAnnual)
                        SettingsDivider()
                        ProfileEntryRow("歌单导入导出", "分享歌单，粘贴文本导入", onImportExport)
                        SettingsDivider()
                        ProfileEntryRow("设置", "音乐源、音质、外观与关于", onOpenSettings)
                    }
                }
            }
            if (playlists.isNotEmpty()) {
                item(key = "profile-playlists-head") {
                    Column {
                        Spacer(Modifier.height(28.dp))
                        SectionHeader(
                            "我的歌单", action = "查看全部",
                            modifier = Modifier.padding(horizontal = 20.dp),
                            onAction = onGoPlaylists,
                        )
                    }
                }
                item(key = "profile-playlists-grid") {
                    PlaylistGrid(
                        items = playlists.take(6).map {
                            GridItem(it.id, it.name, it.cover,
                                listOfNotNull(
                                    "${it.trackCount} 首",
                                    it.playCount.takeIf { c -> c > 0 }
                                        ?.let { c -> "${fmtCount(c)} 播放" },
                                ).joinToString(" · "))
                        },
                        onOpen = { id ->
                            playlists.firstOrNull { it.id == id }?.let { onOpenPlaylist(it) }
                        },
                    )
                }
            }
            item(key = "profile-recent-head") {
                Column {
                    Spacer(Modifier.height(28.dp))
                    SectionHeader(
                        "最近播放", action = "查看全部",
                        modifier = Modifier.padding(horizontal = 20.dp),
                        onAction = onRecent,
                    )
                    if (recent.isEmpty()) {
                        Text(
                            "还没有播放记录，点一首歌开始听",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
            itemsIndexed(recent, key = { i, tr -> "recent-$i-${tr.key}" }) { _, tr ->
                Column {
                    TrackRow(
                        track = tr,
                        isCurrent = playback.current?.key == tr.key,
                        hearted = hearted(tr),
                        onPlay = { onPlay(recent, tr) },
                        onHeart = { onHeart(tr) }, onMenu = { onMenu(tr) },
                    )
                }
            }
            item(key = "profile-rank-head") {
                Column {
                    Spacer(Modifier.height(28.dp))
                    SectionHeader(
                        "听歌排行 Top 5", action = "查看全部",
                        modifier = Modifier.padding(horizontal = 20.dp),
                        onAction = onRank,
                    )
                    if (rankTop.isEmpty()) {
                        Text(
                            if (statsLoading) "正在同步听歌排行…"
                            else "这段时间还没有听歌排行",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
            itemsIndexed(rankTop, key = { i, tr -> "rank-$i-${tr.key}" }) { rankIndex, tr ->
                Column {
                    TrackRow(
                        track = tr, index = rankIndex,
                        isCurrent = playback.current?.key == tr.key,
                        hearted = hearted(tr), showPlayCount = true,
                        onPlay = { onPlay(rankTop, tr) },
                        onMenu = { onMenu(tr) },
                    )
                }
            }
            item(key = "profile-bottom") { Spacer(Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun ProfileStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value, fontSize = 17.sp, lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProfileEntryRow(title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .pressRowClickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface)
            if (sub.isNotEmpty()) {
                Text(sub, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------- 设置（空间版分区） ----------------

@Composable
private fun SettingsScreen(
    profile: Profile?,
    darkTheme: Boolean?,
    snow: Boolean,
    vinyl: Boolean,
    glow: Boolean,
    lockLyrics: Boolean,
    enabledSources: List<Source>,
    br: Int,
    downloadCount: Int,
    downloadSize: Long,
    onThemeChange: (Boolean?) -> Unit,
    onSnowChange: (Boolean) -> Unit,
    onVinylChange: (Boolean) -> Unit,
    onGlowChange: (Boolean) -> Unit,
    onLockLyricsChange: (Boolean) -> Unit,
    onSourcesChange: (List<Source>) -> Unit,
    onBrChange: (Int) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenDownloads: () -> Unit,
    fx: Boolean = true,
    onFxChange: (Boolean) -> Unit = {},
    eqStatus: String = "",
    onOpenReport: () -> Unit = {},
    onOpenAnnual: () -> Unit = {},
    onOpenImportExport: () -> Unit = {},
    onToast: (String) -> Unit,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    // 版本号读包内 versionName（1.0.18 起），不再写死防过期
    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    var stats by remember { mutableStateOf<Api.UserStats?>(null) }
    // 1.0.16：均衡器选中态 / 大字歌词（本地镜像，remember 无条件前置）
    var eqSelected by remember { mutableStateOf(Store.eqPreset) }
    var bigLyrics by remember { mutableStateOf(Store.bigLyrics) }
    LaunchedEffect(profile?.userId) {
        stats = profile?.let {
            try { Api.fetchUserStats(it.userId) } catch (e: Exception) { null }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // 设置是「我的」下的二级页（1.0.13）：返回钮 + 标题，单滚动容器
        Row(
            Modifier.padding(start = 16.dp, end = 20.dp).statusBarsPadding().padding(top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(onClick = onBack, sizeDp = 44) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Tx.iconBar))
            }
            Spacer(Modifier.width(12.dp))
            Text("设置", fontSize = 28.sp, lineHeight = 33.6.sp,
                fontWeight = FontWeight(750), maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(20.dp))
            SettingsSection("账号")
            SettingsCard {
                if (profile != null) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarCircle(profile.avatar, sizeDp = 56)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(profile.nickname, fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface)
                            stats?.let { s ->
                                Text(
                                    "Lv.${s.level} · 听歌 ${s.listenSongs} 首 · 关注 ${s.follows} · 粉丝 ${s.followeds}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (s.signature.isNotBlank()) {
                                    Text(s.signature, fontSize = 12.sp, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("退出登录", fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.pressClickable { onLogout() }.padding(8.dp))
                    }
                } else {
                    Column(Modifier.padding(16.dp)) {
                        Text("还没登录", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "扫码登录后同步歌单、红心和每日推荐；VIP 按你的账号权限。不登录也能免费搜歌播放。",
                            fontSize = 13.sp, lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        PillButton("扫码登录", Icons.Filled.QrCodeScanner, filled = true,
                            onClick = onLogin)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            SettingsSection("音乐源")
            SettingsCard {
                val desc = mapOf(
                    Source.NETEASE to "歌单、红心、每日推荐都在这里",
                    Source.QQ to "搜歌和歌词；播放地址由手机直连取",
                    Source.BILIBILI to "视频音轨，翻唱/现场/游戏 BGM",
                    Source.KUGOU to "搜歌、播放、歌词；付费歌如实标灰",
                    Source.KUWO to "搜歌、播放；暂无歌词",
                    Source.MIGU to "搜歌、播放、歌词；部分歌需登录/VIP，境外网络可能搜空",
                    Source.BODIAN to "波点音乐：搜歌、播放、歌词；会员歌只给试听片段并标注",
                    Source.QISHUI to "汽水音乐：搜歌、播放、歌词；会员歌只给试听片段并标注",
                    Source.APPLE to "Apple Music：官方 30 秒试听（台区曲库），完整版需订阅",
                    Source.YTMUSIC to "YouTube Music 搜歌；未登录播放常被登录验证拦下，标灰如实说明",
                )
                Source.entries.filter { it != Source.LOCAL }.forEachIndexed { i, src ->
                    if (i > 0) SettingsDivider()
                    SwitchRow(
                        title = src.label, sub = desc[src] ?: "",
                        checked = src in enabledSources,
                    ) { on ->
                        val next = if (on) {
                            Source.entries.filter { it != Source.LOCAL && (it in enabledSources || it == src) }
                        } else enabledSources - src
                        if (next.isEmpty()) onToast("至少留一个音乐源")
                        else onSourcesChange(next)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            SettingsSection("播放音质")
            SettingsCard {
                val options = listOf(
                    128000 to "标准 128k", 192000 to "较高 192k",
                    320000 to "极高 320k", 999000 to "无损（账号支持时）",
                )
                options.forEachIndexed { i, (value, label) ->
                    if (i > 0) SettingsDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .pressRowClickable { onBrChange(value) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f))
                        if (br == value) {
                            Icon(Icons.Filled.Check, contentDescription = "已选",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(Tx.iconBtn))
                        }
                    }
                }
            }
            Text("实际音质以账号权限为准，下一首歌生效。", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp))

            Spacer(Modifier.height(24.dp))
            SettingsSection("均衡器")
            SettingsCard {
                Column(Modifier.padding(16.dp)) {
                    EqPresetChips(
                        selectedId = eqSelected,
                        status = eqStatus,
                    ) { preset ->
                        eqSelected = preset.id
                        Store.eqPreset = preset.id
                        PlayerController.setEqPreset(preset.id)
                        onToast("均衡器：${preset.label}")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            SettingsSection("后台播放")
            SettingsCard {
                Column(Modifier.padding(16.dp)) {
                    Text("锁屏和切到后台都能继续播", fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "播放时通知栏和锁屏会显示封面与控制按钮；系统省电策略太激进时，把听雪加入电池优化白名单更稳。",
                        fontSize = 13.sp, lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SettingsDivider()
                SwitchRow("锁屏显示歌词", "通知栏和锁屏副行逐行显示当前歌词",
                    lockLyrics, onLockLyricsChange)
            }

            Spacer(Modifier.height(24.dp))
            SettingsSection("氛围")
            SettingsCard {
                SwitchRow("飘雪与暖光", "细雪飘落，带一点圣诞彩灯的暖光", snow, onSnowChange)
                SettingsDivider()
                SwitchRow("黑胶唱片", "播放页封面变唱片，播放时转动、暂停停下", vinyl, onVinylChange)
                SettingsDivider()
                SwitchRow("封面光晕", "封面呼吸光晕，背景氛围缓慢流动", glow, onGlowChange)
                SettingsDivider()
                SwitchRow(
                    "炫彩特效",
                    "封面取色流动背景、频谱律动条、歌词页粒子飘雪、节日彩蛋（低帧不卡）",
                    fx, onFxChange,
                )
                SettingsDivider()
                SwitchRow("大字歌词", "播放页歌词字号放大，离远也看得清", bigLyrics) {
                    bigLyrics = it; Store.bigLyrics = it
                }
            }

            Spacer(Modifier.height(24.dp))
            SettingsSection("外观")
            SettingsCard {
                Column(Modifier.padding(16.dp)) {
                    Segmented(
                        options = listOf("跟随系统", "深色", "浅色"),
                        selected = when (darkTheme) { null -> 0; true -> 1; false -> 2 },
                    ) { i -> onThemeChange(when (i) { 0 -> null; 1 -> true; else -> false }) }
                }
                SettingsDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .pressRowClickable { onOpenDownloads() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("本地音乐与离线下载", fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            if (downloadCount > 0) "已下载 $downloadCount 首 · ${fmtSize(downloadSize)}"
                            else "手机里的歌和下载的歌都在收藏页",
                            fontSize = 12.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(24.dp))
            SettingsSection("我的数据")
            SettingsCard {
                ProfileEntryRow("听歌报告", "常听歌手、来源分布与听歌足迹", onOpenReport)
                SettingsDivider()
                ProfileEntryRow("年度报告", "听歌时长、Top 歌曲歌手与分享海报", onOpenAnnual)
                SettingsDivider()
                ProfileEntryRow("歌单导入导出", "导出 JSON/TXT 分享，粘贴文本导入", onOpenImportExport)
            }

            Spacer(Modifier.height(24.dp))
            SettingsSection("关于")
            SettingsCard {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SnowflakeMark(Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("听雪 $appVersion".trim(), fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("只播公开与账号有权播放的内容，不解锁 VIP",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val uriHandler = LocalUriHandler.current
                    Row(
                        Modifier.fillMaxWidth().pressRowClickable {
                            uriHandler.openUri("https://www.coolapk.com/u/33918763")
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("反馈联系慕容（酷安）", fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("有问题或建议，去酷安找慕容反馈",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "关于官方 CLI：网易云官方命令行工具面向桌面端，手机版直接用账号接口同步歌单与红心，不需要额外配置。",
                        fontSize = 12.sp, lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "听 雪", fontSize = 13.sp, letterSpacing = 6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SettingsSection(title: String) {
    Text(
        title, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        // 1.0.9：原先 shadow 叠了两层 + 1.dp 描边，边缘一圈深灰（用户圈出）；
        // 现只留一层柔影、白卡浮浅底，照空间版 glass-card 观感。
        Modifier.fillMaxWidth()
            .shadow(
                if (txDark()) Tx.shadowCardDark else Tx.shadowCardLight,
                RoundedCornerShape(Tx.radiusLarge), clip = false,
            )
            .clip(RoundedCornerShape(Tx.radiusLarge))
            .background(MaterialTheme.colorScheme.surface)
    ) { content() }
}

@Composable
private fun SettingsDivider() {
    Box(
        Modifier.fillMaxWidth().padding(start = 16.dp).height(0.5.dp)
            .background(txHairline())
    )
}

@Composable
private fun SwitchRow(
    title: String,
    sub: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            if (sub.isNotEmpty()) {
                // 窄屏/大字体下允许两行完整显示，不再单行截断（1.0.10）
                Text(sub, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        TxSwitch(checked = checked, onCheckedChange = onChange)
    }
}

// ---------------- 扫码登录（空间版状态文案） ----------------

@Composable
private fun LoginDialog(onDismiss: () -> Unit, onSuccess: (Profile) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var key by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("正在生成二维码…") }
    var checking by remember { mutableStateOf(false) }

    suspend fun newQr() {
        status = "正在生成二维码…"
        try {
            key = Api.qrUnikey()
            status = "等待扫码…"
        } catch (e: Exception) {
            status = e.message ?: "二维码生成失败，稍后再试"
        }
    }

    suspend fun checkOnce(): Boolean {
        if (key.isEmpty() || checking) return false
        checking = true
        try {
            val r = Api.qrCheck(key)
            when (r.code) {
                800 -> { status = "二维码已过期，正在自动刷新…"; newQr() }
                801 -> status = "等待扫码…"
                802 -> status = "已扫码，在手机上点确认登录"
                803 -> {
                    // 先存完整凭证，再取资料；资料没取到也保留登录态懒解析
                    Store.saveSession(r.cookie, r.profile)
                    status = "登录成功，正在同步你的歌单…"
                    val p = r.profile ?: try { Api.fetchProfile() } catch (e: Exception) { null }
                    if (p != null) {
                        Store.saveSession(r.cookie, p)
                        onSuccess(p)
                    } else {
                        status = "登录成功，正在同步你的歌单…"
                    }
                    return true
                }
                805 -> {
                    status = "手机已授权，但没拿到登录凭证，请刷新二维码重新扫一次"
                    newQr()
                }
                else -> status = r.message.ifEmpty { "等待扫码…" }
            }
        } catch (e: Exception) {
            status = e.message ?: "网络不稳，稍后再试"
        } finally { checking = false }
        return false
    }

    LaunchedEffect(Unit) {
        newQr()
        while (true) {
            delay(2000)
            if (checkOnce()) break
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Tx.radiusLarge),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("扫码登录网易云") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "用网易云音乐 App 扫码，登录态只存在这台手机里。",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(Tx.radiusLarge))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp)
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(Tx.radiusCard))
                            .background(Color.White).padding(12.dp)
                    ) {
                        if (key.isNotEmpty()) {
                            val bmp = remember(key) {
                                qrBitmap("https://music.163.com/login?codekey=$key", 220)
                            }
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "登录二维码",
                                modifier = Modifier.size(220.dp),
                            )
                        } else {
                            Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(status, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(16.dp))
                PillButton("我已授权，检查状态", filled = true) {
                    scope.launch { checkOnce() }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("刷新二维码", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.pressClickable { scope.launch { newQr() } }
                            .padding(6.dp))
                    Text("复制登录链接", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.pressClickable {
                            val cm = context.getSystemService(
                                android.content.Context.CLIPBOARD_SERVICE
                            ) as android.content.ClipboardManager
                            cm.setPrimaryClip(
                                android.content.ClipData.newPlainText(
                                    "听雪登录",
                                    "https://music.163.com/login?codekey=$key",
                                )
                            )
                        }.padding(6.dp))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TxTextButton("取消", primary = false) { onDismiss() }
        },
    )
}

private fun qrBitmap(content: String, sizePx: Int): android.graphics.Bitmap {
    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
        content, com.google.zxing.BarcodeFormat.QR_CODE, sizePx, sizePx,
    )
    val bmp = android.graphics.Bitmap.createBitmap(
        sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888,
    )
    for (x in 0 until sizePx) for (y in 0 until sizePx) {
        bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK
            else android.graphics.Color.WHITE)
    }
    return bmp
}
