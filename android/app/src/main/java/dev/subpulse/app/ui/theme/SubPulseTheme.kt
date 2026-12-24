package dev.subpulse.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Immutable
data class SubPulseColors(
    val isDark: Boolean,
    val bg: Color,
    val sidebar: Color,
    val card: Color,
    val card2: Color,
    val border: Color,
    val sep: Color,
    val fill: Color,
    val label: Color,
    val label2: Color,
    val label3: Color,
    val pillBg: Color,
    val pillText: Color,
    val accent: Color,
    val accentSolid: Color,
    val accentSoft: Color,
    val gain: Color,
    val gainSoft: Color,
    val loss: Color,
    val lossSoft: Color,
    val orange: Color,
    val orangeSoft: Color,
    val teal: Color,
    val statementBg: Color,
    val statementCard: Color,
    val statementBorder: Color,
    val statementText: Color,
    val statementMuted: Color,
    val chartInk: Color,
    val chartInk2: Color,
)

/** Warm Alabaster + SubPulse Indigo light theme (blending Web Radix tokens & Claude tactile minimalism) */
private fun lightSubPulseColors(redGain: Boolean): SubPulseColors {
    val green = Color(0xFF1F8254)
    val greenSoft = Color(0xFFE5F6EC)
    val red = Color(0xFFCC2E33)
    val redSoft = Color(0xFFFEEBED)
    return SubPulseColors(
        isDark = false,
        bg = Color(0xFFF7F6F3),
        sidebar = Color(0xFFF2F1ED),
        card = Color(0xFFFFFFFF),
        card2 = Color(0xFFECEAE4),
        border = Color(0xFFE2DFD8),
        sep = Color(0xFFECE9E2),
        fill = Color(0xFFE7E4DC),
        label = Color(0xFF181816),
        label2 = Color(0xFF5D5C58),
        label3 = Color(0xFF8B8983),
        pillBg = Color(0xFF181816),
        pillText = Color(0xFFF9F9F6),
        accent = Color(0xFF4338CA),
        accentSolid = Color(0xFF4F46E5),
        accentSoft = Color(0xFFEDEFFE),
        gain = if (redGain) red else green,
        gainSoft = if (redGain) redSoft else greenSoft,
        loss = if (redGain) green else red,
        lossSoft = if (redGain) greenSoft else redSoft,
        orange = Color(0xFFC8541A),
        orangeSoft = Color(0xFFFFF1E6),
        teal = Color(0xFF0D9488),
        statementBg = Color(0xFF141413),
        statementCard = Color(0xFF1E1E1C),
        statementBorder = Color(0xFF2B2B28),
        statementText = Color(0xFFF5F5F0),
        statementMuted = Color(0xFF9C9A93),
        chartInk = Color(0xFF181816),
        chartInk2 = Color(0xFF9C9A93),
    )
}

/** Claude-inspired Warm Obsidian + SubPulse Indigo dark theme */
private fun darkSubPulseColors(redGain: Boolean): SubPulseColors {
    val green = Color(0xFF3DD68C)
    val greenSoft = Color(0xFF142C21)
    val red = Color(0xFFFF6369)
    val redSoft = Color(0xFF3A1A1D)
    return SubPulseColors(
        isDark = true,
        bg = Color(0xFF0E0E0D),
        sidebar = Color(0xFF121211),
        card = Color(0xFF1A1A18),
        card2 = Color(0xFF252522),
        border = Color(0xFF2C2C29),
        sep = Color(0xFF242421),
        fill = Color(0xFF272724),
        label = Color(0xFFF4F3EE),
        label2 = Color(0xFFA9A79F),
        label3 = Color(0xFF77756E),
        pillBg = Color(0xFFF4F3EE),
        pillText = Color(0xFF141413),
        accent = Color(0xFF8C9EFF),
        accentSolid = Color(0xFF5B63F6),
        accentSoft = Color(0xFF1E223D),
        gain = if (redGain) red else green,
        gainSoft = if (redGain) redSoft else greenSoft,
        loss = if (redGain) green else red,
        lossSoft = if (redGain) greenSoft else redSoft,
        orange = Color(0xFFE07A47),
        orangeSoft = Color(0xFF342117),
        teal = Color(0xFF2DD4BF),
        statementBg = Color(0xFF161614),
        statementCard = Color(0xFF20201D),
        statementBorder = Color(0xFF2D2D29),
        statementText = Color(0xFFF5F5F0),
        statementMuted = Color(0xFF9C9A93),
        chartInk = Color(0xFFF4F3EE),
        chartInk2 = Color(0xFF6B6A64),
    )
}

val LocalSubPulseColors = staticCompositionLocalOf { lightSubPulseColors(false) }

/** Refined Web Treemap / Category color palette matching Screenshot 3 */
val CategoryPalette = listOf(
    Color(0xFF3B60C4), // royal blue (通信)
    Color(0xFFC85B1C), // burnt orange (服务器)
    Color(0xFF837250), // warm olive gold (域名)
    Color(0xFF4B4BA6), // indigo purple (AI)
    Color(0xFF2B7A54), // forest green (网络)
    Color(0xFF19868A), // deep teal
    Color(0xFFB33E68), // rose
    Color(0xFF7E49B3), // violet
    Color(0xFF676B73), // slate
    Color(0xFFAE7728), // amber
)

fun categoryColor(category: String): Color {
    val key = category.trim().lowercase()
    return when {
        key.contains("通信") || key.contains("手机") || key.contains("sim") || key.contains("phone") -> CategoryPalette[0]
        key.contains("服务器") || key.contains("vps") || key.contains("cloud") || key.contains("云") -> CategoryPalette[1]
        key.contains("域名") || key.contains("domain") -> CategoryPalette[2]
        key.contains("ai") || key.contains("智能") -> CategoryPalette[3]
        key.contains("网络") || key.contains("代理") || key.contains("vpn") -> CategoryPalette[4]
        key.contains("影音") || key.contains("视频") || key.contains("音乐") || key.contains("media") || key.contains("娱乐") -> CategoryPalette[6]
        key.contains("办公") || key.contains("效率") || key.contains("work") -> CategoryPalette[7]
        key.contains("工具") || key.contains("tool") || key.contains("开发") -> CategoryPalette[5]
        key.contains("购物") || key.contains("会员") || key.contains("生活") -> CategoryPalette[9]
        else -> CategoryPalette[abs(key.hashCode()) % CategoryPalette.size]
    }
}

private val SubPulseTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, fontFeatureSettings = "tnum"),
    headlineMedium = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum"),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun SubPulseTheme(
    themeMode: String = "system",
    redGain: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val sp = if (darkTheme) darkSubPulseColors(redGain) else lightSubPulseColors(redGain)

    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = sp.accentSolid,
            onPrimary = Color.White,
            primaryContainer = sp.accentSoft,
            onPrimaryContainer = sp.accent,
            secondary = sp.teal,
            onSecondary = Color.White,
            tertiary = sp.orange,
            background = sp.bg,
            onBackground = sp.label,
            surface = sp.card,
            onSurface = sp.label,
            surfaceVariant = sp.card2,
            onSurfaceVariant = sp.label2,
            outline = sp.border,
            outlineVariant = sp.sep,
            error = sp.loss,
            errorContainer = sp.lossSoft,
            onErrorContainer = sp.loss,
        )
    } else {
        lightColorScheme(
            primary = sp.accentSolid,
            onPrimary = Color.White,
            primaryContainer = sp.accentSoft,
            onPrimaryContainer = sp.accent,
            secondary = sp.teal,
            onSecondary = Color.White,
            tertiary = sp.orange,
            background = sp.bg,
            onBackground = sp.label,
            surface = sp.card,
            onSurface = sp.label,
            surfaceVariant = sp.card2,
            onSurfaceVariant = sp.label2,
            outline = sp.border,
            outlineVariant = sp.sep,
            error = sp.loss,
            errorContainer = sp.lossSoft,
            onErrorContainer = sp.loss,
        )
    }

    CompositionLocalProvider(LocalSubPulseColors provides sp) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = SubPulseTypography,
            content = content,
        )
    }
}
