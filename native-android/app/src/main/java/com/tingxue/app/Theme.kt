package com.tingxue.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 与空间版 theme.css 逐值对齐（1.0.7）：
 * 深色 bg #0f1013 / surface #1a1c21 / elevated #22242b / ink #f2f3f5 /
 * dim #a6abb6 / faint #6e737f / accent #f43f5e / strong #fb4d6d / warm #f2b15c；
 * 浅色 bg #f4f4f6 / surface #ffffff / ink #17181c / dim #5d626e /
 * faint #9aa0ab / accent #e11d48 / strong #be123c / warm #d98a2b。
 * 真实封面是唯一大面积色彩，单玫红强调。
 */
val Rose = Color(0xFFF43F5E)          // dark --accent（浅色由 colorScheme.primary 给 #e11d48）
val RoseStrong = Color(0xFFFB4D6D)
val RoseLight = Color(0xFFE11D48)
val PinkSoft = Color(0xFFF7E1E8)      // 浅色 accent-soft rgba(225,29,72,.10) 叠在 bg 上的近似实色
val WarmOrange = Color(0xFFF2B15C)    // --warm dark
val WarmGold = Color(0xFFF2B15C)
val ChristmasGreen = Color(0xFF173D2A)
val SnowWhite = Color(0xFFF2F3F5)
val InkBg = Color(0xFF0F1013)
val InkSurface = Color(0xFF1A1C21)
val BgSoftDark = Color(0xFF14161A)
val SurfaceElevatedDark = Color(0xFF22242B)
val DimDark = Color(0xFFA6ABB6)
val FaintDark = Color(0xFF6E737F)
val PlaceholderDark = Color(0xFF24262D)
val BgLight = Color(0xFFF4F4F6)
val BgSoftLight = Color(0xFFECECEF)
val InkLight = Color(0xFF17181C)
val DimLight = Color(0xFF5D626E)
val FaintLight = Color(0xFF9AA0AB)
val PlaceholderLight = Color(0xFFE6E7EB)
val WarmLight = Color(0xFFD98A2B)
val XmasRed = Color(0xFFE0483E)
val XmasGreen = Color(0xFF2E9E6B)

private val DarkColors = darkColorScheme(
    primary = Rose,
    onPrimary = Color.White,
    secondary = Rose,
    background = InkBg,
    onBackground = SnowWhite,
    surface = InkSurface,
    onSurface = SnowWhite,
    surfaceVariant = SurfaceElevatedDark,
    onSurfaceVariant = DimDark,
    outline = Color(0x1AFFFFFF),       // --border rgba(255,255,255,.10)
    outlineVariant = Color(0x11FFFFFF),// --hairline rgba(255,255,255,.065)
)

private val LightColors = lightColorScheme(
    primary = RoseLight,
    onPrimary = Color.White,
    secondary = RoseLight,
    background = BgLight,
    onBackground = InkLight,
    surface = Color.White,
    onSurface = InkLight,
    surfaceVariant = BgSoftLight,
    onSurfaceVariant = DimLight,
    outline = Color(0x1A17181C),       // rgba(23,24,28,.10)
    outlineVariant = Color(0x1217181C),
)

/** theme.css 字阶：t-page 28/750、t-section 19/700、t-song 15/500、t-sub 13、t-caption 12。 */
private val TingXueTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 33.6.sp, fontWeight = FontWeight(750)),
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 24.7.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.25.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.25.sp, fontWeight = FontWeight.Medium),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.2.sp),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.8.sp),
)

@Composable
fun TingXueTheme(dark: Boolean? = null, content: @Composable () -> Unit) {
    // 空间版默认 auto（跟随系统）；null=跟随系统
    val useDark = dark ?: isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = TingXueTypography,
        content = content,
    )
}

/**
 * 统一设计令牌（1.0.8 割裂感治理，对照空间版 theme.css + App.tsx 实际用法定死）：
 * 圆角只剩五档——徽章 6 / 封面缩略 10 / 卡片 16（--radius）/ 大卡·弹窗·悬浮条 24 / 胶囊全圆；
 * 间距 4/8/12/16/20（页边距 20、卡内 16、行内 gap 12）；
 * 图标 16（行内小）/18（次级）/20（按钮·行尾）/22（顶栏·Tab）/24（主控制），
 * 播放核心与占位大图标为例外；
 * 按钮高 44（主）/40（次·弹窗文字钮），触控区 44/40 两档；
 * 描边/hairline/fill/hover/accent-soft 的 alpha 照 theme.css，
 * 深色 .10/.065/.075/.055/.15，浅色 .10/.07/.055/.045/.10——
 * colorScheme.outline 已是 --border 本值，禁止再 copy(alpha=0.6) 二次稀释；
 * 阴影三层：卡片 shadow-card、悬浮 shadow-float、封面 shadow-cover，
 * 深色不许清零（层级靠微阴影 + 描边共同成立）。
 */
object Tx {
    val radiusBadge = 6.dp
    val radiusCover = 10.dp
    val radiusCard = 16.dp
    val radiusLarge = 24.dp
    val pillShape = RoundedCornerShape(50)

    val spaceXs = 4.dp
    val spaceSm = 8.dp
    val spaceMd = 12.dp
    val spaceLg = 16.dp
    val spacePage = 20.dp

    val iconSm = 16.dp
    val iconMd = 18.dp
    val iconBtn = 20.dp
    val iconBar = 22.dp
    val iconMain = 24.dp

    val buttonH = 44.dp
    val buttonHSmall = 40.dp
    val touch = 44.dp
    val touchSmall = 40.dp

    // 阴影 elevation（Compose 近似 theme.css 三层；深色保留微阴影不清零）
    val shadowCardDark = 2.dp
    val shadowCardLight = 3.dp
    val shadowFloatDark = 18.dp
    val shadowFloatLight = 14.dp
    val shadowCoverDark = 16.dp
    val shadowCoverLight = 12.dp
    val shadowGlow = 8.dp   // glow-btn 0 6px 18px rgba(244,63,94,.32)
}
