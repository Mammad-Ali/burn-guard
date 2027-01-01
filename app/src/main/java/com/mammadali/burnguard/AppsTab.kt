package com.mammadali.burnguard

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class App(val id: String, val name: String, val icon: ImageBitmap)

private fun loadApps(context: Context): List<App> {
    val pm = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcher, 0)
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            App(
                it.activityInfo.packageName,
                it.activityInfo.applicationInfo.loadLabel(pm).toString(),
                it.activityInfo.applicationInfo.loadIcon(pm).toBitmap(112, 112).asImageBitmap(),
            )
        }
}

// "" is the page for all other apps, null is the list
@Composable
fun AppsTab(prefs: Prefs, bottomSpace: Dp) {
    val context = LocalContext.current
    val apps by produceState<List<App>?>(null) { value = withContext(Dispatchers.IO) { loadApps(context) } }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val id = open

    BackHandler(id != null) { open = null }
    if (id == null) AppList(prefs, apps, bottomSpace) { open = it }
    else AppPage(prefs, id, apps?.find { it.id == id }, bottomSpace) { open = null }
}

@Composable
private fun AppList(prefs: Prefs, apps: List<App>?, bottomSpace: Dp, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var search by rememberSaveable { mutableStateOf("") }
    val custom = remember { prefs.custom }
    val used = remember(GuardState.statsVersion) {
        Stats.week(context).flatMap { it.second.entries }
            .groupBy({ it.key }, { it.value })
            .mapValues { (_, days) -> days.fold(Saved()) { a, b -> a + b } }
    }
    // apps with their own rules first, then the ones you use most
    val shown = remember(apps, search, used) {
        apps.orEmpty()
            .filter { it.name.contains(search.trim(), ignoreCase = true) }
            .sortedWith(
                compareByDescending<App> { it.id in custom }
                    .thenByDescending { used[it.id]?.seconds ?: 0f }
                    .thenBy { it.name.lowercase() }
            )
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomSpace),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Header(stringResource(R.string.apps), stringResource(R.string.apps_sub)) }
        item {
            GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp), padding = 15.dp) {
                BasicTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = Hi, fontSize = 16.sp),
                    singleLine = true,
                    cursorBrush = SolidColor(Sun),
                    decorationBox = { field ->
                        if (search.isEmpty()) Text(stringResource(R.string.search), fontSize = 16.sp, color = Low)
                        field()
                    },
                )
            }
        }
        if (search.isBlank()) item {
            AppRow(null, stringResource(R.string.others), null, prefs.others) { onOpen("") }
        }
        if (apps == null) item { Body(stringResource(R.string.loading), Modifier.padding(12.dp)) }
        items(shown, key = { it.id }) { app ->
            val saved = used[app.id]?.takeIf { it.seconds >= 60f }?.percent?.roundToInt()
            AppRow(app.icon, app.name, saved, custom[app.id]) { onOpen(app.id) }
        }
    }
}

@Composable
private fun AppRow(icon: ImageBitmap?, name: String, saved: Int?, rules: Rules?, onClick: () -> Unit) =
    GlassCard(Modifier.fillMaxWidth(), onClick, padding = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Image(icon, null, Modifier.size(38.dp))
            else Icon(painterResource(R.drawable.ic_apps), null, Modifier.size(38.dp).padding(7.dp), tint = Sun)
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 16.sp, color = Hi, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (saved != null) Body(stringResource(R.string.light_app, saved))
            }
            Text(
                if (rules == null) stringResource(R.string.same) else levelName(rules.level),
                fontSize = 15.sp,
                fontWeight = if (rules == null) FontWeight.Normal else FontWeight.SemiBold,
                color = when (rules?.level) {
                    Level.Strong -> Sun
                    Level.Light -> Hi
                    else -> Low
                },
            )
        }
    }

@Composable
private fun AppPage(prefs: Prefs, id: String, app: App?, bottomSpace: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val isOthers = id.isEmpty()
    var own by remember { mutableStateOf(isOthers || id in prefs.custom) }
    var rules by remember { mutableStateOf(if (isOthers) prefs.others else prefs.rulesFor(id)) }
    val change = { new: Rules ->
        rules = new
        own = true
        if (isOthers) prefs.others = new else prefs.setRules(id, new)
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = bottomSpace),
        Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = Color.White)
            }
            if (app != null) Image(app.icon, null, Modifier.padding(horizontal = 8.dp).size(40.dp))
            Text(
                if (isOthers) stringResource(R.string.others) else app?.name ?: id,
                Modifier.padding(start = 4.dp),
                fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, color = Sun,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (!isOthers) Body(stringResource(if (own) R.string.own_rules else R.string.same_rules))

        LevelPills(rules.level) { change(rules.copy(level = it)) }
        if (rules.level != Level.Off) {
            SwitchCard(stringResource(R.string.bars), stringResource(R.string.bars_body), rules.bars) {
                change(rules.copy(bars = it))
            }
            SwitchCard(stringResource(R.string.mask), stringResource(R.string.mask_body), rules.mask) {
                change(rules.copy(mask = it))
            }
            SwitchCard(stringResource(R.string.still), stringResource(R.string.still_body), rules.still) {
                change(rules.copy(still = it))
            }
            SwitchCard(stringResource(R.string.full_pause), stringResource(R.string.full_body), rules.pauseFullScreen) {
                change(rules.copy(pauseFullScreen = it))
            }
        }

        if (!isOthers) {
            val days = remember(GuardState.statsVersion) { Stats.week(context).map { it.second[id] ?: Saved() } }
            val week = days.fold(Saved()) { a, b -> a + b }
            GlassCard(Modifier.fillMaxWidth()) {
                Body(stringResource(R.string.light_title))
                Title(
                    if (week.seconds < 60f) stringResource(R.string.light_none)
                    else stringResource(R.string.light_days, days.last().percent.roundToInt(), week.percent.roundToInt())
                )
            }
            if (own) LineButton(stringResource(R.string.reset)) {
                prefs.setRules(id, null)
                rules = prefs.others
                own = false
            }
        }
    }
}
