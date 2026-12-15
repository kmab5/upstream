package com.kmab.upstream.runtime

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.kmab.upstream.runtime.notify.NotificationIds
import com.kmab.upstream.runtime.receivers.WakeReceiver
import java.time.Instant

data class WakeScheduleResult(
    val scheduledAt: Instant?,
    val exactUsed: Boolean,
)

interface AlarmScheduler {
    fun canScheduleExact(): Boolean
    fun schedule(at: Instant?): WakeScheduleResult
}

class AndroidWakeScheduler(
    private val context: Context,
) : AlarmScheduler {
    private val alarmManager: AlarmManager? = context.getSystemService(AlarmManager::class.java)

    override fun canScheduleExact(): Boolean {
        val mgr = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            mgr.canScheduleExactAlarms()
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    override fun schedule(at: Instant?): WakeScheduleResult {
        val mgr = alarmManager ?: return WakeScheduleResult(null, exactUsed = false)
        val pi = wakePendingIntent()
        mgr.cancel(pi)
        if (at == null) {
            return WakeScheduleResult(null, exactUsed = canScheduleExact())
        }
        val sysNow = System.currentTimeMillis()
        val triggerMs = if (at.toEpochMilli() < sysNow) sysNow + 1_000L else at.toEpochMilli()
        val exact = canScheduleExact()
        if (exact) {
            runCatching {
                mgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                return WakeScheduleResult(at, exactUsed = true)
            }
        }
        mgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        return WakeScheduleResult(at, exactUsed = false)
    }

    private fun wakePendingIntent(): PendingIntent {
        val intent = Intent(context, WakeReceiver::class.java).apply {
            action = WakeReceiver.ACTION_WAKE
        }
        return PendingIntent.getBroadcast(
            context,
            NotificationIds.WAKE_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
