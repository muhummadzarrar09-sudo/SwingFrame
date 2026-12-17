package app.swingframe.presentation.root

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.swingframe.presentation.history.HistoryScreen
import app.swingframe.presentation.history.HistoryViewModel
import app.swingframe.presentation.splash.AppSplashScreen
import app.swingframe.presentation.video.VideoPlayerScreen
import app.swingframe.presentation.video.VideoPlayerViewModel
import app.swingframe.ui.theme.BackgroundDark
import app.swingframe.ui.theme.LightGray
import app.swingframe.ui.theme.MoonstoneBlue
import app.swingframe.ui.theme.SurfaceDark
import kotlinx.coroutines.delay

private enum class RootTab(val label: String, val glyph: String) {
    ANALYZE("ANALYZE", "▶"),
    PROGRESS("PROGRESS", "▲")
}

@Composable
fun SwingFrameRoot() {
    var showSplash by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(2500) // Show logo for 2.5 seconds
        showSplash = false
    }

    // ViewModels live at the root so tab switches never lose the analysis state.
    val videoViewModel: VideoPlayerViewModel = viewModel()
    val historyViewModel: HistoryViewModel = viewModel()

    if (showSplash) {
        AppSplashScreen()
        return
    }

    var tab by remember { mutableStateOf(RootTab.ANALYZE) }

    // Pause playback whenever the user leaves the Analyze tab.
    LaunchedEffect(tab) {
        if (tab != RootTab.ANALYZE) {
            videoViewModel.onIntent(app.swingframe.presentation.video.VideoPlayerIntent.PausePlayback)
        }
    }

    // Refresh history whenever the Progress tab is shown.
    LaunchedEffect(tab) {
        if (tab == RootTab.PROGRESS) historyViewModel.refresh()
    }

    Scaffold(
        containerColor = BackgroundDark,
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                RootTab.entries.forEach { current ->
                    val selected = tab == current
                    NavigationBarItem(
                        selected = selected,
                        onClick = { tab = current },
                        icon = {
                            Text(
                                text = current.glyph,
                                fontSize = 15.sp,
                                color = if (selected) MoonstoneBlue else LightGray.copy(alpha = 0.5f)
                            )
                        },
                        label = {
                            Text(
                                text = current.label,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Black else FontWeight.Medium,
                                letterSpacing = 1.sp
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MoonstoneBlue,
                            selectedTextColor = MoonstoneBlue,
                            unselectedIconColor = LightGray.copy(alpha = 0.5f),
                            unselectedTextColor = LightGray.copy(alpha = 0.5f),
                            indicatorColor = Color.Transparent
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (tab) {
                RootTab.ANALYZE -> VideoPlayerScreen(viewModel = videoViewModel)
                RootTab.PROGRESS -> HistoryScreen(viewModel = historyViewModel)
            }
        }
    }
}
