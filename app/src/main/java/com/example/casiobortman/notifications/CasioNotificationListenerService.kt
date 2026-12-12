package com.example.casiobortman.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.casiobortman.CasioAppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Android [NotificationListenerService] that forwards filtered system notifications
 * (Gmail, Outlook, Calendar, messengers, etc.) directly to the paired Casio G-SHOCK DW-H5600-1
 * via the shared [com.example.casiobortman.ble.CasioBleManager], and removes dismissed notifications
 * from the watch with `event = 2`.
 */
class CasioNotificationListenerService : NotificationListenerService() {

    private sealed class NotificationEvent {
        data class Posted(
            val key: String,
            val decision: NotificationFilterDecision.Forward,
            val timestampMillis: Long
        ) : NotificationEvent()

        data class Removed(val key: String) : NotificationEvent()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val eventChannel = Channel<NotificationEvent>(Channel.UNLIMITED)
    private val filter = NotificationFilter()
    private val forwardedKeyToWatchId = ConcurrentHashMap<String, Int>()

    private val container by lazy { CasioAppContainer.get(this) }

    override fun onCreate() {
        super.onCreate()
        serviceScope.launch {
            for (event in eventChannel) {
                when (event) {
                    is NotificationEvent.Posted -> handlePosted(event)
                    is NotificationEvent.Removed -> handleRemoved(event)
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isServiceBound.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isServiceBound.value = false
    }

    override fun onDestroy() {
        _isServiceBound.value = false
        eventChannel.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val forwardingEnabled = container.forwardingPrefs.isEnabled.value
        val candidate = extractCandidate(sbn)
        val decision = filter.evaluate(
            candidate = candidate,
            forwardingEnabled = forwardingEnabled,
            nowMillis = System.currentTimeMillis()
        )
        if (decision !is NotificationFilterDecision.Forward) return

        val effectiveTime = resolveNotificationTimestamp(sbn)
        eventChannel.trySend(
            NotificationEvent.Posted(
                key = sbn.key,
                decision = decision,
                timestampMillis = effectiveTime
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!forwardedKeyToWatchId.containsKey(sbn.key)) return
        eventChannel.trySend(NotificationEvent.Removed(key = sbn.key))
    }

    private suspend fun handlePosted(event: NotificationEvent.Posted) {
        val decision = event.decision
        val alreadyOnWatch = forwardedKeyToWatchId.containsKey(event.key)
        val result = container.bleManager.forwardSystemNotification(
            notificationId = decision.watchNotificationId,
            appName = decision.normalizedAppName,
            title = decision.normalizedTitle,
            subtitle = decision.normalizedSubtitle,
            message = decision.normalizedMessage,
            category = decision.category,
            timestampMillis = event.timestampMillis,
            replaceExistingSameId = alreadyOnWatch
        )
        if (result.isSuccess) {
            forwardedKeyToWatchId[event.key] = decision.watchNotificationId
            _activeForwardedCount.value = forwardedKeyToWatchId.size
            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val headline = decision.normalizedTitle.ifBlank { decision.normalizedMessage }
            _lastForwardedSummary.value = "$timeStr • [${decision.normalizedAppName}] $headline"
        }
    }

    private suspend fun handleRemoved(event: NotificationEvent.Removed) {
        val watchId = forwardedKeyToWatchId.remove(event.key) ?: return
        _activeForwardedCount.value = forwardedKeyToWatchId.size
        container.bleManager.deleteWatchNotification(
            notificationId = watchId,
            reasonTag = "AUTO-PUSH",
            autoConnect = true
        )
    }

    private fun extractCandidate(sbn: StatusBarNotification): IncomingNotificationCandidate {
        val notification = sbn.notification
        val extras = notification.extras

        val appName = resolveApplicationLabel(sbn.packageName)
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
                ?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
                ?.takeIf { it.isNotBlank() }
            ?: ""

        val subtitle = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() }
        val plainText = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() }
        val textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            ?.take(4)
            ?.joinToString("\n")
            ?.takeIf { it.isNotBlank() }
        val ticker = notification.tickerText?.toString()?.takeIf { it.isNotBlank() }

        val message = bigText ?: plainText ?: textLines ?: ticker ?: ""
        val flags = notification.flags

        return IncomingNotificationCandidate(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = title,
            subtitle = subtitle,
            message = message,
            androidCategory = notification.category,
            flags = flags,
            isOngoing = sbn.isOngoing || (flags and Notification.FLAG_ONGOING_EVENT) != 0,
            isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            postTimeMillis = sbn.postTime
        )
    }

    private fun resolveApplicationLabel(packageName: String): String {
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
    }

    private fun resolveNotificationTimestamp(sbn: StatusBarNotification): Long {
        val postTime = sbn.postTime
        val whenTime = sbn.notification.`when`
        return if (whenTime in 1L..postTime) whenTime else postTime
    }

    companion object {
        private val _isServiceBound = MutableStateFlow(false)
        val isServiceBound: StateFlow<Boolean> = _isServiceBound.asStateFlow()

        private val _activeForwardedCount = MutableStateFlow(0)
        val activeForwardedCount: StateFlow<Int> = _activeForwardedCount.asStateFlow()

        private val _lastForwardedSummary = MutableStateFlow<String?>(null)
        val lastForwardedSummary: StateFlow<String?> = _lastForwardedSummary.asStateFlow()
    }
}
