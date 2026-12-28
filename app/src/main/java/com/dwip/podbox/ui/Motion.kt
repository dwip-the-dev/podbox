package com.dwip.podbox.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.dwip.podbox.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * Motion layer.
 *
 * Lottie (JSON) carries the repeatable loaders — tiny, loops perfectly, no native code.
 * Everything else is native Compose animation on graphicsLayer, so it stays inside the
 * 120 Hz frame budget and never needs a third-party runtime.
 */

// ---------------------------------------------------------------- Lottie

/** Looping equaliser used anywhere the app is fetching something listenable. */
@Composable
fun LottieWaveform(modifier: Modifier = Modifier) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.waveform))
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        modifier = modifier,
    )
}

/** Expanding ring drawn behind the play button while buffering. */
@Composable
fun LottiePulseRing(modifier: Modifier = Modifier) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.pulse_ring))
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------- mascot

/**
 * Onboarding hero: a breathing orb wrapped in two orbiting rings with a live waveform inside.
 * Pure Compose canvas — no native code, no asset loading, no crash surface.
 */
@Composable
fun AnimatedMascot(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "mascot")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.30f

        // two slow orbiting rings
        repeat(2) { index ->
            val angle = phase * 2f * Math.PI.toFloat() * (1f + index * 0.4f) + index * 1.6f
            val orbitRadius = radius * (1.5f + index * 0.32f)
            val dot = Offset(
                center.x + cos(angle) * orbitRadius,
                center.y + sin(angle) * orbitRadius,
            )
            drawCircle(
                color = Palette.primary.copy(alpha = 0.55f - index * 0.2f),
                radius = size.minDimension * (0.022f - index * 0.006f),
                center = dot,
            )
            drawCircle(
                color = Palette.primary.copy(alpha = 0.10f),
                radius = orbitRadius,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
            )
        }

        // breathing core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Palette.primaryDeep, Palette.primaryDim.copy(alpha = 0.85f), Color.Transparent),
                center = center,
                radius = radius * pulse * 1.6f,
            ),
            radius = radius * pulse,
            center = center,
        )

        // five bars bouncing inside the core
        val bars = 5
        val barWidth = radius * 0.14f
        val gap = radius * 0.26f
        repeat(bars) { i ->
            val wave = kotlin.math.abs(sin(phase * 2f * Math.PI.toFloat() * 1.6f + i * 0.8f))
            val barHeight = radius * (0.35f + 0.9f * wave)
            val x = center.x + (i - (bars - 1) / 2f) * gap
            drawRoundRect(
                color = Color.White.copy(alpha = 0.92f),
                topLeft = Offset(x - barWidth / 2f, center.y - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f),
            )
        }
    }
}

/** Kept for the onboarding screen; draws the animated mascot. */
@Composable
fun RiveMascot(modifier: Modifier = Modifier) {
    AnimatedMascot(modifier)
}

// ---------------------------------------------------------------- confetti

/**
 * One-shot particle burst for "follow" and "favourite". Pure Canvas, ~36 particles,
 * runs for 900 ms and then stops drawing so it costs nothing at rest.
 */
@Composable
fun ConfettiBurst(
    trigger: Any,
    modifier: Modifier = Modifier,
    particleCount: Int = 36,
) {
    val progress = remember { Animatable(0f) }
    var lastTrigger by remember { mutableStateOf(trigger) }

    LaunchedEffect(trigger) {
        // LaunchedEffect also runs on first composition; only burst when the trigger actually changes.
        if (trigger == lastTrigger) return@LaunchedEffect
        lastTrigger = trigger
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }

    val value = progress.value
    if (value <= 0f || value >= 1f) return

    val colors = listOf(
        Palette.primary, Palette.mint, Palette.amber,
        Palette.primaryDeep, Color(0xFFB14FB0), Color.White,
    )
    val seeds = remember(trigger) {
        List(particleCount) { index ->
            val angle = (index / particleCount.toFloat()) * 2f * Math.PI.toFloat()
            Particle(
                angle = angle + (index % 5) * 0.12f,
                speed = 0.55f + (index % 7) * 0.1f,
                color = colors[index % colors.size],
                size = 3f + (index % 4) * 1.4f,
            )
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(220.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension * 0.48f

            seeds.forEach { particle ->
                val eased = 1f - (1f - value) * (1f - value)
                val distance = maxRadius * particle.speed * eased
                val x = center.x + cos(particle.angle) * distance
                val y = center.y + sin(particle.angle) * distance + eased * eased * 40f
                val alpha = (1f - eased).coerceIn(0f, 1f)
                val side = particle.size * density
                drawRect(
                    color = particle.color.copy(alpha = alpha),
                    topLeft = Offset(x - side / 2f, y - side / 2f),
                    size = Size(side, side),
                )
            }
        }
    }
}

private data class Particle(
    val angle: Float,
    val speed: Float,
    val color: Color,
    val size: Float,
)

// ---------------------------------------------------------------- misc

/** Small breathing halo used behind the active nav pill and the play button. */
@Composable
fun PulsingHalo(
    modifier: Modifier = Modifier,
    color: Color = Palette.primary,
    active: Boolean = true,
) {
    val breathe = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            breathe.animateTo(1f, tween(1400, easing = LinearEasing))
            breathe.animateTo(0f, tween(1400, easing = LinearEasing))
        }
    }
    if (!active) return
    val v = breathe.value
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(96.dp)) {
            val radius = size.minDimension * (0.34f + 0.16f * v)
            drawCircle(
                color = color.copy(alpha = 0.10f + 0.10f * (1f - v)),
                radius = radius,
                center = Offset(size.width / 2f, size.height / 2f),
            )
        }
    }
}

/** Success flash used when onboarding finishes. */
@Composable
fun SuccessPulse(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "success")
    val scale by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "scale",
    )
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.28f * scale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Palette.mint.copy(alpha = 0.8f), Palette.primary.copy(alpha = 0.25f), Color.Transparent),
                center = center,
                radius = radius * 1.6f,
            ),
            radius = radius,
            center = center,
        )
    }
}
