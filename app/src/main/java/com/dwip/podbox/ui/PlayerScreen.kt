package com.dwip.podbox.ui

import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Cue
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Transcripts
import com.dwip.podbox.play.PlayerHub
import com.dwip.podbox.play.PlayerUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class SheetTab { TRANSCRIPT, QUEUE, NOTES }

// BitChord motion tokens
private const val SLIDE_STIFFNESS = 195f
private val sheetHeightSpring = spring<Dp>(dampingRatio = 1f, stiffness = SLIDE_STIFFNESS)
private val sheetSlide = spring<IntOffset>(dampingRatio = 1f, stiffness = SLIDE_STIFFNESS)
private val pausedSpring = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)
private val playPauseSpring = spring<Float>(dampingRatio = 0.68f, stiffness = 170f)
private val colorSpec = tween<Color>(650, easing = FastOutSlowInEasing)

private data class ArtworkColors(
    val vibrant: Color = Color(0xFF3A2A24),
    val deep: Color = Color(0xFF140F0E),
)

@Composable
fun PlayerScreen(
    app: AppState,
    onClose: () -> Unit,
) {
    val ui by PlayerHub.ui.collectAsState()
    val episode = ui.episode
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf<SheetTab?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var audioOpen by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var ambient by remember { mutableStateOf(false) }
    var sleepRemaining by remember { mutableStateOf(PlayerHub.sleepRemainingMs()) }
    var bookmarkRevision by remember { mutableStateOf(0) }

    BackHandler {
        when {
            ambient -> ambient = false
            menuOpen -> menuOpen = false
            audioOpen -> audioOpen = false
            showBookmarks -> showBookmarks = false
            showSleepDialog -> showSleepDialog = false
            activeTab != null -> activeTab = null
            else -> onClose()
        }
    }

    val playerBackdrop = rememberLayerBackdrop()
    val colors = rememberArtworkColors(episode?.podcastArtwork)
    val vibrant by animateColorAsState(colors.vibrant, colorSpec, label = "vibrant")
    val deep by animateColorAsState(colors.deep, colorSpec, label = "deep")
    val breatheTransition = rememberInfiniteTransition(label = "artworkGlow")
    val breathe by breatheTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Reverse),
        label = "glow",
    )

    LaunchedEffect(episode?.id) {
        if (episode != null) {
            app.loadChapters(episode)
            if (app.transcriptEpisode?.id != episode.id || app.transcriptCues.isEmpty()) {
                app.loadTranscript(episode)
            }
        }
        activeTab = null
        ambient = false
        menuOpen = false
        audioOpen = false
        showSleepDialog = false
        showBookmarks = false
    }
    // Settings changes (e.g. toggling captions) must not yank the transcript sheet closed.
    LaunchedEffect(app.settingsRevision) {
        val ep = episode ?: return@LaunchedEffect
        app.loadChapters(ep)
        if (app.transcriptEpisode?.id != ep.id || app.transcriptCues.isEmpty()) {
            app.loadTranscript(ep)
        }
    }
    LaunchedEffect(ui.sleepEndsAtMs) {
        sleepRemaining = PlayerHub.sleepRemainingMs()
        while (sleepRemaining > 0L) {
            delay(1000)
            sleepRemaining = PlayerHub.sleepRemainingMs()
        }
    }

    val cues = app.transcriptCues
    // Always resolved straight from the current playhead, so a seek can never leave stale
    // captions on screen.
    val activeCue: Cue? = cues.getOrNull(Transcripts.activeIndex(cues, ui.positionMs))
    val bookmarkCount = remember(episode?.id, bookmarkRevision) {
        app.bookmarksFor(episode?.id ?: "").size
    }

    // Full-screen player surface. No downward sheet-drag: the down chevron / Back closes it,
    // so there is never a black underlay revealed by dragging.
    Box(Modifier.fillMaxSize()) {
        // Rich artwork-derived mesh + blurred cover backdrop (full-bleed under status bar).
        Box(Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                lerp(vibrant, Color.White, 0.10f),
                                vibrant,
                                deep,
                                Color.Black,
                            )
                        )
                    ),
            )
            if (!episode?.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode?.podcastArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.35f * breathe
                            scaleY = 1.35f * breathe
                            alpha = 0.78f
                        }
                        .blur(56.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.18f),
                            0.45f to deep.copy(alpha = 0.28f),
                            1f to deep.copy(alpha = 0.90f),
                        )
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            if (episode == null) {
                Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nothing playing", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = onClose) { Text("Close", color = Palette.primary) }
                    }
                }
                return@Column
            }

            if (ambient) {
                AmbientBody(
                    app = app,
                    ui = ui,
                    episode = episode,
                    activeCue = activeCue,
                    onExit = { ambient = false },
                )
            } else {
                PlayerTopBar(
                    episode = episode,
                    onClose = onClose,
                    captionsOn = app.captionsEnabled,
                    onToggleCC = { app.applyCaptionsEnabled(!app.captionsEnabled) },
                    onMenu = { menuOpen = true },
                )

                Box(Modifier.fillMaxWidth().weight(1f)) {
                    MainBody(
                        app = app,
                        ui = ui,
                        episode = episode,
                        activeCue = activeCue,
                        onMenu = { menuOpen = true },
                        onToggleAmbient = { ambient = true },
                    )
                }

                PlayerControls(
                    app = app,
                    ui = ui,
                    sleepActive = sleepRemaining > 0 || app.stopAtEpisodeEnd,
                    onSleep = { showSleepDialog = true },
                )

                if (activeTab != SheetTab.TRANSCRIPT) {
                    PlayerBottomSheet(
                        app = app,
                        ui = ui,
                        episode = episode,
                        activeTab = activeTab,
                        onTab = { activeTab = it },
                    )
                }
            }
        }

        // Transcript is a true full-screen surface (swipe up / CC button), with only
        // upward entry — no downward drag that could expose a black underlay.
        AnimatedVisibility(
            visible = activeTab == SheetTab.TRANSCRIPT && episode != null,
            enter = slideInVertically(sheetSlide) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize(),
        ) {
            FullScreenTranscript(
                app = app,
                ui = ui,
                episode = episode ?: return@AnimatedVisibility,
                activeCue = activeCue,
                tint = lerp(deep, Color.Black, 0.28f),
                onClose = { activeTab = null },
                onTab = { activeTab = it },
                onAudioOutput = { audioOpen = true },
            )
        }

        // ------------------------------------------------------------ overflow menu
        AnimatedVisibility(
            visible = menuOpen && episode != null,
            enter = slideInVertically(sheetSlide) { it / 3 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(160)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = { menuOpen = false }),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 16.dp)
                        .fillMaxWidth()
                        .liquidGlass(playerBackdrop, radius = 30, frosted = true)
                        .clickable { }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                ) {
                    SheetHandle()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        val fav = app.isFavourite(episode?.id ?: "")
                        MenuTopAction(
                            icon = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            label = if (fav) "Liked" else "Like",
                            onClick = { episode?.let { app.toggleFavourite(it) } },
                        )
                        MenuTopAction(Icons.Rounded.BookmarkAdd, "Bookmark") {
                            PlayerHub.addBookmark()
                            bookmarkRevision++
                        }
                        MenuTopAction(Icons.Rounded.Share, "Share") {
                            val ep = episode ?: return@MenuTopAction
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, ep.title)
                                putExtra(Intent.EXTRA_TEXT, "${ep.title} — ${ep.podcastTitle}\n${ep.audioUrl}")
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, "Share episode")) }
                            menuOpen = false
                        }
                    }
                    SheetDivider()
                    MenuRow(Icons.Rounded.Headphones, "Audio output", connectedAudioSummary(context)) {
                        menuOpen = false
                        audioOpen = true
                    }
                    MenuRow(Icons.Rounded.Loop, "Playback speed", "${ui.speed}×") {
                        val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
                        val current = speeds.indexOfFirst { abs(it - ui.speed) < 0.01f }.coerceAtLeast(0)
                        PlayerHub.setSpeed(speeds[(current + 1) % speeds.size])
                    }
                    MenuRow(
                        Icons.Rounded.Bedtime,
                        "Sleep timer",
                        when {
                            app.stopAtEpisodeEnd -> "End of episode"
                            sleepRemaining > 0 -> formatClock(sleepRemaining)
                            else -> "Off"
                        },
                    ) {
                        menuOpen = false
                        showSleepDialog = true
                    }
                    MenuRow(
                        Icons.Rounded.BookmarkAdd,
                        "Bookmarks",
                        "$bookmarkCount saved in this episode",
                    ) {
                        menuOpen = false
                        showBookmarks = true
                    }
                    MenuRow(Icons.Rounded.MenuBook, "Chapters", if (app.chapters.isEmpty()) "No chapter markers" else "${app.chapters.size} chapters") {
                        menuOpen = false
                        activeTab = SheetTab.NOTES
                    }
                    MenuRow(Icons.Rounded.QueueMusic, "Add to queue", "Save this episode for later") {
                        episode?.let { app.addToQueue(it) }
                        menuOpen = false
                    }
                }
            }
        }

        // ------------------------------------------------------------ real audio output sheet
        AnimatedVisibility(
            visible = audioOpen && episode != null,
            enter = slideInVertically(sheetSlide) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(160)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = { audioOpen = false }),
            ) {
                AudioOutputSheet(
                    backdrop = playerBackdrop,
                    ui = ui,
                    onClose = { audioOpen = false },
                )
            }
        }
    }

    if (showSleepDialog) {
        SleepDialog(
            remainingMs = sleepRemaining,
            activeMinutes = app.store.sleepTimerMinutes,
            endOfEpisode = app.stopAtEpisodeEnd,
            onPick = { minutes ->
                app.clearSleepEndOfEpisode()
                app.store.sleepTimerMinutes = minutes
                PlayerHub.startSleepTimer(minutes)
                showSleepDialog = false
            },
            onEndOfEpisode = {
                app.setSleepEndOfEpisode()
                showSleepDialog = false
            },
            onCancelTimer = {
                PlayerHub.cancelSleepTimer()
                app.store.sleepTimerMinutes = 0
                app.clearSleepEndOfEpisode()
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (showBookmarks && episode != null) {
        BookmarksDialog(
            app = app,
            episode = episode,
            onClose = { showBookmarks = false },
            onChanged = { bookmarkRevision++ },
        )
    }
}

// ------------------------------------------------------------------ top bar

@Composable
private fun PlayerTopBar(
    episode: Episode,
    onClose: () -> Unit,
    captionsOn: Boolean,
    onToggleCC: () -> Unit,
    onMenu: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopIcon(Icons.Rounded.KeyboardArrowDown, "Minimize player", onClose)
        TopIcon(
            icon = Icons.Rounded.ClosedCaption,
            contentDescription = if (captionsOn) "Turn captions off" else "Turn captions on",
            onClick = onToggleCC,
            active = captionsOn,
        )
        Text(
            text = "NOW PLAYING",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp),
            color = Color.White.copy(alpha = 0.82f),
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        TopIcon(Icons.Rounded.Share, "Share", onClick = {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, episode.title)
                putExtra(Intent.EXTRA_TEXT, "${episode.title} — ${episode.podcastTitle}\n${episode.audioUrl}")
            }
            runCatching { context.startActivity(Intent.createChooser(send, "Share episode")) }
        })
        TopIcon(Icons.Rounded.MoreHoriz, "More options", onMenu)
    }
}

@Composable
private fun TopIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .bouncyClickable(onClick = onClick, pressedScale = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (active) Palette.primary else Color.White,
            modifier = Modifier.size(25.dp),
        )
    }
}

// ------------------------------------------------------------------ artwork, CC overlay & credits

@Composable
private fun MainBody(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    activeCue: Cue?,
    onMenu: () -> Unit,
    onToggleAmbient: () -> Unit,
) {
    val pausedScale by animateFloatAsState(
        targetValue = if (ui.isPlaying) 1f else 0.88f,
        animationSpec = pausedSpring,
        label = "pausedArt",
    )
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxW = (maxWidth - 16.dp).coerceAtLeast(80.dp)
            val maxH = (maxHeight - 12.dp).coerceAtLeast(80.dp)
            val size = minOf(maxW, maxH).coerceAtMost(maxW)
            Box(
                modifier = Modifier
                    .size(size)
                    .graphicsLayer { scaleX = pausedScale; scaleY = pausedScale }
                    .shadow(18.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1C1E))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    // Double-tap the artwork to enter ambient mode. Horizontal drags are swallowed
                    // so nothing on the artwork can change episodes.
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { onToggleAmbient() })
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ -> change.consume() }
                    },
            ) {
                if (!episode.podcastArtwork.isNullOrBlank()) {
                    AsyncImage(
                        model = episode.podcastArtwork,
                        contentDescription = episode.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Live, time-synced captions over the artwork.
                if (app.captionsEnabled && activeCue != null) {
                    AnimatedContent(
                        targetState = activeCue.text,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "ccOverlay",
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(14.dp),
                    ) { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = episode.podcastTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val fav = app.isFavourite(episode.id)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = { app.toggleFavourite(episode) }, pressedScale = 0.88f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Like",
                    tint = if (fav) Palette.primary else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ ambient mode

/**
 * Distraction-free mode: the artwork fills the top 40% of the screen and the transcript (same
 * line-by-line style as the normal transcript sheet, auto-centred on the spoken line) fills the
 * lower 60%. No controls — double-tap the artwork or press back to leave.
 */
@Composable
private fun AmbientBody(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    activeCue: Cue?,
    onExit: () -> Unit,
) {
    val paragraphs = app.transcriptParagraphs
    val activeParagraph = remember(paragraphs, ui.positionMs) {
        val byTime = paragraphs.indexOfLast { it.startMs <= ui.positionMs }
        if (byTime >= 0) byTime else -1
    }
    val listState = rememberLazyListState()
    val lastLineTap = remember { mutableStateOf(0L) }
    LaunchedEffect(activeParagraph) {
        val justTapped = System.currentTimeMillis() - lastLineTap.value < 2500L
        if (activeParagraph >= 0 && !justTapped && !listState.isScrollInProgress) {
            runCatching { centerItem(listState, activeParagraph) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Artwork — top 40% of the screen.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.4f)
                .statusBarsPadding()
                .padding(horizontal = 26.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .shadow(18.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1C1C1E))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { onExit() })
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ -> change.consume() }
                    },
            ) {
                if (!episode.podcastArtwork.isNullOrBlank()) {
                    AsyncImage(
                        model = episode.podcastArtwork,
                        contentDescription = episode.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Transcript — bottom 60%, same look as the transcript sheet.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.6f)
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(Color.Black.copy(alpha = 0.34f))
                .padding(top = 10.dp),
        ) {
            when {
                paragraphs.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = when {
                                app.transcriptLoading -> app.transcriptStatus ?: "Transcribing on device…"
                                !app.captionsEnabled -> "Captions are off — double-tap the artwork to go back"
                                else -> app.transcriptMessage ?: "No captions yet — double-tap the artwork to go back"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.62f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 28.dp),
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    ) {
                        items(paragraphs.size, key = { it }) { index ->
                            val p = paragraphs[index]
                            val isActive = index == activeParagraph
                            val distance = abs(index - activeParagraph)
                            val alpha = when {
                                isActive || activeParagraph < 0 -> 1f
                                distance == 1 -> 0.62f
                                else -> 0.42f
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 7.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                if (isActive) {
                                    Box(
                                        Modifier
                                            .padding(top = 6.dp, end = 10.dp)
                                            .size(3.dp, 22.dp)
                                            .clip(CircleShape)
                                            .background(Palette.primary),
                                    )
                                }
                                Text(
                                    text = p.text,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = if (isActive) 23.sp else 21.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        letterSpacing = (-0.3).sp,
                                    ),
                                    color = Color.White.copy(alpha = alpha),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            lastLineTap.value = System.currentTimeMillis()
                                            PlayerHub.seekTo(p.startMs)
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ scrubber & 5-control transport

@Composable
private fun PlayerControls(
    app: AppState,
    ui: PlayerUi,
    sleepActive: Boolean,
    onSleep: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        val duration = ui.durationMs.coerceAtLeast(1L)
        val position = ui.positionMs.coerceIn(0L, duration)
        var dragging by remember { mutableStateOf(false) }
        var dragValue by remember { mutableFloatStateOf(0f) }
        val fraction = if (dragging) dragValue else position.toFloat() / duration.toFloat()

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragValue = (offset.x / size.width).coerceIn(0f, 1f)
                            dragging = true
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragValue = (change.position.x / size.width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            dragging = false
                            PlayerHub.seekTo((dragValue * duration).toLong())
                        },
                        onDragCancel = { dragging = false },
                    )
                }
                .pointerInput(duration) {
                    detectTapGestures(onTap = { offset ->
                        PlayerHub.seekTo(((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                    })
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
            val thumbHalf = with(LocalDensity.current) { 8.dp.toPx() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.32f))
            )
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset((fraction.coerceIn(0f, 1f) * widthPx - thumbHalf).roundToInt(), 0) }
                    .size(16.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
        val shown = if (dragging) (dragValue * duration).toLong() else position
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatClock(shown), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f))
            Text("-" + formatClock(duration - shown), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f))
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Speed
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .bouncyClickable(
                            onClick = {
                                val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
                                val i = speeds.indexOfFirst { abs(it - ui.speed) < 0.01f }.coerceAtLeast(0)
                                PlayerHub.setSpeed(speeds[(i + 1) % speeds.size])
                            },
                            pressedScale = 0.92f,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (ui.speed == 1f) "1.0×" else "${ui.speed}×",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text("Speed", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.60f))
            }
            // Back 10
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = { PlayerHub.seekBy(-10_000) }, pressedScale = 0.88f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Replay10, contentDescription = "Back 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            // Play / pause
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = { PlayerHub.toggle() }, pressedScale = 0.90f),
                contentAlignment = Alignment.Center,
            ) {
                if (ui.isBuffering) {
                    CircularProgressIndicator(Modifier.size(38.dp), color = Color.White, strokeWidth = 3.dp)
                } else {
                    AnimatedContent(
                        targetState = ui.isPlaying,
                        transitionSpec = {
                            (fadeIn(tween(120)) + scaleIn(playPauseSpring, initialScale = 0.62f)) togetherWith
                                (fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.78f))
                        },
                        label = "playPause",
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = Color(0xFF111111),
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                }
            }
            // Forward 30
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = { PlayerHub.seekBy(30_000) }, pressedScale = 0.88f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Forward30, contentDescription = "Forward 30 seconds", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            // Sleep timer
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .bouncyClickable(onClick = onSleep, pressedScale = 0.88f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Bedtime,
                        contentDescription = "Sleep timer",
                        tint = if (sleepActive) Palette.primary else Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text("Sleep timer", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.60f))
            }
        }
        if (ui.error != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Palette.danger.copy(alpha = 0.20f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(ui.error ?: "", style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.weight(1f), maxLines = 2)
                TextButton(onClick = { PlayerHub.retry() }) { Text("Retry", color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ------------------------------------------------------------------ expandable bottom sheet

@Composable
private fun PlayerBottomSheet(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    activeTab: SheetTab?,
    onTab: (SheetTab?) -> Unit,
) {
    val expanded = activeTab != null
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color(0xEE141416))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
    ) {
        val targetHeight = if (expanded) (maxHeight * 0.62f).coerceAtLeast(320.dp).coerceAtMost(maxHeight) else 96.dp
        val sheetHeight by animateDpAsState(targetHeight, sheetHeightSpring, label = "sheetHeight")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight)
                .navigationBarsPadding()
                // Swipe up on the bar opens full-screen transcription; no downward player drag.
                .pointerInput(expanded, onTab) {
                    var totalDrag = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            totalDrag += dragAmount
                            if (totalDrag < -18f && !expanded) {
                                onTab(SheetTab.TRANSCRIPT)
                                change.consume()
                            }
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp, bottom = 8.dp)
                    .size(38.dp, 5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.50f))
                    .clickable { onTab(if (expanded) null else SheetTab.TRANSCRIPT) },
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                SheetTabButton(Icons.Rounded.ClosedCaption, "Transcript", false) { onTab(SheetTab.TRANSCRIPT) }
                SheetTabButton(Icons.Rounded.QueueMusic, "Queue", activeTab == SheetTab.QUEUE) {
                    onTab(if (activeTab == SheetTab.QUEUE) null else SheetTab.QUEUE)
                }
                SheetTabButton(Icons.Rounded.Description, "Show notes", activeTab == SheetTab.NOTES) {
                    onTab(if (activeTab == SheetTab.NOTES) null else SheetTab.NOTES)
                }
            }
            Spacer(Modifier.height(6.dp))
            if (expanded) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when (activeTab) {
                        SheetTab.QUEUE -> QueueSheet(app = app, ui = ui, episode = episode)
                        SheetTab.NOTES -> NotesSheet(app = app, episode = episode)
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenTranscript(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    activeCue: Cue?,
    tint: Color,
    onClose: () -> Unit,
    onTab: (SheetTab?) -> Unit,
    onAudioOutput: () -> Unit,
) {
    val listState = rememberLazyListState()
    val paragraphs = app.transcriptParagraphs
    val activeParagraph = remember(paragraphs, ui.positionMs) {
        val byTime = paragraphs.indexOfLast { it.startMs <= ui.positionMs }
        if (byTime >= 0) byTime else -1
    }
    var searchQuery by remember { mutableStateOf("") }
    val lastLineTap = remember { mutableStateOf(0L) }
    LaunchedEffect(activeParagraph, searchQuery) {
        val justTapped = System.currentTimeMillis() - lastLineTap.value < 2500L
        if (activeParagraph >= 0 && searchQuery.isBlank() && !justTapped && !listState.isScrollInProgress) {
            runCatching { centerItem(listState, activeParagraph) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(tint.copy(alpha = 0.98f))
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ -> change.consume() }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 12.dp)
                .pointerInput(onClose) {
                    var totalDrag = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            totalDrag += dragAmount
                            // Swipe down on the transcription bar closes the transcription view.
                            if (totalDrag > 18f) {
                                onClose()
                                change.consume()
                            }
                        },
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopIcon(Icons.Rounded.KeyboardArrowDown, "Back to player", onClose)
            Text(
                "TRANSCRIPT",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp),
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(44.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SheetTabButton(Icons.Rounded.ClosedCaption, "Transcript", true) { }
            SheetTabButton(Icons.Rounded.QueueMusic, "Queue", false) { onTab(SheetTab.QUEUE) }
            SheetTabButton(Icons.Rounded.Description, "Show notes", false) { onTab(SheetTab.NOTES) }
        }
        Spacer(Modifier.height(6.dp))
        TranscriptSheet(
            app = app,
            episode = episode,
            listState = listState,
            activeParagraph = activeParagraph,
            onLineSeek = { lastLineTap.value = System.currentTimeMillis() },
            activeCue = activeCue,
            searchQuery = searchQuery,
            onSearchQuery = { searchQuery = it },
            onAudioOutput = onAudioOutput,
        )
    }
}

@Composable
private fun SheetTabButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .bouncyClickable(onClick = onClick, pressedScale = 0.94f)
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (active) Color.White else Color.White.copy(alpha = 0.60f), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, color = if (active) Color.White else Color.White.copy(alpha = 0.60f))
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(26.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (active) Palette.primary else Color.Transparent),
        )
    }
}

/** Writes the cues as a .vtt file and hands it to the system share sheet. */
private fun shareTranscript(context: Context, episode: Episode, cues: List<Cue>) {
    if (cues.isEmpty()) return
    runCatching {
        val dir = java.io.File(context.cacheDir, "share")
        dir.mkdirs()
        val safeTitle = episode.title.replace(Regex("[^A-Za-z0-9._-]+"), "_").take(48)
        val file = java.io.File(dir, "$safeTitle.vtt")
        file.writeText(com.dwip.podbox.data.Transcripts.toVtt(cues))
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".files",
            file,
        )
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${episode.title} — transcript")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(share, "Share transcript"))
    }
}

/**
 * Scrolls the transcript so the line being spoken sits in the middle of the viewport.
 */
private suspend fun centerItem(
    listState: androidx.compose.foundation.lazy.LazyListState,
    index: Int,
) {
    val info = listState.layoutInfo
    val viewport = info.viewportEndOffset - info.viewportStartOffset
    if (viewport <= 0) {
        runCatching { listState.animateScrollToItem(index) }
        return
    }
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (item != null) {
        val targetTop = (viewport - item.size) / 2
        val delta = item.offset - targetTop
        if (abs(delta) > 6) {
            runCatching {
                listState.animateScrollBy(delta.toFloat(), androidx.compose.animation.core.tween(320))
            }
        }
    } else {
        val approxHeight = 110
        runCatching {
            listState.animateScrollToItem(index, scrollOffset = -((viewport - approxHeight) / 2))
        }
    }
}

@Composable
private fun TranscriptSheet(
    app: AppState,
    episode: Episode,
    listState: androidx.compose.foundation.lazy.LazyListState,
    activeParagraph: Int,
    onLineSeek: () -> Unit = {},
    activeCue: Cue?,
    searchQuery: String,
    onSearchQuery: (String) -> Unit,
    onAudioOutput: () -> Unit,
) {
    when {
        app.transcriptLoading && app.transcriptParagraphs.isEmpty() -> {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                LottieWaveform(Modifier.size(120.dp, 60.dp))
                Text(app.transcriptStatus ?: "Generating synced captions…", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
            }
        }
        app.transcriptParagraphs.isEmpty() -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("No captions yet", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = app.transcriptMessage ?: "Generate captions with your Worker endpoint or Groq key in Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.62f),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillAction("Generate captions") { app.loadTranscript(episode, force = true) }
                    PillAction("Audio output", onAudioOutput)
                }
            }
        }
        else -> {
            val matches = remember(searchQuery, app.transcriptParagraphs) {
                if (searchQuery.isBlank()) app.transcriptParagraphs.indices.toList()
                else app.transcriptParagraphs.indices.filter {
                    app.transcriptParagraphs[it].text.contains(searchQuery, ignoreCase = true)
                }
            }
            Column(Modifier.fillMaxSize()) {
                if (app.transcriptLoading) {
                    Text(
                        text = app.transcriptStatus ?: "Transcribing on device…",
                        style = MaterialTheme.typography.labelMedium,
                        color = Palette.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, "Search transcript", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text("Search in transcript…", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.42f))
                            }
                            inner()
                        },
                    )
                    if (searchQuery.isNotBlank()) {
                        Text("${matches.size}", style = MaterialTheme.typography.labelSmall, color = Palette.primary)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Close,
                            "Clear search",
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp).clickable { onSearchQuery("") },
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    val shareContext = LocalContext.current
                    Icon(
                        Icons.Rounded.Share,
                        "Share transcript",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp).clickable {
                            shareTranscript(shareContext, episode, app.transcriptCues)
                        },
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                ) {
                    if (matches.isEmpty() && searchQuery.isNotBlank()) {
                        item {
                            Text("No matches for “$searchQuery”", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.60f))
                        }
                    }
                    items(matches, key = { it }) { index ->
                        val p = app.transcriptParagraphs[index]
                        val isActive = index == activeParagraph
                        val distance = abs(index - activeParagraph)
                        val alpha = when {
                            isActive || activeParagraph < 0 -> 1f
                            distance == 1 -> 0.62f
                            else -> 0.42f
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            if (isActive) {
                                Box(
                                    Modifier
                                        .padding(top = 6.dp, end = 10.dp)
                                        .size(3.dp, 22.dp)
                                        .clip(CircleShape)
                                        .background(Palette.primary),
                                )
                            }
                            Text(
                                text = p.text,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = if (isActive) 23.sp else 21.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = (-0.3).sp,
                                ),
                                color = Color.White.copy(alpha = alpha),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        // Jump to the start of the tapped line, and hold off the
                                        // auto-centre for a moment so the list doesn't yank itself.
                                        onLineSeek()
                                        PlayerHub.seekTo(p.startMs)
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.primary)
            .bouncyClickable(onClick = onClick, pressedScale = 0.94f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.Black, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QueueSheet(app: AppState, ui: PlayerUi, episode: Episode) {
    Column(Modifier.fillMaxSize()) {
        val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(speeds) { s ->
                val selected = abs(ui.speed - s) < 0.01f
                Box(
                    Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.12f))
                        .bouncyClickable(onClick = { PlayerHub.setSpeed(s) }, pressedScale = 0.92f)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (s == 1f) "1×" else "${s}×", style = MaterialTheme.typography.labelMedium, color = if (selected) Color.Black else Color.White)
                }
            }
        }
        Text(
            text = if (app.queue.isEmpty()) "Nothing queued — use “…” on any episode to add it." else "Up next · ${app.queue.size}",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.60f),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            items(app.queue, key = { it.id }) { ep ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bouncyClickable(onClick = { app.play(ep) }, pressedScale = 0.985f)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF2C2C2E))) {
                        if (!ep.podcastArtwork.isNullOrBlank()) {
                            AsyncImage(ep.podcastArtwork, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ep.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(ep.podcastTitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.60f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Remove from queue",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.clickable { app.removeFromQueue(ep) }.padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NotesSheet(app: AppState, episode: Episode) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (app.chapters.isNotEmpty()) {
            item {
                Text("Chapters", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
            }
            items(app.chapters.size) { i ->
                val ch = app.chapters[i]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { PlayerHub.seekTo(ch.startMs) }
                        .padding(vertical = 8.dp),
                ) {
                    Text(formatClock(ch.startMs), style = MaterialTheme.typography.labelMedium, color = Palette.primary, modifier = Modifier.width(58.dp))
                    Text(ch.title, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f))
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
        item {
            Text("Show notes", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(
                text = episode.description?.takeIf { it.isNotBlank() } ?: "No show notes for this episode.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

// ------------------------------------------------------------------ real audio output devices & stats

private data class AudioOutputDevice(
    val id: String,
    val label: String,
    val subtitle: String,
    val isPhone: Boolean,
    val isBluetooth: Boolean,
)

private fun connectedAudioSummary(context: Context): String {
    val devices = readAudioDevices(context)
    val external = devices.firstOrNull { !it.isPhone }
    return external?.label ?: "This phone"
}

private fun readAudioDevices(context: Context): List<AudioOutputDevice> {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
    val out = mutableListOf<AudioOutputDevice>()
    runCatching {
        for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            val type = d.type
            val isPhone = type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
                type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE ||
                type == AudioDeviceInfo.TYPE_TELEPHONY
            val isBluetooth = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            val name = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                d.productName?.toString()?.takeIf { it.isNotBlank() }
            } else null
            val label = when {
                isPhone -> "This phone"
                isBluetooth -> name ?: "Bluetooth headphones"
                type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || type == AudioDeviceInfo.TYPE_WIRED_HEADSET ->
                    name ?: "Wired headphones"
                type == AudioDeviceInfo.TYPE_USB_HEADSET || type == AudioDeviceInfo.TYPE_USB_DEVICE ->
                    name ?: "USB audio"
                type == AudioDeviceInfo.TYPE_HDMI || type == AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI output"
                else -> name ?: "Audio device"
            }
            out += AudioOutputDevice(
                id = "${type}_$name",
                label = label,
                subtitle = if (isPhone) "Built-in speaker" else "Connected · tap to switch in system settings",
                isPhone = isPhone,
                isBluetooth = isBluetooth,
            )
        }
    }
    return out.distinctBy { it.label }
}

@Composable
private fun rememberAudioDevices(): List<AudioOutputDevice> {
    val context = LocalContext.current
    var devices by remember { mutableStateOf(readAudioDevices(context)) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                devices = readAudioDevices(context)
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothA2dp.ACTION_PLAYING_STATE_CHANGED)
        }
        runCatching { androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_EXPORTED) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return devices
}

@Composable
private fun BoxScope.AudioOutputSheet(
    backdrop: com.kyant.backdrop.Backdrop?,
    ui: PlayerUi,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val devices = rememberAudioDevices()
    val active = devices.firstOrNull { !it.isPhone } ?: devices.firstOrNull { it.isPhone }
    var volume by remember { mutableFloatStateOf(PlayerHub.volume()) }
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val hwRate = runCatching {
        am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
    }.getOrNull()
    val hwFrames = runCatching {
        am?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
    }.getOrNull()

    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 12.dp, vertical = 16.dp)
            .fillMaxWidth()
            .liquidGlass(backdrop, radius = 30, frosted = true)
            .clickable { }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        SheetHandle()
        Text("Audio output", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp))
        if (devices.isEmpty()) {
            OutputCard(Icons.Rounded.Headphones, "This phone", "Built-in speaker", true, onClose)
        } else {
            devices.sortedByDescending { !it.isPhone }.forEach { device ->
                OutputCard(
                    icon = if (device.isPhone) Icons.Rounded.Headphones else if (device.isBluetooth) Icons.Rounded.Cast else Icons.Rounded.GraphicEq,
                    title = device.label,
                    subtitle = device.subtitle,
                    checked = active?.label == device.label,
                    onClick = {
                        if (device.isPhone) {
                            onClose()
                        } else {
                            val action = if (device.isBluetooth) Settings.ACTION_BLUETOOTH_SETTINGS else Settings.ACTION_SOUND_SETTINGS
                            runCatching { context.startActivity(Intent(action)) }
                            onClose()
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.VolumeDown, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Slider(
                value = volume,
                onValueChange = { volume = it; PlayerHub.setVolume(it) },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White.copy(alpha = 0.9f),
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f),
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Rounded.VolumeUp, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.GraphicEq, null, tint = Palette.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Audio pipeline", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    text = buildString {
                        append(ui.audioInfo)
                        if (hwRate != null) append(" · ${hwRate / 1000} kHz output")
                        if (hwFrames != null) append(" · $hwFrames f/b")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.62f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun OutputCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (checked) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.07f))
            .bouncyClickable(onClick = onClick, pressedScale = 0.985f)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.60f))
        }
        Icon(
            if (checked) Icons.Rounded.Check else Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (checked) Palette.primary else Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(22.dp),
        )
    }
}

// ------------------------------------------------------------------ shared sheet pieces

@Composable
private fun ColumnScope.SheetHandle() {
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .padding(bottom = 6.dp)
            .size(38.dp, 5.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.55f)),
    )
}

@Composable
private fun SheetDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.16f)))
}

@Composable
private fun MenuTopAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).bouncyClickable(onClick = onClick, pressedScale = 0.9f).padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().bouncyClickable(onClick = onClick, pressedScale = 0.985f).padding(horizontal = 24.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.60f))
        }
    }
}

// ------------------------------------------------------------------ artwork palette & sleep dialog

@Composable
private fun rememberArtworkColors(url: String?): ArtworkColors {
    val context = LocalContext.current
    var colors by remember(url) { mutableStateOf(ArtworkColors()) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context).data(url).allowHardware(false).build()
                val bitmap = (context.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                val p = androidx.palette.graphics.Palette.from(bitmap).generate()
                val vibrant = p.vibrantSwatch ?: p.darkVibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch
                val dark = p.darkVibrantSwatch ?: p.darkMutedSwatch ?: p.dominantSwatch
                val v = vibrant?.rgb?.let { Color(it) } ?: Color(0xFF3A2A24)
                val d = dark?.rgb?.let { base ->
                    lerp(Color(base), Color.Black, 0.55f)
                } ?: Color(0xFF140F0E)
                ArtworkColors(vibrant = v, deep = d)
            }.getOrNull()
        }
        if (result != null) colors = result
    }
    return colors
}

@Composable
private fun SleepDialog(
    remainingMs: Long,
    activeMinutes: Int,
    endOfEpisode: Boolean,
    onPick: (Int) -> Unit,
    onEndOfEpisode: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    var custom by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C1E),
        title = { Text("Sleep timer", style = MaterialTheme.typography.titleLarge, color = Color.White) },
        text = {
            Column {
                Text(
                    text = when {
                        endOfEpisode -> "Playback will pause at the end of this episode."
                        remainingMs > 0 -> "Pausing in ${formatClock(remainingMs)}"
                        else -> "Choose when playback should stop."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.68f),
                )
                Spacer(Modifier.height(14.dp))
                listOf(listOf(5, 15, 30), listOf(45, 60, 90)).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { minutes ->
                            val selected = remainingMs > 0 && activeMinutes == minutes
                            Box(
                                Modifier
                                    .bouncyClickable(onClick = { onPick(minutes) }, pressedScale = 0.93f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) Palette.primary else Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text("${minutes}m", style = MaterialTheme.typography.labelLarge, color = if (selected) Color.Black else Color.White)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = custom,
                            onValueChange = { custom = it.filter(Char::isDigit).take(3) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onDone = { custom.toIntOrNull()?.takeIf { it in 1..600 }?.let(onPick) },
                            ),
                            decorationBox = { inner ->
                                if (custom.isEmpty()) Text("Custom minutes (1–600)", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.45f))
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    PillAction("Set") {
                        custom.toIntOrNull()?.takeIf { it in 1..600 }?.let(onPick)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (endOfEpisode) Palette.primary else Color.White.copy(alpha = 0.10f))
                        .bouncyClickable(onClick = onEndOfEpisode, pressedScale = 0.97f)
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("End of episode", style = MaterialTheme.typography.labelLarge, color = if (endOfEpisode) Color.Black else Color.White)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Color.White) } },
        dismissButton = {
            if (remainingMs > 0 || endOfEpisode) TextButton(onClick = onCancelTimer) { Text("Cancel timer", color = Palette.danger) }
        },
    )
}

@Composable
private fun BookmarksDialog(
    app: AppState,
    episode: Episode,
    onClose: () -> Unit,
    onChanged: () -> Unit,
) {
    var revision by remember { mutableStateOf(0) }
    val marks = remember(episode.id, revision) { app.bookmarksFor(episode.id) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF1C1C1E),
        title = { Text("Bookmarks", style = MaterialTheme.typography.titleLarge, color = Color.White) },
        text = {
            Column {
                if (marks.isEmpty()) {
                    Text("No bookmarks yet. Use “…” → Bookmark to save a moment.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.62f))
                } else {
                    marks.forEach { ms ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(onClick = { app.playAt(episode, ms); onClose() }, pressedScale = 0.98f)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, null, tint = Palette.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(formatClock(ms), style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                            Icon(
                                Icons.Rounded.Close,
                                "Remove bookmark",
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable { app.removeBookmark(episode.id, ms); revision++; onChanged() }
                                    .padding(6.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                PlayerHub.addBookmark()
                revision++
                onChanged()
            }) { Text("Add current moment", color = Palette.primary) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close", color = Color.White) } },
    )
}
