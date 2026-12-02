package com.juandev.otobit.presentation.screens.artists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.presentation.screens.metadata.TagWriteEffects
import com.juandev.otobit.presentation.screens.metadata.TagWriteViewModel
import com.juandev.otobit.presentation.ui.components.OtobitSheet

/** Artist names that look like one artist: pick the variants to merge and the name to keep. */
@Composable
fun ArtistMergeSheet(
    onDismiss: () -> Unit,
    viewModel: ArtistMergeViewModel = hiltViewModel(),
    tagWriter: TagWriteViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TagWriteEffects(tagWriter)
    // Writing files and merging or undoing change the same songs: one at a time.
    val busy = state.busy || tagWriter.state.collectAsStateWithLifecycle().value.running != null
    OtobitSheet(onDismissRequest = onDismiss, heightFraction = 0.9f) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Duplicate artists", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            state.notice?.let { n ->
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(n.text, style = MaterialTheme.typography.bodyLarge)
                        Row {
                            if (n.undoable) TextButton(onClick = viewModel::undo, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo") }
                            if (n.songIds.isNotEmpty()) TextButton(
                                onClick = { tagWriter.saveSongs(n.songIds, showSheet = true, artistOnly = true, onWritten = viewModel::fileWritten) },
                                enabled = !busy,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Also write to the music files") }
                        }
                    }
                }
            }
            if (state.groups.isEmpty()) {
                Text("No duplicate artists found", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))
            }
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.groups, key = { it.id }) { g -> GroupCard(g, busy, viewModel) }
            }
        }
    }
}

@Composable
private fun GroupCard(g: GroupUi, busy: Boolean, vm: ArtistMergeViewModel) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (g.suggested) Text("Suggested: one character apart", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            g.variants.forEach { v ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp)
                            .toggleable(value = v.selected, role = Role.Checkbox, onValueChange = { vm.toggle(g.id, v.name) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = v.selected, onCheckedChange = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text("\"${v.name}\"", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                            Text(songCountLabel(v.songs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        Modifier.heightIn(min = 48.dp).selectable(selected = g.keep == v.name, role = Role.RadioButton, onClick = { vm.setKeep(g.id, v.name) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = g.keep == v.name, onClick = null)
                        Text("Keep", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
                    }
                }
            }
            OutlinedTextField(
                value = g.keep, onValueChange = { vm.setKeep(g.id, it) }, singleLine = true,
                label = { Text("Name to keep") }, modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { vm.merge(g.id) }, enabled = g.canMerge && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Merge") }
        }
    }
}
