package com.flashchip.flashwear

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.Locale

object GestureRecorder {
    private val capturedSamples = mutableListOf<String>()
    private var lastCaptureLabel = ""
    @Volatile private var isRecording = false

    fun getLastCaptureReport(): String {
        synchronized(capturedSamples) {
            if (capturedSamples.isEmpty()) return "(Sin captura de gesto grabada todavía)"
            return buildString {
                appendLine("Etiqueta: $lastCaptureLabel | Muestras: ${capturedSamples.size}")
                appendLine("t_ms, ax, ay, az, gx, gy, gz")
                capturedSamples.forEach { appendLine(it) }
            }
        }
    }

    fun startCapture(context: Context, label: String, durationMs: Long = 3200L) {
        if (isRecording) return
        isRecording = true
        lastCaptureLabel = label.ifBlank { "Gesto" }
        synchronized(capturedSamples) { capturedSamples.clear() }

        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        val startTime = System.currentTimeMillis()
        var lastSampleTime = 0L
        var ax = 0f; var ay = 0f; var az = 0f
        var gx = 0f; var gy = 0f; var gz = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> {
                        ax = event.values[0]; ay = event.values[1]; az = event.values[2]
                    }
                    Sensor.TYPE_GYROSCOPE -> {
                        gx = event.values[0]; gy = event.values[1]; gz = event.values[2]
                    }
                }
                val now = System.currentTimeMillis()
                if (now - lastSampleTime >= 40L) {
                    lastSampleTime = now
                    val dt = now - startTime
                    val line = String.format(
                        Locale.US,
                        "%d, %.2f, %.2f, %.2f, %.2f, %.2f, %.2f",
                        dt, ax, ay, az, gx, gy, gz
                    )
                    synchronized(capturedSamples) { capturedSamples.add(line) }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        vibratePattern(context, longArrayOf(0, 120))
        WearBridgeClient.updateStatus("Grabando gesto (${durationMs / 1000}s)...")
        WearBridgeClient.logWatchEvent("Iniciando captura de gesto: $lastCaptureLabel")

        accel?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        gyro?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }

        Handler(Looper.getMainLooper()).postDelayed({
            sm.unregisterListener(listener)
            isRecording = false
            vibratePattern(context, longArrayOf(0, 80, 80, 80))
            WearBridgeClient.logWatchEvent("Captura terminada: ${capturedSamples.size} muestras")
            WearBridgeClient.updateStatus("Gesto capturado -> enviando log")
            WearBridgeClient.sendDiagnosticReport(context)
        }, durationMs)
    }

    private fun vibratePattern(context: Context, pattern: LongArray) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vib.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Exception) {
        }
    }
}
