package com.eveai.app.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {

    private fun v(s: String) = SemVer.parse(s)!!

    @Test fun parsesVersions() {
        assertEquals(SemVer(1, 5, 1), v("v1.5.1"))
        assertEquals(SemVer(1, 5, 0), v("1.5"))
        assertEquals(SemVer(2, 0, 0), v("V2"))
        assertEquals(SemVer(1, 2, 0, "beta.1"), v("1.2.0-beta.1"))
        assertEquals(SemVer(1, 2, 3), v(" v1.2.3+build.7 "))
        assertNull(SemVer.parse("latest"))
        assertNull(SemVer.parse("v1.2.3.4"))
        assertNull(SemVer.parse(""))
        assertNull(SemVer.parse(null))
        assertNull(SemVer.parse("v99999999999.0.0"))
    }

    @Test fun comparesSemver() {
        assertTrue(v("1.5.1") > v("1.5"))
        assertTrue(v("1.10.0") > v("1.9.9"))
        assertTrue(v("2.0") > v("1.99.99"))
        assertEquals(0, v("1.5").compareTo(v("v1.5.0")))
        assertTrue(v("1.2.0") > v("1.2.0-rc.1"))
        assertTrue(v("1.2.0-rc.2") > v("1.2.0-rc.1"))
        assertTrue(v("1.2.0-rc.10") > v("1.2.0-rc.2"))
        assertTrue(v("1.2.0-beta") > v("1.2.0-alpha.5"))
        assertTrue(v("1.2.0-alpha.1") > v("1.2.0-alpha"))
        assertTrue(v("1.0.1") > v("1.0.0"))
        assertFalse(v("1.4.9") > v("1.5"))
    }

    private fun json(tag: String, body: String?, vararg assets: Pair<String, String>, draft: Boolean = false, pre: Boolean = false): String {
        val a = org.json.JSONArray()
        assets.forEach { (name, url) -> a.put(org.json.JSONObject().put("name", name).put("browser_download_url", url).put("size", 1234L).put("state", "uploaded")) }
        return org.json.JSONObject().put("tag_name", tag).put("name", "Release $tag").put("draft", draft).put("prerelease", pre)
            .put("body", body ?: org.json.JSONObject.NULL).put("html_url", "https://github.com/x/y/releases/tag/$tag")
            .put("assets", a).toString()
    }

    @Test fun parsesRelease() {
        val r = ReleaseParser.parse(json("v1.6.0", "## Fixes\n- one\nversionCode: 9\n",
            "app-debug.apk" to "https://github.com/x/y/releases/download/v1.6.0/app-debug.apk",
            "App-v1.6.0.apk" to "https://github.com/x/y/releases/download/v1.6.0/App-v1.6.0.apk",
            "notes.txt" to "https://github.com/x/y/releases/download/v1.6.0/notes.txt"))!!
        assertEquals("v1.6.0", r.tag)
        assertEquals(SemVer(1, 6, 0), r.version)
        assertEquals(9L, r.versionCode)
        assertFalse(r.critical)
        assertNull(r.minSupported)
        assertEquals("App-v1.6.0.apk", r.apkName)
        assertEquals("https://github.com/x/y/releases/download/v1.6.0/App-v1.6.0.apk", r.apkUrl)
        assertEquals(1234L, r.apkSize)
        assertEquals("v1.6.0", r.displayTag)
    }

    @Test fun parsesCriticalAndMinSupported() {
        val r = ReleaseParser.parse(json("1.7", "Security fix [critical]\nmin-supported: v1.6.2", "a.apk" to "https://h/a.apk"))!!
        assertTrue(r.critical)
        assertEquals(SemVer(1, 6, 2), r.minSupported)
        assertEquals("v1.7", r.displayTag)
        val r2 = ReleaseParser.parse(json("v1.7.0", "Min-Supported = 1.5.0", "a.apk" to "https://h/a.apk"))!!
        assertEquals(SemVer(1, 5, 0), r2.minSupported)
    }

    @Test fun rejectsBadReleases() {
        assertNull(ReleaseParser.parse("not json"))
        assertNull(ReleaseParser.parse(""))
        assertNull(ReleaseParser.parse("{\"message\":\"API rate limit exceeded\"}"))
        assertNull(ReleaseParser.parse(json("nightly", "x")))
        assertNull(ReleaseParser.parse(json("v2.0.0", "x", draft = true)))
        assertNull(ReleaseParser.parse(json("v2.0.0", "x", pre = true)))
        val noApk = ReleaseParser.parse(json("v2.0.0", null, "src.zip" to "https://h/src.zip"))
        assertNotNull(noApk)
        assertNull(noApk!!.apkUrl)
        assertEquals("", noApk.body)
        val insecure = ReleaseParser.parse(json("v2.0.0", "", "a.apk" to "http://h/a.apk"))!!
        assertNull(insecure.apkUrl)
    }

    @Test fun decidesNewerAndForced() {
        val r = ReleaseParser.parse(json("v1.5.1", "", "a.apk" to "https://h/a.apk"))!!
        assertTrue(UpdatePolicy.isNewer(r, "1.5", 6))
        assertTrue(UpdatePolicy.isNewer(r, "1.5-debug", 6))
        assertFalse(UpdatePolicy.isNewer(r, "1.5.1", 7))
        assertFalse(UpdatePolicy.isNewer(r, "1.6", 8))
        assertFalse(UpdatePolicy.isForced(r, "1.5"))

        val same = ReleaseParser.parse(json("v1.5.1", "versionCode: 8", "a.apk" to "https://h/a.apk"))!!
        assertTrue(UpdatePolicy.isNewer(same, "1.5.1", 7))
        assertFalse(UpdatePolicy.isNewer(same, "1.5.1", 8))

        val crit = ReleaseParser.parse(json("v1.6.0", "[critical]", "a.apk" to "https://h/a.apk"))!!
        assertTrue(UpdatePolicy.isForced(crit, "1.5.1"))
        val min = ReleaseParser.parse(json("v1.6.0", "min-supported: 1.5.1", "a.apk" to "https://h/a.apk"))!!
        assertTrue(UpdatePolicy.isForced(min, "1.5"))
        assertFalse(UpdatePolicy.isForced(min, "1.5.1"))
        assertFalse(UpdatePolicy.isForced(min, "1.5.2"))
    }

    @Test fun versionTwoNamingWorksWithV1Updater() {
        // eveAI version 2 is released as tag "v2" with versionName "2"; v1.1 installs must see it as newer.
        val two = ReleaseParser.parse(json("v2", "", "eveAI-version-2.apk" to "https://h/a.apk"))!!
        assertTrue(UpdatePolicy.isNewer(two, "1.1", 2))
        assertFalse(UpdatePolicy.isNewer(two, "2", 3))
        val next = ReleaseParser.parse(json("v2.1", "", "a.apk" to "https://h/a.apk"))!!
        assertTrue(UpdatePolicy.isNewer(next, "2", 3))
    }

    @Test fun stripsMarkdown() {
        val body = """
            ## What's new
            - **Faster** tabs and [docs](https://example.com)
            * Fixed `crash` on _start_
            versionCode: 12
            min-supported: 1.0.0
            [critical]
            > Note: ~~old~~ new
            ![shot](https://example.com/a.png)
            <!-- hidden -->
            snake_case_name stays
        """.trimIndent()
        val out = ReleaseNotes.plain(body)
        assertEquals(
            "What's new\n• Faster tabs and docs\n• Fixed crash on start\nNote: old new\nshot\n\nsnake_case_name stays",
            out,
        )
    }
}
