package com.kmab.upstream.runtime.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kmab.upstream.runtime.WakeReason

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_USER_UNLOCKED) {
            runAsyncInContainer(context) { app ->
                app.containerOrNull()?.engineRunner?.runNow(WakeReason.BOOT)
            }
        }
    }
}
