package com.glassos.launcher.system

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi

/** Asks for the phone's own lock: fingerprint, face or PIN. The launcher never sees any of them. */
class OwnerCheck(private val activity: Activity, private val askPin: (Intent) -> Unit) {

    private var onOwner: (() -> Unit)? = null

    /** The phone's own PIN screen is up. */
    val isAsking: Boolean get() = onOwner != null

    val hasLock: Boolean
        get() = activity.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun ask(title: String, onOwner: () -> Unit) {
        if (!hasLock) return onOwner()
        this.onOwner = onOwner
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) prompt(title) else {
            @Suppress("DEPRECATION")
            activity.getSystemService(KeyguardManager::class.java)
                ?.createConfirmDeviceCredentialIntent(title, null)?.let(askPin)
        }
    }

    /** The answer of the PIN screen that phones before Android 11 show. */
    fun onPinResult(passed: Boolean) {
        val then = onOwner
        onOwner = null
        if (passed) then?.invoke()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun prompt(title: String) {
        runCatching {
            BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build()
                .authenticate(
                    CancellationSignal(), activity.mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onPinResult(true)
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = onPinResult(false)
                    }
                )
        }.onFailure { onPinResult(false) }
    }
}
