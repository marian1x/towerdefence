package com.marian1x.agesofsiege

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.ui.GameScreen
import com.marian1x.agesofsiege.ui.LoadingVeil
import com.marian1x.agesofsiege.update.AppUpdater
import com.marian1x.agesofsiege.update.UpdateCheckWorker

/** So long the line on the start screen can be read at least. */
private const val QUOTE_MS = 2_200L

class MainActivity : ComponentActivity() {
    /** Null while the loading picture is drawn for the first time: building the 3D world takes a moment. */
    private var controller by mutableStateOf<GameController?>(null)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional – only for update alerts */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hideSystemBars()
        // Make sure nothing is lost if the update replaces the app while it is running.
        AppUpdater.beforeInstall = { controller?.save() }
        UpdateCheckWorker.schedule(this)
        askForNotificationsOnce()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LaunchedEffect(Unit) {
                    repeat(3) { withFrameNanos { } }
                    val begun = SystemClock.uptimeMillis()
                    val c = GameController.create(this@MainActivity) { withFrameNanos { } }
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) c.start()
                    controller = c
                    delay(QUOTE_MS - (SystemClock.uptimeMillis() - begun))
                    c.quoteRead = true
                }
                Box {
                    controller?.let { GameScreen(it) }
                    LoadingVeil(ready = controller?.sceneReady == true)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        controller?.start()
        AppUpdater.onResume(this)
    }

    override fun onPause() {
        // Time is paused while the app is in the background (offline = paused); progress is saved.
        controller?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        if (isFinishing) AppUpdater.beforeInstall = null
        controller?.destroy()
        super.onDestroy()
    }

    /** Update alerts need the notification permission on Android 13+; ask a single time. */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("updates", MODE_PRIVATE)
        if (prefs.getBoolean("asked_notifications", false)) return
        prefs.edit().putBoolean("asked_notifications", true).apply()
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
    }
}
