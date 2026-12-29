package com.dwip.podbox.ui

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.dwip.podbox.AppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    var showNameError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
                    onName = {
                        name = it.take(24)
                        if (it.isNotBlank()) showNameError = false
                    },
                    showError = showNameError,
                    onContinue = {
                        if (name.isNotBlank()) step = 2 else showNameError = true
                    },
                )
                else -> InterestStep(
                    picked = picked,
                    onDone = {
                        if (name.isNotBlank() && picked.isNotEmpty()) {
                            app.finishOnboarding(
                                name = name.trim(),
                                picked = picked.toList(),
                            )
                            if (app.discoverLoading) {
                                scope.launch {
                                    while (app.discoverLoading) delay(50)
                                    app.loadDiscover(force = true)
                                }
                            }
                            onDone()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep(onContinue: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        RiveMascot(modifier = Modifier.size(190.dp))
        Spacer(Modifier.height(8.dp))
        LottieWaveform(modifier = Modifier.size(150.dp, 74.dp))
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
                .bouncyClickable(onClick = onContinue, pressedScale = 0.97f)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(listOf(Palette.primary, Palette.primaryDeep))
                ),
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
    showError: Boolean,
    onContinue: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp)
            .imePadding(),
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
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = "Your name" },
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
        if (showError) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Please enter your name to continue.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.danger,
            )
        }
        Spacer(Modifier.height(26.dp))
        val ready = name.isNotBlank()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .bouncyClickable(onClick = onContinue, pressedScale = 0.97f)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .clip(RoundedCornerShape(18.dp))
                .background(if (ready) Palette.primary else Palette.cardHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Continue",
                style = MaterialTheme.typography.titleMedium,
                color = if (ready) Palette.onPrimary else Palette.textFaint,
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
                        .semantics(mergeDescendants = true) { role = Role.Button }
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

        Spacer(Modifier.height(20.dp))
        if (picked.isEmpty()) {
            Text(
                text = "Pick at least one topic to continue.",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.textDim,
            )
            Spacer(Modifier.height(12.dp))
        }
        val ready = picked.isNotEmpty()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .bouncyClickable(onClick = onDone, enabled = ready, pressedScale = 0.97f)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (ready) Brush.horizontalGradient(listOf(Palette.primary, Palette.primaryDeep))
                    else Brush.horizontalGradient(listOf(Palette.cardHigh, Palette.cardHigh))
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (ready) "Start listening · ${picked.size} picked" else "Start listening",
                style = MaterialTheme.typography.titleMedium,
                color = if (ready) Palette.onPrimary else Palette.textFaint,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
