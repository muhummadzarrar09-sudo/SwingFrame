package app.swingframe.platform

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.swingframe.data.db.SwingDb
import app.swingframe.shared.R

/**
 * Application context holder — initialized once from MainActivity.onCreate
 * before any platform service (player, analyzer, database) is created.
 */
object AndroidContextHolder {
    private var context: Context? = null

    fun install(appContext: Context) {
        context = appContext.applicationContext
    }

    fun require(): Context =
        context ?: error("AndroidContextHolder.install() must be called from MainActivity.onCreate()")
}

// ---------------------------------------------------------------------------
// Video player surface
// ---------------------------------------------------------------------------

@Composable
actual fun VideoPlayerSurface(player: PlatformVideoPlayer, modifier: Modifier) {
    val exoPlayer = (player as AndroidVideoPlayer).exoPlayer
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                this.player = exoPlayer
                useController = false // The app builds its own custom controller
            }
        },
        modifier = modifier
    )
}

// ---------------------------------------------------------------------------
// System video picker (GetContent)
// ---------------------------------------------------------------------------

@Composable
actual fun rememberVideoPicker(onPicked: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { onPicked(it.toString()) }
    }
    return { launcher.launch("video/*") }
}

// ---------------------------------------------------------------------------
// Splash logo
// ---------------------------------------------------------------------------

@Composable
actual fun splashLogoPainter(): Painter = painterResource(R.drawable.app_logo)

// ---------------------------------------------------------------------------
// SQLDelight driver
// ---------------------------------------------------------------------------

actual fun createSwingDatabase(): SwingDb =
    SwingDb(
        AndroidSqliteDriver(
            schema = SwingDb.Schema,
            context = AndroidContextHolder.require(),
            name = "swingframe.db"
        )
    )
