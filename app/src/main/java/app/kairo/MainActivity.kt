package app.kairo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.kairo.core.notifications.KairoNotificationHelper
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var deepLinkEvent by mutableStateOf<Pair<String, Long>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent?.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID)
        if (!id.isNullOrBlank()) {
            deepLinkEvent = id to System.nanoTime()
        }

        val app = applicationContext as KairoApplication
        setContent {
            KairoApp(
                container = app.container,
                deepLinkEvent = deepLinkEvent
            )
        }
    }

    override fun onStart() {
        super.onStart()
        val app = applicationContext as KairoApplication
        lifecycleScope.launch {
            app.container.reconcileAndRefreshAll()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = intent.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID)
        if (!id.isNullOrBlank()) {
            deepLinkEvent = id to System.nanoTime()
        }
    }
}
