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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.play.PlayerHub
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    app: AppState,
    onOpenPodcast: (Podcast) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onGoDiscover: () -> Unit = {},
) {
    val playerUi by PlayerHub.ui.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showGoTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }
    var pendingDelete by remember { mutableStateOf<Episode?>(null) }
    var bookmarkRevision by remember { mutableStateOf(0) }
    // Bookmarks can be added/removed while the player overlay is open on top of this screen.
    // Re-read them when the player state changes as well as on local removal.
    val bookmarks = remember(
        bookmarkRevision,
        playerUi.episode?.id,
        playerUi.isPlaying,
        playerUi.positionMs / 1000L,
    ) { app.allBookmarks() }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.displaySmall,
                        color = Palette.text,
                        modifier = Modifier.weight(1f),
                    )
                    ProfileAvatar(
                        letter = app.userName,
                        photoPath = app.profileImagePath,
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable(onClick = onOpenSettings)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Open settings"
                            },
                    )
                }
                Spacer(Modifier.height(18.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(
                        icon = Icons.Rounded.QueueMusic,
                        value = app.queue.size,
                        label = "Queue",
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        icon = Icons.Rounded.Favorite,
                        value = app.favourites.size,
                        label = "Favourites",
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        icon = Icons.Rounded.DownloadDone,
                        value = app.downloads.size,
                        label = "Downloads",
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        if (playerUi.episode != null) {
            item {
                Column {
                    SectionHeader(
                        title = "Now playing",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(listOfNotNull(playerUi.episode), key = { it.id }) { ep ->
                            Column(
                                modifier = Modifier
                                    .width(120.dp)
                                    .clickable(onClick = onOpenPlayer)
                                    .semantics(mergeDescendants = true) { role = Role.Button },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(120.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Palette.cardHigh)
                                ) {
                                    if (!ep.podcastArtwork.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ep.podcastArtwork,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(120.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = ep.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Palette.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = ep.podcastTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Palette.textDim,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        if (app.downloads.isNotEmpty()) {
            item {
                Column {
                    SectionHeader(
                        title = "Downloads",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            items(app.downloads, key = { "dl_${it.id}" }) { ep ->
                EpisodeRow(
                    episode = ep,
                    progressMs = if (playerUi.episode?.id == ep.id) playerUi.positionMs else app.store.progressFor(ep.id),
                    onPlay = { app.play(ep); onOpenPlayer() },
                    onClick = { app.play(ep); onOpenPlayer() },
                    onMore = { pendingDelete = ep },
                    played = app.played.contains(ep.id),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        if (app.subscriptions.isNotEmpty()) {
            item {
                Column {
                    SectionHeader(
                        title = "Your podcasts",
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
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        if (app.queue.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Up next",
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            items(app.queue, key = { "q_${it.id}" }) { ep ->
                EpisodeRow(
                    episode = ep,
                    progressMs = 0L,
                    onPlay = { app.play(ep); onOpenPlayer() },
                    onClick = { app.play(ep); onOpenPlayer() },
                    onQueue = { app.removeFromQueue(ep) },
                    played = app.played.contains(ep.id),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        if (bookmarks.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Bookmarks",
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            items(bookmarks, key = { "${it.first.id}_${it.second}" }) { (ep, ms) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bouncyClickable(
                            onClick = {
                                app.playAt(ep, ms)
                                onOpenPlayer()
                            },
                            pressedScale = 0.985f,
                        )
                        .semantics(mergeDescendants = false) { role = Role.Button }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Palette.cardHigh)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp)),
                    ) {
                        if (!ep.podcastArtwork.isNullOrBlank()) {
                            AsyncImage(ep.podcastArtwork, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ep.title, style = MaterialTheme.typography.titleMedium, color = Palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${formatClock(ms)} · ${ep.podcastTitle}", style = MaterialTheme.typography.bodySmall, color = Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.Close,
                        contentDescription = "Remove bookmark",
                        tint = Palette.textFaint,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable { app.removeBookmark(ep.id, ms); bookmarkRevision++ }
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .padding(12.dp),
                    )
                }
            }
        }

        if (app.history.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recently played",
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            items(app.history.take(10), key = { "hist_${it.id}" }) { ep ->
                EpisodeRow(
                    episode = ep,
                    progressMs = if (playerUi.episode?.id == ep.id) playerUi.positionMs else app.store.progressFor(ep.id),
                    onPlay = { app.play(ep); onOpenPlayer() },
                    onClick = { app.play(ep); onOpenPlayer() },
                    played = app.played.contains(ep.id),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        if (app.subscriptions.isEmpty() && app.queue.isEmpty() && app.downloads.isEmpty() && bookmarks.isEmpty() && app.history.isEmpty() && app.favourites.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Your library is empty",
                    body = "Follow podcasts from Search or Discover and they will live here.",
                    actionLabel = "Browse Discover",
                    onAction = onGoDiscover,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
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

    pendingDelete?.let { ep ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = Palette.surface,
            title = {
                Text("Remove download?", color = Palette.text, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "“${ep.title}” will be removed from this device. You can download it again anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.textDim,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        app.deleteDownload(ep)
                        pendingDelete = null
                    }
                ) {
                    Text("Remove", color = Palette.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = Palette.primary)
                }
            },
        )
    }
}

@Composable
private fun StatCard(
    icon: ImageVector,
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    val shown = animatedCounter(value)
    Column(
        modifier = modifier
            .glassSurface(radius = 20)
            .padding(vertical = 15.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Palette.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = shown.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = Palette.text,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Palette.textDim,
        )
    }
}
