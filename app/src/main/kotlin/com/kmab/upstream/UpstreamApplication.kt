package com.kmab.upstream

import android.app.Application
import android.os.UserManager
import com.kmab.upstream.runtime.WakeReason
import com.kmab.upstream.runtime.notify.Channels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class UpstreamApplication : Application() {
    @Volatile
    private var _container: AppContainer? = null
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun containerOrNull(): AppContainer? {
        val um = getSystemService(UserManager::class.java)
        if (um != null && !um.isUserUnlocked) return null
        return _container ?: synchronized(this) {
            _container ?: AppContainer(this).also { _container = it }
        }
    }

    val container: AppContainer
        get() = containerOrNull() ?: error("App storage is unavailable before device unlock")

    override fun onCreate() {
        super.onCreate()
        Channels.ensureCreated(this)
        val c = containerOrNull() ?: return
        appScope.launch {
            c.engineRunner.runNow(WakeReason.APP_START)
        }
    }
}
