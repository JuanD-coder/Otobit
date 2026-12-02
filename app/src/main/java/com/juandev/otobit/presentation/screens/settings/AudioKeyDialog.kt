package com.juandev.otobit.presentation.screens.settings

import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.juandev.otobit.presentation.ui.components.OtobitDialog

const val ACOUSTID_URL = "https://acoustid.org/new-application"

/** Status line of the audio recognition section. */
fun audioKeyStatus(keySet: Boolean) = if (keySet) "Key set" else "No key"

/** Explains the free AcoustID key and takes it. The value lives in plain `remember`, never in saved state. */
@Composable
internal fun AudioKeyDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var key by remember { mutableStateOf("") }
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = "AcoustID key",
        confirmButton = { Button(onClick = { onSave(key) }, enabled = key.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Column {
            Text(
                "Otobit recognizes songs with AcoustID. Get a free key for your own application, then paste it here. " +
                    "A fingerprint of the audio (not the audio itself) is sent to AcoustID.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, ACOUSTID_URL.toUri()) }) { Text("Get a free key") }
            OutlinedTextField(
                value = key, onValueChange = { key = it.take(64) }, singleLine = true, label = { Text("Application key") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}
