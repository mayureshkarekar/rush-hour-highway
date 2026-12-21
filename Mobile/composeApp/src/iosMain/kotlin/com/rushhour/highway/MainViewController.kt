package com.rushhour.highway

import androidx.compose.ui.window.ComposeUIViewController
import com.rushhour.highway.data.KeyValueStore
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import com.rushhour.highway.domain.port.HapticPattern
import com.rushhour.highway.domain.port.Haptics

fun MainViewController() = ComposeUIViewController {
    val controller = androidx.compose.runtime.remember {
        AppController().also { c ->
            NSNotificationCenter.defaultCenter.addObserverForName(
                UIApplicationWillResignActiveNotification, null, null,
            ) { _ -> c.appWentToBackground() }
        }
    }
    // TODO: iOS synth (AVAudioEngine) — sound is silent on iOS for now.
    App(UserDefaultsStore(), controller, deviceHaptics = IosHaptics, clock = IosClock)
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

private object IosClock : com.rushhour.highway.domain.port.DeviceClock {
    private fun part(unit: platform.Foundation.NSCalendarUnit) =
        platform.Foundation.NSCalendar.currentCalendar.component(unit, platform.Foundation.NSDate()).toInt()
    override fun month() = part(platform.Foundation.NSCalendarUnitMonth)
    override fun hour() = part(platform.Foundation.NSCalendarUnitHour)
}
