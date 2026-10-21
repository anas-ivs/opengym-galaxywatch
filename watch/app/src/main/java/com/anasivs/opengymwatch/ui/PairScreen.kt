package com.anasivs.opengymwatch.ui

import android.app.RemoteInput
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.wear.input.RemoteInputIntentHelper
import com.anasivs.opengymwatch.R
import com.anasivs.opengymwatch.UiState
import com.anasivs.opengymwatch.data.OpenGymApi

private const val INPUT_KEY = "text"

/**
 * Pairing: the server address and the one-shot code from the browser's Settings → "Pair the
 * mobile app". Text comes in through the watch's own input method (keyboard or voice) via a
 * RemoteInput intent, the standard Wear OS way to type on a round screen.
 */
@Composable
fun PairScreen(state: UiState.Unpaired?, initialServer: String?, onPair: (String, String) -> Unit) {
    var server by rememberSaveable { mutableStateOf(initialServer ?: "") }
    var code by rememberSaveable { mutableStateOf("") }
    val busy = state?.busy == true
    val error = state?.error

    val serverLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        remoteText(result.data)?.let { server = it.trim() }
    }
    val codeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        remoteText(result.data)?.let { code = OpenGymApi.normalizeCode(it) }
    }
    val serverLabel = stringResource(R.string.pair_input_server)
    val codeLabel = stringResource(R.string.pair_input_code)

    val listState = rememberScalingLazyListState()
    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
            item {
                Text(
                    text = stringResource(R.string.pair_title),
                    style = MaterialTheme.typography.title3,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                )
            }
            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    label = { Text(stringResource(R.string.pair_server), maxLines = 1) },
                    secondaryLabel = { Text(server.ifBlank { stringResource(R.string.pair_server_hint) }, maxLines = 1) },
                    icon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(ChipDefaults.IconSize)) },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = { serverLauncher.launch(remoteInputIntent(serverLabel)) }
                )
            }
            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    label = { Text(stringResource(R.string.pair_code), maxLines = 1) },
                    secondaryLabel = { Text(code.ifBlank { stringResource(R.string.pair_code_hint) }, maxLines = 1) },
                    icon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(ChipDefaults.IconSize)) },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = { codeLauncher.launch(remoteInputIntent(codeLabel)) }
                )
            }
            item {
                Chip(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && server.isNotBlank() && code.length == 8,
                    label = { Text(stringResource(R.string.pair_action), maxLines = 1) },
                    icon = {
                        if (busy) CircularProgressIndicator(modifier = Modifier.size(ChipDefaults.IconSize), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(ChipDefaults.IconSize))
                    },
                    colors = ChipDefaults.primaryChipColors(),
                    onClick = { onPair(server, code) }
                )
            }
            if (error != null) {
                item {
                    Text(
                        text = error,
                        color = MaterialTheme.colors.error,
                        style = MaterialTheme.typography.caption2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.pair_help),
                    style = MaterialTheme.typography.caption2,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun remoteText(data: Intent?): String? =
    data?.let { RemoteInput.getResultsFromIntent(it)?.getCharSequence(INPUT_KEY)?.toString() }

private fun remoteInputIntent(label: String): Intent {
    val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
    val input = RemoteInput.Builder(INPUT_KEY).setLabel(label).setAllowFreeFormInput(true).build()
    RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(input))
    return intent
}
