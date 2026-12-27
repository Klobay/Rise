package com.merqace.rise.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.merqace.rise.Alarm
import com.merqace.rise.Player
import com.merqace.rise.Scheduler
import com.merqace.rise.Store
import com.merqace.rise.weekFrom
import java.time.ZonedDateTime
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Themed(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalHanken provides remember { hanken(context) },
        LocalDigits provides remember { DigitPainter(context) },
        LocalDensity provides Density(density.density, density.fontScale.coerceIn(.9f, 1.15f)),
        content = content,
    )
}

@Composable
fun BoxWithConstraintsScope.rememberFrame(): Frame {
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val top = bars.getTop(density).toFloat()
    val bottom = bars.getBottom(density).toFloat()
    val w = constraints.maxWidth.toFloat()
    val h = constraints.maxHeight.toFloat()
    return remember(w, h, top, bottom, density) { Frame(w, h, top, bottom, density.density) }
}

@Composable
fun RiseApp() = Themed {
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.Black)) {
        val frame = rememberFrame()
        val u = frame.unit
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val state by Store.state.collectAsState()
        val player = remember { Player(context.applicationContext) }
        val list = rememberLazyListState()
        val week = remember { weekFrom(WeekFields.of(Locale.getDefault()).firstDayOfWeek) }
        val top = (frame.top / u).dp
        val bottom = (frame.bottom / u).dp

        var now by remember { mutableStateOf(ZonedDateTime.now()) }
        var notice by remember { mutableStateOf<Notice?>(null) }
        var noticeHeight by remember { mutableIntStateOf(0) }
        var editing by remember { mutableStateOf<Editing?>(null) }
        var draftSound by remember { mutableStateOf("") }
        var sheet by remember { mutableStateOf<Boolean?>(null) }
        var settings by remember { mutableStateOf(false) }
        val box = remember { Animatable(0f) }
        val panel = remember { Animatable(0f) }

        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notice = missing(context) }
        LifecycleResumeEffect(Unit) {
            now = ZonedDateTime.now()
            notice = missing(context)
            onPauseOrDispose { }
        }
        LaunchedEffect(Unit) {
            while (true) {
                delay(60_000 - System.currentTimeMillis() % 60_000 + 20)
                now = ZonedDateTime.now()
            }
        }
        LaunchedEffect(state.alarms) { now = ZonedDateTime.now() }

        fun tile(id: Int): Rect {
            val i = Store.state.value.alarms.indexOfFirst { it.id == id }.coerceAtLeast(0)
            val step = TileStep.value * u
            val scrolled = list.firstVisibleItemIndex * step + list.firstVisibleItemScrollOffset
            val y = frame.top + HeaderHeight.value * u + noticeHeight + i * step - scrolled
            return Rect(12 * u, y, frame.width - 12 * u, y + TileHeight.value * u)
        }

        val plus = Rect(frame.width / 2 - 36 * u, frame.height - frame.bottom - 98 * u, frame.width / 2 + 36 * u, frame.height - frame.bottom - 26 * u)

        fun edit(alarm: Alarm, from: Rect, isNew: Boolean) {
            if (editing != null || panel.value > 0f) return
            draftSound = alarm.sound
            scope.launch { box.snapTo(0f) }
            editing = Editing(alarm, from, isNew)
        }

        fun showSettings(open: Boolean) {
            settings = open
            scope.launch { panel.animateTo(if (open) 1f else 0f, tween(if (open) 480 else 380, easing = Slide)) }
        }

        Home(
            state, now, week, editing?.alarm?.id, list, top, bottom, notice.takeIf { state.alarms.isNotEmpty() }, { noticeHeight = it },
            onOpen = { edit(it, tile(it.id), false) },
            onToggle = { alarm, on -> Store.change(alarm.id) { it.copy(on = on, snoozedUntil = 0) } },
            onAdd = { edit(Alarm(Store.nextId(), 7, 0, emptySet(), "", state.defaultSound, 10, true), plus, true) },
            onSettings = { if (editing == null) showSettings(true) },
            modifier = Modifier.graphicsLayer {
                val b = box.value.coerceIn(0f, 1f)
                val s = lerp(1f, .92f, b)
                scaleX = s; scaleY = s
                translationX = -panel.value * size.width * .28f
                alpha = lerp(1f, .35f, maxOf(b, panel.value))
            },
        )

        if (settings || panel.value > 0f) {
            PredictiveBackHandler(settings && sheet == null) { progress ->
                try {
                    progress.collect { panel.snapTo(1 - it.progress * .3f) }
                    showSettings(false)
                } catch (e: CancellationException) {
                    showSettings(true)
                    throw e
                }
            }
            SettingsScreen(state, top, bottom, scope, { sheet = false }, { showSettings(false) }, Modifier.graphicsLayer { translationX = (1 - panel.value) * size.width })
        }

        editing?.let { e ->
            key(e.alarm.id) {
                Editor(
                    e, state, frame, week, box, player, draftSound,
                    onSound = { sheet = true }, sheetOpen = sheet != null,
                    onSave = { alarm ->
                        Store.put(alarm)
                        if (Build.VERSION.SDK_INT >= 33 && !notified(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                        val i = Store.state.value.alarms.indexOfFirst { it.id == alarm.id }
                        val y = tile(alarm.id)
                        if (y.top < frame.top + HeaderHeight.value * u || y.bottom > plus.top - 16 * u) list.scrollToItem(maxOf(0, i - 2))
                        withFrameNanos { }
                        tile(alarm.id)
                    },
                    onDelete = { Store.remove(e.alarm.id) },
                    onClosed = { editing = null },
                )
            }
        }

        sheet?.let { forAlarm ->
            SoundSheet(
                state, if (forAlarm) draftSound else state.defaultSound, player, top, bottom,
                onPick = { id -> if (forAlarm) draftSound = id else Store.update { it.copy(defaultSound = id) } },
                onClosed = { sheet = null },
            )
        }
    }
}

private fun notified(context: Context) = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

private fun missing(context: Context): Notice? {
    val self = Uri.parse("package:${context.packageName}")
    fun open(intent: Intent) = { runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; Unit }
    return when {
        !Scheduler.allowed(context) && Build.VERSION.SDK_INT >= 31 ->
            Notice("Rise can't ring on time without the alarms permission.", "Allow", open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self)))
        !notified(context) ->
            Notice("Allow notifications so alarms can show on the lock screen.", "Allow", open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)))
        Build.VERSION.SDK_INT >= 34 && !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() ->
            Notice("Allow full screen alerts so alarms can cover the lock screen.", "Allow", open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, self)))
        else -> null
    }
}
