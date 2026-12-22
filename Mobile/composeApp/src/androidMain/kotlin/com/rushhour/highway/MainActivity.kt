package com.rushhour.highway

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import com.rushhour.highway.data.KeyValueStore

class MainActivity : ComponentActivity() {
    private val controller = AppController(exitApp = { finish() })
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
        setContent { App(store, controller, synth, haptics) }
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

private class SharedPrefsStore(private val prefs: android.content.SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    override fun remove(key: String) { prefs.edit().remove(key).apply() }
}
