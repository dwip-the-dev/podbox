package com.dwip.podbox.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.dwip.podbox.AppState

/**
 * First launch: build a local profile. Nothing leaves the phone — the name and interests are
 * stored in SharedPreferences and only drive the greeting and the Discover suggestions.
 */
@Composable
fun OnboardingScreen(
    app: AppState,
    onDone: () -> Unit,
) {
    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedAuroraBackground(modifier = Modifier.fillMaxSize(), intensity = 1.2f)

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 4 } + fadeOut())
            },
            label = "onboarding",
        ) { current ->
            when (current) {
                0 -> WelcomeStep(onContinue = { step = 1 })
                1 -> NameStep(
                    name = name,
                    onName = { name = it.take(24) },
                    onContinue = { step = 2 },
                )
                else -> InterestStep(
                    picked = picked,
                    onDone = {
                        app.finishOnboarding(
                            name = name.trim().ifBlank { "Listener" },
                            interests = picked.toList(),
                        )
                        onDone()
                    },
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep(onContinue: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Restart),
        label = "phase",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // animated waveform logo
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(5) { i ->
                val height = 26f + 34f * kotlin.math.abs(
                    kotlin.math.sin((phase * 2 * Math.PI + i * 0.9).toFloat())
                )
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(height.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(Palette.primary, Palette.primaryDeep)
                            )
                        )
                )
            }
        }
        Spacer(Modifier.height(36.dp))
        Text(
            text = "PodBox",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 46.sp),
            color = Palette.text,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Every podcast. Every transcript.\nFree, forever.",
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.textDim,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(44.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(listOf(Palette.primary, Palette.primaryDeep))
                )
                .clickable(onClick = onContinue),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Get started",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "No account. Nothing leaves your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.textFaint,
        )
    }
}

@Composable
private fun NameStep(
    name: String,
    onName: (String) -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "What should we\ncall you?",
            style = MaterialTheme.typography.displaySmall,
            color = Palette.text,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "It stays on this device. Only used to say hello.",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.textDim,
        )
        Spacer(Modifier.height(28.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Palette.card)
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            BasicTextField(
                value = name,
                onValueChange = onName,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Palette.text, fontSize = 20.sp),
                cursorBrush = SolidColor(Palette.primary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onContinue() }),
                decorationBox = { inner ->
                    if (name.isEmpty()) {
                        Text(
                            text = "Your name",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Palette.textFaint,
                        )
                    }
                    inner()
                },
            )
        }
        Spacer(Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Palette.primary)
                .clickable(onClick = onContinue),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Continue",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterestStep(
    picked: MutableList<String>,
    onDone: () -> Unit,
) {
    val options = listOf(
        "Technology", "True Crime", "Comedy", "News", "Science", "History",
        "Business", "Health", "Society & Culture", "Sports", "Arts", "Education",
        "Fiction", "Kids & Family", "Music", "TV & Film",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Pick a few things\nyou're into.",
            style = MaterialTheme.typography.displaySmall,
            color = Palette.text,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "We'll use this to fill your Discover page. Change it any time.",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.textDim,
        )
        Spacer(Modifier.height(24.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            options.forEach { option ->
                val selected = picked.contains(option)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) Palette.primary else Palette.card)
                        .clickable {
                            if (selected) picked.remove(option) else picked.add(option)
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Palette.onPrimary else Palette.textDim,
                    )
                }
            }
        }

        Spacer(Modifier.height(32.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(listOf(Palette.primary, Palette.primaryDeep))
                )
                .clickable(onClick = onDone),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (picked.isEmpty()) "Start listening" else "Start listening · ${picked.size} picked",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
