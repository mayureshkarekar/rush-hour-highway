package com.rushhour.highway

import androidx.compose.ui.window.ComposeUIViewController
import com.rushhour.highway.data.KeyValueStore
import platform.Foundation.NSDate
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone
import platform.Foundation.secondsFromGMT
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import com.rushhour.highway.domain.port.HapticPattern
import com.rushhour.highway.domain.port.Haptics

fun MainViewController() = ComposeUIViewController {
    val controller = androidx.compose.runtime.remember {
        AppController(setKeepScreenOn = { UIApplication.sharedApplication.idleTimerDisabled = it }).also { c ->
            NSNotificationCenter.defaultCenter.addObserverForName(
                UIApplicationWillResignActiveNotification, null, null,
            ) { _ -> c.appWentToBackground() }
        }
    }
    // TODO: iOS synth (AVAudioEngine) — sound is silent on iOS for now.
    App(UserDefaultsStore(), ::today, controller, deviceHaptics = IosHaptics)
}

/** Days since 1970 in the phone's time zone. */
private fun today(): Long {
    val seconds = NSDate().timeIntervalSince1970.toLong() + NSTimeZone.localTimeZone.secondsFromGMT
    return seconds / 86_400
}

private class UserDefaultsStore : KeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults
    override fun getString(key: String): String? = defaults.stringForKey(key)
    override fun putString(key: String, value: String) = defaults.setObject(value, key)
    override fun remove(key: String) = defaults.removeObjectForKey(key)
}

private object IosHaptics : Haptics {
    override fun play(pattern: HapticPattern) {
        when (pattern) {
            HapticPattern.Crash -> UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy).impactOccurred()
            HapticPattern.Heal -> UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
            HapticPattern.NearMiss -> UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight).impactOccurred()
            HapticPattern.GameOver -> UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeError)
        }
    }
}
