package io.github.jsnjack.apps

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.jsnjack.apps.ui.AppsScreen
import io.github.jsnjack.apps.ui.AppsTheme

/** The list of apps. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AppsApplication
        setContent { AppsTheme { AppsScreen(app.updater, app.settings) } }
    }
}
