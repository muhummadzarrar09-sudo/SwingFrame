package app.swingframe.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SwingFrameColorScheme = darkColorScheme(
    primary = MoonstoneBlue,
    onPrimary = BackgroundDark,
    secondary = DeepSpaceSparkle,
    tertiary = MustardGreen,
    background = BackgroundDark,
    surface = SurfaceDark,
    onBackground = LightGray,
    onSurface = LightGray,
    error = PhthaloGreen // Using this dark green for stylistic contrast
)

/**
 * Multiplatform theme. System-bar tinting (status bar colors) is handled
 * per platform — on Android it lives in MainActivity.
 */
@Composable
fun SwingFrameTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SwingFrameColorScheme,
        content = content
    )
}
