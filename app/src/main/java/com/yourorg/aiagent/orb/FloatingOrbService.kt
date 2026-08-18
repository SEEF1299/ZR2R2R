package com.yourorg.aiagent.orb

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewTreeLifecycleOwner
import androidx.lifecycle.ViewTreeViewModelStoreOwner
import androidx.lifecycle.LifecycleOwner
import androidx.savedstate.ViewTreeSavedStateRegistryOwner
import com.yourorg.aiagent.MainActivity
import com.yourorg.aiagent.R
import kotlin.math.abs

/**
 * A floating bubble the user can tap to jump into the chat, or drag to
 * reposition. It does NOT read other apps' screen content and does NOT
 * inject taps into other apps — it is purely a launcher shortcut, same
 * category as Messenger's chat heads.
 */
class FloatingOrbService : Service() {

    private lateinit var windowManager: WindowManager
    private var orbView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, buildNotification())
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        addOrb()
    }

    private fun addOrb() {
        val params = WindowManager.LayoutParams(
            72.dpToPx(), 72.dpToPx(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 40; y = 300 }

        val composeView = ComposeView(this).apply {
            // Manually wire lifecycle owners since this View isn't hosted by an Activity.
            val lifecycleOwner = SimpleLifecycleOwner()
            ViewTreeLifecycleOwner.set(this, lifecycleOwner)
            ViewTreeViewModelStoreOwner.set(this) { androidx.lifecycle.ViewModelStore() }
            ViewTreeSavedStateRegistryOwner.set(this, lifecycleOwner)
            setContent { OrbBubble() }
        }

        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f; var dragging = false
        composeView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y
                    touchX = event.rawX; touchY = event.rawY; dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt(); val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) dragging = true
                    params.x = startX + dx; params.y = startY + dy
                    windowManager.updateViewLayout(composeView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) openChat()
                    true
                }
                else -> false
            }
        }

        windowManager.addView(composeView, params)
        orbView = composeView
    }

    private fun openChat() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onDestroy() {
        orbView?.let { runCatching { windowManager.removeView(it) } }
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val channelId = "orb_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Floating Assistant", NotificationManager.IMPORTANCE_MIN)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("AI Agent bubble active")
            .setSmallIcon(R.drawable.ic_orb_notification)
            .setOngoing(true)
            .build()
    }

    private fun Int.dpToPx(): Int = (this * resources.displayMetrics.density).toInt()
}

@Composable
private fun OrbBubble() {
    Box(
        Modifier.size(64.dp).background(Color(0xCC76B900), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text("AI", color = Color.Black)
    }
}

/** Minimal lifecycle owner so ComposeView can run outside an Activity/Fragment. */
private class SimpleLifecycleOwner : LifecycleOwner,
    androidx.savedstate.SavedStateRegistryOwner {
    private val lifecycleRegistry = androidx.lifecycle.LifecycleRegistry(this)
    private val savedStateRegistryController = androidx.savedstate.SavedStateRegistryController.create(this)
    override val lifecycle get() = lifecycleRegistry
    override val savedStateRegistry get() = savedStateRegistryController.savedStateRegistry
    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
    }
}
