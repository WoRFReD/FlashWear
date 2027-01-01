package com.flashchip.flashwear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Rearranca automáticamente el servicio de gestos tras actualizar la APK o reiniciar el reloj.
 */
class BootAndUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            GestureWakeService.syncServiceState(context.applicationContext)
        }
    }
}
