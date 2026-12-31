package com.flashchip.flashwear

import android.app.ActivityOptions
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class WearActionListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        FlashWearState.initPrefs(this)
        when (messageEvent.path) {
            FlashWearState.PATH_ACTION_DISMISS -> {
                val pi = FlashWearState.dismissIntent
                if (pi != null) {
                    triggerPendingIntent(pi, "PARAR")
                    FlashWearState.clearActiveAlarm()
                } else {
                    FlashWearState.logEvent("Reloj pidió PARAR (modo prueba o sin alarma activa)")
                }
            }
            FlashWearState.PATH_ACTION_SNOOZE -> {
                val pi = FlashWearState.snoozeIntent
                if (pi != null) {
                    triggerPendingIntent(pi, "POSPONER")
                    FlashWearState.clearActiveAlarm()
                } else {
                    FlashWearState.logEvent("Reloj pidió POSPONER (modo prueba o sin alarma activa)")
                }
            }
            FlashWearState.PATH_DND_SET -> {
                val payload = String(messageEvent.data, Charsets.UTF_8).trim()
                val enable = payload == "1" || payload.equals("true", ignoreCase = true)
                FlashWearState.applyRemoteDndToPhone(this, enable)
            }
            FlashWearState.PATH_PING -> {
                FlashWearState.logEvent("Ping recibido del reloj")
                FlashWearState.sendToWatch(this, FlashWearState.PATH_PONG, "ok")
            }
            FlashWearState.PATH_APK_STATUS -> {
                val st = String(messageEvent.data, Charsets.UTF_8)
                if (st == "OK") {
                    FlashWearState.logEvent("✅ Reloj recibió la APK y abrió el instalador")
                } else {
                    FlashWearState.logEvent("Estado APK reloj: $st")
                }
            }
            FlashWearState.PATH_CAM_OPEN -> {
                FlashWearState.logEvent("Abriendo cámara remota desde el reloj")
                openCameraActivity()
            }
            FlashWearState.PATH_CAM_CLOSE,
            FlashWearState.PATH_CAM_SHUTTER,
            FlashWearState.PATH_CAM_RECORD,
            FlashWearState.PATH_CAM_FLIP,
            FlashWearState.PATH_CAM_FLASH,
            FlashWearState.PATH_CAM_ZOOM -> {
                val arg = String(messageEvent.data, Charsets.UTF_8)
                val cmdIntent = Intent(FlashWearState.ACTION_CAM_COMMAND).apply {
                    setPackage(packageName)
                    putExtra(FlashWearState.EXTRA_CAM_CMD, messageEvent.path)
                    putExtra(FlashWearState.EXTRA_CAM_ARG, arg)
                }
                sendBroadcast(cmdIntent)
            }
        }
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        super.onChannelOpened(channel)
        if (channel.path == FlashWearState.PATH_DIAG_TRANSFER) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val cc = Wearable.getChannelClient(this@WearActionListenerService)
                    val watchText = cc.getInputStream(channel).await().bufferedReader(Charsets.UTF_8).use { it.readText() }
                    cc.close(channel).await()
                    val fullReport = buildString {
                        appendLine("=== FLASHWEAR DIAGNOSTICO MOVIL ===")
                        appendLine("Modelo movil: ${Build.MANUFACTURER} ${Build.MODEL}")
                        appendLine("Android movil: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                        appendLine("Ultimo evento movil: ${FlashWearState.lastEvent.value}")
                        appendLine()
                        append(watchText)
                    }
                    val res = WearApkPusher.saveDiagnosticTxtToDownloads(this@WearActionListenerService, fullReport)
                    res.onSuccess { (path, uri) ->
                        FlashWearState.setLastDiagUri(uri)
                        FlashWearState.logEvent("Log guardado en $path")
                    }.onFailure {
                        FlashWearState.logEvent("Error guardando log: ${it.message}")
                    }
                } catch (e: Exception) {
                    FlashWearState.logEvent("Error recibiendo log del reloj: ${e.message}")
                }
            }
        }
    }

    private fun openCameraActivity() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "FlashWear:CamWakeLock"
            )
            wl.acquire(4_000L)
        } catch (_: Exception) {
        }

        val intent = Intent(this, CameraRemoteActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pi = PendingIntent.getActivity(
            this,
            200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val chId = "flashwear_cam_channel"
        val ch = NotificationChannel(chId, "Cámara remota", NotificationManager.IMPORTANCE_HIGH)
        nm.createNotificationChannel(ch)

        val notif = NotificationCompat.Builder(this, chId)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("FlashWear Cámara Remota")
            .setContentText("Control activo desde el Galaxy Watch")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .build()
        nm.notify(2002, notif)

        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun triggerPendingIntent(pi: PendingIntent, label: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val opts = ActivityOptions.makeBasic()
                opts.pendingIntentBackgroundActivityStartMode =
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                pi.send(this, 0, null, null, null, null, opts.toBundle())
            } else {
                pi.send()
            }
            FlashWearState.logEvent("Acción $label ejecutada desde el reloj")
        } catch (e: Exception) {
            try {
                pi.send()
                FlashWearState.logEvent("Acción $label ejecutada (fallback)")
            } catch (e2: Exception) {
                FlashWearState.logEvent("Error ejecutando $label: ${e2.message}")
            }
        }
    }
}
