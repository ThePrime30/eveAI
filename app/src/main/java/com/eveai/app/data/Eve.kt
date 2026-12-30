package com.eveai.app.data

import com.eveai.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** A web page the answer is based on; [n] is the number the model cites as [n]. */
data class Source(val n: Int, val title: String, val url: String, val snippet: String = "") {
    val host: String get() = runCatching { java.net.URI(url).host.removePrefix("www.") }.getOrNull() ?: url
}

/** A model offered by the eveAI server. */
data class EveModel(val id: String, val label: String, val note: String = "")

/** An error the server or the network reported; [code] is the server's error code when there is one. */
class EveException(val code: String, message: String, val status: Int = 0) : IOException(message)

object EveConfig {
    /** The server address is fixed at build time (Gradle property `eveEndpoint`). The app holds no API keys. */
    val endpoint: String get() = BuildConfig.EVE_ENDPOINT.trimEnd('/')
    val isConfigured: Boolean get() = endpoint.startsWith("https://") && !endpoint.contains("YOUR-SUBDOMAIN")

    /** Shown in the picker until the server's own list has loaded (mirrors the Worker's catalog). */
    val fallbackModels = listOf(
        EveModel("auto", "Auto", "Best free model available right now"),
        EveModel("gemma-4-31b", "Gemma 4 31B", "Google, open weights"),
        EveModel("gemma-4-26b", "Gemma 4 26B A4B", "Google, open weights, fast"),
        EveModel("gpt-oss-120b", "gpt-oss 120B", "OpenAI, open weights, very fast"),
        EveModel("gpt-oss-20b", "gpt-oss 20B", "OpenAI, open weights, light"),
        EveModel("glm-5.3", "GLM 5.3", "Z.ai, open weights"),
        EveModel("nemotron-3-ultra", "Nemotron 3 Ultra", "NVIDIA, open weights"),
    )
}

/** What the server streams back, one item per SSE data line. */
sealed interface EveEvent {
    data class Meta(val model: String, val upstream: String, val search: String, val notice: String?) : EveEvent
    data class Sources(val sources: List<Source>) : EveEvent
    data class Delta(val text: String) : EveEvent
    data class Failure(val code: String, val message: String) : EveEvent
    data object Done : EveEvent
}

/**
 * Reads the server's SSE stream line by line. Named events (meta, sources, error, done) come from the Worker;
 * unnamed `data:` lines are the model's own chunks, either OpenAI style (`choices[0].delta.content`) or
 * Workers AI style (`response`).
 */
class EveStreamParser {
    private var event: String? = null

    fun line(raw: String): EveEvent? {
        val line = raw.trimEnd('\r')
        if (line.isEmpty()) { event = null; return null }
        if (line.startsWith(":")) return null
        if (line.startsWith("event:")) { event = line.substring(6).trim(); return null }
        if (!line.startsWith("data:")) return null
        val data = line.substring(5).trim()
        return when (event) {
            "meta" -> runCatching {
                val o = JSONObject(data)
                EveEvent.Meta(o.optString("model"), o.optString("upstream"), o.optString("search"), o.optString("notice").ifBlank { null })
            }.getOrNull()
            "sources" -> runCatching { EveEvent.Sources(parseSources(data)) }.getOrNull()
            "error" -> runCatching { JSONObject(data) }.getOrNull().let {
                EveEvent.Failure(it?.optString("code").orEmpty().ifBlank { "error" }, it?.optString("message").orEmpty())
            }
            "done" -> EveEvent.Done
            null -> modelChunk(data)
            else -> null
        }
    }

    private fun modelChunk(data: String): EveEvent? {
        if (data.isEmpty() || data == "[DONE]") return null
        val o = runCatching { JSONObject(data) }.getOrNull() ?: return null
        (o.opt("error") as? JSONObject)?.let { return EveEvent.Failure("upstream", it.optString("message")) }
        val delta = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
        val text = (delta?.opt("content") as? String) ?: (o.opt("response") as? String)
        return if (text.isNullOrEmpty()) null else EveEvent.Delta(text)
    }
}

fun parseSources(json: String?): List<Source> {
    if (json.isNullOrBlank()) return emptyList()
    val a = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val url = o.optString("url")
        if (!url.startsWith("https://") && !url.startsWith("http://")) return@mapNotNull null
        Source(o.optInt("n", i + 1), o.optString("title").ifBlank { url }, url, o.optString("snippet"))
    }
}

fun sourcesToJson(list: List<Source>): String = JSONArray().apply {
    list.forEach { put(JSONObject().put("n", it.n).put("title", it.title).put("url", it.url).put("snippet", it.snippet)) }
}.toString()

object Citations {
    private val RX = Regex("""\[(\d{1,2}(?:\s*,\s*\d{1,2})*)](?!\()""")

    /** Turns `[1]`, `[1][2]` and `[1, 2]` into Markdown links to the matching sources; unknown numbers stay plain. */
    fun link(text: String, sources: List<Source>): String {
        if (sources.isEmpty()) return text
        val byN = sources.associateBy { it.n }
        return RX.replace(text) { m ->
            val nums = m.groupValues[1].split(',').map { it.trim().toInt() }
            if (nums.any { it !in byN }) m.value
            else nums.joinToString("") { n -> "[\\[$n\\]](${byN.getValue(n).url.replace(")", "%29").replace(" ", "%20")})" }
        }
    }

    /** Plain text for Copy/Share: the answer, then the numbered source list. */
    fun shareText(answer: String, sources: List<Source>): String =
        if (sources.isEmpty()) answer.trim()
        else answer.trim() + "\n\nSources:\n" + sources.joinToString("\n") { "[${it.n}] ${it.title} — ${it.url}" }
}

object EveClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(3, TimeUnit.MINUTES).writeTimeout(30, TimeUnit.SECONDS).build()
    private val JSON = "application/json".toMediaType()

    private fun errorOf(status: Int, body: String): EveException {
        val e = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull()
        return EveException(e?.optString("code").orEmpty().ifBlank { "http_$status" }, e?.optString("message").orEmpty(), status)
    }

    /**
     * Request body for one turn; at most the last 12 messages are sent. [image] (a data: URL) goes on the last
     * message, which must be the user's; the server never stores it.
     */
    fun body(model: String, web: Boolean, lang: String, history: List<Pair<String, String>>, image: String? = null): String {
        val msgs = JSONArray()
        val tail = history.takeLast(12)
        tail.forEachIndexed { i, (r, c) ->
            val o = JSONObject().put("role", r).put("content", c)
            if (image != null && i == tail.lastIndex && r == "user") o.put("image", image)
            msgs.put(o)
        }
        return JSONObject().put("model", model).put("web", web).put("lang", lang).put("messages", msgs).toString()
    }

    suspend fun models(deviceId: String): List<EveModel> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("${EveConfig.endpoint}/v1/models").header("X-Device-Id", deviceId).build()
        http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw errorOf(r.code, body)
            val a = JSONObject(body).optJSONArray("models") ?: JSONArray()
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").ifBlank { return@mapNotNull null }
                EveModel(id, o.optString("label").ifBlank { id }, o.optString("note"))
            }
        }
    }

    /** Streams one answer. Cancelling the coroutine cancels the HTTP call. */
    suspend fun chat(deviceId: String, body: String, onEvent: (EveEvent) -> Unit) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("${EveConfig.endpoint}/v1/chat")
            .header("X-Device-Id", deviceId).header("Accept", "text/event-stream")
            .post(body.toRequestBody(JSON)).build()
        val call = http.newCall(req)
        val handle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { r ->
                if (!r.isSuccessful) throw errorOf(r.code, r.body?.string().orEmpty())
                val src = r.body!!.source()
                val parser = EveStreamParser()
                while (true) {
                    coroutineContext.ensureActive()
                    val line = src.readUtf8Line() ?: break
                    when (val ev = parser.line(line) ?: continue) {
                        is EveEvent.Failure -> throw EveException(ev.code, ev.message)
                        EveEvent.Done -> { onEvent(ev); break }
                        else -> onEvent(ev)
                    }
                }
            }
        } finally { handle?.dispose() }
    }
}
