package com.example.casiobortman.notifications

import com.example.casiobortman.protocol.NotificationCategory
import java.util.Locale

data class IncomingNotificationCandidate(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val subtitle: String = "",
    val message: String,
    val androidCategory: String? = null,
    val flags: Int = 0,
    val isOngoing: Boolean = false,
    val isGroupSummary: Boolean = false,
    val postTimeMillis: Long = 0L
)

enum class NotificationIgnoreReason {
    FORWARDING_DISABLED,
    OWN_PACKAGE,
    ONGOING,
    GROUP_SUMMARY,
    EMPTY_CONTENT,
    DUPLICATE_WITHIN_WINDOW
}

sealed class NotificationFilterDecision {
    data class Forward(
        val watchNotificationId: Int,
        val category: NotificationCategory,
        val normalizedAppName: String,
        val normalizedTitle: String,
        val normalizedSubtitle: String,
        val normalizedMessage: String
    ) : NotificationFilterDecision()

    data class Ignore(val reason: NotificationIgnoreReason) : NotificationFilterDecision()
}

/**
 * Pure Kotlin technical filter, Casio icon category mapper, and short-window deduplicator for
 * forwarding all regular Android status-bar notifications to `CASIO_NOTIFICATION` (`26eb0030`).
 *
 * Intentionally free of Android framework classes so it is 100% deterministic in JVM unit tests.
 */
class NotificationFilter(
    private val dedupWindowMs: Long = DEFAULT_DEDUP_WINDOW_MS,
    private val ownPackageName: String = DEFAULT_OWN_PACKAGE_NAME
) {
    private data class DedupSignature(
        val packageLower: String,
        val title: String,
        val message: String
    )

    private val recentForwarded = LinkedHashMap<DedupSignature, Long>()

    @Synchronized
    fun evaluate(
        candidate: IncomingNotificationCandidate,
        forwardingEnabled: Boolean = true,
        nowMillis: Long = candidate.postTimeMillis
    ): NotificationFilterDecision {
        if (!forwardingEnabled) {
            return NotificationFilterDecision.Ignore(NotificationIgnoreReason.FORWARDING_DISABLED)
        }

        val normalizedPackage = candidate.packageName.trim()
        if (normalizedPackage.equals(ownPackageName, ignoreCase = true)) {
            return NotificationFilterDecision.Ignore(NotificationIgnoreReason.OWN_PACKAGE)
        }

        val hasOngoingFlag = (candidate.flags and FLAG_ONGOING_EVENT) != 0 ||
            (candidate.flags and FLAG_FOREGROUND_SERVICE) != 0
        if (candidate.isOngoing || hasOngoingFlag) {
            return NotificationFilterDecision.Ignore(NotificationIgnoreReason.ONGOING)
        }

        val hasGroupSummaryFlag = (candidate.flags and FLAG_GROUP_SUMMARY) != 0
        if (candidate.isGroupSummary || hasGroupSummaryFlag) {
            return NotificationFilterDecision.Ignore(NotificationIgnoreReason.GROUP_SUMMARY)
        }

        val cleanAppName = candidate.appName.trim().ifBlank { normalizedPackage }
        val cleanTitle = candidate.title.trim()
        val cleanSubtitle = candidate.subtitle.trim()
        val cleanMessage = candidate.message.trim()

        if (cleanTitle.isEmpty() && cleanMessage.isEmpty()) {
            return NotificationFilterDecision.Ignore(NotificationIgnoreReason.EMPTY_CONTENT)
        }

        pruneExpired(nowMillis)
        val signature = DedupSignature(
            packageLower = normalizedPackage.lowercase(Locale.ROOT),
            title = cleanTitle,
            message = cleanMessage
        )
        val previousTimestamp = recentForwarded[signature]
        if (previousTimestamp != null && (nowMillis - previousTimestamp) in 0L until dedupWindowMs) {
            return NotificationFilterDecision.Ignore(NotificationIgnoreReason.DUPLICATE_WITHIN_WINDOW)
        }
        recentForwarded[signature] = nowMillis

        // Match Casio NotificationManagerServer behavior: avoid repeating appName as title when message exists.
        val resolvedTitle = if (cleanTitle.equals(cleanAppName, ignoreCase = true) && cleanMessage.isNotEmpty()) {
            cleanMessage
        } else {
            cleanTitle
        }
        val resolvedMessage = if (resolvedTitle == cleanMessage && cleanTitle.equals(cleanAppName, ignoreCase = true)) {
            ""
        } else {
            cleanMessage
        }

        val category = resolveCategory(normalizedPackage, candidate.androidCategory)
        return NotificationFilterDecision.Forward(
            watchNotificationId = stableWatchNotificationId(candidate.key),
            category = category,
            normalizedAppName = cleanAppName,
            normalizedTitle = resolvedTitle,
            normalizedSubtitle = cleanSubtitle,
            normalizedMessage = resolvedMessage
        )
    }

    @Synchronized
    fun resetDeduplication() {
        recentForwarded.clear()
    }

    private fun pruneExpired(nowMillis: Long) {
        val expiryThreshold = nowMillis - (dedupWindowMs * 4L).coerceAtLeast(dedupWindowMs)
        val iterator = recentForwarded.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value < expiryThreshold) {
                iterator.remove()
            }
        }
    }

    companion object {
        const val DEFAULT_OWN_PACKAGE_NAME = "com.example.casiobortman"
        const val DEFAULT_DEDUP_WINDOW_MS = 8_000L

        /** Mirrors `android.app.Notification.FLAG_ONGOING_EVENT`. */
        const val FLAG_ONGOING_EVENT = 0x00000002

        /** Mirrors `android.app.Notification.FLAG_FOREGROUND_SERVICE`. */
        const val FLAG_FOREGROUND_SERVICE = 0x00000040

        /** Mirrors `android.app.Notification.FLAG_GROUP_SUMMARY`. */
        const val FLAG_GROUP_SUMMARY = 0x00000200

        /** Mirrors `NotificationCompat.CATEGORY_*` values. */
        const val ANDROID_CATEGORY_EMAIL = "email"
        const val ANDROID_CATEGORY_EVENT = "event"
        const val ANDROID_CATEGORY_REMINDER = "reminder"
        const val ANDROID_CATEGORY_ALARM = "alarm"
        const val ANDROID_CATEGORY_MESSAGE = "msg"
        const val ANDROID_CATEGORY_SOCIAL = "social"
        const val ANDROID_CATEGORY_CALL = "call"
        const val ANDROID_CATEGORY_MISSED_CALL = "missed_call"
        const val ANDROID_CATEGORY_PROMO = "promo"

        private val MAIL_PACKAGES: Set<String> = setOf(
            "com.google.android.gm",
            "com.google.android.gm.lite",
            "com.microsoft.office.outlook",
            "ru.yandex.mail",
            "ru.mail.mailapp",
            "ch.protonmail.android",
            "com.fsck.k9",
            "net.thunderbird.android",
            "com.samsung.android.email.provider",
            "com.yahoo.mobile.client.android.mail",
            "com.readdle.spark",
            "com.fastmail.app",
            "me.bluemail.mail",
            "com.my.mail",
            "com.faircode.email"
        )

        private val CALENDAR_PACKAGES: Set<String> = setOf(
            "com.google.android.calendar",
            "com.samsung.android.calendar",
            "com.android.calendar",
            "ru.yandex.calendar",
            "me.proton.android.calendar",
            "com.simplemobiletools.calendar.pro",
            "org.fossify.calendar"
        )

        private val MESSENGER_PACKAGES: Set<String> = setOf(
            "org.telegram.messenger",
            "org.telegram.messenger.web",
            "org.thunderdog.challegram",
            "org.telegram.plus",
            "tw.nekomimi.nekogram",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.slack",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.samsung.android.messaging",
            "org.thoughtcrime.securesms",
            "com.discord",
            "com.viber.voip",
            "com.vkontakte.android",
            "com.vk.im",
            "com.facebook.orca",
            "com.microsoft.teams",
            "im.vector.app",
            "io.element.android.x"
        )

        /**
         * Derives a stable 32-bit watch notification ID from `StatusBarNotification.key.hashCode()`,
         * avoiding sentinel values `0` and `-1`.
         */
        fun stableWatchNotificationId(notificationKey: String): Int {
            val hash = notificationKey.hashCode()
            return if (hash == 0 || hash == -1) 0x40000001 else hash
        }

        /**
         * Maps package name and Android notification category to the exact Casio `mCategory` byte
         * used by `NotificationManagerServer.NotificationValueBuilder`:
         * - Email -> `EMAIL` (6)
         * - Calendar / event / reminder / alarm -> `SCHEDULE_AND_ALARM` (5)
         * - Messengers / SNS -> `SNS` (4)
         * - Calls -> `INCOMING_CALL` (1) / `MISSED_CALL` (2)
         * - Promo -> `NEWS` (7)
         * - Fallback -> `OTHER` (0)
         */
        fun resolveCategory(packageName: String, androidCategory: String?): NotificationCategory {
            val pkg = packageName.trim().lowercase(Locale.ROOT)
            val cat = androidCategory?.trim()?.lowercase(Locale.ROOT)
            return when {
                pkg in MAIL_PACKAGES || cat == ANDROID_CATEGORY_EMAIL ->
                    NotificationCategory.EMAIL
                pkg in CALENDAR_PACKAGES ||
                    cat == ANDROID_CATEGORY_EVENT ||
                    cat == ANDROID_CATEGORY_REMINDER ||
                    cat == ANDROID_CATEGORY_ALARM ->
                    NotificationCategory.SCHEDULE_AND_ALARM
                pkg in MESSENGER_PACKAGES ||
                    cat == ANDROID_CATEGORY_MESSAGE ||
                    cat == ANDROID_CATEGORY_SOCIAL ->
                    NotificationCategory.SNS
                cat == ANDROID_CATEGORY_CALL ->
                    NotificationCategory.INCOMING_CALL
                cat == ANDROID_CATEGORY_MISSED_CALL ->
                    NotificationCategory.MISSED_CALL
                cat == ANDROID_CATEGORY_PROMO ->
                    NotificationCategory.NEWS
                else ->
                    NotificationCategory.OTHER
            }
        }
    }
}
