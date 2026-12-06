package dev.slixcatalog.app.ui.theme

import androidx.compose.ui.graphics.Color
import dev.slixcatalog.app.data.prefs.AccentPalette

// Warm, toy-box light palette
val CreamBackground = Color(0xFFFAF7F2)
val PureCardSurface = Color(0xFFFFFFFF)
val WarmSurfaceVariant = Color(0xFFF1EAE0)
val WarmOutline = Color(0xFFDDD4C7)
val WarmOnSurface = Color(0xFF231D19)
val WarmOnSurfaceMuted = Color(0xFF6A6058)
val PedestalLight = Color(0xFFF4EFE7)

// Cozy dark palette
val DarkBackground = Color(0xFF161412)
val DarkCardSurface = Color(0xFF221F1C)
val DarkSurfaceVariant = Color(0xFF2E2A26)
val DarkOutline = Color(0xFF443E38)
val DarkOnSurface = Color(0xFFF5EFE8)
val DarkOnSurfaceMuted = Color(0xFFB5ABA0)
val PedestalDark = Color(0xFFF3EEE7) // Soft light pedestal so product PNG/JPEGs pop cleanly in dark mode

// Semantic colors
val SuccessGreen = Color(0xFF2E8B57)
val SuccessContainerLight = Color(0xFFE5F6EC)
val SuccessContainerDark = Color(0xFF1A3A28)
val WarningAmber = Color(0xFFC87A14)
val WarningContainerLight = Color(0xFFFFF3DF)
val WarningContainerDark = Color(0xFF3E2D12)
val StarGold = Color(0xFFE6A700)

data class AccentColors(
    val primary: Color,
    val primaryContainerLight: Color,
    val onPrimaryContainerLight: Color,
    val primaryDark: Color,
    val primaryContainerDark: Color,
    val onPrimaryContainerDark: Color,
)

fun AccentPalette.toAccentColors(): AccentColors = when (this) {
    AccentPalette.WARM_RED -> AccentColors(
        primary = Color(0xFFE0454A),
        primaryContainerLight = Color(0xFFFFE5E6),
        onPrimaryContainerLight = Color(0xFF6B1418),
        primaryDark = Color(0xFFFF7D80),
        primaryContainerDark = Color(0xFF5A1D20),
        onPrimaryContainerDark = Color(0xFFFFDADA),
    )
    AccentPalette.OCEAN_BLUE -> AccentColors(
        primary = Color(0xFF2B7CD3),
        primaryContainerLight = Color(0xFFE1F0FF),
        onPrimaryContainerLight = Color(0xFF0E3969),
        primaryDark = Color(0xFF79B8FF),
        primaryContainerDark = Color(0xFF163A61),
        onPrimaryContainerDark = Color(0xFFD6EAFF),
    )
    AccentPalette.BERRY_PINK -> AccentColors(
        primary = Color(0xFFD64587),
        primaryContainerLight = Color(0xFFFFE4F0),
        onPrimaryContainerLight = Color(0xFF661239),
        primaryDark = Color(0xFFFF86BA),
        primaryContainerDark = Color(0xFF5A1938),
        onPrimaryContainerDark = Color(0xFFFFD8EA),
    )
    AccentPalette.GRAPE_PURPLE -> AccentColors(
        primary = Color(0xFF7A4FD1),
        primaryContainerLight = Color(0xFFEEE6FF),
        onPrimaryContainerLight = Color(0xFF361970),
        primaryDark = Color(0xFFB594FF),
        primaryContainerDark = Color(0xFF382068),
        onPrimaryContainerDark = Color(0xFFE8DDFF),
    )
    AccentPalette.LEAF_GREEN -> AccentColors(
        primary = Color(0xFF2E945D),
        primaryContainerLight = Color(0xFFE0F5E9),
        onPrimaryContainerLight = Color(0xFF0F4A2A),
        primaryDark = Color(0xFF6CD49B),
        primaryContainerDark = Color(0xFF16472C),
        onPrimaryContainerDark = Color(0xFFD4F5E2),
    )
    AccentPalette.SLATE_GRAY -> AccentColors(
        primary = Color(0xFF525E6B),
        primaryContainerLight = Color(0xFFE6ECF2),
        onPrimaryContainerLight = Color(0xFF222A33),
        primaryDark = Color(0xFF9FB0C2),
        primaryContainerDark = Color(0xFF2B343D),
        onPrimaryContainerDark = Color(0xFFDDE6F0),
    )
}
