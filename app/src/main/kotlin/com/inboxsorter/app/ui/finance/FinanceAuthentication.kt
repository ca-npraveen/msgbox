package com.inboxsorter.app.ui.finance

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

@Suppress("DEPRECATION")
@Composable
fun rememberFinanceAuthentication(onResult: (Boolean) -> Unit): () -> Unit {
  val activity = checkNotNull(LocalActivity.current as? FragmentActivity)
  val callback = rememberUpdatedState(onResult)
  val credential = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
    callback.value(it.resultCode == Activity.RESULT_OK)
  }
  val lock = activity.getSystemService(KeyguardManager::class.java)
  val authenticators = if (Build.VERSION.SDK_INT >= 30) {
    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
  } else BiometricManager.Authenticators.BIOMETRIC_STRONG
  val prompt = remember(activity) {
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
        callback.value(true)
      }
      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        callback.value(false)
      }
    })
  }
  return {
    val legacy = if (Build.VERSION.SDK_INT < 30 && lock?.isDeviceSecure == true) {
      lock.createConfirmDeviceCredentialIntent("Unlock Finance", "Use your screen lock")
    } else null
    if (legacy != null) credential.launch(legacy)
    else if (BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS) {
      val info = BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Finance")
        .setAllowedAuthenticators(authenticators)
      if (Build.VERSION.SDK_INT < 30) info.setNegativeButtonText("Cancel")
      prompt.authenticate(info.build())
    } else callback.value(false)
  }
}
