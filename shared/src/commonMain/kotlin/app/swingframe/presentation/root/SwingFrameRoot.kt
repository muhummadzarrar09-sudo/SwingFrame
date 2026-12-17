package app.swingframe.presentation.root

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.navigation3.runtime.NavDisplay
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import app.swingframe.presentation.history.HistoryScreen
import app.swingframe.presentation.history.HistoryViewModel
import app.swingframe.presentation.splash.AppSplashScreen
import app.swingframe.presentation.video.VideoPlayerIntent
import app.swingframe.presentation.video.VideoPlayerScreen
import app.swingframe.presentation.video.VideoPlayerViewModel
import app.swingframe.ui.theme.BackgroundDark
import app.swingframe.ui.theme.LightGray
import app.swingframe.ui.theme.MoonstoneBlue
import app.swingframe.ui.theme.SurfaceDark
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

/** Root destinations — navigation3 back-stack keys (tab = back stack swap). */
@Serializable
sealed interface RootTab : NavKey {
    @Serializable
    data object Analyze : RootTab

    @Serializable
    data object Progress : RootTab
}

private val ROOT_TABS = listOf(
    RootTab.Analyze to ("ANALYZE" to "▶"),
    RootTab.Progress to ("PROGRESS" to "▲")
)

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

    val backStack = rememberNavBackStack<RootTab>(RootTab.Analyze)
    val currentTab = backStack.lastOrNull()

    // Pause playback whenever the user leaves the Analyze tab.
    LaunchedEffect(currentTab) {
        if (currentTab != RootTab.Analyze) {
            videoViewModel.onIntent(VideoPlayerIntent.PausePlayback)
        }
    }

    // Refresh history whenever the Progress tab is shown.
    LaunchedEffect(currentTab) {
        if (currentTab == RootTab.Progress) historyViewModel.refresh()
    }

    Scaffold(
        containerColor = BackgroundDark,
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                ROOT_TABS.forEach { (tab, meta) ->
                    val (label, glyph) = meta
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            // Tab switch = back-stack swap (clear + push).
                            if (!selected) {
                                backStack.clear()
                                backStack.add(tab)
                            }
                        },
                        icon = {
                            Text(
                                text = glyph,
                                fontSize = 15.sp,
                                color = if (selected) MoonstoneBlue else LightGray.copy(alpha = 0.5f)
                            )
                        },
                        label = {
                            Text(
                                text = label,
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
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeLastOrNull() },
                modifier = Modifier.fillMaxSize(),
                entryProvider = entryProvider {
                    entry<RootTab.Analyze> {
                        VideoPlayerScreen(viewModel = videoViewModel)
                    }
                    entry<RootTab.Progress> {
                        HistoryScreen(viewModel = historyViewModel)
                    }
                }
            )
        }
    }
}
