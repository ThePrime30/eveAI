package com.eveai.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eveai.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** The answer being written right now. */
data class Streaming(val text: String = "", val sources: List<Source> = emptyList(), val searching: Boolean = false)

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

    /** The answer being streamed, or null when idle. */
    val streaming = MutableStateFlow<Streaming?>(null)
    /** Error code from [errorCode]-style constants or the server; shown as a card under the chat. */
    val error = MutableStateFlow<String?>(null)
    /** A short note about the last answer, such as "web search unavailable". */
    val notice = MutableStateFlow<String?>(null)

    val models = MutableStateFlow(EveConfig.fallbackModels)
    private var job: Job? = null

    init { loadModels() }

    private fun refresh() { settings.value = prefs.snapshot() }

    fun loadModels() {
        if (!EveConfig.isConfigured) return
        viewModelScope.launch {
            runCatching { EveClient.models(settings.value.deviceId) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { models.value = it }
        }
    }

    fun select(id: Long?) { stop(); currentId.value = id; error.value = null; notice.value = null }

    fun send(text: String) {
        if (text.isBlank() || streaming.value != null) return
        error.value = null; notice.value = null
        if (!EveConfig.isConfigured) { error.value = NOT_CONFIGURED; return }
        job = viewModelScope.launch {
            var id = currentId.value
            if (id == null) {
                id = dao.insertConversation(
                    Conversation(title = text.trim().lineSequence().first().take(48), provider = "eve", model = settings.value.model)
                )
                currentId.value = id
            }
            dao.insertMessage(Message(convId = id, role = "user", content = text.trim()))
            dao.touch(id)
            generate(id)
        }
    }

    /** Language hint for the server: Bangla when chosen, or when "follow my writing" is on and the app is in Bangla. */
    private fun answerLang(): String = when (settings.value.answerLang) {
        1 -> "en"
        2 -> "bn"
        else -> if (AppCompatDelegate.getApplicationLocales().toLanguageTags().startsWith("bn") ||
            java.util.Locale.getDefault().language == "bn") "bn" else "en"
    }

    private suspend fun generate(id: Long) {
        val s = settings.value
        val history = dao.messagesNow(id).map { it.role to it.content }
        val body = EveClient.body(s.model, s.web, answerLang(), history)
        val sb = StringBuilder()
        var sources = emptyList<Source>()
        streaming.value = Streaming(searching = s.web)
        try {
            EveClient.chat(s.deviceId, body) { ev ->
                when (ev) {
                    is EveEvent.Meta -> {
                        if (ev.notice != null) notice.value = ev.notice
                        streaming.value = streaming.value?.copy(searching = false)
                    }
                    is EveEvent.Sources -> { sources = ev.sources; streaming.value = streaming.value?.copy(sources = sources, searching = false) }
                    is EveEvent.Delta -> { sb.append(ev.text); streaming.value = Streaming(sb.toString(), sources) }
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            // stopped by the user; keep what arrived
        } catch (e: EveException) {
            error.value = e.code.ifBlank { NETWORK }
        } catch (e: Exception) {
            error.value = NETWORK
        } finally {
            withContext(NonCancellable) {
                if (sb.isNotBlank()) dao.insertMessage(
                    Message(convId = id, role = "assistant", content = sb.toString(), sources = sources.takeIf { it.isNotEmpty() }?.let(::sourcesToJson))
                )
                dao.touch(id)
                streaming.value = null
            }
        }
    }

    /** Runs the question again (after an error or a stop). */
    fun retry() {
        val id = currentId.value ?: return
        if (streaming.value != null) return
        error.value = null; notice.value = null
        job = viewModelScope.launch { generate(id) }
    }

    fun stop() { job?.cancel(); job = null }

    fun deleteConversation(id: Long) = viewModelScope.launch {
        if (currentId.value == id) select(null)
        dao.deleteConversation(id)
    }

    fun deleteAllChats() = viewModelScope.launch { select(null); dao.deleteAll() }

    fun rename(id: Long, title: String) = viewModelScope.launch { dao.rename(id, title.trim().ifBlank { "…" }) }

    fun chooseModel(m: String) { prefs.setModel(m); refresh() }
    fun setWeb(w: Boolean) { prefs.setWeb(w); refresh() }
    fun setAnswerLang(l: Int) { prefs.setAnswerLang(l); refresh() }
    fun setTheme(t: Int) { prefs.setTheme(t); refresh() }
    fun setDynamic(d: Boolean) { prefs.setDynamic(d); refresh() }
    fun setAccent(c: Int) { prefs.setAccent(c); refresh() }
    fun setAmoled(a: Boolean) { prefs.setAmoled(a); refresh() }
    fun setGlassStyle(g: Int) { prefs.setGlassStyle(g); refresh() }
    fun setGlassIntensity(i: Float) { prefs.setGlassIntensity(i); refresh() }
    fun setCornerRadius(r: Int) { prefs.setCornerRadius(r); refresh() }
    fun acceptPrivacy() { prefs.setPrivacyAccepted(); refresh() }

    companion object {
        const val NOT_CONFIGURED = "__not_configured__"
        const val NETWORK = "__network__"
    }
}
