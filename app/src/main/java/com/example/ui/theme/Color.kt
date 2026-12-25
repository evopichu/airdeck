package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.example.data.models.ThemePalette

// Restrained semantic signal tones
val StatusLive = Color(0xFF34D399)
val StatusWarning = Color(0xFFFBBF24)
val StatusError = Color(0xFFF87171)

private fun obsidianLight() = lightColorScheme(
    primary = Color(0xFF0A0C10),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9EDF3),
    onPrimaryContainer = Color(0xFF0A0C10),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFF64748B),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF0A0C10),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0A0C10),
    surfaceVariant = Color(0xFFEEF0F4),
    onSurfaceVariant = Color(0xFF5A6270),
    outline = Color(0xFFCBD2DC),
    outlineVariant = Color(0xFFE4E7EC)
)

private fun obsidianDark(amoled: Boolean) = darkColorScheme(
    primary = Color(0xFF7DD3FC),
    onPrimary = Color(0xFF061E2B),
    primaryContainer = Color(0xFF102A3A),
    onPrimaryContainer = Color(0xFFD6F1FF),
    secondary = Color(0xFFA5B4FC),
    onSecondary = Color(0xFF141840),
    secondaryContainer = Color(0xFF1E2242),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = Color(0xFF717A8C),
    background = if (amoled) Color(0xFF000000) else Color(0xFF08090C),
    onBackground = Color(0xFFF4F5F8),
    surface = if (amoled) Color(0xFF08090C) else Color(0xFF101217),
    onSurface = Color(0xFFF4F5F8),
    surfaceVariant = if (amoled) Color(0xFF12141A) else Color(0xFF171A22),
    onSurfaceVariant = Color(0xFF8C95A6),
    outline = Color(0xFF2B313D),
    outlineVariant = Color(0xFF1E222B)
)

private fun slateLight() = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF172554),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFF475569),
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF0D1321),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D1321),
    surfaceVariant = Color(0xFFE9EEF5),
    onSurfaceVariant = Color(0xFF515E72),
    outline = Color(0xFFC8D2E1),
    outlineVariant = Color(0xFFE1E6EF)
)

private fun slateDark(amoled: Boolean) = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF081D3D),
    primaryContainer = Color(0xFF132A4E),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF032333),
    secondaryContainer = Color(0xFF0D3044),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFF8B99B0),
    background = if (amoled) Color(0xFF000000) else Color(0xFF0A0F18),
    onBackground = Color(0xFFEDF1F8),
    surface = if (amoled) Color(0xFF090D14) else Color(0xFF111824),
    onSurface = Color(0xFFEDF1F8),
    surfaceVariant = if (amoled) Color(0xFF121824) else Color(0xFF182233),
    onSurfaceVariant = Color(0xFF8E9BB0),
    outline = Color(0xFF2B384E),
    outlineVariant = Color(0xFF1C2638)
)

private fun nordLight() = lightColorScheme(
    primary = Color(0xFF2E6B8A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD4EAF4),
    onPrimaryContainer = Color(0xFF0E2C3B),
    secondary = Color(0xFF5E81AC),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3ECF5),
    onSecondaryContainer = Color(0xFF1F3047),
    background = Color(0xFFECEFF4),
    onBackground = Color(0xFF262B36),
    surface = Color(0xFFF9FAFC),
    onSurface = Color(0xFF262B36),
    surfaceVariant = Color(0xFFE1E6EE),
    onSurfaceVariant = Color(0xFF4C566A),
    outline = Color(0xFFC2CBD6),
    outlineVariant = Color(0xFFD8DEE9)
)

private fun nordDark(amoled: Boolean) = darkColorScheme(
    primary = Color(0xFF88C0D0),
    onPrimary = Color(0xFF0E222A),
    primaryContainer = Color(0xFF203542),
    onPrimaryContainer = Color(0xFFD8F0F7),
    secondary = Color(0xFF81A1C1),
    onSecondary = Color(0xFF121F30),
    secondaryContainer = Color(0xFF253143),
    onSecondaryContainer = Color(0xFFDEE9F5),
    background = if (amoled) Color(0xFF000000) else Color(0xFF141820),
    onBackground = Color(0xFFECEFF4),
    surface = if (amoled) Color(0xFF090B0F) else Color(0xFF1C212C),
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = if (amoled) Color(0xFF13171E) else Color(0xFF252C3A),
    onSurfaceVariant = Color(0xFF9AA7BC),
    outline = Color(0xFF394254),
    outlineVariant = Color(0xFF272E3B)
)

private fun sageLight() = lightColorScheme(
    primary = Color(0xFF235C4C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3ECE4),
    onPrimaryContainer = Color(0xFF0B261E),
    secondary = Color(0xFF4F7265),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1ECE7),
    onSecondaryContainer = Color(0xFF1A2D25),
    background = Color(0xFFF3F6F4),
    onBackground = Color(0xFF151E19),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF151E19),
    surfaceVariant = Color(0xFFE5ECE8),
    onSurfaceVariant = Color(0xFF4B5C53),
    outline = Color(0xFFC0CFC6),
    outlineVariant = Color(0xFFDBE4DE)
)

private fun sageDark(amoled: Boolean) = darkColorScheme(
    primary = Color(0xFF6EE7B7),
    onPrimary = Color(0xFF042218),
    primaryContainer = Color(0xFF103428),
    onPrimaryContainer = Color(0xFFC9F8E6),
    secondary = Color(0xFF96C2AE),
    onSecondary = Color(0xFF10241A),
    secondaryContainer = Color(0xFF1A2D24),
    onSecondaryContainer = Color(0xFFD7EDE2),
    background = if (amoled) Color(0xFF000000) else Color(0xFF0A0F0D),
    onBackground = Color(0xFFEBF2EE),
    surface = if (amoled) Color(0xFF070A08) else Color(0xFF121815),
    onSurface = Color(0xFFEBF2EE),
    surfaceVariant = if (amoled) Color(0xFF101613) else Color(0xFF1A231F),
    onSurfaceVariant = Color(0xFF8FA499),
    outline = Color(0xFF2D3F36),
    outlineVariant = Color(0xFF1E2B24)
)

private fun amberLight() = lightColorScheme(
    primary = Color(0xFFA14B08),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFEF0C7),
    onPrimaryContainer = Color(0xFF3E1803),
    secondary = Color(0xFF785A3A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3EAE0),
    onSecondaryContainer = Color(0xFF312110),
    background = Color(0xFFF8F6F2),
    onBackground = Color(0xFF1D1812),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1D1812),
    surfaceVariant = Color(0xFFEDE8DF),
    onSurfaceVariant = Color(0xFF5F5447),
    outline = Color(0xFFD4C8B9),
    outlineVariant = Color(0xFFE6DED3)
)

private fun amberDark(amoled: Boolean) = darkColorScheme(
    primary = Color(0xFFFCD34D),
    onPrimary = Color(0xFF291700),
    primaryContainer = Color(0xFF3D2807),
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = Color(0xFFD9AE7E),
    onSecondary = Color(0xFF271808),
    secondaryContainer = Color(0xFF322416),
    onSecondaryContainer = Color(0xFFF5E5D3),
    background = if (amoled) Color(0xFF000000) else Color(0xFF0E0C0A),
    onBackground = Color(0xFFF5F0E9),
    surface = if (amoled) Color(0xFF090705) else Color(0xFF16130F),
    onSurface = Color(0xFFF5F0E9),
    surfaceVariant = if (amoled) Color(0xFF14110D) else Color(0xFF201B16),
    onSurfaceVariant = Color(0xFFA69A8B),
    outline = Color(0xFF3B3126),
    outlineVariant = Color(0xFF282119)
)

private fun plumLight() = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = Color(0xFF3B0764),
    background = Color(0xFFF6F5FA),
    onBackground = Color(0xFF161121),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161121),
    surfaceVariant = Color(0xFFECE8F5),
    onSurfaceVariant = Color(0xFF564B6B),
    outline = Color(0xFFCFC4E0),
    outlineVariant = Color(0xFFE3DCEF)
)

private fun plumDark(amoled: Boolean) = darkColorScheme(
    primary = Color(0xFFC4B5FD),
    onPrimary = Color(0xFF1B0E3F),
    primaryContainer = Color(0xFF2B1C54),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFDDD6FE),
    onSecondary = Color(0xFF261242),
    secondaryContainer = Color(0xFF311E4B),
    onSecondaryContainer = Color(0xFFF3E8FF),
    background = if (amoled) Color(0xFF000000) else Color(0xFF0C0A12),
    onBackground = Color(0xFFF0ECF8),
    surface = if (amoled) Color(0xFF07050B) else Color(0xFF14101D),
    onSurface = Color(0xFFF0ECF8),
    surfaceVariant = if (amoled) Color(0xFF110D19) else Color(0xFF1D182A),
    onSurfaceVariant = Color(0xFF9E92B8),
    outline = Color(0xFF362B4E),
    outlineVariant = Color(0xFF241C36)
)

fun colorSchemeFor(palette: ThemePalette, dark: Boolean, amoled: Boolean): ColorScheme {
    return when (palette) {
        ThemePalette.SLATE -> if (dark) slateDark(amoled) else slateLight()
        ThemePalette.OBSIDIAN -> if (dark) obsidianDark(amoled) else obsidianLight()
        ThemePalette.NORD -> if (dark) nordDark(amoled) else nordLight()
        ThemePalette.SAGE -> if (dark) sageDark(amoled) else sageLight()
        ThemePalette.AMBER -> if (dark) amberDark(amoled) else amberLight()
        ThemePalette.PLUM -> if (dark) plumDark(amoled) else plumLight()
    }
}

fun previewSwatchesFor(palette: ThemePalette): Triple<Color, Color, Color> = when (palette) {
    ThemePalette.SLATE -> Triple(Color(0xFF111824), Color(0xFF60A5FA), Color(0xFF38BDF8))
    ThemePalette.OBSIDIAN -> Triple(Color(0xFF08090C), Color(0xFF7DD3FC), Color(0xFFA5B4FC))
    ThemePalette.NORD -> Triple(Color(0xFF1C212C), Color(0xFF88C0D0), Color(0xFF81A1C1))
    ThemePalette.SAGE -> Triple(Color(0xFF121815), Color(0xFF6EE7B7), Color(0xFF96C2AE))
    ThemePalette.AMBER -> Triple(Color(0xFF16130F), Color(0xFFFCD34D), Color(0xFFD9AE7E))
    ThemePalette.PLUM -> Triple(Color(0xFF14101D), Color(0xFFC4B5FD), Color(0xFFDDD6FE))
}
