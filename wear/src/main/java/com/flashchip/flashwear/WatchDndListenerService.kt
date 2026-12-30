package com.flashchip.flashwear

import android.app.NotificationManager
import android.service.notification.NotificationListenerService

class WatchDndListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        WearBridgeClient.refreshLocalDnd(this)
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        super.onInterruptionFilterChanged(interruptionFilter)
        if (interruptionFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return
        val dndOn = interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        WearBridgeClient.onLocalWatchDndChanged(this, dndOn)
    }
}
