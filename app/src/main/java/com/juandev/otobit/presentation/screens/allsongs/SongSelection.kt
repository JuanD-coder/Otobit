package com.juandev.otobit.presentation.screens.allsongs

import android.app.Activity
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.juandev.otobit.R
import com.juandev.otobit.core.components.ChromeContentGap
import com.juandev.otobit.core.components.FloatingSideMargin
import com.juandev.otobit.core.components.LocalBottomChromePadding
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.screens.playlist.AddToPlaylistDialog
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.components.OtobitMessageHost

/** What a list of songs is doing: the selected rows, and the songs waiting in the playlist or the delete dialog. */
class SongListState(
    selected: Set<Long> = emptySet(),
    adding: List<Long> = emptyList(),
    deleting: List<Long> = emptyList(),
) {
    var selected by mutableStateOf(selected)
        private set
    var adding by mutableStateOf(adding)
    var deleting by mutableStateOf(deleting)

    val selecting: Boolean get() = selected.isNotEmpty()

    fun toggle(id: Long) { selected = if (id in selected) selected - id else selected + id }
    fun selectAll(songs: List<SongData>) { selected = songs.mapTo(LinkedHashSet()) { it.id } }
    fun clear() { selected = emptySet() }

    /** The selected songs of [songs], in list order; a selected song that left the list doesn't count. */
    fun chosen(songs: List<SongData>): List<SongData> = songs.filter { it.id in selected }

    /** The menu of one row. */
    fun menuFor(song: SongData, onEditInfo: (Long) -> Unit, onRemove: ((Long) -> Unit)? = null): List<SongMenuItem> = buildList {
        add(SongMenuItem("Edit info", R.drawable.ic_chunky_edit, tile = true) { onEditInfo(song.id) })
        add(SongMenuItem("Add to playlist", R.drawable.ic_chunky_add, tile = true) { adding = listOf(song.id) })
        if (onRemove != null) add(SongMenuItem("Remove from playlist", R.drawable.ic_chunky_remove) { onRemove(song.id) })
        add(SongMenuItem("Select", R.drawable.ic_chunky_select) { toggle(song.id) })
        add(SongMenuItem("Delete from device", R.drawable.ic_chunky_trash, danger = true) { deleting = listOf(song.id) })
    }

    companion object {
        val Saver = listSaver<SongListState, ArrayList<Long>>(
            save = { listOf(ArrayList(it.selected), ArrayList(it.adding), ArrayList(it.deleting)) },
            restore = { SongListState(it[0].toSet(), it[1], it[2]) },
        )
    }
}

private val PillHeight = 64.dp

/** Bottom padding of a song list: the bottom chrome, plus the selection pill while it shows. */
@Composable
fun songListBottomPadding(state: SongListState?): Dp =
    LocalBottomChromePadding.current + if (state?.selecting == true) PillHeight + ChromeContentGap else 0.dp

@Composable
fun rememberSongListState(): SongListState = rememberSaveable(saver = SongListState.Saver) { SongListState() }

/**
 * Put it last in the Box of a screen that lists [songs]: the selection pill over the bottom chrome, its dialogs and
 * the deletion. [onRemove] adds "Remove from playlist".
 */
@Composable
fun BoxScope.SongListActions(
    state: SongListState,
    songs: List<SongData>,
    onPlay: (List<SongData>) -> Unit,
    onRemove: ((List<Long>) -> Unit)? = null,
    viewModel: SongDeleteViewModel = hiltViewModel(),
) {
    SongDeleteRequests(viewModel)
    BackHandler(enabled = state.selecting) { state.clear() }
    val above = Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBottomChromePadding.current)
    AnimatedVisibility(
        visible = state.selecting,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
        modifier = above,
    ) {
        val chosen = state.chosen(songs)
        SelectionPill(
            count = chosen.size,
            onClose = state::clear,
            onPlay = { onPlay(chosen); state.clear() },
            onAdd = { state.adding = chosen.map { it.id } },
            onDelete = { state.deleting = chosen.map { it.id } },
            onSelectAll = { state.selectAll(songs) },
            onRemove = onRemove?.let { remove -> { remove(chosen.map { it.id }); state.clear() } },
        )
    }
    OtobitMessageHost(viewModel.messages, above)

    if (state.adding.isNotEmpty()) {
        AddToPlaylistDialog(songIds = state.adding, onAdded = state::clear, onDismiss = { state.adding = emptyList() })
    }
    if (state.deleting.isNotEmpty()) {
        DeleteSongsDialog(
            count = state.deleting.size,
            title = songs.find { it.id == state.deleting.first() }?.title,
            onConfirm = { viewModel.delete(state.deleting); state.deleting = emptyList(); state.clear() },
            onDismiss = { state.deleting = emptyList() },
        )
    }
}

@Composable
private fun SelectionPill(
    count: Int,
    onClose: () -> Unit,
    onPlay: () -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit,
    onSelectAll: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    var more by remember { mutableStateOf(false) }
    Surface(
        shape = CircleShape,
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
        shadowElevation = 8.dp,
        modifier = Modifier.padding(horizontal = FloatingSideMargin).fillMaxWidth().height(PillHeight),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
            IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Cancel selection") }
            Text(
                "$count selected",
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            val any = count > 0
            ChunkyIconButton(onClick = { if (any) onPlay() }) { Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = "Play selected") }
            ChunkyIconButton(onClick = { if (any) onAdd() }) { Icon(painterResource(R.drawable.ic_chunky_playlists), contentDescription = "Add selected to playlist") }
            ChunkyIconButton(onClick = { if (any) onDelete() }) { Icon(painterResource(R.drawable.ic_chunky_trash), contentDescription = "Delete selected from device") }
            Box {
                ChunkyIconButton(onClick = { more = true }) { Icon(painterResource(R.drawable.ic_chunky_more_vert), contentDescription = "More selection options") }
                OtobitMenu(expanded = more, onDismissRequest = { more = false }) {
                    OtobitMenuItem("Select all", { more = false; onSelectAll() }, painterResource(R.drawable.ic_chunky_select))
                    if (onRemove != null && any) OtobitMenuItem("Remove from playlist", { more = false; onRemove() }, painterResource(R.drawable.ic_chunky_remove))
                }
            }
        }
    }
}

/** Shows the permission requests Android needs for the deletions of [viewModel]. */
@Composable
fun SongDeleteRequests(viewModel: SongDeleteViewModel) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onAnswer(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(viewModel) {
        viewModel.deleteRequests.collect { uris ->
            try {
                val request = MediaStore.createDeleteRequest(context.contentResolver, uris.map(Uri::parse))
                launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            } catch (e: Exception) {
                viewModel.requestUnavailable()
            }
        }
    }
}

@Composable
internal fun DeleteSongsDialog(count: Int, title: String?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = if (count == 1) "Delete song?" else "Delete $count songs?",
        icon = painterResource(R.drawable.ic_chunky_trash),
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
            ) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Text(
            if (count == 1) "“${title ?: "This song"}” will be deleted from this device. You can't undo this."
            else "The files will be deleted from this device. You can't undo this.",
        )
    }
}
