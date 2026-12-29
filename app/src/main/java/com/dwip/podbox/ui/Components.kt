package com.dwip.podbox.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.dwip.podbox.data.DownloadStatus
import com.dwip.podbox.data.Downloads
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.play.PlayerHub
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val diff = (System.currentTimeMillis() - ms).coerceAtLeast(0L)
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

/** Translucent iOS-style card with a hairline highlight border. */
fun Modifier.glassSurface(radius: Int = 24): Modifier = this
    .clip(RoundedCornerShape(radius.dp))
    .background(
        Brush.verticalGradient(
            listOf(Color(0x991C1C1E), Color(0xE60D0D0F))
        )
    )
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.14f))
        ),
        shape = RoundedCornerShape(radius.dp),
    )

/**
 * Real Liquid Glass surface backed by Kyant0's Backdrop library.
 * Records the background layer and refracts/blurs it with a lens effect.
 * Falls back to the translucent glass style when no backdrop is supplied.
 */
fun Modifier.liquidGlass(
    backdrop: Backdrop?,
    radius: Int = 24,
    tint: Color = Color.White,
    frosted: Boolean = false,
): Modifier {
    if (backdrop == null) return glassSurface(radius = radius)
    val shape = RoundedCornerShape(radius.dp)
    val rim = Brush.verticalGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = 0.42f),
            0.5f to Color.White.copy(alpha = 0.14f),
            1f to Color.White.copy(alpha = 0.08f),
        )
    )
    return this
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                // BitChord's liquid glass: saturate, blur and refract the recorded layer.
                vibrancy()
                lens(
                    refractionHeight = 24.dp.toPx(),
                    refractionAmount = 24.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = true,
                )
            },
            highlight = { Highlight.Default },
            shadow = { Shadow(radius = 14.dp, color = Color.Black.copy(alpha = 0.30f)) },
            onDrawSurface = {
                drawRect(
                    (if (frosted) Color(0xFF1C1C1E) else Color(0xFF121212))
                        .copy(alpha = if (frosted) 0.38f else 0.40f)
                )
            },
        )
        .border(1.dp, rim, shape)
}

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
            style = MaterialTheme.typography.titleLarge,
            color = Palette.text,
        )
        if (actionLabel != null) {
            Text(
                text = actionLabel,
                style = TextStyles.labelLarge,
                color = Palette.primary,
                modifier = Modifier
                    .clip(CircleShape)
                    .then(
                        if (onAction != null) {
                            Modifier
                                .bouncyClickable(onClick = onAction)
                                .semantics(mergeDescendants = true) { role = Role.Button }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

object TextStyles {
    val headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.05.sp)
    val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.25.sp)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal)
}

@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.10f),
        animationSpec = tween(200),
        label = "chipBg",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.Black else Color.White.copy(alpha = 0.75f),
        animationSpec = tween(200),
        label = "chipText",
    )
    Box(
        modifier = modifier
            .bouncyClickable(onClick = onClick, pressedScale = 0.93f)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clip(CircleShape)
            .background(bg)
            .height(34.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = TextStyles.labelLarge, color = textColor)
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
                    listOf(Palette.primary, Palette.primaryDeep)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter.trim().take(1).ifBlank { "?" }.uppercase(),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size * 0.42).sp,
        )
    }
}

/** Local photo avatar with graceful fallback to the initial gradient. */
@Composable
fun ProfileAvatar(
    letter: String,
    photoPath: String?,
    size: Int = 40,
    modifier: Modifier = Modifier,
) {
    val shape = CircleShape
    val hasPhoto = !photoPath.isNullOrBlank() && java.io.File(photoPath).exists()
    if (hasPhoto) {
        Box(
            modifier = modifier
                .size(size.dp)
                .clip(shape)
                .background(Palette.cardHigh)
                .border(1.5.dp, Color.White.copy(alpha = 0.28f), shape),
        ) {
            AsyncImage(
                model = photoPath,
                contentDescription = "Profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        GradientAvatar(letter = letter, size = size, modifier = modifier)
    }
}

@Composable
fun PlayCircleButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    size: Int = 48,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size.dp)
            .bouncyClickable(onClick = onClick, pressedScale = 0.9f)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (isPlaying) 0.22f else 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = Color.White,
            modifier = Modifier.size((size * 0.55).dp),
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
        modifier = modifier
            .width(tileSize.dp)
            .bouncyClickable(onClick = onClick, pressedScale = 0.96f)
            .semantics(mergeDescendants = true) { role = Role.Button },
    ) {
        Box(
            modifier = Modifier
                .size(tileSize.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Palette.cardHigh)
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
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
                        .background(Brush.linearGradient(listOf(Palette.cardHigh, Palette.background)))
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = podcast.title,
            style = MaterialTheme.typography.titleMedium,
            color = Palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showAuthor && podcast.author.isNotBlank()) {
            Text(
                text = podcast.author,
                style = MaterialTheme.typography.bodyMedium,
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
    onMore: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    played: Boolean = false,
    onTogglePlayed: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val playerState = PlayerHub.ui.collectAsState().value
    val playing = playerState.episode?.id == episode.id && playerState.isPlaying
    val progressFraction by animateFloatAsState(
        targetValue = if (progressMs > 0 && episode.durationSec > 0)
            (progressMs / (episode.durationSec * 1000f)).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(280),
        label = "episodeProgress",
    )
    val longClick: (() -> Unit)? = if (onTogglePlayed != null) ({ onTogglePlayed() }) else null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .bouncyClickable(
                onClick = onClick,
                pressedScale = 0.99f,
                onLongClick = longClick,
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Palette.cardHigh)
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp))
        ) {
            if (!episode.podcastArtwork.isNullOrBlank()) {
                AsyncImage(
                    model = episode.podcastArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp),
                )
            }
            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(progressFraction)
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.92f))
                )
            }
        }
        Spacer(Modifier.width(12.dp))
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
                    style = MaterialTheme.typography.titleMedium,
                    color = if (played) Palette.textDim else Palette.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(episode.podcastTitle)
                    val dur = formatDuration(episode.durationSec)
                    if (dur.isNotEmpty()) append(" · $dur")
                    val rel = formatRelative(episode.pubDate)
                    if (rel.isNotEmpty()) append(" · $rel")
                },
                style = MaterialTheme.typography.bodyMedium,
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
                    val context = LocalContext.current
                    val downloaded = downloadState?.status == DownloadStatus.DONE ||
                        Downloads.isDownloaded(context, episode.id)
                    val running = downloadState?.status == DownloadStatus.RUNNING ||
                        downloadState?.status == DownloadStatus.QUEUED
                    IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                        when {
                            running -> CircularProgressIndicator(
                                progress = { (downloadState?.progress ?: 0f).coerceIn(0f, 1f) },
                                modifier = Modifier.size(18.dp),
                                color = Palette.primary,
                                strokeWidth = 2.dp,
                            )
                            downloadState?.status == DownloadStatus.FAILED -> Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Retry download",
                                tint = Palette.danger,
                                modifier = Modifier.size(18.dp),
                            )
                            else -> Icon(
                                imageVector = if (downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                contentDescription = if (downloaded) "Remove download" else "Download",
                                tint = if (downloaded) Palette.primary else Palette.textFaint,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                val moreAction = onMore ?: onQueue
                if (moreAction != null) {
                    IconButton(onClick = moreAction, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = if (onMore != null) "More actions" else "Remove from queue",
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
fun MiniPlayer(onOpen: () -> Unit, backdrop: Backdrop? = null) {
    val ui by PlayerHub.ui.collectAsState()
    val episode = ui.episode ?: return
    val fraction = if (ui.durationMs > 0) (ui.positionMs / ui.durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val progress by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(240),
        label = "miniProgress",
    )
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val openThreshold = with(LocalDensity.current) { 52.dp.toPx() }
    val settle = spring<Float>(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .graphicsLayer {
                translationY = dragOffset.value
                val lift = (-dragOffset.value / openThreshold).coerceIn(0f, 1f)
                scaleX = 1f - lift * 0.03f
                scaleY = 1f + lift * 0.045f
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }
            .liquidGlass(backdrop, radius = 28)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    scope.launch {
                        dragOffset.snapTo((dragOffset.value + delta).coerceIn(-220f, 0f))
                    }
                },
                onDragStopped = { velocity ->
                    if (dragOffset.value < -openThreshold || velocity < -800f) {
                        scope.launch {
                            dragOffset.animateTo(-openThreshold * 1.6f, spring(0.85f, 340f))
                            dragOffset.snapTo(0f)
                            onOpen()
                        }
                    } else {
                        scope.launch { dragOffset.animateTo(0f, settle) }
                    }
                },
            )
            .bouncyClickable(onClick = onOpen, pressedScale = 0.985f)
            .semantics(mergeDescendants = false) { role = Role.Button; contentDescription = "Open player" }
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.cardHigh)
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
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
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = episode.podcastTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .bouncyClickable(onClick = { PlayerHub.toggle() }, pressedScale = 0.88f)
                        .semantics(mergeDescendants = true) { role = Role.Button },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (ui.isPlaying) "Pause" else "Play",
                        tint = Palette.text,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.92f))
                )
            }
        }
    }
}

// ----------------------------------------------------------------- bottom navigation

enum class PodBoxTab(val label: String, val icon: ImageVector, val route: String) {
    Home("Home", Icons.Rounded.Home, "home"),
    Discover("Explore", Icons.Rounded.Explore, "discover"),
    Search("Search", Icons.Rounded.Search, "search"),
    Library("Library", Icons.Rounded.LibraryMusic, "library"),
}

@Composable
fun PodBoxBottomBar(current: PodBoxTab, onSelect: (PodBoxTab) -> Unit, backdrop: Backdrop? = null) {
    val tabs = PodBoxTab.entries
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val selectedIndex = tabs.indexOf(current).coerceAtLeast(0)
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val pillIndex = remember { Animatable(selectedIndex.toFloat()) }
    val settle = spring<Float>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

    LaunchedEffect(selectedIndex) {
        if (dragPosition == null) {
            pillIndex.animateTo(selectedIndex.toFloat(), settle)
        }
    }
    // Keep the drag state from surviving a programmatic tab change (back gesture, deep link, etc.).
    LaunchedEffect(current) {
        dragPosition = null
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 19.dp, vertical = 6.dp)
            .liquidGlass(backdrop, radius = 31)
            .height(62.dp)
    ) {
        val innerPad = 4.dp
        val tabWidth = (maxWidth - innerPad * 2) / tabs.size
        val tabWidthPx = with(density) { tabWidth.toPx() }
        val pillPosition = dragPosition ?: pillIndex.value
        val activeIndex = pillPosition.roundToInt().coerceIn(0, tabs.lastIndex)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPad)
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((pillPosition * tabWidthPx).roundToInt(), 0) }
                    .width(tabWidth)
                    .fillMaxHeight()
                    .padding(vertical = 1.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(tabs, tabWidthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val start = (offset.x / tabWidthPx).coerceIn(0f, tabs.lastIndex.toFloat())
                                dragPosition = start
                                scope.launch { pillIndex.snapTo(start) }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val previous = dragPosition ?: pillIndex.value
                                val next = (previous + dragAmount / tabWidthPx)
                                    .coerceIn(0f, tabs.lastIndex.toFloat())
                                dragPosition = next
                                scope.launch { pillIndex.snapTo(next) }
                            },
                            onDragEnd = {
                                val target = (dragPosition ?: pillIndex.value)
                                    .roundToInt().coerceIn(0, tabs.lastIndex)
                                dragPosition = null
                                val targetTab = tabs[target]
                                if (targetTab != current) {
                                    onSelect(targetTab)
                                } else {
                                    scope.launch { pillIndex.animateTo(target.toFloat(), settle) }
                                }
                            },
                            onDragCancel = {
                                dragPosition = null
                                scope.launch { pillIndex.animateTo(selectedIndex.toFloat(), settle) }
                            },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val active = index == activeIndex
                    val tint by animateColorAsState(
                        targetValue = if (active) Palette.text else Palette.textFaint,
                        animationSpec = tween(200),
                        label = "tabTint",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .bouncyClickable(onClick = { onSelect(tab) }, pressedScale = 0.93f)
                            .semantics(mergeDescendants = true) { role = Role.Tab; selected = active },
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = tab.label,
                            style = TextStyles.labelSmall.copy(letterSpacing = 0.5.sp),
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}

/** Floating scroll-to-top glass button used by long feeds. */
@Composable
fun ScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(tween(180)) + androidx.compose.animation.scaleIn(tween(220), initialScale = 0.7f),
        exit = androidx.compose.animation.fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(180), targetScale = 0.7f),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .bouncyClickable(onClick = onClick, pressedScale = 0.88f)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .liquidGlass(null, radius = 23)
                .background(Palette.primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "Back to top",
                tint = Palette.text,
                modifier = Modifier.size(24.dp),
            )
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
