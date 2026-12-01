package com.juandev.otobit.presentation.screens.metadata

import android.app.Activity
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.domain.repository.TagWriteResult
import com.juandev.otobit.presentation.ui.components.OtobitSheet

/**
 * Connects [viewModel] to the system: each consent request becomes one `MediaStore.createWriteRequest` for all its
 * files (Android grants it without a dialog when "Media management apps" is on), and the batch sheet shows progress.
 */
@Composable
fun TagWriteEffects(viewModel: TagWriteViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsent(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(viewModel) {
        viewModel.consentRequests.collect { uris ->
            try {
                val request = MediaStore.createWriteRequest(context.contentResolver, uris.map(Uri::parse))
                launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            } catch (e: Exception) {
                viewModel.consentUnavailable()
            }
        }
    }
    if (state.showSheet) TagWriteSheet(state, viewModel::dismissSheet)
}

/** "Saving to files": progress while writing, then one row per file with its result. */
@Composable
private fun TagWriteSheet(state: TagWriteState, onDismiss: () -> Unit) {
    OtobitSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val progress = state.running
            Text(if (progress != null) "Saving to files" else "Saved", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (progress != null) {
                LinearProgressIndicator(progress = { progress.done / progress.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                Text("${progress.done} of ${progress.total}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.results, key = { it.first }) { (id, result) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.names[id].orEmpty(), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        val ok = result is TagWriteResult.Ok
                        Text(
                            if (result is TagWriteResult.Failed) result.reason else "Saved",
                            color = if (ok) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            if (progress == null) Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) { Text("Done") }
        }
    }
}
