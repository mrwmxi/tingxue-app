package com.tingxue.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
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
    // 描边观感回调（1.0.9）：空间版 --border 是 rgba(255,255,255,.10)、
    // --hairline .065，但那是 WebView 里 1 CSS px 的线；Compose 1.dp 在
    // 高密度屏上物理更粗，再叠 elevation 阴影，1.0.7/1.0.8 真机上成了
    // 一圈深灰描边（用户圈出「太突兀」），空间版截图里几乎看不见。
    // 故卡片类一律去边框只留柔影，残留描边（ghost 钮/chip/输入框）
    // alpha 降到约一半、线宽 0.5.dp，按空间版真实观感对齐而非照抄数值。
    outline = Color(0x0EFFFFFF),       // ≈ rgba(255,255,255,.055)
    outlineVariant = Color(0x0AFFFFFF),// hairline ≈ rgba(255,255,255,.04)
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
    outline = Color(0x0C17181C),       // ≈ rgba(23,24,28,.047)，理由见深色注
    outlineVariant = Color(0x0A17181C),// hairline ≈ rgba(23,24,28,.04)
)

/** theme.css 字阶：t-page 28/750、t-section 19/700、t-song 15/500、t-sub 13、t-caption 12。 */
/** 全局字体：寒蝉圆黑体 ChillRoundGothic（1.0.13，与空间版统一）。
 *  来源：官方仓 https://github.com/Warren2060/ChillRoundGothic
 *  （Regular/Bold 两字重），SIL OFL 1.1 免费商用，授权全文随包
 *  assets/fonts/OFL.txt。子集化：GB2312 全部汉字/符号 + 拉丁/假名/
 *  标点 + App 文案用字（约 7,943 字形/字重），生僻字走系统字体回退。
 *  标题、正文、按钮、列表、数字、英文统一用它。 */
val ChillRoundGothic = FontFamily(
    Font(R.font.chill_round_gothic_regular, FontWeight.Normal),
    Font(R.font.chill_round_gothic_bold, FontWeight.Bold),
)

private val TingXueTypography = Typography(
    // 全部字阶统一寒蝉圆黑，未单独定字号的样式也指定字体族，
    // 免得弹窗/输入框/按钮落回系统字体（1.0.13）
    displayLarge = TextStyle(fontFamily = ChillRoundGothic),
    displayMedium = TextStyle(fontFamily = ChillRoundGothic),
    displaySmall = TextStyle(fontFamily = ChillRoundGothic),
    headlineLarge = TextStyle(fontFamily = ChillRoundGothic, fontSize = 28.sp, lineHeight = 33.6.sp, fontWeight = FontWeight(750)),
    headlineMedium = TextStyle(fontFamily = ChillRoundGothic),
    headlineSmall = TextStyle(fontFamily = ChillRoundGothic),
    titleLarge = TextStyle(fontFamily = ChillRoundGothic, fontSize = 19.sp, lineHeight = 24.7.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = ChillRoundGothic, fontSize = 15.sp, lineHeight = 20.25.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontFamily = ChillRoundGothic),
    bodyLarge = TextStyle(fontFamily = ChillRoundGothic),
    bodyMedium = TextStyle(fontFamily = ChillRoundGothic, fontSize = 15.sp, lineHeight = 20.25.sp, fontWeight = FontWeight.Medium),
    bodySmall = TextStyle(fontFamily = ChillRoundGothic, fontSize = 13.sp, lineHeight = 18.2.sp),
    labelLarge = TextStyle(fontFamily = ChillRoundGothic),
    labelMedium = TextStyle(fontFamily = ChillRoundGothic),
    labelSmall = TextStyle(fontFamily = ChillRoundGothic, fontSize = 12.sp, lineHeight = 16.8.sp),
)

@Composable
fun TingXueTheme(dark: Boolean? = null, content: @Composable () -> Unit) {
    // 空间版默认 auto（跟随系统）；null=跟随系统
    val useDark = dark ?: isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = TingXueTypography,
    ) {
        // 全局默认字体：没写 style 的 Text（列表/按钮/数字/英文）也统一寒蝉圆黑
        ProvideTextStyle(TextStyle(fontFamily = ChillRoundGothic)) {
            content()
        }
    }
}

/**
 * 统一设计令牌（1.0.8 割裂感治理，对照空间版 theme.css + App.tsx 实际用法定死）：
 * 圆角只剩五档——徽章 6 / 封面缩略 10 / 卡片 16（--radius）/ 大卡·弹窗·悬浮条 24 / 胶囊全圆；
 * 间距 4/8/12/16/20（页边距 20、卡内 16、行内 gap 12）；
 * 图标 16（行内小）/18（次级）/20（按钮·行尾）/22（顶栏·Tab）/24（主控制），
 * 播放核心与占位大图标为例外；
 * 按钮高 44（主）/40（次·弹窗文字钮），触控区 44/40 两档；
 * fill/hover/accent-soft 的 alpha 照 theme.css；
 * 描边例外（1.0.9）：空间版 --border .10/--hairline .065~.07 是 1 CSS px，
 * Compose 1.dp + 阴影叠加在真机上远深于空间版截图，故卡片/搜索框/悬浮条
 * 去边框、只靠白卡浮浅底 + 柔影分层；残留描边用 outline（已降到
 * ≈.05）+ 0.5.dp，hairline 分隔线 0.5.dp + outlineVariant（≈.04）。
 * 阴影三层照 theme.css 的柔和程度压低 elevation：shadow-card 是
 * 0 1px 3px rgba(23,24,28,.07)（浅）/ 0 1px 2px rgba(0,0,0,.35)（深），
 * shadow-float 0 18px 44px rgba(23,24,28,.18)+1px 环 .06——Compose
 * elevation 的影比 CSS 同名值实得多，数值取小才接近空间版观感。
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

    // 阴影 elevation（1.0.9 按空间版观感压低；深色保留微阴影不清零）
    val shadowCardDark = 1.dp
    val shadowCardLight = 1.dp
    val shadowFloatDark = 10.dp
    val shadowFloatLight = 8.dp
    val shadowCoverDark = 10.dp
    val shadowCoverLight = 8.dp
    val shadowGlow = 6.dp   // glow-btn 0 6px 18px rgba(244,63,94,.32)
}
