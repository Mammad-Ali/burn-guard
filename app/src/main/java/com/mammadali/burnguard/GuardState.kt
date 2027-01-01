package com.mammadali.burnguard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// the service and the screens live in the same process and share this
object GuardState {
    var running by mutableStateOf(false)
    var covered by mutableStateOf(Bars())
}
