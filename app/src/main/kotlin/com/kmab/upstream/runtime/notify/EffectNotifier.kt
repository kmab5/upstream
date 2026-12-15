package com.kmab.upstream.runtime.notify

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.Reminder
import java.time.Instant

interface EffectNotifier {
    fun postOrUpdate(
        occurrence: Occurrence,
        reminder: Reminder,
        action: NotificationActionData,
        alertAgain: Boolean,
        todayMeasurableTotal: Double,
        pendingCountForReminder: Int,
        now: Instant = Instant.now(),
    )

    fun cancel(
        occurrenceId: String,
        reminderId: String?,
        remainingPendingCount: Int,
    )

    fun postConfirmation(
        occurrenceId: String,
        title: String,
        confirmationText: String,
    )
}

class AndroidEffectNotifier(
    private val context: Context,
    private val factory: NotificationFactory,
) : EffectNotifier {
    private val manager: NotificationManagerCompat = NotificationManagerCompat.from(context)

    @SuppressLint("MissingPermission")
    override fun postOrUpdate(
        occurrence: Occurrence,
        reminder: Reminder,
        action: NotificationActionData,
        alertAgain: Boolean,
        todayMeasurableTotal: Double,
        pendingCountForReminder: Int,
        now: Instant,
    ) {
        if (!manager.areNotificationsEnabled()) return
        val notif = factory.build(
            occurrence = occurrence,
            reminder = reminder,
            action = action,
            alertAgain = alertAgain,
            todayMeasurableTotal = todayMeasurableTotal,
            now = now,
        )
        runCatching {
            manager.notify(NotificationIds.forOccurrence(occurrence.id), notif)
            if (pendingCountForReminder >= 2) {
                val summary = factory.buildGroupSummary(reminder, pendingCountForReminder)
                manager.notify(NotificationIds.groupSummaryForReminder(reminder.id), summary)
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun cancel(
        occurrenceId: String,
        reminderId: String?,
        remainingPendingCount: Int,
    ) {
        manager.cancel(NotificationIds.forOccurrence(occurrenceId))
        if (reminderId != null && remainingPendingCount < 2) {
            manager.cancel(NotificationIds.groupSummaryForReminder(reminderId))
        }
    }

    @SuppressLint("MissingPermission")
    override fun postConfirmation(
        occurrenceId: String,
        title: String,
        confirmationText: String,
    ) {
        if (!manager.areNotificationsEnabled()) return
        val notif = factory.buildConfirmation(title = title, confirmationText = confirmationText)
        runCatching {
            manager.notify(NotificationIds.forOccurrence(occurrenceId), notif)
        }
    }
}
