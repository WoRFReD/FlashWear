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
    private val capturedBlocks = mutableListOf<String>()
    private var lastCaptureLabel = ""
    @Volatile private var isRecording = false

    fun getLastCaptureReport(): String {
        synchronized(capturedBlocks) {
            if (capturedBlocks.isEmpty()) return "(Sin captura de gesto grabada todavía)"
            return buildString {
                appendLine("Etiqueta: $lastCaptureLabel | Repeticiones: ${capturedBlocks.size}")
                capturedBlocks.forEachIndexed { idx, block ->
                    appendLine("--- Repetición #${idx + 1} ---")
                    appendLine(block)
                }
            }
        }
    }

    fun startCapture(context: Context, label: String, durationMs: Long = 2600L, repetitions: Int = 3) {
        if (isRecording) return
        isRecording = true
        lastCaptureLabel = label.ifBlank { "Gesto" }
        synchronized(capturedBlocks) { capturedBlocks.clear() }
        WearBridgeClient.logWatchEvent("Iniciando captura x$repetitions: $lastCaptureLabel")
        runSingleRepetition(context, 1, repetitions, durationMs)
    }

    private fun runSingleRepetition(context: Context, currentRep: Int, totalReps: Int, durationMs: Long) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        val samples = mutableListOf<String>()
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
                    samples.add(
                        String.format(
                            Locale.US,
                            "%d, %.2f, %.2f, %.2f, %.2f, %.2f, %.2f",
                            dt, ax, ay, az, gx, gy, gz
                        )
                    )
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        // 1 vibración = empieza esta repetición
        vibratePattern(context, longArrayOf(0, 120))
        WearBridgeClient.updateStatus("Gesto $currentRep/$totalReps...")

        accel?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        gyro?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }

        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed({
            sm.unregisterListener(listener)
            // 2 vibraciones = para esta repetición
            vibratePattern(context, longArrayOf(0, 75, 75, 75))
            val block = buildString {
                appendLine("t_ms, ax, ay, az, gx, gy, gz")
                samples.forEach { appendLine(it) }
            }
            synchronized(capturedBlocks) { capturedBlocks.add(block) }

            if (currentRep < totalReps) {
                WearBridgeClient.updateStatus("Pausa 1s ($currentRep/$totalReps)...")
                handler.postDelayed({
                    runSingleRepetition(context, currentRep + 1, totalReps, durationMs)
                }, 1100L)
            } else {
                isRecording = false
                WearBridgeClient.logWatchEvent("Captura x$totalReps terminada: $lastCaptureLabel")
                WearBridgeClient.updateStatus("Capturas x$totalReps -> enviando log")
                WearBridgeClient.sendDiagnosticReport(context)
            }
        }, durationMs)
    }

    private fun vibratePattern(context: Context, pattern: LongArray) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemServiceCompat(context)
            }
            vib?.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun getSystemServiceCompat(context: Context): Vibrator? =
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
}
