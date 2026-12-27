package com.merqace.rise.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class Wheel(start: Int, val size: Int, private val scope: CoroutineScope, private val tick: () -> Unit) {
    var value by mutableFloatStateOf(start.toFloat())
        private set
    private var job: Job? = null
    val rounded get() = value.roundToInt().mod(size)

    fun set(next: Float) {
        if (next.roundToInt() != value.roundToInt()) tick()
        value = next
    }

    fun stop() = job?.cancel()

    fun glide(to: Float, velocity: Float = 0f, spec: AnimationSpec<Float> = spring(1f, 190f)) {
        stop()
        job = scope.launch {
            animate(value, to, velocity, spec) { v, _ -> set(v) }
            value = to.mod(size.toFloat())
        }
    }

    fun nudge(by: Int) = glide((value.roundToInt() + by).toFloat())
}

fun Modifier.turns(wheel: Wheel, gear: Float) = pointerInput(wheel, gear) {
    awaitEachGesture {
        val down = awaitFirstDown()
        wheel.stop()
        val start = wheel.value
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var moved = false
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(change.uptimeMillis, change.position)
            val dy = change.position.y - down.position.y
            if (abs(dy) > viewConfiguration.touchSlop) moved = true
            if (moved) wheel.set(start - dy / gear)
            change.consume()
            if (!change.pressed) break
        }
        if (moved) {
            val speed = -tracker.calculateVelocity().y / gear
            wheel.glide((wheel.value + speed * .13f).roundToInt().toFloat(), speed)
        } else {
            wheel.glide((start.roundToInt() + if (down.position.y > size.height / 2) 1 else -1).toFloat())
        }
    }
}

fun androidx.compose.ui.graphics.drawscope.DrawScope.wheelDigits(
    painter: DigitPainter, value: Float, size: Int, text: (Int) -> String,
    left: Float, top: Float, height: Float, weight: Float, ink: androidx.compose.ui.graphics.Color,
) {
    val font = height / LINE
    val cell = font * CELL
    val base = floor(value).toInt()
    val canvas = drawContext.canvas
    canvas.save()
    canvas.clipRect(left - cell * .1f, top, left + cell * 2.1f, top + height, androidx.compose.ui.graphics.ClipOp.Intersect)
    for (i in 0..1) {
        val y = top + height / 2 + (i - (value - base)) * height
        if (y - height / 2 >= top + height) continue
        val t = text((base + i).mod(size))
        with(painter) {
            if (t[0] == ' ') glyph(t.substring(1), left + cell, y, font, weight, ink) else {
                glyph(t.substring(0, 1), left + cell / 2, y, font, weight, ink)
                glyph(t.substring(1), left + cell * 1.5f, y, font, weight, ink)
            }
        }
    }
    canvas.restore()
}

fun androidx.compose.ui.graphics.drawscope.DrawScope.ruler(value: Float, size: Int, long: Int, gear: Float, right: Float, top: Float, height: Float, unit: Float, alpha: Float) {
    val base = value.roundToInt()
    val reach = (height / 2 / gear).toInt() + 1
    for (i in -reach..reach) {
        val y = (base + i - value) * gear
        val near = max(0f, 1 - abs(y) / (34 * unit))
        val edge = ((height / 2 - abs(y)) / (34 * unit)).coerceIn(0f, 1f)
        val w = ((if ((base + i).mod(size) % long == 0) 24 else 14) + 26 * near) * unit
        drawRoundRect(
            Ink.White, androidx.compose.ui.geometry.Offset(right - w, top + height / 2 + y - 1.75f * unit), androidx.compose.ui.geometry.Size(w, 3.5f * unit),
            androidx.compose.ui.geometry.CornerRadius(2 * unit), alpha = alpha * edge * (.32f + .68f * near),
        )
    }
}
