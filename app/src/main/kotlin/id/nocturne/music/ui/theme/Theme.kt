package id.nocturne.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NocturneDarkColors = darkColorScheme(
    primary = Moonlight,
    onPrimary = BrandInk,
    background = BrandInk,
    onBackground = BrandPaper,
    surface = BrandInk,
    onSurface = BrandPaper,
    surfaceVariant = SurfaceRaised,
    onSurfaceVariant = MutedInk,
)

@Composable
fun NocturneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NocturneDarkColors,
        typography = NocturneTypography,
        content = content,
    )
}
