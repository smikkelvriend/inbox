package com.smikkelvriend.inbox.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Rustig, licht en strak: veel wit, één blauwe accentkleur, ronde vormen. */
data class ChatColors(
    val incoming: Color,
    val onIncoming: Color,
    val outgoing: Color,
    val onOutgoing: Color,
    val muted: Color,
    val divider: Color,
)

val Accent = Color(0xFF2C6BED)

private val LightChat = ChatColors(
    incoming = Color(0xFFE9E9EB), onIncoming = Color(0xFF1B1B1D),
    outgoing = Accent, onOutgoing = Color.White,
    muted = Color(0xFF6B6B70), divider = Color(0xFFE6E6E8),
)
private val DarkChat = ChatColors(
    incoming = Color(0xFF2C2C2E), onIncoming = Color(0xFFEDEDF0),
    outgoing = Color(0xFF3B73EE), onOutgoing = Color.White,
    muted = Color(0xFF9A9AA1), divider = Color(0xFF2A2A2D),
)

val LocalChatColors = staticCompositionLocalOf { LightChat }

@Composable
fun InboxTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFF8DAEF7), onPrimary = Color(0xFF0B1F4D),
        primaryContainer = Color(0xFF1E3A78), onPrimaryContainer = Color(0xFFDCE6FF),
        background = Color(0xFF121212), onBackground = Color(0xFFEDEDF0),
        surface = Color(0xFF121212), onSurface = Color(0xFFEDEDF0),
        surfaceVariant = Color(0xFF232326), onSurfaceVariant = Color(0xFFB4B4BB),
        surfaceContainer = Color(0xFF1C1C1E), surfaceContainerHigh = Color(0xFF232326),
        surfaceContainerHighest = Color(0xFF2C2C2E), outline = Color(0xFF3A3A3D),
        secondaryContainer = Color(0xFF2A3550), onSecondaryContainer = Color(0xFFDCE6FF),
    ) else lightColorScheme(
        primary = Accent, onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF0B1F4D),
        background = Color.White, onBackground = Color(0xFF1B1B1D),
        surface = Color.White, onSurface = Color(0xFF1B1B1D),
        surfaceVariant = Color(0xFFF2F2F4), onSurfaceVariant = Color(0xFF5E5E64),
        surfaceContainer = Color(0xFFF6F6F8), surfaceContainerHigh = Color(0xFFF0F0F2),
        surfaceContainerHighest = Color(0xFFE9E9EB), outline = Color(0xFFD5D5D9),
        secondaryContainer = Color(0xFFE3EBFD), onSecondaryContainer = Color(0xFF0B1F4D),
    )
    CompositionLocalProvider(LocalChatColors provides if (dark) DarkChat else LightChat) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
