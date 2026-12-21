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
import androidx.compose.ui.unit.sp

/**
 * 「听雪」空间版同款视觉：浅色默认（#FAF6F8 雪粉底 + 白卡 + 单玫红 #E8325A），
 * 深色保留可切换。细雪 + 暖光点缀，封面是主要色彩来源。
 */
val Rose = Color(0xFFE8325A)
val RoseDark = Color(0xFFC81E47)
val PinkSoft = Color(0xFFFDE7EE)      // 四白卡粉圆底 / 选中浅底
val WarmOrange = Color(0xFFE08A00)    // 双节倒计时橙字
val WarmGold = Color(0xFFF2C572)      // 圣诞卡金色点缀
val ChristmasGreen = Color(0xFF0B3D2E)
val SnowWhite = Color(0xFFF5F0F4)
val InkBg = Color(0xFF141017)
val InkSurface = Color(0xFF1F1822)

private val DarkColors = darkColorScheme(
    primary = Rose,
    onPrimary = Color.White,
    secondary = Rose,
    background = InkBg,
    onBackground = SnowWhite,
    surface = InkSurface,
    onSurface = SnowWhite,
    surfaceVariant = Color(0xFF2A2030),
    onSurfaceVariant = Color(0xFFB8A8B5),
    outline = Color(0xFF3A2C3D),
)

private val LightColors = lightColorScheme(
    primary = Rose,
    onPrimary = Color.White,
    secondary = Rose,
    background = Color(0xFFFAF6F8),
    onBackground = Color(0xFF241A20),
    surface = Color.White,
    onSurface = Color(0xFF241A20),
    surfaceVariant = Color(0xFFF3E9EE),
    onSurfaceVariant = Color(0xFF7D6A74),
    outline = Color(0xFFEADBE2),
)

private val TingXueTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
)

@Composable
fun TingXueTheme(dark: Boolean? = null, content: @Composable () -> Unit) {
    // 浅色为默认由 Store 保证（未设置时返回 false）；null 仅表示用户明确选了「跟随系统」
    val useDark = dark ?: isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = TingXueTypography,
        content = content,
    )
}
