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

/** Radix Gray + Indigo light tokens matching app/src/design-tokens.css */
private fun lightSubPulseColors(redGain: Boolean): SubPulseColors {
    val green = Color(0xFF218358)
    val greenSoft = Color(0xFFE6F6EB)
    val red = Color(0xFFCE2C31)
    val redSoft = Color(0xFFFEEBEC)
    return SubPulseColors(
        isDark = false,
        bg = Color(0xFFFCFCFC),
        sidebar = Color(0xFFF9F9F9),
        card = Color(0xFFFFFFFF),
        card2 = Color(0xFFF3F4F6),
        border = Color(0xFFDCDDE0),
        sep = Color(0xFFEAECEF),
        fill = Color(0xFFEAECEF),
        label = Color(0xFF1C2024),
        label2 = Color(0xFF60646C),
        label3 = Color(0xFF8B8D98),
        accent = Color(0xFF3A5BC7),
        accentSolid = Color(0xFF4F46E5),
        accentSoft = Color(0xFFEDF2FE),
        gain = if (redGain) red else green,
        gainSoft = if (redGain) redSoft else greenSoft,
        loss = if (redGain) green else red,
        lossSoft = if (redGain) greenSoft else redSoft,
        orange = Color(0xFFCC4E00),
        orangeSoft = Color(0xFFFFF0E1),
        teal = Color(0xFF0D9488),
        statementBg = Color(0xFF16181D),
        statementCard = Color(0xFF21242C),
        statementBorder = Color(0xFF2F333E),
        statementText = Color(0xFFF8FAFC),
        statementMuted = Color(0xFF9CA3AF),
        chartInk = Color(0xFF1C2024),
        chartInk2 = Color(0xFF9CA3AF),
    )
}

/** Radix Gray-Dark + Indigo-Dark tokens matching app/src/design-tokens.css */
private fun darkSubPulseColors(redGain: Boolean): SubPulseColors {
    val green = Color(0xFF3DD68C)
    val greenSoft = Color(0xFF132E22)
    val red = Color(0xFFFF6369)
    val redSoft = Color(0xFF3B181C)
    return SubPulseColors(
        isDark = true,
        bg = Color(0xFF111113),
        sidebar = Color(0xFF16171A),
        card = Color(0xFF18191D),
        card2 = Color(0xFF212227),
        border = Color(0xFF2F3138),
        sep = Color(0xFF27292F),
        fill = Color(0xFF282A30),
        label = Color(0xFFEDEEF0),
        label2 = Color(0xFFA6AAB3),
        label3 = Color(0xFF797D86),
        accent = Color(0xFF849DFF),
        accentSolid = Color(0xFF5B63F6),
        accentSoft = Color(0xFF1E2544),
        gain = if (redGain) red else green,
        gainSoft = if (redGain) redSoft else greenSoft,
        loss = if (redGain) green else red,
        lossSoft = if (redGain) greenSoft else redSoft,
        orange = Color(0xFFFFA057),
        orangeSoft = Color(0xFF3A2414),
        teal = Color(0xFF2DD4BF),
        statementBg = Color(0xFF1C1E26),
        statementCard = Color(0xFF252834),
        statementBorder = Color(0xFF353949),
        statementText = Color(0xFFF8FAFC),
        statementMuted = Color(0xFF9CA3AF),
        chartInk = Color(0xFFEDEEF0),
        chartInk2 = Color(0xFF6B7280),
    )
}

val LocalSubPulseColors = staticCompositionLocalOf { lightSubPulseColors(false) }

/** Radix 10-color category palette matching --c1..--c10 in design-tokens.css */
val CategoryPalette = listOf(
    Color(0xFF3E63DD), // indigo
    Color(0xFFE5484D), // red
    Color(0xFF8E4EC6), // purple
    Color(0xFF30A46C), // green
    Color(0xFFF76B15), // orange
    Color(0xFF12A594), // teal
    Color(0xFFD6409F), // pink
    Color(0xFF5B5BD6), // iris
    Color(0xFF6E7781), // gray
    Color(0xFF978365), // gold
)

fun categoryColor(category: String): Color {
    val key = category.trim().lowercase()
    return when {
        key.contains("ai") || key.contains("智能") -> CategoryPalette[2]
        key.contains("服务器") || key.contains("vps") || key.contains("cloud") || key.contains("云") -> CategoryPalette[0]
        key.contains("域名") || key.contains("domain") -> CategoryPalette[5]
        key.contains("通信") || key.contains("手机") || key.contains("sim") || key.contains("phone") -> CategoryPalette[3]
        key.contains("影音") || key.contains("视频") || key.contains("音乐") || key.contains("media") || key.contains("娱乐") -> CategoryPalette[1]
        key.contains("办公") || key.contains("效率") || key.contains("work") -> CategoryPalette[7]
        key.contains("工具") || key.contains("tool") || key.contains("开发") -> CategoryPalette[0]
        key.contains("购物") || key.contains("会员") || key.contains("生活") -> CategoryPalette[4]
        key.contains("社交") || key.contains("学习") -> CategoryPalette[6]
        else -> CategoryPalette[abs(key.hashCode()) % CategoryPalette.size]
    }
}

private val SubPulseTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum"),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, fontFeatureSettings = "tnum"),
    headlineSmall = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
    titleMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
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
