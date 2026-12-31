package com.flashchip.flashwear

import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

object WearBridgeClient {
    private const val TAG = "FlashWear_Wear"

    const val PATH_ALARM_START = "/flashwear/alarm_start"
    const val PATH_ALARM_STOP = "/flashwear/alarm_stop"
    const val PATH_ACTION_DISMISS = "/flashwear/action_dismiss"
    const val PATH_ACTION_SNOOZE = "/flashwear/action_snooze"
    const val PATH_DND_SET = "/flashwear/dnd_set"
    const val PATH_PING = "/flashwear/ping"
    const val PATH_PONG = "/flashwear/pong"

    const val PATH_CAM_OPEN = "/flashwear/cam_open"
    const val PATH_CAM_CLOSE = "/flashwear/cam_close"
    const val PATH_CAM_SHUTTER = "/flashwear/cam_shutter"
    const val PATH_CAM_RECORD = "/flashwear/cam_record"
    const val PATH_CAM_FLIP = "/flashwear/cam_flip"
    const val PATH_CAM_FLASH = "/flashwear/cam_flash"
    const val PATH_CAM_ZOOM = "/flashwear/cam_zoom"
    const val PATH_CAM_FRAME = "/flashwear/cam_frame"
    const val PATH_CAM_STATE = "/flashwear/cam_state"
    const val PATH_CAM_SAVED = "/flashwear/cam_saved"

    const val PATH_APK_TRANSFER = "/flashwear/apk_transfer"
    const val PATH_APK_STATUS = "/flashwear/apk_status"
    const val PATH_DIAG_REQUEST = "/flashwear/diag_request"
    const val PATH_DIAG_TRANSFER = "/flashwear/diag_transfer"
    const val PATH_GESTURE_CONFIG = "/flashwear/gesture_config"
    const val PATH_GESTURE_RECORD = "/flashwear/gesture_record"
    const val PATH_LIVE_LOG = "/flashwear/live_log"

    private const val PREFS_NAME = "flashwear_wear_prefs"
    private const val KEY_GESTURE_MODE = "gesture_mode"
    private const val KEY_GESTURE_SENS = "gesture_sens"

    private val eventLog = ArrayDeque<String>()

    fun logWatchEvent(msg: String) {
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        synchronized(eventLog) {
            eventLog.addFirst("[$time] $msg")
            while (eventLog.size > 40) eventLog.removeLast()
        }
    }

    fun getRecentEvents(): List<String> = synchronized(eventLog) { eventLog.toList() }

    fun getGestureMode(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GESTURE_MODE, GestureWakeService.MODE_OFF) ?: GestureWakeService.MODE_OFF

    fun getGestureSensitivity(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_GESTURE_SENS, 1)

    fun setGestureConfig(context: Context, mode: String, sens: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_GESTURE_MODE, mode)
            .putInt(KEY_GESTURE_SENS, sens.coerceIn(0, 2))
            .apply()
        logWatchEvent("Gestos -> $mode (sens=$sens)")
        GestureWakeService.syncServiceState(context)
    }

    fun sendDiagnosticReport(context: Context) {
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                if (nodes.isEmpty()) return@launch
                val reportBytes = WatchDiagnostics.buildReport(context).toByteArray(Charsets.UTF_8)
                val channelClient = Wearable.getChannelClient(context)
                for (node in nodes) {
                    val channel = channelClient.openChannel(node.id, PATH_DIAG_TRANSFER).await()
                    val os = channelClient.getOutputStream(channel).await()
                    os.use { it.write(reportBytes); it.flush() }
                    channelClient.close(channel).await()
                }
                _status.value = "Log enviado al móvil"
            } catch (e: Exception) {
                Log.e(TAG, "Error enviando diagnóstico", e)
                _status.value = "Error enviando log"
            }
        }
    }

    const val ACTION_STOP_RING = "com.flashchip.flashwear.ACTION_STOP_RING"
    const val CHANNEL_ID = "flashwear_alarm_channel"
    const val ALARM_NOTIFICATION_ID = 1001

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var lastRemoteDndAppliedAt: Long = 0L
    @Volatile private var lastRemoteDndValue: Boolean? = null

    private val _status = MutableStateFlow("Listo")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _phoneConnected = MutableStateFlow(false)
    val phoneConnected: StateFlow<Boolean> = _phoneConnected.asStateFlow()

    private val _isWatchDndOn = MutableStateFlow(false)
    val isWatchDndOn: StateFlow<Boolean> = _isWatchDndOn.asStateFlow()

    private val _camFrame = MutableStateFlow<Bitmap?>(null)
    val camFrame: StateFlow<Bitmap?> = _camFrame.asStateFlow()

    private val _camRecording = MutableStateFlow(false)
    val camRecording: StateFlow<Boolean> = _camRecording.asStateFlow()

    private val _camFlash = MutableStateFlow("AUTO")
    val camFlash: StateFlow<String> = _camFlash.asStateFlow()

    private val _camZoom = MutableStateFlow("1.0x")
    val camZoom: StateFlow<String> = _camZoom.asStateFlow()

    private val _camToast = MutableStateFlow("")
    val camToast: StateFlow<String> = _camToast.asStateFlow()

    fun updateCamFrame(bytes: ByteArray) {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
        _camFrame.value = bmp
    }

    fun clearCamFrame() {
        _camFrame.value = null
        _camRecording.value = false
        _camToast.value = ""
    }

    fun updateCamState(raw: String) {
        val parts = raw.split("|")
        if (parts.size >= 4) {
            _camRecording.value = parts[0] == "1"
            _camFlash.value = parts[2]
            _camZoom.value = parts[3]
        }
    }

    fun setCamToast(msg: String) {
        _camToast.value = msg
    }

    fun updateStatus(text: String) {
        _status.value = text
    }

    fun refreshLocalDnd(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val filter = nm.currentInterruptionFilter
        _isWatchDndOn.value = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    fun shouldIgnoreDndEcho(newDndOn: Boolean): Boolean {
        val now = System.currentTimeMillis()
        return lastRemoteDndValue == newDndOn && (now - lastRemoteDndAppliedAt) < 3000L
    }

    fun applyRemoteDndToWatch(context: Context, enableDnd: Boolean) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            _status.value = "Sin permiso DND"
            return
        }
        lastRemoteDndValue = enableDnd
        lastRemoteDndAppliedAt = System.currentTimeMillis()
        val targetFilter = if (enableDnd) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        try {
            nm.setInterruptionFilter(targetFilter)
            _isWatchDndOn.value = enableDnd
            _status.value = if (enableDnd) "DND ON (móvil)" else "DND OFF (móvil)"
        } catch (e: Exception) {
            Log.e(TAG, "Error aplicando DND en reloj", e)
            _status.value = "Error DND"
        }
    }

    fun onLocalWatchDndChanged(context: Context, enableDnd: Boolean) {
        _isWatchDndOn.value = enableDnd
        if (shouldIgnoreDndEcho(enableDnd)) return
        _status.value = if (enableDnd) "DND ON → móvil" else "DND OFF → móvil"
        sendToPhone(context, PATH_DND_SET, if (enableDnd) "1" else "0")
    }

    fun refreshConnection(context: Context) {
        refreshLocalDnd(context)
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                _phoneConnected.value = nodes.isNotEmpty()
                _status.value = if (nodes.isNotEmpty()) {
                    "Conectado: ${nodes.first().displayName}"
                } else {
                    "Móvil no conectado"
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error consultando nodos", e)
                _phoneConnected.value = false
                _status.value = "Error conexión"
            }
        }
    }

    fun sendToPhone(context: Context, path: String, payload: String = "") {
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                _phoneConnected.value = nodes.isNotEmpty()
                if (nodes.isEmpty()) {
                    _status.value = "Sin móvil conectado"
                    return@launch
                }
                val client = Wearable.getMessageClient(context)
                val bytes = payload.toByteArray(Charsets.UTF_8)
                for (node in nodes) {
                    client.sendMessage(node.id, path, bytes).await()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error enviando $path", e)
                _status.value = "Error envío"
            }
        }
    }

    fun cancelAlarmNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(ALARM_NOTIFICATION_ID)
    }
}
