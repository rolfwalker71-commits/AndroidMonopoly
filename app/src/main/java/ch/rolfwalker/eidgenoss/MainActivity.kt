package ch.rolfwalker.eidgenoss

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import ch.rolfwalker.eidgenoss.audio.SoundEngine
import ch.rolfwalker.eidgenoss.ui.AppModel
import ch.rolfwalker.eidgenoss.ui.RootView
import ch.rolfwalker.eidgenoss.ui.Screen

class MainActivity : ComponentActivity() {
    private val app: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        SoundEngine.start(this)
        setContent { RootView(app) }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Widget oder eidgenoss://-Link: gespeichertes Spiel fortsetzen. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.data?.scheme == "eidgenoss" && app.screen == Screen.Menu && app.saved != null) app.resume()
    }

    override fun onStart() {
        super.onStart()
        SoundEngine.setForeground(true)
    }

    override fun onStop() {
        super.onStop()
        SoundEngine.setForeground(false)
    }
}
