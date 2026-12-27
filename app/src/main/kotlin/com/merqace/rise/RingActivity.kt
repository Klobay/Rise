package com.merqace.rise

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import android.graphics.Color
import com.merqace.rise.ui.RingScreen

class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 27) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        if (RingService.ringing.value == null) return finishAndRemoveTask()
        setContent { RingScreen(onClose = ::finishAndRemoveTask) }
    }

    override fun onResume() {
        super.onResume()
        visible = true
        if (RingService.ringing.value != null) RingService.send(this, RingService.SEEN)
    }

    override fun onPause() {
        visible = false
        super.onPause()
    }

    companion object {
        var visible = false
            private set
    }
}
