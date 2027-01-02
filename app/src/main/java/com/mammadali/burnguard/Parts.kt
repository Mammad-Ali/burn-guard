package com.mammadali.burnguard

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Header(title: String, sub: String) = Column(Modifier.fillMaxWidth()) {
    Text(title, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, color = Sun)
    Text(sub, fontSize = 16.sp, lineHeight = 22.sp, color = Hi)
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Glass.copy(alpha = 0.88f))
            .border(1.dp, GlassLine, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = Hi)

@Composable
fun Body(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 14.sp, lineHeight = 20.sp, color = Mid)

@Composable
fun GuardSwitch(on: Boolean, onChange: (Boolean) -> Unit) = Switch(
    checked = on,
    onCheckedChange = onChange,
    colors = SwitchDefaults.colors(
        checkedTrackColor = Sun,
        checkedThumbColor = Color.Black,
        uncheckedTrackColor = Color.Black,
        uncheckedThumbColor = Low,
        uncheckedBorderColor = Low,
    ),
)

@Composable
fun SwitchCard(title: String, body: String, on: Boolean, onChange: (Boolean) -> Unit) =
    GlassCard(Modifier.fillMaxWidth(), onClick = { onChange(!on) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp), Arrangement.spacedBy(2.dp)) {
                Title(title)
                Body(body)
            }
            GuardSwitch(on, onChange)
        }
    }

// a switch with more settings under it when it is on
@Composable
fun SettingsCard(
    title: String, body: String, on: Boolean, onChange: (Boolean) -> Unit, content: @Composable ColumnScope.() -> Unit,
) = GlassCard(Modifier.fillMaxWidth()) {
    Row(Modifier.clickable { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp), Arrangement.spacedBy(2.dp)) {
            Title(title)
            Body(body)
        }
        GuardSwitch(on, onChange)
    }
    if (on) {
        Spacer(Modifier.height(2.dp))
        content()
    }
}

@Composable
fun Words(text: String, color: Color) =
    Text(text, fontSize = 14.sp, maxLines = 1, fontWeight = FontWeight.SemiBold, color = color)

// a white pill that slides under the chosen word
@Composable
fun <T> Pills(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    label: @Composable (T, Color) -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(Glass.copy(alpha = 0.96f))
            .border(1.dp, GlassLine, shape)
            .padding(5.dp),
    ) {
        val each = maxWidth / options.size
        val x by animateDpAsState(
            each * options.indexOf(selected).coerceAtLeast(0),
            spring(dampingRatio = 0.72f, stiffness = 420f), label = "pill",
        )
        Box(
            Modifier
                .offset(x = x)
                .width(each)
                .fillMaxHeight()
                .background(Color.White, RoundedCornerShape(17.dp)),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEach { option ->
                val chosen = option == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { this.selected = chosen }
                        .clickable(
                            remember { MutableInteractionSource() }, indication = null, role = Role.Tab,
                        ) { onSelect(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    label(option, if (chosen) Color.Black else Mid)
                }
            }
        }
    }
}

@Composable
fun SunButton(text: String, onClick: () -> Unit) = Button(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().height(52.dp),
    colors = ButtonDefaults.buttonColors(containerColor = Sun, contentColor = Color.Black),
) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun LineButton(text: String, onClick: () -> Unit) = OutlinedButton(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().height(52.dp),
    border = BorderStroke(1.dp, Color.White),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}
