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

data class VerifiedConnectionResult(
    val workingModel: String,
    val testedCount: Int,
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
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun detectProvider(rawKey: String): DetectionResult {
        val key = rawKey.trim()
        return when {
            key.isEmpty() -> DetectionResult(ProviderType.OPENAI, "low", "Select company & paste your API key")
            key.startsWith("AIza") -> DetectionResult(ProviderType.GEMINI, "high", "Auto-detected: Google Gemini")
            key.startsWith("sk-or-v1-") || key.startsWith("sk-or-") -> DetectionResult(ProviderType.OPENROUTER, "high", "Auto-detected: OpenRouter")
            key.startsWith("sk-ant-") -> DetectionResult(ProviderType.CLAUDE, "high", "Auto-detected: Claude (Anthropic)")
            key.startsWith("xai-") -> DetectionResult(ProviderType.GROK, "high", "Auto-detected: Grok (xAI)")
            key.startsWith("sk-proj-") || key.startsWith("sk-svcacct-") -> DetectionResult(ProviderType.OPENAI, "high", "Auto-detected: ChatGPT (OpenAI)")
            key.startsWith("sk-") && key.length == 35 -> DetectionResult(ProviderType.DEEPSEEK, "medium", "Likely DeepSeek (verify company above)")
            key.startsWith("sk-") && key.length in 48..56 -> DetectionResult(ProviderType.OPENAI, "medium", "Likely ChatGPT (verify company above)")
            key.startsWith("sk-") -> DetectionResult(ProviderType.QWEN, "low", "sk- key detected (select company above)")
            else -> DetectionResult(ProviderType.CUSTOM, "low", "Custom key — pick company or Custom Endpoint")
        }
    }

    /**
     * Connects to the provider, reads ALL models from the company (live + classic-to-latest),
     * then ACTUALLY PROBES them one by one using THAT exact API key until it finds the
     * 1 real model that responds HTTP 200 OK!
     */
    suspend fun connectAndDetectWorkingModel(
        provider: ProviderType,
        rawApiKey: String,
        onStatus: (String) -> Unit = {}
    ): VerifiedConnectionResult = withContext(Dispatchers.IO) {
        val apiKey = rawApiKey.trim()
        require(apiKey.isNotEmpty()) { "Please paste an API key first." }

        onStatus("Scanning ${provider.displayName} models...")
        val liveModels = runCatching { fetchRawModelIds(provider, apiKey) }.getOrElse { err ->
            val msg = err.message.orEmpty()
            // Hard auth failure: fail immediately instead of wasting probes
            if (msg.contains("401") || msg.contains("API_KEY_INVALID", true) || msg.contains("invalid_api_key", true) || msg.contains("Unauthorized", true)) {
                throw IllegalStateException("Invalid ${provider.displayName} API key — please check and try again.")
            }
            emptyList()
        }

        val candidates = buildPrioritizedCandidates(provider, liveModels)
        if (candidates.isEmpty()) {
            throw IllegalStateException("No models found for ${provider.displayName}.")
        }

        var lastErr = "No model responded with HTTP 200."
        val maxToProbe = minOf(candidates.size, 18)

        for (idx in 0 until maxToProbe) {
            val candidate = candidates[idx]
            onStatus("Verifying (${idx + 1}/$maxToProbe): $candidate")
            val probeOutcome = probeSingleModel(provider, apiKey, candidate)
            if (probeOutcome == null) {
                return@withContext VerifiedConnectionResult(
                    workingModel = candidate,
                    testedCount = idx + 1,
                    message = "Connected to ${provider.displayName} · $candidate"
                )
            }
            lastErr = probeOutcome
            // If key itself is flatly unauthorized (401), abort immediately
            if (probeOutcome.contains("401") || probeOutcome.contains("API_KEY_INVALID", true) || probeOutcome.contains("invalid_api_key", true)) {
                throw IllegalStateException("Invalid ${provider.displayName} API key: $probeOutcome")
            }
        }

        throw IllegalStateException("No working model accepted this ${provider.displayName} key. Last error: $lastErr")
    }

    private fun buildPrioritizedCandidates(provider: ProviderType, liveModels: List<String>): List<String> {
        val knownFallbacks = when (provider) {
            ProviderType.GEMINI -> listOf(
                "gemini-2.5-flash",
                "gemini-2.5-pro",
                "gemini-2.5-flash-lite",
                "gemini-2.0-flash",
                "gemini-2.0-flash-lite",
                "gemini-1.5-flash",
                "gemini-1.5-flash-8b",
                "gemini-1.5-pro",
                "gemini-pro"
            )
            ProviderType.OPENAI -> listOf(
                "gpt-4.1-mini",
                "gpt-4.1",
                "gpt-4o-mini",
                "gpt-4o",
                "gpt-4.1-nano",
                "gpt-5-mini",
                "gpt-5",
                "o4-mini",
                "o3-mini",
                "gpt-4-turbo",
                "gpt-3.5-turbo"
            )
            ProviderType.CLAUDE -> listOf(
                "claude-sonnet-4-20250514",
                "claude-3-7-sonnet-latest",
                "claude-3-5-sonnet-latest",
                "claude-3-5-haiku-latest",
                "claude-3-5-sonnet-20241022",
                "claude-3-haiku-20240307",
                "claude-3-opus-20240229"
            )
            ProviderType.GROK -> listOf(
                "grok-3-mini",
                "grok-3",
                "grok-2-latest",
                "grok-2-1212",
                "grok-beta"
            )
            ProviderType.DEEPSEEK -> listOf(
                "deepseek-chat",
                "deepseek-reasoner"
            )
            ProviderType.KIMI -> listOf(
                "moonshot-v1-8k",
                "moonshot-v1-32k",
                "moonshot-v1-128k",
                "kimi-latest"
            )
            ProviderType.QWEN -> listOf(
                "qwen-plus",
                "qwen-turbo",
                "qwen-max",
                "qwen-coder-plus",
                "qwen2.5-coder-32b-instruct",
                "qwen2.5-72b-instruct"
            )
            ProviderType.OPENROUTER -> listOf(
                "openai/gpt-4o-mini",
                "google/gemini-2.0-flash-001",
                "anthropic/claude-3.5-haiku",
                "meta-llama/llama-3.3-70b-instruct:free",
                "deepseek/deepseek-chat-v3-0324:free",
                "google/gemini-2.0-flash-exp:free",
                "qwen/qwen-2.5-coder-32b-instruct:free"
            )
            ProviderType.CUSTOM -> emptyList()
        }

        // Filter out non-chat models from live list
        val filteredLive = liveModels.filter { id ->
            val l = id.lowercase()
            val excluded = listOf("embedding", "embed", "whisper", "tts", "audio", "realtime", "transcribe", "imagen", "dall-e", "moderation", "aqa", "babbage", "davinci", "vision-preview", "image-generation")
            excluded.none { l.contains(it) }
        }

        // Put known reliable fallbacks that ALSO appear in live list first, then remaining live models sorted, then fallbacks not listed
        val liveSet = filteredLive.toSet()
        val ordered = linkedSetOf<String>()
        if (filteredLive.isNotEmpty()) {
            knownFallbacks.filter { it in liveSet }.forEach { ordered.add(it) }
            // Prefer free models next on OpenRouter so free-tier keys connect cleanly
            if (provider == ProviderType.OPENROUTER) {
                filteredLive.filter { it.endsWith(":free") }.forEach { ordered.add(it) }
            }
            filteredLive.sortedByDescending { scoreModelPriority(it) }.forEach { ordered.add(it) }
        }
        knownFallbacks.forEach { ordered.add(it) }
        return ordered.toList()
    }

    private fun fetchRawModelIds(provider: ProviderType, apiKey: String): List<String> {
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

        probeClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${raw.take(180)}")
            }
            val obj = JSONObject(raw)
            val ids = mutableListOf<String>()
            if (provider == ProviderType.GEMINI) {
                val arr = obj.optJSONArray("models") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val methods = m.optJSONArray("supportedGenerationMethods")
                    val canGen = methods == null || (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                    if (!canGen) continue
                    val id = m.optString("name").removePrefix("models/")
                    if (id.isNotBlank()) ids.add(id)
                }
            } else {
                val arr = obj.optJSONArray("data") ?: obj.optJSONArray("models") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val id = m.optString("id").ifBlank { m.optString("name") }
                    if (id.isNotBlank()) ids.add(id)
                }
            }
            return ids.distinct()
        }
    }

    /**
     * Returns null when the model responds HTTP 200 OK; otherwise returns a short error string.
     */
    private fun probeSingleModel(provider: ProviderType, apiKey: String, modelId: String): String? {
        return runCatching {
            val req = when (provider) {
                ProviderType.GEMINI -> {
                    val url = "${provider.endpointUrl}/models/$modelId:generateContent?key=$apiKey"
                    val body = JSONObject()
                        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "hi")))))
                        .put("generationConfig", JSONObject().put("maxOutputTokens", 4))
                    Request.Builder().url(url).post(body.toString().toRequestBody(jsonMedia)).build()
                }
                ProviderType.CLAUDE -> {
                    val body = JSONObject()
                        .put("model", modelId)
                        .put("max_tokens", 4)
                        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi")))
                    Request.Builder()
                        .url(provider.endpointUrl)
                        .header("x-api-key", apiKey)
                        .header("anthropic-version", "2023-06-01")
                        .post(body.toString().toRequestBody(jsonMedia))
                        .build()
                }
                else -> {
                    val isReasoning = isReasoningModel(modelId)
                    val body = JSONObject()
                        .put("model", modelId)
                        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi")))
                        .apply {
                            if (isReasoning) put("max_completion_tokens", 16) else put("max_tokens", 4)
                        }
                    Request.Builder()
                        .url(provider.endpointUrl)
                        .header("Authorization", "Bearer $apiKey")
                        .header("Content-Type", "application/json")
                        .apply {
                            if (provider == ProviderType.OPENROUTER) {
                                header("HTTP-Referer", "https://github.com/long-life-2004/Yes")
                                header("X-Title", "Fry Pan AI App Builder")
                            }
                        }
                        .post(body.toString().toRequestBody(jsonMedia))
                        .build()
                }
            }
            probeClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    null
                } else {
                    val err = resp.body?.string().orEmpty().take(180)
                    "HTTP ${resp.code}: $err"
                }
            }
        }.getOrElse { it.message ?: "Network error" }
    }

    private fun isReasoningModel(modelId: String): Boolean {
        val m = modelId.lowercase()
        return m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") ||
            m.startsWith("gpt-5") || m.contains("/o1") || m.contains("/o3") || m.contains("/o4")
    }

    private fun scoreModelPriority(id: String): Int {
        val s = id.lowercase()
        var score = 0
        if (s.contains("2.5-flash") || s.contains("4.1-mini") || s.contains("4o-mini") || s.contains("sonnet")) score += 70
        if (s.contains("coder") || s.contains("codex")) score += 50
        if (s.contains("2.0-flash") || s.contains("4o") || s.contains("deepseek-chat") || s.contains("qwen-plus") || s.contains("grok-3")) score += 45
        if (s.contains("pro") || s.contains("max") || s.contains("plus") || s.contains("latest")) score += 20
        if (s.contains("mini") || s.contains("flash")) score += 10
        if (s.contains("preview") || s.contains("exp") || s.contains("thinking")) score -= 10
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
            ?: entry.model.ifBlank { entry.provider.defaultModel }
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
            throw IllegalStateException("No connected AI keys found. Connect a key in Settings first.")
        }

        val deferred = active.map { entry ->
            async {
                runCatching { callSingle(entry, systemPrompt, userPrompt, imageBase64 = imageBase64) }
                    .map { "${entry.provider.displayName} · ${entry.model}" to it }
            }
        }
        val outcomes = deferred.awaitAll()
        val succeeded = mutableListOf<Pair<String, AiResponse>>()
        val errors = mutableListOf<String>()

        outcomes.forEachIndexed { idx, res ->
            res.onSuccess { succeeded.add(it) }
                .onFailure { errors.add("${active[idx].provider.displayName}: ${it.message ?: "Failed"}") }
        }

        if (succeeded.isEmpty()) {
            throw IllegalStateException("Connected models failed:\n${errors.joinToString("\n")}")
        }

        if (succeeded.size == 1) {
            return@coroutineScope succeeded[0].second.copy(
                modelLabel = succeeded[0].first,
                contributors = listOf(succeeded[0].first),
                errors = errors
            )
        }

        val mergePrompt = buildString {
            appendLine("Synthesize the strongest architecture, code, logic, physics, and bug fixes from these responses into one clean solution:")
            succeeded.forEachIndexed { index, (label, resp) ->
                appendLine("=== MODEL ${index + 1}: $label ===")
                appendLine(resp.text.take(6000))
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
            modelLabel = "Together AI (${succeeded.size})",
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
                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64")))
            messages.put(JSONObject().put("role", "user").put("content", contentArr))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val payload = JSONObject()
            .put("model", targetModel)
            .put("messages", messages)
            .apply {
                if (!isReasoningModel(targetModel)) put("temperature", 0.35)
            }

        val rb = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")

        if (entry.apiKey.isNotBlank()) rb.header("Authorization", "Bearer ${entry.apiKey.trim()}")
        if (entry.provider == ProviderType.OPENROUTER) {
            rb.header("HTTP-Referer", "https://github.com/long-life-2004/Yes")
            rb.header("X-Title", "Fry Pan AI App Builder")
        }

        client.newCall(rb.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${entry.provider.displayName} ($targetModel) HTTP ${resp.code}: ${raw.take(240)}")
            }
            val obj = JSONObject(raw)
            val text = obj.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("response").takeIf { it.isNotBlank() }
                ?: obj.optString("output_text")
            return AiResponse(text = text, modelLabel = targetModel)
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
            parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", imageBase64)))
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
                throw IllegalStateException("Gemini ($targetModel) HTTP ${resp.code}: ${raw.take(240)}")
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
            return AiResponse(text = text, modelLabel = targetModel)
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
                    .put("source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", imageBase64))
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
                throw IllegalStateException("Claude ($targetModel) HTTP ${resp.code}: ${raw.take(240)}")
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
            return AiResponse(text = text, modelLabel = targetModel)
        }
    }

    private fun enforceMaxWords(text: String, maxWords: Int): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val words = trimmed.split(Regex("\\s+"))
        return if (words.size <= maxWords) trimmed else words.take(maxWords).joinToString(" ")
    }
}
