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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dwip.podbox.AppState
import com.dwip.podbox.play.PlayerHub
import kotlinx.coroutines.delay

@Composable
fun SleepScreen(
    app: AppState,
) {
    val playerUi by PlayerHub.ui.collectAsState()
    var remaining by remember { mutableStateOf(PlayerHub.sleepRemainingMs()) }
    var selected by remember { mutableStateOf(if (app.store.sleepTimerMinutes > 0) app.store.sleepTimerMinutes else 0) }

    LaunchedEffect(playerUi.sleepEndsAtMs) {
        while (true) {
            remaining = PlayerHub.sleepRemainingMs()
            if (remaining <= 0L) break
            delay(1000)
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
                    text = "Sleep",
                    style = MaterialTheme.typography.displaySmall,
                    color = Palette.text,
                )
                Spacer(Modifier.height(18.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1B1747), Color(0xFF0E0E1C))
                            )
                        )
                        .padding(22.dp),
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = Palette.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = "SLEEP TIMER",
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.textDim,
                                letterSpacing = 1.4.sp,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (remaining > 0) {
                                val m = remaining / 60_000
                                val s = (remaining % 60_000) / 1000
                                "%d:%02d".format(m, s)
                            } else "Off",
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = Palette.text,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (remaining > 0) "Playback fades out when the timer ends."
                            else "Pick a duration and the audio fades out on its own.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Palette.textDim,
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                                val active = selected == minutes && remaining > 0
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (active) Palette.primary else Palette.card)
                                        .border(1.dp, if (active) Palette.primary else Palette.muted, RoundedCornerShape(14.dp))
                                        .clickable {
                                            selected = minutes
                                            app.store.sleepTimerMinutes = minutes
                                            PlayerHub.startSleepTimer(minutes)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "${minutes}m",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) Palette.onPrimary else Palette.text,
                                    )
                                }
                            }
                        }
                        if (remaining > 0) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Cancel timer",
                                style = MaterialTheme.typography.labelLarge,
                                color = Palette.danger,
                                modifier = Modifier.clickable {
                                    PlayerHub.cancelSleepTimer()
                                    app.store.sleepTimerMinutes = 0
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        item {
            Column {
                SectionHeader(
                    title = "Now playing",
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(12.dp))
                val ep = playerUi.episode
                if (ep == null) {
                    Text(
                        text = "Nothing playing yet. Start an episode and come back to set a timer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.textDim,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Palette.cardHigh)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = Palette.primary,
                                modifier = Modifier.align(Alignment.Center).size(26.dp),
                            )
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ep.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Palette.text,
                                maxLines = 2,
                            )
                            Text(
                                text = ep.podcastTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.textDim,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "Playback speed",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.text,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                        val active = kotlin.math.abs(playerUi.speed - speed) < 0.01f
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) Palette.primary else Palette.card)
                                .clickable { PlayerHub.setSpeed(speed) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "${speed}x",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) Palette.onPrimary else Palette.text,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}
