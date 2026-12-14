package com.kmab.upstream.runtime.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kmab.upstream.runtime.WakeReason

class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runAsyncInContainer(context) { app ->
                app.containerOrNull()?.engineRunner?.runNow(WakeReason.PACKAGE_REPLACED)
            }
        }
    }
}
