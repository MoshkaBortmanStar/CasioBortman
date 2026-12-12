package com.example.casiobortman.ble

/**
 * Pure, unit-testable policy governing automatic foreground BLE pulls from the watch.
 */
object BleAutoPullPolicy {
    const val AUTO_PULL_COOLDOWN_MS: Long = 30L * 60L * 1_000L
    const val AUTO_PULL_FAILURE_BACKOFF_MS: Long = 2L * 60L * 1_000L

    fun shouldAutoPull(
        autoPullOnOpenEnabled: Boolean,
        isAppInForeground: Boolean,
        isBleReady: Boolean,
        isTransferOrPairingRunning: Boolean,
        lastBlePullEpochMs: Long,
        lastFailureEpochMs: Long,
        nowEpochMs: Long,
        cooldownMs: Long = AUTO_PULL_COOLDOWN_MS,
        failureBackoffMs: Long = AUTO_PULL_FAILURE_BACKOFF_MS
    ): Boolean {
        if (!autoPullOnOpenEnabled) return false
        if (!isAppInForeground) return false
        if (!isBleReady) return false
        if (isTransferOrPairingRunning) return false

        val inFailureBackoff = lastFailureEpochMs > 0L &&
            nowEpochMs >= lastFailureEpochMs &&
            (nowEpochMs - lastFailureEpochMs) < failureBackoffMs
        if (inFailureBackoff) return false

        if (lastBlePullEpochMs <= 0L) return true

        val elapsedSinceLastPullMs = nowEpochMs - lastBlePullEpochMs
        return elapsedSinceLastPullMs >= cooldownMs
    }
}
