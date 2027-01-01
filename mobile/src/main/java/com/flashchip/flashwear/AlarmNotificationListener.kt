package com.flashchip.flashwear

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class AlarmNotificationListener : NotificationListenerService() {

    private val clockPackages = setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.motorola.timeweatherwidget",
        "com.sec.android.app.clockpackage"
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        FlashWearState.initPrefs(this)
        FlashWearState.logEvent("Servicio conectado (Alarmas + No molestar)")
        FlashWearState.refreshConnectedNodes(this)
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        super.onInterruptionFilterChanged(interruptionFilter)
        FlashWearState.initPrefs(this)
        if (interruptionFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return
        val dndOn = interruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        FlashWearState.onLocalPhoneDndChanged(this, dndOn)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        FlashWearState.initPrefs(this)
        if (!FlashWearState.alarmSyncEnabled.value) return
        val notification = sbn.notification ?: return

        val isClockPkg = sbn.packageName in clockPackages
        val isAlarmCategory = notification.category == Notification.CATEGORY_ALARM
        if (!isClockPkg && !isAlarmCategory) return

        val actions = notification.actions ?: emptyArray()
        val hasFullScreen = notification.fullScreenIntent != null

        var snoozePi: PendingIntent? = null
        var dismissPi: PendingIntent? = null

        for (action in actions) {
            val label = action.title?.toString()?.lowercase()?.trim().orEmpty()
            when {
                label.contains("pospon") || label.contains("snooze") || label.contains("aplaz") || label.contains("later") -> {
                    snoozePi = action.actionIntent
                }
                label.contains("deten") || label.contains("dismiss") || label.contains("parar") ||
                    label.contains("descart") || label.contains("apagar") || label.contains("stop") -> {
                    dismissPi = action.actionIntent
                }
            }
        }

        val looksLikeRinging = hasFullScreen ||
            (isAlarmCategory && (snoozePi != null || dismissPi != null || actions.isNotEmpty())) ||
            (snoozePi != null && dismissPi != null)

        if (!looksLikeRinging) return

        if (actions.size >= 2) {
            if (snoozePi == null && dismissPi != null) {
                snoozePi = actions.firstOrNull { it.actionIntent != dismissPi }?.actionIntent
            } else if (dismissPi == null && snoozePi != null) {
                dismissPi = actions.firstOrNull { it.actionIntent != snoozePi }?.actionIntent
            } else if (snoozePi == null && dismissPi == null) {
                snoozePi = actions[0].actionIntent
                dismissPi = actions[1].actionIntent
            }
        } else if (actions.size == 1 && dismissPi == null && snoozePi == null) {
            dismissPi = actions[0].actionIntent
        }

        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            .ifEmpty { "Alarma" }
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        val alreadyActive = FlashWearState.activeAlarmKey == sbn.key
        FlashWearState.setActiveAlarm(sbn.key, dismissPi, snoozePi)

        if (!alreadyActive) {
            FlashWearState.logEvent("Alarma detectada: $title ($text)")
            FlashWearState.sendToWatch(this, FlashWearState.PATH_ALARM_START, "$title|$text")
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (FlashWearState.activeAlarmKey == sbn.key) {
            FlashWearState.clearActiveAlarm()
            FlashWearState.logEvent("Alarma finalizada en el móvil")
            FlashWearState.sendToWatch(this, FlashWearState.PATH_ALARM_STOP, "")
        }
    }
}
