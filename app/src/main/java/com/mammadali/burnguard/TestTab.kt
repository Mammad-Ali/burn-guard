package com.mammadali.burnguard

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun TestTab(bottom: Modifier) {
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).then(bottom), Arrangement.spacedBy(12.dp)) {
        Header(stringResource(R.string.test), stringResource(R.string.test_sub))
        GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Title(stringResource(R.string.test_title))
            Body(stringResource(R.string.test_body))
            Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                testColors.forEach {
                    Box(Modifier.weight(1f).height(56.dp).background(it, RoundedCornerShape(12.dp)))
                }
            }
            SunButton(stringResource(R.string.test_start)) {
                context.startActivity(Intent(context, TestActivity::class.java))
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Title(stringResource(R.string.found_title))
            Body(stringResource(R.string.found_body))
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Title(stringResource(R.string.limits_title))
            Body(stringResource(R.string.limits_body))
        }
    }
}
