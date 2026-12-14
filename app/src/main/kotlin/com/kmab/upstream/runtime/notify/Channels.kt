package com.kmab.upstream.runtime.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.provider.Settings
import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.Reminder

object Channels {
    const val REMINDERS = "reminders"
    const val REMINDERS_QUIET = "reminders_quiet"
    const val ALARMS = "alarms"
    const val SOURCES = "sources"
    const val SYSTEM = "system"

    fun ensureCreated(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val reminders = NotificationChannel(
            REMINDERS,
            "Reminders",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Scheduled reminders and check-ins"
            enableVibration(true)
        }

        val quiet = NotificationChannel(
            REMINDERS_QUIET,
            "Quiet reminders",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Silent reminders and brief answer confirmations"
            setSound(null, null)
            enableVibration(false)
        }

        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarms = NotificationChannel(
            ALARMS,
            "Alarms",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Full-attention alarm-style reminders"
            setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, alarmAttrs)
            enableVibration(true)
        }

        val sources = NotificationChannel(
            SOURCES,
            "Source updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Alerts triggered by live sources"
        }

        val system = NotificationChannel(
            SYSTEM,
            "upstream",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Reliability and configuration warnings"
            setSound(null, null)
            enableVibration(false)
        }

        mgr.createNotificationChannels(listOf(reminders, quiet, alarms, sources, system))
    }

    fun channelFor(action: NotificationActionData, reminder: Reminder): String = when {
        action.style == "alarm" -> ALARMS
        action.style == "silent" || (!action.sound && !action.vibrate) -> REMINDERS_QUIET
        reminder.response == null &&
            reminder.triggers.any { it.kind == "core.signalTime" || it.kind == "core.signalThreshold" } -> SOURCES
        else -> REMINDERS
    }
}
