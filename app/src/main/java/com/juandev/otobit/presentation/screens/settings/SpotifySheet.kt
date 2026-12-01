package com.juandev.otobit.presentation.screens.settings

import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.juandev.otobit.domain.repository.SpotifyStatus
import com.juandev.otobit.presentation.ui.components.OtobitSheet

private const val DASHBOARD_URL = "https://developer.spotify.com/dashboard"

/** Statuses of the Spotify link, as shown in Settings and in the sheet. */
internal fun spotifyStatus(status: SpotifyStatus, attempt: SettingsViewModel.SpotifyAttempt) = when {
    status == SpotifyStatus.CONNECTED -> "Connected"
    status == SpotifyStatus.NEEDS_RECONNECT -> "Reconnect needed"
    attempt == SettingsViewModel.SpotifyAttempt.INVALID -> "Invalid credentials"
    else -> "Not connected"
}

/**
 * How-to plus the two credential fields. The values live in plain `remember` on purpose: `rememberSaveable`
 * would copy the secret into the saved instance state.
 */
@Composable
internal fun SpotifySheet(
    attempt: SettingsViewModel.SpotifyAttempt,
    onTest: (clientId: String, clientSecret: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var clientId by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val testing = attempt == SettingsViewModel.SpotifyAttempt.TESTING
    OtobitSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Connect Spotify", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Optional. Otobit uses your own Spotify developer app to find more matches and artist links. Requires Spotify Premium.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Step("1", "Open the Spotify developer dashboard and log in.")
            TextButton(onClick = { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, DASHBOARD_URL.toUri()) }) { Text("Open dashboard") }
            Step("2", "Create an app: any name, tick Web API, any redirect URI.")
            Step("3", "Open its Settings and copy the Client ID and Client secret below.")
            OutlinedTextField(
                value = clientId, onValueChange = { clientId = it.take(128) }, singleLine = true, label = { Text("Client ID") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = secret, onValueChange = { secret = it.take(128) }, singleLine = true, label = { Text("Client secret") },
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(if (shown) "Hide" else "Show") } },
                modifier = Modifier.fillMaxWidth(),
            )
            when (attempt) {
                SettingsViewModel.SpotifyAttempt.INVALID -> Text("Invalid credentials", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                SettingsViewModel.SpotifyAttempt.UNREACHABLE -> Text("Couldn't reach Spotify. Check your connection.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                SettingsViewModel.SpotifyAttempt.STORE_FAILED -> Text("Couldn't store the credentials securely", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                else -> Unit
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(onClick = { onTest(clientId, secret) }, enabled = !testing && clientId.isNotBlank() && secret.isNotBlank()) {
                    Text(if (testing) "Testing..." else "Test & save")
                }
            }
        }
    }
}

@Composable
private fun Step(number: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(number, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
