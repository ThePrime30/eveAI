package com.eveai.app.ui

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eveai.app.BuildConfig
import com.eveai.app.MainViewModel
import com.eveai.app.R
import com.eveai.app.data.Provider

private val LANGUAGES = listOf(
    "en" to "English", "bn" to "বাংলা", "hi" to "हिन्दी", "ar" to "العربية",
    "es" to "Español", "fr" to "Français", "id" to "Bahasa Indonesia", "zh" to "中文",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Section(stringResource(R.string.appearance))
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.bodyMedium)
            val themes = listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                themes.forEachIndexed { i, r ->
                    SegmentedButton(s.theme == i, { vm.setTheme(i) }, SegmentedButtonDefaults.itemShape(i, themes.size)) {
                        Text(stringResource(r))
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Row(
                Modifier.fillMaxWidth().clickable { vm.setDynamic(!s.dynamic) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.dynamic_color), Modifier.weight(1f))
                Switch(s.dynamic, { vm.setDynamic(it) })
            }

            Section(stringResource(R.string.language))
            val currentTag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').substringBefore(',')
                .let { if (it == "in") "id" else it }
            (listOf("" to stringResource(R.string.language_system)) + LANGUAGES).forEach { (tag, name) ->
                Row(
                    Modifier.fillMaxWidth().selectable(currentTag == tag) {
                        AppCompatDelegate.setApplicationLocales(
                            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
                        )
                    }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { RadioButton(currentTag == tag, null); Spacer(Modifier.width(12.dp)); Text(name) }
            }

            Section(stringResource(R.string.api_keys))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.keys_note), style = MaterialTheme.typography.bodySmall)
            }
            Provider.entries.forEach { p ->
                Spacer(Modifier.height(8.dp))
                if (p == Provider.CUSTOM) {
                    var url by remember { mutableStateOf(s.customUrl) }
                    OutlinedTextField(url, { url = it; vm.setCustomUrl(it) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("${p.label} · ${stringResource(R.string.base_url)}") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    Spacer(Modifier.height(4.dp))
                }
                KeyField(p.label, s.key(p)) { vm.setKey(p, it) }
            }

            Section(stringResource(R.string.chat_defaults))
            Text(stringResource(R.string.temperature, "%.1f".format(s.temperature)))
            var temp by remember { mutableFloatStateOf(s.temperature) }
            Slider(temp, { temp = it }, valueRange = 0f..2f, steps = 19, onValueChangeFinished = { vm.setTemperature(temp) })
            var sys by remember { mutableStateOf(s.systemPrompt) }
            OutlinedTextField(sys, { sys = it; vm.setDefaultSystemPrompt(it) }, Modifier.fillMaxWidth(), minLines = 3,
                label = { Text(stringResource(R.string.default_system_prompt)) })

            Section(stringResource(R.string.about))
            Text(stringResource(R.string.about_text))
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            val updCtx = androidx.compose.ui.platform.LocalContext.current
            val checkingUpdates by com.eveai.app.updater.AppUpdater.checking.collectAsStateWithLifecycle()
            var autoUpdates by remember { mutableStateOf(com.eveai.app.updater.AppUpdater.isAutoCheckEnabled(updCtx)) }
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !checkingUpdates) { com.eveai.app.updater.AppUpdater.checkNow(updCtx) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (checkingUpdates) "Checking for updates…" else "Check for updates", Modifier.weight(1f))
                if (checkingUpdates) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            Row(
                Modifier.fillMaxWidth().clickable {
                    autoUpdates = !autoUpdates; com.eveai.app.updater.AppUpdater.setAutoCheckEnabled(updCtx, autoUpdates)
                }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-check for updates")
                    Text("Once a day when eveAI starts, only when online", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(autoUpdates, { autoUpdates = it; com.eveai.app.updater.AppUpdater.setAutoCheckEnabled(updCtx, it) })
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
}

@Composable
private fun KeyField(label: String, initial: String, onChange: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        v, { v = it; onChange(it) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("$label · ${stringResource(R.string.api_key)}") },
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { TextButton({ show = !show }) { Text(if (show) "•••" else "abc") } },
    )
}
