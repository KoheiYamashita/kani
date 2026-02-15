package jp.a0235.kani.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val KaniColorScheme = darkColorScheme(
    primary = KaniPrimary,
    onPrimary = KaniOnPrimary,
    surface = KaniSurface,
    onSurface = KaniOnSurface,
    surfaceVariant = KaniSurfaceVariant,
)

@Composable
fun KaniTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KaniColorScheme,
        content = content,
    )
}
