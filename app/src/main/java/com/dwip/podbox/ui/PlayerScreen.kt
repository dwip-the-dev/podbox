package com.dwip.podbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import android.content.Intent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Cue
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Transcripts
import com.dwip.podbox.play.PlayerHub
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    app: AppState,
    onClose: () -> Unit,
) {
    val ui by PlayerHub.ui.collectAsState()
    val episode = ui.episode
    var tab by remember { mutableStateOf("Transcript") }
    var showCaptions by remember { mutableStateOf(app.store.captionsEnabled) }

    // Load the subtitle track and chapter markers whenever the episode changes.
    LaunchedEffect(episode?.id) {
        episode?.let {
            app.loadTranscript(it)
            app.loadChapters(it)
        }
    }

    var bookmarkTick by remember { mutableStateOf(0) }

    val cues = app.transcriptCues
    val positionState = rememberUpdatedState(ui.positionMs)
    val activeCueIndex by remember(cues) {
        derivedStateOf { Transcripts.activeIndex(cues, positionState.value) }
    }
    val activeCue: Cue? = cues.getOrNull(activeCueIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF15132B), Palette.background, Palette.background)
                )
            ),
    ) {
        // ------------------------------------------------------------ top bar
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
            val shareContext = LocalContext.current
            IconButton(onClick = {
                val current = episode ?: return@IconButton
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, current.title + " — " + current.audioUrl)
                }
                runCatching {
                    shareContext.startActivity(Intent.createChooser(intent, "Share episode"))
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
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nothing playing",
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.textDim,
                )
            }
            return@Column
        }

        // ------------------------------------------------------------ artwork + captions
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .aspectRatio(1f)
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

        Spacer(Modifier.height(16.dp))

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

        Spacer(Modifier.height(10.dp))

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

        Spacer(Modifier.height(8.dp))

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
                    val next = speeds[(speeds.indexOfFirst { it == ui.speed }.coerceAtLeast(0) + 1) % speeds.size]
                    PlayerHub.setSpeed(next)
                },
            )
            ControlButton(
                icon = Icons.Rounded.Replay10,
                label = "10",
                onClick = { PlayerHub.seekBy(-10_000) },
            )
            Box(contentAlignment = Alignment.Center) {
                if (ui.isPlaying) PulsingHalo(active = true)
                if (ui.isBuffering) {
                    LottiePulseRing(modifier = Modifier.size(104.dp))
                }
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(Palette.text)
                        .clickable { PlayerHub.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Palette.onPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            ControlButton(
                icon = Icons.Rounded.Forward30,
                label = "30",
                onClick = { PlayerHub.seekBy(30_000) },
            )
            ControlButton(
                icon = Icons.Rounded.Bedtime,
                label = "Sleep",
                onClick = { PlayerHub.startSleepTimer(30) },
            )
        }

        Spacer(Modifier.height(14.dp))

        // ------------------------------------------------------------ tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val tabs = buildList {
                add("Transcript")
                if (app.chapters.isNotEmpty()) add("Chapters")
                add("Queue")
                add("Show notes")
            }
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

        // ------------------------------------------------------------ panel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Palette.surface)
        ) {
            when (tab) {
                "Transcript" -> TranscriptPanel(
                    app = app,
                    cues = cues,
                    activeCueIndex = activeCueIndex,
                    onSeek = { ms -> PlayerHub.seekTo(ms) },
                )
                "Chapters" -> ChaptersPanel(app, ui.positionMs)
                "Queue" -> QueuePanel(app)
                else -> ShowNotesPanel(episode)
            }
        }
    }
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
    val bookmarks = remember(app.transcriptEpisode, app.chapters) {
        PlayerHub.bookmarks()
    }
    val activeParagraph = remember(paragraphs, activeCueIndex) {
        paragraphs.indexOfFirst { p -> p.cues.any { it == cues.getOrNull(activeCueIndex) } }
    }

    LaunchedEffect(activeParagraph) {
        if (activeParagraph >= 0) {
            // Keep the spoken line centred while the episode plays.
            runCatching {
                listState.animateScrollToItem(
                    index = activeParagraph,
                    scrollOffset = -200,
                )
            }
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
                    text = if (matches.isEmpty()) "0" else matches.size.toString(),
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
                        if (isActive) {
                            Modifier.background(Palette.primaryDim.copy(alpha = 0.18f))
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
