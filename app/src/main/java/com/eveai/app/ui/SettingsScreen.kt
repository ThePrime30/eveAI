package com.eveai.app.ui

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eveai.app.BuildConfig
import com.eveai.app.MainViewModel
import com.eveai.app.R
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlin.math.roundToInt

private val LANGUAGES = listOf(
    "en" to "English", "bn" to "বাংলা", "hi" to "हिन्दी", "ar" to "العربية",
    "es" to "Español", "fr" to "Français", "id" to "Bahasa Indonesia", "zh" to "中文",
)

/** Settings: web search, answer language, appearance (NymBrows look), languages, privacy, contact and About. There is deliberately no API key or server field. */
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    var showPrivacy by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    val haze = remember { HazeState() }
    val density = LocalDensity.current
    // Height of the floating top bar. It only changes with the status bar, never while scrolling, so nothing jumps.
    var topBarPx by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(cs.background).background(auroraBrush())) {
        Column(
            Modifier.fillMaxSize().haze(haze).verticalScroll(rememberScrollState())
                .padding(top = with(density) { topBarPx.toDp() })
                .navigationBarsPadding().padding(horizontal = 14.dp).padding(bottom = 24.dp)
        ) {
            Section(stringResource(R.string.web_search), Icons.Default.Search) {
                SwitchRow(stringResource(R.string.web_default), stringResource(R.string.web_default_hint), s.web) { vm.setWeb(it) }
            }

            Section(stringResource(R.string.answer_language), ChatLangIcon) {
                listOf(R.string.answer_follow, R.string.answer_en, R.string.answer_bn).forEachIndexed { i, r ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(s.answerLang == i) { vm.setAnswerLang(i) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { RadioButton(s.answerLang == i, null); Spacer(Modifier.width(12.dp)); Text(stringResource(r)) }
                }
            }

            Section(stringResource(R.string.appearance), PaletteIcon) {
                Label(stringResource(R.string.theme))
                Segmented(listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)), s.theme) { vm.setTheme(it) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(stringResource(R.string.material_you), stringResource(R.string.material_you_hint), s.dynamic) { vm.setDynamic(it) }
                }
                SwitchRow(stringResource(R.string.amoled), stringResource(R.string.amoled_hint), s.amoled) { vm.setAmoled(it) }
                Label(stringResource(if (s.dynamic) R.string.accent_color_off else R.string.accent_color))
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    PresetAccents.forEach { col ->
                        val sel = s.accent == col && !s.dynamic
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(Color(col))
                                .border(if (sel) 3.dp else 0.dp, if (sel) cs.onSurface else Color.Transparent, CircleShape)
                                .selectable(sel) { vm.setAccent(col) }
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { showPicker = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.custom_color), Modifier.weight(1f))
                    Box(Modifier.size(22.dp).clip(CircleShape).background(Color(s.accent)))
                }
                Label(stringResource(R.string.glass_style))
                Segmented(listOf(stringResource(R.string.glass_clear), stringResource(R.string.glass_light), stringResource(R.string.glass_frosted)), s.glassStyle) { vm.setGlassStyle(it) }
                Text(
                    stringResource(when (s.glassStyle) { 0 -> R.string.glass_clear_hint; 1 -> R.string.glass_light_hint; else -> R.string.glass_frosted_hint }),
                    fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
                var intensity by remember(s.glassIntensity) { mutableFloatStateOf(s.glassIntensity) }
                Label(stringResource(R.string.glass_intensity, (intensity * 100).toInt()))
                Slider(intensity, { intensity = it }, valueRange = 0f..1f, onValueChangeFinished = { vm.setGlassIntensity(intensity) })
                Text(stringResource(if (blurSupported) R.string.blur_live else R.string.blur_fallback), fontSize = 12.sp, color = cs.onSurfaceVariant)
                var radius by remember(s.cornerRadius) { mutableFloatStateOf(s.cornerRadius.toFloat()) }
                Label(stringResource(R.string.corner_radius, radius.roundToInt()))
                Slider(radius, { radius = it }, valueRange = 6f..36f, steps = 14, onValueChangeFinished = { vm.setCornerRadius(radius.roundToInt()) })
            }

            Section(stringResource(R.string.language), GlobeIcon) {
                val currentTag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').substringBefore(',')
                    .let { if (it == "in") "id" else it }
                (listOf("" to stringResource(R.string.language_system)) + LANGUAGES).forEach { (tag, name) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(currentTag == tag) {
                            AppCompatDelegate.setApplicationLocales(
                                if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
                            )
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { RadioButton(currentTag == tag, null); Spacer(Modifier.width(12.dp)); Text(name) }
                }
            }

            Section(stringResource(R.string.privacy), Icons.Default.Lock) {
                TextButton({ showPrivacy = true }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.privacy_link)) }
                TextButton({ confirmDeleteAll = true }, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.delete_all), color = cs.error)
                }
            }

            Section(stringResource(R.string.contact), Icons.Default.Email) {
                ContactRows()
            }

            Section(stringResource(R.string.about), Icons.Default.Info) {
                Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 6.dp))
                Text(stringResource(R.string.about_line), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                val updCtx = LocalContext.current
                val checkingUpdates by com.eveai.app.updater.AppUpdater.checking.collectAsStateWithLifecycle()
                var autoUpdates by remember { mutableStateOf(com.eveai.app.updater.AppUpdater.isAutoCheckEnabled(updCtx)) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !checkingUpdates) { com.eveai.app.updater.AppUpdater.checkNow(updCtx) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (checkingUpdates) "Checking for updates…" else "Check for updates", Modifier.weight(1f), fontSize = 15.sp)
                    if (checkingUpdates) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                SwitchRow("Auto-check for updates", "Once a day when NymAsk starts, only when online", autoUpdates) {
                    autoUpdates = it; com.eveai.app.updater.AppUpdater.setAutoCheckEnabled(updCtx, it)
                }
            }
        }

        // Floating glass top bar (NymBrows style): the settings scroll underneath it.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { topBarPx = it.height }) {
            Row(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth().height(56.dp)
                    .glassPiece(haze, glassShape(1.3f)).padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.settings), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
    if (showPicker) ColorPickerDialog(Color(s.accent), onDismiss = { showPicker = false }) {
        vm.setAccent(it.toArgb()); showPicker = false
    }
    if (showPrivacy) PrivacyDialog(onAccept = null) { showPrivacy = false }
    if (confirmDeleteAll) AlertDialog(
        onDismissRequest = { confirmDeleteAll = false },
        title = { Text(stringResource(R.string.delete_all_q)) },
        confirmButton = { TextButton({ vm.deleteAllChats(); confirmDeleteAll = false }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton({ confirmDeleteAll = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** NymBrows settings section: accent icon + title, then a rounded translucent card. */
@Composable
private fun Section(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)) {
        Icon(icon, null, tint = cs.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = cs.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
    Column(
        Modifier.fillMaxWidth().clip(glassShape()).background(cs.surfaceContainer.copy(alpha = 0.8f))
            .border(0.8.dp, cs.outlineVariant.copy(alpha = 0.5f), glassShape()).padding(horizontal = 16.dp, vertical = 10.dp),
        content = content,
    )
}

@Composable
private fun Label(t: String) {
    Text(t, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(selected = i == selected, onClick = { onSelect(i) }, shape = SegmentedButtonDefaults.itemShape(i, options.size)) {
                Text(label, maxLines = 1)
            }
        }
    }
}

/** NymBrows custom accent picker: hue, saturation and brightness sliders plus a hex field. */
@Composable
private fun ColorPickerDialog(initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(0.15f)) }
    val color = Color.hsv(hue, sat, value)
    var hex by remember(color) { mutableStateOf(String.format("%06X", 0xFFFFFF and color.toArgb())) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_accent)) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(color))
                Spacer(Modifier.height(12.dp))
                GradientSlider(stringResource(R.string.hue), hue, 0f..360f, Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) })) { hue = it }
                GradientSlider(stringResource(R.string.saturation), sat, 0f..1f, Brush.horizontalGradient(listOf(Color.hsv(hue, 0f, value), Color.hsv(hue, 1f, value)))) { sat = it }
                GradientSlider(stringResource(R.string.brightness), value, 0.15f..1f, Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hue, sat, 1f)))) { value = it }
                OutlinedTextField(
                    hex, { t ->
                        hex = t.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                        if (hex.length == 6) {
                            val out = FloatArray(3)
                            android.graphics.Color.colorToHSV(android.graphics.Color.parseColor("#$hex"), out)
                            hue = out[0]; sat = out[1]; value = out[2].coerceAtLeast(0.15f)
                        }
                    },
                    prefix = { Text("#") }, label = { Text(stringResource(R.string.hex)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text(stringResource(R.string.use_color)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun GradientSlider(label: String, v: Float, range: ClosedFloatingPointRange<Float>, brush: Brush, onChange: (Float) -> Unit) {
    Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(brush))
        Slider(v, onChange, valueRange = range, colors = SliderDefaults.colors(
            activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent, thumbColor = Color.White,
        ))
    }
}
