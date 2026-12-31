package com.bruna.assistant.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.bruna.assistant.BrunaApp
import com.bruna.assistant.MainActivity
import com.bruna.assistant.R
import com.bruna.assistant.data.AssistantPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

class BrunaOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var bubbleView: TextView? = null
    private var statusBadge: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        setupFloatingBubble()
        observeAgentState()
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingBubble() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val orbSizePx = (60 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val status = TextView(this).apply {
            text = ""
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC241427"))
                cornerRadius = 16 * density
                setStroke((1 * density).toInt(), Color.parseColor("#88F08CA2"))
            }
            visibility = View.GONE
        }

        val orb = TextView(this).apply {
            text = "B"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            paint.isFakeBoldText = true
            elevation = 8 * density
            background = createOrbDrawable(Color.parseColor("#E97D96"), Color.parseColor("#F7B298"))
        }

        val orbParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx).apply {
            topMargin = (4 * density).toInt()
        }
        container.addView(status)
        container.addView(orb, orbParams)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (220 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var downTime = 0L
        var moved = false

        orb.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    downTime = System.currentTimeMillis()
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        wm.updateViewLayout(container, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val heldMs = System.currentTimeMillis() - downTime
                    if (!moved) {
                        if (heldMs > 650) {
                            val openIntent = Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(openIntent)
                        } else {
                            val app = application as BrunaApp
                            app.agent.toggleVoiceInteraction()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        wm.addView(container, params)
        rootView = container
        bubbleView = orb
        statusBadge = status
        layoutParams = params
    }

    private fun observeAgentState() {
        val agent = (application as BrunaApp).agent
        scope.launch {
            combine(agent.phase, agent.statusLabel) { phase, label -> phase to label }
                .collect { (phase, label) ->
                    val orb = bubbleView ?: return@collect
                    val badge = statusBadge ?: return@collect

                    when (phase) {
                        AssistantPhase.IDLE -> {
                            orb.text = "B"
                            orb.background = createOrbDrawable(
                                Color.parseColor("#E97D96"),
                                Color.parseColor("#F7B298")
                            )
                            badge.visibility = View.GONE
                        }
                        AssistantPhase.LISTENING -> {
                            orb.text = "●"
                            orb.background = createOrbDrawable(
                                Color.parseColor("#FF5C8A"),
                                Color.parseColor("#FFB36B")
                            )
                            badge.text = "Ouvindo..."
                            badge.visibility = View.VISIBLE
                        }
                        AssistantPhase.THINKING,
                        AssistantPhase.ACTING -> {
                            orb.text = "…"
                            orb.background = createOrbDrawable(
                                Color.parseColor("#B56CE6"),
                                Color.parseColor("#F08CA2")
                            )
                            badge.text = label.take(26)
                            badge.visibility = View.VISIBLE
                        }
                        AssistantPhase.SPEAKING -> {
                            orb.text = "♪"
                            orb.background = createOrbDrawable(
                                Color.parseColor("#47C794"),
                                Color.parseColor("#7FE0B8")
                            )
                            badge.text = "Bruna falando"
                            badge.visibility = View.VISIBLE
                        }
                    }
                }
        }
    }

    private fun createOrbDrawable(startColor: Int, endColor: Int): GradientDrawable {
        val density = resources.displayMetrics.density
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(startColor, endColor)
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke((2 * density).toInt(), Color.parseColor("#CCFFF5F7"))
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Bolha Flutuante da Bruna",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantém o botão flutuante da assistente Bruna disponível sobre outros apps."
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, BrunaOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bruna_launcher)
            .setContentTitle("Bruna pronta na tela")
            .setContentText("Toque na bolha flutuante para falar com a Bruna em qualquer app.")
            .setContentIntent(openPending)
            .addAction(0, "Fechar bolha", stopPending)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        scope.cancel()
        try {
            rootView?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {
        }
        rootView = null
    }

    companion object {
        private const val CHANNEL_ID = "bruna_overlay_channel"
        private const val NOTIFICATION_ID = 3001
        private const val ACTION_STOP = "com.bruna.assistant.STOP_OVERLAY"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, BrunaOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BrunaOverlayService::class.java))
        }
    }
}
