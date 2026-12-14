package com.kmab.upstream.runtime.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kmab.upstream.runtime.WakeReason

class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED) {
            runAsyncInContainer(context) { app ->
                app.containerOrNull()?.engineRunner?.runNow(WakeReason.TIME_CHANGE)
            }
        }
    }
}
