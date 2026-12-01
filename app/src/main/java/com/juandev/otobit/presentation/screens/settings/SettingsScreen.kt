package com.juandev.otobit.presentation.screens.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.domain.model.ColorSource
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.model.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val colorSources = ColorSource.entries.filter {
        it != ColorSource.WALLPAPER || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            ChoiceSetting(
                title = "Theme",
                options = ThemeMode.entries,
                selected = settings.themeMode,
                label = { it.label },
                onSelect = { mode -> viewModel.update { it.copy(themeMode = mode) } },
            )
            ChoiceSetting(
                title = "Colors from",
                options = colorSources,
                selected = settings.colorSource,
                label = { it.label },
                onSelect = { source -> viewModel.update { it.copy(colorSource = source) } },
            )
            ChoiceSetting(
                title = "Player background",
                options = PlayerBackground.entries,
                selected = settings.playerBackground,
                label = { it.label },
                onSelect = { background -> viewModel.update { it.copy(playerBackground = background) } },
            )
        }
    }
}

@Composable
private fun <T> ChoiceSetting(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(label(option)) }
            }
        }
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
