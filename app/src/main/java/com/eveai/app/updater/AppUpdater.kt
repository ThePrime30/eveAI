package com.eveai.app.updater

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.eveai.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Checks GitHub Releases for a newer build, downloads its APK, verifies that the APK is signed with the
 * same certificate as the running app and hands it to the system package installer.
 *
 * - Automatic check: on launch, at most once per 24 h, only when a network is available, only if enabled.
 * - Offline, rate limits (HTTP 403/429) and any other error are silent for the automatic check.
 * - No authentication and no third-party services: one unauthenticated GET to api.github.com.
 */
object AppUpdater {
    const val REPO = "llc71/NymAsk"
    const val APP_NAME = "NymAsk"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val FILE_PROVIDER_SUFFIX = ".updates"
    private const val PREFS = "app_updater"
    private const val KEY_AUTO = "auto_check"
    private const val KEY_LAST = "last_check_ms"
    private const val KEY_SKIPPED = "skipped_tag"
    private const val KEY_CACHED = "cached_release"
    private const val INTERVAL_MS = 24L * 60 * 60 * 1000
    private const val MAX_JSON_BYTES = 1L shl 20
    private const val MAX_APK_BYTES = 512L shl 20

    enum class Phase { PROMPT, DOWNLOADING, VERIFYING, READY, NEEDS_PERMISSION, ERROR }

    data class UiState(
        val release: ReleaseInfo,
        val forced: Boolean,
        val phase: Phase = Phase.PROMPT,
        val downloaded: Long = 0,
        val total: Long = -1,
        val error: String? = null,
    ) {
        val progress: Float? get() = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else null
    }

    private sealed interface Fetch {
        data class Ok(val release: ReleaseInfo?) : Fetch
        data object NoReleases : Fetch
        data object RateLimited : Fetch
        data class Failed(val offline: Boolean) : Fetch
    }

    private val _state = MutableStateFlow<UiState?>(null)
    val state: StateFlow<UiState?> = _state.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private var downloadJob: Job? = null
    private var readyFile: File? = null

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoCheckEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_AUTO, true)
    fun setAutoCheckEnabled(ctx: Context, enabled: Boolean) { prefs(ctx).edit().putBoolean(KEY_AUTO, enabled).apply() }

    private val versionName get() = BuildConfig.VERSION_NAME
    private val versionCode get() = BuildConfig.VERSION_CODE.toLong()

    /** Call from the launcher activity's onCreate (first creation only). */
    fun onLaunch(ctx: Context) {
        val p = prefs(ctx)
        if (_state.value == null) scope.launch { runCatching { updatesDir(ctx.applicationContext).listFiles()?.forEach { it.delete() } } }
        // A known forced update keeps blocking on every launch, even between checks and offline.
        ReleaseParser.parse(p.getString(KEY_CACHED, null))?.let { r ->
            if (UpdatePolicy.isNewer(r, versionName, versionCode) && UpdatePolicy.isForced(r, versionName)) show(r, forced = true)
        }
        if (!isAutoCheckEnabled(ctx)) return
        val now = System.currentTimeMillis()
        val last = p.getLong(KEY_LAST, 0L)
        if (last in 1..now && now - last < INTERVAL_MS) return
        if (!isOnline(ctx)) return
        scope.launch {
            val res = fetchLatest()
            if (res is Fetch.Failed && res.offline) return@launch // try again on a later launch
            p.edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
            if (res is Fetch.Ok) handle(ctx, res.release, manual = false)
        }
    }

    /** Settings › About › Check for updates. Gives short feedback with a toast. */
    fun checkNow(ctx: Context) {
        if (_checking.value) return
        if (!isOnline(ctx)) { toast(ctx, "No internet connection"); return }
        _checking.value = true
        scope.launch {
            try {
                when (val res = fetchLatest()) {
                    is Fetch.Ok -> {
                        prefs(ctx).edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
                        if (!handle(ctx, res.release, manual = true)) toast(ctx, "You have the latest: NymAsk version $versionName")
                    }
                    Fetch.NoReleases -> toast(ctx, "You have the latest: NymAsk version $versionName")
                    Fetch.RateLimited -> toast(ctx, "GitHub is busy right now. Try again later.")
                    is Fetch.Failed -> toast(ctx, "Couldn't check for updates")
                }
            } finally { _checking.value = false }
        }
    }

    /** Returns true when an update dialog was shown. */
    private fun handle(ctx: Context, r: ReleaseInfo?, manual: Boolean): Boolean {
        val p = prefs(ctx)
        if (r == null || !UpdatePolicy.isNewer(r, versionName, versionCode)) {
            p.edit().remove(KEY_CACHED).apply()
            return false
        }
        val forced = UpdatePolicy.isForced(r, versionName)
        if (forced) p.edit().putString(KEY_CACHED, r.toCacheJson()).apply() else p.edit().remove(KEY_CACHED).apply()
        if (!forced && !manual && p.getString(KEY_SKIPPED, null) == r.tag) return false
        if (r.apkUrl == null) {
            if (manual) toast(ctx, "NymAsk version ${r.tag.trim().removePrefix("v").removePrefix("V")} is out, but it has no APK yet")
            if (!forced) return manual
        }
        show(r, forced)
        return true
    }

    private fun show(r: ReleaseInfo, forced: Boolean) {
        val cur = _state.value
        if (cur != null && cur.release.tag == r.tag && cur.phase != Phase.PROMPT) return // download in progress
        _state.value = UiState(r, forced)
    }

    fun later() { if (_state.value?.forced != true) { cancelDownload(); _state.value = null } }

    fun skip(ctx: Context) {
        val s = _state.value ?: return
        if (s.forced) return
        prefs(ctx).edit().putString(KEY_SKIPPED, s.release.tag).apply()
        cancelDownload(); _state.value = null
    }

    fun cancelDownload() {
        downloadJob?.cancel(); downloadJob = null
        _state.value?.let { if (it.phase == Phase.DOWNLOADING || it.phase == Phase.VERIFYING) _state.value = it.copy(phase = Phase.PROMPT, downloaded = 0, total = -1) }
    }

    /** "Update now": download (or reuse the verified download) and install. */
    fun updateNow(ctx: Context) {
        val s = _state.value ?: return
        readyFile?.takeIf { it.exists() && (s.phase == Phase.READY || s.phase == Phase.NEEDS_PERMISSION) }?.let { install(ctx, it); return }
        val url = s.release.apkUrl ?: run { _state.value = s.copy(phase = Phase.ERROR, error = "This release has no APK file."); return }
        if (downloadJob?.isActive == true) return
        _state.value = s.copy(phase = Phase.DOWNLOADING, downloaded = 0, total = s.release.apkSize, error = null)
        downloadJob = scope.launch {
            val app = ctx.applicationContext
            val dir = updatesDir(app)
            dir.listFiles()?.forEach { it.delete() }
            val safeTag = s.release.displayTag.replace(Regex("[^0-9A-Za-z._-]"), "_")
            val part = File(dir, "$APP_NAME-$safeTag.apk.part")
            val apk = File(dir, "$APP_NAME-$safeTag.apk")
            try {
                val job = coroutineContext[Job]
                download(url, part, { job?.isActive != false }) { done, total -> _state.value?.let { if (it.phase == Phase.DOWNLOADING) _state.value = it.copy(downloaded = done, total = total) } }
                ensureActive()
                if (!part.renameTo(apk)) throw IOException("Couldn't save the download")
                _state.value = _state.value?.copy(phase = Phase.VERIFYING)
                val problem = verifyApk(app, apk)
                if (problem != null) {
                    apk.delete()
                    _state.value = _state.value?.copy(phase = Phase.ERROR, error = problem)
                    return@launch
                }
                readyFile = apk
                _state.value = _state.value?.copy(phase = Phase.READY)
                withContext(Dispatchers.Main) { install(app, apk) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                part.delete(); throw e
            } catch (e: Exception) {
                part.delete(); apk.delete()
                if (isActive) _state.value = _state.value?.copy(phase = Phase.ERROR, error = "Download failed. Check your connection and try again.")
            }
        }
    }

    /** Call from onResume: continues after the user granted "Install unknown apps". */
    fun onResume(ctx: Context) {
        val s = _state.value ?: return
        val f = readyFile ?: return
        if (s.phase == Phase.NEEDS_PERMISSION && f.exists() && canInstall(ctx)) install(ctx, f)
    }

    private fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    private fun install(ctx: Context, apk: File) {
        val s = _state.value
        if (!canInstall(ctx)) {
            if (s != null) _state.value = s.copy(phase = Phase.NEEDS_PERMISSION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { ctx.startActivity(i) } catch (_: ActivityNotFoundException) {
                    try { ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
                }
            }
            return
        }
        if (s != null) _state.value = s.copy(phase = Phase.READY)
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(ctx, ctx.packageName + FILE_PROVIDER_SUFFIX, apk)
        } else Uri.fromFile(apk) // Android 6: the installer reads app-specific external storage directly
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (_: Exception) {
            _state.value = _state.value?.copy(phase = Phase.ERROR, error = "No app on this device can install the update.")
        }
    }

    /** Below Android 7 the installer needs a file:// path it can read, so use app-specific external storage there. */
    private fun updatesDir(ctx: Context): File {
        val base = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) ctx.getExternalFilesDir(null) ?: ctx.filesDir else ctx.filesDir
        return File(base, "updates").apply { mkdirs() }
    }

    // ---- network ----

    fun isOnline(ctx: Context): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return try {
            val n = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(n) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: SecurityException) { true }
    }

    private fun fetchLatest(): Fetch {
        var c: HttpURLConnection? = null
        return try {
            c = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "$APP_NAME/$versionName (Android updater)")
            }
            when (val code = c.responseCode) {
                200 -> {
                    val bytes = c.inputStream.use { it.readBounded(MAX_JSON_BYTES) }
                    Fetch.Ok(ReleaseParser.parse(String(bytes, Charsets.UTF_8)))
                }
                404 -> Fetch.NoReleases
                403, 429 -> Fetch.RateLimited
                else -> Fetch.Failed(offline = code <= 0)
            }
        } catch (_: IOException) {
            Fetch.Failed(offline = true)
        } catch (_: Exception) {
            Fetch.Failed(offline = false)
        } finally { c?.disconnect() }
    }

    private fun download(url: String, out: File, active: () -> Boolean, onProgress: (Long, Long) -> Unit) {
        var c: HttpURLConnection? = null
        try {
            c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000; readTimeout = 30_000
                instanceFollowRedirects = true // github.com -> objects.githubusercontent.com (https -> https)
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "$APP_NAME/$versionName (Android updater)")
            }
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            if (c.url?.protocol != "https") throw IOException("Insecure redirect")
            val total = c.contentLength.toLong().takeIf { it > 0 } ?: -1L
            if (total > MAX_APK_BYTES) throw IOException("Too large")
            var done = 0L
            var lastReport = 0L
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (!active()) throw IOException("Cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        done += n
                        if (done > MAX_APK_BYTES) throw IOException("Too large")
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 150) { lastReport = now; onProgress(done, total) }
                    }
                }
            }
            if (total > 0 && done != total) throw IOException("Incomplete download")
            onProgress(done, if (total > 0) total else done)
        } finally { c?.disconnect() }
    }

    private fun java.io.InputStream.readBounded(max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf); if (n < 0) break
            total += n; if (total > max) throw IOException("Response too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    // ---- signature check ----

    /** Returns null when the APK may be installed, otherwise a user-facing reason. */
    fun verifyApk(ctx: Context, apk: File): String? {
        val pm = ctx.packageManager
        val archive = packageInfo(pm, apk.path, null)
            ?: return "The downloaded file is not a valid APK. Update refused."
        if (archive.packageName != ctx.packageName) return "The downloaded APK is for a different app. Update refused."
        val newCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archive.longVersionCode else archive.versionCodeCompat()
        if (newCode <= versionCode) return "The downloaded APK is not newer than the installed version."
        val own = packageInfo(pm, null, ctx.packageName) ?: return "Couldn't read this app's signature. Update refused."
        val ownSigners = currentSigners(own)
        val newSigners = currentSigners(archive)
        if (ownSigners.isEmpty() || newSigners.isEmpty()) return "The downloaded APK is not signed. Update refused."
        val rotatedFromOurs = signerHistory(archive).containsAll(ownSigners)
        if (newSigners != ownSigners && !rotatedFromOurs) {
            return "The downloaded APK is not signed by the $APP_NAME developer. Update refused."
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.versionCodeCompat(): Long = versionCode.toLong()

    @Suppress("DEPRECATION")
    @SuppressLint("PackageManagerGetSignatures") // the result is compared as a whole set, not trusted by itself
    private fun packageInfo(pm: PackageManager, archivePath: String?, pkg: String?): PackageInfo? {
        fun get(flags: Int): PackageInfo? = try {
            if (archivePath != null) pm.getPackageArchiveInfo(archivePath, flags) else pm.getPackageInfo(pkg!!, flags)
        } catch (_: Exception) { null }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pi = get(PackageManager.GET_SIGNING_CERTIFICATES)
            if (pi?.signingInfo != null) return pi
        }
        // Old Android, or a platform that leaves signingInfo empty for archives.
        return get(PackageManager.GET_SIGNATURES)
    }

    @Suppress("DEPRECATION")
    private fun currentSigners(pi: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = pi.signingInfo
            if (si != null) {
                val sigs: Array<Signature>? = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory?.takeLast(1)?.toTypedArray()
                if (sigs != null && sigs.isNotEmpty()) return sigs.map { sha256(it) }.toSet()
            }
        }
        return pi.signatures.orEmpty().map { sha256(it) }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun signerHistory(pi: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = pi.signingInfo
            if (si != null && !si.hasMultipleSigners()) return si.signingCertificateHistory.orEmpty().map { sha256(it) }.toSet()
        }
        return currentSigners(pi)
    }

    private fun sha256(s: Signature): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun toast(ctx: Context, msg: String) {
        val app = ctx.applicationContext
        main.post { Toast.makeText(app, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun ReleaseInfo.toCacheJson(): String = org.json.JSONObject().apply {
        put("tag_name", tag); put("name", name ?: ""); put("body", body); put("html_url", htmlUrl ?: "")
        if (apkUrl != null) put("assets", org.json.JSONArray().put(org.json.JSONObject()
            .put("name", apkName ?: "$APP_NAME.apk").put("browser_download_url", apkUrl).put("size", apkSize)))
    }.toString()
}
