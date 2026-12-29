/** Home screen: intro with read-aloud, start / history buttons, privacy link, and one small footer note. */
package com.example.kalyansarathi.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.ui.components.CenteredContent
import com.example.kalyansarathi.ui.components.FooterNote
import com.example.kalyansarathi.ui.components.KalyanTopBar
import com.example.kalyansarathi.ui.components.ReadAloudButton
import com.example.kalyansarathi.utils.TextToSpeechManager

/** Landing screen: start a search, open history or the privacy policy; one small footer line at the bottom. */
@Composable
fun HomeScreen(
    language: Language,
    tts: TextToSpeechManager,
    onToggleLanguage: () -> Unit,
    onStart: () -> Unit,
    onHistory: () -> Unit,
    onPrivacy: () -> Unit
) {
    Scaffold(
        topBar = { KalyanTopBar(stringResource(R.string.app_name), language, onToggleLanguage) }
    ) { padding ->
        CenteredContent(Modifier.padding(padding).fillMaxSize()) { Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(vertical = 28.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(R.drawable.kalyan_sarathi_logo),
                        contentDescription = stringResource(R.string.cd_logo),
                        modifier = Modifier.size(88.dp).clip(CircleShape),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.home_tagline),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            val intro = stringResource(R.string.home_intro)
            Text(intro, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp))
            // Reads the intro for someone who cannot read the screen.
            ReadAloudButton(tts, "home", intro, language, Modifier.padding(horizontal = 16.dp))

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.home_start), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.home_history), style = MaterialTheme.typography.titleMedium)
                }
            }

            TextButton(
                onClick = onPrivacy,
                modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.privacy_policy)) }

            FooterNote(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        } }
    }
}
