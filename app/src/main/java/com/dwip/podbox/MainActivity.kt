package com.dwip.podbox

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.dwip.podbox.ui.DiscoverScreen
import com.dwip.podbox.ui.HomeScreen
import com.dwip.podbox.ui.LibraryScreen
import com.dwip.podbox.ui.MiniPlayer
import com.dwip.podbox.ui.OnboardingScreen
import com.dwip.podbox.ui.Palette
import com.dwip.podbox.ui.PlayerScreen
import com.dwip.podbox.ui.PodBoxBottomBar
import com.dwip.podbox.ui.PodBoxTab
import com.dwip.podbox.ui.PodBoxTheme
import com.dwip.podbox.ui.PodcastDetailScreen
import com.dwip.podbox.ui.SearchScreen
import com.dwip.podbox.ui.SettingsScreen

class MainActivity : ComponentActivity() {

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onStop() {
        super.onStop()
        // Remember exactly where the episode was so the next launch resumes in place.
        com.dwip.podbox.play.PlayerHub.saveProgress()
    }

    override fun onDestroy() {
        com.dwip.podbox.play.PlayerHub.saveProgress()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Transparent system bars with light icons on our dark canvas.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val appState = AppState(applicationContext)

        setContent {
            PodBoxTheme {
                PodBoxRoot(appState)
            }
        }
    }
}

@Composable
private fun PodBoxRoot(app: AppState) {
    LaunchedEffect(Unit) { app.start() }

    if (!app.onboarded) {
        OnboardingScreen(app = app, onDone = { })
        return
    }

    var tab by remember { mutableStateOf(PodBoxTab.Home) }
    var showPlayer by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showDetail by remember { mutableStateOf(false) }
    val glassBackdrop = rememberLayerBackdrop()

    BackHandler(enabled = showPlayer || showSettings || showDetail) {
        when {
            showPlayer -> showPlayer = false
            showSettings -> showSettings = false
            showDetail -> showDetail = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Palette.backgroundTop, Palette.background, Palette.background)
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(glassBackdrop),
            ) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 24 }) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 24 })
                    },
                    label = "tab",
                ) { selected ->
                    when (selected) {
                        PodBoxTab.Home -> HomeScreen(
                            app = app,
                            onOpenPlayer = { showPlayer = true },
                            onOpenPodcast = { podcast ->
                                app.openPodcast(podcast)
                                showDetail = true
                            },
                            onOpenSettings = { showSettings = true },
                            onGoSearch = { tab = PodBoxTab.Search },
                        )
                        PodBoxTab.Discover -> DiscoverScreen(
                            app = app,
                            onOpenPodcast = { podcast ->
                                app.openPodcast(podcast)
                                showDetail = true
                            },
                        )
                        PodBoxTab.Search -> SearchScreen(
                            app = app,
                            onOpenPodcast = { podcast ->
                                app.openPodcast(podcast)
                                showDetail = true
                            },
                        )
                        PodBoxTab.Library -> LibraryScreen(
                            app = app,
                            onOpenPodcast = { podcast ->
                                app.openPodcast(podcast)
                                showDetail = true
                            },
                            onOpenPlayer = { showPlayer = true },
                            onOpenSettings = { showSettings = true },
                            onGoDiscover = { tab = PodBoxTab.Discover },
                        )
                    }
                }
            }

            if (!showDetail) {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        MiniPlayer(onOpen = { showPlayer = true }, backdrop = glassBackdrop)
                        PodBoxBottomBar(
                            current = tab,
                            onSelect = { tab = it },
                            backdrop = glassBackdrop,
                        )
                    }
                }
            }
        }

        // ----------------------------------------------------------- podcast detail
        AnimatedVisibility(
            visible = showDetail,
            enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(tween(220)),
            exit = slideOutVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)) { it / 3 } + fadeOut(tween(180)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Palette.background)
            ) {
                Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                    PodcastDetailScreen(
                        app = app,
                        onBack = { showDetail = false },
                        onOpenPlayer = { showPlayer = true },
                    )
                }
            }
        }

        // ----------------------------------------------------------- now playing
        AnimatedVisibility(
            visible = showPlayer,
            enter = slideInVertically(spring(dampingRatio = 1f, stiffness = 195f)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(180)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                PlayerScreen(app = app, onClose = { showPlayer = false })
            }
        }

        // ----------------------------------------------------------- settings
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInVertically(spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)) { it / 4 } + fadeIn(tween(200)),
            exit = slideOutVertically(spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMedium)) { it / 4 } + fadeOut(tween(160)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Palette.background)
            ) {
                Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                    SettingsScreen(app = app, onBack = { showSettings = false })
                }
            }
        }
    }
}
