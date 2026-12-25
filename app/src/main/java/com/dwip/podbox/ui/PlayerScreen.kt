package com.dwip.podbox.ui

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.pointerInput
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
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Cue
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Transcripts
import com.dwip.podbox.play.PlayerHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PlayerScreen(
    app: AppState,
    onClose: () -> Unit,
) {
    val ui by PlayerHub.ui.collectAsState()
    val episode = ui.episode
    val context = LocalContext.current
    var tab by remember { mutableStateOf("Transcript") }
    var showCaptions by remember { mutableStateOf(app.store.captionsEnabled) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var sleepRemaining by remember { mutableStateOf(PlayerHub.sleepRemainingMs()) }
    var bookmarkTick by remember { mutableStateOf(0) }
    var panelExpanded by remember(episode?.id) { mutableStateOf(false) }
    val playerBackdrop = rememberLayerBackdrop()

    // Dynamic player backdrop: pulled from the episode artwork so the screen feels continuous.
    val accent = rememberArtworkAccent(episode?.podcastArtwork)
    val backdropTop = remember(accent) { lerp(Palette.background, accent, 0.38f) }

    // Swipe down on the top area to collapse the player back to the mini player.
    var collapseOffset by remember { mutableStateOf(0f) }
    val closeThreshold = with(LocalDensity.current) { 110.dp.toPx() }
    val dismissDrag = rememberDraggableState { delta ->
        collapseOffset = (collapseOffset + delta).coerceAtLeast(0f)
    }

    // Load the subtitle track and chapter markers whenever the episode changes.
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
    val positionState = rememberUpdatedState(ui.positionMs)
    val activeCueIndex by remember(cues) {
        derivedStateOf { Transcripts.activeIndex(cues, positionState.value) }
    }
    val activeCue: Cue? = cues.getOrNull(activeCueIndex)
    val tabs = buildList {
        add("Transcript")
        if (app.chapters.isNotEmpty()) add("Chapters")
        add("Queue")
        add("Show notes")
    }
    LaunchedEffect(app.chapters) {
        if (tab == "Chapters" && app.chapters.isEmpty()) tab = "Transcript"
    }

    Box(modifier = Modifier.fillMaxSize().background(Palette.background)) {
        // Blurred full-bleed artwork backdrop (BitChord-style now-playing backdrop).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(playerBackdrop),
        ) {
            if (!episode?.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode?.podcastArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.25f
                            scaleY = 1.25f
                            alpha = 0.62f
                        }
                        .blur(46.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                backdropTop.copy(alpha = 0.62f),
                                Palette.background.copy(alpha = 0.86f),
                                Palette.background,
                            )
                        )
                    )
            )
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = collapseOffset
                alpha = (1f - collapseOffset / (closeThreshold * 3f)).coerceIn(0.55f, 1f)
            },
    ) {
        // ------------------------------------------------------------ top bar + artwork (swipe down to close)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .draggable(
                    orientation = Orientation.Vertical,
                    state = dismissDrag,
                    onDragStopped = { velocity ->
                        if (collapseOffset > closeThreshold || velocity > 900f) onClose()
                        collapseOffset = 0f
                    },
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close",
                        tint = Palette.text,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (showCaptions) Palette.primaryDim else Color.Transparent)
                        .border(1.dp, Palette.muted, RoundedCornerShape(8.dp))
                        .clickable {
                            showCaptions = !showCaptions
                            app.store.captionsEnabled = showCaptions
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "CC",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showCaptions) Palette.text else Palette.textDim,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.textDim,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    PlayerHub.addBookmark()
                    bookmarkTick++
                }) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Bookmark this moment",
                        tint = Palette.primary,
                    )
                }
                IconButton(onClick = {
                    val current = episode ?: return@IconButton
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, current.title + " — " + current.audioUrl)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(intent, "Share episode"))
                    }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share",
                        tint = Palette.textDim,
                    )
                }
            }

            if (episode == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Nothing playing",
                        style = MaterialTheme.typography.titleLarge,
                        color = Palette.textDim,
                    )
                }
            } else {
                // ------------------------------------------------------------ artwork + captions
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .aspectRatio(1f)
                        .shadow(
                            elevation = 24.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = accent.copy(alpha = 0.55f),
                            spotColor = Color.Black,
                        )
                        .clip(RoundedCornerShape(28.dp))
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
                    if (showCaptions && activeCue != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xCC000000))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = activeCue.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (episode == null) return@Column

        Spacer(Modifier.height(14.dp))

        // ------------------------------------------------------------ title
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Palette.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = episode.podcastTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.primary.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { app.toggleFavourite(episode) }) {
                Icon(
                    imageVector = if (app.isFavourite(episode.id)) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favourite",
                    tint = if (app.isFavourite(episode.id)) Palette.danger else Palette.textDim,
                )
            }
        }

        // ------------------------------------------------------------ playback error
        if (ui.error != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Palette.danger.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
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

        Spacer(Modifier.height(8.dp))

        // ------------------------------------------------------------ progress
        val duration = ui.durationMs.coerceAtLeast(1L)
        val position = ui.positionMs.coerceIn(0L, duration)
        var dragging by remember { mutableStateOf(false) }
        var dragValue by remember { mutableStateOf(0f) }

        Column(modifier = Modifier.padding(horizontal = 22.dp)) {
            Slider(
                value = if (dragging) dragValue else position.toFloat() / duration.toFloat(),
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = {
                    dragging = false
                    PlayerHub.seekTo((dragValue * duration).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = Palette.primary,
                    activeTrackColor = Palette.primary,
                    inactiveTrackColor = Palette.muted,
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatClock(if (dragging) (dragValue * duration).toLong() else position),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
                Text(
                    text = "-" + formatClock(duration - (if (dragging) (dragValue * duration).toLong() else position)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.textDim,
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // ------------------------------------------------------------ controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ControlButton(
                icon = Icons.Rounded.Loop,
                label = "${ui.speed}x",
                onClick = {
                    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
                    val current = speeds.indexOfFirst { kotlin.math.abs(it - ui.speed) < 0.01f }.coerceAtLeast(0)
                    PlayerHub.setSpeed(speeds[(current + 1) % speeds.size])
                },
            )
            ControlButton(
                icon = Icons.Rounded.Replay10,
                label = "10",
                onClick = { PlayerHub.seekBy(-10_000) },
            )
            Box(contentAlignment = Alignment.Center) {
                if (ui.isPlaying && !ui.isBuffering) PulsingHalo(active = true)
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .bouncyClickable(onClick = { PlayerHub.toggle() }, pressedScale = 0.9f)
                        .clip(CircleShape)
                        .background(Palette.text),
                    contentAlignment = Alignment.Center,
                ) {
                    if (ui.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(30.dp),
                            color = Palette.onPrimary,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Icon(
                            imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Palette.onPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }
            ControlButton(
                icon = Icons.Rounded.Forward30,
                label = "30",
                onClick = { PlayerHub.seekBy(30_000) },
            )
            ControlButton(
                icon = Icons.Rounded.Bedtime,
                label = if (sleepRemaining > 0) formatClock(sleepRemaining) else "Sleep",
                onClick = { showSleepDialog = true },
            )
        }

        Spacer(Modifier.height(10.dp))

        // ------------------------------------------------------------ tabs
        var tabDrag by remember { mutableStateOf(0f) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .pointerInput(tabs) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            tabDrag += dragAmount
                        },
                        onDragEnd = {
                            if (tabDrag < -36f) {
                                val next = (tabs.indexOf(tab) + 1).coerceAtMost(tabs.lastIndex)
                                tab = tabs[next]
                            } else if (tabDrag > 36f) {
                                val prev = (tabs.indexOf(tab) - 1).coerceAtLeast(0)
                                tab = tabs[prev]
                            }
                            tabDrag = 0f
                        },
                        onDragCancel = { tabDrag = 0f },
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            tabs.forEach { label ->
                val selected = tab == label
                Column(
                    modifier = Modifier.clickable {
                        tab = label
                        panelExpanded = true
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Palette.text else Palette.textDim,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (selected) Palette.primary else Color.Transparent)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // ------------------------------------------------------------ panel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .liquidGlass(playerBackdrop, radius = 26)
        ) {
            when (tab) {
                "Transcript" -> TranscriptPanel(
                    app = app,
                    cues = cues,
                    activeCueIndex = activeCueIndex,
                    bookmarkTick = bookmarkTick,
                    onSeek = { ms -> PlayerHub.seekTo(ms) },
                )
                "Chapters" -> ChaptersPanel(app, ui.positionMs)
                "Queue" -> QueuePanel(app)
                else -> ShowNotesPanel(episode)
            }
        }

        // ------------------------------------------------------------ expand handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .bouncyClickable(onClick = { panelExpanded = true }, pressedScale = 0.95f)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Expand panel",
                    tint = Palette.textDim,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    // ------------------------------------------------------------ expanded full-screen panel
    AnimatedVisibility(
        visible = panelExpanded && episode != null,
        enter = slideInVertically(tween(320)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(180)),
    ) {
        val currentEpisode = episode ?: return@AnimatedVisibility
        var collapseDrag by remember { mutableStateOf(0f) }
        val collapseThreshold = with(LocalDensity.current) { 70.dp.toPx() }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            backdropTop.copy(alpha = 0.96f),
                            Palette.background,
                            Palette.background,
                        )
                    )
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                collapseDrag += amount
                            },
                            onDragEnd = {
                                if (collapseDrag > collapseThreshold) panelExpanded = false
                                collapseDrag = 0f
                            },
                            onDragCancel = { collapseDrag = 0f },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { panelExpanded = false }) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize panel",
                        tint = Palette.text,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = tab,
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.text,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    PlayerHub.addBookmark()
                    bookmarkTick++
                }) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Bookmark this moment",
                        tint = Palette.primary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                tabs.forEach { label ->
                    val selected = tab == label
                    Column(
                        modifier = Modifier.clickable { tab = label },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Palette.text else Palette.textDim,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .height(2.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(if (selected) Palette.primary else Color.Transparent)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .liquidGlass(playerBackdrop, radius = 26, frosted = true)
            ) {
                when (tab) {
                    "Transcript" -> TranscriptPanel(
                        app = app,
                        cues = cues,
                        activeCueIndex = activeCueIndex,
                        bookmarkTick = bookmarkTick,
                        onSeek = { ms -> PlayerHub.seekTo(ms) },
                    )
                    "Chapters" -> ChaptersPanel(app, ui.positionMs)
                    "Queue" -> QueuePanel(app)
                    else -> ShowNotesPanel(currentEpisode)
                }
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
}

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

@Composable
private fun ControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Palette.text,
                modifier = Modifier.size(26.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Palette.textDim,
        )
    }
}

@Composable
private fun TranscriptPanel(
    app: AppState,
    cues: List<Cue>,
    activeCueIndex: Int,
    bookmarkTick: Int,
    onSeek: (Long) -> Unit,
) {
    if (app.transcriptLoading) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            LottieWaveform(modifier = Modifier.size(140.dp, 70.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Syncing the transcript",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.textDim,
            )
        }
        return
    }

    val message = app.transcriptMessage
    if (message != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "No transcript yet",
                style = MaterialTheme.typography.titleLarge,
                color = Palette.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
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
        return
    }

    val paragraphs = app.transcriptParagraphs
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    val matches = remember(paragraphs, query) {
        if (query.isBlank()) emptyList()
        else paragraphs.mapIndexedNotNull { index, paragraph ->
            if (paragraph.text.contains(query, ignoreCase = true)) index else null
        }
    }
    val bookmarks = remember(app.transcriptEpisode, bookmarkTick) {
        PlayerHub.bookmarks()
    }
    val activeParagraph = remember(paragraphs, activeCueIndex) {
        paragraphs.indexOfFirst { p -> p.cues.any { it == cues.getOrNull(activeCueIndex) } }
    }

    LaunchedEffect(activeParagraph) {
        if (activeParagraph >= 0) {
            runCatching {
                listState.animateScrollToItem(
                    index = activeParagraph,
                    scrollOffset = -200,
                )
            }
        }
    }

    LaunchedEffect(query) {
        if (query.isNotBlank() && matches.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(matches.first()) }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (bookmarks.isNotEmpty()) {
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(bookmarks) { mark ->
                    Chip(
                        label = formatClock(mark),
                        selected = false,
                        onClick = { onSeek(mark) },
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Palette.card)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = Palette.textDim,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                textStyle = androidx.compose.ui.text.TextStyle(color = Palette.text, fontSize = 14.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.primary),
                singleLine = true,
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = "Search the transcript",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.textFaint,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                Text(
                    text = matches.size.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.primary,
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        ) {
            items(paragraphs.size) { index ->
                val paragraph = paragraphs[index]
                val isMatch = query.isNotBlank() && matches.contains(index)
                val isActive = paragraph.cues.any { it == cues.getOrNull(activeCueIndex) }
                val isPast = paragraph.endMs < (cues.getOrNull(activeCueIndex)?.startMs ?: 0L)
                Text(
                    text = paragraph.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        lineHeight = 26.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = when {
                        isActive -> Palette.text
                        isPast -> Palette.textFaint
                        else -> Palette.textDim
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSeek(paragraph.startMs) }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .then(
                            if (isActive || isMatch) {
                                Modifier.background(
                                    if (isMatch) Palette.primary.copy(alpha = 0.16f)
                                    else Palette.primaryDim.copy(alpha = 0.18f)
                                )
                            } else Modifier
                        ),
                )
            }
        }
    }
}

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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        items(app.chapters.size) { index ->
            val chapter = app.chapters[index]
            val isActive = index == active
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isActive) Palette.primaryDim.copy(alpha = 0.22f) else Palette.surface)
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
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun QueuePanel(app: AppState) {
    if (app.queue.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Queue is empty",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.textDim,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        items(app.queue, key = { it.id }) { ep ->
            EpisodeRow(
                episode = ep,
                progressMs = 0L,
                onPlay = { app.play(ep) },
                onClick = { app.play(ep) },
                onQueue = { app.removeFromQueue(ep) },
            )
        }
    }
}

@Composable
private fun ShowNotesPanel(episode: Episode) {
    val notes = episode.description
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
    ) {
        if (notes.isNullOrBlank()) {
            Text(
                text = "No show notes for this episode.",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.textDim,
            )
        } else {
            LazyColumn {
                item {
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                        color = Palette.text.copy(alpha = 0.92f),
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}
