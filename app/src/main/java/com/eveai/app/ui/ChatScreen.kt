package com.eveai.app.ui

import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eveai.app.MainViewModel
import com.eveai.app.R
import com.eveai.app.data.Conversation
import io.noties.markwon.Markwon
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.linkify.LinkifyPlugin
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: MainViewModel, openSettings: () -> Unit) {
    val convs by vm.conversations.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    val currentId by vm.currentId.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val streaming by vm.streaming.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val draftSys by vm.draftSystemPrompt.collectAsStateWithLifecycle()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showModel by remember { mutableStateOf(false) }
    var showSystem by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Conversation?>(null) }
    var deleting by remember { mutableStateOf<Conversation?>(null) }
    var input by remember { mutableStateOf("") }
    val provider = vm.activeProvider()
    val model = current?.model ?: settings.model(settings.provider)

    ModalNavigationDrawer(drawerState = drawer, drawerContent = {
        ModalDrawerSheet {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(SparkIcon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            NavigationDrawerItem(
                label = { Text(stringResource(R.string.new_chat)) }, selected = false,
                icon = { Icon(Icons.Default.Add, null) },
                onClick = { vm.select(null); scope.launch { drawer.close() } },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.chats), style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(convs, key = { it.id }) { c ->
                    var menu by remember { mutableStateOf(false) }
                    NavigationDrawerItem(
                        label = { Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        selected = c.id == currentId,
                        onClick = { vm.select(c.id); scope.launch { drawer.close() } },
                        badge = {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, null) }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem({ Text(stringResource(R.string.rename)) }, { menu = false; renaming = c },
                                        leadingIcon = { Icon(Icons.Default.Edit, null) })
                                    DropdownMenuItem({ Text(stringResource(R.string.delete)) }, { menu = false; deleting = c },
                                        leadingIcon = { Icon(Icons.Default.Delete, null) })
                                }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
            HorizontalDivider()
            NavigationDrawerItem(
                label = { Text(stringResource(R.string.settings)) }, selected = false,
                icon = { Icon(Icons.Default.Settings, null) },
                onClick = { scope.launch { drawer.close() }; openSettings() },
                modifier = Modifier.padding(12.dp),
            )
        }
    }) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton({ scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, stringResource(R.string.menu)) }
                    },
                    title = {
                        Column(Modifier.clickable { showModel = true }) {
                            Text(current?.title ?: stringResource(R.string.app_name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${provider.label} · $model", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false))
                                Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    },
                    actions = {
                        IconButton({ showSystem = true }) { Icon(Icons.Default.Info, stringResource(R.string.system_prompt)) }
                        IconButton({ vm.select(null) }) { Icon(Icons.Default.Add, stringResource(R.string.new_chat)) }
                    },
                )
            },
            bottomBar = {
                Surface(tonalElevation = 2.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            input, { input = it }, Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.message_hint)) },
                            maxLines = 6, shape = RoundedCornerShape(24.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        if (streaming != null) {
                            FilledTonalIconButton({ vm.stop() }) { Icon(StopIcon, stringResource(R.string.stop)) }
                        } else {
                            FilledIconButton({ vm.send(input); if (input.isNotBlank()) input = "" }, enabled = input.isNotBlank()) {
                                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send))
                            }
                        }
                    }
                }
            },
        ) { pad ->
            val listState = rememberLazyListState()
            val count = messages.size + (if (streaming != null) 1 else 0) + (if (error != null) 1 else 0)
            LaunchedEffect(count, streaming?.length) { if (count > 0) listState.scrollToItem(count - 1, Int.MAX_VALUE / 2) }
            if (count == 0) {
                Column(
                    Modifier.padding(pad).fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(SparkIcon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    AssistChip({ showModel = true }, { Text("${provider.label} · $model") })
                }
            } else LazyColumn(
                Modifier.padding(pad).fillMaxSize(), state = listState,
                contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages, key = { it.id }) { m ->
                    if (m.role == "user") UserBubble(m.content) else AssistantMessage(m.content, false)
                }
                streaming?.let { s -> item(key = "streaming") { AssistantMessage(s.ifEmpty { "…" }, true) } }
                error?.let { e ->
                    item(key = "error") {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Column(Modifier.padding(16.dp)) {
                                if (e == MainViewModel.NO_KEY) {
                                    Text(stringResource(R.string.no_key, provider.label))
                                    TextButton(openSettings) { Text(stringResource(R.string.open_settings)) }
                                } else {
                                    Text(stringResource(R.string.error), fontWeight = FontWeight.Bold)
                                    Text(e)
                                    if (messages.lastOrNull()?.role == "user")
                                        IconButton({ vm.retry() }) { Icon(Icons.Default.Refresh, null) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModel) ModelDialog(vm, provider, model) { showModel = false }
    if (showSystem) TextDialog(
        title = stringResource(R.string.system_prompt), initial = current?.systemPrompt ?: draftSys,
        label = stringResource(R.string.system_prompt_hint), singleLine = false,
        onDismiss = { showSystem = false }, onSave = { vm.setSystemPrompt(it); showSystem = false },
    )
    renaming?.let { c ->
        TextDialog(stringResource(R.string.rename_chat), c.title, stringResource(R.string.title), true,
            { renaming = null }, { vm.rename(c.id, it); renaming = null })
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_chat_q)) },
            text = { Text(c.title) },
            confirmButton = { TextButton({ vm.deleteConversation(c.id); deleting = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp),
            modifier = Modifier.widthIn(max = 320.dp),
        ) { Markdown(text, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
    }
}

@Composable
private fun AssistantMessage(text: String, streaming: Boolean) {
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    val copied = stringResource(R.string.copied)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(SparkIcon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.assistant), style = MaterialTheme.typography.labelLarge)
        }
        Markdown(text, Modifier.padding(top = 4.dp))
        if (!streaming) IconButton({
            clip.setText(AnnotatedString(text)); Toast.makeText(ctx, copied, Toast.LENGTH_SHORT).show()
        }, Modifier.size(36.dp)) { Icon(CopyIcon, stringResource(R.string.copy), Modifier.size(18.dp)) }
        else LinearProgressIndicator(Modifier.width(48.dp).padding(top = 6.dp))
    }
}

@Composable
fun Markdown(text: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val color = LocalContentColor.current.toArgb()
    val link = MaterialTheme.colorScheme.primary.toArgb()
    val markwon = remember(ctx) {
        Markwon.builder(ctx).usePlugin(StrikethroughPlugin.create()).usePlugin(TablePlugin.create(ctx))
            .usePlugin(LinkifyPlugin.create()).build()
    }
    AndroidView(
        modifier = modifier,
        factory = { TextView(it).apply { textSize = 16f; setTextIsSelectable(true) } },
        update = { tv -> tv.setTextColor(color); tv.setLinkTextColor(link); markwon.setMarkdown(tv, text) },
    )
}

@Composable
fun TextDialog(
    title: String, initial: String, label: String, singleLine: Boolean,
    onDismiss: () -> Unit, onSave: (String) -> Unit,
) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            OutlinedTextField(v, { v = it }, label = { Text(label) }, singleLine = singleLine,
                minLines = if (singleLine) 1 else 4, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton({ onSave(v) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
