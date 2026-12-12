package com.example.casiobortman.ble

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BleAutoPullPolicyTest {

    @Test
    fun cooldownConstant_matchesThirtyMinutes() {
        assertEquals(THIRTY_MINUTES_MS, BleAutoPullPolicy.AUTO_PULL_COOLDOWN_MS)
        assertEquals(TWO_MINUTES_MS, BleAutoPullPolicy.AUTO_PULL_FAILURE_BACKOFF_MS)
    }

    @Test
    fun shouldAutoPull_triggersOnFirstLaunchWhenLastPullIsZero() {
        val allowed = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = NEVER_PULLED_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS
        )

        assertTrue(allowed)
    }

    @Test
    fun shouldAutoPull_skipsWhenWithinThirtyMinuteCooldown() {
        val oneMinuteAfterManualPull = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = APP_OPEN_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS + ONE_MINUTE_MS
        )
        val oneSecondBeforeCooldownEnds = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = APP_OPEN_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS + THIRTY_MINUTES_MS - ONE_SECOND_MS
        )

        assertFalse(oneMinuteAfterManualPull)
        assertFalse(oneSecondBeforeCooldownEnds)
    }

    @Test
    fun shouldAutoPull_triggersWhenThirtyMinutesOrMoreHaveElapsed() {
        val atExactCooldownBoundary = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = APP_OPEN_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS + THIRTY_MINUTES_MS
        )
        val afterCooldownExpired = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = APP_OPEN_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS + THIRTY_ONE_MINUTES_MS
        )

        assertTrue(atExactCooldownBoundary)
        assertTrue(afterCooldownExpired)
    }

    @Test
    fun shouldAutoPull_skipsWhenToggleDisabledOrPreconditionsUnmet() {
        val disabled = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = false,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = NEVER_PULLED_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS
        )
        val backgrounded = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = false,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = NEVER_PULLED_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS
        )
        val bleNotReady = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = false,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = NEVER_PULLED_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS
        )
        val transferInProgress = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = true,
            lastBlePullEpochMs = NEVER_PULLED_EPOCH_MS,
            lastFailureEpochMs = NO_FAILURE_EPOCH_MS,
            nowEpochMs = APP_OPEN_EPOCH_MS
        )

        assertFalse(disabled)
        assertFalse(backgrounded)
        assertFalse(bleNotReady)
        assertFalse(transferInProgress)
    }

    @Test
    fun shouldAutoPull_respectsFailureBackoffWindowAndRetriesAfterExpiry() {
        val failureEpochMs = APP_OPEN_EPOCH_MS + THIRTY_ONE_MINUTES_MS

        val insideBackoffOnFirstLaunch = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = NEVER_PULLED_EPOCH_MS,
            lastFailureEpochMs = failureEpochMs,
            nowEpochMs = failureEpochMs + TWO_MINUTES_MS - ONE_SECOND_MS
        )
        val insideBackoffAfterCooldown = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = APP_OPEN_EPOCH_MS,
            lastFailureEpochMs = failureEpochMs,
            nowEpochMs = failureEpochMs + ONE_MINUTE_MS
        )
        val retryAfterBackoffExpires = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = true,
            isAppInForeground = true,
            isBleReady = true,
            isTransferOrPairingRunning = false,
            lastBlePullEpochMs = APP_OPEN_EPOCH_MS,
            lastFailureEpochMs = failureEpochMs,
            nowEpochMs = failureEpochMs + TWO_MINUTES_MS
        )

        assertFalse(insideBackoffOnFirstLaunch)
        assertFalse(insideBackoffAfterCooldown)
        assertTrue(retryAfterBackoffExpires)
    }

    @Test
    fun bleAutoPullPrefs_defaultsToEnabledAndPersistsRoundTripAcrossRestart() {
        val sharedPrefs = InMemorySharedPreferences()

        val initialSession = BleAutoPullPrefs(sharedPrefs)
        assertTrue(initialSession.autoPullOnOpenEnabled)
        assertEquals(NEVER_PULLED_EPOCH_MS, initialSession.lastBlePullEpochMs)
        assertEquals("", initialSession.getLastSyncedWorkoutsSignature())

        initialSession.setAutoPullOnOpenEnabled(false)
        initialSession.recordBlePullCompleted(RECORDED_PULL_EPOCH_MS)
        initialSession.setLastSyncedWorkoutsSignature(SAMPLE_WORKOUTS_SYNC_SIGNATURE)

        assertFalse(initialSession.config.value.autoPullOnOpenEnabled)
        assertEquals(RECORDED_PULL_EPOCH_MS, initialSession.config.value.lastBlePullEpochMs)
        assertEquals(SAMPLE_WORKOUTS_SYNC_SIGNATURE, initialSession.getLastSyncedWorkoutsSignature())

        // Simulate cold restart backed by the same SharedPreferences instance
        val restartedSession = BleAutoPullPrefs(sharedPrefs)
        assertFalse(restartedSession.autoPullOnOpenEnabled)
        assertEquals(RECORDED_PULL_EPOCH_MS, restartedSession.lastBlePullEpochMs)
        assertEquals(SAMPLE_WORKOUTS_SYNC_SIGNATURE, restartedSession.getLastSyncedWorkoutsSignature())

        restartedSession.setAutoPullOnOpenEnabled(true)
        val thirdSession = BleAutoPullPrefs(sharedPrefs)
        assertTrue(thirdSession.autoPullOnOpenEnabled)
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val values = LinkedHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(values)

        override fun getString(key: String, defValue: String?): String? =
            (values[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
            (values[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String, defValue: Int): Int =
            (values[key] as? Int) ?: defValue

        override fun getLong(key: String, defValue: Long): Long =
            (values[key] as? Long) ?: defValue

        override fun getFloat(key: String, defValue: Float): Float =
            (values[key] as? Float) ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean =
            (values[key] as? Boolean) ?: defValue

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun edit(): SharedPreferences.Editor = InMemoryEditor(values)

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        private class InMemoryEditor(
            private val target: MutableMap<String, Any?>
        ) : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private val removals = LinkedHashSet<String>()
            private var clearRequested = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                pending[key] = values?.toSet()
            }

            override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun remove(key: String): SharedPreferences.Editor = apply {
                removals.add(key)
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearRequested = true
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearRequested) {
                    target.clear()
                }
                for (key in removals) {
                    target.remove(key)
                }
                for ((key, value) in pending) {
                    if (value == null) {
                        target.remove(key)
                    } else {
                        target[key] = value
                    }
                }
            }
        }
    }

    companion object {
        private const val ONE_SECOND_MS = 1_000L
        private const val ONE_MINUTE_MS = 60L * ONE_SECOND_MS
        private const val TWO_MINUTES_MS = 2L * ONE_MINUTE_MS
        private const val THIRTY_MINUTES_MS = 30L * ONE_MINUTE_MS
        private const val THIRTY_ONE_MINUTES_MS = 31L * ONE_MINUTE_MS
        private const val NEVER_PULLED_EPOCH_MS = 0L
        private const val NO_FAILURE_EPOCH_MS = 0L
        private const val APP_OPEN_EPOCH_MS = 1_797_076_800_000L // 2026-12-12T12:00:00Z
        private const val RECORDED_PULL_EPOCH_MS = 1_797_078_600_000L // 2026-12-12T12:30:00Z
        private const val SAMPLE_WORKOUTS_SYNC_SIGNATURE =
            "https://sync.moshkabortman.dev:8443/casio|DW-H5600-1_2026-12-12T08:00:00+03:00"
    }
}
