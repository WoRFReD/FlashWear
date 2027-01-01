package com.flashchip.flashwear

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class GestureWakeService : Service(), SensorEventListener {

    companion object {
        private const val CHANNEL_ID = "flashwear_gesture_channel"
        private const val WAKE_CHANNEL_ID = "flashwear_instant_wake_channel"
        private const val NOTIF_ID = 3003
        const val WAKE_NOTIF_ID = 3009
        private const val SENSOR_TYPE_WRIST_TILT = 26 // wrist_tilt_gesture (wakeUp=true, 0.01mA)
        const val MODE_OFF = "OFF"
        const val MODE_DOUBLE_TWIST = "DOUBLE_TWIST"
        const val MODE_SHAKE_TILT = "SHAKE_TILT"
        const val MODE_BOTH = "BOTH"

        fun syncServiceState(context: Context) {
            val mode = WearBridgeClient.getGestureMode(context)
            val intent = Intent(context, GestureWakeService::class.java)
            if (mode == MODE_OFF) {
                context.stopService(intent)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }

    private lateinit var sensorManager: SensorManager
    private lateinit var powerManager: PowerManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var activeWindowWakeLock: PowerManager.WakeLock? = null
    private var isActiveWindowOpen = false

    private var lastGx = 0f
    private var lastGz = 0f

    private var twistStage = 0
    private var twistStageAt = 0L

    private var lastWakeAt = 0L

    private val closeWindowRunnable = Runnable {
        closeActiveSensorWindow()
    }

    // Cerrar sensores de inmediato si la pantalla se enciende por botón o notificación
    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON) {
                closeActiveSensorWindow()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOnReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenOnReceiver, filter)
        }
        startForegroundNotification()
        registerWakeUpTrigger()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = WearBridgeClient.getGestureMode(this)
        if (mode == MODE_OFF) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(CHANNEL_ID, "Gestos de pantalla", NotificationManager.IMPORTANCE_MIN)
        nm.createNotificationChannel(ch)
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("FlashWear Gestos")
            .setContentText("Bajo consumo activo (0.01 mA)")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        startForeground(NOTIF_ID, notif)
    }

    private fun registerWakeUpTrigger() {
        val tiltWakeUp = sensorManager.getDefaultSensor(SENSOR_TYPE_WRIST_TILT, true)
            ?: sensorManager.getSensorList(Sensor.TYPE_ALL).firstOrNull { it.type == SENSOR_TYPE_WRIST_TILT }

        if (tiltWakeUp != null) {
            sensorManager.registerListener(this, tiltWakeUp, SensorManager.SENSOR_DELAY_NORMAL)
            WearBridgeClient.logWatchEvent("Sensor wake-up registrado: ${tiltWakeUp.name} (${tiltWakeUp.power}mA)")
        } else {
            WearBridgeClient.logWatchEvent("Sin sensor type=26, usando sensores continuos")
            openActiveSensorWindow(autoClose = false)
        }
    }

    private fun openActiveSensorWindow(autoClose: Boolean = true) {
        if (powerManager.isInteractive) return
        val now = System.currentTimeMillis()
        if (now - lastWakeAt < 2500L) return

        mainHandler.removeCallbacks(closeWindowRunnable)

        if (!isActiveWindowOpen) {
            isActiveWindowOpen = true
            twistStage = 0
            LiveGestureLogger.add("WINDOW_OPEN (1.6s 50Hz GYRO)")

            try {
                if (activeWindowWakeLock == null) {
                    activeWindowWakeLock = powerManager.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "FlashWear:GestureWindow"
                    )
                }
                // WakeLock ligeramente mayor (2.4s) que la ventana (1.6s) para garantizar que closeWindowRunnable siempre se ejecute
                if (activeWindowWakeLock?.isHeld == false) {
                    activeWindowWakeLock?.acquire(2400L)
                }
            } catch (_: Exception) {
            }

            // Solo giroscopio (0.07 mA, 50 Hz) durante 1.6s con cierre garantizado (sin acelerómetro: 78% menos consumo)
            val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
            gyro?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }

        if (autoClose) {
            mainHandler.postDelayed(closeWindowRunnable, 1600L)
        }
    }

    private fun closeActiveSensorWindow() {
        mainHandler.removeCallbacks(closeWindowRunnable)
        if (!isActiveWindowOpen) return
        isActiveWindowOpen = false
        LiveGestureLogger.add("WINDOW_CLOSE")

        val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        gyro?.let { sensorManager.unregisterListener(this, it) }

        try {
            if (activeWindowWakeLock?.isHeld == true) {
                activeWindowWakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun extendActiveWindow() {
        if (!isActiveWindowOpen) return
        mainHandler.removeCallbacks(closeWindowRunnable)
        try {
            if (activeWindowWakeLock?.isHeld == true) {
                activeWindowWakeLock?.release()
            }
            activeWindowWakeLock?.acquire(1800L)
        } catch (_: Exception) {
        }
        mainHandler.postDelayed(closeWindowRunnable, 1200L)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val now = System.currentTimeMillis()

        if (event.sensor.type == SENSOR_TYPE_WRIST_TILT) {
            val ds = LiveGestureLogger.getDisplayStateName(this)
            LiveGestureLogger.add("TILT_WAKEUP (type=26) | interactive=${powerManager.isInteractive} display=$ds")
            if (!powerManager.isInteractive && (now - lastWakeAt >= 2500L)) {
                openActiveSensorWindow(autoClose = true)
            }
            return
        }

        if (powerManager.isInteractive) {
            closeActiveSensorWindow()
            return
        }
        if (now - lastWakeAt < 2500L) return

        val mode = WearBridgeClient.getGestureMode(this)
        val sens = WearBridgeClient.getGestureSensitivity(this) // 0=Baja, 1=Media, 2=Alta

        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            lastGx = event.values[0]
            lastGz = event.values[2]
            if (kotlin.math.abs(lastGx) > 5.0f || kotlin.math.abs(lastGz) > 3.5f) {
                LiveGestureLogger.add("GYRO gx=${"%.1f".format(lastGx)} gz=${"%.1f".format(lastGz)} stage=$twistStage")
            }
            if (mode != MODE_OFF) {
                processDoubleTwist(lastGx, now, sens)
            }
        }
    }

    private fun processDoubleTwist(gx: Float, now: Long, sens: Int) {
        // Solo despierta al completar el giro HACIA TU CARA (gx > +thresh) tras un giro hacia atrás (gx < -thresh).
        // Así nunca se enciende mientras giras la muñeca hacia atrás ni al levantarla normalmente.
        val thresh = when (sens) {
            0 -> 11.5f
            2 -> 6.5f
            else -> 9.0f
        }

        if (twistStage > 0 && now - twistStageAt > 700L) {
            twistStage = 0
        }

        when (twistStage) {
            0 -> if (gx < -thresh) {
                // Fase 1: giro hacia atrás (alejando la esfera)
                twistStage = 1
                twistStageAt = now
                extendActiveWindow()
            }
            1 -> if (gx > thresh && (now - twistStageAt >= 50L)) {
                // Fase 2: giro de vuelta hacia tu cara -> encender pantalla al instante
                twistStage = 0
                triggerScreenWake("Doble giro (gx=+${"%.1f".format(gx)})")
            }
        }
    }

    private fun triggerScreenWake(reason: String) {
        lastWakeAt = System.currentTimeMillis()
        WearBridgeClient.logWatchEvent("WAKE -> $reason")
        LiveGestureLogger.add("TRIGGER_WAKE -> $reason | before display=${LiveGestureLogger.getDisplayStateName(this)}")

        // 1º: Disparar fullScreenIntent MIENTRAS la pantalla sigue apagada para que Android SIEMPRE lance WakeScreenActivity a brillo completo
        try {
            val intent = Intent(this, WakeScreenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            val pi = PendingIntent.getActivity(
                this,
                WAKE_NOTIF_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(WAKE_CHANNEL_ID, "Despertar pantalla", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setBypassDnd(true)
            }
            nm.createNotificationChannel(ch)
            val notif = NotificationCompat.Builder(this, WAKE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("FlashWear")
                .setContentText("Despertando pantalla")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSilent(true)
                .setAutoCancel(true)
                .setTimeoutAfter(600L)
                .setFullScreenIntent(pi, true)
                .build()
            nm.notify(WAKE_NOTIF_ID, notif)
            try { startActivity(intent) } catch (_: Exception) {}
        } catch (e: Exception) {
            LiveGestureLogger.add("WAKE_ACTIVITY_ERR: ${e.message}")
        }

        // 2º: Respaldo con SCREEN_BRIGHT_WAKE_LOCK para asegurar brillo completo inmediato
        try {
            @Suppress("DEPRECATION")
            val wl = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "FlashWear:GestureWake"
            )
            wl.acquire(4000L)
        } catch (_: Exception) {
        }

        closeActiveSensorWindow()

        mainHandler.postDelayed({
            LiveGestureLogger.add("AFTER_WAKE (+600ms) | interactive=${powerManager.isInteractive} display=${LiveGestureLogger.getDisplayStateName(this)}")
        }, 600L)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        closeActiveSensorWindow()
        try { unregisterReceiver(screenOnReceiver) } catch (_: Exception) {}
        sensorManager.unregisterListener(this)
        super.onDestroy()
    }
}
