/** Entry activity: edge-to-edge window, the app theme and the Compose root (KalyanSarathiApp). */
package com.example.kalyansarathi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.kalyansarathi.ui.KalyanSarathiApp
import com.example.kalyansarathi.ui.theme.KalyanSarathiTheme

/** Only hosts the Compose UI. Screens, navigation and logic live in ui/ and viewmodel/. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KalyanSarathiTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    KalyanSarathiApp(onExit = { finish() })
                }
            }
        }
    }
}
