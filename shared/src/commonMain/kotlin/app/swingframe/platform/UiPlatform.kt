package app.swingframe.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter

/** Platform system file picker restricted to videos. Returns a launcher lambda. */
@Composable
expect fun rememberVideoPicker(onPicked: (String) -> Unit): () -> Unit

/** Splash logo (Android drawable today, composeResources later). */
@Composable
expect fun splashLogoPainter(): Painter
