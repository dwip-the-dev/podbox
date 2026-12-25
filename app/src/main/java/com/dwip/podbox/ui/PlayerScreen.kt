package com.dwip.podbox.ui

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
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

private enum class PlayerMode { MAIN, TRANSCRIPT, CHAPTERS, QUEUE }

// BitChord motion & geometry tokens
private const val SLIDE_STIFFNESS = 195f
private const val SLIDE_DAMPING = 1f
private val sheetSpring = spring<Float>(dampingRatio = SLIDE_DAMPING, stiffness = SLIDE_STIFFNESS)
private val sheetSlide = spring<IntOffset>(dampingRatio = SLIDE_DAMPING, stiffness = SLIDE_STIFFNESS)
private val pausedSpring = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)
private val sliderSpringDp = spring<Dp>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
private val playPauseSpring = spring<Float>(dampingRatio = 0.68f, stiffness = 170f)
private val PLAYER_GUTTER = 30.dp
private val ART_TITLE_GAP = 20.dp
private val HEADER_HEIGHT = 60.dp

@Composable
fun PlayerScreen(
    app: AppState,
    onClose: () -> Unit,
) {
    val ui by PlayerHub.ui.collectAsState()
    val episode = ui.episode
    val context = LocalContext.current
    val playerScope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(PlayerMode.MAIN) }
    var menuOpen by remember { mutableStateOf(false) }
    var audioOpen by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var sleepRemaining by remember { mutableStateOf(PlayerHub.sleepRemainingMs()) }

    BackHandler {
        when {
            menuOpen -> menuOpen = false
            audioOpen -> audioOpen = false
            showSleepDialog -> showSleepDialog = false
            showNotes -> showNotes = false
            mode != PlayerMode.MAIN -> mode = PlayerMode.MAIN
            else -> onClose()
        }
    }

    val playerBackdrop = rememberLayerBackdrop()
    val accent = rememberArtworkAccent(episode?.podcastArtwork)
    val backdropTop = remember(accent) { lerp(Color.Black, accent, 0.30f) }

    val collapseOffset = remember { Animatable(0f) }
    val closeThreshold = with(LocalDensity.current) { 110.dp.toPx() }
    val dismissDrag = rememberDraggableState { delta ->
        playerScope.launch {
            collapseOffset.snapTo((collapseOffset.value + delta).coerceAtLeast(0f))
        }
    }

    LaunchedEffect(episode?.id) {
        mode = PlayerMode.MAIN
        episode?.let {
            app.loadTranscript(it)
            app.loadChapters(it)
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
    val positionState = remember { mutableStateOf(0L) }
    positionState.value = ui.positionMs
    val activeCueIndex by remember(cues) {
        derivedStateOf { Transcripts.activeIndex(cues, positionState.value) }
    }
    val activeCue: Cue? = cues.getOrNull(activeCueIndex)

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Full-bleed blurred artwork backdrop, also recorded for the liquid-glass sheets.
        Box(modifier = Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
            if (!episode?.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode?.podcastArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.35f
                            scaleY = 1.35f
                            alpha = 0.78f
                        }
                        .blur(48.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                backdropTop.copy(alpha = 0.30f),
                                Color.Black.copy(alpha = 0.58f),
                                Color.Black.copy(alpha = 0.94f),
                                Color.Black,
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .graphicsLayer {
                    val progress = (collapseOffset.value / (closeThreshold * 4f)).coerceIn(0f, 1f)
                    translationY = collapseOffset.value
                    scaleX = 1f - progress * 0.05f
                    scaleY = 1f - progress * 0.05f
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    alpha = 1f - progress * 0.35f
                }
                .draggable(
                    orientation = Orientation.Vertical,
                    state = dismissDrag,
                    onDragStopped = { velocity ->
                        if (collapseOffset.value > closeThreshold || velocity > 900f) {
                            playerScope.launch {
                                collapseOffset.animateTo(closeThreshold * 7f, sheetSpring)
                                onClose()
                                collapseOffset.snapTo(0f)
                            }
                        } else {
                            playerScope.launch { collapseOffset.animateTo(0f, sheetSpring) }
                        }
                    },
                ),
        ) {
            if (episode == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nothing playing", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = onClose) { Text("Close", color = Color.White) }
                    }
                }
                return@Column
            }

            // BitChord 32dp handle strip + "Playing from ..." origin caption
            HandleStrip(episode = episode, onClose = onClose)

            // Artwork / collapsed header + mode surface
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(tween(200)) + slideInVertically(sheetSlide) { it / 16 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 22 })
                },
                label = "playerMode",
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { currentMode ->
                when (currentMode) {
                    PlayerMode.MAIN -> MainArtworkContent(
                        app = app,
                        ui = ui,
                        episode = episode,
                        onClose = onClose,
                        onOpenTranscript = { mode = PlayerMode.TRANSCRIPT },
                        onOpenMenu = { menuOpen = true },
                    )
                    PlayerMode.TRANSCRIPT -> CollapsedModeShell(
                        app = app,
                        episode = episode,
                        onBack = { mode = PlayerMode.MAIN },
                        onMenu = { menuOpen = true },
                    ) {
                        TranscriptModeContent(
                            app = app,
                            cues = cues,
                            activeCueIndex = activeCueIndex,
                        )
                    }
                    PlayerMode.CHAPTERS -> CollapsedModeShell(
                        app = app,
                        episode = episode,
                        onBack = { mode = PlayerMode.MAIN },
                        onMenu = { menuOpen = true },
                    ) {
                        ChaptersPanel(app = app, positionMs = ui.positionMs)
                    }
                    PlayerMode.QUEUE -> CollapsedModeShell(
                        app = app,
                        episode = episode,
                        onBack = { mode = PlayerMode.MAIN },
                        onMenu = { menuOpen = true },
                    ) {
                        QueueModeContent(app = app, ui = ui, episode = episode)
                    }
                }
            }

            // One shared BitChord control deck on every page.
            PlayerDeck(
                app = app,
                ui = ui,
                mode = mode,
                activeCue = activeCue,
                onMode = { mode = it },
                onAudioOutput = { audioOpen = true },
            )
        }

        // ------------------------------------------------------------ overflow menu sheet
        AnimatedVisibility(
            visible = menuOpen && episode != null,
            enter = slideInVertically(sheetSlide) { it / 3 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(160)),
        ) {
            Box(
                modifier = Modifier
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        val fav = app.isFavourite(episode?.id ?: "")
                        MenuTopAction(
                            icon = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            label = if (fav) "Liked" else "Like",
                            active = fav,
                            onClick = { episode?.let { app.toggleFavourite(it) } },
                        )
                        MenuTopAction(
                            icon = Icons.Rounded.BookmarkAdd,
                            label = "Bookmark",
                            active = false,
                            onClick = { PlayerHub.addBookmark(); menuOpen = false },
                        )
                        MenuTopAction(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            active = false,
                            onClick = {
                                val ep = episode ?: return@MenuTopAction
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, ep.title)
                                    putExtra(Intent.EXTRA_TEXT, "${ep.title} — ${ep.podcastTitle}\n${ep.audioUrl}")
                                }
                                context.startActivity(Intent.createChooser(send, "Share episode"))
                                menuOpen = false
                            },
                        )
                    }
                    SheetDivider()
                    MenuRow(Icons.Rounded.Loop, "Playback speed", "${ui.speed}×") {
                        val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
                        val current = speeds.indexOfFirst { abs(it - ui.speed) < 0.01f }.coerceAtLeast(0)
                        PlayerHub.setSpeed(speeds[(current + 1) % speeds.size])
                    }
                    MenuRow(Icons.Rounded.Bedtime, "Sleep timer", if (sleepRemaining > 0) formatClock(sleepRemaining) else "Off") {
                        menuOpen = false
                        showSleepDialog = true
                    }
                    MenuRow(Icons.Rounded.MenuBook, "Chapters", if (app.chapters.isEmpty()) "No chapter markers" else "${app.chapters.size} chapters") {
                        menuOpen = false
                        mode = PlayerMode.CHAPTERS
                    }
                    MenuRow(Icons.Rounded.QueueMusic, "Add to queue", "Save this episode for later") {
                        episode?.let { app.addToQueue(it) }
                        menuOpen = false
                    }
                    MenuRow(Icons.Rounded.Podcasts, "Episode info", "Show notes") {
                        menuOpen = false
                        showNotes = true
                    }
                }
            }
        }

        // ------------------------------------------------------------ audio output sheet
        AnimatedVisibility(
            visible = audioOpen && episode != null,
            enter = slideInVertically(sheetSlide) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(160)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = { audioOpen = false }),
            ) {
                AudioOutputSheet(
                    backdrop = playerBackdrop,
                    app = app,
                    speed = ui.speed,
                    onClose = { audioOpen = false },
                )
            }
        }
    }

    if (showSleepDialog) {
        SleepDialog(
            remainingMs = sleepRemaining,
            activeMinutes = app.store.sleepTimerMinutes,
            onPick = { minutes ->
                app.store.sleepTimerMinutes = minutes
                PlayerHub.startSleepTimer(minutes)
                showSleepDialog = false
            },
            onCancelTimer = {
                PlayerHub.cancelSleepTimer()
                app.store.sleepTimerMinutes = 0
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (showNotes && episode != null) {
        AlertDialog(
            onDismissRequest = { showNotes = false },
            containerColor = Color(0xFF1C1C1E),
            titleContentColor = Color.White,
            textContentColor = Color(0xFF8E8E93),
            title = { Text("Show notes", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = episode?.description?.takeIf { it.isNotBlank() } ?: "No show notes for this episode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.86f),
                )
            },
            confirmButton = { TextButton(onClick = { showNotes = false }) { Text("Close", color = Color.White) } },
        )
    }
}

// ------------------------------------------------------------------ handle strip

@Composable
private fun HandleStrip(episode: Episode, onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.32f), Color.Transparent)
                )
            )
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp, 5.dp)
                .clip(CircleShape)
                .shadow(2.dp)
                .background(Color.White.copy(alpha = 0.70f))
        )
    }
    Text(
        text = "Playing from ${episode.podcastTitle}",
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.62f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PLAYER_GUTTER)
            .padding(bottom = 2.dp),
    )
}

// ------------------------------------------------------------------ main artwork + credits

@Composable
private fun MainArtworkContent(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    onClose: () -> Unit,
    onOpenTranscript: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val pausedScale by animateFloatAsState(
        targetValue = if (ui.isPlaying) 1f else 0.86f,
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
                .padding(horizontal = PLAYER_GUTTER)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, dragAmount ->
                        if (dragAmount < -14f) {
                            onOpenTranscript()
                            change.consume()
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val sleeve = minOf(maxWidth, maxHeight - ART_TITLE_GAP - HEADER_HEIGHT - 8.dp).coerceAtLeast(120.dp)
            Box(
                modifier = Modifier
                    .size(sleeve)
                    .graphicsLayer { scaleX = pausedScale; scaleY = pausedScale }
                    .shadow(10.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1C1C1E))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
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
        CreditsRow(
            app = app,
            episode = episode,
            onMenu = onOpenMenu,
            modifier = Modifier.padding(horizontal = PLAYER_GUTTER),
        )
    }
}

@Composable
private fun CreditsRow(
    app: AppState,
    episode: Episode,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(HEADER_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    if (compact) {
                        scaleX = 0.8f
                        scaleY = 0.8f
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                },
        ) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episode.podcastTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.W500),
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        val fav = app.isFavourite(episode.id)
        CircleGlyph(
            icon = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = "Like",
            onClick = { app.toggleFavourite(episode) },
        )
        Spacer(Modifier.width(8.dp))
        CircleGlyph(
            icon = Icons.Rounded.MoreHoriz,
            contentDescription = "More options",
            onClick = onMenu,
        )
    }
}

@Composable
private fun CircleGlyph(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .bouncyClickable(onClick = onClick, pressedScale = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(25.dp),
        )
    }
}

// ------------------------------------------------------------------ collapsed mode shell

@Composable
private fun CollapsedModeShell(
    app: AppState,
    episode: Episode,
    onBack: () -> Unit,
    onMenu: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PLAYER_GUTTER)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, dragAmount ->
                        if (dragAmount > 14f) {
                            onBack()
                            change.consume()
                        }
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1C1C1E))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
            ) {
                if (!episode.podcastArtwork.isNullOrBlank()) {
                    AsyncImage(
                        model = episode.podcastArtwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            CreditsRow(
                app = app,
                episode = episode,
                onMenu = onMenu,
                modifier = Modifier.weight(1f),
                compact = true,
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            content()
        }
    }
}

// ------------------------------------------------------------------ transcript (lyrics) mode

@Composable
private fun TranscriptModeContent(
    app: AppState,
    cues: List<Cue>,
    activeCueIndex: Int,
) {
    val paragraphs = app.transcriptParagraphs
    val activeParagraph = remember(paragraphs, activeCueIndex) {
        val cue = cues.getOrNull(activeCueIndex)
        paragraphs.indexOfFirst { p -> cue != null && p.cues.any { it == cue } }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeParagraph) {
        if (activeParagraph >= 0) {
            runCatching {
                listState.animateScrollToItem(
                    index = (activeParagraph - 1).coerceAtLeast(0),
                    scrollOffset = -120,
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        when {
            app.transcriptLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    LottieWaveform(modifier = Modifier.size(140.dp, 70.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Syncing the transcript", color = Color(0xFF8E8E93))
                }
            }
            app.transcriptMessage != null && paragraphs.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("No transcript yet", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = app.transcriptMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8E8E93),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .clickable { app.transcriptEpisode?.let { app.loadTranscript(it) } }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    ) {
                        Text("Try transcribing again", style = MaterialTheme.typography.labelLarge, color = Color.Black)
                    }
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = PLAYER_GUTTER, vertical = 18.dp),
                ) {
                    items(paragraphs.size) { index ->
                        val paragraph = paragraphs[index]
                        val active = index == activeParagraph
                        val distance = abs(index - activeParagraph)
                        val alpha = when {
                            active || activeParagraph < 0 -> 1f
                            distance == 1 -> 0.74f
                            distance == 2 -> 0.60f
                            distance == 3 -> 0.48f
                            else -> 0.34f
                        }
                        val blurRadius = when (distance) {
                            0, 1 -> 0.dp
                            2 -> 1.dp
                            3 -> 1.7.dp
                            else -> 2.4.dp
                        }
                        Text(
                            text = paragraph.text,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = if (active) 26.sp else 22.sp,
                                lineHeight = if (active) 32.sp else 28.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            ),
                            color = Color.White.copy(alpha = alpha),
                            modifier = Modifier
                                .fillMaxWidth()
                                .blur(blurRadius)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { PlayerHub.seekTo(paragraph.startMs) }
                                .padding(vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ chapters & queue modes

@Composable
private fun QueueModeContent(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
) {
    Column(Modifier.fillMaxSize()) {
        val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            contentPadding = PaddingValues(horizontal = PLAYER_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(speeds) { speed ->
                val selected = abs(ui.speed - speed) < 0.01f
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
                        .bouncyClickable(onClick = { PlayerHub.setSpeed(speed) }, pressedScale = 0.92f)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (speed == 1f) "1×" else "${speed}×",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PLAYER_GUTTER, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Continue Playing", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    text = if (app.queue.isEmpty()) "Nothing queued yet" else "From ${episode.podcastTitle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8E8E93),
                )
            }
            Text("${app.queue.size} in queue", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8E8E93))
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (app.queue.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Your queue is empty", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Use the “…” button on any episode to add it next.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF8E8E93),
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = PLAYER_GUTTER, vertical = 4.dp),
                ) {
                    items(app.queue, key = { it.id }) { ep ->
                        QueueRow(
                            episode = ep,
                            onClick = { app.play(ep) },
                            onRemove = { app.removeFromQueue(ep) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    episode: Episode,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(onClick = onClick, pressedScale = 0.985f)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF1C1C1E))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp)),
        ) {
            if (!episode.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode.podcastArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episode.podcastTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF8E8E93),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.MoreHoriz,
            contentDescription = "Remove from queue",
            tint = Color.White.copy(alpha = 0.55f),
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .bouncyClickable(onClick = onRemove, pressedScale = 0.9f)
                .padding(8.dp),
        )
    }
}

// ------------------------------------------------------------------ BitChord control deck

@Composable
private fun PlayerDeck(
    app: AppState,
    ui: PlayerUi,
    mode: PlayerMode,
    activeCue: Cue?,
    onMode: (PlayerMode) -> Unit,
    onAudioOutput: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PLAYER_GUTTER)
            .padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.fillMaxWidth()) {
            // Current lyric preview strip (32dp slot)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .bouncyClickable(
                        onClick = { onMode(if (mode == PlayerMode.TRANSCRIPT) PlayerMode.MAIN else PlayerMode.TRANSCRIPT) },
                        pressedScale = 0.985f,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = when {
                        app.transcriptLoading -> "Loading transcript…"
                        activeCue != null -> activeCue.text
                        app.transcriptCues.isNotEmpty() -> app.transcriptCues.first().text
                        else -> "No transcript for this episode"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // ThinSlider scrubber: no knob, 7dp -> 12dp while dragging
            val duration = ui.durationMs.coerceAtLeast(1L)
            val position = ui.positionMs.coerceIn(0L, duration)
            var dragging by remember { mutableStateOf(false) }
            var dragValue by remember { mutableFloatStateOf(0f) }
            val shownFraction = if (dragging) dragValue else position.toFloat() / duration.toFloat()
            val barHeight by animateDpAsState(
                targetValue = if (dragging) 12.dp else 7.dp,
                animationSpec = sliderSpringDp,
                label = "scrubberHeight",
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .pointerInput(Unit) {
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
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { offset ->
                            PlayerHub.seekTo(((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                        })
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.26f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(shownFraction.coerceIn(0f, 1f))
                        .height(barHeight)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.92f))
                )
            }
            val display = if (dragging) (dragValue * duration).toLong() else position
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatClock(display), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f))
                Text("-" + formatClock(duration - display), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f))
            }

            // Transport row: 53dp skips, 74dp play in 92dp touch box, SpaceAround
            Spacer(Modifier.height(8.dp + if (ui.error != null) 46.dp else 0.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransportGlyph(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Back 15 seconds",
                    size = 53.dp,
                    onClick = { PlayerHub.seekBy(-15_000) },
                )
                Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                    if (ui.isBuffering) {
                        CircularProgressIndicator(modifier = Modifier.size(38.dp), color = Color.White, strokeWidth = 3.dp)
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
                                tint = Color.White,
                                modifier = Modifier.size(74.dp),
                            )
                        }
                    }
                }
                TransportGlyph(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    size = 53.dp,
                    onClick = { app.skipNext() },
                )
            }
            Spacer(Modifier.height(12.dp))

            if (ui.error != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.danger.copy(alpha = 0.18f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = ui.error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { PlayerHub.retry() }) {
                        Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Volume row (32dp)
            var volume by remember { mutableFloatStateOf(PlayerHub.volume()) }
            Row(
                modifier = Modifier.fillMaxWidth().height(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.VolumeDown, contentDescription = null, tint = Color.White.copy(alpha = 0.50f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = volume,
                    onValueChange = { volume = it; PlayerHub.setVolume(it) },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.Transparent,
                        activeTrackColor = Color.White.copy(alpha = 0.92f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.26f),
                        disabledThumbColor = Color.Transparent,
                    ),
                )
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = Color.White.copy(alpha = 0.50f), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(6.dp))

            // Bottom action row: Transcript / Audio output capsule / Queue
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockAction(
                    icon = Icons.Rounded.ClosedCaption,
                    label = "Transcript",
                    active = mode == PlayerMode.TRANSCRIPT,
                    onClick = { onMode(if (mode == PlayerMode.TRANSCRIPT) PlayerMode.MAIN else PlayerMode.TRANSCRIPT) },
                )
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .width(72.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .bouncyClickable(onClick = onAudioOutput, pressedScale = 0.92f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = "Audio output",
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(23.dp),
                    )
                }
                DockAction(
                    icon = Icons.Rounded.QueueMusic,
                    label = "Queue",
                    active = mode == PlayerMode.QUEUE,
                    onClick = { onMode(if (mode == PlayerMode.QUEUE) PlayerMode.MAIN else PlayerMode.QUEUE) },
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "This phone",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TransportGlyph(
    icon: ImageVector,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .bouncyClickable(onClick = onClick, pressedScale = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(size).graphicsLayer { scaleY = 0.85f },
        )
    }
}

@Composable
private fun DockAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .bouncyClickable(onClick = onClick, pressedScale = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(35.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (active) Color.White.copy(alpha = 0.62f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White.copy(alpha = 0.75f),
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ audio output sheet

@Composable
private fun BoxScope.AudioOutputSheet(
    backdrop: com.kyant.backdrop.Backdrop?,
    app: AppState,
    speed: Float,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var volume by remember { mutableFloatStateOf(PlayerHub.volume()) }
    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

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
        Text(
            text = "Audio output",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
        )
        OutputCard(
            icon = Icons.Rounded.Headphones,
            title = "This phone",
            subtitle = "Playing here",
            checked = true,
            onClick = onClose,
        )
        Spacer(Modifier.height(10.dp))
        OutputCard(
            icon = Icons.Rounded.Cast,
            title = "Bluetooth & Cast",
            subtitle = "Choose another speaker or headphones",
            checked = false,
            onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                onClose()
            },
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.VolumeDown, contentDescription = null, tint = Color(0xFF8E8E93), modifier = Modifier.size(20.dp))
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
            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = Color(0xFF8E8E93), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFF8E8E93), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Audio pipeline", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "${speed}× speed · ${if (app.store.skipSilence) "Skip silence on" else "16-bit PCM"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8E8E93),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(speeds) { s ->
                val selected = abs(speed - s) < 0.01f
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
                        .bouncyClickable(onClick = { PlayerHub.setSpeed(s) }, pressedScale = 0.92f)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (s == 1f) "1×" else "${s}×",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF8E8E93))
        }
        if (checked) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(22.dp))
        } else {
            Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF8E8E93), modifier = Modifier.size(22.dp))
        }
    }
}

// ------------------------------------------------------------------ shared sheet pieces

@Composable
private fun ColumnScope.SheetHandle() {
    Box(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .padding(bottom = 6.dp)
            .size(38.dp, 5.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.70f))
    )
}

@Composable
private fun SheetDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.16f))
    )
}

@Composable
private fun MenuTopAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .bouncyClickable(onClick = onClick, pressedScale = 0.9f)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color.White else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF8E8E93))
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(onClick = onClick, pressedScale = 0.985f)
            .padding(horizontal = 24.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF8E8E93))
            }
        }
    }
}

// ------------------------------------------------------------------ chapters panel

@Composable
private fun ChaptersPanel(app: AppState, positionMs: Long) {
    if (app.chapters.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("This episode has no chapters", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF8E8E93))
        }
        return
    }
    val active = com.dwip.podbox.data.Chapters.activeIndex(app.chapters, positionMs)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = PLAYER_GUTTER, vertical = 10.dp),
    ) {
        items(app.chapters.size) { index ->
            val chapter = app.chapters[index]
            val isActive = index == active
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isActive) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { PlayerHub.seekTo(chapter.startMs) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatClock(chapter.startMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) Color.White else Color(0xFF8E8E93),
                    modifier = Modifier.width(56.dp),
                )
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isActive) Color.White else Color(0xFF8E8E93),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

// ------------------------------------------------------------------ sleep dialog & accent

@Composable
private fun rememberArtworkAccent(url: String?): Color {
    val context = LocalContext.current
    var accent by remember(url) { mutableStateOf(Color(0xFF1C1C1E)) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        val rgb = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
                val result = context.imageLoader.execute(request)
                val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                val palette = androidx.palette.graphics.Palette.from(bitmap).generate()
                val swatch = palette.vibrantSwatch ?: palette.mutedSwatch
                    ?: palette.darkVibrantSwatch ?: palette.dominantSwatch
                swatch?.rgb
            }.getOrNull()
        }
        if (rgb != null) accent = Color(rgb)
    }
    return accent
}

@Composable
private fun SleepDialog(
    remainingMs: Long,
    activeMinutes: Int,
    onPick: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C1E),
        title = { Text("Sleep timer", style = MaterialTheme.typography.titleLarge, color = Color.White) },
        text = {
            Column {
                Text(
                    text = if (remainingMs > 0) "Pausing in ${formatClock(remainingMs)}" else "Playback will pause after the timer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8E8E93),
                )
                Spacer(Modifier.height(14.dp))
                listOf(listOf(5, 15, 30), listOf(45, 60, 90)).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { minutes ->
                            val selected = remainingMs > 0 && activeMinutes == minutes
                            Box(
                                modifier = Modifier
                                    .bouncyClickable(onClick = { onPick(minutes) }, pressedScale = 0.93f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = "${minutes}m",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.Black else Color.White,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Color.White) } },
        dismissButton = {
            if (remainingMs > 0) {
                TextButton(onClick = onCancelTimer) { Text("Cancel timer", color = Palette.danger) }
            }
        },
    )
}
