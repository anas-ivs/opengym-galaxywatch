package com.anasivs.opengymwatch.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.anasivs.opengymwatch.R
import com.anasivs.opengymwatch.UiState
import com.anasivs.opengymwatch.data.Plan
import com.anasivs.opengymwatch.data.Routine
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Today's plan, the other routines, and the sync / server rows. Starting a workout is the next step. */
@Composable
fun TodayScreen(state: UiState.Paired, onRefresh: () -> Unit, onServer: () -> Unit, onUnpair: () -> Unit) {
    val listState = rememberScalingLazyListState()
    val today = LocalDate.now()
    val snapshot = state.snapshot
    val planned = snapshot?.let { Plan.routinesFor(it, today) } ?: emptyList()
    val others = snapshot?.routines?.filter { r -> planned.none { it.id == r.id } } ?: emptyList()
    var notice by remember { mutableStateOf<String?>(null) }
    val startSoon = stringResource(R.string.start_soon)

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
            item {
                Text(
                    text = today.format(DateTimeFormatter.ofPattern("EEE d MMM")),
                    style = MaterialTheme.typography.caption1,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (snapshot == null) {
                item { CircularProgressIndicator(modifier = Modifier.padding(8.dp)) }
            } else if (snapshot.routines.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.today_no_routines),
                        style = MaterialTheme.typography.body2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                }
            } else {
                item { SectionHeader(stringResource(R.string.today_plan)) }
                if (planned.isEmpty()) {
                    item {
                        Chip(
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.today_rest), maxLines = 1) },
                            secondaryLabel = { Text(stringResource(R.string.today_rest_sub), maxLines = 1) },
                            colors = ChipDefaults.secondaryChipColors(),
                            onClick = {}
                        )
                    }
                } else {
                    items(planned.size) { i -> RoutineChip(planned[i], primary = true) { notice = startSoon } }
                }
                if (others.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.today_other)) }
                    items(others.size) { i -> RoutineChip(others[i], primary = false) { notice = startSoon } }
                }
            }

            if (notice != null) {
                item {
                    Text(
                        text = notice ?: "",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                }
            }

            item {
                val sub = when {
                    state.syncing -> stringResource(R.string.sync_running)
                    state.error != null -> state.error
                    state.lastSync > 0L -> DateUtils.getRelativeTimeSpanString(
                        state.lastSync, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
                    ).toString()
                    else -> stringResource(R.string.sync_never)
                }
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.syncing,
                    label = { Text(stringResource(R.string.sync), maxLines = 1) },
                    secondaryLabel = { Text(sub, maxLines = 2) },
                    icon = {
                        if (state.syncing) CircularProgressIndicator(modifier = Modifier.size(ChipDefaults.IconSize), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(ChipDefaults.IconSize))
                    },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = onRefresh
                )
            }
            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.server), maxLines = 1) },
                    secondaryLabel = { Text(state.userName.ifBlank { state.server }, maxLines = 1) },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(ChipDefaults.IconSize)) },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = onServer
                )
            }
            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.unpair), maxLines = 1) },
                    secondaryLabel = { Text(stringResource(R.string.unpair_sub), maxLines = 1) },
                    icon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(ChipDefaults.IconSize)) },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = onUnpair
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.caption1,
        color = MaterialTheme.colors.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun RoutineChip(r: Routine, primary: Boolean, onClick: () -> Unit) {
    val count = if (r.exerciseCount == 1) stringResource(R.string.exercise_1)
    else stringResource(R.string.exercises_n, r.exerciseCount)
    Chip(
        modifier = Modifier.fillMaxWidth(),
        label = { Text(listOfNotNull(r.emoji?.takeIf { it.isNotBlank() }, r.name).joinToString(" "), maxLines = 1) },
        secondaryLabel = { Text(count, maxLines = 1) },
        icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(ChipDefaults.IconSize)) },
        colors = if (primary) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors(),
        onClick = onClick
    )
}
