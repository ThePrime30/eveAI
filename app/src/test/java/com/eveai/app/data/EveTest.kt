package com.eveai.app.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EveTest {
    private fun parseAll(text: String): List<EveEvent> {
        val p = EveStreamParser()
        return text.split("\n").mapNotNull { p.line(it) }
    }

    @Test fun parsesWorkerStreamWithOpenAiChunks() {
        val ev = parseAll(
            "event: meta\ndata: {\"model\":\"auto\",\"upstream\":\"gemini:gemma-4-31b-it\",\"search\":\"tavily\"}\n\n" +
                "event: sources\ndata: [{\"n\":1,\"title\":\"News\",\"url\":\"https://news.example/a\",\"snippet\":\"s\"}]\n\n" +
                "data: {\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}\n\n" +
                "data: {\"choices\":[{\"delta\":{\"content\":\"Hello [1]\"}}]}\n\n" +
                "data: [DONE]\n\n\n\nevent: done\ndata: {}\n\n",
        )
        assertEquals(
            listOf(
                EveEvent.Meta("auto", "gemini:gemma-4-31b-it", "tavily", null),
                EveEvent.Sources(listOf(Source(1, "News", "https://news.example/a", "s"))),
                EveEvent.Delta("Hello [1]"),
                EveEvent.Done,
            ),
            ev,
        )
    }

    @Test fun parsesWorkersAiChunksErrorsAndNotices() {
        val ev = parseAll(
            "event: meta\ndata: {\"model\":\"gemma-4-26b\",\"upstream\":\"workersai:x\",\"search\":\"off\",\"notice\":\"search_rate_limited\"}\n\n" +
                "data: {\"response\":\"নমস্কার\"}\n\n: keep-alive\n" +
                "data: {\"error\":{\"message\":\"overloaded\"}}\n\n" +
                "event: error\ndata: {\"code\":\"upstream_interrupted\",\"message\":\"stopped\"}\n\n",
        )
        assertEquals("search_rate_limited", (ev[0] as EveEvent.Meta).notice)
        assertEquals(EveEvent.Delta("নমস্কার"), ev[1])
        assertEquals(EveEvent.Failure("upstream", "overloaded"), ev[2])
        assertEquals(EveEvent.Failure("upstream_interrupted", "stopped"), ev[3])
    }

    @Test fun ignoresBadSourcesAndRoundTrips() {
        val list = parseSources("[{\"n\":1,\"title\":\"\",\"url\":\"https://a.example\"},{\"n\":2,\"url\":\"javascript:x\"},{\"n\":3,\"title\":\"T\",\"url\":\"http://b.example/p\"}]")
        assertEquals(listOf(1, 3), list.map { it.n })
        assertEquals("https://a.example", list[0].title)
        assertEquals("b.example", list[1].host)
        assertEquals(list, parseSources(sourcesToJson(list)))
        assertTrue(parseSources(null).isEmpty())
        assertTrue(parseSources("not json").isEmpty())
    }

    @Test fun linksCitations() {
        val s = listOf(Source(1, "A", "https://a.example/x"), Source(2, "B", "https://b.example/(y)"))
        assertEquals("Fact [\\[1\\]](https://a.example/x).", Citations.link("Fact [1].", s))
        assertEquals("[\\[1\\]](https://a.example/x)[\\[2\\]](https://b.example/(y%29)", Citations.link("[1][2]", s))
        assertEquals("[\\[1\\]](https://a.example/x)[\\[2\\]](https://b.example/(y%29)", Citations.link("[1, 2]", s))
        assertEquals("No [3] and [link](https://z)", Citations.link("No [3] and [link](https://z)", s))
        assertEquals("plain [1]", Citations.link("plain [1]", emptyList()))
    }

    @Test fun shareTextListsSources() {
        assertEquals("Answer [1]\n\nSources:\n[1] A — https://a.example", Citations.shareText("Answer [1]\n", listOf(Source(1, "A", "https://a.example"))))
        assertEquals("Answer", Citations.shareText(" Answer ", emptyList()))
    }

    @Test fun requestBodyKeepsLastTwelveMessages() {
        val history = (1..15).map { (if (it % 2 == 1) "user" else "assistant") to "m$it" }
        val o = JSONObject(EveClient.body("auto", true, "bn", history))
        assertEquals("auto", o.getString("model"))
        assertTrue(o.getBoolean("web"))
        assertEquals("bn", o.getString("lang"))
        val msgs = o.getJSONArray("messages")
        assertEquals(12, msgs.length())
        assertEquals("m15", msgs.getJSONObject(11).getString("content"))
        assertFalse(o.has("key"))
    }

    @Test fun legacyKeysAreDropped() {
        listOf("key_openai", "key_custom", "model_groq", "provider", "custom_url", "temperature", "system_prompt").forEach {
            assertTrue(it, Prefs.isLegacyKey(it))
        }
        listOf("theme", "dynamic", "web", "eve_model", "device_id", "answer_lang", "privacy_v2", "schema").forEach {
            assertFalse(it, Prefs.isLegacyKey(it))
        }
    }

    @Test fun fallbackModelsAreUniqueAndStartWithAuto() {
        val ids = EveConfig.fallbackModels.map { it.id }
        assertEquals("auto", ids.first())
        assertEquals(ids.size, ids.toSet().size)
    }
}
