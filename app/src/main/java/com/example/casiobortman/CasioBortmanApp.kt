package com.example.casiobortman

import android.app.Application
import android.content.Context
import com.example.casiobortman.ble.CasioBleManager
import com.example.casiobortman.notifications.NotificationForwardingPrefs

/**
 * Process-wide dependency container so [com.example.casiobortman.ui.CasioViewModel] and
 * [com.example.casiobortman.notifications.CasioNotificationListenerService] share a single
 * serialized [CasioBleManager] GATT connection and notification forwarding configuration.
 */
class CasioAppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val bleManager: CasioBleManager = CasioBleManager(appContext)
    val forwardingPrefs: NotificationForwardingPrefs = NotificationForwardingPrefs(appContext)

    companion object {
        @Volatile
        private var fallbackInstance: CasioAppContainer? = null

        fun get(context: Context): CasioAppContainer {
            val app = context.applicationContext
            if (app is CasioBortmanApp) {
                return app.container
            }
            return fallbackInstance ?: synchronized(this) {
                fallbackInstance ?: CasioAppContainer(app).also { fallbackInstance = it }
            }
        }
    }
}

class CasioBortmanApp : Application() {
    val container: CasioAppContainer by lazy { CasioAppContainer(this) }
}
