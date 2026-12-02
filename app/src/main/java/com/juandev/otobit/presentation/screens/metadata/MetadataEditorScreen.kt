package com.juandev.otobit.presentation.screens.metadata

import com.juandev.otobit.core.components.LocalBottomChromePadding
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.juandev.otobit.R
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.presentation.ui.components.ArtworkBackdrop
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import androidx.compose.ui.semantics.Role
import com.juandev.otobit.core.metadata.SONG_LANGUAGES
import com.juandev.otobit.core.metadata.languageName
import com.juandev.otobit.core.metadata.languageOf
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.components.OtobitMessageHost
import com.juandev.otobit.presentation.ui.components.RomajiLine
import com.juandev.otobit.presentation.ui.components.appearStaggered
import com.juandev.otobit.presentation.ui.components.bounceClickable
import com.juandev.otobit.presentation.ui.components.rememberEffectsSpec
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MetadataEditorScreen(
    onBack: () -> Unit,
    /** Where the "Open Settings" button of a missing or rejected audio key goes; hidden when null. */
    onOpenSettings: (() -> Unit)? = null,
    viewModel: MetadataEditorViewModel = hiltViewModel(),
    tagWriter: TagWriteViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val artistImage by viewModel.artistImage.collectAsStateWithLifecycle()
    val form = state.form
    var searching by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val copy = withContext(Dispatchers.IO) { copyToCache(context, uri) }
            if (copy != null) viewModel.setCover(copy) else viewModel.coverPickFailed()
        }
    }
    TagWriteEffects(tagWriter)
    val saveToFile = { viewModel.save { state.song?.let { tagWriter.saveSongs(listOf(it.id)) } } }
    val leave = { if (form.dirty) confirmLeave = true else onBack() }
    // Back with unsaved changes asks first; otherwise the system's predictive back plays the screen transition.
    BackHandler(enabled = form.dirty && !confirmLeave) { confirmLeave = true }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        ArtworkBackdrop(PlayerBackground.BLUR, state.cover, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(dirty = form.dirty, onBack = leave, onSave = { viewModel.save() }, onSaveToFile = saveToFile, menuOpen = menuOpen, onMenu = { menuOpen = it }, onReset = { confirmReset = true })
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
                    .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = LocalBottomChromePadding.current),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Header(
                    cover = state.cover, artist = form.current.artist, artistImage = artistImage,
                    fileName = state.song?.displayName.orEmpty(),
                    onChangeCover = viewModel::openPicker,
                )
                FilledTonalButton(
                    onClick = { searching = true; if (state.search is SearchState.Idle) viewModel.search() },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = null)
                    Spacer(Modifier.size(10.dp))
                    Text("Find metadata", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    @Composable
                    fun field(f: MetadataField, label: String, modifier: Modifier = Modifier, numeric: Boolean = false) = EditorField(
                        label = label, value = form.current[f], source = form.source(f), locked = f in form.locked,
                        onValueChange = { viewModel.edit(f, it) }, onToggleLock = { viewModel.toggleLock(f) },
                        numeric = numeric, romaji = !numeric, modifier = modifier,
                    )
                    field(MetadataField.TITLE, "Title", Modifier.appearStaggered(0, "ed-title"))
                    field(MetadataField.ARTIST, "Artist", Modifier.appearStaggered(1, "ed-artist"))
                    field(MetadataField.ALBUM, "Album", Modifier.appearStaggered(2, "ed-album"))
                    field(MetadataField.ALBUM_ARTIST, "Album artist", Modifier.appearStaggered(3, "ed-albumartist"))
                    Row(Modifier.appearStaggered(4, "ed-numbers"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        field(MetadataField.YEAR, "Year", Modifier.weight(1.2f), numeric = true)
                        field(MetadataField.TRACK, "Track", Modifier.weight(1f), numeric = true)
                        field(MetadataField.DISC, "Disc", Modifier.weight(1f), numeric = true)
                    }
                    field(MetadataField.GENRE, "Genre", Modifier.appearStaggered(5, "ed-genre"))
                    LanguageField(
                        code = form.current.language,
                        detected = languageOf(form.current.title, form.current.artist, form.current.album),
                        source = form.source(MetadataField.LANGUAGE), locked = MetadataField.LANGUAGE in form.locked,
                        onPick = { viewModel.edit(MetadataField.LANGUAGE, it) }, onToggleLock = { viewModel.toggleLock(MetadataField.LANGUAGE) },
                        modifier = Modifier.appearStaggered(6, "ed-language"),
                    )
                }
                OutlinedButton(onClick = saveToFile, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_edit), contentDescription = null)
                    Spacer(Modifier.size(10.dp))
                    Text("Save to file", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                // Room for the mini player, which floats over the bottom of the screen.
                Spacer(Modifier.height(104.dp))
            }
        }
        OtobitMessageHost(viewModel.messages, Modifier.align(Alignment.BottomCenter))
        OtobitMessageHost(tagWriter.messages, Modifier.align(Alignment.BottomCenter))
    }

    state.picker?.let { p ->
        CoverPickerSheet(
            picker = p, hasOverride = state.hasCoverOverride,
            onDismiss = viewModel::closePicker,
            onGallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onUseFile = viewModel::useFileCover, onPreview = viewModel::previewCover,
            onWholeAlbum = viewModel::setWholeAlbum, onApply = viewModel::applyPickedCover, onRetry = viewModel::retryPicker,
        )
    }
    if (searching) {
        MetadataSearchSheet(
            state = state, artistImage = artistImage,
            onDismiss = { searching = false; viewModel.cancelRecognition() },
            onFindNames = viewModel::findNames, onSearchAs = viewModel::searchAs,
            onRecognize = viewModel::recognize, onCancelRecognition = viewModel::cancelRecognition,
            onOpenSettings = onOpenSettings?.let { open -> { searching = false; viewModel.cancelRecognition(); open() } },
            onQuery = viewModel::setQuery, onSearch = viewModel::search, onSelect = viewModel::select,
            onToggle = viewModel::toggleChecked, onApply = { all -> viewModel.apply(all) { searching = false } },
        )
    }
    if (confirmLeave) {
        OtobitDialog(
            onDismissRequest = { confirmLeave = false },
            title = "Discard changes?",
            icon = painterResource(R.drawable.ic_chunky_edit),
            confirmButton = { Button(onClick = { confirmLeave = false; onBack() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Keep editing") } },
        ) { Text("Your edits to this song haven't been saved.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (confirmReset) {
        OtobitDialog(
            onDismissRequest = { confirmReset = false },
            title = "Reset to file tags?",
            icon = painterResource(R.drawable.ic_chunky_info),
            confirmButton = { Button(onClick = { confirmReset = false; viewModel.reset() }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        ) { Text("Every edit and the custom cover of this song are removed. The audio file is not touched.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun TopBar(dirty: Boolean, onBack: () -> Unit, onSave: () -> Unit, onSaveToFile: () -> Unit, menuOpen: Boolean, onMenu: (Boolean) -> Unit, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ChunkyIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Text("Edit info", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Button(onClick = onSave, enabled = dirty) { Text("Save") }
        Box {
            ChunkyIconButton(onClick = { onMenu(true) }) { Icon(painterResource(R.drawable.ic_chunky_more), contentDescription = "More options") }
            OtobitMenu(expanded = menuOpen, onDismissRequest = { onMenu(false) }) {
                OtobitMenuItem("Save to file", { onMenu(false); onSaveToFile() })
                OtobitMenuItem("Reset to file tags", { onMenu(false); onReset() })
            }
        }
    }
}

/** Big cover over the blurred backdrop with the change-cover chip, the artist avatar and the file name. */
@Composable
private fun Header(cover: String?, artist: String, artistImage: String?, fileName: String, onChangeCover: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(208.dp)) {
            Crossfade(cover, animationSpec = rememberEffectsSpec(), label = "editorCover") { model ->
                ArtworkImage(model, Modifier.fillMaxSize().shadow(16.dp, RoundedCornerShape(32.dp)), RoundedCornerShape(32.dp))
            }
            ArtistAvatar(artist, artistImage, 52.dp, Modifier.align(Alignment.TopEnd).padding(8.dp).border(3.dp, MaterialTheme.colorScheme.surface, CircleShape))
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f))
                    .bounceClickable(onChangeCover).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_chunky_edit), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Change cover", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            fileName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** The artist's picture when there is one, else a generated initial; a real image source plugs in via ArtistImageSource. */
@Composable
fun ArtistAvatar(name: String, imagePath: String?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(size).clip(CircleShape).background(colors.tertiaryContainer), contentAlignment = Alignment.Center) {
        if (imagePath != null) {
            AsyncImage(imagePath, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val initial = name.trim().firstOrNull()?.uppercase() ?: "?"
            Text(initial, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onTertiaryContainer)
        }
    }
}

/** Label above, rounded filled container, clear button, lock and source tag; the border animates on focus. */
@Composable
private fun EditorField(
    label: String,
    value: String,
    source: FieldSource,
    locked: Boolean,
    onValueChange: (String) -> Unit,
    onToggleLock: () -> Unit,
    numeric: Boolean,
    romaji: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val reduced = rememberReducedMotion()
    val border by animateColorAsState(if (focused) colors.primary else colors.surfaceContainerHighest, if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(160), label = "fieldBorder")
    val container by animateColorAsState(if (focused) colors.surfaceContainerHigh else colors.surfaceContainerHighest, if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(160), label = "fieldContainer")
    val borderWidth by animateDpAsState(if (focused) 2.dp else 0.dp, label = "fieldBorderWidth")
    Column(modifier) {
        FieldLabel(label, source.takeIf { !numeric }, locked, onToggleLock, if (focused) colors.primary else colors.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(container).border(borderWidth, border, RoundedCornerShape(18.dp)).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value, onValueChange = onValueChange, singleLine = true, interactionSource = interaction,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            )
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                if (value.isNotEmpty() && focused) {
                    Box(Modifier.size(32.dp).clip(CircleShape).bounceClickable { onValueChange("") }, contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear $label", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (romaji && value.isNotBlank()) RomajiLine(value, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
    }
}

/** The field's name, where its value comes from and its lock. */
@Composable
private fun FieldLabel(label: String, source: FieldSource?, locked: Boolean, onToggleLock: () -> Unit, color: androidx.compose.ui.graphics.Color) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = color)
        Spacer(Modifier.weight(1f))
        source?.let { SourceTag(it) }
        Box(
            Modifier.size(32.dp).clip(CircleShape).bounceClickable(onToggleLock),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (locked) R.drawable.ic_chunky_lock else R.drawable.ic_chunky_lock_open),
                contentDescription = if (locked) "$label is locked, tap to unlock" else "Lock $label",
                tint = if (locked) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** What the language field shows: the chosen one, else the one the titles give away. */
fun languageLabel(code: String, detected: String?): String = when {
    code.isNotBlank() -> languageName(code)
    detected != null -> "${languageName(detected)} (detected)"
    else -> "Not set"
}

@Composable
private fun LanguageField(
    code: String, detected: String?, source: FieldSource, locked: Boolean, onPick: (String) -> Unit, onToggleLock: () -> Unit, modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        FieldLabel("Language", source.takeIf { code.isNotBlank() }, locked, onToggleLock, colors.onSurfaceVariant)
        Box {
            Text(
                languageLabel(code, detected), style = MaterialTheme.typography.bodyLarge, color = if (code.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerHighest)
                    .clickable(onClickLabel = "Choose the language", role = Role.DropdownList) { open = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            )
            OtobitMenu(expanded = open, onDismissRequest = { open = false }) {
                if (code.isNotBlank()) OtobitMenuItem("Not set", { open = false; onPick("") })
                SONG_LANGUAGES.forEach { l -> OtobitMenuItem(languageName(l), { open = false; onPick(l) }) }
            }
        }
        Text(
            "Helps to find the right artist and photo", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, top = 2.dp),
        )
    }
}

@Composable
private fun SourceTag(source: FieldSource) {
    val colors = MaterialTheme.colorScheme
    val (text, bg, fg) = when (source) {
        FieldSource.FILE -> Triple("from file", colors.surfaceContainerHighest, colors.onSurfaceVariant)
        FieldSource.ONLINE -> Triple("online", colors.tertiaryContainer, colors.onTertiaryContainer)
        FieldSource.EDITED -> Triple("edited", colors.primaryContainer, colors.onPrimaryContainer)
    }
    Crossfade(text, label = "sourceTag") { t ->
        Text(
            t, style = MaterialTheme.typography.labelSmall, color = fg,
            modifier = Modifier.padding(end = 4.dp).clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** Copies a picked image to a temp file (the repository then moves it into app storage); null on any failure. */
private fun copyToCache(context: Context, uri: Uri): File? = runCatching {
    val temp = File.createTempFile("picked", ".img", context.cacheDir)
    try {
        val input = context.contentResolver.openInputStream(uri) ?: error("no stream")
        input.copyToFileAtomically(temp)
        temp
    } catch (e: Exception) { temp.delete(); throw e }
}.getOrNull()
