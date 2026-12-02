package com.juandev.otobit.presentation.screens.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.ArtistCandidate
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.ChunkyTonalIconButton
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.SearchingView
import com.juandev.otobit.presentation.ui.components.StateKind
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.presentation.ui.components.bounceClickable

/** Pictures found in every service for an artist, the one most of them agree on first; the user keeps one. */
@Composable
internal fun ArtistPhotoSheet(
    state: ArtistPhotoSearch,
    onSearch: (String) -> Unit,
    onUse: (ArtistCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(state.query) }
    val keyboard = LocalSoftwareKeyboardController.current
    val search = { keyboard?.hide(); onSearch(query) }
    val result = state.result
    OtobitSheet(onDismissRequest = onDismiss, heightFraction = 0.9f) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose a picture", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, label = { Text("Artist") }, shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.weight(1f),
                )
                ChunkyTonalIconButton(onClick = { search() }) { Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = "Search") }
            }
            if (state.failed) Note("That picture couldn't be downloaded. Try another one.", error = true)
            if (!state.searching && !result.offline && result.failed.isNotEmpty()) Note("No answer from ${result.failed.joinToString(", ")}")
        }
        when {
            state.searching -> SearchingView("Asking every service…", Modifier.navigationBarsPadding())
            result.offline -> StateView("You're offline", Modifier.navigationBarsPadding(), "Pictures are searched on the internet.", StateKind.OFFLINE, actionLabel = "Try again", onAction = search)
            result.candidates.isEmpty() -> StateView("No pictures found", Modifier.navigationBarsPadding(), "Try the name in another language, or shorter.", StateKind.SEARCH)
            else -> LazyColumn(
                Modifier.fillMaxWidth().imePadding().navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(result.candidates, key = { it.imageUrl }) { candidate ->
                    CandidateRow(candidate, best = candidate === result.candidates.first() && candidate.voters.size > 1, saving = state.saving == candidate.imageUrl) { onUse(candidate) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CandidateRow(candidate: ArtistCandidate, best: Boolean, saving: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (best) colors.onPrimaryContainer else colors.onSurface
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (best) colors.primaryContainer else colors.surfaceContainerHigh)
            .bounceClickable(onClick).semantics { contentDescription = "Use this picture" }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(88.dp), Alignment.Center) {
            ArtworkImage(candidate.imageUrl, Modifier.matchParentSize(), RoundedCornerShape(20.dp))
            if (saving) Box(Modifier.size(56.dp).clip(CircleShape).background(colors.surface), Alignment.Center) { LoadingIndicator(Modifier.size(44.dp)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(candidate.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(voteLabel(candidate), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.85f))
            if (candidate.fans > 0) Text("%,d fans".format(candidate.fans), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.7f))
        }
    }
}

/** "3 votes: Deezer, Spotify, Your songs". */
internal fun voteLabel(candidate: ArtistCandidate): String =
    candidate.voters.size.let { n -> "$n ${if (n == 1) "vote" else "votes"}: ${candidate.voters.joinToString(", ")}" }

@Composable
private fun Note(text: String, error: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val color = if (error) colors.error else colors.onSurfaceVariant
        Icon(painterResource(R.drawable.ic_chunky_warning), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
