package dev.slixcatalog.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.slixcatalog.app.data.prefs.AccentPalette
import dev.slixcatalog.app.data.prefs.ThemeMode

private val SlixShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

private val SlixTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun SlixCatalogTheme(
    themeMode: ThemeMode,
    accentPalette: AccentPalette,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val accent = accentPalette.toAccentColors()

    val colors = if (useDark) {
        darkColorScheme(
            primary = accent.primaryDark,
            onPrimary = Color(0xFF1F1212),
            primaryContainer = accent.primaryContainerDark,
            onPrimaryContainer = accent.onPrimaryContainerDark,
            secondary = accent.primaryDark,
            secondaryContainer = DarkSurfaceVariant,
            onSecondaryContainer = DarkOnSurface,
            background = DarkBackground,
            onBackground = DarkOnSurface,
            surface = DarkCardSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceMuted,
            outline = DarkOutline,
            outlineVariant = DarkOutline,
        )
    } else {
        lightColorScheme(
            primary = accent.primary,
            onPrimary = Color.White,
            primaryContainer = accent.primaryContainerLight,
            onPrimaryContainer = accent.onPrimaryContainerLight,
            secondary = accent.primary,
            secondaryContainer = WarmSurfaceVariant,
            onSecondaryContainer = WarmOnSurface,
            background = CreamBackground,
            onBackground = WarmOnSurface,
            surface = PureCardSurface,
            onSurface = WarmOnSurface,
            surfaceVariant = WarmSurfaceVariant,
            onSurfaceVariant = WarmOnSurfaceMuted,
            outline = WarmOutline,
            outlineVariant = WarmOutline,
        )
    }

    MaterialTheme(
        colorScheme = colors,
        typography = SlixTypography,
        shapes = SlixShapes,
        content = content,
    )
}
