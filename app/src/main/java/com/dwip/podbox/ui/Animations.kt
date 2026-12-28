package com.dwip.podbox.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Springy press feedback that keeps the 120 Hz budget: only a graphicsLayer scale is animated,
 * so there is no relayout per frame.
 */
/**
 * iOS-style press feedback: a soft spring scale on touch. Pass [onLongClick] for combined taps.
 * The interaction source is shared with the gesture detector so the scale actually responds.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.bouncyClickable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    onLongClick: (() -> Unit)? = null,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressScale",
    )
    val base = this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
    if (onLongClick != null) {
        base.combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        base.clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
    }
}

fun Modifier.pressScale(pressedScale: Float = 0.94f): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Spring-based reveal used for lists so items glide in instead of popping. */
@Composable
fun rememberEnterProgress(trigger: Any?): Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow,
            ),
        )
    }
    return progress.value
}

/**
 * Slow drifting radial blobs behind the hero areas. Pure Canvas drawing, no blur filters,
 * so it stays smooth even on mid-range phones.
 */
@Composable
fun AnimatedAuroraBackground(
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(
        Color(0xFF7A5CF0),
        Color(0xFF4B2FB0),
        Color(0xFF1F9B8E),
        Color(0xFFB14FB0),
    ),
    intensity: Float = 1f,
) {
    val transition = rememberInfiniteTransition(label = "aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(24_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "auroraPhase",
    )
    val density = LocalDensity.current

    Canvas(modifier = modifier) {
        drawRect(color = Palette.background)
        val w = size.width
        val h = size.height
        val t = phase * 2f * Math.PI.toFloat()
        colors.forEachIndexed { index, color ->
            val seed = index * 1.7f
            val cx = w * (0.5f + 0.42f * cos(t * (0.4f + index * 0.11f) + seed))
            val cy = h * (0.32f + 0.28f * sin(t * (0.33f + index * 0.07f) + seed))
            val radius = (0.55f + 0.15f * sin(t + seed)) * w
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        color.copy(alpha = 0.32f * intensity),
                        color.copy(alpha = 0.08f * intensity),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = radius.coerceAtLeast(density.density * 60f),
                ),
                radius = radius.coerceAtLeast(density.density * 60f),
                center = Offset(cx, cy),
            )
        }
    }
}

/** Counts from 0 to [target] with a spring — used for the stat cards. */
@Composable
fun animatedCounter(target: Int, durationMs: Int = 900): Int {
    val value = remember { Animatable(0f) }
    LaunchedEffect(target) {
        value.animateTo(
            targetValue = target.toFloat(),
            animationSpec = tween(durationMs, easing = FastOutSlowInEasing),
        )
    }
    return value.value.toInt()
}

/** Tiny ease helper for staggered list entrances. */
@Composable
fun rememberStagger(index: Int, step: Int = 55): Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, delayMillis = index * step),
        )
    }
    return progress.value
}

fun Modifier.enterSlide(progress: Float): Modifier = this.graphicsLayer {
    alpha = progress
    translationY = (1f - progress) * 36f
}
