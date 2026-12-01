package com.juandev.otobit.presentation.screens.splash

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.core.permissions.AppPermission
import com.juandev.otobit.core.permissions.PermissionStatus
import com.juandev.otobit.core.permissions.PermissionsState
import com.juandev.otobit.core.permissions.canContinue
import com.juandev.otobit.core.permissions.rememberPermissionsState
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.appearStaggered
import com.juandev.otobit.presentation.ui.components.bounceClickable
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion

@DrawableRes
fun AppPermission.icon(): Int = when (this) {
    AppPermission.MUSIC -> R.drawable.ic_chunky_songs
    AppPermission.NOTIFICATIONS -> R.drawable.ic_chunky_bell
    AppPermission.FILES -> R.drawable.ic_chunky_edit
}

/**
 * Onboarding. Whether it shows is decided by what the OS says right now: with the music permission already granted
 * the first composition navigates on without drawing anything, so there is no flash.
 */
@Composable
fun SplashScreen(onContinue: () -> Unit) {
    val permissions = rememberPermissionsState()
    val grantedAtStart = remember { canContinue(permissions[AppPermission.MUSIC]) }
    if (grantedAtStart) {
        LaunchedEffect(Unit) { onContinue() }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
    } else {
        Onboarding(permissions, onContinue)
    }
}

@Composable
private fun Onboarding(permissions: PermissionsState, onContinue: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val canGo = canContinue(permissions[AppPermission.MUSIC])
    Box(Modifier.fillMaxSize().background(colors.surface)) {
        JapanesePatternBackground(PatternShape.ASANOHA, Modifier.fillMaxSize(), alpha = 0.06f)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.padding(top = 28.dp, bottom = 12.dp).appearStaggered(0, "splash-title")) {
                    Text("Welcome to", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Row {
                        Text("Oto", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = colors.primary)
                        Text("bit", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = colors.tertiary)
                    }
                    Text(
                        "A few permissions so your music can play.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                AppPermission.entries.forEachIndexed { index, permission ->
                    PermissionCard(
                        title = permission.title,
                        description = permission.description(),
                        badge = if (permission.required) "Required" else "Optional",
                        icon = permission.icon(),
                        modifier = Modifier.appearStaggered(index + 1, "splash-${permission.name}"),
                    ) { PermissionChip(permissions[permission]) { permissions.act(permission) } }
                }
                PermissionCard(
                    title = "Internet",
                    description = "Lyrics and metadata lookup.",
                    badge = "Automatic",
                    icon = R.drawable.ic_chunky_globe,
                    modifier = Modifier.appearStaggered(AppPermission.entries.size + 1, "splash-internet"),
                ) { Text("Granted automatically", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant) }
            }
            Column(Modifier.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = onContinue, enabled = canGo, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Continue", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (canGo && permissions[AppPermission.NOTIFICATIONS] != PermissionStatus.GRANTED) {
                    TextButton(onClick = onContinue) { Text("Not now") }
                }
            }
        }
    }
}

/** Rounded surface: chunky icon bubble, title with a small badge, explanation, and a trailing [action]. */
@Composable
fun PermissionCard(
    title: String,
    description: String,
    badge: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.surfaceContainerHigh).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(badge, style = MaterialTheme.typography.labelMedium, color = colors.primary)
            }
        }
        Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { action() }
    }
}

/** State chip: Allowed (check) / Allow / Open settings, cross-fading when the state changes. */
@Composable
fun PermissionChip(status: PermissionStatus, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    AnimatedContent(
        targetState = status,
        transitionSpec = {
            if (reduced) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.9f))
        },
        label = "permission-chip",
    ) { target ->
        val granted = target == PermissionStatus.GRANTED || target == PermissionStatus.ON_DEMAND
        Text(
            text = when (target) {
                PermissionStatus.GRANTED -> "Allowed ✓"
                PermissionStatus.REQUESTABLE -> "Allow"
                PermissionStatus.PERMANENTLY_DENIED -> "Open settings"
                PermissionStatus.ON_DEMAND -> "When saving"
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (granted) colors.onTertiaryContainer else colors.onPrimary,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (granted) colors.tertiaryContainer else colors.primary)
                .then(if (granted) Modifier else Modifier.bounceClickable(onClick))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}
