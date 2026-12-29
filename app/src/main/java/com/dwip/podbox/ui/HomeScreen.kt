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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.play.PlayerHub

/** BitChord-style curated Home: logo, mood chips, Top Picks, Continue, Shows, Latest. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: AppState,
    onOpenPlayer: () -> Unit,
    onOpenPodcast: (Podcast) -> Unit,
    onOpenSettings: () -> Unit,
    onGoSearch: () -> Unit,
) {
    val playerUi by PlayerHub.ui.collectAsState()
    var selectedChip by remember { mutableStateOf<String?>(null) }

    val episodes = app.latestEpisodes
    val topPicks = remember(episodes) { episodes.take(8) }
    val chipNames = remember(app.interests, app.discover) {
        (app.interests.ifEmpty { app.discover.keys.toList() })
            .distinctBy { it.lowercase() }
            .take(8)
    }
    val chipPodcasts = remember(selectedChip, app.discover, app.discoverExtra) {
        val chip = selectedChip ?: return@remember emptyList()
        val direct = app.discover[chip].orEmpty()
        if (direct.isNotEmpty()) return@remember direct
        val all = app.discover.values.flatten() + app.discoverExtra.flatMap { it.second }
        all.filter {
            it.genre?.contains(chip, ignoreCase = true) == true ||
                it.title.contains(chip, ignoreCase = true)
        }.distinctBy { it.feedUrl }.take(30)
    }
    // Keep the selected mood chip in sync with the available chips so a stale pick
    // (e.g. after interests change) can't leave a dangling "Top in ..." section.
    LaunchedEffect(chipNames) {
        if (selectedChip != null && selectedChip !in chipNames) selectedChip = null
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

    PullToRefreshBox(
        isRefreshing = app.feedLoading,
        onRefresh = { app.refreshSubscriptions(force = true) },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 150.dp),
        ) {
            // ------------------------------------------------------ logo & avatar
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PodBoxWordmark(modifier = Modifier.weight(1f))
                    ProfileAvatar(
                        letter = app.userName,
                        photoPath = app.profileImagePath,
                        size = 40,
                        modifier = Modifier
                            .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .bouncyClickable(onClick = onOpenSettings, pressedScale = 0.92f)
                            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Open settings" },
                    )
                }
            }

            // ------------------------------------------------------ mood chips
            if (chipNames.isNotEmpty()) {
                item(key = "chips") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(chipNames, key = { it }) { chip ->
                            Chip(
                                label = chip,
                                selected = selectedChip == chip,
                                onClick = { selectedChip = if (selectedChip == chip) null else chip },
                            )
                        }
                    }
                }
            }

            if (selectedChip != null) {
                item(key = "chip_header") {
                    SectionHeader(
                        title = "Top in $selectedChip",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                if (chipPodcasts.isEmpty()) {
                    item {
                        Text(
                            text = "Nothing in this mood yet. Pull to refresh or try another chip.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.textDim,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        )
                    }
                } else {
                    items(chipPodcasts, key = { "chip_${it.feedUrl}" }) { podcast ->
                        PodcastListRow(
                            podcast = podcast,
                            onClick = { onOpenPodcast(podcast) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            } else {
                // -------------------------------------------------- top picks (3:4 portrait)
                item(key = "top_picks") {
                    Shelf(title = "Top Picks for You") {
                        if (topPicks.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(topPicks, key = { "pick_${it.id}" }) { ep ->
                                    TopPickCard(
                                        episode = ep,
                                        onClick = { app.play(ep); onOpenPlayer() },
                                    )
                                }
                            }
                        } else if (app.feedLoading) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(3, key = { "pick_shimmer_$it" }) {
                                    ShimmerBox(modifier = Modifier.width(180.dp).height(240.dp), radius = 12)
                                }
                            }
                        } else {
                            Text(
                                text = "Subscribe to a few shows and fresh picks will land here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Palette.textDim,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }

                // -------------------------------------------------- continue listening
                if (continueEpisodes.isNotEmpty()) {
                    item(key = "continue") {
                        Shelf(title = "Continue Listening") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(continueEpisodes, key = { "cont_${it.id}" }) { ep ->
                                    ContinueCard(
                                        episode = ep,
                                        progressMs = playerUi.positionMs.takeIf { playerUi.episode?.id == ep.id }
                                            ?: app.store.progressFor(ep.id),
                                        isPlaying = playerUi.episode?.id == ep.id && playerUi.isPlaying,
                                        onClick = { app.play(ep); onOpenPlayer() },
                                    )
                                }
                            }
                        }
                    }
                }

                // -------------------------------------------------- your shows (150dp squares)
                if (app.subscriptions.isNotEmpty()) {
                    item(key = "shows") {
                        Shelf(title = "Your Shows") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(app.subscriptions, key = { it.feedUrl }) { podcast ->
                                    PodcastTile(
                                        podcast = podcast,
                                        onClick = { onOpenPodcast(podcast) },
                                        tileSize = 150,
                                    )
                                }
                            }
                        }
                    }
                }

                // -------------------------------------------------- latest episodes
                item(key = "latest_header") {
                    SectionHeader(
                        title = "Latest Episodes",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                if (app.feedLoading && episodes.isEmpty()) {
                    items(3, key = { "latest_skeleton_$it" }) {
                        ShimmerBox(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .fillMaxWidth()
                                .height(72.dp),
                            radius = 12,
                        )
                    }
                }
                items(episodes.take(20), key = { "latest_${it.id}" }) { episode ->
                    EpisodeRow(
                        episode = episode,
                        progressMs = if (playerUi.episode?.id == episode.id) playerUi.positionMs
                        else app.store.progressFor(episode.id),
                        onPlay = { app.play(episode); onOpenPlayer() },
                        onClick = { app.play(episode); onOpenPlayer() },
                        onDownload = { app.toggleDownload(episode) },
                        played = app.played.contains(episode.id),
                        onTogglePlayed = { app.togglePlayed(episode) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (episodes.isEmpty() && !app.feedLoading) {
                    item {
                        if (app.subscriptions.isEmpty()) {
                            EmptyStateCard(
                                title = "Nothing to play yet",
                                body = "Follow a few shows and your latest episodes will land here.",
                                actionLabel = "Search podcasts",
                                onAction = onGoSearch,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        } else {
                            Text(
                                text = "Couldn't load episodes. Pull to refresh.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Palette.textDim,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun Shelf(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = title,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
        content()
    }
}

@Composable
private fun PodBoxWordmark(modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(12, 26, 18, 30, 14).forEach { h ->
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(h.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = "PodBox",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            letterSpacing = (-0.5).sp,
        )
    }
}

@Composable
private fun TopPickCard(
    episode: Episode,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(180.dp)
            .height(240.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
            .bouncyClickable(onClick = onClick, pressedScale = 0.96f)
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = episode.title }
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
                    .background(Brush.linearGradient(listOf(Palette.cardHigh, Palette.background)))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.18f),
                        1f to Color.Black.copy(alpha = 0.85f),
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = episode.podcastTitle.uppercase(),
                color = Color.White.copy(alpha = 0.70f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = episode.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PodcastListRow(
    podcast: Podcast,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .bouncyClickable(onClick = onClick, pressedScale = 0.985f)
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = podcast.title }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Palette.cardHigh)
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
        ) {
            if (!podcast.artwork.isNullOrBlank()) {
                AsyncImage(
                    model = podcast.artwork,
                    contentDescription = podcast.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = podcast.title,
                style = MaterialTheme.typography.titleMedium,
                color = Palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(podcast.author.takeIf { it.isNotBlank() }, podcast.genre)
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Palette.textFaint,
            modifier = Modifier.size(22.dp),
        )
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
            .width(220.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.card)
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            .bouncyClickable(onClick = onClick, pressedScale = 0.97f)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.cardHigh)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
            ) {
                if (!episode.podcastArtwork.isNullOrBlank()) {
                    AsyncImage(
                        model = episode.podcastArtwork,
                        contentDescription = episode.podcastTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.podcastTitle.uppercase(),
                    style = TextStyles.labelSmall,
                    color = Palette.textDim,
                    letterSpacing = 0.5.sp,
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
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.20f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f))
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
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .bouncyClickable(onClick = onClick, pressedScale = 0.9f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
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
            .glassSurface(radius = 12)
            .padding(20.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Palette.text)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.textDim)
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .bouncyClickable(onClick = onAction, pressedScale = 0.95f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}
