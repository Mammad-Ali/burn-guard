package com.mammadali.burnguard

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// not every phone has every settings page
fun Context.open(vararg intents: Intent) {
    for (intent in intents) try {
        return startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        continue
    }
}

@Composable
private fun <T> Choices(options: List<T>, chosen: T, title: (T) -> Int, scene: (T) -> Scene, onChoose: (T) -> Unit) {
    val clock = rememberSlowClock()
    // twelve pictures a second are enough for small ones
    val seconds = remember { derivedStateOf { (clock.value * 12).toInt() / 12f + 100f } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { option ->
                    Choice(remember(option) { scene(option) }, stringResource(title(option)), option == chosen, seconds, Modifier.weight(1f)) {
                        onChoose(option)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Choice(scene: Scene, title: String, chosen: Boolean, seconds: State<Float>, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    var visible by remember { mutableStateOf(false) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.58f)
                .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
                .clip(shape)
                .border(if (chosen) 2.5.dp else 1.dp, if (chosen) Sun else GlassLine, shape)
                .semantics { selected = chosen }
                .clickable(onClickLabel = title, onClick = onClick),
        ) {
            Canvas(Modifier.fillMaxSize().padding(2.dp).clip(shape)) {
                // a picture that was scrolled away stands still
                if (!visible) return@Canvas
                val now = momentNow(context, seconds.value)
                drawIntoCanvas { scene.show(it.nativeCanvas, size.width, size.height, now) }
            }
        }
        Text(
            title, Modifier.padding(top = 7.dp), fontSize = 15.sp,
            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal, color = if (chosen) Sun else Hi,
        )
    }
}

@Composable
fun WallpaperPage(prefs: Prefs) {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(prefs.wallpaper) }
    Body(stringResource(R.string.wallpaper_body))
    Choices(Wallpaper.entries, chosen, { it.title }, { it.scene() }) { chosen = it; prefs.wallpaper = it }
    SunButton(stringResource(R.string.wallpaper_set)) {
        val ours = ComponentName(context, StarWallpaper::class.java)
        context.open(
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ours),
            Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER),
        )
    }
    Body(stringResource(R.string.wallpaper_note))
}

@Composable
fun SaverPage(prefs: Prefs) {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(prefs.saver) }
    Body(stringResource(R.string.clock_body))
    Choices(Saver.entries, chosen, { it.title }, { it.scene() }) { chosen = it; prefs.saver = it }
    SunButton(stringResource(R.string.clock_show)) {
        context.startActivity(Intent(context, NightClockActivity::class.java))
    }
    LineButton(stringResource(R.string.clock_set)) {
        context.open(Intent(Settings.ACTION_DREAM_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS))
    }
}

@Composable
fun AlwaysPage(prefs: Prefs) {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(prefs.always) }
    var on by remember { mutableStateOf(prefs.alwaysOn) }
    var whenOn by remember { mutableStateOf(prefs.alwaysWhen) }
    SettingsCard(stringResource(R.string.always_switch), stringResource(R.string.always_body), on, { on = it; prefs.alwaysOn = it }) {
        Pills(AlwaysWhen.entries, whenOn, { whenOn = it; prefs.alwaysWhen = it }) { option, color ->
            Text(stringResource(option.title), fontSize = 14.sp, maxLines = 1, fontWeight = FontWeight.SemiBold, color = color)
        }
        Body(stringResource(R.string.always_notes))
    }
    Choices(Always.entries, chosen, { it.title }, { it.scene() }) { chosen = it; prefs.always = it }
    SunButton(stringResource(R.string.clock_show)) {
        context.startActivity(Intent(context, AlwaysActivity::class.java))
    }
}
