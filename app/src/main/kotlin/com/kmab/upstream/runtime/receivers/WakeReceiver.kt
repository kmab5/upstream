package com.kmab.upstream.runtime.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.kmab.upstream.UpstreamApplication
import com.kmab.upstream.runtime.WakeReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal fun BroadcastReceiver.runAsyncInContainer(
    context: Context,
    block: suspend (app: UpstreamApplication) -> Unit,
) {
    val um = context.getSystemService(UserManager::class.java)
    if (um != null && !um.isUserUnlocked) return
    val app = context.applicationContext as? UpstreamApplication ?: return
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            withTimeoutOrNull(8_500L) {
                block(app)
            }
        } finally {
            pendingResult.finish()
        }
    }
}

class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runAsyncInContainer(context) { app ->
            app.containerOrNull()?.engineRunner?.runNow(WakeReason.ALARM)
        }
    }

    companion object {
        const val ACTION_WAKE = "com.kmab.upstream.action.WAKE"
    }
}
