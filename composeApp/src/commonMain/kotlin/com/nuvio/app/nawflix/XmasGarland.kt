package com.nuvio.app.nawflix

import kotlin.random.Random
import kotlin.math.sin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.delay

/** Christmas decorations hang from the 1st of December to the 6th of January. Days are counted in UTC. */
internal fun isChristmasSeason(epochMs: Long): Boolean {
    // Civil date from the number of days since 1970 (Howard Hinnant's algorithm).
    val z = epochMs.floorDiv(86_400_000L) + 719_468L
    val dayOfEra = z.mod(146_097L)
    val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val marchMonth = (5 * dayOfYear + 2) / 153
    val day = (dayOfYear - (153 * marchMonth + 2) / 5 + 1).toInt()
    val month = (if (marchMonth < 10) marchMonth + 3 else marchMonth - 9).toInt()
    return month == 12 || (month == 1 && day <= 6)
}

private val Bulbs = listOf(Color(0xFFF7A8C4), Color(0xFFFFD27A), Color(0xFF9BE3B1), Color(0xFF9CCBFF))
private val Wire = Color(0xFF2F4A3A)

/** A string of lights along the top of the window. It takes no click. */
@Composable
fun XmasGarland(modifier: Modifier = Modifier) {
    if (!remember { isChristmasSeason(WatchProgressClock.nowEpochMs()) }) return
    var step by remember { mutableStateOf(0) }
    // A change now and then rather than an animation on every frame.
    LaunchedEffect(Unit) {
        while (true) {
            delay(900)
            step++
        }
    }
    Canvas(modifier.fillMaxWidth().height(34.dp)) {
        val span = 150.dp.toPx()
        val sag = 16.dp.toPx()
        var start = 0f
        var swag = 0
        while (start < size.width) {
            val wire = Path().apply {
                moveTo(start, 0f)
                quadraticTo(start + span / 2, sag * 2, start + span, 0f)
            }
            drawPath(wire, Wire, style = Stroke(2.dp.toPx()))
            for (index in 1..4) {
                val t = index / 5f
                val bulb = Offset(start + span * t, 4 * sag * t * (1 - t) + 6.dp.toPx())
                val number = swag * 4 + index
                val color = Bulbs[number % Bulbs.size]
                val lit = (number + step) % 2 == 0
                if (lit) drawCircle(color.copy(alpha = .22f), 9.dp.toPx(), bulb)
                drawCircle(color.copy(alpha = if (lit) 1f else .55f), 4.dp.toPx(), bulb)
            }
            start += span
            swag++
        }
    }
}

/** One flake: where it starts, how big it is and how fast it falls. */
private class Flake(random: Random) {
    val x = random.nextFloat()
    val y = random.nextFloat()
    val depth = random.nextFloat()
    val phase = random.nextFloat() * 6.28f
}

/** A few flakes falling slowly over the page. They take neither the focus nor a click. */
@Composable
fun XmasSnow(modifier: Modifier = Modifier) {
    if (!remember { isChristmasSeason(WatchProgressClock.nowEpochMs()) }) return
    val flakes = remember { List(34) { Flake(Random(it * 7919 + 17)) } }
    val seconds = remember { mutableFloatStateOf(0f) }
    val watched = LocalWindowInfo.current.isWindowFocused
    // Slow enough for 30 steps a second: the rest of the time is left to the page.
    LaunchedEffect(watched) {
        // Nobody looks at a window behind another one.
        if (!watched) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            delay(30L)
            val now = withFrameNanos { it }
            seconds.floatValue += ((now - last) / 1e9f).coerceAtMost(.2f)
            last = now
        }
    }
    // Its own layer: only the flakes are drawn again.
    Canvas(modifier.fillMaxSize().graphicsLayer()) {
        val time = seconds.floatValue
        flakes.forEach { flake ->
            // The near ones are bigger, brighter and faster.
            val radius = (1.1f + 1.5f * flake.depth).dp.toPx()
            val fall = (13f + 17f * flake.depth).dp.toPx() * time
            val y = (flake.y * size.height + fall) % (size.height + 4 * radius) - 2 * radius
            val x = flake.x * size.width + sin(time * .6f + flake.phase) * 9.dp.toPx()
            drawCircle(Color.White.copy(alpha = .28f + .37f * flake.depth), radius, Offset(x, y))
        }
    }
}
