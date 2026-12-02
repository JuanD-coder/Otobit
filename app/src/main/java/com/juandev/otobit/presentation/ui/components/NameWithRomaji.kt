package com.juandev.otobit.presentation.ui.components

import com.juandev.otobit.core.names.NameReadingsViewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** Romaji by exact name, provided once at the navigation root; empty until computed. */
val LocalRomaji = compositionLocalOf<Map<String, String>> { emptyMap() }

/** Romaji of [name] if already computed, else null. */
@Composable
fun romajiOf(name: String): String? = LocalRomaji.current[name]

/** [name] and its romaji in one line, where there is no room for a second one. */
@Composable
fun withRomaji(name: String): String = listOfNotNull(name, romajiOf(name)).joinToString(" · ")

/** [name] with its romaji (smaller, muted, one line) underneath; the second line fades in when it is ready. */
@Composable
fun NameWithRomaji(
    name: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    romajiStyle: TextStyle = MaterialTheme.typography.labelSmall,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
) {
    Column(modifier) {
        Text(name, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = textAlign)
        RomajiLine(name, romajiStyle, textAlign)
    }
}

/** Just the romaji line of [name] (nothing while unknown), for places that lay out the original name themselves. */
@Composable
fun RomajiLine(name: String, style: TextStyle = MaterialTheme.typography.labelSmall, textAlign: TextAlign? = null, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val romaji = romajiOf(name)
    val spec = rememberEffectsSpec()
    AnimatedVisibility(romaji != null, modifier, enter = fadeIn(spec) + expandVertically(), exit = androidx.compose.animation.ExitTransition.None) {
        Text(
            romaji.orEmpty(),
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
        )
    }
}

/** Makes the computed romaji available to every [NameWithRomaji] below; also starts computing it for the library. */
@Composable
fun ProvideRomaji(content: @Composable () -> Unit) {
    val viewModel: NameReadingsViewModel = hiltViewModel()
    val romaji by viewModel.romaji.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalRomaji provides romaji, content = content)
}
