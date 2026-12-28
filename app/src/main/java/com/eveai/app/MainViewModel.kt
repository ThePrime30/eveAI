package com.eveai.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eveai.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()
    private val prefs = Prefs(app)

    val settings = MutableStateFlow(prefs.snapshot())
    val conversations = dao.conversations().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val currentId = MutableStateFlow<Long?>(null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val messages = currentId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else dao.messages(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val current = combine(conversations, currentId) { l, id -> l.firstOrNull { it.id == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Text of the reply being streamed, or null when idle. */
    val streaming = MutableStateFlow<String?>(null)
    /** Error message; [NO_KEY] means the active provider has no key. */
    val error = MutableStateFlow<String?>(null)
    /** Draft system prompt used when no conversation exists yet. */
    val draftSystemPrompt = MutableStateFlow(settings.value.systemPrompt)

    val models = MutableStateFlow<List<String>>(emptyList())
    val modelsLoading = MutableStateFlow(false)
    val modelsError = MutableStateFlow<String?>(null)
    private var job: Job? = null

    private fun refresh() { settings.value = prefs.snapshot() }

    /** Provider and model the chat on screen uses. */
    fun activeProvider(): Provider = current.value?.let { Provider.of(it.provider) } ?: settings.value.provider
    fun activeModel(): String = current.value?.model ?: settings.value.model(settings.value.provider)

    fun select(id: Long?) { stop(); currentId.value = id; error.value = null; draftSystemPrompt.value = settings.value.systemPrompt }

    fun send(text: String) {
        if (text.isBlank() || streaming.value != null) return
        val s = settings.value
        val p = activeProvider()
        if (p.needsKey && s.key(p).isBlank()) { error.value = NO_KEY; return }
        error.value = null
        job = viewModelScope.launch {
            var id = currentId.value
            if (id == null) {
                id = dao.insertConversation(
                    Conversation(title = text.trim().lineSequence().first().take(48), provider = p.id,
                        model = activeModel(), systemPrompt = draftSystemPrompt.value)
                )
                currentId.value = id
            }
            dao.insertMessage(Message(convId = id, role = "user", content = text.trim()))
            dao.touch(id)
            generate(id)
        }
    }

    private suspend fun generate(id: Long) {
        val conv = dao.conversation(id) ?: return
        val p = Provider.of(conv.provider)
        val s = settings.value
        val history = dao.messagesNow(id).map { it.role to it.content }
        val sb = StringBuilder()
        streaming.value = ""
        try {
            Ai.chat(p, s.key(p), s.baseUrl(p), conv.model, conv.systemPrompt, s.temperature, history) { d ->
                sb.append(d); streaming.value = sb.toString()
            }
        } catch (e: CancellationException) {
            // stopped by user
        } catch (e: Exception) {
            error.value = e.message ?: e.javaClass.simpleName
        } finally {
            withContext(NonCancellable) {
                if (sb.isNotBlank()) dao.insertMessage(Message(convId = id, role = "assistant", content = sb.toString()))
                dao.touch(id)
                streaming.value = null
            }
        }
    }

    /** Re-runs the model on the existing history (after an error or stop). */
    fun retry() {
        val id = currentId.value ?: return
        if (streaming.value != null) return
        error.value = null
        job = viewModelScope.launch { generate(id) }
    }

    fun stop() { job?.cancel(); job = null }

    fun deleteConversation(id: Long) = viewModelScope.launch {
        if (currentId.value == id) select(null)
        dao.deleteConversation(id)
    }

    fun rename(id: Long, title: String) = viewModelScope.launch { dao.rename(id, title.trim().ifBlank { "…" }) }

    fun setSystemPrompt(text: String) {
        val c = current.value
        if (c == null) draftSystemPrompt.value = text
        else viewModelScope.launch { dao.updateConversation(c.copy(systemPrompt = text)) }
    }

    fun chooseModel(p: Provider, model: String) {
        val m = model.trim().ifBlank { p.defaultModel }
        prefs.setProvider(p); prefs.setModel(p, m); refresh()
        current.value?.let { c -> viewModelScope.launch { dao.updateConversation(c.copy(provider = p.id, model = m)) } }
    }

    fun fetchModels(p: Provider) {
        val s = settings.value
        models.value = emptyList(); modelsError.value = null
        if (p.needsKey && s.key(p).isBlank()) { modelsError.value = NO_KEY; return }
        modelsLoading.value = true
        viewModelScope.launch {
            try { models.value = Ai.listModels(p, s.key(p), s.baseUrl(p)) }
            catch (e: Exception) { modelsError.value = e.message ?: e.javaClass.simpleName }
            finally { modelsLoading.value = false }
        }
    }

    fun setKey(p: Provider, k: String) { prefs.setKey(p, k); refresh() }
    fun setCustomUrl(u: String) { prefs.setCustomUrl(u); refresh() }
    fun setTemperature(t: Float) { prefs.setTemperature(t); refresh() }
    fun setDefaultSystemPrompt(s: String) { prefs.setSystemPrompt(s); refresh() }
    fun setTheme(t: Int) { prefs.setTheme(t); refresh() }
    fun setDynamic(d: Boolean) { prefs.setDynamic(d); refresh() }

    companion object { const val NO_KEY = "__NO_KEY__" }
}
