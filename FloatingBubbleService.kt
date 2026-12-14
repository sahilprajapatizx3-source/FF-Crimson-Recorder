package com.ffrecorder.crimson.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var isPausedLocal = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startOverlayForeground()
        showFloatingBubble()
    }

    private fun startOverlayForeground() {
        val channelId = "ff_floating_bubble_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "FF Floating Controls",
                NotificationManager.IMPORTANCE_MIN
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notif = NotificationCompat.Builder(this, channelId)
            .setContentTitle("FF Crimson Overlay")
            .setContentText("Pause, Mark Clutch, or Stop in-game")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                2002,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(2002, notif)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFloatingBubble() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 300
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(22, 12, 22, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60A0A0D"))
                cornerRadius = 60f
                setStroke(4, Color.parseColor("#FF1E38"))
            }
        }

        val pauseBtn = TextView(this).apply {
            text = "❚❚"
            setTextColor(Color.parseColor("#FFB020"))
            textSize = 12f
            setPadding(8, 4, 16, 4)
            setOnClickListener {
                isPausedLocal = !isPausedLocal
                text = if (isPausedLocal) "▶" else "❚❚"
                startService(
                    Intent(this@FloatingBubbleService, GameplayRecorderService::class.java).apply {
                        action = GameplayRecorderService.ACTION_PAUSE_RESUME
                    }
                )
                Toast.makeText(
                    this@FloatingBubbleService,
                    if (isPausedLocal) "Paused (Lobby Rest)" else "Recording Resumed",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        val markBtn = TextView(this).apply {
            text = "🔥 KILL"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(8, 4, 16, 4)
            setOnClickListener {
                startService(
                    Intent(this@FloatingBubbleService, GameplayRecorderService::class.java).apply {
                        action = GameplayRecorderService.ACTION_MARK_HIGHLIGHT
                    }
                )
                Toast.makeText(this@FloatingBubbleService, "Clutch Timestamp Saved!", Toast.LENGTH_SHORT).show()
            }
        }

        val stopBtn = TextView(this).apply {
            text = "■ STOP"
            setTextColor(Color.parseColor("#FF1E38"))
            textSize = 12f
            setPadding(8, 4, 8, 4)
            setOnClickListener {
                startService(
                    Intent(this@FloatingBubbleService, GameplayRecorderService::class.java).apply {
                        action = GameplayRecorderService.ACTION_STOP
                    }
                )
                stopSelf()
            }
        }

        container.addView(pauseBtn)
        container.addView(markBtn)
        container.addView(stopBtn)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }

        bubbleView = container
        windowManager.addView(container, params)
    }

    override fun onDestroy() {
        bubbleView?.let {
            if (it.isAttachedToWindow) {
                windowManager.removeView(it)
            }
        }
        super.onDestroy()
    }
}
