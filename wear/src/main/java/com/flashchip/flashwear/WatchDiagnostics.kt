package com.flashchip.flashwear

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WatchDiagnostics {
    fun buildReport(context: Context): String {
        val sb = StringBuilder()
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val bat = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        sb.appendLine("=== FLASHWEAR DIAGNOSTICO RELOJ ===")
        sb.appendLine("Fecha: $now")
        sb.appendLine("Modelo: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine("Build: ${Build.DISPLAY}")
        sb.appendLine("Bateria: $bat%")
        sb.appendLine("Permiso DND: ${nm.isNotificationPolicyAccessGranted}")
        sb.appendLine("Permiso Instalar APKs: ${context.packageManager.canRequestPackageInstalls()}")
        sb.appendLine("Modo Gestos: ${WearBridgeClient.getGestureMode(context)} (sens=${WearBridgeClient.getGestureSensitivity(context)})")
        sb.appendLine()

        sb.appendLine("=== EVENTOS RECIENTES RELOJ ===")
        WearBridgeClient.getRecentEvents().forEach { sb.appendLine(it) }
        sb.appendLine()

        sb.appendLine("=== LOG EN VIVO (PANTALLA / TILT / PICOS / WAKE) ===")
        sb.appendLine(LiveGestureLogger.getReport())
        sb.appendLine()

        sb.appendLine("=== CAPTURA DE GESTO PERSONALIZADO ===")
        sb.appendLine(GestureRecorder.getLastCaptureReport())
        sb.appendLine()

        sb.appendLine("=== SENSORES HARDWARE (wakeUp / consumo mA) ===")
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensors = sm.getSensorList(Sensor.TYPE_ALL)
        sb.appendLine("Total sensores: ${sensors.size}")
        for (s in sensors) {
            sb.appendLine("  [type=${s.type}] ${s.name} | wakeUp=${s.isWakeUpSensor} | power=${s.power}mA | maxFifo=${s.fifoMaxEventCount}")
        }
        sb.appendLine()

        sb.appendLine("=== PAQUETES INSTALADOS (Samsung / Health / Bixby / Otros) ===")
        val pkgs = context.packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
            .map { it.packageName }
            .sorted()
        sb.appendLine("Total paquetes: ${pkgs.size}")
        val interesting = pkgs.filter {
            it.contains("samsung", true) || it.contains("shealth", true) ||
                it.contains("health", true) || it.contains("bixby", true) ||
                it.contains("sec.", true) || it.contains("fitness", true) ||
                it.contains("sleep", true) || it.contains("flashchip", true)
        }
        sb.appendLine("Paquetes Samsung/Salud/Bixby (${interesting.size}):")
        interesting.forEach { sb.appendLine("  - $it") }

        return sb.toString()
    }
}
