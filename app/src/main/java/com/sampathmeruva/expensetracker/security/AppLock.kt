package com.sampathmeruva.expensetracker.security

import android.app.KeyguardManager
import android.os.SystemClock
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Keeps the main screens behind the phone's fingerprint, face or PIN. */
object AppLock {
    private const val GRACE_MS = 30_000L
    private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    var unlocked by mutableStateOf(false)
        private set
    private var leftAt: Long? = null

    fun onLeave() {
        leftAt = SystemClock.elapsedRealtime()
    }

    /** Locks again if the app was away for longer than the grace period. */
    fun onReturn() {
        val left = leftAt ?: return
        if (SystemClock.elapsedRealtime() - left > GRACE_MS) unlocked = false
        leftAt = null
    }

    /** False only when the phone itself has no screen lock to check against. */
    fun phoneHasLock(activity: FragmentActivity): Boolean =
        activity.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun prompt(activity: FragmentActivity, onError: (String) -> Unit) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                unlocked = true
            }

            override fun onAuthenticationError(code: Int, message: CharSequence) {
                onError(message.toString())
            }
        }
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Expense Tracker")
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build(),
        )
    }

    /** Only for phones without a screen lock. */
    fun continueWithoutLock(activity: FragmentActivity) {
        if (!phoneHasLock(activity)) unlocked = true
    }
}
