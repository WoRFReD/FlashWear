package com.flashchip.flashwear

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlin.math.abs
import kotlin.math.sqrt

class GestureWakeService : Service(), SensorEventListener {

    companion object {
        private const val CHANNEL_ID = "flashwear_gesture_channel"
        private const val NOTIF_ID = 3003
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

    // Estado para Doble Giro (giroscopio o acelerómetro)
    private var lastTwistAt = 0L
    private var twistCount = 0

    // Estado para Sacudida + Inclinación (sacar de la manga y mirar)
    private var lastShakeAt = 0L
    private var lastWakeAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        startForegroundNotification()
        registerSensors()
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
            .setContentText("Escuchando gesto de encendido")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        startForeground(NOTIF_ID, notif)
    }

    private fun registerSensors() {
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        accel?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        gyro?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (powerManager.isInteractive) return // Solo actuar cuando la pantalla está apagada

        val now = System.currentTimeMillis()
        if (now - lastWakeAt < 2500L) return

        val mode = WearBridgeClient.getGestureMode(this)
        val sens = WearBridgeClient.getGestureSensitivity(this) // 0=Baja, 1=Media, 2=Alta

        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                if (mode == MODE_DOUBLE_TWIST || mode == MODE_BOTH) {
                    val rotX = abs(event.values[0])
                    val rotY = abs(event.values[1])
                    val peak = maxOf(rotX, rotY)
                    val threshold = when (sens) {
                        0 -> 7.5f
                        2 -> 4.5f
                        else -> 6.0f
                    }
                    if (peak > threshold) {
                        if (now - lastTwistAt in 180L..850L) {
                            twistCount++
                            if (twistCount >= 2) {
                                twistCount = 0
                                triggerScreenWake("Doble giro detectado (gyro=${"%.1f".format(peak)})")
                            }
                        } else if (now - lastTwistAt > 850L) {
                            twistCount = 1
                        }
                        lastTwistAt = now
                    }
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (mode == MODE_SHAKE_TILT || mode == MODE_BOTH) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val mag = sqrt(x * x + y * y + z * z)
                    val shakeThreshold = when (sens) {
                        0 -> 21.0f
                        2 -> 15.5f
                        else -> 18.0f
                    }
                    if (mag > shakeThreshold) {
                        lastShakeAt = now
                    } else if (now - lastShakeAt in 150L..900L) {
                        // Posición de mirar el reloj (esfera hacia arriba / inclinada hacia la cara)
                        if (z > 6.2f && abs(x) < 6.0f) {
                            lastShakeAt = 0L
                            triggerScreenWake("Sacudida + inclinación detectada")
                        }
                    }
                }
            }
        }
    }

    private fun triggerScreenWake(reason: String) {
        lastWakeAt = System.currentTimeMillis()
        WearBridgeClient.logWatchEvent(reason)
        try {
            @Suppress("DEPRECATION")
            val wl = powerManager.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "FlashWear:GestureWake"
            )
            wl.acquire(3000L)
        } catch (_: Exception) {
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        super.onDestroy()
    }
}
