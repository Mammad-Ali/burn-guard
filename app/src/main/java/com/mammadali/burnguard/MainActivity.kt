package com.mammadali.burnguard

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        setContent { GuardTheme { Home() } }
    }
}

@Composable
private fun Home() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var dimBars by remember { mutableStateOf(prefs.dimBars) }
    var strength by remember { mutableFloatStateOf(prefs.strength) }

    val safe = WindowInsets.safeDrawing
    val running = GuardState.running
    val active = running && dimBars
    val light by animateFloatAsState(
        targetValue = if (active) 1f - lightSaved(strength) else 1f,
        animationSpec = tween(500),
        label = "light",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(safe.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(safe.only(WindowInsetsSides.Top))
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PhoneHero(light, Modifier.fillMaxWidth().height(340.dp))

        Text(
            text = stringResource(
                when {
                    !running -> R.string.headline_setup
                    dimBars -> R.string.headline_on
                    else -> R.string.headline_off
                }
            ),
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                !running -> stringResource(R.string.sub_setup)
                dimBars -> stringResource(R.string.sub_on, (lightSaved(strength) * 100).roundToInt())
                else -> stringResource(R.string.sub_off)
            },
            fontSize = 16.sp,
            lineHeight = 23.sp,
            color = Quiet,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        Spacer(Modifier.height(24.dp))

        if (running) {
            BarsPanel(
                dimBars = dimBars,
                strength = strength,
                onDimBars = { dimBars = it; prefs.dimBars = it },
                onStrength = { strength = it; prefs.strength = it },
            )
        } else {
            SetupPanel()
        }
        Spacer(Modifier.height(12.dp))
        TestPanel()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BarsPanel(
    dimBars: Boolean,
    strength: Float,
    onDimBars: (Boolean) -> Unit,
    onStrength: (Float) -> Unit,
) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PanelTitle(stringResource(R.string.dim_bars), Modifier.weight(1f))
        Switch(
            checked = dimBars,
            onCheckedChange = onDimBars,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Sun,
                checkedThumbColor = Color.Black,
                uncheckedTrackColor = Color.Black,
                uncheckedThumbColor = Quiet,
                uncheckedBorderColor = Quiet,
            ),
        )
    }
    if (!dimBars) return@Panel

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Body(stringResource(R.string.strength))
        Text("${(strength * 100).roundToInt()}%", fontSize = 15.sp, color = Color.White)
    }
    Slider(
        value = strength,
        onValueChange = onStrength,
        valueRange = 0.2f..0.9f,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Sun,
            inactiveTrackColor = Line,
        ),
    )
    val covered = GuardState.covered
    Body(
        stringResource(
            when {
                covered.status != null && covered.nav != null -> R.string.covering_both
                covered.status != null -> R.string.covering_top
                covered.nav != null -> R.string.covering_nav
                else -> R.string.covering_none
            }
        )
    )
}

@Composable
private fun SetupPanel() = Panel {
    val context = LocalContext.current
    PanelTitle(stringResource(R.string.setup_title))
    Body(stringResource(R.string.setup_body))
    Button(
        onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Sun, contentColor = Color.Black),
    ) {
        Text(stringResource(R.string.setup_open), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(4.dp))
    Body(stringResource(R.string.setup_blocked))
    LineButton(stringResource(R.string.setup_app_info)) {
        val app = Uri.fromParts("package", context.packageName, null)
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
    }
}

@Composable
private fun TestPanel() = Panel {
    val context = LocalContext.current
    PanelTitle(stringResource(R.string.test_title))
    Body(stringResource(R.string.test_body))
    LineButton(stringResource(R.string.test_start)) {
        context.startActivity(Intent(context, TestActivity::class.java))
    }
    Body(stringResource(R.string.test_note))
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .background(Card, shape)
            .border(1.dp, Line, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun PanelTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Color.White)

@Composable
private fun Body(text: String) = Text(text, fontSize = 15.sp, lineHeight = 22.sp, color = Quiet)

@Composable
private fun LineButton(text: String, onClick: () -> Unit) = OutlinedButton(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().height(52.dp),
    border = BorderStroke(1.dp, Color.White),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
}
