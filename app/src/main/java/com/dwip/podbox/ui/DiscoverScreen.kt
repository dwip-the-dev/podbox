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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Podcast
import kotlinx.coroutines.launch

@Composable
fun DiscoverScreen(
    app: AppState,
    onOpenPodcast: (Podcast) -> Unit,
) {
    var genre by remember {
        mutableStateOf(app.discover.keys.firstOrNull() ?: app.interests.firstOrNull() ?: "Technology")
    }
    // Tracks whether the user has explicitly picked a genre, so the auto-pick below
    // never overrides an intentional (possibly still-loading or empty) selection.
    var userSelected by remember { mutableStateOf(false) }
    // loadGenre() ignores taps while another genre is loading, so remember the last pick
    // and fetch it once the in-flight request finishes.
    var pendingGenre by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(app.discoverLoading, pendingGenre) {
        val target = pendingGenre
        if (target != null && !app.discoverLoading) {
            pendingGenre = null
            if (app.discover[target] == null) app.loadGenre(target)
        }
    }
    LaunchedEffect(app.discover.keys) {
        // Only auto-pick a genre when the user hasn't actively chosen one and nothing is loading.
        if (!userSelected && app.discover.isNotEmpty() && app.discover[genre] == null && pendingGenre == null && !app.discoverLoading) {
            genre = app.discover.keys.firstOrNull() ?: genre
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showGoTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Discover",
                    style = MaterialTheme.typography.displaySmall,
                    color = Palette.text,
                )
                Spacer(Modifier.height(16.dp))
                PromoCard()
                Spacer(Modifier.height(20.dp))
            }
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(com.dwip.podbox.data.Itunes.genres, key = { it }) { g ->
                    Chip(
                        label = g,
                        selected = g == genre,
                        onClick = {
                            userSelected = true
                            genre = g
                            if (app.discoverLoading) {
                                pendingGenre = g
                            } else {
                                app.loadGenre(g)
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        item {
            SectionHeader(
                title = "Top in $genre",
                modifier = Modifier.padding(horizontal = 20.dp),
                actionLabel = if (app.discoverLoading) "Loading…" else null,
            )
            Spacer(Modifier.height(12.dp))
        }

        val list = app.discover[genre] ?: emptyList()

        if (list.isEmpty() && app.discoverLoading) {
            items(5, key = { "shimmer_$it" }) {
                ShimmerBox(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .height(84.dp),
                    radius = 18,
                )
            }
        }

        items(list, key = { it.feedUrl }) { podcast ->
            DiscoverRow(podcast = podcast, onClick = { onOpenPodcast(podcast) })
        }

        if (list.isEmpty() && !app.discoverLoading) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "Nothing loaded for this category yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textDim,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .bouncyClickable(onClick = { app.loadGenre(genre, force = true) }, pressedScale = 0.94f)
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clip(RoundedCornerShape(14.dp))
                            .background(Palette.primary)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Try again",
                            style = MaterialTheme.typography.labelLarge,
                            color = Palette.onPrimary,
                        )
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
private fun PromoCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    listOf(Palette.primaryDeep, Color(0xFF3A238C))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp))
            .padding(22.dp),
    ) {
        Column {
            Text(
                text = "FREE FOREVER",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFD9CEFF),
                letterSpacing = 1.5.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Read along with every episode",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Subtitles, chapters and the full transcript — no subscription, no trial, no ads.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFE4DCFF),
            )
        }
    }
}

@Composable
private fun DiscoverRow(podcast: Podcast, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(onClick = onClick, pressedScale = 0.985f)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Palette.cardHigh)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
        ) {
            if (!podcast.artwork.isNullOrBlank()) {
                AsyncImage(
                    model = podcast.artwork,
                    contentDescription = podcast.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = podcast.title,
                style = MaterialTheme.typography.titleMedium,
                color = Palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = podcast.genre ?: podcast.author,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.primary.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
