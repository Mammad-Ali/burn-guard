package com.mammadali.burnguard

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SOURCE = "https://github.com/Mammad-Ali/burn-guard"

private enum class MorePage { List, Wallpapers, Savers, Always, About }

@Composable
fun MoreTab(prefs: Prefs, bottomSpace: Dp, onGuide: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(MorePage.List) }
    val back = { page = MorePage.List }
    BackHandler(page != MorePage.List, back)
    // every page starts at its top
    key(page) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = bottomSpace),
            Arrangement.spacedBy(12.dp),
        ) {
            when (page) {
                MorePage.List -> Extras(prefs, onGuide) { page = it }
                MorePage.Wallpapers -> { PageTitle(R.string.wallpaper_title, back); WallpaperPage(prefs) }
                MorePage.Savers -> { PageTitle(R.string.clock_title, back); SaverPage(prefs) }
                MorePage.Always -> { PageTitle(R.string.always_title, back); AlwaysPage(prefs) }
                MorePage.About -> { PageTitle(R.string.about, back); About() }
            }
        }
    }
}

@Composable
private fun Extras(prefs: Prefs, onGuide: () -> Unit, onPage: (MorePage) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var weekly by remember { mutableStateOf(prefs.weeklySummary && Notices.allowed(context)) }
    val askNotices = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        weekly = yes
        prefs.weeklySummary = yes
    }
    var daily by remember { mutableStateOf(prefs.checkUpdates) }
    var answer by remember { mutableStateOf<Int?>(null) }

    Header(stringResource(R.string.more), stringResource(R.string.more_sub))
    UpdateCard()

    PageCard(R.string.wallpaper_title, stringResource(R.string.five_now, stringResource(prefs.wallpaper.title))) { onPage(MorePage.Wallpapers) }
    PageCard(R.string.clock_title, stringResource(R.string.five_now, stringResource(prefs.saver.title))) { onPage(MorePage.Savers) }
    PageCard(
        R.string.always_title,
        if (prefs.alwaysOn) stringResource(R.string.five_now, stringResource(prefs.always.title)) else stringResource(R.string.off),
    ) { onPage(MorePage.Always) }
    GlassCard(Modifier.fillMaxWidth()) {
        Title(stringResource(R.string.widget_title))
        Body(stringResource(R.string.widget_body))
        LineButton(stringResource(R.string.widget_add)) {
            AppWidgetManager.getInstance(context)
                .requestPinAppWidget(ComponentName(context, GuardWidget::class.java), null, null)
        }
    }
    SwitchCard(stringResource(R.string.weekly_title), stringResource(R.string.weekly_body), weekly) { on ->
        if (on && !Notices.allowed(context) && Build.VERSION.SDK_INT >= 33) {
            askNotices.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            weekly = on
            prefs.weeklySummary = on
        }
    }
    SwitchCard(stringResource(R.string.updates_title), stringResource(R.string.updates_body), daily) {
        daily = it
        prefs.checkUpdates = it
    }
    LineButton(stringResource(answer ?: R.string.updates_check)) {
        answer = R.string.updates_checking
        scope.launch {
            val reached = withContext(Dispatchers.IO) { Updater.check(context.applicationContext) }
            answer = when {
                !reached -> R.string.updates_offline
                Updater.available == null -> R.string.updates_none
                else -> R.string.updates_found
            }
        }
    }
    LineButton(stringResource(R.string.about)) { onPage(MorePage.About) }
    LineButton(stringResource(R.string.guide_again), onGuide)
}

@Composable
private fun PageTitle(title: Int, onBack: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = Color.White)
    }
    Text(stringResource(title), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = Sun)
}

@Composable
private fun PageCard(title: Int, body: String, onClick: () -> Unit) = GlassCard(Modifier.fillMaxWidth(), onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Title(stringResource(title))
            Body(body)
        }
        Icon(painterResource(R.drawable.ic_back), null, Modifier.size(20.dp).rotate(180f), tint = Mid)
    }
}

@Composable
private fun About() {
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_phone), null, Modifier.size(84.dp).clip(CircleShape).background(Color.Black))
            Column(Modifier.padding(start = 14.dp)) {
                Title(stringResource(R.string.app_name))
                Body(stringResource(R.string.version, Updater.version(context)))
                Body(stringResource(R.string.author))
            }
        }
        Body(stringResource(R.string.about_why))
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Title(stringResource(R.string.solves_title))
        listOf(R.string.solves_1, R.string.solves_2, R.string.solves_3, R.string.solves_4, R.string.solves_5).forEach {
            Row {
                Box(Modifier.padding(top = 7.dp, end = 11.dp).size(7.dp).background(Sun, CircleShape))
                Body(stringResource(it))
            }
        }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Title(stringResource(R.string.limits_title))
        Body(stringResource(R.string.limits_body))
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Title(stringResource(R.string.privacy_title))
        Body(stringResource(R.string.privacy_body))
    }
    LineButton(stringResource(R.string.source)) { context.open(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE))) }
}
