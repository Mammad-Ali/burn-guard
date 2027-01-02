package com.mammadali.burnguard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun maskName(mode: MaskMode) = stringResource(
    when (mode) {
        MaskMode.Smart -> R.string.mode_smart
        MaskMode.Area -> R.string.mode_areas
        MaskMode.Everywhere -> R.string.mode_everywhere
    }
)

@Composable
fun stillName(mode: StillMode) = stringResource(
    when (mode) {
        StillMode.Auto -> R.string.mode_auto
        StillMode.Zones -> R.string.mode_areas
        StillMode.Both -> R.string.mode_both
    }
)

@Composable
fun MaskCard(rules: Rules, onChange: (Rules) -> Unit, onChoose: () -> Unit) = SettingsCard(
    stringResource(R.string.mask), stringResource(R.string.mask_body), rules.mask, { onChange(rules.copy(mask = it)) },
) {
    Pills(MaskMode.entries, rules.maskMode, { onChange(rules.copy(maskMode = it)) }) { mode, color -> Words(maskName(mode), color) }
    Body(
        stringResource(
            when (rules.maskMode) {
                MaskMode.Smart -> R.string.mask_smart_body
                MaskMode.Area -> R.string.mask_areas_body
                MaskMode.Everywhere -> R.string.mask_everywhere_body
            }
        )
    )
    if (rules.maskMode == MaskMode.Area) ZoneButton(rules.maskZones, onChoose)
}

@Composable
fun StillCard(rules: Rules, onChange: (Rules) -> Unit, showForget: Boolean, onChoose: () -> Unit) = SettingsCard(
    stringResource(R.string.still), stringResource(R.string.still_body), rules.still, { onChange(rules.copy(still = it)) },
) {
    val context = LocalContext.current
    Pills(StillMode.entries, rules.stillMode, { onChange(rules.copy(stillMode = it)) }) { mode, color -> Words(stillName(mode), color) }
    Body(
        stringResource(
            when (rules.stillMode) {
                StillMode.Auto -> R.string.still_auto_body
                StillMode.Zones -> R.string.still_areas_body
                StillMode.Both -> R.string.still_both_body
            }
        )
    )
    if (rules.stillMode != StillMode.Auto) ZoneButton(rules.stillZones, onChoose)

    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
        Title(stringResource(R.string.darkness))
        Title("${(rules.dim * 100).roundToInt()}%")
    }
    Slider(
        value = rules.dim,
        onValueChange = { onChange(rules.copy(stillDim = (it * 20).roundToInt() / 20f)) },
        valueRange = 0.1f..0.8f,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Sun, inactiveTrackColor = GlassLine),
    )
    if (rules.stillMode != StillMode.Zones) {
        Title(stringResource(R.string.wait))
        val waits = listOf(30, 60, 120, 300)
        Pills(waits, waits.minBy { kotlin.math.abs(it - rules.stillWait) }, { onChange(rules.copy(stillWait = it)) }) { s, color ->
            Words(stringResource(if (s < 60) R.string.seconds else R.string.minutes, if (s < 60) s else s / 60), color)
        }
        Row(Modifier.clickable { onChange(rules.copy(restPages = !rules.restPages)) }.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Title(stringResource(R.string.pages))
                Body(stringResource(R.string.pages_body))
            }
            GuardSwitch(rules.restPages) { onChange(rules.copy(restPages = it)) }
        }
        if (showForget) {
            var done by remember { mutableStateOf(false) }
            Body(stringResource(R.string.learned_body))
            LineButton(stringResource(if (done) R.string.forgotten else R.string.forget)) {
                Places(context).clear()
                done = true
            }
        }
    }
}

@Composable
private fun ZoneButton(zones: List<Zone>, onChoose: () -> Unit) {
    Text(
        if (zones.isEmpty()) stringResource(R.string.zones_none)
        else pluralStringResource(R.plurals.zones, zones.size, zones.size),
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Sun,
    )
    SunButton(stringResource(if (zones.isEmpty()) R.string.zones_choose else R.string.zones_change), onChoose)
}
