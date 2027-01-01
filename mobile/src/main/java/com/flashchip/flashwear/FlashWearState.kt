package com.flashchip.flashwear

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FlashWearState {
    private const val TAG = "FlashWear_Mobile"
    private const val PREFS_NAME = "flashwear_prefs"
    private const val KEY_DND_SYNC_ENABLED = "dnd_sync_enabled"
    private const val KEY_ALARM_SYNC_ENABLED = "alarm_sync_enabled"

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

    private const val KEY_GESTURE_MODE = "gesture_mode"
    private const val KEY_GESTURE_SENS = "gesture_sens"

    const val ACTION_CAM_COMMAND = "com.flashchip.flashwear.ACTION_CAM_COMMAND"
    const val EXTRA_CAM_CMD = "cmd"
    const val EXTRA_CAM_ARG = "arg"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile var activeAlarmKey: String? = null
    @Volatile var dismissIntent: PendingIntent? = null
    @Volatile var snoozeIntent: PendingIntent? = null

    @Volatile private var lastRemoteDndAppliedAt: Long = 0L
    @Volatile private var lastRemoteDndValue: Boolean? = null

    private val _lastEvent = MutableStateFlow("Esperando alarmas o cambios de No molestar...")
    val lastEvent: StateFlow<String> = _lastEvent.asStateFlow()

    private val _connectedNodes = MutableStateFlow<List<String>>(emptyList())
    val connectedNodes: StateFlow<List<String>> = _connectedNodes.asStateFlow()

    private val _dndSyncEnabled = MutableStateFlow(true)
    val dndSyncEnabled: StateFlow<Boolean> = _dndSyncEnabled.asStateFlow()

    private val _alarmSyncEnabled = MutableStateFlow(true)
    val alarmSyncEnabled: StateFlow<Boolean> = _alarmSyncEnabled.asStateFlow()

    private val _isPhoneDndOn = MutableStateFlow(false)
    val isPhoneDndOn: StateFlow<Boolean> = _isPhoneDndOn.asStateFlow()

    private val _gestureMode = MutableStateFlow("OFF")
    val gestureMode: StateFlow<String> = _gestureMode.asStateFlow()

    private val _gestureSens = MutableStateFlow(1)
    val gestureSens: StateFlow<Int> = _gestureSens.asStateFlow()

    private val _lastDiagUri = MutableStateFlow<android.net.Uri?>(null)
    val lastDiagUri: StateFlow<android.net.Uri?> = _lastDiagUri.asStateFlow()

    fun setLastDiagUri(uri: android.net.Uri?) {
        _lastDiagUri.value = uri
    }

    fun setGestureConfig(context: Context, mode: String, sens: Int) {
        _gestureMode.value = mode
        _gestureSens.value = sens
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_GESTURE_MODE, mode)
            .putInt(KEY_GESTURE_SENS, sens)
            .apply()
        sendToWatch(context, PATH_GESTURE_CONFIG, "$mode|$sens")
    }

    fun initPrefs(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _dndSyncEnabled.value = prefs.getBoolean(KEY_DND_SYNC_ENABLED, true)
        _alarmSyncEnabled.value = prefs.getBoolean(KEY_ALARM_SYNC_ENABLED, true)
        _gestureMode.value = prefs.getString(KEY_GESTURE_MODE, "OFF") ?: "OFF"
        _gestureSens.value = prefs.getInt(KEY_GESTURE_SENS, 1)
        refreshLocalDndState(context)
    }

    fun setAlarmSyncEnabled(context: Context, enabled: Boolean) {
        _alarmSyncEnabled.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ALARM_SYNC_ENABLED, enabled).apply()
        logEvent("Sincronización Alarmas: ${if (enabled) "ACTIVADA" else "DESACTIVADA"}")
    }

    fun setDndSyncEnabled(context: Context, enabled: Boolean) {
        _dndSyncEnabled.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DND_SYNC_ENABLED, enabled).apply()
        logEvent("Sincronización No molestar: ${if (enabled) "ACTIVADA" else "DESACTIVADA"}")
    }

    fun refreshLocalDndState(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val filter = nm.currentInterruptionFilter
        _isPhoneDndOn.value = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    fun shouldIgnoreDndEcho(newDndOn: Boolean): Boolean {
        val now = System.currentTimeMillis()
        return lastRemoteDndValue == newDndOn && (now - lastRemoteDndAppliedAt) < 3000L
    }

    fun applyRemoteDndToPhone(context: Context, enableDnd: Boolean) {
        if (!_dndSyncEnabled.value) {
            logEvent("DND desde reloj ignorado (sincronización desactivada)")
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            logEvent("Sin permiso No molestar en el móvil para aplicar DND=$enableDnd")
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
            _isPhoneDndOn.value = enableDnd
            logEvent("No molestar ${if (enableDnd) "ACTIVADO" else "DESACTIVADO"} desde el reloj")
        } catch (e: Exception) {
            logEvent("Error aplicando No molestar: ${e.message}")
        }
    }

    fun onLocalPhoneDndChanged(context: Context, enableDnd: Boolean) {
        _isPhoneDndOn.value = enableDnd
        if (!_dndSyncEnabled.value) return
        if (shouldIgnoreDndEcho(enableDnd)) return
        logEvent("No molestar móvil → ${if (enableDnd) "ON" else "OFF"} (enviando al reloj)")
        sendToWatch(context, PATH_DND_SET, if (enableDnd) "1" else "0")
    }

    fun logEvent(msg: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        Log.d(TAG, msg)
        _lastEvent.value = "[$time] $msg"
    }

    fun setActiveAlarm(key: String, dismiss: PendingIntent?, snooze: PendingIntent?) {
        activeAlarmKey = key
        dismissIntent = dismiss
        snoozeIntent = snooze
    }

    fun clearActiveAlarm() {
        activeAlarmKey = null
        dismissIntent = null
        snoozeIntent = null
    }

    fun refreshConnectedNodes(context: Context) {
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                _connectedNodes.value = nodes.map { "${it.displayName} (${it.id.take(6)})" }
            } catch (e: Exception) {
                Log.e(TAG, "Error consultando nodos Wear OS", e)
                _connectedNodes.value = emptyList()
            }
        }
    }

    fun sendBytesToWatch(context: Context, path: String, bytes: ByteArray) {
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                if (nodes.isEmpty()) return@launch
                val client = Wearable.getMessageClient(context)
                for (node in nodes) {
                    client.sendMessage(node.id, path, bytes).await()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun sendToWatch(context: Context, path: String, payload: String = "") {
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                _connectedNodes.value = nodes.map { "${it.displayName} (${it.id.take(6)})" }
                if (nodes.isEmpty()) {
                    logEvent("Sin reloj conectado para enviar $path")
                    return@launch
                }
                val client = Wearable.getMessageClient(context)
                val bytes = payload.toByteArray(Charsets.UTF_8)
                for (node in nodes) {
                    client.sendMessage(node.id, path, bytes).await()
                }
                logEvent("Enviado ${path.substringAfterLast('/')} al reloj")
            } catch (e: Exception) {
                Log.e(TAG, "Error enviando $path", e)
                logEvent("Error enviando ${path.substringAfterLast('/')}: ${e.message}")
            }
        }
    }
}
