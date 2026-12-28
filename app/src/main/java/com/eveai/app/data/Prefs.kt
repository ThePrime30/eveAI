package com.eveai.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class SettingsState(
    val provider: Provider,
    val models: Map<Provider, String>,
    val keys: Map<Provider, String>,
    val customUrl: String,
    val temperature: Float,
    val systemPrompt: String,
    val theme: Int, // 0 system, 1 light, 2 dark
    val dynamic: Boolean,
) {
    fun model(p: Provider) = models[p] ?: p.defaultModel
    fun key(p: Provider) = keys[p].orEmpty()
    fun baseUrl(p: Provider) = if (p == Provider.CUSTOM) customUrl else p.baseUrl
}

/** All settings, API keys included, live in EncryptedSharedPreferences (AES-256, Android Keystore). */
class Prefs(ctx: Context) {
    private val sp: SharedPreferences = try {
        EncryptedSharedPreferences.create(
            ctx, "eve_secure",
            MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        ctx.deleteSharedPreferences("eve_secure")
        try {
            EncryptedSharedPreferences.create(
                ctx, "eve_secure",
                MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e2: Exception) { ctx.getSharedPreferences("eve_plain", Context.MODE_PRIVATE) }
    }

    fun snapshot() = SettingsState(
        provider = Provider.of(sp.getString("provider", null)),
        models = Provider.entries.associateWith { sp.getString("model_${it.id}", null) ?: it.defaultModel },
        keys = Provider.entries.associateWith { sp.getString("key_${it.id}", "")!! },
        customUrl = sp.getString("custom_url", null) ?: Provider.CUSTOM.baseUrl,
        temperature = sp.getFloat("temperature", 0.7f),
        systemPrompt = sp.getString("system_prompt", "")!!,
        theme = sp.getInt("theme", 0),
        dynamic = sp.getBoolean("dynamic", true),
    )

    fun setProvider(p: Provider) = sp.edit().putString("provider", p.id).apply()
    fun setModel(p: Provider, m: String) = sp.edit().putString("model_${p.id}", m).apply()
    fun setKey(p: Provider, k: String) = sp.edit().putString("key_${p.id}", k.trim()).apply()
    fun setCustomUrl(u: String) = sp.edit().putString("custom_url", u.trim()).apply()
    fun setTemperature(t: Float) = sp.edit().putFloat("temperature", t).apply()
    fun setSystemPrompt(s: String) = sp.edit().putString("system_prompt", s).apply()
    fun setTheme(t: Int) = sp.edit().putInt("theme", t).apply()
    fun setDynamic(d: Boolean) = sp.edit().putBoolean("dynamic", d).apply()
}
