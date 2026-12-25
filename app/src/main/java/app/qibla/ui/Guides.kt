package app.qibla.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class Clip { COMPASS, SHADOW, MOON, STREET, ROOM, CARRY, TURN, TIP, ROLL, MAP }

/** Short looping drawings, seen from above. They need no video files, so they work offline and in every language. */
@Composable
fun GuideClip(clip: Clip, height: Dp = 200.dp) {
    val context = LocalContext.current
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val time by if (still) remember { mutableFloatStateOf(0.85f) } else rememberInfiniteTransition(label = "guide")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Restart), label = "time")
    val c = MaterialTheme.colorScheme
    val ink = c.onBackground; val soft = c.outlineVariant; val good = c.primary
    val orange = Color(0xFFE07B00)
    Canvas(Modifier.fillMaxWidth().height(height).clipToBounds()) {
        val u = size.height / 100; val x = center.x
        fun step(from: Float, to: Float): Float { val k = ((time - from) / (to - from)).coerceIn(0f, 1f); return k * k * (3 - 2 * k) }
        val go = step(0.1f, 0.6f)
        val done = step(0.6f, 0.7f)
        val phone = lerp(ink, good, done)
        when (clip) {
            Clip.COMPASS -> {
                kaaba(Offset(x, 9 * u), 13 * u)
                phone(Offset(x, 62 * u), -80f * (1 - go), phone, u)
            }
            Clip.SHADOW -> {
                // A thin pole seen from above. The phone's long edge ends up exactly along its shadow.
                drawLine(soft, Offset(x - 18 * u, 76 * u), Offset(x - 18 * u, 2 * u), 4 * u)
                drawCircle(ink, 3 * u, Offset(x - 18 * u, 76 * u))
                drawCircle(Color(0xFFE5B32E), 6 * u, Offset(x - 18 * u, 93 * u))
                phone(Offset(x + (-2 + 32 * (1 - go)) * u, 38 * u), 55f * (1 - go), phone, u)
                if (done > 0) drawLine(orange.copy(alpha = done), Offset(x - 15.4f * u, 13 * u), Offset(x - 15.4f * u, 63 * u), 2.4f * u)
            }
            Clip.MOON -> {
                drawCircle(ink, 7 * u, Offset(x, 9 * u))
                drawCircle(c.background, 6 * u, Offset(x + 3.5f * u, 7 * u))
                phone(Offset(x, 62 * u), 80f * (1 - go), phone, u)
            }
            Clip.STREET -> rotate(35f, Offset(x, 50 * u)) {
                drawLine(soft, Offset(x - 24 * u, -20 * u), Offset(x - 24 * u, 120 * u), 16 * u)
                drawLine(orange, Offset(x - 24 * u, 88 * u), Offset(x - 24 * u, 14 * u), 2.4f * u, StrokeCap.Round)
                for (y in listOf(16, 44, 72)) for (side in listOf(-1, 1))
                    drawLine(orange, Offset(x - 24 * u, y * u), Offset(x + (-24 + side * 5) * u, (y + 7) * u), 2.4f * u, StrokeCap.Round)
                phone(Offset(x + 6 * u, 52 * u), -75f * (1 - go), phone, u)
            }
            Clip.ROOM -> {
                drawRoundRect(soft, Offset(x - 48 * u, 14 * u), Size(96 * u, 80 * u), CornerRadius(2 * u), style = Stroke(3 * u))
                drawLine(orange, Offset(x - 48 * u, 14 * u), Offset(x + 48 * u, 14 * u), 5 * u)
                val up = step(0.35f, 0.6f)
                phone(Offset(x, (66 - 24 * up) * u), 70f * (1 - step(0.05f, 0.35f)), phone, u)
                if (done > 0) arrow(Offset(x, 10 * u), 0f, 9 * u, orange.copy(alpha = done), u)
            }
            Clip.MAP -> {
                // The green line leads to the Kaaba, and the blue beam turns onto it.
                val at = Offset(x - 22 * u, 78 * u); val end = Offset(x + 40 * u, 16 * u)
                for (y in listOf(30, 66)) drawLine(soft, Offset(x - 80 * u, (y + 14) * u), Offset(x + 80 * u, (y - 14) * u), 5 * u)
                drawLine(soft, Offset(x - 50 * u, -5 * u), Offset(x - 26 * u, 105 * u), 5 * u)
                drawLine(good, at, end, 2.4f * u, StrokeCap.Round)
                kaaba(end, 13 * u)
                drawArc(Color(0xFF1F6FD6).copy(alpha = 0.35f), -45f - 90 * (1 - go) - 24, 48f, true, at - Offset(30 * u, 30 * u), Size(60 * u, 60 * u))
                drawCircle(Color.White, 5.5f * u, at)
                drawCircle(Color(0xFF1F6FD6), 4 * u, at)
            }
            Clip.TURN -> phone(center, 80f * sin(time * 4 * PI.toFloat()), ink, u * 1.4f)
            Clip.TIP -> scale(1f, 0.15f + 0.85f * abs(cos(time * 4 * PI.toFloat())), center) { phone(center, 0f, ink, u * 1.4f) }
            Clip.ROLL -> scale(cos(time * 4 * PI.toFloat()).let { if (abs(it) < 0.06f) 0.06f else it }, 1f, center) { phone(center, 0f, ink, u * 1.4f) }
            Clip.CARRY -> {
                // Lined up outside on the left, then carried through the door. The qibla arrow keeps its direction.
                drawRoundRect(soft, Offset(x + 2 * u, 8 * u), Size(70 * u, 84 * u), CornerRadius(2 * u), style = Stroke(3 * u))
                drawLine(c.background, Offset(x + 2 * u, 38 * u), Offset(x + 2 * u, 64 * u), 5 * u)
                drawLine(orange, Offset(x - 66 * u, 92 * u), Offset(x - 66 * u, 10 * u), 3 * u, StrokeCap.Round)
                val at = Offset(x + (-45 + 82 * step(0.35f, 0.75f)) * u, 51 * u)
                phone(at, 90f * step(0.3f, 0.4f), lerp(ink, good, step(0.2f, 0.28f)), u)
                val shown = step(0.2f, 0.28f)
                drawLine(good.copy(alpha = shown * 0.6f), at, at + Offset(20 * u, -34 * u), 1.6f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 2 * u)))
                if (shown > 0.5f) kaaba(at + Offset(22 * u, -38 * u), 9 * u)
            }
        }
    }
}

private fun DrawScope.phone(at: Offset, turn: Float, color: Color, u: Float) = rotate(turn, at) {
    drawRoundRect(color, at - Offset(13 * u, 25 * u), Size(26 * u, 50 * u), CornerRadius(4 * u), style = Stroke(1.8f * u))
    arrow(at, 0f, 15 * u, color, u)
}

private fun DrawScope.arrow(at: Offset, turn: Float, half: Float, color: Color, u: Float) = rotate(turn, at) {
    drawLine(color, at + Offset(0f, half), at - Offset(0f, half), 2.4f * u, StrokeCap.Round)
    drawLine(color, at - Offset(0f, half), at + Offset(-half * 0.4f, -half * 0.5f), 2.4f * u, StrokeCap.Round)
    drawLine(color, at - Offset(0f, half), at + Offset(half * 0.4f, -half * 0.5f), 2.4f * u, StrokeCap.Round)
}

fun DrawScope.kaaba(at: Offset, w: Float) {
    val gold = Color(0xFFD9A93A)
    val top = at - Offset(w / 2, w / 2)
    drawRoundRect(Color(0xFF1B1B1B), top, Size(w, w), CornerRadius(w * 0.13f))
    drawRoundRect(gold, top, Size(w, w), CornerRadius(w * 0.13f), style = Stroke(w * 0.07f))
    drawRect(gold, Offset(top.x, top.y + w * 0.28f), Size(w, w * 0.13f))
}
