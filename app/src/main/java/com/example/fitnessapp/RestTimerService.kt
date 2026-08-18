package com.example.fitnessapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil

class RestTimerService : Service() {

    companion object {
        const val ACTION_START =
            "com.example.fitnessapp.action.START_REST_TIMER"

        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_EXERCISE_NAME = "exercise_name"

        private const val RUNNING_CHANNEL_ID =
            "rest_timer_running_v2"
        private const val FINISHED_CHANNEL_ID =
            "rest_timer_finished_v2"
        private const val NOTIFICATION_ID = 1001

        fun ensureNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

            val manager =
                context.getSystemService(NotificationManager::class.java)

            // 低重要性：运行时不会弹出短暂顶部横幅。
            val runningChannel = NotificationChannel(
                RUNNING_CHANNEL_ID,
                "组间休息运行状态",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保证组间休息计时在后台持续运行"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            // 高重要性：仅在倒计时真正结束时发出提醒。
            val finishedChannel = NotificationChannel(
                FINISHED_CHANNEL_ID,
                "组间休息结束提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "组间休息结束时提醒"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            manager.createNotificationChannel(runningChannel)
            manager.createNotificationChannel(finishedChannel)
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var overlayTimeText: TextView? = null
    private var overlayExerciseText: TextView? = null

    private var endElapsedTime = 0L
    private var endWallTime = 0L
    private var exerciseName = "当前动作"
    private var timerFinished = false

    private val updateRunnable = object : Runnable {
        override fun run() {
            val remainingMilliseconds =
                endElapsedTime - SystemClock.elapsedRealtime()

            if (remainingMilliseconds <= 0L) {
                finishTimer()
                return
            }

            val remainingSeconds = ceil(
                remainingMilliseconds / 1000.0
            ).toInt()

            updateOverlayText(remainingSeconds)
            handler.postDelayed(this, 250L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels(this)
        windowManager =
            getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        if (intent?.action != ACTION_START) {
            stopSelf()
            return START_NOT_STICKY
        }

        handler.removeCallbacks(updateRunnable)
        timerFinished = false

        val seconds = intent.getIntExtra(
            EXTRA_SECONDS,
            60
        ).coerceIn(1, 3600)

        exerciseName = intent.getStringExtra(
            EXTRA_EXERCISE_NAME
        )?.takeIf { it.isNotBlank() } ?: "当前动作"

        endElapsedTime =
            SystemClock.elapsedRealtime() + seconds * 1000L
        endWallTime =
            System.currentTimeMillis() + seconds * 1000L

        startForeground(
            NOTIFICATION_ID,
            buildRunningNotification()
        )

        showOverlay()
        updateOverlayText(seconds)
        handler.post(updateRunnable)

        return START_NOT_STICKY
    }

    private fun showOverlay() {
        removeOverlay()

        if (!Settings.canDrawOverlays(this)) return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(9), dp(18), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22).toFloat()
                setColor(Color.rgb(22, 24, 30))
                setStroke(dp(1), Color.rgb(255, 126, 38))
            }
            elevation = dp(10).toFloat()
        }

        overlayTimeText = TextView(this).apply {
            text = "休息 01:00"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        overlayExerciseText = TextView(this).apply {
            text = exerciseName
            setTextColor(Color.rgb(255, 153, 82))
            textSize = 11f
            maxLines = 1
            gravity = Gravity.CENTER
        }

        container.addView(overlayTimeText)
        container.addView(overlayExerciseText)

        val windowType = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(54)
        }

        try {
            windowManager.addView(container, params)
            overlayView = container
        } catch (_: Exception) {
            overlayView = null
        }
    }

    private fun updateOverlayText(seconds: Int) {
        val minutes = seconds / 60
        val remainder = seconds % 60

        overlayTimeText?.text = String.format(
            "休息 %02d:%02d",
            minutes,
            remainder
        )
        overlayExerciseText?.text = exerciseName
    }

    private fun buildRunningNotification(): Notification {
        val pendingIntent = createOpenAppPendingIntent(0)

        val builder = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ) {
            Notification.Builder(this, RUNNING_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("组间休息中")
            .setContentText("$exerciseName · 悬浮计时进行中")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setPriority(Notification.PRIORITY_LOW)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setWhen(endWallTime)
            .setUsesChronometer(true)
            .setShowWhen(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setChronometerCountDown(true)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(
                Notification.FOREGROUND_SERVICE_IMMEDIATE
            )
        }

        return builder.build()
    }

    private fun finishTimer() {
        if (timerFinished) return
        timerFinished = true

        handler.removeCallbacks(updateRunnable)
        removeOverlay()
        VibrationHelper.vibrateRestFinished(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }

        showFinishedNotification()
        stopSelf()
    }

    private fun showFinishedNotification() {
        val builder = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ) {
            Notification.Builder(this, FINISHED_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("组间休息结束")
            .setContentText("休息完成，开始下一组训练吧！")
            .setContentIntent(createOpenAppPendingIntent(1))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_HIGH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()

        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification)
    }

    private fun createOpenAppPendingIntent(
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        return PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun removeOverlay() {
        val view = overlayView ?: return

        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
            // 窗口已经被系统移除时无需再次处理。
        }

        overlayView = null
        overlayTimeText = null
        overlayExerciseText = null
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateRunnable)
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
