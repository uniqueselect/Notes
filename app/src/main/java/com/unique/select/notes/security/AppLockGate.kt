package com.unique.select.notes.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.core.content.ContextCompat

@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val activity = LocalContext.current as? FragmentActivity
    val prefs = LocalContext.current.getSharedPreferences("unique_select_settings", android.content.Context.MODE_PRIVATE)
    val method = prefs.getString("App Lock_method", null)
    val stored = prefs.getString("App Lock_credential", null)
    var unlocked by remember { mutableStateOf(!prefs.getBoolean("app_lock", false) || (method != "BIOMETRIC" && stored == null)) }
    var value by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    if (unlocked) content() else AlertDialog(
        onDismissRequest = {},
        title = { Text("Unlock Unique Select Notes") },
        text = {
            Column {
                if (method == "BIOMETRIC") Text("Authenticate with your enrolled fingerprint or device biometric.")
                else OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), label = { Text(if (method == "PASSWORD") "Password" else "PIN") }, singleLine = true)
                if (error.isNotBlank()) Text(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (method == "BIOMETRIC") {
                    if (activity != null) {
                        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlocked = true }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { error = errString.toString() }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Unique Select Notes").setSubtitle("Confirm your identity").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL).build())
                    }
                } else if (stored != null && CredentialHasher.verify(value.toCharArray(), stored)) unlocked = true
                else error = "Incorrect PIN or password."
            }) { Text(if (method == "BIOMETRIC") "Authenticate" else "Unlock") }
        }
    )
}
