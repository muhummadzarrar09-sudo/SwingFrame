package app.swingframe

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.swingframe.presentation.root.SwingFrameRoot
import app.swingframe.platform.AndroidContextHolder
import app.swingframe.ui.theme.SwingFrameTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Shared code creates platform services (player, analyzer, DB) lazily —
        // the application context must be available before the first composition.
        AndroidContextHolder.install(applicationContext)

        setContent {
            SwingFrameTheme {
                // System bar tinting lives here (per-platform concern).
                val view = LocalView.current
                if (!view.isInEditMode) {
                    // Read the color here: @Composable access is illegal inside SideEffect.
                    val statusBarColor = MaterialTheme.colorScheme.background.toArgb()
                    SideEffect {
                        val window = (view.context as Activity).window
                        window.statusBarColor = statusBarColor
                        WindowCompat.getInsetsController(window, view)
                            .isAppearanceLightStatusBars = false
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SwingFrameRoot()
                }
            }
        }
    }
}
