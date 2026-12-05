package br.com.gestaoculturalpro.gcpshot.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

data class GcpThemeSpec(
    val id: String,
    val name: String,
    val tagline: String,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val border: Color,
    val accent: Color,
    val accentSecondary: Color,
    val textPrimary: Color,
    val textSecondary: Color
)

data class GcpExtendedColors(
    val spec: GcpThemeSpec,
    val heartRose: Color = Color(0xFFF43F5E),
    val ocrEmerald: Color = Color(0xFF10B981),
    val ocrCyan: Color = Color(0xFF06B6D4)
)

val LocalGcpColors = staticCompositionLocalOf {
    GcpExtendedColors(GCP_THEMES.first())
}

val GCP_THEMES: List<GcpThemeSpec> = listOf(
    // 4 Premium Dark Themes (parity with Desktop v0.9.0)
    GcpThemeSpec(
        id = "obsidian-violet",
        name = "GCP Obsidian",
        tagline = "Escuro assinatura com violeta luminoso",
        isDark = true,
        background = Color(0xFF0C0D14),
        surface = Color(0xFF151725),
        surfaceVariant = Color(0xFF1E2134),
        border = Color(0xFF2B2F4A),
        accent = Color(0xFF7B5CFA),
        accentSecondary = Color(0xFFB744FF),
        textPrimary = Color(0xFFF6F4FF),
        textSecondary = Color(0xFFA7A2C2)
    ),
    GcpThemeSpec(
        id = "midnight-ocean",
        name = "Midnight Sapphire",
        tagline = "Azul noturno profundo e ciano elétrico",
        isDark = true,
        background = Color(0xFF080F1D),
        surface = Color(0xFF101B30),
        surfaceVariant = Color(0xFF172744),
        border = Color(0xFF23385E),
        accent = Color(0xFF3B82F6),
        accentSecondary = Color(0xFF38BDF8),
        textPrimary = Color(0xFFF0F7FF),
        textSecondary = Color(0xFF9AB4D6)
    ),
    GcpThemeSpec(
        id = "emerald-noir",
        name = "Emerald Studio",
        tagline = "Grafite floresta com esmeralda vibrante",
        isDark = true,
        background = Color(0xFF081210),
        surface = Color(0xFF10201C),
        surfaceVariant = Color(0xFF172F29),
        border = Color(0xFF23453D),
        accent = Color(0xFF10B981),
        accentSecondary = Color(0xFF34D399),
        textPrimary = Color(0xFFECFDF5),
        textSecondary = Color(0xFF9AC5B6)
    ),
    GcpThemeSpec(
        id = "amber-carbon",
        name = "Carbon Gold",
        tagline = "Carbono fosco com ouro acetinado",
        isDark = true,
        background = Color(0xFF101014),
        surface = Color(0xFF1B1A20),
        surfaceVariant = Color(0xFF26242D),
        border = Color(0xFF3A3744),
        accent = Color(0xFFF59E0B),
        accentSecondary = Color(0xFFFBBF24),
        textPrimary = Color(0xFFFAF7F0),
        textSecondary = Color(0xFFB8B0A0)
    ),
    // 4 Premium Light Themes (parity with Desktop v0.9.0)
    GcpThemeSpec(
        id = "alabaster-violet",
        name = "Alabaster Pro",
        tagline = "Claro cristalino com acento violeta",
        isDark = false,
        background = Color(0xFFF5F6FB),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFECEFF8),
        border = Color(0xFFDDE1F0),
        accent = Color(0xFF5F42EB),
        accentSecondary = Color(0xFF8B5CF6),
        textPrimary = Color(0xFF131426),
        textSecondary = Color(0xFF5B607A)
    ),
    GcpThemeSpec(
        id = "nordic-frost",
        name = "Nordic Frost",
        tagline = "Branco gelo minimalista com safira",
        isDark = false,
        background = Color(0xFFF1F5F9),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE2E8F0),
        border = Color(0xFFCBD5E1),
        accent = Color(0xFF2563EB),
        accentSecondary = Color(0xFF0EA5E9),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569)
    ),
    GcpThemeSpec(
        id = "warm-sand",
        name = "Atelier Sand",
        tagline = "Papel quente editorial com âmbar",
        isDark = false,
        background = Color(0xFFFAF7F2),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFF3ECE2),
        border = Color(0xFFE5DAC9),
        accent = Color(0xFFD97706),
        accentSecondary = Color(0xFFEA580C),
        textPrimary = Color(0xFF1F1914),
        textSecondary = Color(0xFF6B5E52)
    ),
    GcpThemeSpec(
        id = "sage-paper",
        name = "Botanical Mist",
        tagline = "Sálvia suave e verde esmeralda",
        isDark = false,
        background = Color(0xFFF2F7F4),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE3EFE8),
        border = Color(0xFFCDE0D5),
        accent = Color(0xFF059669),
        accentSecondary = Color(0xFF10B981),
        textPrimary = Color(0xFF0F2119),
        textSecondary = Color(0xFF476357)
    )
)

fun gcpThemeById(id: String): GcpThemeSpec =
    GCP_THEMES.firstOrNull { it.id == id } ?: GCP_THEMES.first()

private fun GcpThemeSpec.toMaterialScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = accentSecondary,
        onSecondary = Color.White,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = textSecondary,
        outline = border,
        outlineVariant = border.copy(alpha = 0.65f)
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = accentSecondary,
        onSecondary = Color.White,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = textSecondary,
        outline = border,
        outlineVariant = border.copy(alpha = 0.75f)
    )
}

private val GcpTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun GcpShotTheme(
    themeId: String,
    content: @Composable () -> Unit
) {
    val spec = gcpThemeById(themeId)
    val extended = GcpExtendedColors(spec = spec)
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !spec.isDark
                isAppearanceLightNavigationBars = !spec.isDark
            }
        }
    }

    CompositionLocalProvider(LocalGcpColors provides extended) {
        MaterialTheme(
            colorScheme = spec.toMaterialScheme(),
            typography = GcpTypography,
            content = content
        )
    }
}
