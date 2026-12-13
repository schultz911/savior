package com.example.security

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom

object AppSecurityManager {

    private const val EXTRA_INTERNAL_INTENT_TOKEN = "com.example.savior.INTERNAL_INTENT_TOKEN"

    private val processIntentToken: String by lazy {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(it) }
    }

    /** Signs an internal PendingIntent/Intent so exported MainActivity can reject forged external extras. */
    fun signInternalIntent(intent: Intent): Intent {
        intent.putExtra(EXTRA_INTERNAL_INTENT_TOKEN, processIntentToken)
        return intent
    }

    /** Returns true only when [intent] carries this process's unforgeable internal token. */
    fun isTrustedInternalIntent(intent: Intent?): Boolean {
        val candidate = intent?.getStringExtra(EXTRA_INTERNAL_INTENT_TOKEN) ?: return false
        return MessageDigest.isEqual(
            candidate.toByteArray(Charsets.UTF_8),
            processIntentToken.toByteArray(Charsets.UTF_8)
        )
    }

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private var lastBackgroundTimestamp: Long = 0L

    @Volatile
    var isAwaitingActivityResult: Boolean = false

    @Volatile
    private var awaitingActivityResultStartedAt: Long = 0L

    @Volatile
    private var isBackgrounded: Boolean = false

    @Volatile
    private var isPromptActive: Boolean = false

    private const val AWAITING_RESULT_TTL_MS = 60_000L

    fun markAwaitingActivityResult() {
        isAwaitingActivityResult = true
        val now = android.os.SystemClock.elapsedRealtime()
        awaitingActivityResultStartedAt = now
        lastBackgroundTimestamp = now
    }

    fun onActivityResultCompleted() {
        val now = android.os.SystemClock.elapsedRealtime()
        // Android may deliver the result before onStart. Let onStart enforce an expired timeout.
        if (isAwaitingActivityResult && now - awaitingActivityResultStartedAt >= AWAITING_RESULT_TTL_MS) return
        isAwaitingActivityResult = false
        awaitingActivityResultStartedAt = 0L
        isBackgrounded = false
        lastBackgroundTimestamp = now
    }

    fun canAuthenticate(context: Context): Boolean {
        return try {
            val biometricManager = BiometricManager.from(context)
            val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            } else {
                @Suppress("DEPRECATION")
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            }
            val res = biometricManager.canAuthenticate(authenticators)
            if (res == BiometricManager.BIOMETRIC_SUCCESS) {
                true
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
                keyguardManager?.isDeviceSecure == true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun onAppForegrounded(isBiometricEnabled: Boolean, lockTimeoutSeconds: Int) {
        if (!isBiometricEnabled) {
            isAwaitingActivityResult = false
            awaitingActivityResultStartedAt = 0L
            _isLocked.value = false
            return
        }

        val now = android.os.SystemClock.elapsedRealtime()
        val withinAwaitingGrace = isAwaitingActivityResult &&
            awaitingActivityResultStartedAt > 0L &&
            (now - awaitingActivityResultStartedAt) < AWAITING_RESULT_TTL_MS
        if (withinAwaitingGrace) {
            // Returning from permission dialog, SAF file picker, or activity result initiated inside app
            isAwaitingActivityResult = false
            awaitingActivityResultStartedAt = 0L
            isBackgrounded = false
            lastBackgroundTimestamp = now
            return
        }
        if (isAwaitingActivityResult) {
            // Picker grace period expired — lock on return
            isAwaitingActivityResult = false
            awaitingActivityResultStartedAt = 0L
            isBackgrounded = false
            _isLocked.value = true
            return
        }

        if (lastBackgroundTimestamp == 0L) {
            // First cold launch of app session
            _isLocked.value = true
            return
        }

        if (!isBackgrounded) {
            // Configuration change (rotation / dark mode) while continuously in foreground
            return
        }

        isBackgrounded = false
        val elapsedSeconds = (now - lastBackgroundTimestamp) / 1000
        if (elapsedSeconds >= lockTimeoutSeconds) {
            _isLocked.value = true
        }
    }

    fun onAppBackgrounded() {
        if (!isAwaitingActivityResult) {
            isBackgrounded = true
            lastBackgroundTimestamp = android.os.SystemClock.elapsedRealtime()
        }
    }

    fun lock() {
        _isLocked.value = true
    }

    fun unlock() {
        _isLocked.value = false
        isPromptActive = false
        isBackgrounded = false
        lastBackgroundTimestamp = android.os.SystemClock.elapsedRealtime()
    }

    fun promptBiometric(
        activity: FragmentActivity,
        title: String = "Savio₹ Secured",
        subtitle: String = "Confirm biometric or device PIN to access your financial data",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (isPromptActive) return
        if (activity.isFinishing || activity.isDestroyed) return
        if (activity.supportFragmentManager.isStateSaved) return

        if (!canAuthenticate(activity)) {
            lock()
            onError("Authentication is unavailable. Check your device screen lock and try again. Savio remains locked.")
            return
        }

        try {
            isPromptActive = true
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        isPromptActive = false
                        unlock()
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        isPromptActive = false
                        if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_CANCELED
                        ) {
                            onError("Tap 'Unlock Savio₹' to authenticate.")
                        } else {
                            onError("$errString Tap Unlock Savio₹ to retry when available, or check your device screen lock.")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        onError("Authentication failed. Please try again.")
                    }
                }
            )

            val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                promptInfoBuilder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                promptInfoBuilder.setDeviceCredentialAllowed(true)
            }

            prompt.authenticate(promptInfoBuilder.build())
        } catch (e: Exception) {
            isPromptActive = false
            onError("Couldn’t start authentication. Tap Unlock Savio₹ to try again. If this continues, check your device screen lock.")
        }
    }
}
