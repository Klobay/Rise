package com.merqace.rise.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.merqace.rise.Alarm
import com.merqace.rise.RingService
import com.merqace.rise.Store
import com.merqace.rise.clock
import com.merqace.rise.soonest
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RingControls(
    frame: Frame,
    name: String,
    snooze: String?,
    hour: Int,
    shown: () -> Float,
    snoozedUntil: String?,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
    onDone: () -> Unit,
    rewind: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val u = frame.unit
    val pull = remember { Animatable(0f) }
    val flood = remember { Animatable(0f) }
    val done = remember { Animatable(0f) }
    var stopping by remember { mutableStateOf(false) }
    val snoozed by animateFloatAsState(if (snoozedUntil != null) 1f else 0f, tween(260), label = "snoozed")

    fun stop() {
        if (stopping) return
        stopping = true
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onStop()
        scope.launch {
            launch { delay(300); done.animateTo(1f, tween(380)) }
            flood.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
            delay(1700)
            done.animateTo(0f, tween(220))
            if (rewind) {
                pull.snapTo(0f)
                flood.animateTo(0f, tween(480, easing = FastOutSlowInEasing))
            }
            onDone()
        }
    }

    fun rest() = (1 - (pull.value / (90 * u))).coerceIn(0f, 1f) * (1 - flood.value * 4).coerceIn(0f, 1f) * (1 - snoozed)
    fun Modifier.at(y: Float) = offset { IntOffset(0, y.roundToInt()) }

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = max(shown().coerceIn(0f, 1f), if (stopping) 1f else 0f) }) {
        Say(snoozedUntil?.let { "Snoozed until $it" } ?: name, Modifier.at(frame.nameY).fillMaxWidth().padding(horizontal = 24.dp), 24.sp, 600, align = TextAlign.Center, maxLines = 1)
        if (snooze != null) Box(
            Modifier.at(frame.snoozeY).fillMaxWidth().padding(horizontal = 24.dp).graphicsLayer { alpha = rest() }
                .press(scale = .97f, enabled = !stopping && snoozedUntil == null) { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onSnooze() }
                .height(80.dp).background(Ink.Raised, RoundedCornerShape(40.dp)),
            Alignment.Center,
        ) { Say(snooze, size = 22.sp, weight = 650) }
        Say("Pull up to stop", Modifier.at(frame.hintY).fillMaxWidth().graphicsLayer { alpha = rest() }, weight = 600, align = TextAlign.Center)

        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - snoozed }) {
            val f = flood.value
            val y = frame.discY + 44 * u - pull.value.coerceAtMost(260 * u)
            val grown = 44 * u * (1 + pull.value.coerceIn(0f, 260 * u) / (420 * u))
            drawCircle(
                lerp(Ink.White, Ink.Black, (f * 9).coerceIn(0f, 1f)),
                lerp(grown, hypot(size.width, size.height) * .62f, f),
                Offset(size.width / 2, lerp(y, size.height / 2, f)),
            )
        }
        fun Modifier.disc(y: () -> Float) = offset { IntOffset(((frame.width - 88 * u) / 2).roundToInt(), y().roundToInt()) }.size(88.dp)
        Box(
            Modifier.disc { frame.discY - pull.value.coerceAtMost(260 * u) }.graphicsLayer { alpha = (1 - flood.value * 9).coerceIn(0f, 1f) * (1 - snoozed) },
            Alignment.Center,
        ) { Icon(Glyph.Up, 34.dp, Ink.Black) }
        Box(
            Modifier.disc { frame.discY }
                .semantics { role = Role.Button; contentDescription = "Stop alarm"; onClick("Stop") { stop(); true } }
                .pointerInput(snoozedUntil, stopping) {
                    if (snoozedUntil != null || stopping) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var travel = 0f
                        var armed = false
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            travel = max(0f, down.position.y - c.position.y)
                            scope.launch { pull.snapTo(travel) }
                            if (travel > 130 * u != armed) {
                                armed = !armed
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            c.consume()
                            if (!c.pressed) break
                        }
                        if (armed) stop() else scope.launch {
                            if (travel < 6 * u) pull.animateTo(46 * u, tween(170))
                            pull.animateTo(0f, bounce(300f))
                        }
                    }
                }
        )

        if (stopping) Column(Modifier.at(frame.height * .4f).padding(horizontal = 24.dp).graphicsLayer { alpha = done.value; translationY = (1 - done.value) * 22 * u }) {
            val state = Store.state.value
            Say(if (hour < 12) "Good morning" else if (hour < 18) "Good afternoon" else "Good evening", size = 46.sp, weight = 600, line = 54.sp)
            Say(nextLine(state.alarms, state.twelve), Modifier.padding(top = 8.dp), 20.sp, color = Ink.Grey)
        }
    }
}

fun nextLine(alarms: List<Alarm>, twelve: Boolean): String {
    val now = ZonedDateTime.now()
    val at = alarms.soonest(now)?.let { java.time.Instant.ofEpochMilli(it.second).atZone(ZoneId.systemDefault()) } ?: return "No other alarms on"
    val day = when (at.toLocalDate().toEpochDay() - now.toLocalDate().toEpochDay()) {
        0L -> "today"
        1L -> "tomorrow"
        else -> at.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    }
    return "Next alarm $day at ${clock(at.hour, at.minute, twelve)}"
}

@Composable
fun RingScreen(onClose: () -> Unit) = Themed {
    val live by RingService.ringing.collectAsState()
    var held by remember { mutableStateOf(live) }
    if (live != null && live?.id != held?.id) held = live
    val alarm = held ?: return@Themed
    BackHandler { }
    key(alarm.id) { Ringing(alarm, live == null, onClose) }
}

@Composable
private fun Ringing(alarm: Alarm, ended: Boolean, onClose: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().background(Ink.Page)) {
    val frame = rememberFrame()
    val painter = LocalDigits.current
    val scope = rememberCoroutineScope()
    val twelve = Store.state.value.twelve
    val enter = remember { Animatable(0f) }
    val hours = remember { Wheel(LocalTime.now().hour, 24, scope) {} }
    val minutes = remember { Wheel(LocalTime.now().minute, 60, scope) {} }
    var until by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }
    val breath = rememberBreath(until == null)

    LaunchedEffect(Unit) { enter.animateTo(1f, spring(.85f, 160f)) }
    LaunchedEffect(until) {
        while (until == null) {
            delay(60_000 - System.currentTimeMillis() % 60_000 + 20)
            val now = LocalTime.now()
            if (now.hour != hours.rounded) hours.nudge(1)
            minutes.nudge(1)
        }
    }
    LaunchedEffect(ended) { if (ended && !handled) onClose() }

    Canvas(Modifier.fillMaxSize().graphicsLayer {
        alpha = enter.value.coerceIn(0f, 1f)
        val s = lerp(.86f, 1f, enter.value)
        scaleX = s; scaleY = s
    }) {
        wheelDigits(painter, hours.value, 24, { hourText(it, twelve) }, frame.ringX, frame.ringY, frame.digit, breath(), Ink.White)
        wheelDigits(painter, minutes.value, 60, { it.toString().padStart(2, '0') }, frame.ringX, frame.ringY + frame.digit, frame.digit, breath(), Ink.White)
    }
    val context = LocalContext.current
    RingControls(
        frame, alarm.name, if (alarm.snooze > 0) "Snooze ${alarm.snooze} min" else null, hours.rounded, { enter.value }, until,
        onSnooze = {
            handled = true
            val at = LocalTime.now().plusMinutes(alarm.snooze.toLong())
            RingService.send(context, RingService.SNOOZE)
            until = clock(at.hour, at.minute, twelve)
            hours.glide((hours.value.roundToInt() + (at.hour - hours.rounded).mod(24)).toFloat(), spec = spring(1f, 60f))
            minutes.glide((minutes.value.roundToInt() + (at.minute - minutes.rounded).mod(60)).toFloat(), spec = spring(1f, 60f))
            scope.launch { delay(2300); enter.animateTo(0f, tween(260)); onClose() }
        },
        onStop = { handled = true; RingService.send(context, RingService.STOP) },
        onDone = onClose,
    )
}
