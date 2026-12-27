package com.merqace.rise.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.merqace.rise.AppState
import com.merqace.rise.BuildConfig
import com.merqace.rise.Sounds
import com.merqace.rise.Store
import com.merqace.rise.UpdateState
import com.merqace.rise.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(state: AppState, top: Dp, bottom: Dp, work: CoroutineScope, onSound: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) = Column(
    modifier.fillMaxSize().background(Ink.Black).verticalScroll(rememberScrollState()).padding(top = top + 8.dp, bottom = bottom + 32.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(8.dp),
) {
    Box(Modifier.padding(start = 4.dp).press(onClick = onBack).size(48.dp).background(Ink.Card, CircleShape).semantics { contentDescription = "Back" }, Alignment.Center) { Icon(Glyph.Back, 22.dp) }
    Say("Settings", Modifier.padding(start = 12.dp, top = 12.dp, bottom = 16.dp), 40.sp, 600, line = 48.sp)

    Column(Modifier.fillMaxWidth().background(Ink.Card, RoundedCornerShape(32.dp)).padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 12.dp)) {
        Say("Clock format", Modifier.padding(start = 12.dp, bottom = 14.dp), weight = 600)
        BoxWithConstraints(Modifier.fillMaxWidth().height(92.dp)) {
            val half = maxWidth / 2
            val at by animateFloatAsState(if (state.twelve) 1f else 0f, bounce(380f), label = "format")
            Box(Modifier.offset { IntOffset((half * at).roundToPx(), 0) }.width(half).height(92.dp).background(Ink.Raised, RoundedCornerShape(22.dp)))
            Row(Modifier.fillMaxSize()) {
                Format("18:30", "24-hour", !state.twelve, Modifier.weight(1f)) { Store.update { it.copy(twelve = false) } }
                Format("6:30 PM", "12-hour", state.twelve, Modifier.weight(1f)) { Store.update { it.copy(twelve = true) } }
            }
        }
    }

    Row(
        Modifier.fillMaxWidth().press(scale = .98f, onClick = onSound).height(68.dp).background(Ink.Card, RoundedCornerShape(32.dp)).padding(start = 24.dp, end = 20.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Say("Sound for new alarms", weight = 600)
        Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
            Say(Sounds.name(state.defaultSound, state), Modifier.weight(1f, false), color = Ink.Grey, maxLines = 1)
            Icon(Glyph.Next, 18.dp, Ink.Grey)
        }
    }

    Row(Modifier.fillMaxWidth().height(68.dp).background(Ink.Card, RoundedCornerShape(32.dp)).padding(start = 24.dp, end = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Say("Vibrate when ringing", weight = 600)
        Toggle(state.vibrate, "Vibrate when ringing") { on -> Store.update { it.copy(vibrate = on) } }
    }

    Say("About", Modifier.padding(start = 12.dp, top = 24.dp, bottom = 6.dp), 24.sp, 600)
    About(work)
}

@Composable
private fun Format(sample: String, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color by animateColorAsState(if (on) Ink.White else Ink.Grey, tween(240), label = "format")
    Column(modifier.press(onClick = onClick).fillMaxSize().semantics { selected = on }, Arrangement.Center, Alignment.CenterHorizontally) {
        Say(sample, size = 28.sp, weight = 600, color = color)
        Say(label, color = color)
    }
}

@Composable
private fun About(work: CoroutineScope) {
    val update by Updates.state.collectAsState()
    val context = LocalContext.current
    val strong = update is UpdateState.Found || update is UpdateState.Ready
    val back by animateColorAsState(if (strong) Ink.White else Ink.Raised, tween(300), label = "button")
    val front by animateColorAsState(if (strong) Ink.Black else Ink.White, tween(300), label = "text")
    val loading = update as? UpdateState.Loading
    val filled by animateFloatAsState((loading?.percent ?: 0) / 100f, tween(if (loading == null) 0 else 200), label = "download")
    Column(Modifier.fillMaxWidth().background(Ink.Card, RoundedCornerShape(32.dp)).padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.SpaceBetween) {
            Say("Version", weight = 600)
            Say(BuildConfig.VERSION_NAME, color = Ink.Grey)
        }
        Say(
            when (val u = update) {
                UpdateState.Idle -> "Updates install right here."
                UpdateState.Checking -> "Looking for a new version."
                UpdateState.Latest -> "You have the latest version."
                UpdateState.Offline -> "Couldn't reach GitHub. Check your connection and try again."
                is UpdateState.Found -> "Version ${u.version} is available."
                is UpdateState.Loading -> "Getting version ${u.version}."
                is UpdateState.Ready -> "Version ${u.version} is ready. Your alarms stay."
            },
            Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp), color = Ink.Grey,
        )
        Box(
            Modifier.fillMaxWidth().press(scale = .98f, enabled = update != UpdateState.Checking && loading == null) {
                when (val u = update) {
                    is UpdateState.Found -> work.launch { Updates.download(context, u) }
                    is UpdateState.Ready -> Updates.install(context, u.file)
                    else -> work.launch { Updates.check() }
                }
            }.height(60.dp).clip(RoundedCornerShape(24.dp)).background(back).drawBehind { drawRect(Ink.Fill, size = Size(size.width * filled, size.height)) },
            Alignment.Center,
        ) {
            Say(
                when (update) {
                    UpdateState.Checking -> "Checking…"
                    is UpdateState.Found -> "Update"
                    is UpdateState.Loading -> "Downloading ${loading?.percent ?: 0}%"
                    is UpdateState.Ready -> "Install"
                    UpdateState.Offline -> "Try again"
                    else -> "Check for updates"
                },
                weight = 650, color = front,
            )
        }
    }
}
