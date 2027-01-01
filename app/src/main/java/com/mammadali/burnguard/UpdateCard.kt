package com.mammadali.burnguard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val DAY_MS = 24 * 60 * 60 * 1000L

fun checkIsDue(prefs: Prefs) = prefs.checkUpdates && System.currentTimeMillis() - prefs.checkedAt >= DAY_MS

@Composable
fun UpdateCheck(prefs: Prefs) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        if (prefs.checkUpdates && Updater.available == null) withContext(Dispatchers.IO) { Updater.check(context) }
    }
}

@Composable
fun UpdateCard() {
    val update = Updater.available ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = Updater.progress

    GlassCard(Modifier.fillMaxWidth()) {
        Title(stringResource(R.string.update_ready, update.version))
        if (update.notes.isNotEmpty()) Body(update.notes)
        if (progress != null) {
            Box(Modifier.fillMaxWidth().height(8.dp).background(GlassLine, RoundedCornerShape(4.dp))) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Sun, RoundedCornerShape(4.dp)))
            }
            Body(stringResource(R.string.update_loading, (progress * 100).roundToInt()))
        } else SunButton(stringResource(R.string.update_now)) {
            if (!Updater.mayInstall(context)) Updater.askToInstall(context)
            else scope.launch(Dispatchers.IO) { Updater.downloadAndInstall(context.applicationContext, update) }
        }
        Updater.problem?.let { Body(stringResource(it)) }
    }
}
