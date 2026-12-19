package com.frypan.app.data.repository

import com.frypan.app.data.model.FreepiModelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class FreepiDeviceCode(
    val sessionId: String,
    val userCode: String,
    val verificationUri: String,
    val pollSecret: String = "",
    val intervalSeconds: Int = 5
)

data class FreepiAuthResult(
    val token: String,
    val label: String
)

/**
 * Integrates directly with Freepi (https://freepi.ai/models · https://api.freepi.ai),
 * matching the exact official free-pi-cli@0.6.41 auth-flow.ts protocol.
 */
class FreepiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /**
     * Requests a GitHub device code from Freepi matching auth-flow.ts (`{ poll_secret: true }`).
     */
    suspend fun startGithubDeviceLogin(): FreepiDeviceCode = withContext(Dispatchers.IO) {
        val body = JSONObject().put("poll_secret", true).toString()
        val req = Request.Builder()
            .url("$BASE_URL/auth/github/device")
            .header("Content-Type", "application/json")
            .header("x-client-version", CLI_VERSION)
            .post(body.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Freepi device sign-in returned HTTP ${resp.code}: ${raw.take(200)}")
            }
            val obj = JSONObject(raw)
            val sessionId = obj.optString("session_id")
                .ifBlank { obj.optString("device_code") }
                .ifBlank { obj.optString("deviceCode") }
            val userCode = obj.optString("user_code")
                .ifBlank { obj.optString("userCode") }
            val pollSecret = obj.optString("poll_secret")
            val verifyUri = obj.optString("verification_uri")
                .ifBlank { obj.optString("verificationUri") }
                .ifBlank { "https://github.com/login/device" }
            val interval = obj.optInt("interval", 5).coerceIn(3, 15)
            if (sessionId.isBlank() || userCode.isBlank()) {
                throw IllegalStateException("Unexpected Freepi reply: ${raw.take(180)}")
            }
            FreepiDeviceCode(
                sessionId = sessionId,
                userCode = userCode,
                verificationUri = verifyUri,
                pollSecret = pollSecret,
                intervalSeconds = interval
            )
        }
    }

    /**
     * Polls Freepi `/auth/token` matching auth-flow.ts (`session_id` + optional `poll_secret`).
     * Returns null when authorization is still pending.
     */
    suspend fun pollDeviceToken(device: FreepiDeviceCode): FreepiAuthResult? = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("session_id", device.sessionId)
            .put("timezone", java.util.TimeZone.getDefault().id)
            .put("locale", java.util.Locale.getDefault().toLanguageTag())
            .apply {
                if (device.pollSecret.isNotBlank()) put("poll_secret", device.pollSecret)
            }
        val req = Request.Builder()
            .url("$BASE_URL/auth/token")
            .header("Content-Type", "application/json")
            .header("x-client-version", CLI_VERSION)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 400 || resp.code == 428 || raw.contains("pending", true) || raw.contains("authorization_pending", true)) {
                return@withContext null
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("Freepi token poll HTTP ${resp.code}: ${raw.take(180)}")
            }
            val obj = JSONObject(raw)
            val status = obj.optString("status")
            if (status.equals("pending", ignoreCase = true)) return@withContext null
            val token = obj.optString("token")
                .ifBlank { obj.optString("access_token") }
                .ifBlank { obj.optString("jwt") }
            if (token.isBlank()) return@withContext null
            FreepiAuthResult(token = token, label = "Freepi GitHub Session")
        }
    }

    /**
     * Starts a zero-signup guest session matching auth-flow.ts (`consent_version` + `timezone` + `locale`).
     */
    suspend fun startGuestTrial(): FreepiAuthResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("consent_version", "2026-08-01")
            .put("timezone", java.util.TimeZone.getDefault().id)
            .put("locale", java.util.Locale.getDefault().toLanguageTag())
            .toString()
        val req = Request.Builder()
            .url("$BASE_URL/auth/guest")
            .header("Content-Type", "application/json")
            .header("x-client-version", CLI_VERSION)
            .post(body.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching { JSONObject(raw).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException(
                    msg.ifBlank { "Freepi guest trial unavailable (HTTP ${resp.code}) — tap GitHub Login or use your own API key in Settings." }
                )
            }
            val obj = JSONObject(raw)
            val token = obj.optString("token")
                .ifBlank { obj.optString("access_token") }
                .ifBlank { obj.optString("jwt") }
            if (token.isBlank()) {
                throw IllegalStateException("Freepi did not return a guest token — please use GitHub Login.")
            }
            FreepiAuthResult(token = token, label = "Freepi Guest Trial")
        }
    }

    companion object {
        const val BASE_URL = "https://api.freepi.ai"
        const val MODELS_PAGE_URL = "https://freepi.ai/models"
        const val CLI_VERSION = "0.6.41"
        const val CLI_INSTALL_CMD = "npx -y free-pi-cli@latest"

        /**
         * Verified live catalog from https://freepi.ai/models (December 2026).
         * Clearly distinguishes Free Unlimited, Free Daily, Premium Credits, and Defense/Security models.
         */
        val CATALOG: List<FreepiModelInfo> = listOf(
            // Free, no daily limit
            FreepiModelInfo("deepseek-v4.1-flash", "DeepSeek V4.1 Flash 1214", "DeepSeek", "free_unlimited", "1.05M ctx", "Vision · Reasoning · Tools", "FREE ∞"),
            FreepiModelInfo("particle", "Particle-1", "Freepi", "free_unlimited", "850K ctx", "Default · Fast Coding", "FREE ∞"),
            FreepiModelInfo("glm-5.3-flash", "GLM 5.3 Flash", "Z.ai", "free_unlimited", "1.05M ctx", "Vision · Reasoning · Tools", "FREE ∞"),

            // Free in daily allowance
            FreepiModelInfo("gpt-oss-20b", "GPT-OSS 20B", "OpenAI", "free_daily", "131K ctx", "Reasoning · Tools", "FREE ~0.2x"),
            FreepiModelInfo("hy4-flash", "Hy4 Flash", "Tencent", "free_daily", "1.05M ctx", "Vision · Reasoning · Tools", "FREE ~0.2x"),
            FreepiModelInfo("ling-3.0-flash", "Ling 3.0 Flash", "inclusionAI", "free_daily", "262K ctx", "Reasoning · Tools", "FREE ~0.1x"),
            FreepiModelInfo("ling-3.1-flash", "Ling 3.1 Flash", "inclusionAI", "free_daily", "1.05M ctx", "Reasoning · Tools", "FREE ~0.3x"),
            FreepiModelInfo("qwen3.7-flash", "Qwen 3.7 Flash", "Qwen", "free_daily", "1M ctx", "Vision · Reasoning · Tools", "FREE ~0.7x"),
            FreepiModelInfo("solar-mini-4", "Solar Mini 4", "Upstage", "free_daily", "524K ctx", "Fast Reasoning", "FREE ~0.3x"),

            // Premium credits
            FreepiModelInfo("gpt-6.3-astra", "GPT-6.3 Astra", "OpenAI", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 61", "Credits ~51x"),
            FreepiModelInfo("gpt-6.2-astra", "GPT-6.2 Astra", "OpenAI", "credits", "1.05M ctx", "Vision · Reasoning · Tools", "Credits ~51x"),
            FreepiModelInfo("gemini-4-neon", "Gemini 4 Neon", "Google", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 59", "Credits ~19x"),
            FreepiModelInfo("gemini-4-carbon", "Gemini 4 Carbon", "Google", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 55", "Credits ~13x"),
            FreepiModelInfo("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Google", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 50", "Credits ~9.6x"),
            FreepiModelInfo("kimi-k3.1-pro", "Kimi K3.1 Pro", "MoonshotAI", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 43", "Credits ~15x"),
            FreepiModelInfo("deepseek-v4-pro", "DeepSeek V4 Pro", "DeepSeek", "credits", "1.05M ctx", "Reasoning · Tools", "Credits ~5.9x"),
            FreepiModelInfo("glm-5.4", "GLM 5.4", "Z.ai", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 37", "Credits ~9.2x"),
            FreepiModelInfo("amazon-ergo-1.0", "Amazon Ergo", "Amazon", "credits", "1.05M ctx", "Reasoning · Tools · IQ 35", "Credits ~4.3x"),
            FreepiModelInfo("deepseek-v4.1-flash-1017-ultrafast", "DeepSeek V4.1 Flash 600tps", "DeepSeek", "credits", "200K ctx", "Ultrafast", "Credits ~2.2x"),
            FreepiModelInfo("mistral-5-flash", "Mistral 5 Flash", "Mistral", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 37", "Credits ~0.5x"),
            FreepiModelInfo("mistral-5-nano", "Mistral 5 Nano", "Mistral", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 33", "Credits ~0.2x"),
            FreepiModelInfo("qwen4-35b-a3b", "Qwen 4 35B A3B", "Qwen", "credits", "1.05M ctx", "Vision · Reasoning · Tools · IQ 24", "Credits ~0.3x"),
            FreepiModelInfo("mimo-v2.6-flash", "MiMo V2.6 Flash", "Xiaomi", "credits", "1.05M ctx", "Vision · Reasoning · Tools", "Credits ~0.6x"),
            FreepiModelInfo("solar-pro-4", "Solar Pro 4", "Upstage", "credits", "524K ctx", "Reasoning · Tools", "Credits ~0.9x"),

            // Defense / security-audit models (authorized security work, Freepi credits)
            FreepiModelInfo("abliterated-large-flash", "Abliterated Large Flash", "Defense", "defense", "Security Audit", "Authorized defense work", "Defense ~24x"),
            FreepiModelInfo("abliterated-large-v2", "Abliterated Large V2", "Defense", "defense", "Security Audit", "Authorized defense work", "Defense ~73x"),
            FreepiModelInfo("deepseek-v4.1-flash-abliterated", "DeepSeek V4.1 Flash Abliterated", "Defense", "defense", "Security Audit", "Authorized defense work", "Defense ~24x"),
            FreepiModelInfo("gemma-4-uncensored", "Gemma 4 Uncensored", "Defense", "defense", "Security Audit", "Authorized defense work", "Defense ~24x"),
            FreepiModelInfo("glm-4.7-flash-heretic", "GLM 4.7 Flash Heretic", "Defense", "defense", "Security Audit", "Authorized defense work", "Defense ~24x"),
            FreepiModelInfo("qwen3.6-plus-uncensored", "Qwen 3.6 Plus Uncensored", "Defense", "defense", "Security Audit", "Authorized defense work", "Defense ~24x"),
            FreepiModelInfo("uncensored-1.2", "Uncensored 1.2", "Defense", "defense", "Security Audit", "Authorized defense work", "Defense ~24x")
        )
    }
}
