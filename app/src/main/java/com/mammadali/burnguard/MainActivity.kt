package com.mammadali.burnguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class Tab(val title: Int, val icon: Int) {
    Guard(R.string.guard, R.drawable.ic_guard),
    Apps(R.string.apps, R.drawable.ic_apps),
    Test(R.string.test, R.drawable.ic_test),
    More(R.string.more, R.drawable.ic_more),
}

// room under every page for the floating tabs
private val TABS_SPACE = 92.dp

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
    var tab by rememberSaveable { mutableStateOf(Tab.Guard) }
    var guide by rememberSaveable { mutableStateOf(!prefs.seenGuide) }
    // the app whose rules are open, "" is all other apps
    var openApp by rememberSaveable { mutableStateOf<String?>(null) }
    UpdateCheck(prefs)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Stars(Modifier.fillMaxSize())
        if (guide) {
            Guide { guide = false; prefs.seenGuide = true }
            return@Box
        }
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 20.dp),
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(320)) { it / 5 * way } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(320)) { -it / 5 * way } + fadeOut(tween(160)))
                },
                label = "tab",
            ) {
                when (it) {
                    Tab.Guard -> GuardTab(prefs, Modifier.padding(top = 12.dp, bottom = TABS_SPACE)) {
                        openApp = ""
                        tab = Tab.Apps
                    }
                    Tab.Apps -> AppsTab(prefs, TABS_SPACE, openApp) { id -> openApp = id }
                    Tab.Test -> TestTab(Modifier.padding(top = 12.dp, bottom = TABS_SPACE))
                    Tab.More -> MoreTab(prefs, TABS_SPACE) { guide = true }
                }
            }
        }
        // the page fades out under the tabs
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).height(96.dp)
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.75f to Color.Black)),
        )
        Pills(
            options = Tab.entries,
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .widthIn(max = 520.dp),
            height = 62.dp,
        ) { option, color ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(option.icon), null, Modifier.size(19.dp), tint = color)
                Spacer(Modifier.width(5.dp))
                Text(stringResource(option.title), fontSize = 14.sp, maxLines = 1, fontWeight = FontWeight.SemiBold, color = color)
            }
        }
    }
}
