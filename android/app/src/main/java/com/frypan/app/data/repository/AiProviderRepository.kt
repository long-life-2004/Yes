package com.frypan.app.data.repository

import com.frypan.app.data.model.ApiKeyEntry
import com.frypan.app.data.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class DetectionResult(
    val provider: ProviderType,
    val confidence: String,
    val reason: String
)

data class LiveModelFetchResult(
    val models: List<String>,
    val recommendedModel: String,
    val message: String
)

data class AiResponse(
    val text: String,
    val modelLabel: String,
    val contributors: List<String> = emptyList(),
    val errors: List<String> = emptyList()
)

class AiProviderRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun detectProvider(rawKey: String): DetectionResult {
        val key = rawKey.trim()
        return when {
            key.isEmpty() -> DetectionResult(ProviderType.OPENAI, "low", "Paste an API key to auto-detect platform & fetch live models")
            key.startsWith("AIza") -> DetectionResult(ProviderType.GEMINI, "high", "Detected Google Gemini key (AIza...)")
            key.startsWith("sk-or-v1-") || key.startsWith("sk-or-") -> DetectionResult(ProviderType.OPENROUTER, "high", "Detected OpenRouter key (sk-or-...)")
            key.startsWith("sk-ant-") -> DetectionResult(ProviderType.CLAUDE, "high", "Detected Anthropic Claude key (sk-ant-...)")
            key.startsWith("xai-") -> DetectionResult(ProviderType.GROK, "high", "Detected Grok / xAI key (xai-...)")
            key.startsWith("sk-proj-") || key.startsWith("sk-svcacct-") -> DetectionResult(ProviderType.OPENAI, "high", "Detected OpenAI ChatGPT key")
            key.startsWith("sk-") && key.length == 35 -> DetectionResult(ProviderType.DEEPSEEK, "medium", "Matches DeepSeek key pattern")
            key.startsWith("sk-") && key.length in 48..56 -> DetectionResult(ProviderType.OPENAI, "medium", "Matches OpenAI/ChatGPT key pattern")
            key.startsWith("sk-") -> DetectionResult(ProviderType.QWEN, "low", "sk- key detected (select company above if needed)")
            else -> DetectionResult(ProviderType.CUSTOM, "low", "Custom key — select company above or use Custom Endpoint")
        }
    }

    /**
     * Queries the provider's LIVE models API using the pasted API key so the user never has to
     * manually type a model name or endpoint URL.
     */
    suspend fun fetchLiveModels(provider: ProviderType, rawApiKey: String): LiveModelFetchResult =
        withContext(Dispatchers.IO) {
            val apiKey = rawApiKey.trim()
            if (apiKey.isEmpty() || provider == ProviderType.CUSTOM) {
                return@withContext LiveModelFetchResult(
                    models = emptyList(),
                    recommendedModel = provider.defaultModel,
                    message = "Enter an API key to detect all live models"
                )
            }

            val req = when (provider) {
                ProviderType.GEMINI -> Request.Builder()
                    .url("${provider.modelsUrl}?key=$apiKey&pageSize=100")
                    .get()
                    .build()

                ProviderType.CLAUDE -> Request.Builder()
                    .url(provider.modelsUrl)
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .get()
                    .build()

                else -> Request.Builder()
                    .url(provider.modelsUrl)
                    .header("Authorization", "Bearer $apiKey")
                    .apply {
                        if (provider == ProviderType.OPENROUTER) {
                            header("HTTP-Referer", "https://github.com/long-life-2004/Yes")
                            header("X-Title", "Fry Pan AI App Builder")
                        }
                    }
                    .get()
                    .build()
            }

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("${provider.displayName} rejected key or failed (HTTP ${resp.code}): ${raw.take(180)}")
                }
                val obj = JSONObject(raw)
                val discovered = mutableListOf<String>()

                if (provider == ProviderType.GEMINI) {
                    val arr = obj.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        val methods = m.optJSONArray("supportedGenerationMethods")
                        val supportsChat = if (methods != null) {
                            (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                        } else true
                        if (!supportsChat) continue
                        val id = m.optString("name").removePrefix("models/")
                        if (id.isNotBlank() && !id.contains("embedding", true) && !id.contains("imagen", true)) {
                            discovered.add(id)
                        }
                    }
                } else {
                    val arr = obj.optJSONArray("data") ?: obj.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        val id = m.optString("id").ifBlank { m.optString("name") }
                        if (id.isBlank()) continue
                        if (provider == ProviderType.OPENAI) {
                            val ok = listOf("gpt-", "o1", "o3", "o4", "chatgpt-", "codex").any { id.startsWith(it, true) }
                            val skip = listOf("audio", "realtime", "transcribe", "tts", "image", "whisper", "embedding", "moderation")
                                .any { id.contains(it, true) }
                            if (!ok || skip) continue
                        }
                        discovered.add(id)
                    }
                }

                val uniqueSorted = discovered.distinct().sortedWith(
                    compareByDescending<String> { scoreModelPriority(it) }.thenBy { it }
                )
                val best = uniqueSorted.firstOrNull() ?: provider.defaultModel
                LiveModelFetchResult(
                    models = uniqueSorted.ifEmpty { listOf(provider.defaultModel) },
                    recommendedModel = best,
                    message = "Connected! Found ${uniqueSorted.size} live ${provider.displayName} models."
                )
            }
        }

    private fun scoreModelPriority(id: String): Int {
        val s = id.lowercase()
        var score = 0
        if (s.contains("2.5-pro") || s.contains("claude-sonnet-4") || s.contains("claude-opus-4") || s.contains("gpt-5") || s.contains("o3") || s.contains("r1") || s.contains("grok-4") || s.contains("grok-3")) score += 80
        if (s.contains("coder") || s.contains("codex")) score += 50
        if (s.contains("2.5-flash") || s.contains("gpt-4.1") || s.contains("gpt-4o") || s.contains("sonnet") || s.contains("deepseek-chat") || s.contains("qwen-max") || s.contains("qwen3")) score += 45
        if (s.contains("pro") || s.contains("max") || s.contains("plus") || s.contains("latest")) score += 20
        if (s.contains("mini") || s.contains("flash") || s.contains("lite")) score += 10
        if (s.contains("preview") || s.contains("exp")) score -= 2
        return score
    }

    suspend fun callSingle(
        entry: ApiKeyEntry,
        systemPrompt: String,
        userPrompt: String,
        overrideModel: String? = null,
        imageBase64: String? = null
    ): AiResponse = withContext(Dispatchers.IO) {
        val targetModel = overrideModel?.takeIf { it.isNotBlank() }
            ?: entry.model.ifBlank { entry.availableModels.firstOrNull() ?: entry.provider.defaultModel }
        val boundedSys = enforceMaxWords(systemPrompt, 10000)

        when (entry.provider) {
            ProviderType.GEMINI -> callGemini(entry, targetModel, boundedSys, userPrompt, imageBase64)
            ProviderType.CLAUDE -> callClaude(entry, targetModel, boundedSys, userPrompt, imageBase64)
            else -> callOpenAiCompatible(entry, targetModel, boundedSys, userPrompt, imageBase64)
        }
    }

    suspend fun callLocalServer(
        endpointUrl: String,
        modelName: String,
        systemPrompt: String,
        userPrompt: String
    ): AiResponse = withContext(Dispatchers.IO) {
        val entry = ApiKeyEntry(
            id = "local_hf",
            label = modelName,
            provider = ProviderType.CUSTOM,
            apiKey = "",
            model = modelName,
            customEndpointUrl = endpointUrl
        )
        callOpenAiCompatible(entry, modelName, enforceMaxWords(systemPrompt, 10000), userPrompt, null)
    }

    suspend fun callTogether(
        entries: List<ApiKeyEntry>,
        systemPrompt: String,
        userPrompt: String,
        imageBase64: String? = null
    ): AiResponse = coroutineScope {
        val active = entries.filter { it.enabled && (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank()) }
        if (active.isEmpty()) {
            throw IllegalStateException("No enabled AI API keys found. Add one or more keys in Settings to use Together AI mode.")
        }

        val deferred = active.map { entry ->
            async {
                runCatching { callSingle(entry, systemPrompt, userPrompt, imageBase64 = imageBase64) }
                    .map { "${entry.provider.displayName}/${entry.model.ifBlank { entry.provider.defaultModel }}" to it }
            }
        }
        val outcomes = deferred.awaitAll()
        val succeeded = mutableListOf<Pair<String, AiResponse>>()
        val errors = mutableListOf<String>()

        outcomes.forEachIndexed { idx, res ->
            res.onSuccess { succeeded.add(it) }
                .onFailure {
                    errors.add("${active[idx].provider.displayName}: ${it.message ?: "Failed"}")
                }
        }

        if (succeeded.isEmpty()) {
            throw IllegalStateException("All Together models failed:\n${errors.joinToString("\n")}")
        }

        if (succeeded.size == 1) {
            return@coroutineScope succeeded[0].second.copy(
                modelLabel = "Together (${succeeded[0].first})",
                contributors = listOf(succeeded[0].first),
                errors = errors
            )
        }

        val mergePrompt = buildString {
            appendLine("You are Fry Pan's Together AI Synthesizer.")
            appendLine("Combine the strongest architecture, logic, physics, file implementations, and bug fixes from every model below into one complete, error-free answer:")
            appendLine()
            succeeded.forEachIndexed { index, (label, resp) ->
                appendLine("=== MODEL ${index + 1}: $label ===")
                appendLine(resp.text.take(6500))
                appendLine()
            }
        }

        val finalOutput = runCatching {
            callSingle(active.first(), systemPrompt, mergePrompt).text
        }.getOrElse {
            succeeded.joinToString("\n\n---\n\n") { (label, resp) -> "### $label\n\n${resp.text}" }
        }

        AiResponse(
            text = finalOutput,
            modelLabel = "Together AI (${succeeded.size} models)",
            contributors = succeeded.map { it.first },
            errors = errors
        )
    }

    private fun callOpenAiCompatible(
        entry: ApiKeyEntry,
        targetModel: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64: String?
    ): AiResponse {
        val url = entry.customEndpointUrl.ifBlank { entry.provider.endpointUrl }
        require(url.isNotBlank()) { "Endpoint URL is missing for ${entry.label}" }

        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        if (!imageBase64.isNullOrBlank()) {
            val contentArr = JSONArray()
                .put(JSONObject().put("type", "text").put("text", userPrompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64"))
                )
            messages.put(JSONObject().put("role", "user").put("content", contentArr))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val payload = JSONObject()
            .put("model", targetModel)
            .put("messages", messages)
            .put("temperature", 0.35)

        val rb = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")

        if (entry.apiKey.isNotBlank()) {
            rb.header("Authorization", "Bearer ${entry.apiKey.trim()}")
        }
        if (entry.provider == ProviderType.OPENROUTER) {
            rb.header("HTTP-Referer", "https://github.com/long-life-2004/Yes")
            rb.header("X-Title", "Fry Pan AI App Builder")
        }

        client.newCall(rb.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${entry.provider.displayName} HTTP ${resp.code}: ${raw.take(260)}")
            }
            val obj = JSONObject(raw)
            val text = obj.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("response").takeIf { it.isNotBlank() }
                ?: obj.optString("output_text")
            return AiResponse(text = text, modelLabel = "${entry.provider.displayName} · $targetModel")
        }
    }

    private fun callGemini(
        entry: ApiKeyEntry,
        targetModel: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64: String?
    ): AiResponse {
        val url = "${entry.provider.endpointUrl}/models/$targetModel:generateContent?key=${entry.apiKey.trim()}"
        val parts = JSONArray().put(JSONObject().put("text", userPrompt))
        if (!imageBase64.isNullOrBlank()) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", imageBase64)
                )
            )
        }

        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0.35))
        if (systemPrompt.isNotBlank()) {
            body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
        }

        val req = Request.Builder().url(url).post(body.toString().toRequestBody(jsonMedia)).build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini HTTP ${resp.code}: ${raw.take(260)}")
            }
            val obj = JSONObject(raw)
            val outParts = obj.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
            val text = buildString {
                if (outParts != null) {
                    for (i in 0 until outParts.length()) {
                        append(outParts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
            }
            return AiResponse(text = text, modelLabel = "Gemini · $targetModel")
        }
    }

    private fun callClaude(
        entry: ApiKeyEntry,
        targetModel: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64: String?
    ): AiResponse {
        val contentArr = JSONArray()
        if (!imageBase64.isNullOrBlank()) {
            contentArr.put(
                JSONObject()
                    .put("type", "image")
                    .put(
                        "source",
                        JSONObject()
                            .put("type", "base64")
                            .put("media_type", "image/jpeg")
                            .put("data", imageBase64)
                    )
            )
        }
        contentArr.put(JSONObject().put("type", "text").put("text", userPrompt))

        val body = JSONObject()
            .put("model", targetModel)
            .put("max_tokens", 8192)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
        if (systemPrompt.isNotBlank()) body.put("system", systemPrompt)

        val req = Request.Builder()
            .url(entry.provider.endpointUrl)
            .header("x-api-key", entry.apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Claude HTTP ${resp.code}: ${raw.take(260)}")
            }
            val obj = JSONObject(raw)
            val blocks = obj.optJSONArray("content")
            val text = buildString {
                if (blocks != null) {
                    for (i in 0 until blocks.length()) {
                        append(blocks.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
            }
            return AiResponse(text = text, modelLabel = "Claude · $targetModel")
        }
    }

    private fun enforceMaxWords(text: String, maxWords: Int): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val words = trimmed.split(Regex("\\s+"))
        return if (words.size <= maxWords) trimmed else words.take(maxWords).joinToString(" ")
    }
}
