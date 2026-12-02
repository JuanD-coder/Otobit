package com.juandev.otobit.presentation.screens.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.presentation.ui.components.CompactDisc
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.bounceClickable

/** Only what the developer shows on their public GitHub profile. */
private const val NAME = "Juan D."
private const val EMAIL = "gutirrezvidalj@gmail.com"
private const val GITHUB = "https://github.com/JuanD-coder"
private const val SOURCE = "$GITHUB/Otobit"

@Composable
internal fun DeveloperPage(version: String) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(colors.primaryContainer)) {
        JapanesePatternBackground(PatternShape.SEIGAIHA, Modifier.matchParentSize(), alpha = 0.16f)
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                CompactDisc(spinning = true, modifier = Modifier.size(136.dp))
                Box(Modifier.size(60.dp).background(colors.primary, CircleShape), Alignment.Center) {
                    Text("JD", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = colors.onPrimary)
                }
            }
            Text(NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = colors.onPrimaryContainer, modifier = Modifier.padding(top = 16.dp))
            Text("Made Otobit", style = MaterialTheme.typography.titleMedium, color = colors.onPrimaryContainer)
        }
    }
    Section("Contact") {
        LinkRow(R.drawable.ic_chunky_mail, "Email", EMAIL, action = "Copy" to { context.copyText("Email", EMAIL) }) {
            context.openOrCopy(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL")).putExtra(Intent.EXTRA_SUBJECT, "Otobit $version"), EMAIL)
        }
        LinkRow(R.drawable.ic_chunky_github, "GitHub", GITHUB.removePrefix("https://")) { context.openWeb(GITHUB) }
    }
    Section("The project") {
        LinkRow(R.drawable.ic_chunky_code, "Source code", "Otobit is open: read it or help with it") { context.openWeb(SOURCE) }
        LinkRow(R.drawable.ic_chunky_info, "Report a problem", "Opens the list of issues") { context.openWeb("$SOURCE/issues") }
    }
}

@Composable
private fun LinkRow(@DrawableRes icon: Int, title: String, text: String, action: Pair<String, () -> Unit>? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().bounceClickable(onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        IconBubble(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (action != null) TextButton(onClick = action.second) { Text(action.first) }
        else Icon(painterResource(R.drawable.ic_chunky_open_external), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

private fun Context.openWeb(url: String) = openOrCopy(Intent(Intent.ACTION_VIEW, Uri.parse(url)), url)

/** Without an app for it, what it was for is copied instead. */
private fun Context.openOrCopy(intent: Intent, text: String) {
    try { startActivity(intent) } catch (e: ActivityNotFoundException) { copyText("Otobit", text) }
}

private fun Context.copyText(label: String, text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    // Android 13 and later show it themselves.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
}
