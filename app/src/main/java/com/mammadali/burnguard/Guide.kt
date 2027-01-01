package com.mammadali.burnguard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private class Page(val title: Int, val body: Int, val bars: Float, val still: Float, val mask: Mask)

private val pages = listOf(
    Page(R.string.guide1_title, R.string.guide1_body, 1f, 1f, Mask.None),
    Page(R.string.guide2_title, R.string.guide2_body, 0.1f, 0.2f, Mask.Strong),
    Page(R.string.guide3_title, R.string.guide3_body, 0.3f, 1f, Mask.Light),
)

@Composable
fun Guide(onDone: () -> Unit) {
    val pager = rememberPagerState { pages.size + 1 }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.size
    val go = { page: Int -> scope.launch { pager.animateScrollToPage(page) } }

    BackHandler(pager.currentPage > 0) { go(pager.currentPage - 1) }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 20.dp) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                if (page < pages.size) pages[page].let {
                    PhoneHero(it.bars, it.still, it.mask, Modifier.fillMaxWidth().height(340.dp), turns = false)
                    GuideText(it.title, it.body)
                } else {
                    PhoneHero(
                        if (GuardState.running) 0.1f else 1f, if (GuardState.running) 0.2f else 1f,
                        if (GuardState.running) Mask.Strong else Mask.None, Modifier.padding(top = 34.dp).fillMaxWidth().height(220.dp), turns = false,
                    )
                    if (GuardState.running) GuideText(R.string.guide_ready_title, R.string.guide_ready_body)
                    else SetupCard()
                }
            }
        }
        Row(Modifier.padding(vertical = 18.dp), Arrangement.spacedBy(8.dp)) {
            repeat(pages.size + 1) {
                val here = it == pager.currentPage
                Box(Modifier.width(if (here) 24.dp else 8.dp).height(8.dp).background(if (here) Sun else GlassLine, CircleShape))
            }
        }
        if (last && !GuardState.running) LineButton(stringResource(R.string.later), onDone)
        else SunButton(stringResource(if (last) R.string.start else R.string.next)) {
            if (last) onDone() else go(pager.currentPage + 1)
        }
        TextButton(onDone, Modifier.height(48.dp)) {
            if (!last) Text(stringResource(R.string.skip), fontSize = 15.sp, color = Mid)
        }
    }
}

@Composable
private fun GuideText(title: Int, body: Int) {
    Text(
        stringResource(title), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold,
        color = Sun, textAlign = TextAlign.Center,
    )
    Text(
        stringResource(body), Modifier.padding(horizontal = 8.dp), fontSize = 16.sp, lineHeight = 24.sp,
        color = Color.White, textAlign = TextAlign.Center,
    )
}
