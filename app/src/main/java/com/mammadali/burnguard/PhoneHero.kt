package com.mammadali.burnguard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val HALF_W = 0.48f
private const val HALF_H = 1f
private const val HALF_T = 0.055f

private class P3(val x: Float, val y: Float)

// turns a point of the phone into a point on the canvas
private class Turn(yaw: Float, pitch: Float, val scale: Float, val center: Offset) {
    private val cy = cos(yaw)
    private val sy = sin(yaw)
    private val cx = cos(pitch)
    private val sx = sin(pitch)

    fun at(x: Float, y: Float, z: Float): Offset {
        val x1 = x * cy + z * sy
        val z1 = -x * sy + z * cy
        val y1 = y * cx - z1 * sx
        val z2 = y * sx + z1 * cx
        val k = 5f / (5f - z2)
        return Offset(center.x + x1 * k * scale, center.y + y1 * k * scale)
    }

    // how much an edge facing (nx, ny) catches the lamp at the top left
    fun light(nx: Float, ny: Float): Float {
        val x = nx * cy
        val y = ny * cx + nx * sy * sx
        return (-0.55f * x - 0.75f * y).coerceIn(0f, 1f)
    }
}

private fun roundedOutline(halfW: Float, halfH: Float, r: Float): List<P3> {
    val corners = listOf(
        P3(halfW - r, -halfH + r) to -90,
        P3(halfW - r, halfH - r) to 0,
        P3(-halfW + r, halfH - r) to 90,
        P3(-halfW + r, -halfH + r) to 180,
    )
    return corners.flatMap { (c, from) ->
        (0..10).map {
            val a = (from + it * 9) * PI.toFloat() / 180f
            P3(c.x + r * cos(a), c.y + r * sin(a))
        }
    }
}

private fun Turn.path(points: List<P3>, z: Float) = Path().apply {
    points.forEachIndexed { i, p ->
        val o = at(p.x, p.y, z)
        if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
    }
    close()
}

private fun Turn.rect(l: Float, t: Float, r: Float, b: Float, round: Float = 0f): Path {
    val halfW = (r - l) / 2
    val halfH = (b - t) / 2
    val points = roundedOutline(halfW, halfH, round).map { P3(it.x + l + halfW, it.y + t + halfH) }
    return path(points, HALF_T)
}

// a phone that never stands still. the two bars glow by how much light they give off
@Composable
fun PhoneHero(light: Float, modifier: Modifier = Modifier) {
    val sway = rememberInfiniteTransition(label = "sway")
    val t by sway.animateFloat(
        initialValue = 0f,
        targetValue = 2 * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "t",
    )
    val body = remember { roundedOutline(HALF_W, HALF_H, 0.13f) }
    val screen = remember { roundedOutline(HALF_W - 0.03f, HALF_H - 0.03f, 0.105f) }

    Canvas(modifier) {
        val turn = Turn(
            yaw = 0.5f + 0.16f * sin(t),
            pitch = -0.24f + 0.07f * cos(t),
            scale = size.height * 0.4f,
            center = Offset(size.width / 2, size.height * 0.48f),
        )
        floorGlow(light)
        sides(turn, body)
        face(turn, body, screen)
        bars(turn, screen, light)
    }
}

private fun DrawScope.floorGlow(light: Float) {
    val w = size.height * 0.85f
    val c = Offset(size.width / 2, size.height * 0.5f)
    drawCircle(
        Brush.radialGradient(
            listOf(Sun.copy(alpha = 0.05f + 0.17f * light), Color.Transparent),
            center = c,
            radius = w * 0.62f,
        ),
        radius = w * 0.62f,
        center = c,
    )
}

private fun DrawScope.sides(turn: Turn, body: List<P3>) {
    body.indices.forEach { i ->
        val a = body[i]
        val b = body[(i + 1) % body.size]
        val p = listOf(
            turn.at(a.x, a.y, HALF_T), turn.at(b.x, b.y, HALF_T),
            turn.at(b.x, b.y, -HALF_T), turn.at(a.x, a.y, -HALF_T),
        )
        val cross = (p[1].x - p[0].x) * (p[2].y - p[0].y) - (p[1].y - p[0].y) * (p[2].x - p[0].x)
        if (cross > 0) return@forEach

        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy).coerceAtLeast(0.0001f)
        val shade = lerp(Color(0xFF2B2B2B), Color(0xFFD9D9D9), turn.light(dy / len, -dx / len))
        val quad = Path().apply {
            moveTo(p[0].x, p[0].y)
            p.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(quad, shade)
        // hides the hairline between neighbours
        drawPath(quad, shade, style = Stroke(1f))
    }
}

private fun DrawScope.face(turn: Turn, body: List<P3>, screen: List<P3>) {
    val front = turn.path(body, HALF_T)
    val topLeft = turn.at(-HALF_W, -HALF_H, HALF_T)
    val bottomRight = turn.at(HALF_W, HALF_H, HALF_T)
    drawPath(front, Color(0xFF0B0B0B))
    drawPath(
        front,
        Brush.linearGradient(
            listOf(Color(0xFFBDBDBD), Color(0xFF3A3A3A), Color(0xFF6E6E6E)),
            topLeft, bottomRight,
        ),
        style = Stroke(size.height * 0.004f),
    )

    val glass = turn.path(screen, HALF_T)
    drawPath(glass, Brush.linearGradient(listOf(Color(0xFF1C1C1C), Color(0xFF050505)), topLeft, bottomRight))

    clipPath(glass) {
        // a quiet feed in the middle of the screen
        drawPath(turn.rect(-0.37f, -0.72f, 0.37f, 0.12f, 0.05f), Color(0xFF232323))
        drawPath(turn.rect(-0.37f, 0.2f, 0.14f, 0.25f, 0.02f), Color(0xFF3A3A3A))
        drawPath(turn.rect(-0.37f, 0.31f, 0.3f, 0.36f, 0.02f), Color(0xFF2A2A2A))
        drawPath(turn.rect(-0.37f, 0.46f, 0.37f, 0.95f, 0.05f), Color(0xFF1D1D1D))

        val shine = Path().apply {
            listOf(P3(-0.5f, -1f), P3(0.16f, -1f), P3(-0.34f, 1f), P3(-0.5f, 1f)).forEachIndexed { i, p ->
                val o = turn.at(p.x, p.y, HALF_T)
                if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
            }
            close()
        }
        drawPath(shine, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.02f)), topLeft, bottomRight))
    }
}

private fun DrawScope.bars(turn: Turn, screen: List<P3>, light: Float) {
    val glass = turn.path(screen, HALF_T)
    val hot = lerp(Color(0xFF2E2710), Sun, light)
    val ink = lerp(Color(0xFF8A7A45), Color.Black, light)

    // light that spills out around each bar
    listOf(-0.91f, 0.91f).forEach { y ->
        val c = turn.at(0f, y, HALF_T)
        val r = size.height * 0.24f
        drawCircle(
            Brush.radialGradient(listOf(Sun.copy(alpha = 0.34f * light), Color.Transparent), c, r),
            r, c,
        )
    }

    clipPath(glass) {
        drawPath(turn.rect(-0.5f, -1f, 0.5f, -0.84f), hot)
        drawPath(turn.rect(-0.5f, 0.84f, 0.5f, 1f), hot)

        // clock, signal, battery
        drawPath(turn.rect(-0.35f, -0.93f, -0.2f, -0.89f, 0.015f), ink)
        drawPath(turn.rect(0.14f, -0.93f, 0.2f, -0.89f, 0.012f), ink)
        drawPath(turn.rect(0.24f, -0.935f, 0.35f, -0.885f, 0.015f), ink)
        drawCircle(Color.Black, size.height * 0.008f, turn.at(0f, -0.91f, HALF_T))

        // recents, home, back
        listOf(-0.28f, -0.25f, -0.22f).forEach {
            drawPath(turn.rect(it - 0.007f, 0.89f, it + 0.007f, 0.945f, 0.004f), ink)
        }
        drawPath(turn.rect(-0.035f, 0.885f, 0.035f, 0.95f, 0.02f), ink)
        val back = listOf(turn.at(0.27f, 0.888f, HALF_T), turn.at(0.235f, 0.917f, HALF_T), turn.at(0.27f, 0.946f, HALF_T))
        drawPath(
            Path().apply {
                moveTo(back[0].x, back[0].y)
                lineTo(back[1].x, back[1].y)
                lineTo(back[2].x, back[2].y)
            },
            ink,
            style = Stroke(size.height * 0.006f),
        )
    }
}
