package com.merqace.rise.ui

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.merqace.rise.Alarm
import com.merqace.rise.AppState
import com.merqace.rise.Player
import com.merqace.rise.Sounds
import com.merqace.rise.active
import java.time.DayOfWeek
import java.time.format.TextStyle as DayStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class Editing(val alarm: Alarm, val from: Rect, val isNew: Boolean)

val SnoozeSteps = listOf(5, 10, 15, 0)

class Frame(val width: Float, val height: Float, val top: Float, val bottom: Float, val unit: Float) {
    private val foot = height - bottom - 16 * unit
    val barY = top + 8 * unit
    val saveY = foot - 72 * unit
    private val room = saveY - 16 * unit - (162 + 22 + 46 + 20) * unit - (barY + 56 * unit)
    val digit = min(room / 2, min((width - 126 * unit) / (2 * CELL / LINE), 192 * unit)).coerceAtLeast(96 * unit)
    private val spare = max(0f, room - 2 * digit)
    val digitsY = barY + 56 * unit + spare * .35f
    val daysY = digitsY + 2 * digit + 20 * unit + spare * .3f
    val rowsY = daysY + 68 * unit
    val cells = digit * 2 * CELL / LINE
    val ringX = (width - cells) / 2
    val ringY = digitsY - 6 * unit
    val nameY = ringY + 2 * digit + 14 * unit
    val hintY = foot - 26 * unit
    val discY = hintY - 14 * unit - 88 * unit
    val snoozeY = discY - 40 * unit - 80 * unit
}

@Composable
fun Editor(
    editing: Editing,
    state: AppState,
    frame: Frame,
    week: List<Int>,
    box: Animatable<Float, *>,
    player: Player,
    sound: String,
    onSound: () -> Unit,
    sheetOpen: Boolean,
    onSave: suspend (Alarm) -> Rect,
    onDelete: () -> Unit,
    onClosed: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val painter = LocalDigits.current
    val density = LocalDensity.current
    val twelve = state.twelve
    val tick = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); Unit }
    val hours = remember { Wheel(editing.alarm.hour, 24, scope, tick) }
    val minutes = remember { Wheel(editing.alarm.minute, 60, scope, tick) }
    var name by remember { mutableStateOf(editing.alarm.name) }
    var days by remember { mutableStateOf(editing.alarm.days) }
    var snooze by remember { mutableStateOf(editing.alarm.snooze) }

    val tops = remember { Animatable(0f) }
    val shape = remember { Animatable(0f) }
    val tools = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    var target by remember { mutableStateOf(editing.from) }
    var fromPlus by remember { mutableStateOf(editing.isNew) }
    var lit by remember { mutableStateOf(editing.alarm.active()) }
    var fading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var ringing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch { box.animateTo(1f, bounce()) }
        launch { tops.animateTo(1f, bounce()) }
        launch { delay(90); shape.animateTo(1f, bounce(380f)) }
        launch { delay(110); tools.animateTo(1f, tween(320)) }
        delay(260)
        busy = false
    }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    fun close(change: suspend () -> Unit) {
        if (busy) return
        busy = true
        focus.clearFocus()
        hours.stop()
        minutes.stop()
        scope.launch {
            change()
            coroutineScope {
                launch { tools.animateTo(0f, tween(120)) }
                launch { box.animateTo(0f, if (fading) tween(260) else spring(.86f, 340f)) }
                launch { shape.animateTo(0f, spring(.9f, 400f)) }
                launch { delay(80); tops.animateTo(0f, spring(.9f, 400f)) }
            }
            onClosed()
        }
    }

    fun draft() = editing.alarm.copy(
        hour = hours.rounded, minute = minutes.rounded, days = days, name = name.trim().ifEmpty { "Alarm" },
        sound = sound, snooze = snooze, on = true, snoozedUntil = 0,
    )

    val cancel = {
        close {
            if (!editing.isNew) {
                hours.set(editing.alarm.hour.toFloat())
                minutes.set(editing.alarm.minute.toFloat())
            }
        }
    }

    val preview = {
        if (!busy) {
            focus.clearFocus()
            hours.stop(); minutes.stop()
            hours.set(hours.rounded.toFloat()); minutes.set(minutes.rounded.toFloat())
            ringing = true
            player.play(sound, rising = true)
            scope.launch { ring.animateTo(1f, bounce(260f)) }
        }
    }
    val leavePreview = {
        player.stop()
        ringing = false
        scope.launch { ring.animateTo(0f, bounce(260f)) }
        Unit
    }

    BackHandler(!sheetOpen) { if (ringing) leavePreview() else cancel() }

    val breath = rememberBreath(ringing)
    val clip = remember { Path() }
    val closed = if (fromPlus) Ink.White else if (lit) Ink.TileOn else Ink.TileOff
    val closedInk = if (lit) Ink.White else Ink.Dim
    val ime = WindowInsets.ime
    val u = frame.unit
    fun lift(): Float = max(0f, ime.getBottom(density) - (frame.height - frame.rowsY - 62 * u)).let { -it }

    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .drawWithContent {
                val p = box.value
                val r = Rect(lerp(target.left, 0f, p), lerp(target.top, 0f, p), lerp(target.right, size.width, p), lerp(target.bottom, size.height, p))
                val corner = lerp(36 * u, 0f, p.coerceAtMost(1f))
                val shown = if (fading) p.coerceIn(0f, 1f) else 1f
                clip.rewind()
                clip.addRoundRect(RoundRect(r, CornerRadius(corner)))
                drawPath(clip, lerp(closed, Ink.Page, p.coerceIn(0f, 1f)), alpha = shown)
                clipPath(clip) { this@drawWithContent.drawContent() }
            }
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { translationY = lift(); alpha = if (fading) box.value.coerceIn(0f, 1f) else 1f }) {
            val s = if (fromPlus) 1f else shape.value
            val t = if (fromPlus) 1f else tops.value
            val g = ring.value
            val small = 60 * u * LINE
            val h = lerp(small, frame.digit, s)
            val lead = if (twelve && hourText(hours.rounded, true)[0] == ' ') 30 * u * CELL else 0f
            val x0 = target.left + 24 * u
            val y0 = target.top + 18 * u
            val gap = 60 * u * .267f
            val openX = lerp(24 * u, frame.ringX, g)
            val openY = lerp(frame.digitsY, frame.ringY, g)
            val ink = lerp(closedInk, Ink.White, s.coerceIn(0f, 1f)).copy(alpha = if (fromPlus) ((box.value - .3f) / .5f).coerceIn(0f, 1f) else 1f)
            val weight = lerp(lerp(if (lit) 620f else 300f, 620f, s), breath(), g.coerceIn(0f, 1f))
            wheelDigits(painter, hours.value, 24, { hourText(it, twelve) }, lerp(x0 - lead, openX, s), lerp(y0, openY, t), h, weight, ink)
            wheelDigits(painter, minutes.value, 60, { it.toString().padStart(2, '0') }, lerp(x0 - 2 * lead + 120 * u * CELL + gap, openX, s), lerp(y0, openY + frame.digit, t), h, weight, ink)
            if (!fromPlus && s < .3f) with(painter) {
                glyph(":", x0 - 2 * lead + 120 * u * CELL + gap / 2, y0 + small / 2 - 3.6f * u, 60 * u, weight, ink.copy(alpha = (1 - s / .25f).coerceIn(0f, 1f) * (1 - tops.value / .4f).coerceIn(0f, 1f)))
            }
            val a = tools.value * (1 - g).coerceIn(0f, 1f)
            if (a > 0f) {
                ruler(hours.value, 24, 6, 46 * u, size.width - 24 * u, frame.digitsY, frame.digit, u, a)
                ruler(minutes.value, 60, 5, 22 * u, size.width - 24 * u, frame.digitsY + frame.digit, frame.digit, u, a)
            }
        }

        if (!ringing) Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = tools.value * (1 - ring.value).coerceIn(0f, 1f)
                translationY = lift() + (1 - tools.value) * 28 * u
            }
        ) {
            fun Modifier.at(y: Float) = offset { IntOffset(0, y.roundToInt()) }
            val tall = with(density) { frame.digit.toDp() }
            Box(Modifier.at(frame.digitsY).fillMaxWidth().height(tall).turns(hours, 46 * u).dial("Hour", hours))
            Box(Modifier.at(frame.digitsY + frame.digit).fillMaxWidth().height(tall).turns(minutes, 22 * u).dial("Minute", minutes))

            Row(Modifier.at(frame.barY).fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Box(Modifier.press(onClick = preview).height(48.dp).width(96.dp), Alignment.Center) { Say("Preview", weight = 600) }
                if (twelve) HalfDay(hours.rounded < 12) { hours.glide(hours.rounded + if (hours.rounded < 12) 12f else -12f, spec = spring(1f, 90f)) }
                if (editing.isNew) Box(Modifier.size(96.dp, 48.dp))
                else Box(Modifier.press { close { fading = true; target = target.copyCentered(frame, u); onDelete() } }.height(48.dp).width(96.dp), Alignment.Center) { Say("Delete", weight = 600) }
            }

            Row(Modifier.at(frame.daysY).fillMaxWidth().padding(horizontal = 24.dp), Arrangement.SpaceBetween) {
                week.forEach { d -> Day(d, d in days) { days = if (d in days) days - d else days + d } }
            }

            Column(Modifier.at(frame.rowsY).fillMaxWidth().padding(horizontal = 28.dp)) {
                Line("Name") {
                    BasicTextField(
                        name, { name = it.take(24) }, Modifier.width(220.dp), singleLine = true, cursorBrush = SolidColor(Ink.White),
                        textStyle = TextStyle(Ink.White, 19.sp, FontWeight(650), fontFamily = LocalHanken.current, textAlign = TextAlign.End),
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions { focus.clearFocus() },
                        decorationBox = { field ->
                            Box(contentAlignment = Alignment.CenterEnd) {
                                if (name.isEmpty()) Say("Alarm", size = 19.sp, weight = 650, color = Ink.Dim)
                                field()
                            }
                        },
                    )
                }
                Line("Sound", Modifier.press(scale = .98f) { focus.clearFocus(); onSound() }) {
                    Row(Modifier.padding(start = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Say(Sounds.name(sound, state), Modifier.weight(1f, false), 19.sp, 650, maxLines = 1)
                        Icon(Glyph.Next, 18.dp, Ink.Grey)
                    }
                }
                Line("Snooze", Modifier.press(scale = .98f) { snooze = SnoozeSteps[(SnoozeSteps.indexOf(snooze) + 1) % SnoozeSteps.size]; tick() }) {
                    Say(if (snooze == 0) "Off" else "$snooze min", size = 19.sp, weight = 650)
                }
            }

            Row(Modifier.at(frame.saveY).fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp)) {
                Box(Modifier.press(onClick = cancel).size(72.dp).background(Ink.Raised, CircleShape).semantics { contentDescription = "Cancel" }, Alignment.Center) { Icon(Glyph.Close, 24.dp) }
                Box(Modifier.weight(1f).press(scale = .97f) {
                    close {
                        val alarm = draft()
                        hours.set(alarm.hour.toFloat())
                        minutes.set(alarm.minute.toFloat())
                        target = onSave(alarm)
                        lit = true
                        fromPlus = false
                    }
                }.height(72.dp).background(Ink.White, RoundedCornerShape(36.dp)), Alignment.Center) { Say("Save", size = 20.sp, weight = 650, color = Ink.Black) }
            }
        }

        if (ringing) RingControls(
            frame, name.trim().ifEmpty { "Alarm" }, if (snooze > 0) "Snooze $snooze min" else null, hours.rounded, { ring.value },
            snoozedUntil = null, onSnooze = leavePreview, onStop = { player.stop() }, onDone = leavePreview, rewind = true,
        )
    }
}

private fun Rect.copyCentered(frame: Frame, u: Float) = Rect(frame.width / 2 - 110 * u, frame.height * .42f, frame.width / 2 + 110 * u, frame.height * .42f + 110 * u)

private fun Modifier.dial(label: String, wheel: Wheel) = semantics {
    contentDescription = label
    progressBarRangeInfo = ProgressBarRangeInfo(wheel.rounded.toFloat(), 0f..(wheel.size - 1).toFloat(), wheel.size - 2)
    setProgress { wheel.glide(it.roundToInt().toFloat()); true }
}

@Composable
private fun Line(label: String, modifier: Modifier = Modifier, end: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth().height(54.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Say(label, size = 19.sp)
        end()
    }

@Composable
private fun Day(day: Int, on: Boolean, onClick: () -> Unit) {
    val fill by animateFloatAsState(if (on) 1f else 0f, spring(.65f, 460f), label = "day")
    val of = DayOfWeek.of(day)
    Box(Modifier.press(scale = .88f, onClick = onClick).size(46.dp).semantics { selected = on; contentDescription = of.getDisplayName(DayStyle.FULL, Locale.ENGLISH) }, Alignment.Center) {
        Box(Modifier.size(46.dp).graphicsLayer { scaleX = fill; scaleY = fill; alpha = (fill * 3).coerceIn(0f, 1f) }.background(Ink.White, CircleShape))
        Say(of.getDisplayName(DayStyle.NARROW, Locale.ENGLISH), weight = 650, color = lerp(Ink.White, Ink.Black, fill.coerceIn(0f, 1f)))
    }
}

@Composable
private fun HalfDay(am: Boolean, onFlip: () -> Unit) {
    val at by animateFloatAsState(if (am) 0f else 1f, bounce(420f), label = "half")
    Box(Modifier.press(onClick = onFlip).size(108.dp, 44.dp).background(Ink.TileOn, CircleShape).semantics { contentDescription = if (am) "AM, switch to PM" else "PM, switch to AM" }) {
        Box(Modifier.offset { IntOffset((4.dp + 50.dp * at).roundToPx(), 4.dp.roundToPx()) }.size(50.dp, 36.dp).background(Ink.White, CircleShape))
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Say("AM", Modifier.weight(1f), weight = 650, color = lerp(Ink.Black, Ink.White, at.coerceIn(0f, 1f)), align = TextAlign.Center)
            Say("PM", Modifier.weight(1f), weight = 650, color = lerp(Ink.White, Ink.Black, at.coerceIn(0f, 1f)), align = TextAlign.Center)
        }
    }
}

@Composable
fun rememberBreath(on: Boolean): () -> Float {
    val context = LocalContext.current
    val phase = remember { Animatable(0f) }
    LaunchedEffect(on) {
        phase.snapTo(0f)
        if (on && calm(context).not()) while (true) {
            phase.animateTo(1f, tween(2600, easing = androidx.compose.animation.core.LinearEasing))
            phase.snapTo(0f)
        }
    }
    return { 515f + 185f * sin((phase.value * 2 + .5f) * PI).toFloat() }
}

fun calm(context: Context) = android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
