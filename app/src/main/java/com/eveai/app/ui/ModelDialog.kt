package com.eveai.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eveai.app.MainViewModel
import com.eveai.app.R
import com.eveai.app.data.Provider

@Composable
fun ModelDialog(vm: MainViewModel, initialProvider: Provider, initialModel: String, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val models by vm.models.collectAsStateWithLifecycle()
    val loading by vm.modelsLoading.collectAsStateWithLifecycle()
    val err by vm.modelsError.collectAsStateWithLifecycle()
    var provider by remember { mutableStateOf(initialProvider) }
    var model by remember { mutableStateOf(initialModel) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(provider) { vm.fetchModels(provider) }
    val filtered = remember(models, model) {
        if (model.isBlank() || models.contains(model)) models else models.filter { it.contains(model, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_model)) },
        text = {
            Column {
                Text(stringResource(R.string.provider), style = MaterialTheme.typography.labelLarge)
                Box {
                    OutlinedButton({ menu = true }, Modifier.fillMaxWidth()) {
                        Text(provider.label, Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        Provider.entries.forEach { p ->
                            DropdownMenuItem({ Text(p.label) }, {
                                menu = false
                                if (p != provider) { provider = p; model = settings.model(p) }
                            }, trailingIcon = { if (p == provider) Icon(Icons.Default.Check, null) })
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    model, { model = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.search_or_type)) },
                    trailingIcon = { IconButton({ vm.fetchModels(provider) }) { Icon(Icons.Default.Refresh, stringResource(R.string.fetch_models)) } },
                )
                Spacer(Modifier.height(8.dp))
                when {
                    loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.loading))
                    }
                    err != null -> Text(
                        if (err == MainViewModel.NO_KEY) stringResource(R.string.no_key, provider.label) else err!!,
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, maxLines = 4,
                    )
                    models.isEmpty() -> Text(stringResource(R.string.no_models), style = MaterialTheme.typography.bodySmall)
                }
                if (filtered.isNotEmpty()) LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(filtered) { m ->
                        Row(
                            Modifier.fillMaxWidth().clickable { model = m }.padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(m, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            if (m == model) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ vm.chooseModel(provider, model); onDismiss() }, enabled = model.isNotBlank()) {
                Text(stringResource(R.string.use_model))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
