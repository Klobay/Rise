package com.merqace.rise.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.merqace.rise.AppState
import com.merqace.rise.Player
import com.merqace.rise.Sounds
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

private val RowHeight = 60.dp

@Composable
fun SoundSheet(state: AppState, selected: String, player: Player, top: Dp, bottom: Dp, onPick: (String) -> Unit, onClosed: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val hidden = remember { Animatable(1f) }
    var playing by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var tall by remember { mutableStateOf(1f) }
    var closing by remember { mutableStateOf(false) }

    fun listen(id: String) {
        player.play(id, rising = false)
        playing = id
    }

    fun quiet() {
        player.stop()
        playing = null
    }

    fun close() {
        if (closing) return
        closing = true
        quiet()
        scope.launch {
            hidden.animateTo(1f, tween(320, easing = Slide))
            onClosed()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            val added = Sounds.import(context, uri)
            loading = false
            problem = added == null
            if (added != null) {
                onPick(added.id)
                listen(added.id)
            }
        }
    }

    LaunchedEffect(Unit) { hidden.animateTo(0f, bounce(300f)) }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    BackHandler { close() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = .6f * (1 - hidden.value).coerceIn(0f, 1f) }.background(Ink.Black)
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close") { close() }
        )
        Column(
            Modifier.fillMaxSize().padding(top = top + 96.dp)
                .offset { IntOffset(0, max(-30.dp.toPx(), hidden.value * (constraintsHeight(tall))).roundToInt()) }
                .graphicsLayer { tall = size.height }
                .background(Ink.Sheet, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
                .clickable(remember { MutableInteractionSource() }, null) { }
        ) {
            Column(
                Modifier.fillMaxWidth().draggable(
                    rememberDraggableState { dy -> scope.launch { hidden.snapTo((hidden.value + dy / tall).coerceIn(0f, 1f)) } }, Orientation.Vertical,
                    onDragStopped = { speed -> if (hidden.value > .22f || speed > 1400f) close() else scope.launch { hidden.animateTo(0f, bounce(300f)) } },
                )
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(40.dp, 5.dp).background(Ink.Fill, RoundedCornerShape(3.dp)))
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp).height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Say("Sound", size = 24.sp, weight = 600)
                    Box(Modifier.press { close() }.height(48.dp).padding(horizontal = 14.dp), Alignment.Center) { Say("Done", weight = 650) }
                }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = bottom + 40.dp)) {
                val ids = Sounds.builtIn.map { it.id } + state.sounds.map { it.id }
                val at = ids.indexOf(selected).coerceAtLeast(0)
                val slide by animateDpAsState(RowHeight * at, bounce(380f), label = "slide")
                Box {
                    Box(Modifier.offset { IntOffset(0, slide.roundToPx()) }.fillMaxWidth().height(RowHeight).background(Ink.Raised, RoundedCornerShape(22.dp)))
                    Column {
                        ids.forEach { id ->
                            val own = state.sounds.any { it.id == id }
                            SoundRow(Sounds.name(id, state), id == selected, id == playing, {
                                problem = false
                                if (playing == id) quiet() else {
                                    onPick(id)
                                    listen(id)
                                }
                            }, if (own) ({
                                if (playing == id) quiet()
                                Sounds.delete(context, id)
                                if (selected == id) onPick(Sounds.builtIn.first().id)
                            }) else null)
                        }
                    }
                }
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().press(scale = .98f, enabled = !loading) { problem = false; quiet(); runCatching { picker.launch(arrayOf("audio/*", "application/ogg")) } }
                        .height(RowHeight).background(Ink.Card, RoundedCornerShape(22.dp)).padding(horizontal = 20.dp),
                    Arrangement.SpaceBetween, Alignment.CenterVertically,
                ) {
                    Say(if (loading) "Adding…" else "Add your own sound", size = 19.sp, weight = 600)
                    Icon(Glyph.Plus, 20.dp)
                }
                if (problem) Say("Rise can't play that file. Pick an MP3, M4A, OGG, FLAC or WAV under 60 MB.", Modifier.padding(horizontal = 20.dp, vertical = 14.dp), color = Ink.Grey)
            }
        }
    }
}

private fun constraintsHeight(tall: Float) = if (tall > 1f) tall else 4000f

@Composable
private fun SoundRow(name: String, chosen: Boolean, playing: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)?) {
    val lift by animateFloatAsState(if (chosen) 1f else 0f, tween(200), label = "chosen")
    Row(
        Modifier.fillMaxWidth().height(RowHeight).clip(RoundedCornerShape(22.dp))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick).semantics { selected = chosen }.padding(start = 20.dp, end = if (onDelete == null) 20.dp else 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Say(name, Modifier.weight(1f), 19.sp, if (lift > .5f) 650 else 450, maxLines = 1)
        if (playing) Bars()
        if (onDelete != null) Box(Modifier.press(onClick = onDelete).size(48.dp).semantics { contentDescription = "Delete $name" }, Alignment.Center) { Icon(Glyph.Bin, 20.dp, Ink.Grey) }
    }
}

@Composable
private fun Bars() {
    val phase by rememberInfiniteTransition(label = "bars").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    Canvas(Modifier.size(20.dp, 22.dp)) {
        val w = 4.dp.toPx()
        listOf(2 to 0f, 3 to .3f, 2 to .55f).forEachIndexed { i, (speed, shift) ->
            val h = size.height * (.62f + .36f * sin((phase * speed + shift) * 2 * PI).toFloat())
            drawRoundRect(Ink.White, Offset(i * 2 * w, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}
