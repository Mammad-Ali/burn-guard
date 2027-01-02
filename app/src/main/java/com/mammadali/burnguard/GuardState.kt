package com.mammadali.burnguard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// the service and the screens live in the same process and share this
object GuardState {
    var running by mutableStateOf(false)
    var covered by mutableStateOf(Bars())

    // goes up when new light numbers are saved
    var statsVersion by mutableIntStateOf(0)

    // the burn-in test needs a clean screen
    var testing = false
        set(value) {
            field = value
            refresh?.invoke()
        }
    var refresh: (() -> Unit)? = null

    // goes up when areas were chosen, so the open page shows them
    var rulesVersion by mutableIntStateOf(0)

    // opens an app and lets the user choose areas on top of it. "" is every other app
    var chooseZones: ((ZoneKind, String) -> Unit)? = null

    // the always-on screen is in front, and how to turn the screen off from there
    var alwaysShowing = false
    var alwaysEndedAt = 0L
    var closeAlways: (() -> Unit)? = null
    var screenOff: (() -> Unit)? = null
}
