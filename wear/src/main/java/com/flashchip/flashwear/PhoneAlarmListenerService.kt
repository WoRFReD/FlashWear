package com.flashchip.flashwear

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileOutputStream

class PhoneAlarmListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WearBridgeClient.PATH_ALARM_START -> {
                val raw = String(messageEvent.data, Charsets.UTF_8)
                val parts = raw.split("|", limit = 2)
                val title = parts.getOrNull(0)?.ifBlank { "Alarma" } ?: "Alarma"
                val subtitle = parts.getOrNull(1).orEmpty()
                triggerWatchAlarm(title, subtitle)
            }
            WearBridgeClient.PATH_ALARM_STOP -> {
                WearBridgeClient.cancelAlarmNotification(this)
                val stopIntent = Intent(WearBridgeClient.ACTION_STOP_RING).setPackage(packageName)
                sendBroadcast(stopIntent)
                WearBridgeClient.updateStatus("Alarma detenida")
            }
            WearBridgeClient.PATH_DND_SET -> {
                val payload = String(messageEvent.data, Charsets.UTF_8).trim()
                val enable = payload == "1" || payload.equals("true", ignoreCase = true)
                WearBridgeClient.applyRemoteDndToWatch(this, enable)
            }
            WearBridgeClient.PATH_PONG -> {
                WearBridgeClient.updateStatus("Conexión OK (Pong)")
            }
            WearBridgeClient.PATH_CAM_FRAME -> {
                WearBridgeClient.updateCamFrame(messageEvent.data)
            }
            WearBridgeClient.PATH_CAM_STATE -> {
                WearBridgeClient.updateCamState(String(messageEvent.data, Charsets.UTF_8))
            }
            WearBridgeClient.PATH_CAM_SAVED -> {
                WearBridgeClient.setCamToast(String(messageEvent.data, Charsets.UTF_8))
            }
            WearBridgeClient.PATH_DIAG_REQUEST -> {
                WearBridgeClient.logWatchEvent("Diagnóstico solicitado por el móvil")
                WearBridgeClient.sendDiagnosticReport(this)
            }
            WearBridgeClient.PATH_GESTURE_CONFIG -> {
                val raw = String(messageEvent.data, Charsets.UTF_8)
                val parts = raw.split("|")
                val mode = parts.getOrNull(0) ?: GestureWakeService.MODE_OFF
                val sens = parts.getOrNull(1)?.toIntOrNull() ?: 1
                WearBridgeClient.setGestureConfig(this, mode, sens)
                WearBridgeClient.updateStatus("Gestos: $mode")
            }
            WearBridgeClient.PATH_GESTURE_RECORD -> {
                val label = String(messageEvent.data, Charsets.UTF_8).ifBlank { "Gesto" }
                GestureRecorder.startCapture(this, label, 2600L, 3)
            }
            WearBridgeClient.PATH_LIVE_LOG -> {
                val cmd = String(messageEvent.data, Charsets.UTF_8).trim()
                if (cmd == "START") {
                    LiveGestureLogger.start(this)
                } else {
                    LiveGestureLogger.stopAndSend(this)
                }
            }
        }
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        super.onChannelOpened(channel)
        if (channel.path == WearBridgeClient.PATH_APK_TRANSFER) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    WearBridgeClient.updateStatus("Recibiendo APK...")
                    val apkFile = File(cacheDir, "FlashWear-wear-update.apk")
                    if (apkFile.exists()) apkFile.delete()
                    val cc = Wearable.getChannelClient(this@PhoneAlarmListenerService)
                    val ins = cc.getInputStream(channel).await()
                    ins.use { input ->
                        FileOutputStream(apkFile).use { fos ->
                            val buf = ByteArray(16384)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                fos.write(buf, 0, read)
                            }
                            fos.flush()
                        }
                    }
                    try { cc.close(channel).await() } catch (_: Exception) {}

                    if (apkFile.exists() && apkFile.length() > 100_000L) {
                        WearBridgeClient.updateStatus("Abriendo instalador...")
                        WearBridgeClient.sendToPhone(this@PhoneAlarmListenerService, WearBridgeClient.PATH_APK_STATUS, "OK")
                        launchApkInstallerWithWake(apkFile)
                    } else {
                        WearBridgeClient.updateStatus("APK incompleta")
                        WearBridgeClient.sendToPhone(this@PhoneAlarmListenerService, WearBridgeClient.PATH_APK_STATUS, "ERR:APK incompleta")
                    }
                } catch (e: Exception) {
                    WearBridgeClient.updateStatus("Error recibiendo APK")
                    WearBridgeClient.sendToPhone(this@PhoneAlarmListenerService, WearBridgeClient.PATH_APK_STATUS, "ERR:${e.message}")
                }
            }
        }
    }

    private fun launchApkInstallerWithWake(apkFile: File) {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "FlashWear:InstallWake"
            )
            wl.acquire(4000L)
        } catch (_: Exception) {
        }

        val uri: Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val pi = PendingIntent.getActivity(
            this,
            4004,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel("flashwear_update_ch", "Actualizaciones FlashWear", NotificationManager.IMPORTANCE_HIGH)
        nm.createNotificationChannel(ch)
        val notif = NotificationCompat.Builder(this, "flashwear_update_ch")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Actualizar FlashWear")
            .setContentText("Toca para instalar la nueva versión")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .build()
        nm.notify(4004, notif)

        try {
            startActivity(installIntent)
        } catch (_: Exception) {
        }
    }

    private fun triggerWatchAlarm(title: String, subtitle: String) {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "FlashWear:AlarmWakeLock"
            )
            wl.acquire(5_000L)
        } catch (_: Exception) {
        }

        val ringIntent = Intent(this, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmRingActivity.EXTRA_TITLE, title)
            putExtra(AlarmRingActivity.EXTRA_SUBTITLE, subtitle)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            0,
            ringIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            WearBridgeClient.CHANNEL_ID,
            "Alarmas sincronizadas",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alertas de alarma recibidas desde el móvil"
            enableVibration(true)
            setBypassDnd(true)
        }
        nm.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, WearBridgeClient.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle.ifBlank { "Alarma sonando en el móvil" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .build()

        nm.notify(WearBridgeClient.ALARM_NOTIFICATION_ID, notification)

        try {
            startActivity(ringIntent)
        } catch (_: Exception) {
        }
    }
}
