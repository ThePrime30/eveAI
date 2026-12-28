package com.eveai.app.updater

import org.json.JSONObject

/**
 * Semantic version `major.minor.patch[-prerelease][+build]`, with an optional leading `v`.
 * Missing parts count as 0, so `1.5` == `1.5.0`. A release sorts above its pre-releases.
 */
data class SemVer(val major: Int, val minor: Int, val patch: Int, val pre: String? = null) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        compareValues(major, other.major).let { if (it != 0) return it }
        compareValues(minor, other.minor).let { if (it != 0) return it }
        compareValues(patch, other.patch).let { if (it != 0) return it }
        return when {
            pre == other.pre -> 0
            pre == null -> 1
            other.pre == null -> -1
            else -> comparePre(pre, other.pre)
        }
    }

    override fun toString(): String = "$major.$minor.$patch" + (pre?.let { "-$it" } ?: "")

    companion object {
        private val RX = Regex("""^[vV]?(\d{1,9})(?:\.(\d{1,9}))?(?:\.(\d{1,9}))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""")

        /** Parses `v1.2.3`, `1.2`, `1.2.3-beta.1`; returns null for anything else. */
        fun parse(s: String?): SemVer? {
            val m = RX.matchEntire(s?.trim() ?: return null) ?: return null
            val g = m.groupValues
            return SemVer(
                g[1].toInt(),
                g[2].ifEmpty { "0" }.toInt(),
                g[3].ifEmpty { "0" }.toInt(),
                g[4].ifEmpty { null },
            )
        }

        private fun comparePre(a: String, b: String): Int {
            val pa = a.split('.'); val pb = b.split('.')
            for (i in 0 until minOf(pa.size, pb.size)) {
                val x = pa[i]; val y = pb[i]
                val nx = x.toLongOrNull(); val ny = y.toLongOrNull()
                val c = when {
                    nx != null && ny != null -> nx.compareTo(ny)
                    nx != null -> -1 // numeric identifiers sort below alphanumeric ones
                    ny != null -> 1
                    else -> x.compareTo(y)
                }
                if (c != 0) return c
            }
            return pa.size.compareTo(pb.size)
        }
    }
}

/** What the app needs from GitHub's `releases/latest` answer. */
data class ReleaseInfo(
    val tag: String,
    val version: SemVer,
    val name: String?,
    val body: String,
    /** From an optional `versionCode: N` line in the release body. */
    val versionCode: Long?,
    /** The body contains `[critical]`. */
    val critical: Boolean,
    /** From an optional `min-supported: X.Y.Z` line in the release body. */
    val minSupported: SemVer?,
    val apkUrl: String?,
    val apkName: String?,
    val apkSize: Long,
    val htmlUrl: String?,
) {
    /** Tag shown to the user, always with a leading `v`. */
    val displayTag: String get() = "v" + tag.trim().removePrefix("v").removePrefix("V")
}

object ReleaseParser {
    private val VERSION_CODE = Regex("""(?im)^[\s>*_-]*version[\s_-]?code\s*[:=]\s*(\d{1,18})\b""")
    private val MIN_SUPPORTED = Regex("""(?i)min(?:imum)?[\s_-]?supported(?:[\s_-]?version)?\s*[:=]\s*`?([vV]?\d+(?:\.\d+){0,2})""")
    private val CRITICAL = Regex("""(?i)\[critical]""")

    /** Parses a GitHub release JSON object. Returns null for drafts, pre-releases or a tag that is not a version. */
    fun parse(json: String?): ReleaseInfo? {
        if (json.isNullOrBlank()) return null
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        return parse(o)
    }

    fun parse(o: JSONObject): ReleaseInfo? {
        if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) return null
        val tag = o.str("tag_name") ?: return null
        val version = SemVer.parse(tag) ?: return null
        val body = o.str("body").orEmpty()
        val assets = o.optJSONArray("assets")
        var apk: JSONObject? = null
        if (assets != null) {
            val apks = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
                .filter { a ->
                    val n = a.str("name").orEmpty().lowercase()
                    n.endsWith(".apk") && a.str("browser_download_url")?.startsWith("https://") == true &&
                        (a.str("state") ?: "uploaded") == "uploaded"
                }
            apk = apks.firstOrNull { !it.str("name").orEmpty().lowercase().contains("debug") } ?: apks.firstOrNull()
        }
        return ReleaseInfo(
            tag = tag,
            version = version,
            name = o.str("name"),
            body = body,
            versionCode = VERSION_CODE.find(body)?.groupValues?.get(1)?.toLongOrNull(),
            critical = CRITICAL.containsMatchIn(body),
            minSupported = MIN_SUPPORTED.find(body)?.groupValues?.get(1)?.let { SemVer.parse(it) },
            apkUrl = apk?.str("browser_download_url"),
            apkName = apk?.str("name"),
            apkSize = apk?.optLong("size", -1L) ?: -1L,
            htmlUrl = o.str("html_url"),
        )
    }

    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) optString(k, "").ifEmpty { null } else null
}

object UpdatePolicy {
    /** Debug builds add a "-debug" suffix to versionName; it is not part of the release version. */
    fun currentVersion(versionName: String): SemVer? = SemVer.parse(versionName.removeSuffix("-debug"))

    /** True when the release is newer than the running app (semver first, then the optional versionCode). */
    fun isNewer(r: ReleaseInfo, versionName: String, versionCode: Long): Boolean {
        val cur = currentVersion(versionName) ?: return false
        val c = r.version.compareTo(cur)
        if (c != 0) return c > 0
        return r.versionCode != null && r.versionCode > versionCode
    }

    /** Forced update: the release is marked [critical], or the app is below `min-supported`. */
    fun isForced(r: ReleaseInfo, versionName: String): Boolean {
        val cur = currentVersion(versionName) ?: return r.critical
        return r.critical || (r.minSupported != null && cur < r.minSupported)
    }
}

/** Turns a GitHub release body into plain text for the dialog (markdown stripped, control lines removed). */
object ReleaseNotes {
    private val CONTROL = Regex("""(?i)^[\s>*_-]*(version[\s_-]?code\s*[:=].*|min(?:imum)?[\s_-]?supported(?:[\s_-]?version)?\s*[:=].*|\[critical]\s*)$""")

    fun plain(body: String): String {
        val text = body.replace("\r\n", "\n").replace(Regex("(?s)<!--.*?-->"), "")
        val out = ArrayList<String>()
        for (raw in text.lines()) {
            var l = raw.trimEnd()
            if (CONTROL.matches(l.trim())) continue
            if (l.trimStart().startsWith("```")) continue
            l = l.replace(Regex("""(?i)\[critical]"""), "")
            if (Regex("""^\s*([-*_])(\s*\1){2,}\s*$""").matches(l)) { out += ""; continue } // horizontal rule
            l = l.replace(Regex("""^\s{0,3}#{1,6}\s+"""), "")
                .replace(Regex("""\s+#+\s*$"""), "")
                .replace(Regex("""^(\s*)>\s?"""), "$1")
                .replace(Regex("""^(\s*)[-*+]\s+\[[ xX]]\s+"""), "$1• ")
                .replace(Regex("""^(\s*)[-*+]\s+"""), "$1• ")
                .replace(Regex("""!\[([^\]]*)]\([^)]*\)"""), "$1")
                .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
                .replace(Regex("""<(https?://[^>]+)>"""), "$1")
                .replace(Regex("""(\*\*|__)(.+?)\1"""), "$2")
                .replace(Regex("""(?<![\w*])\*(?!\s)([^*\n]+?)(?<!\s)\*(?![\w*])"""), "$1")
                .replace(Regex("""(?<![\w_])_(?!\s)([^_\n]+?)(?<!\s)_(?![\w_])"""), "$1")
                .replace(Regex("""~~(.+?)~~"""), "$1")
                .replace(Regex("""`([^`]+)`"""), "$1")
                .replace(Regex("""<[^>]+>"""), "")
            out += l
        }
        return out.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
