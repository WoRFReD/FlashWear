package com.flashchip.flashwear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LiveGestureLogger {
    @Volatile var isLogging: Boolean = false
        private set

    private val entries = mutableListOf<String>()
    private var screenReceiver: BroadcastReceiver? = null

    fun start(context: Context) {
        if (isLogging) return
        synchronized(entries) { entries.clear() }
        isLogging = true

        val appCtx = context.applicationContext
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val dispState = getDisplayStateName(appCtx)
        add("START | mode=${WearBridgeClient.getGestureMode(appCtx)} sens=${WearBridgeClient.getGestureSensitivity(appCtx)} | interactive=${pm.isInteractive} display=$dispState")

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val p = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
                val ds = getDisplayStateName(appCtx)
                add("SYSTEM $action | interactive=${p.isInteractive} display=$ds")
            }
        }
        screenReceiver = rx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appCtx.registerReceiver(rx, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appCtx.registerReceiver(rx, filter)
        }
        WearBridgeClient.updateStatus("Grabando log en vivo...")
    }

    fun stopAndSend(context: Context) {
        if (!isLogging) {
            WearBridgeClient.sendDiagnosticReport(context)
            return
        }
        val appCtx = context.applicationContext
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
        add("STOP | interactive=${pm.isInteractive} display=${getDisplayStateName(appCtx)}")
        isLogging = false
        try {
            screenReceiver?.let { appCtx.unregisterReceiver(it) }
        } catch (_: Exception) {
        }
        screenReceiver = null
        WearBridgeClient.updateStatus("Log parado -> enviando...")
        WearBridgeClient.sendDiagnosticReport(appCtx)
    }

    fun add(msg: String) {
        if (!isLogging) return
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        synchronized(entries) {
            entries.add("[$ts] $msg")
            if (entries.size > 1500) entries.removeAt(0)
        }
    }

    fun getDisplayStateName(context: Context): String {
        return try {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            when (dm.getDisplay(Display.DEFAULT_DISPLAY)?.state) {
                Display.STATE_OFF -> "OFF"
                Display.STATE_ON -> "ON"
                Display.STATE_DOZE -> "DOZE"
                Display.STATE_DOZE_SUSPEND -> "DOZE_SUSPEND"
                else -> "OTHER"
            }
        } catch (_: Exception) {
            "UNK"
        }
    }

    fun getReport(): String {
        synchronized(entries) {
            if (entries.isEmpty()) return "(Sin log en vivo grabado)"
            return entries.joinToString("\n")
        }
    }
}
