package com.submail.vault.core.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

@Serializable
enum class VaultLockMode {
    DEVICE_UNLOCK_ONLY,
    TIMED_GRACE_PERIOD,
    STRICT_IMMEDIATE,
    PER_ACCOUNT_LOCK
}

class VaultLockManager(
    initialMode: VaultLockMode = VaultLockMode.TIMED_GRACE_PERIOD,
    initialGraceMinutes: Int = 5
) {
    private val _isUnlocked = MutableStateFlow(initialMode == VaultLockMode.DEVICE_UNLOCK_ONLY)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    var mode: VaultLockMode = initialMode
    var gracePeriodMinutes: Int = initialGraceMinutes
    private var lastBackgroundedEpochMs: Long = 0L

    fun onAppBackgrounded(nowMs: Long = System.currentTimeMillis()) {
        lastBackgroundedEpochMs = nowMs
        if (mode == VaultLockMode.STRICT_IMMEDIATE) {
            _isUnlocked.value = false
        }
    }

    fun onAppForegrounded(nowMs: Long = System.currentTimeMillis()) {
        when (mode) {
            VaultLockMode.DEVICE_UNLOCK_ONLY,
            VaultLockMode.PER_ACCOUNT_LOCK -> _isUnlocked.value = true
            VaultLockMode.STRICT_IMMEDIATE -> Unit
            VaultLockMode.TIMED_GRACE_PERIOD -> {
                if (lastBackgroundedEpochMs > 0L &&
                    (nowMs - lastBackgroundedEpochMs) >= gracePeriodMinutes * 60_000L
                ) {
                    _isUnlocked.value = false
                }
            }
        }
    }

    fun markUnlocked() { _isUnlocked.value = true }
    fun lockNow() { _isUnlocked.value = false }
}
