package com.juandev.otobit.presentation.screens.player

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juandev.otobit.R
import com.juandev.otobit.presentation.ui.components.ChunkyTonalIconButton
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import java.util.Date
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val MAX_SLEEP = 120
private const val STEP = 5
private val PRESETS = listOf(15, 30, 45, 60, 90)

internal fun clampSleep(minutes: Int) = minutes.coerceIn(STEP, MAX_SLEEP)

/** Minutes the dial shows for a touch at ([x], [y]) from its center: zero at the top, clockwise. A drag passes its [current] minutes and never crosses the top. */
internal fun dialMinutes(x: Float, y: Float, current: Int?): Int {
    val turn = ((atan2(x, -y) / (2 * PI) + 1) % 1).toFloat()
    val touched = clampSleep((turn * MAX_SLEEP / STEP).roundToInt() * STEP)
    return if (current != null && abs(touched - current) > MAX_SLEEP / 2) (if (current > MAX_SLEEP / 2) MAX_SLEEP else STEP) else touched
}

/** A dial to set when the music stops; [endsAtMs] is null while no timer runs. [onSelect] with null turns it off. */
@Composable
fun SleepTimerSheet(endsAtMs: Long?, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); now = System.currentTimeMillis() } }
    val left = endsAtMs?.let { ((it - now + 59_999) / 60_000).toInt().coerceAtLeast(1) }
    var minutes by rememberSaveable { mutableIntStateOf(left?.let { clampSleep((it + STEP - 1) / STEP * STEP) } ?: 30) }
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    fun clock(ms: Long) = DateFormat.getTimeFormat(context).format(Date(ms))

    OtobitSheet(onDismissRequest = onDismiss) {
        Box {
            JapanesePatternBackground(PatternShape.SEIGAIHA, Modifier.matchParentSize(), alpha = 0.05f)
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Sleep timer", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                if (endsAtMs != null) {
                    Row(
                        Modifier.clip(CircleShape).background(colors.tertiaryContainer).padding(horizontal = 16.dp, vertical = 8.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_chunky_sleep), contentDescription = null, tint = colors.onTertiaryContainer, modifier = Modifier.size(18.dp))
                        Text("$left min left · pauses at ${clock(endsAtMs)}", style = MaterialTheme.typography.labelLarge, color = colors.onTertiaryContainer)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChunkyTonalIconButton(onClick = { minutes = clampSleep(minutes - STEP) }, modifier = Modifier.size(48.dp).semantics { contentDescription = "5 minutes less" }) {
                        Text("−5", fontWeight = FontWeight.Bold)
                    }
                    SleepDial(minutes, { minutes = it }, "until ${clock(now + minutes * 60_000L)}", Modifier.size(216.dp))
                    ChunkyTonalIconButton(onClick = { minutes = clampSleep(minutes + STEP) }, modifier = Modifier.size(48.dp).semantics { contentDescription = "5 minutes more" }) {
                        Text("+5", fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PRESETS.forEach { preset ->
                        FilterChip(selected = preset == minutes, onClick = { minutes = preset }, label = { Text("$preset") }, shape = CircleShape, modifier = Modifier.semantics { contentDescription = "$preset minutes" })
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    if (endsAtMs != null) FilledTonalButton(onClick = { onSelect(null) }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Turn off") }
                    Button(onClick = { onSelect(minutes) }, modifier = Modifier.weight(1f).height(56.dp)) {
                        Text(if (endsAtMs != null) "Change" else "Start", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepDial(minutes: Int, onChange: (Int) -> Unit, caption: String, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val current by rememberUpdatedState(minutes)
    val change by rememberUpdatedState(onChange)
    val turn by animateFloatAsState(minutes / MAX_SLEEP.toFloat(), if (rememberReducedMotion()) snap() else spring(stiffness = 500f), label = "sleepDial")
    Box(
        modifier
            .semantics(mergeDescendants = true) {
                stateDescription = "$minutes minutes"
                progressBarRangeInfo = ProgressBarRangeInfo(minutes.toFloat(), STEP.toFloat()..MAX_SLEEP.toFloat(), MAX_SLEEP / STEP - 2)
                setProgress { change(clampSleep((it / STEP).roundToInt() * STEP)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { p -> change(dialMinutes(p.x - size.width / 2f, p.y - size.height / 2f, current = null)) }
            }
            .pointerInput(Unit) {
                detectDragGestures { pointer, _ ->
                    pointer.consume()
                    change(dialMinutes(pointer.position.x - size.width / 2f, pointer.position.y - size.height / 2f, current))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val width = 18.dp.toPx()
            val r = min(size.width, size.height) / 2 - width
            val box = Size(r * 2, r * 2)
            val corner = Offset(center.x - r, center.y - r)
            drawCircle(colors.surfaceContainerHighest, r, style = Stroke(width))
            // One tick every ten minutes, a longer one every half hour.
            for (tick in 0 until MAX_SLEEP / 10) {
                val a = (tick * 10f / MAX_SLEEP * 2 * PI).toFloat()
                val long = tick % 3 == 0
                val from = r - width * 0.9f
                val to = from - (if (long) 10.dp else 6.dp).toPx()
                drawLine(
                    colors.outline.copy(alpha = if (long) 0.9f else 0.5f),
                    center + Offset(sin(a) * from, -cos(a) * from), center + Offset(sin(a) * to, -cos(a) * to), 2.dp.toPx(), StrokeCap.Round,
                )
            }
            drawArc(Brush.linearGradient(listOf(colors.tertiary, colors.primary)), -90f, turn * 360f, false, corner, box, style = Stroke(width, cap = StrokeCap.Round))
            val a = (turn * 2 * PI).toFloat()
            val knob = center + Offset(sin(a) * r, -cos(a) * r)
            drawCircle(colors.surface, width * 0.85f, knob)
            drawCircle(colors.primary, width * 0.55f, knob)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$minutes", fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Bold, color = colors.primary)
            Text("min", style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
            Text(caption, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}
