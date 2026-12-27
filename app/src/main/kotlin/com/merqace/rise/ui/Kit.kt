package com.merqace.rise.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Rect as PixelRect
import android.graphics.Typeface
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Ink {
    val Black = Color(0xFF000000)
    val TileOn = Color(0xFF2C2C2E)
    val TileOff = Color(0xFF121214)
    val Page = Color(0xFF161618)
    val Card = Color(0xFF1C1C1E)
    val Sheet = Color(0xFF242426)
    val Raised = Color(0xFF3A3A3C)
    val Fill = Color(0xFF636366)
    val Grey = Color(0xFFA1A1A6)
    val Dim = Color(0xFF8E8E93)
    val White = Color(0xFFFFFFFF)
}

val Slide = CubicBezierEasing(.32f, .72f, 0f, 1f)
fun <T> bounce(stiffness: Float = 320f) = spring<T>(dampingRatio = .8f, stiffness = stiffness)

const val FONT = "hanken.ttf"

fun hanken(context: Context) = FontFamily(
    listOf(450, 600, 650).map { Font(FONT, context.assets, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) }
)

val LocalHanken = staticCompositionLocalOf<FontFamily> { FontFamily.Default }
val LocalDigits = staticCompositionLocalOf<DigitPainter> { error("no digits") }

@Composable
fun Say(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 17.sp,
    weight: Int = 450,
    color: Color = Ink.White,
    align: TextAlign = TextAlign.Start,
    line: TextUnit = size * 1.35f,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text, modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(color = color, fontSize = size, lineHeight = line, fontWeight = FontWeight(weight), fontFamily = LocalHanken.current, textAlign = align),
)

fun Modifier.press(role: Role = Role.Button, scale: Float = .94f, enabled: Boolean = true, onClick: () -> Unit) = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed) scale else 1f, spring(.55f, if (pressed) 1400f else 420f), label = "press")
    graphicsLayer {
        scaleX = size
        scaleY = size
    }.clickable(source, null, enabled = enabled, role = role, onClick = onClick)
}

class DigitPainter(context: Context) {
    private val assets = context.assets
    private val faces = HashMap<Int, Typeface>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rise: Float

    init {
        val box = PixelRect()
        paint.typeface = face(600)
        paint.textSize = 1000f
        paint.getTextBounds("1", 0, 1, box)
        rise = box.height() / 2000f
    }

    private fun face(weight: Int): Typeface {
        val step = (weight / 10 * 10).coerceIn(100, 900)
        return faces.getOrPut(step) { Typeface.Builder(assets, FONT).setFontVariationSettings("'wght' $step").build() }
    }

    fun width(text: String, size: Float, weight: Float): Float {
        paint.typeface = face(weight.toInt())
        paint.textSize = size
        return paint.measureText(text)
    }

    fun DrawScope.glyph(text: String, x: Float, y: Float, size: Float, weight: Float, color: Color) {
        paint.typeface = face(weight.toInt())
        paint.textSize = size
        paint.color = color.toArgb()
        drawContext.canvas.nativeCanvas.drawText(text, x, y + rise * size, paint)
    }
}

const val CELL = .58f
const val LINE = .846f

private val Runs = Regex("\\d|\\D+")

@Composable
fun RollingText(text: String, height: Dp, modifier: Modifier = Modifier) {
    val runs = Runs.findAll(text).map { it.value }.toList()
    Row(modifier.height(height).clearAndSetSemantics { contentDescription = text }) {
        runs.forEachIndexed { i, run ->
            val digit = run[0].isDigit()
            key(runs.size - i, digit) { if (digit) RollingDigit(run[0] - '0', height) else Letters(run, height) }
        }
    }
}

@Composable
private fun Letters(text: String, height: Dp) {
    val painter = LocalDigits.current
    val density = LocalDensity.current
    val width = with(density) { painter.width(text, height.toPx() * .88f, 600f).toDp() }
    Canvas(Modifier.size(width, height)) { with(painter) { glyph(text, size.width / 2, size.height / 2, size.height * .88f, 600f, Ink.White) } }
}

@Composable
private fun RollingDigit(digit: Int, height: Dp) {
    val at by animateFloatAsState(digit.toFloat(), bounce(260f), label = "digit")
    val painter = LocalDigits.current
    Canvas(Modifier.size(height * .88f * CELL, height)) {
        clipRect {
            for (i in 0..9) {
                val y = (i - at) * size.height
                if (y > -size.height && y < size.height) with(painter) { glyph(i.toString(), size.width / 2, size.height / 2 + y, size.height * .88f, 600f, Ink.White) }
            }
        }
    }
}

@Composable
fun Toggle(on: Boolean, label: String, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val at by animateFloatAsState(if (on) 1f else 0f, spring(.7f, 480f), label = "toggle")
    val tint by animateFloatAsState(if (on) 1f else 0f, tween(260), label = "tint")
    Canvas(
        modifier.size(84.dp, 56.dp)
            .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = label }
    ) {
        val w = 60.dp.toPx()
        val h = 34.dp.toPx()
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2
        drawRoundRect(lerp(Ink.Raised, Ink.White, tint), Offset(left, top), Size(w, h), CornerRadius(h / 2))
        val r = 13.dp.toPx()
        val inset = 4.dp.toPx() + r
        drawCircle(lerp(Color(0xFFAEAEB2), Ink.Card, tint), r, Offset(left + inset + (w - 2 * inset) * at, size.height / 2))
    }
}

enum class Glyph { Plus, Close, Back, Next, Up, Sliders, Bin }

@Composable
fun Icon(glyph: Glyph, size: Dp, color: Color = Ink.White, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val u = this.size.width / 24
    val stroke = Stroke(2.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(vararg p: Float) {
        val path = Path()
        for (i in p.indices step 2) if (i == 0) path.moveTo(p[0] * u, p[1] * u) else path.lineTo(p[i] * u, p[i + 1] * u)
        drawPath(path, color, style = stroke)
    }
    when (glyph) {
        Glyph.Plus -> { line(12f, 3.5f, 12f, 20.5f); line(3.5f, 12f, 20.5f, 12f) }
        Glyph.Close -> { line(5f, 5f, 19f, 19f); line(19f, 5f, 5f, 19f) }
        Glyph.Back -> line(15f, 4.5f, 7.5f, 12f, 15f, 19.5f)
        Glyph.Next -> line(9f, 5f, 16f, 12f, 9f, 19f)
        Glyph.Up -> line(5f, 15.5f, 12f, 8.5f, 19f, 15.5f)
        Glyph.Bin -> { line(4f, 6.5f, 20f, 6.5f); line(6.5f, 6.5f, 7.5f, 20f, 16.5f, 20f, 17.5f, 6.5f); line(9.5f, 3.2f, 14.5f, 3.2f) }
        Glyph.Sliders -> {
            line(2.5f, 7f, 10f, 7f); line(18f, 7f, 21.5f, 7f); line(2.5f, 17f, 6f, 17f); line(14f, 17f, 21.5f, 17f)
            drawCircle(color, 3.2f * u, Offset(14f * u, 7f * u), style = stroke)
            drawCircle(color, 3.2f * u, Offset(10f * u, 17f * u), style = stroke)
        }
    }
}
