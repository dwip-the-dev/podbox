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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.dwip.podbox.AppState
import com.dwip.podbox.data.Podcast
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    app: AppState,
    onOpenPodcast: (Podcast) -> Unit,
) {
    var query by remember { mutableStateOf(app.searchQuery) }
    val scope = rememberCoroutineScope()
    var debounceJob by remember { mutableStateOf<Job?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun scheduleSearch(immediate: Boolean) {
        debounceJob?.cancel()
        app.updateSearchQuery(query)
        if (immediate || query.trim().length < 2) {
            app.runSearch()
        } else {
            debounceJob = scope.launch {
                delay(350)
                app.runSearch()
            }
        }
    }

    // Initial search for a persisted query, cancellable by typing.
    LaunchedEffect(Unit) {
        debounceJob = scope.launch {
            app.updateSearchQuery(query)
            if (query.trim().length >= 2) delay(350)
            app.runSearch()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.displaySmall,
                    color = Palette.text,
                )
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(radius = 18)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Palette.textDim,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { new ->
                            query = new
                            scheduleSearch(false)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Search podcasts" },
                        textStyle = TextStyle(color = Palette.text, fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                        cursorBrush = SolidColor(Palette.primary),
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onSearch = {
                                scheduleSearch(true)
                                keyboardController?.hide()
                            },
                        ),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text(
                                    text = "Podcasts, shows, topics…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Palette.textFaint,
                                )
                            }
                            inner()
                        },
                    )
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            debounceJob?.cancel()
                            query = ""
                            app.updateSearchQuery("")
                            app.runSearch()
                        }, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = Palette.textDim,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        if (app.searching) {
            items(4, key = { "search_shimmer_$it" }) {
                ShimmerBox(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .height(76.dp),
                    radius = 16,
                )
            }
        }

        if (!app.searching && query.isEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "TRY ONE OF THESE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.textDim,
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRowOfSuggestions { suggestion ->
                        debounceJob?.cancel()
                        query = suggestion
                        app.updateSearchQuery(suggestion)
                        app.runSearch()
                    }
                }
            }
        }

        if (!app.searching && query.trim().length == 1) {
            item {
                Text(
                    text = "Type at least 2 characters to search.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.textDim,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }

        if (!app.searching) {
            items(app.searchResults, key = { it.feedUrl }) { podcast ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bouncyClickable(onClick = { onOpenPodcast(podcast) }, pressedScale = 0.985f)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Palette.cardHigh)
                            .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                    ) {
                        if (!podcast.artwork.isNullOrBlank()) {
                            AsyncImage(
                                model = podcast.artwork,
                                contentDescription = podcast.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp),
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
                        Text(
                            text = podcast.author,
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.textDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (app.isSubscribed(podcast.feedUrl)) {
                        Text(
                            text = "Following",
                            style = MaterialTheme.typography.labelSmall,
                            color = Palette.primary,
                        )
                    }
                }
            }
        }

        if (!app.searching && query.trim().length >= 2 && app.searchResults.isEmpty()) {
            item {
                Text(
                    text = "No podcasts found for \"$query\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.textDim,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun LazyRowOfSuggestions(onPick: (String) -> Unit) {
    val suggestions = listOf(
        "Radiolab", "The Daily", "Lex Fridman", "Huberman Lab",
        "99% Invisible", "Darknet Diaries", "Hard Fork",
    )
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(suggestions, key = { it }) { s ->
            Chip(label = s, selected = false, onClick = { onPick(s) })
        }
    }
}
