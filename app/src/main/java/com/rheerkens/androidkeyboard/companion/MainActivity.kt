package com.rheerkens.androidkeyboard.companion

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.theme.SlimTheme
import com.rheerkens.androidkeyboard.updates.Updates
import com.rheerkens.androidkeyboard.updates.acceptsReleaseUpdates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Companion app host. Also the input method's settings activity. */
class MainActivity : ComponentActivity() {
    /** Destination requested by an intent (launch or onNewIntent), consumed by the UI. */
    private val pendingDestination = MutableStateFlow<Destination?>(null)
    /** A setting on that page whose editor opens with it, such as the API key. */
    private var pendingSetting: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AppGraph.init(this)
        if (savedInstanceState == null) {
            pendingSetting = CompanionLinks.settingOf(intent)
            pendingDestination.value = CompanionLinks.destinationOf(intent)
        }
        setContent {
            val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
            val pending by pendingDestination.collectAsStateWithLifecycle()
            SlimTheme(settings.theme) {
                SlimApp(
                    pendingDestination = pending,
                    onDestinationConsumed = { pendingDestination.value = null; pendingSetting.also { pendingSetting = null } },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening Settings also retries content reports that are waiting; cheap when none are.
        AppGraph.reportUploads.schedule(AppGraph.appScope)
        // Opening the app also checks when the daily background check hasn't run lately; the
        // result shows on Home, so no notification.
        if (acceptsReleaseUpdates(packageName) && AppGraph.settings.current.checkForUpdates && AppGraph.updates.checkDue(Updates.APP_OPEN_CHECK_AFTER_MILLIS)) {
            AppGraph.appScope.launch { AppGraph.updates.check(userStarted = false, notify = false) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CompanionLinks.destinationOf(intent)?.let {
            pendingSetting = CompanionLinks.settingOf(intent)
            pendingDestination.value = it
        }
    }
}
