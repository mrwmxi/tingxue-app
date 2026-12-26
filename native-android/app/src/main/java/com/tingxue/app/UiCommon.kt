package com.tingxue.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random


// ---------------- 统一设计系统（令牌见 Theme.kt Tx） ----------------

/** 当前是否深色（与 theme.css data-theme 对应）。 */
@Composable
fun txDark(): Boolean = MaterialTheme.colorScheme.background == InkBg

/** 残留描边色（1.0.9 已降到 alpha≈.05，见 Theme.kt 注）；卡片类不用描边。 */
@Composable
fun txBorder(): Color = MaterialTheme.colorScheme.outline

/** hairline 分隔线色（1.0.9 alpha≈.04，配 0.5.dp 线宽）。 */
@Composable
fun txHairline(): Color = MaterialTheme.colorScheme.outlineVariant

/** --fill（深白 .075 / 浅墨 .055）：ghost 按钮与徽章底。 */
@Composable
fun txFill(): Color =
    if (txDark()) Color.White.copy(alpha = 0.075f) else InkLight.copy(alpha = 0.055f)

/** --hover（深白 .055 / 浅墨 .045）：行按压底色。 */
@Composable
fun txHover(): Color =
    if (txDark()) Color.White.copy(alpha = 0.055f) else InkLight.copy(alpha = 0.045f)

/** --accent-soft（深 .15 / 浅 .10）：选中态底。 */
@Composable
fun txAccentSoft(): Color =
    MaterialTheme.colorScheme.primary.copy(alpha = if (txDark()) 0.15f else 0.10f)

/**
 * 空间版 .press：按压缩放（默认 0.95）+ 弹性回弹
 * （cubic-bezier(.34,1.56,.64,1) ≈ spring damping .55），无 Material 水波纹。
 */
@Composable
fun Modifier.pressClickable(
    enabled: Boolean = true,
    scale: Float = 0.95f,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed && enabled) scale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "press",
    )
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled) { onClick() }
}

/** 空间版 .press-row：整行按压只变底色（--hover），不缩放。 */
@Composable
fun Modifier.pressRowClickable(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = if (pressed && enabled) txHover() else Color.Transparent
    return this
        .background(bg)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled) { onClick() }
}

/**
 * 统一胶囊按钮（空间版 glow-btn / ghost-btn）：
 * filled=玫红实底 + 玫红辉光影；ghost=fill 底 + 极淡描边（0.5.dp）。
 * 高 44（small=40），左右内边距 20/16，图标 20，字 15 SemiBold，
 * 按压 .press 缩放，禁用透明度 .35（照空间版 disabled:opacity-35）。
 */
@Composable
fun PillButton(
    label: String,
    icon: ImageVector? = null,
    filled: Boolean,
    enabled: Boolean = true,
    small: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .height(if (small) Tx.buttonHSmall else Tx.buttonH)
            .alpha(if (enabled) 1f else 0.35f)
            .then(
                if (filled) Modifier.shadow(
                    Tx.shadowGlow, Tx.pillShape, clip = false,
                    ambientColor = accent.copy(alpha = 0.35f),
                    spotColor = accent.copy(alpha = 0.45f),
                ) else Modifier
            )
            .clip(Tx.pillShape)
            .background(if (filled) accent else txFill())
            .then(if (filled) Modifier else Modifier.border(0.5.dp, txBorder(), Tx.pillShape))
            .pressClickable(enabled = enabled) { onClick() }
            .padding(horizontal = if (small) 16.dp else 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    icon, contentDescription = null,
                    tint = if (filled) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(Tx.iconBtn),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (filled) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** 统一文字按钮（弹窗/行内动作）：高 40，字 15 SemiBold，玫红=主动作、dim=取消类。 */
@Composable
fun TxTextButton(
    label: String,
    primary: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(Tx.buttonHSmall)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(Tx.pillShape)
            .pressClickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (primary) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 开关（1.0.9 自绘，替 Material3 Switch）：空间版 App.tsx 是
 * h-8 w-[52px]（52×32）、滑块 24、开 bg-[var(--accent)]、关 bg-[var(--fill)]；
 * M3 默认同为 52×32 但带描边环、滑块与轨道对比更冲，真机上显大显艳
 * （用户圈出）。照空间版比例缩一档：轨道 46×28、滑块 22、内边距 3，
 * 开态 accent alpha .88 压艳，关态柔灰底保可见；触控区仍 52×44。
 */
@Composable
fun TxSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val track by animateColorAsState(
        targetValue = if (checked) accent.copy(alpha = 0.88f)
            else if (txDark()) Color.White.copy(alpha = 0.16f)
            else InkLight.copy(alpha = 0.14f),
        animationSpec = tween(180), label = "switch-track",
    )
    val thumbX by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = tween(180), label = "switch-thumb",
    )
    Box(
        Modifier.size(width = 52.dp, height = 44.dp)
            .toggleable(value = checked, role = Role.Switch) { onCheckedChange(it) },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            Modifier.size(width = 46.dp, height = 28.dp)
                .clip(Tx.pillShape).background(track),
        ) {
            Box(
                Modifier.align(Alignment.CenterStart).offset(x = thumbX)
                    .size(22.dp)
                    .shadow(1.dp, CircleShape, clip = false)
                    .clip(CircleShape).background(Color.White),
            )
        }
    }
}

/** 统一图标按钮：无水波纹、.press 缩放；触控区由 modifier 定（40/44 两档）。 */
@Composable
fun TxIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.35f)
            .pressClickable(enabled = enabled, scale = 0.92f) { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}


/** 输入框统一色（1.0.9）：照空间版新建歌单输入框——fill 底、无实描边，
 * 聚焦才有 accent/40 的柔环（theme.css focus:ring accent/40）。 */
@Composable
fun txTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.40f),
    unfocusedBorderColor = txBorder(),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedContainerColor = txFill(),
    unfocusedContainerColor = txFill(),
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** 封面图：网络 URL 或本地文件；失败/为空显示雪花占位（不用单字占位）。 */
@Composable
fun CoverImage(
    cover: String,
    modifier: Modifier = Modifier,
    cornerDp: Int = 10,
) {
    // 加载失败也要落到占位图标，不能留一块空白（1.0.13 排行封面排查）
    var loadFailed by remember(cover) { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(cornerDp.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (cover.isNotEmpty() && !loadFailed) {
            AsyncImage(
                model = if (cover.startsWith("/")) File(cover) else cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
fun CoverImage(cover: String, size: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    CoverImage(cover, modifier.size(size), cornerDp = radius.value.toInt())
}

/** 来源徽章（空间版）：fill 底 + dim 字，10px，圆角 4，px-1.5 leading-4。 */
@Composable
fun SourceBadge(source: Source) {
    Text(
        source.label,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(Tx.radiusBadge))
            .background(txFill())
            .padding(horizontal = 6.dp),
    )
}

/**
 * 歌曲行（空间版白卡行）：白底大圆角 + 封面主导 + 来源徽章；
 * 正在播放的行粉底玫红描边，歌名玫红；不可播/标灰如实展示原因。
 */
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean = false,
    downloadProgress: Float? = null,
    isDownloaded: Boolean = false,
    hideMeta: Boolean = false,
    index: Int = -1,
    hearted: Boolean = false,
    // 排行模式（1.0.13）：左侧名次 + 右侧固定宽播放次数列，
    // 歌名列 weight 收缩省略，次数永不压到歌名上；无粉色比例横条。
    showPlayCount: Boolean = false,
    // 行尾有外部叠加控件（如下载页的大小+删除钮）时预留宽度，
    // 免得歌名/歌手省略号区域伸到叠加控件底下被盖住（1.0.10）
    endReserve: androidx.compose.ui.unit.Dp = 0.dp,
    onPlay: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onAddNext: (() -> Unit)? = null,
    onHeart: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
) {
    // 空间版 TrackRow：h-[60px] gap-3 px-1 hairline 下边框，当前行 rounded-xl accent-soft；
    // 封面 44 r8，歌名 t-song 15/500，副行 t-sub 13 dim，徽章 10px。
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(if (isCurrent) 12.dp else 0.dp))
            .background(
                if (isCurrent) txAccentSoft()
                else Color.Transparent
            )
            .pressRowClickable { onPlay() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showPlayCount && index >= 0) {
            Text(
                "${index + 1}",
                fontSize = 15.sp, lineHeight = 20.sp,
                fontWeight = if (index < 3) FontWeight.Bold else FontWeight.Medium,
                color = if (index < 3) accent
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.width(28.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        CoverImage(track.cover, Modifier.size(44.dp), cornerDp = 10)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    track.title,
                    fontSize = 15.sp, lineHeight = 20.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        isCurrent -> accent
                        !track.playable || track.greyed -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.source != Source.NETEASE && track.source != Source.LOCAL) {
                    Spacer(Modifier.width(8.dp)); SourceBadge(track.source)
                }
                if (track.fee == 1 && track.playable && track.source == Source.NETEASE) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "VIP", color = accent, fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 16.sp,
                        modifier = Modifier.clip(RoundedCornerShape(Tx.radiusBadge))
                            .border(0.5.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(Tx.radiusBadge))
                            .padding(horizontal = 4.dp),
                    )
                }
                if (track.preview) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "试听", color = accent, fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 16.sp,
                        modifier = Modifier.clip(RoundedCornerShape(Tx.radiusBadge))
                            .border(0.5.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(Tx.radiusBadge))
                            .padding(horizontal = 4.dp),
                    )
                }
                if (!track.playable || track.greyed) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "不可播", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp,
                        modifier = Modifier.clip(RoundedCornerShape(Tx.radiusBadge))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 6.dp),
                    )
                }
            }
            Text(
                listOf(track.artist, track.album).filter { it.isNotEmpty() }
                    .joinToString(" · ") +
                    if ((!track.playable || track.greyed) && track.reason.isNotEmpty()) " · ${track.reason}" else "",
                fontSize = 13.sp, lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (!hideMeta && track.durationSec > 0 && onHeart == null && onMenu == null &&
            !showPlayCount) {
            Spacer(Modifier.width(8.dp))
            Text(
                fmtTime(track.durationSec.toLong()), fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showPlayCount) {
            // 固定右列：宽 64dp 右对齐，次数再长也只在本列省略，
            // 与歌名列之间恒有 8dp 间隔，不重叠（1.0.13）
            Spacer(Modifier.width(8.dp))
            Column(
                Modifier.width(64.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    if (track.playCount > 0) "${track.playCount}" else "—",
                    fontSize = 15.sp, lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "次播放", fontSize = 11.sp, lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End, maxLines = 1,
                )
            }
        }
        if (onHeart != null) {
            TxIconButton(onClick = onHeart, modifier = Modifier.size(width = 40.dp, height = 44.dp)) {
                Icon(
                    if (hearted) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (hearted) "取消红心" else "红心",
                    tint = if (hearted) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(Tx.iconBtn),
                )
            }
        }
        if (onMenu != null) {
            TxIconButton(onClick = onMenu, modifier = Modifier.size(width = 40.dp, height = 44.dp)) {
                Icon(
                    Icons.Filled.MoreHoriz, contentDescription = "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tx.iconBtn),
                )
            }
        }
        if (onAddNext != null && track.playable && onMenu == null) {
            TxIconButton(onClick = onAddNext, modifier = Modifier.size(Tx.touchSmall)) {
                Icon(
                    Icons.Filled.PlaylistAdd, contentDescription = "下一首播放",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tx.iconBtn),
                )
            }
        }
        if (onDownload != null && track.source != Source.LOCAL && onMenu == null) {
            when {
                downloadProgress != null -> Box(Modifier.size(Tx.touchSmall), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { if (downloadProgress < 0) 0f else downloadProgress },
                        modifier = Modifier.size(Tx.iconBtn), color = accent, strokeWidth = 2.dp,
                    )
                }
                isDownloaded -> Box(Modifier.size(Tx.touchSmall), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "已下载", tint = accent, modifier = Modifier.size(Tx.iconBtn))
                }
                track.playable && !track.greyed -> TxIconButton(onClick = onDownload, modifier = Modifier.size(Tx.touchSmall)) {
                    Icon(
                        Icons.Filled.Download, contentDescription = "下载离线听",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Tx.iconBtn),
                    )
                }
            }
        }
        if (endReserve > 0.dp) Spacer(Modifier.width(endReserve))
    }
    // hairline（0.5.dp 中性极淡色；排行行不加粉色比例横条，1.0.13）
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(0.5.dp)
            .background(txHairline())
    )
}

/**
 * 黑胶唱片（首页 hero 与播放页共用）：唱片纹路 + 中心封面转动，
 * 唱针播放时落下、暂停时抬起，背后呼吸光晕（封面取色，默认玫红）。
 */
@Composable
fun Vinyl(
    coverModel: Any?,
    playing: Boolean,
    modifier: Modifier = Modifier,
    glowColor: Color = Rose,
) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        if (playing) {
            while (true) {
                rotation.animateTo(
                    rotation.value + 360f,
                    animationSpec = tween(16_000, easing = LinearEasing),
                )
            }
        }
    }
    // 呼吸光晕：播放时呼吸，暂停时静止微光
    val transition = rememberInfiniteTransition(label = "vinyl-glow")
    val breath by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )
    val glowAlpha = if (playing) 0.34f * breath else 0.16f
    // 唱针角度照空间版：播放 rotate(23deg) 落针，暂停 rotate(3deg) 抬起靠边
    val armAngle by animateFloatAsState(
        targetValue = if (playing) 23f else 3f,
        animationSpec = tween(650),
        label = "tonearm",
    )

    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        // 呼吸光晕
        Box(
            Modifier
                .fillMaxSize(1.04f)
                .background(
                    Brush.radialGradient(
                        listOf(glowColor.copy(alpha = glowAlpha), Color.Transparent),
                    ),
                    CircleShape,
                )
        )
        // 唱片本体
        Box(
            Modifier
                .fillMaxSize(0.94f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF17181C), Color(0xFF101116)),
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                .graphicsLayer { rotationZ = rotation.value % 360f },
            contentAlignment = Alignment.Center,
        ) {
            listOf(0.94f, 0.88f, 0.82f, 0.76f, 0.70f).forEach { f ->
                Box(
                    Modifier.fillMaxSize(f).clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.07f), CircleShape)
                )
            }
            Box(
                Modifier.fillMaxSize(0.62f).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val hasCover = coverModel is File ||
                    (coverModel as? String)?.isNotEmpty() == true
                if (hasCover) {
                    AsyncImage(
                        model = coverModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Filled.AcUnit,
                        contentDescription = null,
                        tint = Rose,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            // 中心轴点照空间版：深色小圆 + 白环（此前玫红环显眼得像靶心）
            Box(
                Modifier.fillMaxSize(0.035f).clip(CircleShape)
                    .background(Color(0xFF0C0D10))
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            )
        }
        // 唱针照空间版几何：右上支点座（金属圆），针臂长约盘高 54%，
        // 末端针头块斜置 + 红点；播放转 23° 落到盘面，暂停 3° 靠边。
        Canvas(Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.90f, size.height * 0.045f)
            val armEnd = Offset(size.width * 0.90f, size.height * 0.585f)
            withTransform({ rotate(armAngle, pivot) }) {
                // 配重锤（1.0.16 增强）：支点反方向的短臂 + 金属圆锤
                val counterEnd = pivot + Offset(0f, -size.height * 0.075f)
                drawLine(
                    color = Color(0xFF8A909C),
                    start = pivot, end = counterEnd,
                    strokeWidth = size.minDimension * 0.013f,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFE8EAEE), Color(0xFF7C828E)),
                        center = counterEnd, radius = size.minDimension * 0.030f,
                    ),
                    radius = size.minDimension * 0.030f,
                    center = counterEnd,
                )
                drawCircle(
                    color = Color(0xFF3A3F4A),
                    radius = size.minDimension * 0.010f,
                    center = counterEnd,
                )
                // 针臂（银灰，带柔影感的双层线）
                drawLine(
                    color = Color.Black.copy(alpha = 0.35f),
                    start = pivot + Offset(2f, 3f), end = armEnd + Offset(2f, 3f),
                    strokeWidth = size.minDimension * 0.017f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFFB9BEC9),
                    start = pivot, end = armEnd,
                    strokeWidth = size.minDimension * 0.017f,
                    cap = StrokeCap.Round,
                )
                // 针臂高光线（金属反光，1.0.16）
                drawLine(
                    color = Color.White.copy(alpha = 0.75f),
                    start = pivot + Offset(-size.minDimension * 0.004f, 0f),
                    end = armEnd + Offset(-size.minDimension * 0.004f, 0f),
                    strokeWidth = size.minDimension * 0.005f,
                    cap = StrokeCap.Round,
                )
                // 针头块：末端斜置深灰小块 + 红色针点
                withTransform({ rotate(-26f, armEnd) }) {
                    drawRoundRect(
                        color = Color(0xFF3A3F4A),
                        topLeft = Offset(
                            armEnd.x - size.minDimension * 0.022f,
                            armEnd.y - size.minDimension * 0.01f,
                        ),
                        size = androidx.compose.ui.geometry.Size(
                            size.minDimension * 0.044f,
                            size.minDimension * 0.12f,
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                            size.minDimension * 0.014f,
                        ),
                    )
                }
                // 针尖红点 + 播放时呼吸光晕（1.0.16）
                val needle = armEnd + Offset(
                    -size.minDimension * 0.018f, size.minDimension * 0.085f,
                )
                if (playing) drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            XmasRed.copy(alpha = 0.55f * breath),
                            Color.Transparent,
                        ),
                        center = needle, radius = size.minDimension * 0.045f,
                    ),
                    radius = size.minDimension * 0.045f,
                    center = needle,
                )
                drawCircle(
                    color = XmasRed,
                    radius = size.minDimension * 0.011f,
                    center = needle,
                )
            }
            // 支点座：金属圆 + 深色中心
            drawCircle(
                color = Color.Black.copy(alpha = 0.30f),
                radius = size.minDimension * 0.046f,
                center = pivot + Offset(0f, 3f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFF4F4F6), Color(0xFF9AA0AB)),
                    center = pivot, radius = size.minDimension * 0.046f,
                ),
                radius = size.minDimension * 0.046f,
                center = pivot,
            )
            // 支点玫红细环（1.0.16，与全 App 强调色呼应）
            drawCircle(
                color = Rose.copy(alpha = 0.85f),
                radius = size.minDimension * 0.034f,
                center = pivot,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = size.minDimension * 0.006f,
                ),
            )
            drawCircle(
                color = Color(0xFF3A3F4A),
                radius = size.minDimension * 0.014f,
                center = pivot,
            )
        }
    }
}

/**
 * 细雪 + 暖光氛围层（可关）：少量细雪点缓落 + 暖橙/玫红柔光点缓慢漂移，
 * 对齐空间版参考图（浅底上是淡淡的雪点与暖光）。不拦截触摸。
 */
@Composable
fun SnowOverlay(enabled: Boolean, modifier: Modifier = Modifier) {
    // 1.0.12：不再提前 return，remember 无条件执行，enabled 只控制动画与绘制
    data class Flake(var x: Float, var y: Float, val r: Float, val speed: Float, var phase: Float)
    data class Glow(var x: Float, var y: Float, val r: Float, val warm: Boolean, var phase: Float)
    val flakes = remember {
        List(56) {
            Flake(
                Random.nextFloat(), Random.nextFloat(),
                1.2f + Random.nextFloat() * 2.4f,
                0.010f + Random.nextFloat() * 0.026f,
                Random.nextFloat() * 6.28f,
            )
        }
    }
    val glows = remember {
        List(14) { i ->
            Glow(
                Random.nextFloat(), Random.nextFloat(),
                5f + Random.nextFloat() * 13f,
                warm = true,
                phase = Random.nextFloat() * 6.28f,
            )
        }
    }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var last = 0L
        while (true) {
            withInfiniteAnimationFrameMillis { ms ->
                if (last != 0L) {
                    val dt = (ms - last) / 1000f
                    flakes.forEach { f ->
                        f.y += f.speed * dt * 3f
                        f.phase += dt
                        f.x += sin(f.phase) * 0.0006f
                        if (f.y > 1.02f) { f.y = -0.02f; f.x = Random.nextFloat() }
                    }
                    glows.forEach { g ->
                        g.phase += dt * 0.35f
                        g.y -= dt * 0.004f
                        g.x += sin(g.phase) * 0.00035f
                        if (g.y < -0.04f) { g.y = 1.04f; g.x = Random.nextFloat() }
                    }
                }
                last = ms
                frame = ms
            }
        }
    }
    val dark = MaterialTheme.colorScheme.background == InkBg
    val flakeColor = if (dark) Color.White.copy(alpha = 0.55f)
        else Color(0xFF9FB2C9).copy(alpha = 0.45f)
    if (enabled) Canvas(modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION") frame // 触发重绘
        glows.forEach { g ->
            val base = Color(0xFFF2B15C)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(base.copy(alpha = if (dark) 0.16f else 0.13f), Color.Transparent),
                    center = Offset(g.x * size.width, g.y * size.height),
                    radius = g.r * 2.6f,
                ),
                radius = g.r * 2.6f,
                center = Offset(g.x * size.width, g.y * size.height),
            )
            drawCircle(
                color = base.copy(alpha = if (dark) 0.35f else 0.28f),
                radius = g.r * 0.22f,
                center = Offset(g.x * size.width, g.y * size.height),
            )
        }
        flakes.forEach { f ->
            drawCircle(
                color = flakeColor,
                radius = f.r,
                center = Offset(f.x * size.width, f.y * size.height),
            )
        }
    }
}

// ---------------- 首页问候 + 双节倒计时 ----------------

/** 按时段问候词（深夜不说早安）。首页大标题「Hi，晚上好」用这个。 */
fun greetingWord(now: Calendar = Calendar.getInstance()): String =
    when (val h = now.get(Calendar.HOUR_OF_DAY)) {
        in 23..23, in 0..4 -> "夜深了"
        in 5..8 -> "早上好"
        in 9..11 -> "上午好"
        in 12..13 -> "中午好"
        in 14..17 -> "下午好"
        else -> "晚上好"
    }

/** 首页日期行：「12月20日 星期日 · 昵称」（未登录昵称处显示「听雪」）。 */
fun dateLine(nickname: String?, now: Calendar = Calendar.getInstance()): String {
    val week = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")
    val m = now.get(Calendar.MONTH) + 1
    val d = now.get(Calendar.DAY_OF_MONTH)
    val w = week[now.get(Calendar.DAY_OF_WEEK) - 1]
    val name = nickname?.takeIf { it.isNotEmpty() } ?: "扫码同步你的歌单"
    return "${m}月${d}日 $w · $name"
}

data class FestivalCards(
    val winterDiff: Int,
    val christmasDiff: Int,
    val showDual: Boolean,
    val winterTitle: String,
    val winterSub: String,
    val christmasTitle: String,
    val christmasSub: String,
    val todayGreeting: String? = null,
    val todaySub: String? = null,
    val countdown: String? = null,
    val showChristmasCard: Boolean = false,
)

/**
 * 节日文案照空间版 festivalInfo，冬至日期修正：2026 年冬至 12 月 22 日
 * （空间源码表里 2026 写 21 是错的，不抄）。平安夜 12/24、圣诞 12/25。
 * 倒计时只列 31 天内还没到的；12/1–25 显示圣诞歌单卡。
 * 跨年（1.0.14）：12/31 跨年夜、1/1 元旦当日问候；圣诞过后
 * （12/26 起）倒计时改「距新年还有 X 天」（到次年 1/1），12 月
 * 上旬不加新年段，避免冬至/圣诞/新年三段挤一行。
 */
fun festivalCards(now: Calendar = Calendar.getInstance()): FestivalCards {
    val year = now.get(Calendar.YEAR)
    val today = LocalDate.of(year, now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
    fun daysUntil(target: LocalDate) = ChronoUnit.DAYS.between(today, target).toInt()
    val solsticeDay = mapOf(
        2024 to 21, 2025 to 21, 2026 to 22, 2027 to 22, 2028 to 21, 2029 to 21, 2030 to 21,
    )[year] ?: 21
    val winter = LocalDate.of(year, 12, solsticeDay)
    val christmas = LocalDate.of(year, 12, 25)
    val winterDiff = daysUntil(winter)
    val christmasDiff = daysUntil(christmas)
    val m = now.get(Calendar.MONTH) + 1
    val d = now.get(Calendar.DAY_OF_MONTH)
    // 正月初一逐年不同（农历），只列已查证年份（2027-02-06 / 2028-01-26 /
    // 2029-02-13 / 2030-02-03，中国时区口径）；表外年份不猜、不显示春节文案
    val springFestival = mapOf(
        2027 to LocalDate.of(2027, 2, 6),
        2028 to LocalDate.of(2028, 1, 26),
        2029 to LocalDate.of(2029, 2, 13),
        2030 to LocalDate.of(2030, 2, 3),
    )[year]
    var todayGreeting: String? = null
    var todaySub: String? = null
    when {
        m == 12 && d == solsticeDay -> {
            todayGreeting = "冬至安康"; todaySub = "冬至大过年，记得吃汤圆，今晚听点暖的"
        }
        m == 12 && d == 24 -> {
            todayGreeting = "平安夜快乐"; todaySub = "苹果和歌都备好了，今晚慢慢听"
        }
        m == 12 && d == 25 -> {
            todayGreeting = "圣诞快乐"; todaySub = "Merry Christmas，今天的歌单全是圣诞味"
        }
        m == 12 && d == 31 -> {
            todayGreeting = "跨年夜快乐"; todaySub = "旧年最后一晚，陪你把歌听到新年"
        }
        m == 1 && d == 1 -> {
            todayGreeting = "元旦快乐"; todaySub = "新年第一天，从一首好歌开始"
        }
        // 春节三件（1.0.18）：除夕/正月初一/元宵，日期查证见下方表
        springFestival != null && today == springFestival.minusDays(1) -> {
            todayGreeting = "除夕快乐"; todaySub = "年夜饭吃好，守岁有歌陪你"
        }
        springFestival != null && today == springFestival -> {
            todayGreeting = "新春快乐"; todaySub = "大年初一，听首喜庆的开个好头"
        }
        springFestival != null && today == springFestival.plusDays(14) -> {
            todayGreeting = "元宵快乐"; todaySub = "汤圆配好歌，年味收个圆满尾"
        }
    }
    val parts = mutableListOf<String>()
    if (winterDiff in 1..31) parts += "距冬至还有 $winterDiff 天"
    if (christmasDiff in 1..31) parts += "距圣诞还有 $christmasDiff 天"
    // 圣诞过后才接新年倒计时（12/26–30 显示，12/31 当天问候优先）；
    // 此前冬至/圣诞段已过，不会三段同现
    if (m == 12 && d >= 26) {
        val newYearDiff = daysUntil(LocalDate.of(year + 1, 1, 1))
        if (newYearDiff in 1..31) parts += "距新年还有 $newYearDiff 天"
    }
    // 春节倒计时（1.0.18）：元旦过后才接（1/2 起），31 天内显示；
    // 12 月不加，避免与新年倒计时挤一行
    if (springFestival != null && !(m == 12) && !(m == 1 && d == 1)) {
        val springDiff = daysUntil(springFestival)
        if (springDiff in 1..31) parts += "距春节还有 $springDiff 天"
    }
    return FestivalCards(
        winterDiff = winterDiff,
        christmasDiff = christmasDiff,
        showDual = parts.isNotEmpty() || todayGreeting != null,
        winterTitle = when {
            winterDiff > 0 -> "距冬至还有 $winterDiff 天"
            winterDiff == 0 -> "冬至安康"
            else -> "冬至已过"
        },
        winterSub = todaySub ?: "",
        christmasTitle = when {
            christmasDiff > 0 -> "距圣诞还有 $christmasDiff 天"
            christmasDiff == 0 -> "圣诞快乐"
            else -> "圣诞已过"
        },
        christmasSub = "",
        todayGreeting = todayGreeting,
        todaySub = todaySub,
        countdown = if (todayGreeting != null) null else parts.joinToString(" · ").ifEmpty { null },
        showChristmasCard = m == 12 && d <= 25,
    )
}

// ---------------- 空间版共享小组件 ----------------

/** 顶部白色圆形按钮（汉堡 / … / 返回）：白底 + 柔影，无描边（1.0.9）。 */
@Composable
fun CircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 44,
    content: @Composable () -> Unit,
) {
    val dark = txDark()
    Box(
        modifier
            .size(sizeDp.dp)
            .shadow(if (dark) Tx.shadowCardDark else 2.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 汉堡图标：两条粗圆线（参考图样式，不是三条）。 */
@Composable
fun HamburgerIcon() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(2) { i ->
            if (i > 0) Spacer(Modifier.height(7.dp))
            Box(
                Modifier
                    .width(20.dp).height(2.6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface)
            )
        }
    }
}

/** 「…」三点图标。 */
@Composable
fun DotsIcon() {
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        repeat(3) {
            Box(
                Modifier.size(4.5.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface)
            )
        }
    }
}

/** 圆形头像：有头像图用真图，没有用粉底雪花/人物（不用单字占位）。 */
@Composable
fun AvatarCircle(
    avatar: String,
    sizeDp: Int = 48,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val dark = txDark()
    var loadFailed by remember(avatar) { mutableStateOf(false) }
    Box(
        modifier
            .size(sizeDp.dp)
            .shadow(if (dark) Tx.shadowCardDark else 2.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(if (dark) txAccentSoft() else PinkSoft)
            .then(if (onClick != null) Modifier.pressClickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (avatar.isNotEmpty() && !loadFailed) {
            AsyncImage(
                model = if (avatar.startsWith("/")) File(avatar) else avatar,
                contentDescription = "头像",
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // 无真头像时用听雪雪花标（不用单字/通用人物占位头像）
            SnowflakeMark(Modifier.fillMaxSize(0.88f))
        }
    }
}

/**
 * 精致雪花标（Canvas 手绘，照空间版浅色风格）：六臂雪花 + 双层枝杈 +
 * 菱形臂尖，中心白圆玫红描边 + 玫红播放三角。无头像素材时的
 * 「真实头像感」标识，顶部中间与无头像兜底共用，不用单字占位。
 */
@Composable
fun SnowflakeMark(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    val arm = MaterialTheme.colorScheme.onSurface
    val branch = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f
        val mainW = r * 0.085f
        val branchW = r * 0.062f
        fun pt(angleDeg: Float, dist: Float): Offset {
            val a = Math.toRadians(angleDeg.toDouble())
            return Offset(c.x + (cos(a) * dist).toFloat(), c.y + (sin(a) * dist).toFloat())
        }
        for (i in 0 until 6) {
            val ang = -90f + i * 60f
            // 主臂（中心圆外起笔，避免压住播放三角）
            drawLine(arm, pt(ang, r * 0.30f), pt(ang, r * 0.96f), mainW, StrokeCap.Round)
            // 双层枝杈：外层长、内层短，向臂尖方向斜出
            listOf(0.52f to 0.34f, 0.74f to 0.25f).forEach { (at, len) ->
                val base = pt(ang, r * at)
                listOf(-38f, 38f).forEach { off ->
                    val tip = pt(ang + off, r * len).let {
                        Offset(base.x + it.x - c.x, base.y + it.y - c.y)
                    }
                    drawLine(branch, base, tip, branchW, StrokeCap.Round)
                }
            }
            // 菱形臂尖
            val tipC = pt(ang, r * 0.96f)
            val d = r * 0.085f
            val diamond = Path().apply {
                moveTo(tipC.x, tipC.y - d); lineTo(tipC.x + d * 0.62f, tipC.y)
                lineTo(tipC.x, tipC.y + d); lineTo(tipC.x - d * 0.62f, tipC.y)
                close()
            }
            drawPath(diamond, arm)
        }
        // 中心白圆 + 玫红描边 + 玫红播放三角
        drawCircle(if (dark) Color(0xFF0F1013) else Color(0xFFF4F4F6), radius = r * 0.34f, center = c)
        drawCircle(Rose, radius = r * 0.34f, center = c, style = Stroke(width = r * 0.045f))
        val tri = Path().apply {
            moveTo(c.x - r * 0.11f, c.y - r * 0.17f)
            lineTo(c.x - r * 0.11f, c.y + r * 0.17f)
            lineTo(c.x + r * 0.19f, c.y)
            close()
        }
        drawPath(tri, Rose, style = Stroke(width = r * 0.03f, join = StrokeJoin.Round))
        drawPath(tri, Rose)
    }
}

/** 听雪雪花小标（顶部中间）：粉白渐变圆底 + 精致雪花标 + 玫红细环。 */
@Composable
fun SnowMark(sizeDp: Int = 48, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    Box(
        modifier
            .size(sizeDp.dp)
            .shadow(if (dark) Tx.shadowCardDark else 2.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    if (dark) listOf(Color(0xFF3A2438), Color(0xFF241A26))
                    else listOf(Color.White, PinkSoft),
                )
            )
            .border(0.5.dp, Rose.copy(alpha = if (dark) 0.30f else 0.18f), CircleShape)
            .then(if (onClick != null) Modifier.pressClickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        SnowflakeMark(Modifier.fillMaxSize(0.90f))
    }
}

/**
 * 毛玻璃底（迷你播放条 / Tab 胶囊共用，照空间版悬浮条）：
 * 半透明纵向渐变 + 顶部高光边。真 backdrop 模糊在 Compose 无现成 API，
 * 迷你条另叠一层模糊封面作色晕（API 31+ RenderEffect，低版本自动回退
 * 为半透明底，不崩）；Tab 用同款半透明渐变保证观感一致、文字可读。
 */
@Composable
fun frostedGlassModifier(shape: RoundedCornerShape): Modifier {
    val dark = MaterialTheme.colorScheme.background == InkBg
    val top = if (dark) Color(0xFF181A1F).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)
    val bottom = top
    return Modifier
        .shadow(
            if (dark) Tx.shadowFloatDark else Tx.shadowFloatLight,
            shape, clip = false,
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
}

/**
 * 大圆角搜索框（空间版）：白胶囊 + 放大镜 + 无边框输入。
 * 首页与搜索页共用；trailing 可放玫红圆形搜索键。
 */
@Composable
fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val dark = MaterialTheme.colorScheme.background == InkBg
    val focusRequester = remember { FocusRequester() }
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable { focusRequester.requestFocus() }
            .shadow(if (dark) Tx.shadowCardDark else 2.dp, Tx.pillShape, clip = false)
            .clip(Tx.pillShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 16.dp, end = if (trailing != null) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Tx.iconBtn),
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(Rose),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** 页面大标题行（搜索/歌单/收藏/设置统一）：标题 + 副文案 + 右侧头像。 */
@Composable
fun PageHeader(title: String, subtitle: String, avatar: String, onAvatar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = 28.sp, lineHeight = 33.6.sp,
                fontWeight = FontWeight(750),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle, fontSize = 13.sp, lineHeight = 18.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // 与右侧头像/雪花标留 12dp 间隔，副标题再长也不贴标（1.0.10，
        // 此前无间隔，收藏页副标题顶到雪花标且断行孤行）
        Spacer(Modifier.width(12.dp))
        AvatarCircle(avatar, sizeDp = 44, onClick = onAvatar)
    }
}
