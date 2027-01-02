// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Goes from 0 to 1 again and again. If the person has switched animations off, it rests at [still]. */
@Composable internal fun turns(ms: Int, still: Float): State<Float> {
    val c = LocalContext.current
    val off = remember { android.provider.Settings.Global.getFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    if (off) return remember { mutableFloatStateOf(still) }
    return rememberInfiniteTransition(label = "turns").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Restart), label = "t")
}
/** The value at [t] between points of time and value. Between two points it moves by [ease]. */
internal fun at(t: Float, ease: Easing, vararg p: Pair<Float, Float>): Float {
    val i = p.indexOfLast { it.first <= t }; if (i < 0) return p[0].second; if (i == p.lastIndex) return p[i].second
    val (a, x) = p[i]; val (b, y) = p[i + 1]; return x + (y - x) * ease.transform((t - a) / (b - a))
}
private val Soft = CubicBezierEasing(.42f, 0f, .58f, 1f); private val Pull = CubicBezierEasing(.6f, 0f, .2f, 1f)

private fun DrawScope.bigPhone() { box(38f, 200f, 126f, 214f, 32f, Ink.white); box(48f, 210f, 106f, 194f, 23f, Ink.button) }
private fun DrawScope.bigServer(c: Color, lines: Color) { for (y in listOf(250f, 310f)) { box(238f, y, 112f, 50f, 16f, c); drawCircle(Ink.black, 7f, Offset(260f, y + 25)); dash(286f, y + 25, 330f, y + 25, lines, 8f) } }

/** The approved moving picture "Connect": the cursor stretches from the phone to the server, wakes it, and springs back. */
@Composable
fun Connecting(name: String) {
    val turn = turns(5000, .62f)
    Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f, fill = false).widthIn(max = 420.dp)) {
            Drawing(390f, 480f, null) {
                val t = turn.value; bigPhone()
                translate(at(t, Soft, .06f to 0f, .11f to -7f, .18f to 0f)) { stroke("m70 284 24 23-24 23", Ink.white, 13f) }
                translate(at(t, Soft, .33f to 0f, .36f to 8f, .45f to 0f)) {
                    bigServer(Color(0xFF4A4D56), Ink.black)
                    val awake = at(t, LinearEasing, .34f to 0f, .48f to 1f); val seen = at(t, LinearEasing, .92f to 1f, .98f to 0f)
                    if (awake > 0 && seen > 0) clipRect(238f, 240f, 238f + 112f * awake, 370f) {
                        bigServer(Ink.green.copy(alpha = seen), Color(0xFF7DB38E).copy(alpha = seen))
                        for ((y, from) in listOf(275f to .46f, 335f to .54f)) { val w = at(t, LinearEasing, from to 0f, from + .1f to 1f); if (w > 0) dash(286f, y, 286f + 44f * w, y, Ink.black.copy(alpha = seen), 8f) }
                    }
                }
                val x = 110f; val w = at(t, Pull, .10f to 22f, .34f to 132f, .44f to 132f, .55f to 19f, .60f to 22f); val h = at(t, Pull, .10f to 58f, .34f to 16f, .44f to 14f, .55f to 64f, .60f to 58f)
                val dark = t in .67f..<.75f || t in .83f..<.91f
                box(x, 307f - h / 2, w, h, 6f, Ink.amber.copy(alpha = if (dark) .15f else 1f))
            }
        }
        Words("Going to $name", Modifier.fillMaxWidth().padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, 24.sp, weight = FontWeight.Bold, high = 1.3f, align = TextAlign.Center)
    }
}

/** The approved moving picture "Return", at the size of the drawing "Lost connection": the dots have fallen, and the server goes on working. */
@Composable
internal fun DotsFall(kept: Boolean) {
    val turn = turns(6000, .45f); val lines = turns(1500, 1f)
    Drawing(342f, 120f, if (kept) "The phone has lost the line, the server goes on working" else "The phone has lost the line to the server") {
        val t = turn.value
        phone(4f, 8f, 60f, 104f, Ink.button)
        if (at(t % .18f / .18f, LinearEasing, 0f to 0f, 1f to 1f) > .5f) box(4f + 34.2f, 60f - 13.2f, 9.3f, 26.4f, 2.6f, Ink.button.copy(alpha = .75f))
        // Each dot rises a little and sinks again. They come up only when the signal is back.
        for ((i, x) in listOf(80f, 96f, 112f, 128f, 144f, 160f, 176f, 192f, 208f, 220f).withIndex()) {
            val low = floatArrayOf(34f, 44f, 38f, 28f, 40f, 36f, 45f, 30f, 39f, 33f)[i]; val swim = at((t * 3 + i * .13f) % 1f, Soft, 0f to 0f, .5f to -5f, 1f to 0f)
            drawCircle(Ink.amber.copy(alpha = .5f), 3f, Offset(x, 60f + low + swim))
        }
        val c = if (kept) Ink.green else Color(0xFF8F939D); server(236f, 18f, 86f, 38f, 8f, c, Ink.black, .59f)
        // While the server works, its lights run.
        if (kept) for ((n, y) in listOf(37f, 83f).withIndex()) { val a = 272.1f; val full = 31.8f * if (n == 1) .59f else 1f; dash(a, y, a + full, y, Color(0xFF7DB38E), 6.3f); val w = (lines.value + n * .4f) % 1f; if (w > .02f) dash(a, y, a + full * w, y, Ink.black, 6.3f) }
    }
}
/** The end of the approved moving picture "Return": the dots find their place again, and the server lights up. It is there only for a moment. */
@Composable
internal fun DotsReturn() {
    val began = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { began.animateTo(1f, tween(900, easing = Soft)) }
    Column(Modifier.fillMaxWidth().background(Ink.ground).padding(24.dp, 0.dp, 24.dp, 20.dp)) {
        Drawing(342f, 120f, null) {
            val t = began.value; phone(4f, 8f, 60f, 104f, Ink.button)
            for ((i, x) in listOf(80f, 96f, 112f, 128f, 144f, 160f, 176f, 192f, 208f, 220f).withIndex()) { val low = floatArrayOf(34f, 44f, 38f, 28f, 40f, 36f, 45f, 30f, 39f, 33f)[i]; val w = at(t, Soft, i * .03f to 0f, .55f + i * .03f to 1f); drawCircle(Ink.amber.copy(alpha = .5f + .5f * w), 3f, Offset(x, 60f + low * (1 - w))) }
            val glow = at(t, LinearEasing, .7f to 0f, .85f to 1f); if (glow > 0) box(230f, 11f, 98f, 98f, 20f, Ink.amber.copy(alpha = glow)); box(233f, 14f, 92f, 92f, 17f, Ink.ground); server(236f, 18f, 86f, 38f, 8f, Ink.green, Ink.black, .59f)
        }
        Words("Welcome back", Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, 24.sp, weight = FontWeight.Bold, high = 1.18f, tight = true)
    }
}
