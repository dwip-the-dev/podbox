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
import androidx.compose.material.icons.rounded.KeyboardArrowRight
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.play.PlayerHub
import kotlinx.coroutines.launch
import kotlin.random.Random

private sealed interface EndlessRow {
    val key: String
    data class EpisodesBlock(
        override val key: String,
        val title: String,
        val items: List<Episode>,
    ) : EndlessRow
    data class PodcastShelf(
        override val key: String,
        val title: String,
        val podcasts: List<Podcast>,
    ) : EndlessRow
    data class PodcastListBlock(
        override val key: String,
        val title: String,
        val podcasts: List<Podcast>,
    ) : EndlessRow
}

private fun buildEndlessRows(
    pages: Int,
    pool: List<Episode>,
    podcasts: List<Podcast>,
): List<EndlessRow> {
    val rows = mutableListOf<EndlessRow>()
    val shelfTitles = listOf(
        "Random recommendations",
        "More shows for you",
        "Your library, reshuffled",
        "Fresh discoveries",
        "Because you listen to podcasts",
    )
    for (page in 0 until pages) {
        if (pool.isNotEmpty()) {
            val eps = pool.shuffled(Random(page * 31 + 11)).take(5)
            rows += EndlessRow.EpisodesBlock(
                key = "endless_eps_$page",
                title = if (page == 0) "More episodes for you" else "Recommended for you",
                items = eps,
            )
        }
        if (podcasts.isNotEmpty()) {
            val shelf = podcasts.shuffled(Random(page * 17 + 5)).take(12)
            rows += EndlessRow.PodcastShelf(
                key = "endless_shelf_$page",
                title = shelfTitles[page % shelfTitles.size],
                podcasts = shelf,
            )
        }
        if (pool.isEmpty() && podcasts.isNotEmpty()) {
            val list = podcasts.shuffled(Random(page * 13 + 2)).take(6)
            rows += EndlessRow.PodcastListBlock(
                key = "endless_list_$page",
                title = "Discover something new",
                podcasts = list,
            )
        }
    }
    return rows
}

/**
 * Endless Home feed: wordmark header, mood chips, tall Top Picks and an infinite
 * mix of episode recommendations and reshuffled shows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: AppState,
    onOpenPlayer: () -> Unit,
    onOpenPodcast: (Podcast) -> Unit,
    onOpenSettings: () -> Unit,
    onGoSearch: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val playerUi by PlayerHub.ui.collectAsState()
    var filter by remember { mutableStateOf("All") }
    var selectedChip by remember { mutableStateOf<String?>(null) }
    var endlessPages by remember { mutableStateOf(1) }

    val episodes = app.latestEpisodes
    val filtered = remember(episodes, filter) {
        when (filter) {
            "New" -> episodes.filter { it.pubDate > System.currentTimeMillis() - 7 * 86_400_000L }
            "In progress" -> episodes.filter { app.store.progressFor(it.id) > 0 }
            "Not played" -> episodes.filter { app.store.progressFor(it.id) == 0L }
            else -> episodes
        }
    }

    val topPicks = remember(episodes) { episodes.take(10) }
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
    val upNext = playerUi.episode ?: app.store.lastEpisode() ?: episodes.firstOrNull()
    val continueEpisodes = remember(episodes, playerUi.episode) {
        val fromSubs = episodes.filter { app.store.progressFor(it.id) > 0 }
        val last = playerUi.episode ?: app.store.lastEpisode()
        val combined = mutableListOf<Episode>()
        if (last != null) combined.add(last)
        combined.addAll(fromSubs.filter { it.id != last?.id })
        combined.filter { it.id != upNext?.id }.take(8)
    }

    val episodePool = remember(episodes, app.downloads) {
        (episodes + app.downloads).distinctBy { it.id }
    }
    val podcastPool = remember(app.subscriptions, app.discover, app.discoverExtra) {
        (app.subscriptions + app.discover.values.flatten() + app.discoverExtra.flatMap { it.second })
            .distinctBy { it.feedUrl }
    }
    val endlessRows = remember(endlessPages, episodePool, podcastPool) {
        buildEndlessRows(endlessPages, episodePool, podcastPool)
    }
    val showGoTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 3 }
    }

    LaunchedEffect(listState, endlessPages) {
        snapshotFlow {
            val layout = listState.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) to layout.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (total > 0 && lastVisible >= total - 3) {
                endlessPages += 1
                app.loadMoreDiscover()
            }
        }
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 18.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PodBoxWordmark()
                        }
                        GradientAvatar(
                            letter = app.userName,
                            size = 40,
                            modifier = Modifier
                                .border(2.dp, Palette.primary.copy(alpha = 0.55f), CircleShape)
                                .padding(2.dp)
                                .bouncyClickable(onClick = onOpenSettings, pressedScale = 0.92f),
                        )
                    }
                }

                // ------------------------------------------------------ mood chips
                if (chipNames.isNotEmpty()) {
                    item(key = "chips") {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(chipNames) { chip ->
                                Chip(
                                    label = chip,
                                    selected = selectedChip == chip,
                                    onClick = {
                                        selectedChip = if (selectedChip == chip) null else chip
                                    },
                                )
                            }
                        }
                    }
                }

                if (selectedChip != null) {
                    // -------------------------------------------------- chip feed
                    item(key = "chip_header") {
                        SectionHeader(
                            title = "Top in $selectedChip",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    if (chipPodcasts.isEmpty()) {
                        item {
                            Text(
                                text = "Nothing in this mood yet. Pull to refresh or try another chip.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Palette.textDim,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            )
                        }
                    } else {
                        items(chipPodcasts, key = { "chip_${it.feedUrl}" }) { podcast ->
                            PodcastListRow(
                                podcast = podcast,
                                onClick = { onOpenPodcast(podcast) },
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }
                } else {
                    // -------------------------------------------------- top picks
                    item(key = "top_picks") {
                        Column(Modifier.padding(bottom = 26.dp)) {
                            SectionHeader(
                                title = "Top Picks for You",
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            if (topPicks.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(3) {
                                        ShimmerBox(
                                            modifier = Modifier.width(172.dp).height(232.dp),
                                            radius = 14,
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Subscribe to a few shows and fresh picks will land here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Palette.textDim,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                    }

                    // -------------------------------------------------- continue listening
                    if (continueEpisodes.isNotEmpty()) {
                        item(key = "continue") {
                            Column(Modifier.padding(bottom = 26.dp)) {
                                SectionHeader(
                                    title = "Continue Listening",
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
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

                    // -------------------------------------------------- your shows
                    if (app.subscriptions.isNotEmpty()) {
                        item(key = "shows") {
                            Column(Modifier.padding(bottom = 26.dp)) {
                                SectionHeader(
                                    title = "Your Shows",
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(app.subscriptions, key = { it.feedUrl }) { podcast ->
                                        PodcastTile(
                                            podcast = podcast,
                                            onClick = { onOpenPodcast(podcast) },
                                            tileSize = 116,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // -------------------------------------------------- latest episodes
                    item(key = "latest_header") {
                        Column {
                            SectionHeader(
                                title = "Latest Episodes",
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(listOf("All", "New", "In progress", "Not played")) { label ->
                                    Chip(
                                        label = label,
                                        selected = filter == label,
                                        onClick = { filter = label },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    if (app.feedLoading && episodes.isEmpty()) {
                        items(3, key = { "latest_skeleton_$it" }) {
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
                                onDownload = { app.toggleDownload(episode) },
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

                    // -------------------------------------------------- endless feed
                    items(endlessRows, key = { it.key }) { row ->
                        when (row) {
                            is EndlessRow.EpisodesBlock -> {
                                Column(Modifier.padding(bottom = 8.dp)) {
                                    SectionHeader(
                                        title = row.title,
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    row.items.forEach { ep ->
                                        EpisodeRow(
                                            episode = ep,
                                            progressMs = if (playerUi.episode?.id == ep.id) playerUi.positionMs
                                            else app.store.progressFor(ep.id),
                                            onPlay = { app.play(ep); onOpenPlayer() },
                                            onClick = { app.play(ep); onOpenPlayer() },
                                            onDownload = { app.toggleDownload(ep) },
                                            played = app.played.contains(ep.id),
                                            onTogglePlayed = { app.togglePlayed(ep) },
                                            modifier = Modifier.padding(horizontal = 20.dp),
                                        )
                                    }
                                }
                            }
                            is EndlessRow.PodcastShelf -> {
                                Column(Modifier.padding(bottom = 26.dp)) {
                                    SectionHeader(
                                        title = row.title,
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        items(row.podcasts, key = { "shelf_${row.key}_${it.feedUrl}" }) { podcast ->
                                            PodcastTile(
                                                podcast = podcast,
                                                onClick = { onOpenPodcast(podcast) },
                                                tileSize = 104,
                                            )
                                        }
                                    }
                                }
                            }
                            is EndlessRow.PodcastListBlock -> {
                                Column(Modifier.padding(bottom = 8.dp)) {
                                    SectionHeader(
                                        title = row.title,
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                    row.podcasts.forEach { podcast ->
                                        PodcastListRow(
                                            podcast = podcast,
                                            onClick = { onOpenPodcast(podcast) },
                                            modifier = Modifier.padding(horizontal = 20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // -------------------------------------------------- loading tail
                    item(key = "tail") {
                        if (app.discoverMoreLoading) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ShimmerBox(modifier = Modifier.size(88.dp), radius = 18)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    ShimmerBox(modifier = Modifier.fillMaxWidth(0.7f).height(16.dp), radius = 6)
                                    Spacer(Modifier.height(8.dp))
                                    ShimmerBox(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp), radius = 6)
                                }
                            }
                        } else {
                            Spacer(Modifier.height(24.dp))
                        }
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
private fun PodBoxWordmark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(9, 18, 12).forEach { h ->
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(h.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Palette.primary)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "PodBox",
            color = Palette.text,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 26.sp,
            letterSpacing = (-1).sp,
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
            .width(172.dp)
            .height(232.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .bouncyClickable(onClick = onClick, pressedScale = 0.96f)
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
                    .background(Brush.linearGradient(listOf(Palette.primaryDim, Palette.primaryDeep)))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Black.copy(alpha = 0.88f),
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.38f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play",
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = "NEW FROM ${episode.podcastTitle.uppercase()}",
                color = Color.White.copy(alpha = 0.72f),
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = episode.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val dur = formatDuration(episode.durationSec)
            if (dur.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = dur,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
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
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Palette.cardHigh)
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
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
                style = MaterialTheme.typography.bodySmall,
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
