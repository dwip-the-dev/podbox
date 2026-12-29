package com.dwip.podbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.play.PlayerHub

private val sortOptions = listOf("Newest", "Oldest", "A–Z", "Longest")

@Composable
fun PodcastDetailScreen(
    app: AppState,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val podcast: Podcast? = app.detailPodcast
    val playerUi by PlayerHub.ui.collectAsState()
    var sort by remember(podcast?.feedUrl) { mutableStateOf(sortOptions.first()) }
    var episodeQuery by remember(podcast?.feedUrl) { mutableStateOf("") }
    var menuEpisode by remember(podcast?.feedUrl) { mutableStateOf<Episode?>(null) }

    if (podcast == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Nothing selected",
                style = MaterialTheme.typography.titleLarge,
                color = Palette.textDim,
            )
        }
        return
    }

    val subscribed = app.isSubscribed(podcast.feedUrl)
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val visibleEpisodes = remember(app.detailEpisodes, sort, episodeQuery) {
        val q = episodeQuery.trim()
        val filtered = if (q.isEmpty()) app.detailEpisodes else app.detailEpisodes.filter { ep ->
            ep.title.contains(q, ignoreCase = true) ||
                ep.description?.contains(q, ignoreCase = true) == true
        }
        when (sort) {
            "Oldest" -> filtered.sortedBy { it.pubDate }
            "A–Z" -> filtered.sortedBy { it.title.lowercase() }
            "Longest" -> filtered.sortedByDescending { it.durationSec }
            else -> filtered.sortedByDescending { it.pubDate }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(8.dp))
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Palette.text,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(132.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Palette.cardHigh)
                            .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                    ) {
                        if (!podcast.artwork.isNullOrBlank()) {
                            AsyncImage(
                                model = podcast.artwork,
                                contentDescription = podcast.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(132.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = podcast.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Palette.text,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = podcast.author,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.textDim,
                            maxLines = 2,
                        )
                        Spacer(Modifier.height(12.dp))
                        var followBurst by remember(podcast?.feedUrl) { mutableStateOf(0) }
                        Box(
                            modifier = Modifier.height(44.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            ConfettiBurst(trigger = followBurst, modifier = Modifier.size(180.dp))
                            Box(
                                modifier = Modifier
                                    .bouncyClickable(
                                        onClick = {
                                            if (subscribed) {
                                                app.unsubscribe(podcast)
                                            } else {
                                                app.subscribe(podcast)
                                                followBurst++
                                            }
                                        },
                                        pressedScale = 0.93f,
                                    )
                                    .semantics(mergeDescendants = true) { role = Role.Button }
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (subscribed) Palette.card else Palette.primary)
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = if (subscribed) "Following" else "Follow",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (subscribed) Palette.primary else Palette.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (!podcast.description.isNullOrBlank()) {
                    Text(
                        text = podcast.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textDim,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(18.dp))
                }
                SectionHeader(
                    title = "Episodes",
                    actionLabel = if (app.detailLoading) null else "${visibleEpisodes.size}",
                )
                Spacer(Modifier.height(10.dp))

                // Episode search
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(radius = 16)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Palette.textDim,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = episodeQuery,
                        onValueChange = { episodeQuery = it },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Search episodes" },
                        textStyle = TextStyle(color = Palette.text, fontSize = 14.sp),
                        cursorBrush = SolidColor(Palette.primary),
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onSearch = { keyboardController?.hide() },
                        ),
                        decorationBox = { inner ->
                            if (episodeQuery.isEmpty()) {
                                Text(
                                    text = "Search episodes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Palette.textFaint,
                                )
                            }
                            inner()
                        },
                    )
                    if (episodeQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { episodeQuery = "" },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear episode search",
                                tint = Palette.textDim,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                // Sort options
                LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    items(sortOptions, key = { it }) { option ->
                        Chip(
                            label = option,
                            selected = sort == option,
                            onClick = { sort = option },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (app.detailLoading) {
            items(4, key = { "detail_shimmer_$it" }) {
                ShimmerBox(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .height(84.dp),
                    radius = 16,
                )
            }
        }

        items(visibleEpisodes, key = { it.id }) { episode ->
            EpisodeRow(
                episode = episode,
                progressMs = if (playerUi.episode?.id == episode.id) playerUi.positionMs
                else app.store.progressFor(episode.id),
                onPlay = { app.play(episode); onOpenPlayer() },
                onClick = { app.play(episode); onOpenPlayer() },
                onQueue = { app.addToQueue(episode) },
                onMore = { menuEpisode = episode },
                onDownload = { app.toggleDownload(episode) },
                played = app.played.contains(episode.id),
                onTogglePlayed = { app.togglePlayed(episode) },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        if (!app.detailLoading && visibleEpisodes.isEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
                    Text(
                        text = if (episodeQuery.isNotBlank()) "No episodes match \"$episodeQuery\"."
                        else "This feed did not return any episodes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textDim,
                    )
                    if (episodeQuery.isBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .bouncyClickable(onClick = { app.openPodcast(podcast, force = true) }, pressedScale = 0.94f)
                                .semantics(mergeDescendants = true) { role = Role.Button }
                                .clip(RoundedCornerShape(14.dp))
                                .background(Palette.primary)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "Try again",
                                style = MaterialTheme.typography.labelLarge,
                                color = Palette.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }

    val selected = menuEpisode
    if (selected != null) {
        val downloaded = app.downloads.any { it.id == selected.id }
        AlertDialog(
            onDismissRequest = { menuEpisode = null },
            containerColor = Palette.card,
            titleContentColor = Palette.text,
            title = {
                Text(
                    text = selected.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column {
                    EpisodeMenuAction("Play next") {
                        app.playNext(selected)
                        menuEpisode = null
                    }
                    EpisodeMenuAction("Add to queue") {
                        app.addToQueue(selected)
                        menuEpisode = null
                    }
                    EpisodeMenuAction(if (app.played.contains(selected.id)) "Mark as unplayed" else "Mark as played") {
                        app.togglePlayed(selected)
                        menuEpisode = null
                    }
                    EpisodeMenuAction(if (downloaded) "Remove download" else "Download episode") {
                        app.toggleDownload(selected)
                        menuEpisode = null
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { menuEpisode = null }) {
                    Text("Close", color = Palette.primary)
                }
            },
        )
    }
}

@Composable
private fun EpisodeMenuAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = Palette.text,
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(onClick = onClick, pressedScale = 0.98f)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .padding(vertical = 12.dp),
    )
}
