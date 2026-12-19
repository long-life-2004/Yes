package com.frypan.app.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.frypan.app.data.model.ApiKeyEntry
import com.frypan.app.data.model.SelectedModelRef
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SecurePreferences(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "frypan_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("frypan_prefs_fallback", Context.MODE_PRIVATE)
    }

    fun getApiKeys(): List<ApiKeyEntry> {
        val raw = prefs.getString(KEY_API_KEYS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<ApiKeyEntry>>(raw) }.getOrDefault(emptyList())
    }

    fun saveApiKeys(keys: List<ApiKeyEntry>) {
        prefs.edit().putString(KEY_API_KEYS, json.encodeToString(keys)).apply()
    }

    fun getSystemPrompt(): String = prefs.getString(KEY_SYSTEM_PROMPT, DEFAULT_SYSTEM_PROMPT) ?: DEFAULT_SYSTEM_PROMPT

    fun saveSystemPrompt(text: String) {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val bounded = if (words.size > MAX_SYSTEM_PROMPT_WORDS) {
            words.take(MAX_SYSTEM_PROMPT_WORDS).joinToString(" ")
        } else {
            text
        }
        prefs.edit().putString(KEY_SYSTEM_PROMPT, bounded).apply()
    }

    fun getSelectedModel(): SelectedModelRef {
        val raw = prefs.getString(KEY_SELECTED_MODEL, null) ?: return SelectedModelRef()
        return runCatching { json.decodeFromString<SelectedModelRef>(raw) }.getOrDefault(SelectedModelRef())
    }

    fun saveSelectedModel(ref: SelectedModelRef) {
        prefs.edit().putString(KEY_SELECTED_MODEL, json.encodeToString(ref)).apply()
    }

    fun getBackendUrl(): String = prefs.getString(KEY_BACKEND_URL, "") ?: ""
    fun saveBackendUrl(url: String) = prefs.edit().putString(KEY_BACKEND_URL, url.trim()).apply()

    fun getLocalInferenceUrl(): String = prefs.getString(KEY_LOCAL_INFERENCE_URL, "http://127.0.0.1:8080/v1/chat/completions")
        ?: "http://127.0.0.1:8080/v1/chat/completions"
    fun saveLocalInferenceUrl(url: String) = prefs.edit().putString(KEY_LOCAL_INFERENCE_URL, url.trim()).apply()

    fun getGithubToken(): String = prefs.getString(KEY_GITHUB_TOKEN, "") ?: ""
    fun saveGithubToken(token: String) = prefs.edit().putString(KEY_GITHUB_TOKEN, token.trim()).apply()

    fun getGithubRepo(): String = prefs.getString(KEY_GITHUB_REPO, "") ?: ""
    fun saveGithubRepo(repo: String) = prefs.edit().putString(KEY_GITHUB_REPO, repo.trim()).apply()

    fun getGithubAutoBuildApk(): Boolean = prefs.getBoolean(KEY_GITHUB_AUTO_APK, true)
    fun saveGithubAutoBuildApk(enabled: Boolean) = prefs.edit().putBoolean(KEY_GITHUB_AUTO_APK, enabled).apply()

    fun getFreepiToken(): String = prefs.getString(KEY_FREEPI_TOKEN, "") ?: ""
    fun saveFreepiToken(token: String) = prefs.edit().putString(KEY_FREEPI_TOKEN, token.trim()).apply()

    fun getFreepiModel(): String = prefs.getString(KEY_FREEPI_MODEL, "deepseek-v4.1-flash") ?: "deepseek-v4.1-flash"
    fun saveFreepiModel(modelId: String) = prefs.edit().putString(KEY_FREEPI_MODEL, modelId.trim()).apply()

    fun getStructuredJsonMode(): Boolean = prefs.getBoolean(KEY_JSON_MODE, false)
    fun saveStructuredJsonMode(enabled: Boolean) = prefs.edit().putBoolean(KEY_JSON_MODE, enabled).apply()

    fun getReasoningMode(): Boolean = prefs.getBoolean(KEY_REASONING_MODE, true)
    fun saveReasoningMode(enabled: Boolean) = prefs.edit().putBoolean(KEY_REASONING_MODE, enabled).apply()

    fun getTemperature(): Float = prefs.getFloat(KEY_TEMPERATURE, 0.35f)
    fun saveTemperature(value: Float) = prefs.edit().putFloat(KEY_TEMPERATURE, value.coerceIn(0f, 1.5f)).apply()

    companion object {
        const val MAX_SYSTEM_PROMPT_WORDS = 10000
        private const val KEY_API_KEYS = "api_keys"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_SELECTED_MODEL = "selected_model"
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_LOCAL_INFERENCE_URL = "local_inference_url"
        private const val KEY_GITHUB_TOKEN = "github_token"
        private const val KEY_GITHUB_REPO = "github_repo"
        private const val KEY_GITHUB_AUTO_APK = "github_auto_apk"
        private const val KEY_FREEPI_TOKEN = "freepi_token"
        private const val KEY_FREEPI_MODEL = "freepi_model"
        private const val KEY_JSON_MODE = "json_mode"
        private const val KEY_REASONING_MODE = "reasoning_mode"
        private const val KEY_TEMPERATURE = "temperature"

        const val DEFAULT_SYSTEM_PROMPT =
            "You are Fry Pan, an expert full-stack AI App & Game Builder, Coding Playground assistant, and software architect. " +
                "Understand logic, physics, architecture, UI/UX, and security deeply even from concise prompts. " +
                "Always organize generated code into clean folders (frontend, api, backend, database, assets/icon). " +
                "Prefer local on-device storage unless cloud DB or hosting is genuinely required. " +
                "Generate clean, crisp 1:1 SVG app icons matching the user's app or instructions."
    }
}
