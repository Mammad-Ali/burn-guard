package com.mammadali.burnguard

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GuardTab(prefs: Prefs, bottom: Modifier, onSettings: () -> Unit) {
    // the widget can change it too
    var on by remember(GuardState.covered) { mutableStateOf(prefs.on) }
    var rules by remember(GuardState.rulesVersion) { mutableStateOf(prefs.others) }
    val change = { new: Rules -> rules = new; prefs.others = new }
    val running = GuardState.running
    val active = running && on && rules.level != Level.Off

    val bars by animateFloatAsState(
        if (active && rules.bars) 1f - lightSaved(rules.level.bar) else 1f, tween(600), label = "bars",
    )
    val still by animateFloatAsState(
        if (active && rules.still) 1f - lightSaved(rules.dim) else 1f, tween(600), label = "still",
    )

    Column(Modifier.verticalScroll(rememberScrollState()).then(bottom), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Header(
                    stringResource(R.string.app_name),
                    stringResource(
                        when {
                            !running -> R.string.sub_setup
                            active -> R.string.sub_on
                            else -> R.string.sub_off
                        }
                    ),
                )
            }
            if (running) GuardSwitch(on) { on = it; prefs.on = it }
        }

        UpdateCard()

        PhoneHero(
            bars, still, if (active && rules.mask) rules.level.mask else Mask.None,
            Modifier.fillMaxWidth().height(300.dp),
        )

        if (!running) {
            SetupCard()
            return@Column
        }

        Body(stringResource(R.string.rules_others))
        LevelPills(rules.level) { change(rules.copy(level = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(R.string.bars, stringResource(R.string.bars_on), rules.bars, active, Modifier.weight(1f)) {
                change(rules.copy(bars = it))
            }
            Tile(R.string.mask, maskName(rules.maskMode), rules.mask, active, Modifier.weight(1f)) {
                change(rules.copy(mask = it))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(R.string.still, stillName(rules.stillMode), rules.still, active, Modifier.weight(1f)) {
                change(rules.copy(still = it))
            }
            Tile(R.string.full, stringResource(R.string.full_on), rules.pauseFullScreen, active, Modifier.weight(1f), R.string.full_off) {
                change(rules.copy(pauseFullScreen = it))
            }
        }
        LineButton(stringResource(R.string.more_settings), onSettings)
        LightCard()
    }
}

@Composable
fun LevelPills(level: Level, onSelect: (Level) -> Unit) =
    Pills(Level.entries, level, onSelect) { option, color ->
        Text(levelName(option), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
    }

@Composable
fun levelName(level: Level) = stringResource(
    when (level) {
        Level.Off -> R.string.level_off
        Level.Light -> R.string.level_light
        Level.Strong -> R.string.level_strong
    }
)

@Composable
private fun Tile(
    title: Int,
    onText: String,
    on: Boolean,
    active: Boolean,
    modifier: Modifier,
    offText: Int = R.string.off,
    onChange: (Boolean) -> Unit,
) = GlassCard(modifier, onClick = { onChange(!on) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Body(stringResource(title), Modifier.weight(1f))
        Box(Modifier.size(9.dp).background(if (on && active) Sun else GlassLine, CircleShape))
    }
    Title(if (on) onText else stringResource(offText))
}

@Composable
private fun LightCard() {
    val context = LocalContext.current
    val week = remember(GuardState.statsVersion) { Stats.week(context) }
    val today = week.last().second.total().percent
    val all = week.fold(Saved()) { sum, day -> sum + day.second.total() }.percent
    val most = week.maxOf { it.second.total().percent }.coerceAtLeast(10f)

    GlassCard(Modifier.fillMaxWidth()) {
        Body(stringResource(R.string.light_title))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("${today.roundToInt()}%", fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, color = Hi)
                Body(stringResource(R.string.light_today))
                Body(stringResource(R.string.light_week, all.roundToInt()))
            }
            Row(Modifier.weight(1.2f), Arrangement.spacedBy(7.dp), Alignment.Bottom) {
                week.forEachIndexed { i, (date, day) ->
                    val percent = day.total().percent
                    val name = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    Column(
                        Modifier.weight(1f).semantics(mergeDescendants = true) {
                            contentDescription = "$name ${percent.roundToInt()}%"
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height((4 + 64 * percent / most).dp).background(
                                if (i == 6) Sun else Sun.copy(alpha = if (percent > 0) 0.4f else 0.14f),
                                RoundedCornerShape(5.dp),
                            )
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(name.take(2), fontSize = 11.sp, lineHeight = 13.sp, color = if (i == 6) Hi else Low, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Body(stringResource(R.string.light_note))
    }
}

@Composable
fun SetupCard() = GlassCard(Modifier.fillMaxWidth()) {
    val context = LocalContext.current
    Title(stringResource(R.string.setup_title))
    Body(stringResource(R.string.setup_body))
    SunButton(stringResource(R.string.setup_open)) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    Body(stringResource(R.string.setup_blocked), Modifier.padding(top = 6.dp))
    LineButton(stringResource(R.string.setup_app_info)) {
        val app = Uri.fromParts("package", context.packageName, null)
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
    }
}
