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

    private var deepLinkHabitId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkHabitId = intent?.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID)

        val app = applicationContext as KairoApplication
        setContent {
            KairoApp(
                container = app.container,
                initialDeepLinkHabitId = deepLinkHabitId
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
        deepLinkHabitId = intent.getStringExtra(KairoNotificationHelper.EXTRA_HABIT_ID)
    }
}
