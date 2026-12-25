package com.rushhour.highway

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.rushhour.highway.data.KeyValueStore
import java.util.TimeZone

class MainActivity : ComponentActivity() {
    private val controller = AppController(exitApp = { finish() }, setFullScreen = ::hideStatusBar, setKeepScreenOn = ::keepScreenOn)
    private val synth = AndroidSynth()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val store = SharedPrefsStore(getSharedPreferences("rush_hour", Context.MODE_PRIVATE))
        val haptics = AndroidHaptics(this)
        // Back never closes the app directly: Home asks first, other screens step back.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = controller.backPressed()
        })
        setContent { App(store, ::today, controller, synth, haptics) }
    }

    private fun hideStatusBar(hide: Boolean) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hide) bars.hide(WindowInsetsCompat.Type.statusBars()) else bars.show(WindowInsetsCompat.Type.statusBars())
    }

    private fun keepScreenOn(on: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (on) window.addFlags(flag) else window.clearFlags(flag)
    }

    override fun onStart() {
        super.onStart()
        synth.start()
    }

    override fun onPause() {
        super.onPause()
        controller.appWentToBackground()
    }

    override fun onStop() {
        super.onStop()
        synth.stop()
    }
}

/** Days since 1970 in the phone's time zone. */
private fun today(): Long {
    val now = System.currentTimeMillis()
    return Math.floorDiv(now + TimeZone.getDefault().getOffset(now), 86_400_000L)
}

private class SharedPrefsStore(private val prefs: android.content.SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    override fun remove(key: String) { prefs.edit().remove(key).apply() }
}
