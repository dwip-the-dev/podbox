package com.dwip.podbox.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Episode
import com.dwip.podbox.play.PlayerHub
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: AppState,
    onOpenPlayer: () -> Unit,
    onOpenPodcast: (com.dwip.podbox.data.Podcast) -> Unit,
    onOpenSettings: () -> Unit,
    onGoSearch: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("All") }
    val playerUi by PlayerHub.ui.collectAsState()

    val episodes = app.latestEpisodes
    val filtered = remember(episodes, filter) {
        when (filter) {
            "New" -> episodes.filter { it.pubDate > System.currentTimeMillis() - 7 * 86_400_000L }
            "In progress" -> episodes.filter { app.store.progressFor(it.id) > 0 }
            "Not played" -> episodes.filter { app.store.progressFor(it.id) == 0L }
            else -> episodes
        }
    }

    val upNext = playerUi.episode ?: app.store.lastEpisode() ?: episodes.firstOrNull()
    val continueEpisodes = remember(episodes, playerUi.episode, playerUi.positionMs) {
        val fromSubs = episodes.filter { app.store.progressFor(it.id) > 0 }
        val last = playerUi.episode ?: app.store.lastEpisode()
        val combined = mutableListOf<Episode>()
        if (last != null) combined.add(last)
        combined.addAll(fromSubs.filter { it.id != last?.id })
        combined.filter { it.id != upNext?.id }.take(8)
    }
    val browseShelves = remember(app.discover, app.discoverExtra) {
        app.discover.entries.map { it.key to it.value } + app.discoverExtra
    }
    val showGoTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 3 }
    }
    val nearBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(nearBottom) {
        if (nearBottom) app.loadMoreDiscover()
    }

    Box(modifier = Modifier.fillMaxSize()) {
    PullToRefreshBox(
        isRefreshing = app.feedLoading,
        onRefresh = { app.refreshSubscriptions() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 150.dp),
        ) {
            // ------------------------------------------------------ header
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatDayHeader(),
                                style = TextStyles.labelLarge,
                                color = Palette.textDim,
                                letterSpacing = 1.4.sp,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Listen Now",
                                style = MaterialTheme.typography.displaySmall,
                                color = Palette.text,
                            )
                            Text(
                                text = "Hello, ${app.userName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.primary.copy(alpha = 0.85f),
                            )
                        }
                        GradientAvatar(
                            letter = app.userName,
                            size = 42,
                            modifier = Modifier.bouncyClickable(onClick = onOpenSettings, pressedScale = 0.92f),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }

            // ------------------------------------------------------ up next hero
            if (upNext != null) {
                item {
                    Column {
                        SectionHeader(
                            title = "Up Next",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        UpNextHero(
                            episode = upNext,
                            progressMs = playerUi.positionMs.takeIf { playerUi.episode?.id == upNext.id }
                                ?: app.store.progressFor(upNext.id),
                            isPlaying = playerUi.episode?.id == upNext.id && playerUi.isPlaying,
                            onClick = { app.play(upNext); onOpenPlayer() },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }

            // ------------------------------------------------------ your shows
            if (app.subscriptions.isNotEmpty()) {
                item {
                    Column {
                        SectionHeader(
                            title = "Your Shows",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(app.subscriptions, key = { it.feedUrl }) { podcast ->
                                PodcastTile(
                                    podcast = podcast,
                                    onClick = { onOpenPodcast(podcast) },
                                )
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }

            // ------------------------------------------------------ continue listening
            if (continueEpisodes.isNotEmpty()) {
                item {
                    Column {
                        SectionHeader(
                            title = "Continue Listening",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(continueEpisodes, key = { it.id }) { ep ->
                                ContinueCard(
                                    episode = ep,
                                    progressMs = playerUi.positionMs.takeIf { playerUi.episode?.id == ep.id }
                                        ?: app.store.progressFor(ep.id),
                                    isPlaying = playerUi.episode?.id == ep.id && playerUi.isPlaying,
                                    onClick = { app.play(ep); onOpenPlayer() },
                                )
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }

            // ------------------------------------------------------ latest episodes
            item {
                Column {
                    SectionHeader(
                        title = "Latest Episodes",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(listOf("All", "New", "In progress", "Not played")) { label ->
                            Chip(
                                label = label,
                                selected = filter == label,
                                onClick = { filter = label },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (app.feedLoading && episodes.isEmpty()) {
                items(4) {
                    ShimmerBox(
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .fillMaxWidth()
                            .height(88.dp),
                        radius = 18,
                    )
                }
            }

            if (filtered.isNotEmpty()) {
                items(filtered, key = { it.id }) { episode ->
                    EpisodeRow(
                        episode = episode,
                        progressMs = if (playerUi.episode?.id == episode.id) playerUi.positionMs
                        else app.store.progressFor(episode.id),
                        onPlay = { app.play(episode); onOpenPlayer() },
                        onClick = { app.play(episode); onOpenPlayer() },
                        onDownload = { app.download(episode) },
                        played = app.played.contains(episode.id),
                        onTogglePlayed = { app.togglePlayed(episode) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            } else if (episodes.isNotEmpty()) {
                item {
                    Text(
                        text = "Nothing matches this filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textDim,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }

            // ------------------------------------------------------ explore shelves (endless)
            if (browseShelves.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    SectionHeader(
                        title = "Explore More",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
                browseShelves.forEach { (genre, podcasts) ->
                    item(key = "browse_$genre") {
                        Column {
                            Spacer(Modifier.height(20.dp))
                            SectionHeader(
                                title = "Top in $genre",
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                items(podcasts.take(12), key = { "browse_${genre}_${it.feedUrl}" }) { podcast ->
                                    PodcastTile(
                                        podcast = podcast,
                                        onClick = { onOpenPodcast(podcast) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                if (app.discoverMoreLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShimmerBox(
                            modifier = Modifier.size(88.dp),
                            radius = 18,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(16.dp),
                                radius = 6,
                            )
                            Spacer(Modifier.height(8.dp))
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(12.dp),
                                radius = 6,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
    ScrollToTopButton(
        visible = showGoTop,
        onClick = { scope.launch { listState.animateScrollToItem(0) } },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 18.dp, bottom = 152.dp),
    )
    }
}

@Composable
private fun UpNextHero(
    episode: Episode,
    progressMs: Long,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val durationMs = (episode.durationSec * 1000).coerceAtLeast(1L)
    val fraction = (progressMs / durationMs.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(260),
        label = "upNextProgress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(204.dp)
            .clip(RoundedCornerShape(28.dp))
            .bouncyClickable(onClick = onClick, pressedScale = 0.985f)
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp)),
    ) {
        if (!episode.podcastArtwork.isNullOrBlank()) {
            AsyncImage(
                model = episode.podcastArtwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(24.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.30f),
                            Color.Black.copy(alpha = 0.72f),
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "UP NEXT",
                        style = TextStyles.labelSmall,
                        color = Color.White,
                        letterSpacing = 1.2.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = episode.podcastTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    val remaining = ((durationMs - progressMs) / 1000).coerceAtLeast(0)
                    Text(
                        text = if (remaining > 0) "${formatDuration(remaining)} left" else "Finished",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .bouncyClickable(onClick = onClick, pressedScale = 0.9f)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF15101F),
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedFraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Palette.primary),
                )
            }
        }
    }
}

@Composable
private fun ContinueCard(
    episode: Episode,
    progressMs: Long,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val durationMs = (episode.durationSec * 1000).coerceAtLeast(1L)
    val fraction = (progressMs / durationMs.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(240),
        label = "continueProgress",
    )
    Column(
        modifier = Modifier
            .width(268.dp)
            .glassSurface(radius = 22)
            .bouncyClickable(onClick = onClick, pressedScale = 0.97f)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Palette.cardHigh)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            ) {
                if (!episode.podcastArtwork.isNullOrBlank()) {
                    AsyncImage(
                        model = episode.podcastArtwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(66.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.podcastTitle.uppercase(),
                    style = TextStyles.labelLarge,
                    color = Palette.primary.copy(alpha = 0.85f),
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Palette.muted)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Palette.primary)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val remaining = ((durationMs - progressMs) / 1000).coerceAtLeast(0)
            Text(
                text = if (remaining > 0) "${formatDuration(remaining)} left" else "Finished",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.textDim,
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Palette.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Palette.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(radius = 24)
            .background(
                Brush.linearGradient(
                    listOf(Palette.primaryDim.copy(alpha = 0.35f), Color.Transparent)
                )
            )
            .padding(20.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Palette.text,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.textDim,
        )
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .bouncyClickable(onClick = onAction, pressedScale = 0.95f)
                .clip(RoundedCornerShape(14.dp))
                .background(Palette.primary)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = Palette.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
