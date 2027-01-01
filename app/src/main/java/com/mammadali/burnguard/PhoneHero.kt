package com.mammadali.burnguard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

private const val HALF_W = 0.48f
private const val HALF_H = 1f
private const val HALF_T = 0.05f
private const val TURN = 2 * PI.toFloat()

private class P2(val x: Float, val y: Float)

// turns a point of the phone into a point on the canvas
private class Turn(yaw: Float, pitch: Float, val scale: Float, val center: Offset) {
    private val cy = cos(yaw)
    private val sy = sin(yaw)
    private val cx = cos(pitch)
    private val sx = sin(pitch)

    val showsFront = cy * cx > 0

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

private fun outline(halfW: Float, halfH: Float, r: Float): List<P2> {
    val corners = listOf(
        P2(halfW - r, -halfH + r) to -90,
        P2(halfW - r, halfH - r) to 0,
        P2(-halfW + r, halfH - r) to 90,
        P2(-halfW + r, -halfH + r) to 180,
    )
    return corners.flatMap { (c, from) ->
        (0..10).map {
            val a = (from + it * 9) * PI.toFloat() / 180f
            P2(c.x + r * cos(a), c.y + r * sin(a))
        }
    }
}

private fun shape(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}

private fun Turn.path(points: List<P2>, z: Float) = shape(points.map { at(it.x, it.y, z) })

private fun Turn.rect(l: Float, t: Float, r: Float, b: Float, round: Float = 0f, z: Float = HALF_T): Path {
    val halfW = (r - l) / 2
    val halfH = (b - t) / 2
    return path(outline(halfW, halfH, round).map { P2(it.x + l + halfW, it.y + t + halfH) }, z)
}

private fun Turn.circle(x: Float, y: Float, r: Float, z: Float) =
    path((0 until 28).map { P2(x + r * cos(it * TURN / 28), y + r * sin(it * TURN / 28)) }, z)

// a phone that never stands still, and turns with a finger.
// bars and still are how much light those parts give off, from 0 to 1
@Composable
fun PhoneHero(bars: Float, still: Float, mask: Mask, modifier: Modifier = Modifier) {
    val sway = rememberInfiniteTransition(label = "sway")
    val t by sway.animateFloat(
        initialValue = 0f,
        targetValue = TURN,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "t",
    )
    val spin = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val body = remember { outline(HALF_W, HALF_H, 0.13f) }
    val screen = remember { outline(HALF_W - 0.03f, HALF_H - 0.03f, 0.105f) }

    Canvas(
        modifier.pointerInput(Unit) {
            fun settle() = scope.launch {
                // back to the front, the short way round
                val home = (spin.value / TURN).roundToInt() * TURN
                spin.animateTo(home, spring(dampingRatio = 0.55f, stiffness = 40f))
                spin.snapTo(0f)
            }
            detectHorizontalDragGestures(onDragEnd = { settle() }, onDragCancel = { settle() }) { change, dx ->
                change.consume()
                scope.launch { spin.snapTo(spin.value + dx * 0.009f) }
            }
        },
    ) {
        val turn = Turn(
            yaw = 0.48f + 0.16f * sin(t) + spin.value,
            pitch = -0.22f + 0.07f * cos(t),
            scale = size.height * 0.41f,
            center = Offset(size.width / 2, size.height * 0.5f),
        )
        glow(bars)
        sides(turn, body)
        keys(turn)
        if (turn.showsFront) {
            front(turn, body, screen)
            screenLights(turn, screen, bars, still)
            maskDots(turn, screen, mask, (t / TURN * 14).toInt())
            shine(turn, screen)
        } else back(turn, body)
    }
}

private fun DrawScope.glow(light: Float) {
    val r = size.height * 0.56f
    drawCircle(
        Brush.radialGradient(listOf(Sun.copy(alpha = 0.04f + 0.16f * light), Color.Transparent), center, r),
        r, center,
    )
}

private fun facesAway(p: List<Offset>) =
    (p[1].x - p[0].x) * (p[2].y - p[0].y) - (p[1].y - p[0].y) * (p[2].x - p[0].x) > 0

private fun DrawScope.sides(turn: Turn, body: List<P2>) {
    body.indices.forEach { i ->
        val a = body[i]
        val b = body[(i + 1) % body.size]
        val p = listOf(
            turn.at(a.x, a.y, HALF_T), turn.at(b.x, b.y, HALF_T),
            turn.at(b.x, b.y, -HALF_T), turn.at(a.x, a.y, -HALF_T),
        )
        if (facesAway(p)) return@forEach
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy).coerceAtLeast(0.0001f)
        val shade = lerp(Color(0xFF2B2B2B), Color(0xFFE6E6E6), turn.light(dy / len, -dx / len))
        val quad = shape(p)
        drawPath(quad, shade)
        // hides the hairline between neighbours
        drawPath(quad, shade, style = Stroke(1f))
    }
}

// volume and power on the right side
private fun DrawScope.keys(turn: Turn) {
    val x = HALF_W + 0.006f
    for ((top, bottom) in listOf(-0.56f to -0.3f, -0.2f to -0.04f)) {
        val p = listOf(
            turn.at(x, top, 0.02f), turn.at(x, bottom, 0.02f),
            turn.at(x, bottom, -0.02f), turn.at(x, top, -0.02f),
        )
        if (!facesAway(p)) drawPath(shape(p), Color(0xFF8A8A8A))
    }
}

private fun DrawScope.front(turn: Turn, body: List<P2>, screen: List<P2>) {
    val topLeft = turn.at(-HALF_W, -HALF_H, HALF_T)
    val bottomRight = turn.at(HALF_W, HALF_H, HALF_T)
    val face = turn.path(body, HALF_T)
    drawPath(face, Color(0xFF0B0B0B))
    drawPath(
        face,
        Brush.linearGradient(listOf(Color(0xFFD0D0D0), Color(0xFF3A3A3A), Color(0xFF7A7A7A)), topLeft, bottomRight),
        style = Stroke(size.height * 0.004f),
    )
    val glass = turn.path(screen, HALF_T)
    drawPath(glass, Brush.linearGradient(listOf(Color(0xFF202020), Color(0xFF070707)), topLeft, bottomRight))

    // a video with its title, like the apps that burn in first
    clipPath(glass) {
        val play = listOf(turn.at(-0.1f, -0.26f, HALF_T), turn.at(0.06f, -0.16f, HALF_T), turn.at(-0.1f, -0.06f, HALF_T))
        drawPath(shape(play), Color(0xFF3C3C3C))
        drawPath(turn.rect(-0.38f, 0.56f, -0.02f, 0.61f, 0.024f), Color(0xFF4A4A4A))
        drawPath(turn.rect(-0.38f, 0.66f, 0.12f, 0.7f, 0.02f), Color(0xFF333333))
        drawPath(turn.rect(-0.38f, 0.77f, 0.38f, 0.782f, 0.006f), Color(0xFF2C2C2C))
        drawPath(turn.rect(-0.38f, 0.77f, -0.1f, 0.782f, 0.006f), Color(0xFF8A8A8A))
    }
}

private fun DrawScope.screenLights(turn: Turn, screen: List<P2>, bars: Float, still: Float) {
    fun spill(x: Float, y: Float, light: Float, r: Float) {
        val c = turn.at(x, y, HALF_T)
        drawCircle(Brush.radialGradient(listOf(Sun.copy(alpha = 0.36f * light), Color.Transparent), c, r), r, c)
    }

    val hot = lerp(Color(0xFF2E2710), Sun, bars)
    val ink = lerp(Color(0xFF9A8747), Color.Black, bars)
    spill(0f, -0.91f, bars, size.height * 0.24f)
    spill(0f, 0.91f, bars, size.height * 0.24f)

    clipPath(turn.path(screen, HALF_T)) {
        // soft edges, the same fade as on the real bars
        val top = turn.at(0f, -0.97f, HALF_T)
        val topEnd = turn.at(0f, -0.76f, HALF_T)
        val bottom = turn.at(0f, 0.97f, HALF_T)
        val bottomEnd = turn.at(0f, 0.8f, HALF_T)
        val fade = arrayOf(0f to hot, 0.6f to hot, 1f to hot.copy(alpha = 0f))
        drawPath(turn.rect(-0.5f, -1f, 0.5f, -0.76f), Brush.linearGradient(*fade, start = top, end = topEnd))
        drawPath(turn.rect(-0.5f, 0.8f, 0.5f, 1f), Brush.linearGradient(*fade, start = bottom, end = bottomEnd))

        // clock, signal, battery
        drawPath(turn.rect(-0.35f, -0.935f, -0.2f, -0.895f, 0.018f), ink)
        drawPath(turn.rect(0.14f, -0.935f, 0.2f, -0.895f, 0.015f), ink)
        drawPath(turn.rect(0.24f, -0.94f, 0.35f, -0.89f, 0.018f), ink)
        drawPath(turn.circle(0f, -0.915f, 0.03f, HALF_T), Color.Black)

        // recents, home, back
        listOf(-0.28f, -0.25f, -0.22f).forEach {
            drawPath(turn.rect(it - 0.007f, 0.888f, it + 0.007f, 0.942f, 0.005f), ink)
        }
        drawPath(turn.rect(-0.035f, 0.882f, 0.035f, 0.948f, 0.02f), ink)
        val arrow = Path().apply {
            val p = listOf(turn.at(0.27f, 0.886f, HALF_T), turn.at(0.235f, 0.915f, HALF_T), turn.at(0.27f, 0.944f, HALF_T))
            moveTo(p[0].x, p[0].y)
            lineTo(p[1].x, p[1].y)
            lineTo(p[2].x, p[2].y)
        }
        drawPath(arrow, ink, style = Stroke(size.height * 0.006f))

        // like, comment, share: bright and always in the same place
        listOf(0.12f, 0.3f, 0.48f).forEach { y ->
            spill(0.33f, y, still * 0.8f, size.height * 0.06f)
            drawPath(turn.circle(0.33f, y, 0.05f, HALF_T), lerp(Color(0xFF3A3115), Sun, still))
        }
    }
}

private fun DrawScope.maskDots(turn: Turn, screen: List<P2>, mask: Mask, step: Int) {
    if (mask == Mask.None) return
    val off = mask.at(step)
    val dots = buildList {
        for (row in 0 until 72) for (col in 0 until 36) {
            if (Dot(col % Mask.SIZE, row % Mask.SIZE) in off) {
                add(turn.at(-0.45f + (col + 0.5f) * 0.025f, -0.97f + (row + 0.5f) * 0.027f, HALF_T))
            }
        }
    }
    clipPath(turn.path(screen, HALF_T)) {
        drawPoints(dots, PointMode.Points, Color.Black.copy(alpha = 0.6f), size.height * 0.0065f, StrokeCap.Round)
    }
}

private fun DrawScope.shine(turn: Turn, screen: List<P2>) = clipPath(turn.path(screen, HALF_T)) {
    val band = listOf(P2(-0.5f, -1f), P2(0.16f, -1f), P2(-0.34f, 1f), P2(-0.5f, 1f))
    drawPath(
        turn.path(band, HALF_T),
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.02f)),
            turn.at(-HALF_W, -HALF_H, HALF_T), turn.at(HALF_W, HALF_H, HALF_T),
        ),
    )
}

private fun DrawScope.back(turn: Turn, body: List<P2>) {
    val a = turn.at(HALF_W, -HALF_H, -HALF_T)
    val b = turn.at(-HALF_W, HALF_H, -HALF_T)
    val plate = turn.path(body, -HALF_T)
    drawPath(plate, Brush.linearGradient(listOf(Color(0xFF4A4A4A), Color(0xFF161616), Color(0xFF262626)), a, b))
    drawPath(plate, Color(0xFF6E6E6E), style = Stroke(size.height * 0.003f))
    listOf(-0.78f, -0.52f, -0.26f).forEach { y ->
        drawPath(turn.circle(0.28f, y, 0.105f, -HALF_T - 0.02f), Color(0xFFB8B8B8))
        drawPath(turn.circle(0.28f, y, 0.088f, -HALF_T - 0.02f), Color(0xFF0A0A0A))
        drawPath(turn.circle(0.28f, y, 0.045f, -HALF_T - 0.02f), Color(0xFF1F1F1F))
        drawPath(turn.circle(0.295f, y - 0.02f, 0.014f, -HALF_T - 0.02f), Color(0xFFE8E8E8))
    }
    drawPath(turn.circle(0.08f, -0.78f, 0.035f, -HALF_T - 0.01f), Sun)
}
