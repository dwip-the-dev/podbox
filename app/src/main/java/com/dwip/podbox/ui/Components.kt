package com.dwip.podbox.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dwip.podbox.data.DownloadStatus
import com.dwip.podbox.data.Downloads
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.play.PlayerHub
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// ----------------------------------------------------------------- formatting

fun formatDuration(totalSec: Long): String {
    if (totalSec <= 0) return ""
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    return if (h > 0) "${h} h ${m} min" else "${m} min"
}

fun formatClock(ms: Long): String {
    val total = abs(ms) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatRelative(ms: Long): String {
    if (ms <= 0) return ""
    val diff = System.currentTimeMillis() - ms
    val days = diff / 86_400_000L
    return when {
        days <= 0 -> "Today"
        days == 1L -> "Yesterday"
        days < 7 -> "$days days ago"
        days < 30 -> "${days / 7} weeks ago"
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))
    }
}

fun formatDayHeader(): String =
    SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date()).uppercase(Locale.getDefault())

// ----------------------------------------------------------------- building blocks

@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, radius: Int = 14) {
    val shape = RoundedCornerShape(radius.dp)
    Box(modifier = modifier.clip(shape).background(Palette.cardHigh)) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Brush.linearGradient(listOf(Palette.primaryDim, Palette.primaryDeep)))
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = TextStyles.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = Palette.text,
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = TextStyles.labelLarge,
                color = Palette.primary,
                modifier = Modifier.clickable(onClick = onAction),
            )
        }
    }
}

object TextStyles {
    val headlineSmall = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold)
    val titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    val labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal)
}

@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Palette.primaryDim else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) Palette.primaryDim else Palette.muted,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            style = TextStyles.labelLarge,
            color = if (selected) Palette.text else Palette.textDim,
        )
    }
}

@Composable
fun GradientAvatar(
    letter: String,
    size: Int = 38,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF9C7BFF), Color(0xFF5B3BD6))
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter.take(1).uppercase(),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size * 0.42).sp,
        )
    }
}

@Composable
fun PlayCircleButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    size: Int = 44,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (isPlaying) Palette.primary else Color.Transparent)
            .border(1.dp, Palette.primary, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = if (isPlaying) Palette.onPrimary else Palette.primary,
            modifier = Modifier.size((size * 0.5).dp),
        )
    }
}

// ----------------------------------------------------------------- rows and cards

@Composable
fun PodcastTile(
    podcast: Podcast,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tileSize: Int = 108,
    showAuthor: Boolean = true,
) {
    Column(
        modifier = modifier.width(tileSize.dp).clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(tileSize.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.cardHigh)
        ) {
            if (!podcast.artwork.isNullOrBlank()) {
                AsyncImage(
                    model = podcast.artwork,
                    contentDescription = podcast.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(tileSize.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(tileSize.dp)
                        .background(Brush.linearGradient(listOf(Palette.primaryDim, Palette.primaryDeep)))
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = podcast.title,
            style = TextStyles.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = Palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (showAuthor && podcast.author.isNotBlank()) {
            Text(
                text = podcast.author,
                style = TextStyles.labelSmall,
                color = Palette.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun EpisodeRow(
    episode: Episode,
    progressMs: Long,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    onQueue: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    played: Boolean = false,
    onTogglePlayed: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val playing = PlayerHub.ui.collectAsState().value.episode?.id == episode.id
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { onTogglePlayed?.invoke() },
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Palette.cardHigh)
        ) {
            if (!episode.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode.podcastArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp),
                )
            }
            if (progressMs > 0) {
                val fraction = if (episode.durationSec > 0) {
                    (progressMs / (episode.durationSec * 1000f)).coerceIn(0f, 1f)
                } else 0f
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(Palette.primary)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top) {
                if (played) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Played",
                        tint = Palette.mint,
                        modifier = Modifier
                            .padding(top = 2.dp, end = 6.dp)
                            .size(16.dp),
                    )
                }
                Text(
                    text = episode.title,
                    style = TextStyles.titleMedium,
                    color = if (played) Palette.textDim else Palette.text,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append(episode.podcastTitle)
                    val dur = formatDuration(episode.durationSec)
                    if (dur.isNotEmpty()) append(" · $dur")
                    val rel = formatRelative(episode.pubDate)
                    if (rel.isNotEmpty()) append(" · $rel")
                },
                style = TextStyles.bodySmall,
                color = Palette.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PlayCircleButton(isPlaying = playing, onClick = onPlay)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDownload != null) {
                    val downloadState = Downloads.states.collectAsState().value[episode.id]
                    val downloaded = downloadState?.status == DownloadStatus.DONE
                    IconButton(onClick = onDownload, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            contentDescription = "Download",
                            tint = if (downloaded) Palette.primary else Palette.textFaint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (onQueue != null) {
                    IconButton(onClick = onQueue, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Add to queue",
                            tint = Palette.textFaint,
                        )
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------- mini player

@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val ui by PlayerHub.ui.collectAsState()
    val episode = ui.episode ?: return
    val fraction = if (ui.durationMs > 0) (ui.positionMs / ui.durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    var dragOffset by remember { mutableStateOf(0f) }
    val openThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer { translationY = dragOffset }
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.cardHigh)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    dragOffset = (dragOffset + delta).coerceIn(-180f, 0f)
                },
                onDragStopped = { velocity ->
                    if (dragOffset < -openThreshold || velocity < -900f) onOpen()
                    dragOffset = 0f
                },
            )
            .clickable(onClick = onOpen)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.muted)
                ) {
                    if (!episode.podcastArtwork.isNullOrBlank()) {
                        AsyncImage(
                            model = episode.podcastArtwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        style = TextStyles.labelLarge,
                        color = Palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(episode.podcastTitle)
                            val left = if (ui.durationMs > 0)
                                formatDuration(((ui.durationMs - ui.positionMs) / 1000).coerceAtLeast(0))
                            else ""
                            if (left.isNotEmpty()) append(" · $left left")
                        },
                        style = TextStyles.bodySmall,
                        color = Palette.textDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { PlayerHub.toggle() }) {
                    Icon(
                        imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Palette.text,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Palette.muted)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(2.dp)
                        .background(Palette.primary)
                )
            }
        }
    }
}

// ----------------------------------------------------------------- bottom navigation

enum class PodBoxTab(val label: String, val icon: ImageVector, val route: String) {
    Home("Home", Icons.Rounded.Home, "home"),
    Discover("Discover", Icons.Rounded.Explore, "discover"),
    Search("Search", Icons.Rounded.Search, "search"),
    Library("Library", Icons.Rounded.LibraryMusic, "library"),
}

@Composable
fun PodBoxBottomBar(current: PodBoxTab, onSelect: (PodBoxTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PodBoxTab.entries.forEach { tab ->
            val selected = tab == current
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(tab) }
                    .padding(vertical = 6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) Palette.primaryDim else Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) Palette.text else Palette.textFaint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = tab.label,
                    style = TextStyles.labelSmall,
                    color = if (selected) Palette.text else Palette.textFaint,
                )
            }
        }
    }
}

// ----------------------------------------------------------------- shimmer placeholder

@Composable
fun ShimmerBox(modifier: Modifier = Modifier, radius: Int = 14) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val sweep by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1400f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Palette.card, Palette.cardHigh, Palette.card),
                    start = Offset(sweep, 0f),
                    end = Offset(sweep + 320f, 120f),
                )
            )
    )
}
