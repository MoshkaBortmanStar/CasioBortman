package com.example.casiobortman.notifications

import com.example.casiobortman.protocol.NotificationCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {

    @Test
    fun ignoresGroupSummaryAndForwardsIndividualGmailMessageWithEmailCategory() {
        val filter = NotificationFilter(dedupWindowMs = DEDUP_WINDOW_MILLIS)

        val groupSummaryDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = GMAIL_GROUP_SUMMARY_KEY,
                packageName = GMAIL_PACKAGE_NAME,
                appName = GMAIL_APP_LABEL,
                title = GMAIL_SUMMARY_TITLE,
                message = GMAIL_SUMMARY_BODY,
                androidCategory = NotificationFilter.ANDROID_CATEGORY_EMAIL,
                flags = NotificationFilter.FLAG_GROUP_SUMMARY,
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
            ),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertEquals(
            NotificationFilterDecision.Ignore(NotificationIgnoreReason.GROUP_SUMMARY),
            groupSummaryDecision
        )

        val emailDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = GMAIL_WORK_REMINDER_KEY,
                packageName = GMAIL_PACKAGE_NAME,
                appName = GMAIL_APP_LABEL,
                title = WORK_WRAP_UP_SUBJECT,
                message = WORK_WRAP_UP_BODY,
                androidCategory = NotificationFilter.ANDROID_CATEGORY_EMAIL,
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS + 100L
            ),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS + 100L
        )
        assertTrue(emailDecision is NotificationFilterDecision.Forward)
        val forwarded = emailDecision as NotificationFilterDecision.Forward
        assertEquals(NotificationCategory.EMAIL, forwarded.category)
        assertEquals(6.toByte(), forwarded.category.code)
        assertEquals(GMAIL_WORK_REMINDER_KEY.hashCode(), forwarded.watchNotificationId)
        assertEquals(WORK_WRAP_UP_SUBJECT, forwarded.normalizedTitle)
        assertEquals(WORK_WRAP_UP_BODY, forwarded.normalizedMessage)
    }

    @Test
    fun forwardsNotificationsFromArbitraryPhoneAppsByDefault() {
        val filter = NotificationFilter(dedupWindowMs = DEDUP_WINDOW_MILLIS)

        val courierDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = COURIER_DELIVERY_KEY,
                packageName = COURIER_APP_PACKAGE_NAME,
                appName = COURIER_APP_LABEL,
                title = COURIER_ARRIVAL_TITLE,
                message = COURIER_ARRIVAL_BODY,
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
            ),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertTrue(courierDecision is NotificationFilterDecision.Forward)
        val forwarded = courierDecision as NotificationFilterDecision.Forward
        assertEquals(NotificationCategory.OTHER, forwarded.category)
        assertEquals(0.toByte(), forwarded.category.code)
        assertEquals(COURIER_DELIVERY_KEY.hashCode(), forwarded.watchNotificationId)
        assertEquals(COURIER_APP_LABEL, forwarded.normalizedAppName)
        assertEquals(COURIER_ARRIVAL_TITLE, forwarded.normalizedTitle)
        assertEquals(COURIER_ARRIVAL_BODY, forwarded.normalizedMessage)
    }

    @Test
    fun ignoresOngoingForegroundAndOwnPackageNotifications() {
        val filter = NotificationFilter()

        val ongoingDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = MUSIC_PLAYER_KEY,
                packageName = MUSIC_PLAYER_PACKAGE_NAME,
                appName = MUSIC_PLAYER_APP_LABEL,
                title = NOW_PLAYING_TRACK_TITLE,
                message = NOW_PLAYING_ARTIST,
                flags = NotificationFilter.FLAG_ONGOING_EVENT,
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
            ),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertEquals(
            NotificationFilterDecision.Ignore(NotificationIgnoreReason.ONGOING),
            ongoingDecision
        )

        val foregroundServiceDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = STEP_COUNTER_SERVICE_KEY,
                packageName = STEP_COUNTER_PACKAGE_NAME,
                appName = STEP_COUNTER_APP_LABEL,
                title = STEP_COUNTER_TITLE,
                message = STEP_COUNTER_BODY,
                flags = NotificationFilter.FLAG_FOREGROUND_SERVICE,
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
            ),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertEquals(
            NotificationFilterDecision.Ignore(NotificationIgnoreReason.ONGOING),
            foregroundServiceDecision
        )

        val ownPackageDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = OWN_APP_NOTIFICATION_KEY,
                packageName = NotificationFilter.DEFAULT_OWN_PACKAGE_NAME,
                appName = CASIO_BORTMAN_APP_LABEL,
                title = WORK_WRAP_UP_SUBJECT,
                message = WORK_WRAP_UP_BODY,
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
            ),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertEquals(
            NotificationFilterDecision.Ignore(NotificationIgnoreReason.OWN_PACKAGE),
            ownPackageDecision
        )
    }

    @Test
    fun ignoresEmptyContentAndDisabledForwarding() {
        val filter = NotificationFilter()

        val emptyDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = GMAIL_WORK_REMINDER_KEY,
                packageName = GMAIL_PACKAGE_NAME,
                appName = GMAIL_APP_LABEL,
                title = "   ",
                message = "\n\t",
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
            ),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertEquals(
            NotificationFilterDecision.Ignore(NotificationIgnoreReason.EMPTY_CONTENT),
            emptyDecision
        )

        val disabledDecision = filter.evaluate(
            candidate = IncomingNotificationCandidate(
                key = GMAIL_WORK_REMINDER_KEY,
                packageName = GMAIL_PACKAGE_NAME,
                appName = GMAIL_APP_LABEL,
                title = WORK_WRAP_UP_SUBJECT,
                message = WORK_WRAP_UP_BODY,
                postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
            ),
            forwardingEnabled = false,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertEquals(
            NotificationFilterDecision.Ignore(NotificationIgnoreReason.FORWARDING_DISABLED),
            disabledDecision
        )
    }

    @Test
    fun deduplicatesRepeatedUpdatesWithinWindowAndAllowsAfterExpiryOrContentChange() {
        val filter = NotificationFilter(dedupWindowMs = DEDUP_WINDOW_MILLIS)
        val initialEmail = IncomingNotificationCandidate(
            key = GMAIL_WORK_REMINDER_KEY,
            packageName = GMAIL_PACKAGE_NAME,
            appName = GMAIL_APP_LABEL,
            title = WORK_WRAP_UP_SUBJECT,
            message = WORK_WRAP_UP_BODY,
            androidCategory = NotificationFilter.ANDROID_CATEGORY_EMAIL,
            postTimeMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )

        val firstAttempt = filter.evaluate(
            initialEmail,
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS
        )
        assertTrue(firstAttempt is NotificationFilterDecision.Forward)

        // Rapid Android notification repost with identical text 2 seconds later is deduplicated.
        val duplicateAttempt = filter.evaluate(
            initialEmail,
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS + 2_000L
        )
        assertEquals(
            NotificationFilterDecision.Ignore(NotificationIgnoreReason.DUPLICATE_WITHIN_WINDOW),
            duplicateAttempt
        )

        // Different body arrives immediately and must be forwarded.
        val updatedBodyAttempt = filter.evaluate(
            initialEmail.copy(message = DAILY_DIGEST_BODY),
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS + 2_500L
        )
        assertTrue(updatedBodyAttempt is NotificationFilterDecision.Forward)

        // After dedup window expires, original payload can be forwarded again.
        val afterExpiryAttempt = filter.evaluate(
            initialEmail,
            forwardingEnabled = true,
            nowMillis = EVENING_BASE_TIMESTAMP_MILLIS + DEDUP_WINDOW_MILLIS + 500L
        )
        assertTrue(afterExpiryAttempt is NotificationFilterDecision.Forward)
    }

    @Test
    fun mapsMailCalendarMessengerCallAndOtherAppsToCasioCategories() {
        assertEquals(
            NotificationCategory.EMAIL,
            NotificationFilter.resolveCategory(GMAIL_PACKAGE_NAME, null)
        )
        assertEquals(
            NotificationCategory.EMAIL,
            NotificationFilter.resolveCategory(YANDEX_MAIL_PACKAGE_NAME, null)
        )
        assertEquals(
            NotificationCategory.EMAIL,
            NotificationFilter.resolveCategory(PROTON_MAIL_PACKAGE_NAME, null)
        )
        assertEquals(
            NotificationCategory.SCHEDULE_AND_ALARM,
            NotificationFilter.resolveCategory(GOOGLE_CALENDAR_PACKAGE_NAME, null)
        )
        assertEquals(
            NotificationCategory.SCHEDULE_AND_ALARM,
            NotificationFilter.resolveCategory(
                COURIER_APP_PACKAGE_NAME,
                NotificationFilter.ANDROID_CATEGORY_EVENT
            )
        )
        assertEquals(
            NotificationCategory.SNS,
            NotificationFilter.resolveCategory(TELEGRAM_PACKAGE_NAME, null)
        )
        assertEquals(
            NotificationCategory.SNS,
            NotificationFilter.resolveCategory(SLACK_PACKAGE_NAME, null)
        )
        assertEquals(
            NotificationCategory.INCOMING_CALL,
            NotificationFilter.resolveCategory(
                COURIER_APP_PACKAGE_NAME,
                NotificationFilter.ANDROID_CATEGORY_CALL
            )
        )
        assertEquals(
            NotificationCategory.OTHER,
            NotificationFilter.resolveCategory(COURIER_APP_PACKAGE_NAME, null)
        )
    }

    companion object {
        private const val DEDUP_WINDOW_MILLIS = 8_000L
        private const val EVENING_BASE_TIMESTAMP_MILLIS = 1_797_087_600_000L

        private const val GMAIL_PACKAGE_NAME = "com.google.android.gm"
        private const val GMAIL_APP_LABEL = "Gmail"
        private const val GMAIL_GROUP_SUMMARY_KEY = "0|com.google.android.gm|0|gig:summary|10123"
        private const val GMAIL_WORK_REMINDER_KEY = "0|com.google.android.gm|42|gig:msg-991|10123"
        private const val GMAIL_SUMMARY_TITLE = "2 новых письма"
        private const val GMAIL_SUMMARY_BODY = "Оркестратор: Пора заканчивать с работой"
        private const val WORK_WRAP_UP_SUBJECT = "Напоминание от бота"
        private const val WORK_WRAP_UP_BODY = "Пора заканчивать с работой"
        private const val DAILY_DIGEST_BODY = "Вечерняя сводка: 2124 шага, пульс 62 уд/мин"

        private const val YANDEX_MAIL_PACKAGE_NAME = "ru.yandex.mail"
        private const val PROTON_MAIL_PACKAGE_NAME = "ch.protonmail.android"
        private const val GOOGLE_CALENDAR_PACKAGE_NAME = "com.google.android.calendar"
        private const val TELEGRAM_PACKAGE_NAME = "org.telegram.messenger"
        private const val SLACK_PACKAGE_NAME = "com.Slack"

        private const val MUSIC_PLAYER_PACKAGE_NAME = "com.spotify.music"
        private const val MUSIC_PLAYER_APP_LABEL = "Spotify"
        private const val MUSIC_PLAYER_KEY = "0|com.spotify.music|1|playback|10300"
        private const val NOW_PLAYING_TRACK_TITLE = "Time"
        private const val NOW_PLAYING_ARTIST = "Hans Zimmer"

        private const val STEP_COUNTER_PACKAGE_NAME = "com.example.pedometer"
        private const val STEP_COUNTER_APP_LABEL = "Шагомер"
        private const val STEP_COUNTER_SERVICE_KEY = "0|com.example.pedometer|5|fg|10301"
        private const val STEP_COUNTER_TITLE = "Отслеживание шагов"
        private const val STEP_COUNTER_BODY = "Служба активна"

        private const val OWN_APP_NOTIFICATION_KEY = "0|com.example.casiobortman|9|local|10400"
        private const val CASIO_BORTMAN_APP_LABEL = "CasioBortman"

        private const val COURIER_APP_PACKAGE_NAME = "com.example.deliverycourier"
        private const val COURIER_APP_LABEL = "Доставка"
        private const val COURIER_DELIVERY_KEY = "0|com.example.deliverycourier|12|order|10500"
        private const val COURIER_ARRIVAL_TITLE = "Курьер у подъезда"
        private const val COURIER_ARRIVAL_BODY = "Заказ #412 будет доставлен через 3 минуты"
    }
}
