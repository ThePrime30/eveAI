package com.eveai.app.updater

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eveai.app.BuildConfig
import java.util.Locale

/** Look of the update dialog, so each app can match its own design. */
data class UpdateDialogStyle(
    val shape: Shape,
    val container: Color,
    val border: Color?,
    val accent: Color,
    val onAccent: Color,
)

/** Put once at the root of the activity's content; shows the update dialog when [AppUpdater] has one. */
@Composable
fun UpdateHost(style: UpdateDialogStyle = defaultUpdateDialogStyle()) {
    val ui by AppUpdater.state.collectAsState()
    val s = ui ?: return
    val ctx = LocalContext.current
    val busy = s.phase == AppUpdater.Phase.DOWNLOADING || s.phase == AppUpdater.Phase.VERIFYING
    Dialog(
        onDismissRequest = { if (!s.forced && !busy) AppUpdater.later() },
        properties = DialogProperties(
            dismissOnBackPress = !s.forced && !busy,
            dismissOnClickOutside = !s.forced && !busy,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            shape = style.shape,
            color = style.container,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier.padding(20.dp).widthIn(max = 460.dp).fillMaxWidth()
                .let { m -> style.border?.let { m.border(0.8.dp, it, style.shape) } ?: m },
        ) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(if (s.forced) MaterialTheme.colorScheme.errorContainer else style.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(DownloadIcon, null, Modifier.size(24.dp),
                            tint = if (s.forced) MaterialTheme.colorScheme.onErrorContainer else style.accent)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Update available: NymAsk version ${s.release.tag.trim().removePrefix("v").removePrefix("V")}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        val size = s.release.apkSize.takeIf { it > 0 }?.let { " · ${mb(it)}" }.orEmpty()
                        Text("You have NymAsk version ${BuildConfig.VERSION_NAME}$size", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (s.forced) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "This update is required. This version of ${AppUpdater.APP_NAME} is no longer supported.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                val notes = remember(s.release.body) { ReleaseNotes.plain(s.release.body) }
                if (notes.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text("What's new", style = MaterialTheme.typography.labelLarge, color = style.accent)
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                            .verticalScroll(rememberScrollState()).padding(12.dp),
                    ) { Text(notes, style = MaterialTheme.typography.bodyMedium) }
                }
                Spacer(Modifier.height(16.dp))
                AnimatedContent(s.phase, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "update-phase") { phase ->
                    Column(Modifier.fillMaxWidth()) {
                        when (phase) {
                            AppUpdater.Phase.DOWNLOADING, AppUpdater.Phase.VERIFYING -> {
                                val p = s.progress
                                if (phase == AppUpdater.Phase.DOWNLOADING && p != null) {
                                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                        color = style.accent)
                                } else LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = style.accent)
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (phase == AppUpdater.Phase.VERIFYING) "Verifying signature…"
                                        else "Downloading… " + (p?.let { "${(it * 100).toInt()}% · " }.orEmpty()) +
                                            mb(s.downloaded) + (if (s.total > 0) " / ${mb(s.total)}" else ""),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (phase == AppUpdater.Phase.DOWNLOADING) TextButton(onClick = { AppUpdater.cancelDownload() }) { Text("Cancel") }
                                }
                            }
                            AppUpdater.Phase.READY, AppUpdater.Phase.NEEDS_PERMISSION -> {
                                Text(
                                    if (phase == AppUpdater.Phase.NEEDS_PERMISSION)
                                        "Allow ${AppUpdater.APP_NAME} to install unknown apps, then come back here to finish."
                                    else "Signature verified. Confirm the installation in the system installer.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(10.dp))
                                PrimaryButton(if (phase == AppUpdater.Phase.NEEDS_PERMISSION) "Open settings" else "Install", style) { AppUpdater.updateNow(ctx) }
                                if (!s.forced) SecondaryButtons(showSkip = false)
                            }
                            AppUpdater.Phase.ERROR -> {
                                Text(s.error ?: "Update failed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.height(10.dp))
                                PrimaryButton("Try again", style) { AppUpdater.updateNow(ctx) }
                                if (!s.forced) SecondaryButtons(showSkip = true)
                            }
                            AppUpdater.Phase.PROMPT -> {
                                PrimaryButton("Update now", style) { AppUpdater.updateNow(ctx) }
                                if (!s.forced) SecondaryButtons(showSkip = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryButton(text: String, style: UpdateDialogStyle, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = style.accent, contentColor = style.onAccent),
    ) { Text(text, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun SecondaryButtons(showSkip: Boolean) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        if (showSkip) TextButton(onClick = { AppUpdater.skip(ctx) }) {
            Text("Skip this version", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else Spacer(Modifier.width(1.dp))
        TextButton(onClick = { AppUpdater.later() }) { Text("Later") }
    }
}

private fun mb(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)

private val DownloadIcon: ImageVector by lazy {
    ImageVector.Builder("Download", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M5,20h14v-2H5V20zM19,9h-4V3H9v6H5l7,7L19,9z"), fill = SolidColor(Color.Black))
        .build()
}
