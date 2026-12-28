package com.eveai.app.data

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

enum class Kind { OPENAI, ANTHROPIC }

enum class Provider(val id: String, val label: String, val baseUrl: String, val kind: Kind, val defaultModel: String) {
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1", Kind.OPENAI, "gpt-4o-mini"),
    ANTHROPIC("anthropic", "Anthropic (Claude)", "https://api.anthropic.com/v1", Kind.ANTHROPIC, "claude-sonnet-4-5"),
    GEMINI("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", Kind.OPENAI, "gemini-2.5-flash"),
    OPENROUTER("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", Kind.OPENAI, "openai/gpt-4o-mini"),
    DEEPSEEK("deepseek", "DeepSeek", "https://api.deepseek.com/v1", Kind.OPENAI, "deepseek-chat"),
    GROQ("groq", "Groq", "https://api.groq.com/openai/v1", Kind.OPENAI, "llama-3.3-70b-versatile"),
    MISTRAL("mistral", "Mistral", "https://api.mistral.ai/v1", Kind.OPENAI, "mistral-large-latest"),
    XAI("xai", "xAI (Grok)", "https://api.x.ai/v1", Kind.OPENAI, "grok-3-mini"),
    CUSTOM("custom", "Custom (OpenAI-compatible)", "http://localhost:11434/v1", Kind.OPENAI, "llama3.2");

    val needsKey get() = this != CUSTOM
    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: OPENAI }
}

object Ai {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS).readTimeout(5, TimeUnit.MINUTES).writeTimeout(60, TimeUnit.SECONDS).build()
    private val JSON = "application/json".toMediaType()

    private fun Request.Builder.auth(p: Provider, key: String) = apply {
        if (p.kind == Kind.ANTHROPIC) {
            header("x-api-key", key); header("anthropic-version", "2023-06-01")
        } else if (key.isNotBlank()) header("Authorization", "Bearer $key")
        if (p == Provider.OPENROUTER) { header("HTTP-Referer", "https://github.com/ThePrime30/eveAI"); header("X-Title", "eveAI") }
    }

    private fun errorText(code: Int, body: String): String {
        val msg = runCatching {
            val o = JSONObject(body)
            when (val e = o.opt("error")) {
                is JSONObject -> e.optString("message", body)
                is String -> e
                else -> o.optString("message", body)
            }
        }.getOrDefault(body)
        return "HTTP $code: ${msg.take(500)}"
    }

    suspend fun listModels(p: Provider, key: String, base: String): List<String> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(base.trimEnd('/') + "/models").auth(p, key).build()
        http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException(errorText(r.code, body))
            val o = JSONObject(body)
            val arr = o.optJSONArray("data") ?: o.optJSONArray("models") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val m = arr.optJSONObject(i) ?: return@mapNotNull arr.optString(i).ifBlank { null }
                (m.optString("id").ifBlank { m.optString("name") }).removePrefix("models/").ifBlank { null }
            }.distinct().sorted()
        }
    }

    private fun noTemperature(p: Provider, model: String) =
        p == Provider.OPENAI && (model.startsWith("o1") || model.startsWith("o3") || model.startsWith("o4") || model.startsWith("gpt-5"))

    /** Streams a reply; [onDelta] receives text chunks. Cancelling the coroutine cancels the HTTP call. */
    suspend fun chat(
        p: Provider, key: String, base: String, model: String, system: String, temperature: Float,
        history: List<Pair<String, String>>, onDelta: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val msgs = JSONArray()
        val body = JSONObject().put("model", model).put("stream", true)
        if (p.kind == Kind.ANTHROPIC) {
            history.forEach { (r, c) -> msgs.put(JSONObject().put("role", r).put("content", c)) }
            body.put("max_tokens", 8192).put("messages", msgs).put("temperature", temperature.coerceIn(0f, 1f).toDouble())
            if (system.isNotBlank()) body.put("system", system)
        } else {
            if (system.isNotBlank()) msgs.put(JSONObject().put("role", "system").put("content", system))
            history.forEach { (r, c) -> msgs.put(JSONObject().put("role", r).put("content", c)) }
            body.put("messages", msgs)
            if (!noTemperature(p, model)) body.put("temperature", temperature.toDouble())
        }
        val path = if (p.kind == Kind.ANTHROPIC) "/messages" else "/chat/completions"
        val req = Request.Builder().url(base.trimEnd('/') + path).auth(p, key)
            .header("Accept", "text/event-stream").post(body.toString().toRequestBody(JSON)).build()
        val call = http.newCall(req)
        val handle = coroutineContext[Job]?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { r ->
                if (!r.isSuccessful) throw IOException(errorText(r.code, r.body?.string().orEmpty()))
                val ct = r.header("Content-Type").orEmpty()
                if (!ct.contains("event-stream")) { // server ignored stream=true
                    val o = JSONObject(r.body?.string().orEmpty())
                    val text = if (p.kind == Kind.ANTHROPIC) {
                        val a = o.optJSONArray("content") ?: JSONArray()
                        (0 until a.length()).joinToString("") { a.optJSONObject(it)?.optString("text").orEmpty() }
                    } else o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.opt("content") as? String ?: ""
                    onDelta(text); return@use
                }
                val src = r.body!!.source()
                while (true) {
                    coroutineContext.ensureActive()
                    val line = src.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue
                    val o = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    (o.opt("error") as? JSONObject)?.let { throw IOException(it.optString("message", data)) }
                    if (p.kind == Kind.ANTHROPIC) {
                        when (o.optString("type")) {
                            "content_block_delta" -> (o.optJSONObject("delta")?.opt("text") as? String)?.let(onDelta)
                            "message_stop" -> break
                        }
                    } else {
                        val delta = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                        (delta?.opt("content") as? String)?.let { if (it.isNotEmpty()) onDelta(it) }
                    }
                }
            }
        } finally { handle?.dispose() }
    }
}
