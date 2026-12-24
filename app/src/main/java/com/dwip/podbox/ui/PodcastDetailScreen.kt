package com.dwip.podbox.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.play.PlayerHub

@Composable
fun PodcastDetailScreen(
    app: AppState,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val podcast: Podcast? = app.detailPodcast
    val playerUi by PlayerHub.ui.collectAsState()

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
                            .clip(RoundedCornerShape(20.dp))
                            .background(Palette.cardHigh)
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
                        Spacer(Modifier.height(14.dp))
                        var followBurst by remember { mutableStateOf(0) }
                        Box(contentAlignment = Alignment.Center) {
                            ConfettiBurst(trigger = followBurst, modifier = Modifier.size(180.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (subscribed) Palette.card else Palette.primary)
                                    .clickable {
                                        if (subscribed) {
                                            app.unsubscribe(podcast)
                                        } else {
                                            app.subscribe(podcast)
                                            followBurst++
                                        }
                                    }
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
                SectionHeader(title = "Episodes")
                Spacer(Modifier.height(6.dp))
            }
        }

        if (app.detailLoading) {
            items(4) {
                ShimmerBox(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .height(84.dp),
                    radius = 16,
                )
            }
        }

        items(app.detailEpisodes, key = { it.id }) { episode ->
            EpisodeRow(
                episode = episode,
                progressMs = if (playerUi.episode?.id == episode.id) playerUi.positionMs
                else app.store.progressFor(episode.id),
                onPlay = { app.play(episode); onOpenPlayer() },
                onClick = { app.play(episode); onOpenPlayer() },
                onQueue = { app.addToQueue(episode) },
                onDownload = { app.download(episode) },
                played = app.played.contains(episode.id),
                onTogglePlayed = { app.togglePlayed(episode) },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        if (!app.detailLoading && app.detailEpisodes.isEmpty()) {
            item {
                Text(
                    text = "This feed did not return any episodes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.textDim,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                )
            }
        }
    }
}
