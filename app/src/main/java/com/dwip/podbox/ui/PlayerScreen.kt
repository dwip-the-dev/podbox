package com.dwip.podbox.ui

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.kyant.backdrop.backdrops.layerBackdrop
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

private enum class PlayerMode { MAIN, TRANSCRIPT, CHAPTERS, QUEUE }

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
    var showSleepDialog by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var sleepRemaining by remember { mutableStateOf(PlayerHub.sleepRemainingMs()) }

    BackHandler {
        when {
            menuOpen -> menuOpen = false
            showSleepDialog -> showSleepDialog = false
            showNotes -> showNotes = false
            mode != PlayerMode.MAIN -> mode = PlayerMode.MAIN
            else -> onClose()
        }
    }

    val playerBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    val accent = rememberArtworkAccent(episode?.podcastArtwork)
    val backdropTop = remember(accent) { lerp(Palette.background, accent, 0.42f) }

    val collapseOffset = remember { Animatable(0f) }
    val closeThreshold = with(LocalDensity.current) { 110.dp.toPx() }
    val dismissDrag = rememberDraggableState { delta ->
        playerScope.launch {
            collapseOffset.snapTo((collapseOffset.value + delta).coerceAtLeast(0f))
        }
    }
    val minimizeSpring = spring<Float>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)

    LaunchedEffect(episode?.id) {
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

    Box(modifier = Modifier.fillMaxSize().background(Palette.background)) {
        // Blurred full-bleed artwork backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(playerBackdrop)
        ) {
            if (!episode?.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode?.podcastArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.3f
                            scaleY = 1.3f
                            alpha = 0.85f
                        }
                        .blur(42.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                backdropTop.copy(alpha = 0.35f),
                                Palette.background.copy(alpha = 0.55f),
                                Palette.background.copy(alpha = 0.94f),
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .graphicsLayer {
                    val progress = (collapseOffset.value / (closeThreshold * 4f)).coerceIn(0f, 1f)
                    translationY = collapseOffset.value
                    scaleX = 1f - progress * 0.06f
                    scaleY = 1f - progress * 0.06f
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    alpha = 1f - progress * 0.35f
                }
                .draggable(
                    orientation = Orientation.Vertical,
                    state = dismissDrag,
                    onDragStopped = { velocity ->
                        if (collapseOffset.value > closeThreshold || velocity > 900f) {
                            playerScope.launch {
                                collapseOffset.animateTo(
                                    targetValue = closeThreshold * 7f,
                                    animationSpec = spring(0.92f, 260f),
                                )
                                onClose()
                                collapseOffset.snapTo(0f)
                            }
                        } else {
                            playerScope.launch { collapseOffset.animateTo(0f, minimizeSpring) }
                        }
                    },
                ),
        ) {
            if (episode == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Nothing playing",
                            style = MaterialTheme.typography.titleLarge,
                            color = Palette.text,
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = onClose) {
                            Text("Close", color = Palette.primary)
                        }
                    }
                }
                return@Column
            }

            when (mode) {
                PlayerMode.MAIN -> MainPlayerContent(
                    app = app,
                    ui = ui,
                    episode = episode,
                    activeCue = activeCue,
                    onClose = onClose,
                    onOpenTranscript = { mode = PlayerMode.TRANSCRIPT },
                    onOpenMenu = { menuOpen = true },
                    onMode = { mode = it },
                )
                PlayerMode.TRANSCRIPT -> TranscriptModeContent(
                    app = app,
                    ui = ui,
                    episode = episode,
                    cues = cues,
                    activeCueIndex = activeCueIndex,
                    onMenu = { menuOpen = true },
                    onSleep = { showSleepDialog = true },
                    onMode = { mode = it },
                )
                PlayerMode.CHAPTERS -> ChaptersModeContent(
                    app = app,
                    ui = ui,
                    episode = episode,
                    onMenu = { menuOpen = true },
                    onMode = { mode = it },
                )
                PlayerMode.QUEUE -> QueueModeContent(
                    app = app,
                    ui = ui,
                    episode = episode,
                    onMenu = { menuOpen = true },
                    onMode = { mode = it },
                )
            }
        }

        // ------------------------------------------------------------ overflow menu sheet
        AnimatedVisibility(
            visible = menuOpen && episode != null,
            enter = slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(160)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(onClick = { menuOpen = false }),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 20.dp)
                        .fillMaxWidth()
                        .liquidGlass(playerBackdrop, radius = 30, frosted = true)
                        .clickable { }
                        .padding(vertical = 14.dp),
                ) {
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
                            onClick = {
                                episode?.let { app.toggleFavourite(it) }
                            },
                        )
                        MenuTopAction(
                            icon = Icons.Rounded.BookmarkAdd,
                            label = "Bookmark",
                            active = false,
                            onClick = {
                                PlayerHub.addBookmark()
                                menuOpen = false
                            },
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
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "${ep.title} — ${ep.podcastTitle}\n${ep.audioUrl}",
                                    )
                                }
                                context.startActivity(Intent.createChooser(send, "Share episode"))
                                menuOpen = false
                            },
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .height(0.5.dp)
                            .background(Color.White.copy(alpha = 0.16f))
                    )
                    MenuRow(
                        icon = Icons.Rounded.Loop,
                        title = "Playback speed",
                        subtitle = "${ui.speed}×",
                        onClick = {
                            val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
                            val current = speeds.indexOfFirst { kotlin.math.abs(it - ui.speed) < 0.01f }.coerceAtLeast(0)
                            PlayerHub.setSpeed(speeds[(current + 1) % speeds.size])
                        },
                    )
                    MenuRow(
                        icon = Icons.Rounded.Bedtime,
                        title = "Sleep timer",
                        subtitle = if (sleepRemaining > 0) formatClock(sleepRemaining) else "Off",
                        onClick = {
                            menuOpen = false
                            showSleepDialog = true
                        },
                    )
                    MenuRow(
                        icon = Icons.Rounded.Podcasts,
                        title = "Chapters",
                        subtitle = if (app.chapters.isEmpty()) "No chapter markers" else "${app.chapters.size} chapters",
                        onClick = {
                            menuOpen = false
                            mode = PlayerMode.CHAPTERS
                        },
                    )
                    MenuRow(
                        icon = Icons.Rounded.QueueMusic,
                        title = "Add to queue",
                        subtitle = "Save this episode for later",
                        onClick = {
                            episode?.let { app.addToQueue(it) }
                            menuOpen = false
                        },
                    )
                    MenuRow(
                        icon = Icons.Rounded.Bookmark,
                        title = "Episode info",
                        subtitle = "Show notes",
                        onClick = {
                            menuOpen = false
                            showNotes = true
                        },
                    )
                }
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
            containerColor = Palette.surface,
            titleContentColor = Palette.text,
            textContentColor = Palette.textDim,
            title = { Text("Show notes", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = episode?.description?.takeIf { it.isNotBlank() } ?: "No show notes for this episode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.text.copy(alpha = 0.86f),
                )
            },
            confirmButton = {
                TextButton(onClick = { showNotes = false }) {
                    Text("Close", color = Palette.primary)
                }
            },
        )
    }
}

// ------------------------------------------------------------------ main playing view

@Composable
private fun MainPlayerContent(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    activeCue: Cue?,
    onClose: () -> Unit,
    onOpenTranscript: () -> Unit,
    onOpenMenu: () -> Unit,
    onMode: (PlayerMode) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)),
        ) {
            if (!episode.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode.podcastArtwork,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Palette.primaryDim, Palette.primaryDeep)))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.20f),
                            0.6f to Color.Transparent,
                            0.85f to Palette.background.copy(alpha = 0.55f),
                            1f to Palette.background,
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = Palette.text,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = "Playing from ${episode.podcastTitle}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(end = 42.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 14.dp),
        ) {
            TitleRow(
                app = app,
                episode = episode,
                onMenu = onOpenMenu,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .bouncyClickable(onClick = onOpenTranscript, pressedScale = 0.985f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        app.transcriptLoading -> "Loading transcript…"
                        activeCue != null -> activeCue.text
                        app.transcriptCues.isNotEmpty() -> app.transcriptCues.first().text
                        else -> "Tap to open the transcript"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.text.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = "Open transcript",
                    tint = Palette.text.copy(alpha = 0.62f),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (ui.error != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Palette.danger.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = ui.error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.text,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { PlayerHub.retry() }) {
                        Text("Retry", color = Palette.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            PlayerBottomControls(
                app = app,
                ui = ui,
                mode = PlayerMode.MAIN,
                onMode = onMode,
            )
        }
    }
}

@Composable
private fun TitleRow(
    app: AppState,
    episode: Episode,
    onMenu: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = episode.podcastTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.text.copy(alpha = 0.64f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val fav = app.isFavourite(episode.id)
        IconButton(onClick = { app.toggleFavourite(episode) }) {
            Icon(
                imageVector = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = "Like",
                tint = if (fav) Palette.text else Palette.text.copy(alpha = 0.86f),
                modifier = Modifier.size(26.dp),
            )
        }
        IconButton(onClick = onMenu) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "More options",
                tint = Palette.text,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ transcript (lyrics) mode

@Composable
private fun TranscriptModeContent(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    cues: List<Cue>,
    activeCueIndex: Int,
    onMenu: () -> Unit,
    onSleep: () -> Unit,
    onMode: (PlayerMode) -> Unit,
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

    Column(Modifier.fillMaxSize()) {
        MiniHeader(app = app, episode = episode, onMenu = onMenu)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                app.transcriptLoading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        LottieWaveform(modifier = Modifier.size(140.dp, 70.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Syncing the transcript", color = Palette.textDim)
                    }
                }
                app.transcriptMessage != null && paragraphs.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "No transcript yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = Palette.text,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = app.transcriptMessage ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.textDim,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Palette.primary)
                                .clickable { app.transcriptEpisode?.let { app.loadTranscript(it) } }
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                        ) {
                            Text(
                                text = "Try transcribing again",
                                style = MaterialTheme.typography.labelLarge,
                                color = Palette.onPrimary,
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
                    ) {
                        items(paragraphs.size) { index ->
                            val paragraph = paragraphs[index]
                            val active = index == activeParagraph
                            val distance = kotlin.math.abs(index - activeParagraph)
                            val color = when {
                                active || activeParagraph < 0 -> Palette.text
                                distance <= 1 -> Palette.text.copy(alpha = 0.52f)
                                distance <= 3 -> Palette.text.copy(alpha = 0.34f)
                                else -> Palette.text.copy(alpha = 0.20f)
                            }
                            Text(
                                text = paragraph.text,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = if (active) 27.sp else 22.sp,
                                    lineHeight = if (active) 34.sp else 29.sp,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                                ),
                                color = color,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { PlayerHub.seekTo(paragraph.startMs) }
                                    .padding(vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .bouncyClickable(onClick = { PlayerHub.addBookmark() }, pressedScale = 0.9f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkAdd,
                    contentDescription = "Bookmark this moment",
                    tint = Palette.text,
                    modifier = Modifier.size(22.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .bouncyClickable(onClick = onSleep, pressedScale = 0.9f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = "Sleep timer",
                    tint = Palette.text,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        PlayerBottomControls(
            app = app,
            ui = ui,
            mode = PlayerMode.TRANSCRIPT,
            onMode = onMode,
        )
    }
}

// ------------------------------------------------------------------ chapters mode

@Composable
private fun ChaptersModeContent(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    onMenu: () -> Unit,
    onMode: (PlayerMode) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        MiniHeader(app = app, episode = episode, onMenu = onMenu)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            ChaptersPanel(app = app, positionMs = ui.positionMs)
        }
        PlayerBottomControls(
            app = app,
            ui = ui,
            mode = PlayerMode.CHAPTERS,
            onMode = onMode,
        )
    }
}

// ------------------------------------------------------------------ queue mode

@Composable
private fun QueueModeContent(
    app: AppState,
    ui: PlayerUi,
    episode: Episode,
    onMenu: () -> Unit,
    onMode: (PlayerMode) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        MiniHeader(app = app, episode = episode, onMenu = onMenu)
        val speeds = listOf(1f, 1.25f, 1.5f, 1.75f, 2f)
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(speeds) { speed ->
                val selected = kotlin.math.abs(ui.speed - speed) < 0.01f
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.12f))
                        .bouncyClickable(onClick = { PlayerHub.setSpeed(speed) }, pressedScale = 0.92f)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (speed == 1f) "1×" else "${speed}×",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Palette.background else Palette.text,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Continue Playing",
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.text,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (app.queue.isEmpty()) "Nothing queued yet" else "From ${episode.podcastTitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
            }
            Text(
                text = "${app.queue.size} in queue",
                style = MaterialTheme.typography.labelSmall,
                color = Palette.textDim,
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (app.queue.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Your queue is empty",
                        style = MaterialTheme.typography.titleMedium,
                        color = Palette.text,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Use the “…” button on any episode to add it next.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.textDim,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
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
        PlayerBottomControls(
            app = app,
            ui = ui,
            mode = PlayerMode.QUEUE,
            onMode = onMode,
        )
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
                .clip(RoundedCornerShape(8.dp))
                .background(Palette.cardHigh),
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
                color = Palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episode.podcastTitle,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Remove from queue",
                tint = Palette.textFaint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ shared player chrome

@Composable
private fun MiniHeader(
    app: AppState,
    episode: Episode,
    onMenu: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Palette.cardHigh)
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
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
                color = Palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episode.podcastTitle,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val fav = app.isFavourite(episode.id)
        IconButton(onClick = { app.toggleFavourite(episode) }) {
            Icon(
                imageVector = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = "Like",
                tint = Palette.text,
                modifier = Modifier.size(24.dp),
            )
        }
        IconButton(onClick = onMenu) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "More options",
                tint = Palette.text,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun PlayerBottomControls(
    app: AppState,
    ui: PlayerUi,
    mode: PlayerMode,
    onMode: (PlayerMode) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
    ) {
        var dragging by remember { mutableStateOf(false) }
        var dragValue by remember { mutableStateOf(0f) }
        val duration = ui.durationMs.coerceAtLeast(1L)
        val position = ui.positionMs.coerceIn(0L, duration)
        val shownPosition = if (dragging) (dragValue * duration).toLong() else position
        Slider(
            value = if (dragging) dragValue else position.toFloat() / duration.toFloat(),
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = {
                dragging = false
                PlayerHub.seekTo((dragValue * duration).toLong())
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White.copy(alpha = 0.92f),
                inactiveTrackColor = Color.White.copy(alpha = 0.26f),
            ),
            modifier = Modifier.padding(horizontal = 0.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatClock(shownPosition),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.text.copy(alpha = 0.86f),
            )
            Text(
                text = "-" + formatClock(duration - shownPosition),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.text.copy(alpha = 0.86f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = { PlayerHub.seekBy(-15_000) }, pressedScale = 0.88f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Back 15 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = { PlayerHub.toggle() }, pressedScale = 0.9f),
                contentAlignment = Alignment.Center,
            ) {
                if (ui.isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = { app.skipNext() }, pressedScale = 0.88f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerTabButton(
                icon = Icons.Rounded.ClosedCaption,
                label = "Transcript",
                active = mode == PlayerMode.TRANSCRIPT,
                onClick = {
                    onMode(if (mode == PlayerMode.TRANSCRIPT) PlayerMode.MAIN else PlayerMode.TRANSCRIPT)
                },
            )
            PlayerTabButton(
                icon = Icons.Rounded.Podcasts,
                label = "Chapters",
                active = mode == PlayerMode.CHAPTERS,
                onClick = {
                    onMode(if (mode == PlayerMode.CHAPTERS) PlayerMode.MAIN else PlayerMode.CHAPTERS)
                },
            )
            PlayerTabButton(
                icon = Icons.Rounded.QueueMusic,
                label = "Queue",
                active = mode == PlayerMode.QUEUE,
                onClick = {
                    onMode(if (mode == PlayerMode.QUEUE) PlayerMode.MAIN else PlayerMode.QUEUE)
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${app.userName}'s PodBox",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.text.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )
    }
}

@Composable
private fun PlayerTabButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (active) Color.White.copy(alpha = 0.95f) else Color.Transparent)
            .bouncyClickable(onClick = onClick, pressedScale = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Palette.background else Palette.text.copy(alpha = 0.82f),
            modifier = Modifier.size(25.dp),
        )
    }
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
            tint = if (active) Palette.primary else Palette.text,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Palette.text,
        )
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
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Palette.text,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Palette.text,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ chapters panel

@Composable
private fun ChaptersPanel(app: AppState, positionMs: Long) {
    if (app.chapters.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "This episode has no chapters",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.textDim,
            )
        }
        return
    }
    val active = com.dwip.podbox.data.Chapters.activeIndex(app.chapters, positionMs)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) {
        items(app.chapters.size) { index ->
            val chapter = app.chapters[index]
            val isActive = index == active
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isActive) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { PlayerHub.seekTo(chapter.startMs) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatClock(chapter.startMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) Palette.primary else Palette.textFaint,
                    modifier = Modifier.width(56.dp),
                )
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isActive) Palette.text else Palette.textDim,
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
    var accent by remember(url) { mutableStateOf(Palette.primaryDeep) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        val rgb = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null
                val palette = androidx.palette.graphics.Palette.from(bitmap).generate()
                val swatch = palette.vibrantSwatch
                    ?: palette.mutedSwatch
                    ?: palette.darkVibrantSwatch
                    ?: palette.dominantSwatch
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
        containerColor = Palette.surface,
        title = {
            Text(
                text = "Sleep timer",
                style = MaterialTheme.typography.titleLarge,
                color = Palette.text,
            )
        },
        text = {
            Column {
                Text(
                    text = if (remainingMs > 0) "Pausing in ${formatClock(remainingMs)}" else "Playback will pause after the timer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.textDim,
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
                                    .background(if (selected) Palette.primary else Palette.card)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = "${minutes}m",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Palette.onPrimary else Palette.text,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = Palette.primary)
            }
        },
        dismissButton = {
            if (remainingMs > 0) {
                TextButton(onClick = onCancelTimer) {
                    Text("Cancel timer", color = Palette.danger)
                }
            }
        },
    )
}
