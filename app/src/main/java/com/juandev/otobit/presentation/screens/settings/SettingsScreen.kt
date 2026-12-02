package com.juandev.otobit.presentation.screens.settings

import com.juandev.otobit.domain.model.UserProfile
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import com.juandev.otobit.core.permissions.PermissionStatus
import androidx.compose.ui.draw.rotate
import androidx.activity.compose.BackHandler
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.juandev.otobit.domain.model.ArtistShape
import com.juandev.otobit.domain.model.ColorStyle
import com.juandev.otobit.presentation.ui.components.toShape
import com.juandev.otobit.core.components.LocalBottomChromePadding
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.core.permissions.AppPermission
import com.juandev.otobit.core.permissions.rememberPermissionsState
import com.juandev.otobit.domain.repository.SpotifyStatus
import com.juandev.otobit.presentation.screens.metadata.TagWriteEffects
import com.juandev.otobit.presentation.screens.metadata.TagWriteViewModel
import com.juandev.otobit.presentation.screens.splash.PermissionChip
import com.juandev.otobit.presentation.screens.splash.icon
import com.juandev.otobit.domain.model.ColorSource
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.ThemeMode
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import com.juandev.otobit.presentation.ui.components.OtobitMessageHost
import com.juandev.otobit.presentation.ui.components.ProfileAvatar
import com.juandev.otobit.presentation.ui.components.bounceClickable

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    tagWriter: TagWriteViewModel = hiltViewModel(),
    backups: BackupViewModel = hiltViewModel(),
    rescan: RescanViewModel = hiltViewModel(),
) {
    TagWriteEffects(tagWriter)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val readingMode by viewModel.readingMode.collectAsStateWithLifecycle()
    val lyricsAnimation by viewModel.lyricsAnimation.collectAsStateWithLifecycle()
    val spotifyStatus by viewModel.spotifyStatus.collectAsStateWithLifecycle()
    val spotifyAttempt by viewModel.spotifyAttempt.collectAsStateWithLifecycle()
    var spotifySheet by rememberSaveable { mutableStateOf(false) }
    val audioKeySet by viewModel.audioKeySet.collectAsStateWithLifecycle()
    var audioKeyDialog by rememberSaveable { mutableStateOf(false) }
    val colorSources = ColorSource.entries.filter {
        it != ColorSource.WALLPAPER || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }
    var editingName by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setAvatar(uri.toString())
    }
    val permissions = rememberPermissionsState()
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }

    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val reduced = rememberReducedMotion()
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val toReview = AppPermission.entries.count { permissions[it] == PermissionStatus.REQUESTABLE || permissions[it] == PermissionStatus.PERMANENTLY_DENIED }
    val summaries = mapOf(
        SettingsPage.APPEARANCE to "${settings.themeMode.label} · ${settings.colorSource.label} · ${settings.playerBackground.label}",
        SettingsPage.LYRICS to "${readingMode.label} · ${lyricsAnimation.label}",
        SettingsPage.PERMISSIONS to if (toReview == 0) "All set" else "$toReview to review",
        SettingsPage.SERVICES to "Spotify: ${spotifyStatus(spotifyStatus, spotifyAttempt).lowercase()} · AcoustID: ${audioKeyStatus(audioKeySet).lowercase()}",
        SettingsPage.FILES to "Look for new music, write edited info",
        SettingsPage.BACKUP to "Save what you made, or bring it back",
        SettingsPage.DEVELOPER to "Who makes Otobit, and how to reach them",
        SettingsPage.ABOUT to "Version $version",
    )

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Deeper pages come from the right, the list of pages from the left.
        AnimatedContent(
            page,
            transitionSpec = {
                val side = if (targetState == null) -1 else 1
                if (reduced) EnterTransition.None togetherWith ExitTransition.None
                else (fadeIn() + slideInHorizontally { side * it / 6 }) togetherWith (fadeOut() + slideOutHorizontally { -side * it / 6 })
            },
            label = "settingsPage",
        ) { shown ->
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ChunkyIconButton(onClick = { if (shown == null) onBack() else page = null }) { Icon(painterResource(R.drawable.ic_chunky_back), contentDescription = "Back") }
                Text(shown?.title ?: "Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
            }
            // The previews stay in sight while the choices scroll under them.
            when (shown) {
                SettingsPage.APPEARANCE -> AppearancePreview(settings, nowPlaying, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                SettingsPage.LYRICS -> LyricsPreview(readingMode, lyricsAnimation, nowPlaying, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                null, SettingsPage.DEVELOPER -> Unit
                else -> PageBanner(shown, shown.purpose)
            }
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = LocalBottomChromePadding.current),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
            when (shown) {
            null -> {
                ProfileCard(
                    profile,
                    onPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onName = { editingName = true },
                    onRemove = viewModel::removeAvatar,
                )
                SettingsGroup.entries.forEach { group ->
                    val pages = SettingsPage.entries.filter { it.group == group }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        GroupTitle(group.title)
                        pages.forEachIndexed { index, target ->
                            PageRow(target, summaries.getValue(target), connectedRow(index, pages.size)) { page = target }
                        }
                    }
                }
                Text(
                    "音  Otobit $version", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
            SettingsPage.APPEARANCE -> {
                Section("Colors") {
                    ChoiceSetting(R.drawable.ic_chunky_sleep, "Theme", ThemeMode.entries, settings.themeMode, { it.label }) { mode ->
                        viewModel.update { it.copy(themeMode = mode) }
                    }
                    ChoiceSetting(R.drawable.ic_chunky_albums, "Colors from", colorSources, settings.colorSource, { it.label }) { source ->
                        viewModel.update { it.copy(colorSource = source) }
                    }
                    if (settings.colorSource == ColorSource.ARTWORK) {
                        ChoiceSetting(R.drawable.ic_chunky_star, "Color style", ColorStyle.entries, settings.colorStyle, { it.label }) { style ->
                            viewModel.update { it.copy(colorStyle = style) }
                        }
                    }
                }
                Section("Player") {
                    ChoiceSetting(R.drawable.ic_chunky_playlists, "Player background", PlayerBackground.entries, settings.playerBackground, { it.label }) { background ->
                        viewModel.update { it.copy(playerBackground = background) }
                    }
                }
                Section("Artists") {
                    ArtistShapeSetting(settings.artistShape) { shape -> viewModel.update { it.copy(artistShape = shape) } }
                }
            }
            SettingsPage.LYRICS -> {
                Section("How they look") {
                    ChoiceSetting(R.drawable.ic_chunky_reading, "Reading mode", ReadingMode.entries, readingMode, { it.label }, onSelect = viewModel::setReadingMode)
                    ChoiceSetting(R.drawable.ic_chunky_lyrics, "Animation", LyricsAnimation.entries, lyricsAnimation, { it.label }, onSelect = viewModel::setLyricsAnimation)
                }
            }
            SettingsPage.PERMISSIONS -> {
                Section("What Otobit may use") {
                    AppPermission.entries.forEach { permission ->
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(permission.icon())
                            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                                Text(permission.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(permission.description(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            PermissionChip(permissions[permission]) { permissions.act(permission) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(R.drawable.ic_chunky_globe)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text("Internet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Lyrics and metadata lookup, granted automatically", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            SettingsPage.SERVICES -> {
                Section("Spotify (optional)") {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(R.drawable.ic_chunky_globe)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(spotifyStatus(spotifyStatus, spotifyAttempt), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Use your own Spotify app for extra matches and artist links", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (spotifyStatus != SpotifyStatus.CONNECTED) {
                            val label = if (spotifyStatus == SpotifyStatus.NEEDS_RECONNECT) "Reconnect" else "Connect"
                            Pill(label, Modifier.weight(1f), selected = true) { viewModel.resetSpotifyAttempt(); spotifySheet = true }
                        }
                        if (spotifyStatus != SpotifyStatus.NOT_CONNECTED) {
                            Pill("Disconnect", Modifier.weight(1f), selected = false, onClick = viewModel::disconnectSpotify)
                        }
                    }
                }
                Section("Audio recognition (optional)") {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(R.drawable.ic_chunky_search)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(audioKeyStatus(audioKeySet), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Recognize a song from its audio with your own free AcoustID key", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(if (audioKeySet) "Change key" else "Set key", Modifier.weight(1f), selected = true) { audioKeyDialog = true }
                        if (audioKeySet) Pill("Remove key", Modifier.weight(1f), selected = false) { viewModel.setAudioKey(null) }
                    }
                }
            }
            SettingsPage.FILES -> {
                RescanSection(rescan)
                Section("Edited info") {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(R.drawable.ic_chunky_edit)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text("Write edited info to files", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Saves every edited title, artist, album, year, genre and cover into its music file", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Write to files", Modifier.weight(1f), selected = true, onClick = tagWriter::saveAllEdited)
                    }
                }
            }
            SettingsPage.BACKUP -> BackupPage(backups)
            SettingsPage.DEVELOPER -> DeveloperPage(version)
            SettingsPage.ABOUT -> {
                Section("Otobit") {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(R.drawable.ic_chunky_songs)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text("Otobit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Version $version", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Icons: Phosphor Icons (MIT)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Audio recognition: Chromaprint by Lukáš Lalinský (MIT) and AcoustID", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Tag editing: TagLib (LGPL-2.1 / MPL-1.1) via Kyant0 TagLib (Apache-2.0)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            }
            }
        }
        }
        OtobitMessageHost(viewModel.messages, Modifier.align(Alignment.BottomCenter))
        OtobitMessageHost(tagWriter.messages, Modifier.align(Alignment.BottomCenter))
        OtobitMessageHost(backups.messages, Modifier.align(Alignment.BottomCenter))
        OtobitMessageHost(rescan.messages, Modifier.align(Alignment.BottomCenter))
    }

    LaunchedEffect(spotifyStatus) { if (spotifyStatus == SpotifyStatus.CONNECTED) spotifySheet = false }
    if (spotifySheet) SpotifySheet(spotifyAttempt, viewModel::connectSpotify) { spotifySheet = false }
    if (audioKeyDialog) AudioKeyDialog(onSave = { viewModel.setAudioKey(it); audioKeyDialog = false }, onDismiss = { audioKeyDialog = false })
    BackupDialogs(backups)
    if (editingName) NameDialog(profile.name, onSave = { viewModel.setName(it); editingName = false }, onDismiss = { editingName = false })
}

private enum class SettingsGroup(val title: String) { LOOK("How it looks"), MUSIC("Your music"), APP("The app") }

/** The pages of the settings; the list of them comes first. */
private enum class SettingsPage(val title: String, @DrawableRes val icon: Int, val group: SettingsGroup, val pattern: PatternShape) {
    APPEARANCE("Appearance", R.drawable.ic_chunky_palette, SettingsGroup.LOOK, PatternShape.SEIGAIHA),
    LYRICS("Lyrics", R.drawable.ic_chunky_lyrics, SettingsGroup.LOOK, PatternShape.SEIGAIHA),
    SERVICES("Services", R.drawable.ic_chunky_services, SettingsGroup.MUSIC, PatternShape.SHIPPO),
    FILES("Song files", R.drawable.ic_chunky_folder, SettingsGroup.MUSIC, PatternShape.KIKKO),
    BACKUP("Backup", R.drawable.ic_chunky_export, SettingsGroup.MUSIC, PatternShape.ASANOHA),
    PERMISSIONS("Permissions", R.drawable.ic_chunky_shield, SettingsGroup.APP, PatternShape.ASANOHA),
    DEVELOPER("Developer", R.drawable.ic_chunky_person, SettingsGroup.APP, PatternShape.SEIGAIHA),
    ABOUT("About", R.drawable.ic_chunky_info, SettingsGroup.APP, PatternShape.UROKO),
}

private val SettingsPage.purpose
    get() = when (this) {
        SettingsPage.SERVICES -> "Extra matches and links, with your own accounts"
        SettingsPage.FILES -> "Find your music, and write edited info into it"
        SettingsPage.BACKUP -> "Everything you made in Otobit, in one file"
        SettingsPage.PERMISSIONS -> "What Otobit may use, and what for"
        else -> "A player for the music on your phone"
    }

/** Each group has its own color, in the list and on its pages. */
@Composable
private fun SettingsGroup.colors(): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when (this@colors) {
        SettingsGroup.LOOK -> primaryContainer to onPrimaryContainer
        SettingsGroup.MUSIC -> tertiaryContainer to onTertiaryContainer
        SettingsGroup.APP -> secondaryContainer to onSecondaryContainer
    }
}

private fun connectedRow(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 28.dp else 8.dp
    val bottom = if (index == count - 1) 28.dp else 8.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun GroupTitle(title: String) {
    Text(
        title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 12.dp, bottom = 5.dp).semantics { heading() },
    )
}

@Composable
private fun PageRow(page: SettingsPage, summary: String, shape: RoundedCornerShape, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = page.group.colors()
    Row(Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerHigh).bounceClickable(onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(container), Alignment.Center) {
            Icon(painterResource(page.icon), contentDescription = null, tint = content, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(page.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(painterResource(R.drawable.ic_chunky_back), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp).rotate(180f))
    }
}

/** The page's icon and what it is for, over a pattern of its own. */
@Composable
private fun PageBanner(page: SettingsPage, summary: String) {
    val (container, content) = page.group.colors()
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(32.dp)).background(container)) {
        JapanesePatternBackground(page.pattern, Modifier.matchParentSize(), alpha = 0.14f)
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).background(content, CircleShape), Alignment.Center) {
                Icon(painterResource(page.icon), contentDescription = null, tint = container, modifier = Modifier.size(32.dp))
            }
            Text(summary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = content, modifier = Modifier.padding(start = 16.dp))
        }
    }
}

/** Who listens: the picture, the name, and the buttons to change them, over waves. */
@Composable
private fun ProfileCard(profile: UserProfile, onPhoto: () -> Unit, onName: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(colors.primaryContainer)) {
        JapanesePatternBackground(PatternShape.SEIGAIHA, Modifier.matchParentSize(), alpha = 0.16f)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(colors.surface, CircleShape).padding(3.dp)) {
                    ProfileAvatar(profile, 84.dp, textSize = MaterialTheme.typography.headlineMedium.fontSize, modifier = Modifier.clip(CircleShape).bounceClickable(onPhoto))
                }
                Column(Modifier.weight(1f).padding(start = 18.dp)) {
                    Text(
                        profile.name.ifBlank { "Your name" }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black,
                        color = colors.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text("Shown in the home banner", style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileButton("Name", R.drawable.ic_chunky_rename, Modifier.weight(1f), onName)
                ProfileButton("Photo", R.drawable.ic_chunky_image, Modifier.weight(1f), onPhoto)
                if (profile.avatarPath != null) ProfileButton("Remove", R.drawable.ic_chunky_trash, Modifier.weight(1f), onRemove)
            }
        }
    }
}

@Composable
private fun ProfileButton(label: String, @DrawableRes icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.height(48.dp).clip(CircleShape).background(colors.surface).bounceClickable(onClick).padding(horizontal = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
    }
}

/** A titled group: a primary-colored label over a rounded card. */
@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 12.dp).semantics { heading() })
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) { content() }
    }
}

@Composable
internal fun IconBubble(@DrawableRes icon: Int) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(24.dp))
    }
}

/** Pill-shaped button: filled when [selected], tonal otherwise. */
@Composable
internal fun Pill(label: String, modifier: Modifier = Modifier, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier.clip(CircleShape).background(if (selected) colors.primaryContainer else colors.surfaceContainerHighest).bounceClickable(onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun <T> ChoiceSetting(@DrawableRes icon: Int, title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp))
        }
        // Many options don't fit in one row: they scroll at their own width.
        val fits = options.sumOf { label(it).length } <= 22
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().then(if (fits) Modifier else Modifier.horizontalScroll(rememberScrollState())),
        ) {
            options.forEach { option -> Pill(label(option), if (fits) Modifier.weight(1f) else Modifier, option == selected) { onSelect(option) } }
        }
    }
}

@Composable
private fun ArtistShapeSetting(selected: ArtistShape, onSelect: (ArtistShape) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(R.drawable.ic_chunky_artists)
            Text("Artist pictures", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            ArtistShape.entries.forEach { shape ->
                val chosen = shape == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).bounceClickable { onSelect(shape) }.semantics { this.selected = chosen }.padding(4.dp),
                ) {
                    Box(Modifier.size(56.dp).clip(shape.toShape()).background(if (chosen) colors.primary else colors.surfaceContainerHighest))
                    Text(
                        shape.label, style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                        color = if (chosen) colors.primary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun NameDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    OtobitDialog(
        onDismissRequest = onDismiss,
        title = "Your name",
        confirmButton = { Button(onClick = { onSave(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, singleLine = true, label = { Text("Name") }, supportingText = { Text("Leave empty to hide it") }, modifier = Modifier.fillMaxWidth())
    }
}

private val ThemeMode.label
    get() = when (this) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.DARK -> "Dark"
        ThemeMode.BLACK -> "Black"
    }

private val ColorSource.label
    get() = when (this) {
        ColorSource.ARTWORK -> "Artwork"
        ColorSource.WALLPAPER -> "Wallpaper"
        ColorSource.APP -> "Otobit"
    }

private val PlayerBackground.label
    get() = when (this) {
        PlayerBackground.GRADIENT -> "Gradient"
        PlayerBackground.BLUR -> "Blur"
        PlayerBackground.PLAIN -> "Plain"
    }

private val LyricsAnimation.label
    get() = when (this) {
        LyricsAnimation.FOCUS -> "Focus"
        LyricsAnimation.KARAOKE -> "Karaoke"
        LyricsAnimation.PLAIN -> "Plain"
    }

private val ReadingMode.label
    get() = when (this) {
        ReadingMode.ROMAJI -> "Romaji"
        ReadingMode.HIRAGANA -> "Hiragana"
        ReadingMode.KATAKANA -> "Katakana"
        ReadingMode.OFF -> "Off"
    }
