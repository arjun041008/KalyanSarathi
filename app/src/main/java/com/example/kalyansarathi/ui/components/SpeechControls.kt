/** Listen / Pause / Resume / Stop controls for cards and chat bubbles. */
package com.example.kalyansarathi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.utils.SpeechStatus

/**
 * Listen / Pause / Resume button, a Stop button while something is being read, and a visible "Speaking..." or
 * "Paused" line. [idleLabel] is "Listen" on cards and "Read aloud" on chat bubbles.
 */
@Composable
fun SpeechControls(
    status: SpeechStatus,
    idleLabel: String,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPlayPause, modifier = Modifier.heightIn(min = 52.dp)) {
                IconLabel(
                    when (status) {
                        SpeechStatus.IDLE -> "🔊"
                        SpeechStatus.SPEAKING -> "⏸️"
                        SpeechStatus.PAUSED -> "▶️"
                    },
                    when (status) {
                        SpeechStatus.IDLE -> idleLabel
                        SpeechStatus.SPEAKING -> stringResource(R.string.pause_reading)
                        SpeechStatus.PAUSED -> stringResource(R.string.resume_reading)
                    }
                )
            }
            if (status != SpeechStatus.IDLE) {
                OutlinedButton(onClick = onStop, modifier = Modifier.heightIn(min = 52.dp)) {
                    IconLabel("⏹️", stringResource(R.string.stop_reading))
                }
            }
        }
        when (status) {
            SpeechStatus.SPEAKING -> Text(stringResource(R.string.speaking_now), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            SpeechStatus.PAUSED -> Text(stringResource(R.string.paused_now), style = MaterialTheme.typography.bodySmall)
            SpeechStatus.IDLE -> {}
        }
    }
}

/** A button label with a leading icon; the icon is hidden from screen readers because the label says it already. */
@Composable
internal fun IconLabel(icon: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(icon, modifier = Modifier.clearAndSetSemantics { })
        Text(label)
    }
}
