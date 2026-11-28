// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.company.ithelpdesk.domain.model.TotpEnrollment
import com.company.ithelpdesk.domain.repository.AuthRepository
import com.company.ithelpdesk.ui.components.AppCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TwoFactorViewModel @Inject constructor(
    private val auth: AuthRepository,
) : ViewModel() {
    var enrolled by mutableStateOf(auth.isTotpEnrolled())
        private set
    var enrollment by mutableStateOf<TotpEnrollment?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun startSetup() {
        viewModelScope.launch {
            busy = true
            message = null
            runCatching { auth.startTotpEnrollment() }
                .onSuccess { enrollment = it }
                .onFailure { message = "2FA setup couldn't start. Sign in again and retry." }
            busy = false
        }
    }

    fun confirm(code: String) {
        viewModelScope.launch {
            busy = true
            runCatching { auth.confirmTotpEnrollment(code) }
                .onSuccess {
                    enrolled = true
                    enrollment = null
                    message = "Two-factor authentication is on."
                }
                .onFailure { message = "That code didn't work. Enter the newest code." }
            busy = false
        }
    }

    fun disable() {
        viewModelScope.launch {
            busy = true
            runCatching { auth.disableTotp() }
                .onSuccess {
                    enrolled = false
                    message = "Two-factor authentication is off."
                }
                .onFailure { message = "Couldn't turn off 2FA. Sign in again and retry." }
            busy = false
        }
    }

    fun cancelSetup() {
        enrollment = null
    }
}

/** Profile card: turn authenticator-app two-factor authentication on or off. */
@Composable
fun TwoFactorSetting(viewModel: TwoFactorViewModel = hiltViewModel()) {
    var confirmDisable by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }

    viewModel.enrollment?.let { enrollment ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelSetup() },
            title = { Text("Set up two-factor authentication") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("In your authenticator app, add a new account and enter this setup key:")
                    Text(
                        enrollment.secretKey,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("Then enter the 6-digit code it shows:")
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("6-digit code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.confirm(code) }, enabled = !viewModel.busy) { Text("Turn on 2FA") }
            },
            dismissButton = { TextButton(onClick = { viewModel.cancelSetup() }) { Text("Cancel") } },
        )
    }

    if (confirmDisable) {
        AlertDialog(
            onDismissRequest = { confirmDisable = false },
            title = { Text("Turn off two-factor authentication?") },
            text = { Text("Your account will go back to password-only sign-in.") },
            confirmButton = {
                TextButton(onClick = { viewModel.disable(); confirmDisable = false }) {
                    Text("Turn off", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDisable = false }) { Text("Cancel") } },
        )
    }

    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Two-factor authentication", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (viewModel.enrolled) "On — a code is needed at sign-in"
                    else "Off — add an authenticator code at sign-in",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                viewModel.message?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(8.dp))
            if (viewModel.enrolled) {
                OutlinedButton(onClick = { confirmDisable = true }, shape = CircleShape) { Text("Turn off") }
            } else {
                OutlinedButton(onClick = { viewModel.startSetup() }, shape = CircleShape, enabled = !viewModel.busy) {
                    Text("Set up")
                }
            }
        }
    }
}
