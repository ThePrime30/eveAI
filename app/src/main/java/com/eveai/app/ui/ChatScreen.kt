package com.eveai.app.ui

import android.content.Intent
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eveai.app.MainViewModel
import com.eveai.app.R
import com.eveai.app.data.Citations
import com.eveai.app.data.Conversation
import com.eveai.app.data.EveModel
import com.eveai.app.data.Source
import com.eveai.app.data.parseSources
import io.noties.markwon.Markwon
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.linkify.LinkifyPlugin
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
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
    val notice by vm.notice.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val models by vm.models.collectAsStateWithLifecycle()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showModel by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Conversation?>(null) }
    var deleting by remember { mutableStateOf<Conversation?>(null) }
    var input by remember { mutableStateOf("") }
    val model = models.firstOrNull { it.id == settings.model } ?: EveModel(settings.model, settings.model)

    ModalNavigationDrawer(drawerState = drawer, drawerContent = {
        ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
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
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
            )
            ContactButtons(Modifier.padding(start = 28.dp, end = 16.dp, top = 4.dp, bottom = 12.dp))
        }
    }) {
        val haze = remember { HazeState() }
        val density = LocalDensity.current
        // Heights of the floating bars. They change only when the bars themselves change (keyboard, a longer
        // message), never while scrolling, so the chat never jumps or resizes as you scroll.
        var topPx by remember { mutableIntStateOf(0) }
        var bottomPx by remember { mutableIntStateOf(0) }
        val topPad = with(density) { topPx.toDp() }
        val bottomPad = with(density) { bottomPx.toDp() }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).background(auroraBrush())) {
            val listState = rememberLazyListState()
            val count = messages.size + (if (streaming != null) 1 else 0) + (if (error != null) 1 else 0) + (if (notice != null) 1 else 0)
            LaunchedEffect(count, streaming?.text?.length) { if (count > 0) listState.scrollToItem(count - 1, Int.MAX_VALUE / 2) }
            if (count == 0) {
                Column(
                    Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(SparkIcon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    AssistChip({ showModel = true }, { Text(model.label) })
                }
            } else LazyColumn(
                Modifier.fillMaxSize().haze(haze), state = listState,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topPad + 12.dp, bottom = bottomPad + 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages, key = { it.id }) { m ->
                    if (m.role == "user") UserBubble(m.content)
                    else AssistantMessage(m.content, remember(m.sources) { parseSources(m.sources) }, streaming = false, searching = false)
                }
                streaming?.let { s ->
                    item(key = "streaming") { AssistantMessage(s.text, s.sources, streaming = true, searching = s.searching) }
                }
                notice?.let { n ->
                    item(key = "notice") {
                        Text(
                            stringResource(if (n == "search_rate_limited") R.string.notice_search_limited else R.string.notice_search_unavailable),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                error?.let { e ->
                    item(key = "error") {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(errorText(e), Modifier.weight(1f))
                                if (e != MainViewModel.NOT_CONFIGURED && messages.lastOrNull()?.role == "user")
                                    IconButton({ vm.retry() }) { Icon(Icons.Default.Refresh, stringResource(R.string.retry)) }
                            }
                        }
                    }
                }
            }

            // Floating glass top bar (NymBrows style).
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { topPx = it.height }) {
                Row(
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth().height(56.dp)
                        .glassPiece(haze, glassShape(1.3f)).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({ scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, stringResource(R.string.menu)) }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { showModel = true }.padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text(current?.title ?: stringResource(R.string.app_name), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(model.label, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false))
                            Icon(Icons.Default.ArrowDropDown, stringResource(R.string.choose_model), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    IconButton({ vm.select(null) }) { Icon(Icons.Default.Add, stringResource(R.string.new_chat)) }
                }
            }

            // Floating glass input bar.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottomPx = it.height }) {
                Column(
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp).fillMaxWidth()
                        .glassPiece(haze, glassShape(1.1f), GlassKind.PANEL).padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val webLabel = stringResource(if (settings.web) R.string.web_on else R.string.web_off)
                        FilterChip(
                            selected = settings.web, onClick = { vm.setWeb(!settings.web) },
                            label = { Text(stringResource(R.string.web_search)) },
                            leadingIcon = { Icon(if (settings.web) Icons.Default.Check else Icons.Default.Search, webLabel, Modifier.size(18.dp)) },
                            shape = CircleShape,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextField(
                            input, { input = it }, Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.message_hint)) },
                            maxLines = 6,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                            ),
                        )
                        Spacer(Modifier.width(6.dp))
                        if (streaming != null) {
                            FilledTonalIconButton({ vm.stop() }, Modifier.size(48.dp)) { Icon(StopIcon, stringResource(R.string.stop)) }
                        } else {
                            FilledIconButton({ vm.send(input); if (input.isNotBlank()) input = "" }, Modifier.size(48.dp), enabled = input.isNotBlank()) {
                                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showModel) ModelPicker(models, settings.model, { vm.chooseModel(it); showModel = false }) { showModel = false }
    if (!settings.privacyAccepted) PrivacyDialog(onAccept = { vm.acceptPrivacy() })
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
private fun errorText(code: String): String = when (code) {
    MainViewModel.NOT_CONFIGURED -> stringResource(R.string.err_not_configured)
    MainViewModel.NETWORK -> stringResource(R.string.err_network)
    "rate_limited" -> stringResource(R.string.err_rate)
    "busy" -> stringResource(R.string.err_busy)
    "upstream_unavailable", "upstream_interrupted", "upstream" -> stringResource(R.string.err_unavailable)
    "too_large" -> stringResource(R.string.err_too_long)
    else -> stringResource(R.string.err_generic, code)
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
private fun AssistantMessage(text: String, sources: List<Source>, streaming: Boolean, searching: Boolean) {
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    val copied = stringResource(R.string.copied)
    val shareTitle = stringResource(R.string.share)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(SparkIcon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.assistant), style = MaterialTheme.typography.labelLarge)
        }
        if (searching) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.searching), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (sources.isNotEmpty()) SourceChips(sources)
        if (text.isNotEmpty() || !searching) Markdown(Citations.link(text.ifEmpty { "…" }, sources), Modifier.padding(top = 4.dp))
        if (!streaming) Row {
            IconButton({
                clip.setText(AnnotatedString(Citations.shareText(text, sources))); Toast.makeText(ctx, copied, Toast.LENGTH_SHORT).show()
            }, Modifier.size(36.dp)) { Icon(CopyIcon, stringResource(R.string.copy), Modifier.size(18.dp)) }
            IconButton({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Citations.shareText(text, sources))
                ctx.startActivity(Intent.createChooser(send, shareTitle))
            }, Modifier.size(36.dp)) { Icon(Icons.Default.Share, shareTitle, Modifier.size(18.dp)) }
        } else if (!searching) LinearProgressIndicator(Modifier.width(48.dp).padding(top = 6.dp))
    }
}

@Composable
private fun SourceChips(sources: List<Source>) {
    val uri = LocalUriHandler.current
    Column(Modifier.padding(top = 6.dp)) {
        Text(stringResource(R.string.sources), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(sources, key = { it.n }) { s ->
                AssistChip(
                    onClick = { runCatching { uri.openUri(s.url) } },
                    label = { Text("${s.n} · ${s.host}", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) },
                )
            }
        }
    }
}

@Composable
private fun ModelPicker(models: List<EveModel>, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_model)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                models.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(m.id) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(m.id == selected, null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(m.label, style = MaterialTheme.typography.bodyLarge)
                            if (m.note.isNotBlank()) Text(m.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PrivacyDialog(onAccept: (() -> Unit)?, onDismiss: () -> Unit = {}) {
    AlertDialog(
        onDismissRequest = { if (onAccept == null) onDismiss() },
        icon = { Icon(Icons.Default.Lock, null) },
        title = { Text(stringResource(R.string.privacy_title)) },
        text = { Text(stringResource(R.string.privacy_body), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton({ onAccept?.invoke() ?: onDismiss() }) { Text(stringResource(R.string.privacy_ok)) } },
    )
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
