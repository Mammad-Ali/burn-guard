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
}
