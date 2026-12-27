package com.merqace.rise.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import com.merqace.rise.Alarm
import com.merqace.rise.AppState
import com.merqace.rise.active
import com.merqace.rise.clock
import com.merqace.rise.dayText
import com.merqace.rise.soonest
import com.merqace.rise.twelveHour
import com.merqace.rise.untilText
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

val TileHeight = 124.dp
val TileGap = 8.dp
val TileStep = TileHeight + TileGap
val HeaderHeight = 108.dp

class Notice(val text: String, val button: String, val act: () -> Unit)

@Composable
fun Home(
    state: AppState,
    now: ZonedDateTime,
    week: List<Int>,
    hidden: Int?,
    list: LazyListState,
    top: Dp,
    bottom: Dp,
    notice: Notice?,
    onNotice: (Int) -> Unit,
    onOpen: (Alarm) -> Unit,
    onToggle: (Alarm, Boolean) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) = Box(modifier.fillMaxSize()) {
    val next = state.alarms.soonest(now)
    androidx.compose.foundation.layout.Column(Modifier.padding(top = top)) {
        Box(Modifier.fillMaxWidth().height(HeaderHeight)) {
            Say(
                when {
                    next != null -> "Rings in"
                    state.alarms.isEmpty() -> ""
                    else -> "Nothing will ring"
                },
                Modifier.padding(start = 24.dp, top = 10.dp), color = Ink.Grey,
            )
            val title = when {
                next != null -> untilText((next.second - now.toInstant().toEpochMilli() / 60_000 * 60_000) / 60_000)
                state.alarms.isEmpty() -> "No alarms"
                else -> "All off"
            }
            RollingText(title, 56.dp, Modifier.padding(start = 24.dp, top = 36.dp))
            Box(
                Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 40.dp).size(48.dp).press(onClick = onSettings).semantics { contentDescription = "Settings" },
                Alignment.Center,
            ) { Icon(Glyph.Sliders, 25.dp, Ink.Grey) }
        }
        Box(Modifier.onSizeChanged { onNotice(it.height) }) {
            if (notice != null) Row(
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).fillMaxWidth().background(Ink.Card, RoundedCornerShape(28.dp)).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Say(notice.text, Modifier.weight(1f), 15.sp, color = Ink.Grey)
                Box(Modifier.press(onClick = notice.act).height(48.dp).background(Ink.White, RoundedCornerShape(22.dp)).padding(horizontal = 20.dp), Alignment.Center) {
                    Say(notice.button, weight = 650, color = Ink.Black)
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(), list,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = bottom + 124.dp),
            verticalArrangement = Arrangement.spacedBy(TileGap),
        ) {
            items(state.alarms, { it.id }) { Tile(it, state.twelve, now, week, it.id == hidden, { onOpen(it) }) { on -> onToggle(it, on) } }
        }
    }
    if (state.alarms.isEmpty()) Say("Tap the plus to set your first one.", Modifier.padding(start = 24.dp, end = 48.dp, top = top + HeaderHeight), 20.sp, color = Ink.Grey)
    Box(
        Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 16.dp).size(92.dp).background(Ink.Black, CircleShape).padding(10.dp)
            .press(onClick = onAdd).background(Ink.White, CircleShape).semantics { contentDescription = "Add alarm" },
        Alignment.Center,
    ) { Icon(Glyph.Plus, 28.dp, Ink.Black) }
}

private val Flood = CubicBezierEasing(.3f, .7f, .2f, 1f)

@Composable
private fun LazyItemScope.Tile(alarm: Alarm, twelve: Boolean, now: ZonedDateTime, week: List<Int>, hidden: Boolean, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    val on = alarm.active(now.toInstant().toEpochMilli())
    val flood by animateFloatAsState(if (on) 1f else 0f, tween(620, easing = Flood), label = "flood")
    val weight by animateFloatAsState(if (on) 620f else 300f, tween(420), label = "weight")
    val extras by animateFloatAsState(if (hidden) 0f else 1f, tween(if (hidden) 0 else 220), label = "extras")
    val painter = LocalDigits.current
    val view = LocalView.current
    val ink = lerp(Ink.Dim, Ink.White, flood)
    val time = clock(alarm.hour, alarm.minute, twelve)
    Box(
        Modifier.animateItem(placementSpec = bounce(300f)).fillMaxWidth().height(TileHeight)
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .clip(RoundedCornerShape(36.dp)).background(Ink.TileOff)
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Edit", role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "${alarm.name}, $time" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (flood > 0f) drawCircle(Ink.TileOn, flood * size.width, Offset(size.width - 54.dp.toPx(), size.height / 2))
            smallTime(painter, alarm.hour, alarm.minute, twelve, 24.dp.toPx(), 18.dp.toPx(), 60.dp.toPx(), weight, ink)
        }
        val snoozed = alarm.snoozedUntil > now.toInstant().toEpochMilli()
        Row(Modifier.padding(start = 26.dp, end = 24.dp).offset(y = 80.dp).graphicsLayer { alpha = extras }, Arrangement.spacedBy(8.dp)) {
            Say(alarm.name, Modifier.weight(1f, false), weight = 650, color = ink, maxLines = 1)
            Say(
                if (snoozed) Instant.ofEpochMilli(alarm.snoozedUntil).atZone(ZoneId.systemDefault()).let { "Snoozed until ${clock(it.hour, it.minute, twelve)}" } else dayText(alarm.days, week),
                color = ink, maxLines = 1,
            )
        }
        Toggle(on, "${alarm.name} alarm", Modifier.align(Alignment.TopEnd).padding(end = 12.dp).offset(y = 34.dp).graphicsLayer { alpha = extras }) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onToggle(it)
        }
    }
}

fun hourText(hour: Int, twelve: Boolean) = if (twelve) twelveHour(hour).toString().padStart(2, ' ') else hour.toString().padStart(2, '0')

fun androidx.compose.ui.graphics.drawscope.DrawScope.smallTime(painter: DigitPainter, hour: Int, minute: Int, twelve: Boolean, left: Float, top: Float, size: Float, weight: Float, ink: androidx.compose.ui.graphics.Color) = with(painter) {
    val cell = size * CELL
    val middle = top + size * LINE / 2
    val hh = hourText(hour, twelve)
    val mm = minute.toString().padStart(2, '0')
    var x = left
    if (hh[0] != ' ') {
        glyph(hh.substring(0, 1), x + cell / 2, middle, size, weight, ink)
        x += cell
    }
    glyph(hh.substring(1), x + cell / 2, middle, size, weight, ink)
    x += cell
    val gap = size * .267f
    glyph(":", x + gap / 2, middle - size * .06f, size, weight, ink)
    x += gap
    glyph(mm.substring(0, 1), x + cell / 2, middle, size, weight, ink)
    glyph(mm.substring(1), x + cell * 1.5f, middle, size, weight, ink)
    if (twelve) glyph(if (hour < 12) "AM" else "PM", x + cell * 2 + size * .42f, middle + size * .222f, size * .37f, weight, ink)
}
