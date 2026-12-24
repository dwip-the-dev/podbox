package com.dwip.podbox.ui

import androidx.annotation.RawRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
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
 * Rive (.riv) carries the characterful animations — mascot, play button, success state.
 * Lottie (JSON) carries the repeatable loaders — it is tiny and loops perfectly.
 * Everything else (transitions, springs, press feedback) is native Compose animation so it
 * stays on the 120 Hz frame budget.
 *
 * The bundled .riv files are MIT-licensed samples from rive-app/rive-android, used as
 * placeholders until PodBox's own art lands.
 */

// ---------------------------------------------------------------- Rive

/** Renders a .riv file from res/raw, autoplaying its default animation. */
@Composable
fun RiveBox(
    @RawRes resourceId: Int,
    modifier: Modifier = Modifier,
    stateMachineName: String? = null,
    animationName: String? = null,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            RiveAnimationView(context).apply {
                setRiveResource(
                    resourceId,
                    stateMachineName = stateMachineName,
                    animationName = animationName,
                    autoplay = true,
                )
            }
        },
    )
}

/** Onboarding mascot. */
@Composable
fun RiveMascot(modifier: Modifier = Modifier) {
    RiveBox(R.raw.mascot, modifier)
}

/** Play / pause button art for the player. */
@Composable
fun RivePlayButton(modifier: Modifier = Modifier) {
    RiveBox(R.raw.play_button_event_example, modifier)
}

/** Success state shown when onboarding finishes. */
@Composable
fun RiveSuccess(modifier: Modifier = Modifier) {
    RiveBox(R.raw.rewards_demo, modifier)
}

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

// ---------------------------------------------------------------- confetti

/**
 * One-shot particle burst for "follow" and "favourite". Pure Canvas, ~40 particles,
 * runs for 900 ms and then stops drawing so it costs nothing at rest.
 */
@Composable
fun ConfettiBurst(
    trigger: Any,
    modifier: Modifier = Modifier,
    particleCount: Int = 36,
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }

    val value = progress.value
    if (value >= 1f) return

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
                spin = (index % 9) * 12f,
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
    val spin: Float,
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
