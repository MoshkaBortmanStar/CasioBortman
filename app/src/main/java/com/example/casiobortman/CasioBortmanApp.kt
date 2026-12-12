package com.example.casiobortman

import android.app.Application
import android.content.Context
import com.example.casiobortman.ble.BleAutoPullPrefs
import com.example.casiobortman.ble.CasioBleManager
import com.example.casiobortman.notifications.NotificationForwardingPrefs
import com.example.casiobortman.sync.CasioMcpSyncClient
import com.example.casiobortman.sync.CasioMcpSyncPrefs
import com.example.casiobortman.ui.UiPrefs

/**
 * Process-wide dependency container so [com.example.casiobortman.ui.CasioViewModel] and
 * [com.example.casiobortman.notifications.CasioNotificationListenerService] share a single
 * serialized [CasioBleManager] GATT connection and notification forwarding configuration.
 */
class CasioAppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val bleManager: CasioBleManager = CasioBleManager(appContext)
    val bleAutoPullPrefs: BleAutoPullPrefs = BleAutoPullPrefs(appContext)
    val forwardingPrefs: NotificationForwardingPrefs = NotificationForwardingPrefs(appContext)
    val mcpSyncPrefs: CasioMcpSyncPrefs = CasioMcpSyncPrefs(appContext)
    val mcpSyncClient: CasioMcpSyncClient = CasioMcpSyncClient()
    val uiPrefs: UiPrefs = UiPrefs(appContext)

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
