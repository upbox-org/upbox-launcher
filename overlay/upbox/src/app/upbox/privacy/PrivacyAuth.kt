// upbox: device credential / biometric authentication for the privacy screen.
package app.upbox.privacy

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi

object PrivacyAuth {
    const val ERROR_BIOMETRIC_CANCELED = -1

    fun usesPlatformBiometricPrompt(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /**
     * API 30+ BiometricPrompt with biometric or device credential fallback. API 26-29 uses
     * KeyguardManager's confirm-credential intent from the vault activity instead.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun authenticateWithBiometric(
        activity: Activity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (errorCode: Int, message: String) -> Unit,
    ) {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errorCode, errString.toString())
                }
            },
        )
    }
}
