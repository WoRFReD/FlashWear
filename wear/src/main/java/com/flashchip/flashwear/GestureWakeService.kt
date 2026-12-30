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

    // Últimos valores de sensores
    private var lastAx = 0f
    private var lastAy = 0f
    private var lastAz = 0f
    private var lastGx = 0f
    private var lastGz = 0f

    // Máquina de estados calibrada para DOBLE GIRO (gx: - -> + -> - -> + en <850ms)
    // 0 = esperando 1er giro neg, 1 = esperando 1er giro pos, 2 = esperando 2o giro neg, 3 = esperando 2o giro pos
    private var twistStage = 0
    private var twistStageAt = 0L

    // Máquina de estados calibrada para SACUDIDA MANGA (ax < -9.5 + gx > 7 + gz > 4.5 -> mirar esfera ay > 3.5 & az > 4.5)
    private var sleeveImpulseAt = 0L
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
            .setContentText("Escuchando gesto calibrado")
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
        if (powerManager.isInteractive) return

        val now = System.currentTimeMillis()
        if (now - lastWakeAt < 2500L) return

        val mode = WearBridgeClient.getGestureMode(this)
        val sens = WearBridgeClient.getGestureSensitivity(this) // 0=Baja, 1=Media, 2=Alta

        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                lastGx = event.values[0]
                lastGz = event.values[2]

                if (mode == MODE_DOUBLE_TWIST || mode == MODE_BOTH) {
                    processDoubleTwist(lastGx, now, sens)
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lastAx = event.values[0]
                lastAy = event.values[1]
                lastAz = event.values[2]

                if (mode == MODE_SHAKE_TILT || mode == MODE_BOTH) {
                    processSleeveShake(now, sens)
                }
            }
        }
    }

    private fun processDoubleTwist(gx: Float, now: Long, sens: Int) {
        // Calibrado con capturas reales: picos en gx de -8..-20 y +20..+29 rad/s en ~550ms
        val negThresh = when (sens) {
            0 -> -10.5f
            2 -> -5.5f
            else -> -7.5f
        }
        val posThresh = when (sens) {
            0 -> 15.0f
            2 -> 8.5f
            else -> 11.5f
        }

        if (twistStage > 0 && now - twistStageAt > 500L) {
            twistStage = 0
        }

        when (twistStage) {
            0 -> if (gx < negThresh) {
                twistStage = 1
                twistStageAt = now
            }
            1 -> if (gx > posThresh) {
                twistStage = 2
                twistStageAt = now
            }
            2 -> if (gx < negThresh) {
                twistStage = 3
                twistStageAt = now
            }
            3 -> if (gx > posThresh) {
                twistStage = 0
                triggerScreenWake("Doble giro calibrado (gx=${"%.1f".format(gx)})")
            }
        }
    }

    private fun processSleeveShake(now: Long, sens: Int) {
        // Calibrado con capturas reales de Sacudida Manga:
        // Fase 1: tirón seco ax < -9.5..-12 + gx > 7..10 + gz > 4.5..6
        // Fase 2 (en 180..1000ms): posición natural mirando la esfera: ay > 3.5, az > 4.5, ax en [-5.5, 2.0]
        val axThresh = when (sens) {
            0 -> -12.5f
            2 -> -7.5f
            else -> -9.5f
        }
        val gxThresh = when (sens) {
            0 -> 9.0f
            2 -> 5.0f
            else -> 7.0f
        }
        val gzThresh = when (sens) {
            0 -> 5.5f
            2 -> 3.0f
            else -> 4.2f
        }

        if (lastAx < axThresh && lastGx > gxThresh && lastGz > gzThresh) {
            sleeveImpulseAt = now
        } else if (sleeveImpulseAt > 0L) {
            val dt = now - sleeveImpulseAt
            if (dt > 1100L) {
                sleeveImpulseAt = 0L
            } else if (dt >= 180L && lastAy > 3.5f && lastAz > 4.5f && lastAx in -5.5f..2.0f) {
                sleeveImpulseAt = 0L
                triggerScreenWake("Sacudida manga calibrada (dt=${dt}ms)")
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
