package com.eveai.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

data class SettingsState(
    val model: String,
    val web: Boolean,
    /** 0 follow my writing, 1 English, 2 Bangla. */
    val answerLang: Int,
    val theme: Int, // 0 system, 1 light, 2 dark
    val dynamic: Boolean,
    val privacyAccepted: Boolean,
    val deviceId: String,
)

/**
 * App settings. eveAI version 2 holds no API keys: on first start it deletes the provider keys, provider
 * choices and custom server address that eveAI 1.x stored here.
 */
class Prefs(ctx: Context) {
    private val sp: SharedPreferences = open(ctx)

    init { dropLegacy() }

    private fun open(ctx: Context): SharedPreferences {
        fun create() = EncryptedSharedPreferences.create(
            ctx, "eve_secure",
            MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        return try { create() } catch (e: Exception) {
            ctx.deleteSharedPreferences("eve_secure")
            try { create() } catch (e2: Exception) { ctx.getSharedPreferences("eve_plain", Context.MODE_PRIVATE) }
        }
    }

    private fun dropLegacy() {
        if (sp.getInt("schema", 1) >= 2) return
        val e = sp.edit()
        sp.all.keys.filter { isLegacyKey(it) }.forEach { e.remove(it) }
        e.putInt("schema", 2).apply()
    }

    fun snapshot() = SettingsState(
        model = sp.getString("eve_model", null) ?: "auto",
        web = sp.getBoolean("web", true),
        answerLang = sp.getInt("answer_lang", 0),
        theme = sp.getInt("theme", 0),
        dynamic = sp.getBoolean("dynamic", true),
        privacyAccepted = sp.getBoolean("privacy_v2", false),
        deviceId = deviceId(),
    )

    /** A random install ID the server uses only for rate limiting. It is not linked to the person or the phone. */
    @Synchronized
    private fun deviceId(): String = sp.getString("device_id", null) ?: UUID.randomUUID().toString().also {
        sp.edit().putString("device_id", it).apply()
    }

    fun setModel(m: String) = sp.edit().putString("eve_model", m).apply()
    fun setWeb(w: Boolean) = sp.edit().putBoolean("web", w).apply()
    fun setAnswerLang(l: Int) = sp.edit().putInt("answer_lang", l).apply()
    fun setTheme(t: Int) = sp.edit().putInt("theme", t).apply()
    fun setDynamic(d: Boolean) = sp.edit().putBoolean("dynamic", d).apply()
    fun setPrivacyAccepted() = sp.edit().putBoolean("privacy_v2", true).apply()

    companion object {
        /** Settings from eveAI 1.x that version 2 no longer uses; `key_*` were the user's provider API keys. */
        fun isLegacyKey(k: String) = k.startsWith("key_") || k.startsWith("model_") ||
            k in setOf("provider", "custom_url", "temperature", "system_prompt")
    }
}
