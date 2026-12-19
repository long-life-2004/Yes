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
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    // In-memory cache of latest-first candidate models per provider+key hash (10 min TTL)
    // Prevents redundant /models calls that trigger HTTP 429 / 503 during multi-step builds!
    private val candidateCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<String>>>()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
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
     * Connects to the provider, gathers ALL models (live /models + latest-to-oldest catalog),
     * sorts STRICTLY newest/latest → previous → older → oldest, and actually probes each
     * model with THAT exact API key until it locks onto the NEWEST real working model!
     */
    suspend fun connectAndDetectWorkingModel(
        provider: ProviderType,
        rawApiKey: String,
        onStatus: (String) -> Unit = {}
    ): VerifiedConnectionResult = withContext(Dispatchers.IO) {
        val apiKey = rawApiKey.trim()
        require(apiKey.isNotEmpty()) { "Please paste an API key first." }

        onStatus("Scanning latest ${provider.displayName} models...")
        val liveModels = runCatching { fetchRawModelIds(provider, apiKey) }.getOrElse { err ->
            val msg = err.message.orEmpty()
            if (msg.contains("401") || msg.contains("API_KEY_INVALID", true) || msg.contains("invalid_api_key", true) || msg.contains("Unauthorized", true)) {
                throw IllegalStateException("Invalid ${provider.displayName} API key — please check and try again.")
            }
            emptyList()
        }

        val candidates = buildLatestFirstCandidates(provider, liveModels)
        if (candidates.isEmpty()) {
            throw IllegalStateException("No models found for ${provider.displayName}.")
        }

        var lastErr = "No model responded with HTTP 200."
        val maxToProbe = minOf(candidates.size, 30)

        for (idx in 0 until maxToProbe) {
            val candidate = candidates[idx]
            onStatus("Testing latest → older (${idx + 1}/$maxToProbe): $candidate")
            val probeOutcome = probeSingleModel(provider, apiKey, candidate)
            if (probeOutcome == null) {
                return@withContext VerifiedConnectionResult(
                    workingModel = candidate,
                    testedCount = idx + 1,
                    message = "Connected to latest working: ${provider.displayName} · $candidate"
                )
            }
            lastErr = probeOutcome
            if (probeOutcome.contains("401") || probeOutcome.contains("API_KEY_INVALID", true) || probeOutcome.contains("invalid_api_key", true)) {
                throw IllegalStateException("Invalid ${provider.displayName} API key: $probeOutcome")
            }
        }

        throw IllegalStateException("No working model accepted this ${provider.displayName} key. Last error: $lastErr")
    }

    /**
     * Strictly orders candidates NEWEST/LATEST first → previous → older → oldest.
     */
    private fun buildLatestFirstCandidates(provider: ProviderType, liveModels: List<String>): List<String> {
        val latestCatalog = when (provider) {
            ProviderType.GEMINI -> listOf(
                "gemini-3-pro-preview",
                "gemini-3-flash-preview",
                "gemini-2.5-pro",
                "gemini-2.5-flash",
                "gemini-2.5-flash-lite",
                "gemini-2.0-pro-exp",
                "gemini-2.0-flash",
                "gemini-2.0-flash-lite",
                "gemini-1.5-pro",
                "gemini-1.5-flash",
                "gemini-1.5-flash-8b",
                "gemini-pro"
            )
            ProviderType.OPENAI -> listOf(
                "gpt-5.2",
                "gpt-5.1",
                "gpt-5",
                "gpt-5-mini",
                "gpt-5-nano",
                "o4-mini",
                "o3-pro",
                "o3",
                "o3-mini",
                "gpt-4.5-preview",
                "gpt-4.1",
                "gpt-4.1-mini",
                "gpt-4.1-nano",
                "gpt-4o",
                "gpt-4o-mini",
                "o1",
                "o1-mini",
                "gpt-4-turbo",
                "gpt-4",
                "gpt-3.5-turbo"
            )
            ProviderType.CLAUDE -> listOf(
                "claude-opus-4-5",
                "claude-sonnet-4-5",
                "claude-haiku-4-5",
                "claude-opus-4-1",
                "claude-opus-4-20250514",
                "claude-sonnet-4-20250514",
                "claude-3-7-sonnet-latest",
                "claude-3-5-sonnet-latest",
                "claude-3-5-haiku-latest",
                "claude-3-5-sonnet-20241022",
                "claude-3-opus-20240229",
                "claude-3-haiku-20240307"
            )
            ProviderType.GROK -> listOf(
                "grok-4",
                "grok-4-fast-reasoning",
                "grok-3",
                "grok-3-mini",
                "grok-2-latest",
                "grok-2-1212",
                "grok-beta"
            )
            ProviderType.DEEPSEEK -> listOf(
                "deepseek-reasoner",
                "deepseek-chat",
                "deepseek-coder"
            )
            ProviderType.KIMI -> listOf(
                "kimi-k2-0905-preview",
                "kimi-k2-0711-preview",
                "kimi-latest",
                "moonshot-v1-128k",
                "moonshot-v1-32k",
                "moonshot-v1-8k"
            )
            ProviderType.QWEN -> listOf(
                "qwen3-max",
                "qwen3-coder-plus",
                "qwen3-235b-a22b",
                "qwen-max",
                "qwen-plus",
                "qwen-coder-plus",
                "qwen-turbo",
                "qwen2.5-coder-32b-instruct",
                "qwen2.5-72b-instruct"
            )
            ProviderType.OPENROUTER -> listOf(
                "anthropic/claude-sonnet-4.5",
                "openai/gpt-5",
                "google/gemini-2.5-pro",
                "google/gemini-2.5-flash",
                "x-ai/grok-4",
                "openai/gpt-4.1",
                "openai/gpt-4o",
                "openai/gpt-4o-mini",
                "deepseek/deepseek-chat-v3-0324:free",
                "google/gemini-2.0-flash-001",
                "meta-llama/llama-3.3-70b-instruct:free",
                "qwen/qwen-2.5-coder-32b-instruct:free"
            )
            ProviderType.FREEPI -> listOf(
                "deepseek-v4.1-flash",
                "particle",
                "glm-5.3-flash",
                "gpt-oss-20b",
                "hy4-flash",
                "qwen3.7-flash",
                "ling-3.1-flash",
                "gpt-6.3-astra",
                "gemini-4-neon",
                "kimi-k3.1-pro",
                "deepseek-v4-pro"
            )
            ProviderType.CUSTOM -> emptyList()
        }

        val excluded = listOf(
            "embedding", "embed", "whisper", "tts", "audio", "realtime", "transcribe",
            "imagen", "dall-e", "veo", "sora", "moderation", "aqa", "babbage", "davinci",
            "vision-preview", "image-generation", "image-preview", "robotics", "computer-use",
            "music", "video", "search-preview", "native-audio", "dialog", "lyria"
        )

        val filteredLive = liveModels.filter { id ->
            val l = id.lowercase()
            excluded.none { l.contains(it) }
        }

        // Combine live models + known latest-to-oldest catalog, then sort strictly NEWEST → OLDEST!
        val pool = linkedSetOf<String>()
        pool.addAll(filteredLive)
        pool.addAll(latestCatalog)

        // Sort strictly descending by real version/generation score, then date stamp, then live presence
        val liveSet = filteredLive.toSet()
        return pool.sortedWith(
            compareByDescending<String> { scoreModelRecencyDesc(it, provider) }
                .thenByDescending { extractDateStamp(it) }
                .thenByDescending { if (it in liveSet) 1 else 0 }
                .thenByDescending { catalogRankBonus(it, latestCatalog) }
        )
    }

    /**
     * Parses numeric generation/version so ANY brand-new model (e.g. gemini-3.x, gpt-5.x,
     * claude-4.5, grok-4, qwen3.5, deepseek-v4) automatically ranks ABOVE older generations!
     */
    private fun scoreModelRecencyDesc(rawId: String, provider: ProviderType): Long {
        val s = rawId.lowercase()
        var versionScore = 0L

        when (provider) {
            ProviderType.GEMINI -> {
                val m = Regex("gemini[- ](\\d+)(?:\\.(\\d+))?").find(s)
                if (m != null) {
                    val maj = m.groupValues[1].toLongOrNull() ?: 0L
                    val min = m.groupValues[2].toLongOrNull() ?: 0L
                    versionScore = maj * 1000L + min * 100L
                }
            }
            ProviderType.OPENAI -> {
                when {
                    Regex("\\bgpt-(\\d+)(?:\\.(\\d+))?").containsMatchIn(s) -> {
                        val m = Regex("\\bgpt-(\\d+)(?:\\.(\\d+))?").find(s)!!
                        val maj = m.groupValues[1].toLongOrNull() ?: 0L
                        val min = m.groupValues[2].toLongOrNull() ?: 0L
                        versionScore = maj * 1000L + min * 100L
                        // gpt-4o sits above plain gpt-4 / gpt-3.5 but below gpt-4.1 / gpt-4.5
                        if (maj == 4L && min == 0L && s.contains("4o")) versionScore += 5L
                    }
                    Regex("\\bo(\\d+)").containsMatchIn(s) -> {
                        val oVer = Regex("\\bo(\\d+)").find(s)!!.groupValues[1].toLongOrNull() ?: 0L
                        // o4 ~ 4900, o3 ~ 4800, o1 ~ 4200
                        versionScore = 4000L + oVer * 220L
                    }
                }
            }
            ProviderType.CLAUDE -> {
                // Handles both claude-opus-4-5, claude-sonnet-4-20250514, claude-3-7-sonnet
                val famFirst = Regex("claude-(?:opus|sonnet|haiku)-(\\d+)(?:-(\\d)(?!\\d))?").find(s)
                val verFirst = Regex("claude-(\\d+)(?:[.-](\\d))?").find(s)
                val m = famFirst ?: verFirst
                if (m != null) {
                    val maj = m.groupValues[1].toLongOrNull() ?: 0L
                    val min = m.groupValues[2].toLongOrNull() ?: 0L
                    versionScore = maj * 1000L + min * 100L
                }
            }
            ProviderType.GROK -> {
                val m = Regex("grok-(\\d+)(?:\\.(\\d+))?").find(s)
                if (m != null) {
                    val maj = m.groupValues[1].toLongOrNull() ?: 0L
                    val min = m.groupValues[2].toLongOrNull() ?: 0L
                    versionScore = maj * 1000L + min * 100L
                } else if (s.contains("beta")) {
                    versionScore = 1000L
                }
            }
            ProviderType.QWEN -> {
                val m = Regex("qwen(\\d+)(?:\\.(\\d+))?").find(s)
                if (m != null) {
                    val maj = m.groupValues[1].toLongOrNull() ?: 0L
                    val min = m.groupValues[2].toLongOrNull() ?: 0L
                    versionScore = maj * 1000L + min * 100L
                } else if (s.startsWith("qwen-max")) versionScore = 2950L
                else if (s.startsWith("qwen-plus")) versionScore = 2900L
                else if (s.startsWith("qwen-coder")) versionScore = 2880L
                else if (s.startsWith("qwen-turbo")) versionScore = 2800L
            }
            ProviderType.KIMI -> {
                val m = Regex("kimi-k(\\d+)").find(s)
                if (m != null) versionScore = 4000L + (m.groupValues[1].toLongOrNull() ?: 0L) * 1000L
                else if (s.contains("kimi-latest")) versionScore = 5000L
                else if (s.contains("128k")) versionScore = 2300L
                else if (s.contains("32k")) versionScore = 2200L
                else if (s.contains("8k")) versionScore = 2100L
            }
            ProviderType.DEEPSEEK -> {
                val v = Regex("v(\\d+)(?:\\.(\\d+))?").find(s)
                versionScore = when {
                    s.contains("reasoner") || s.contains("r2") -> 5000L
                    v != null -> 3000L + (v.groupValues[1].toLongOrNull() ?: 0L) * 500L + (v.groupValues[2].toLongOrNull() ?: 0L) * 100L
                    s.contains("chat") -> 4200L
                    s.contains("coder") -> 4000L
                    else -> 2000L
                }
            }
            ProviderType.OPENROUTER -> {
                // Parse any embedded major version across flagship families
                val gen = Regex("(?:gpt-|gemini-|claude-[a-z]+-|claude-|grok-|qwen|llama-)(\\d+)(?:[.-](\\d))?").find(s)
                if (gen != null) {
                    val maj = gen.groupValues[1].toLongOrNull() ?: 0L
                    val min = gen.groupValues[2].toLongOrNull() ?: 0L
                    versionScore = maj * 1000L + min * 100L
                }
                if (s.endsWith(":free")) versionScore += 120L // Slight bump so free-tier OpenRouter keys connect cleanly on newest free model
            }
            ProviderType.FREEPI -> when {
                s.contains("gpt-6.3") -> 6300L
                s.contains("gpt-6.2") -> 6200L
                s.contains("gemini-4-neon") -> 6100L
                s.contains("deepseek-v4.1-flash") -> 6000L
                s.contains("particle") -> 5950L
                s.contains("glm-5.3-flash") -> 5900L
                else -> 4500L
            }
            ProviderType.CUSTOM -> versionScore = 0L
        }

        // Within the exact SAME version generation, prefer flagship / capable models first
        val tier = when {
            s.contains("opus") || s.contains("max") || s.contains("ultra") -> 45L
            s.contains("sonnet") || s.contains("pro") || s.contains("coder") -> 40L
            s.contains("reasoner") -> 38L
            s.contains("plus") -> 32L
            s.contains("flash") && !s.contains("lite") -> 30L
            s.contains("mini") || s.contains("haiku") || s.contains("turbo") -> 20L
            s.contains("lite") || s.contains("nano") || s.contains("8b") -> 10L
            else -> 34L
        }

        val stabilityPenalty = when {
            s.contains("-001") -> -2L
            s.contains("exp") -> -8L
            s.contains("preview") -> -5L
            else -> 0L
        }

        return versionScore + tier + stabilityPenalty
    }

    private fun extractDateStamp(id: String): Long {
        val ymd = Regex("(20\\d{2})[-_]?(\\d{2})[-_]?(\\d{2})").find(id)
        if (ymd != null) {
            return "${ymd.groupValues[1]}${ymd.groupValues[2]}${ymd.groupValues[3]}".toLongOrNull() ?: 0L
        }
        val mmdd = Regex("(20\\d{2})(\\d{2})").find(id)
        if (mmdd != null) {
            return "${mmdd.groupValues[1]}${mmdd.groupValues[2]}00".toLongOrNull() ?: 0L
        }
        if (id.contains("latest", ignoreCase = true)) return 20990101L
        return 0L
    }

    private fun catalogRankBonus(id: String, catalog: List<String>): Int {
        val idx = catalog.indexOf(id)
        return if (idx >= 0) (catalog.size - idx) else 0
    }

    private fun fetchRawModelIds(provider: ProviderType, apiKey: String): List<String> {
        val req = when (provider) {
            ProviderType.GEMINI -> Request.Builder()
                .url("${provider.modelsUrl}?key=$apiKey&pageSize=200")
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
                    if (provider == ProviderType.FREEPI) {
                        header("x-session-id", java.util.UUID.randomUUID().toString())
                        header("x-client-version", FreepiRepository.CLI_VERSION)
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
                            if (provider == ProviderType.FREEPI) {
                                header("x-session-id", java.util.UUID.randomUUID().toString())
                                header("x-client-version", FreepiRepository.CLI_VERSION)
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
            m.startsWith("gpt-5") || m.contains("/o1") || m.contains("/o3") || m.contains("/o4") || m.contains("/gpt-5")
    }

    suspend fun callSingle(
        entry: ApiKeyEntry,
        systemPrompt: String,
        userPrompt: String,
        overrideModel: String? = null,
        imageBase64: String? = null,
        maxTokens: Int = 8192
    ): AiResponse = withContext(Dispatchers.IO) {
        val targetModel = overrideModel?.takeIf { it.isNotBlank() }
            ?: entry.model.ifBlank { entry.provider.defaultModel }
        val boundedSys = enforceMaxWords(systemPrompt, 10000)

        when (entry.provider) {
            ProviderType.GEMINI -> callGemini(entry, targetModel, boundedSys, userPrompt, imageBase64, maxTokens)
            ProviderType.CLAUDE -> callClaude(entry, targetModel, boundedSys, userPrompt, imageBase64, maxTokens)
            else -> callOpenAiCompatible(entry, targetModel, boundedSys, userPrompt, imageBase64, maxTokens)
        }
    }

    /**
     * Resilient AI call designed to survive HTTP 503 (overloaded), 429 (rate limit),
     * 500/502/504, timeouts, token-limit caps, and empty responses automatically!
     * 1) Retries transient failures with short exponential backoff on the active model.
     * 2) Automatically degrades maxTokens if a model rejects large output limits.
     * 3) Automatically rotates latest → older working models on the SAME API key.
     * 4) Automatically fails over to other enabled API keys if available.
     */
    suspend fun callWithResilience(
        primaryEntry: ApiKeyEntry,
        allEntries: List<ApiKeyEntry>,
        systemPrompt: String,
        userPrompt: String,
        overrideModel: String? = null,
        imageBase64: String? = null,
        maxTokens: Int = 8192,
        onStatus: (String) -> Unit = {}
    ): AiResponse = withContext(Dispatchers.IO) {
        val orderedKeys = buildList {
            add(primaryEntry)
            allEntries.filter {
                it.id != primaryEntry.id && it.enabled &&
                    (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank())
            }.forEach { add(it) }
        }

        var lastError: Throwable = IllegalStateException("No AI model responded.")

        for ((keyIdx, entry) in orderedKeys.withIndex()) {
            val startModel = if (keyIdx == 0 && !overrideModel.isNullOrBlank()) {
                overrideModel
            } else {
                entry.model.ifBlank { entry.provider.defaultModel }
            }

            // Build candidate list: connected model FIRST, then cached latest → older alternatives
            val fallbackModels = if (entry.provider == ProviderType.CUSTOM) {
                listOf(startModel)
            } else {
                val cacheKey = "${entry.provider.name}:${entry.apiKey.hashCode()}"
                val now = System.currentTimeMillis()
                val cached = candidateCache[cacheKey]
                val sorted = if (cached != null && (now - cached.first) < 600_000L) {
                    cached.second
                } else {
                    val live = runCatching { fetchRawModelIds(entry.provider, entry.apiKey.trim()) }
                        .getOrDefault(emptyList())
                    val built = buildLatestFirstCandidates(entry.provider, live)
                    candidateCache[cacheKey] = now to built
                    built
                }
                val pool = linkedSetOf<String>()
                pool.add(startModel)
                sorted.forEach { pool.add(it) }
                pool.toList().take(9)
            }

            for ((mIdx, modelId) in fallbackModels.withIndex()) {
                val maxAttempts = if (mIdx == 0) 2 else 1
                var currentTokens = maxTokens

                for (attempt in 1..maxAttempts) {
                    try {
                        if (mIdx > 0 && attempt == 1) {
                            onStatus("Switching to fallback model: $modelId...")
                        } else if (attempt > 1) {
                            val waitMs = 1800L * attempt
                            onStatus("Server busy (${entry.provider.displayName}) — retrying in ${waitMs / 1000}s...")
                            kotlinx.coroutines.delay(waitMs)
                        }

                        val res = callSingle(
                            entry = entry,
                            systemPrompt = systemPrompt,
                            userPrompt = userPrompt,
                            overrideModel = modelId,
                            imageBase64 = imageBase64,
                            maxTokens = currentTokens
                        )
                        return@withContext if (mIdx > 0 || keyIdx > 0) {
                            res.copy(modelLabel = "${entry.provider.displayName} · $modelId")
                        } else {
                            res
                        }
                    } catch (err: Exception) {
                        lastError = err
                        val msg = err.message.orEmpty()
                        val isAuthFail = msg.contains("HTTP 401") ||
                            msg.contains("API_KEY_INVALID", true) ||
                            msg.contains("invalid_api_key", true)
                        if (isAuthFail) break // Move directly to next API key

                        val isTokenCap = msg.contains("HTTP 400") && (
                            msg.contains("max_tokens", true) ||
                                msg.contains("maxOutputTokens", true) ||
                                msg.contains("max_completion_tokens", true) ||
                                msg.contains("token", true)
                            )
                        if (isTokenCap && currentTokens > 4096) {
                            currentTokens = 4096
                            onStatus("Adjusting output limit for $modelId...")
                            val retryRes = runCatching {
                                callSingle(entry, systemPrompt, userPrompt, modelId, imageBase64, currentTokens)
                            }.getOrNull()
                            if (retryRes != null) return@withContext retryRes
                        }

                        val isRetryable = msg.contains("HTTP 503") ||
                            msg.contains("HTTP 429") ||
                            msg.contains("HTTP 500") ||
                            msg.contains("HTTP 502") ||
                            msg.contains("HTTP 504") ||
                            msg.contains("overloaded", true) ||
                            msg.contains("UNAVAILABLE", true) ||
                            msg.contains("timeout", true) ||
                            msg.contains("empty text", true) ||
                            err is java.io.IOException

                        if (!isRetryable) {
                            // e.g. 404 model not found / 403 model restricted — try next model immediately
                            break
                        }
                        if (attempt == maxAttempts && mIdx < fallbackModels.lastIndex) {
                            val code = Regex("HTTP \\d{3}").find(msg)?.value ?: "busy"
                            onStatus("$modelId ($code) — trying next available model...")
                        }
                    }
                }
            }
        }

        throw IllegalStateException("All connected models were temporarily unavailable. Last error: ${lastError.message}")
    }

    suspend fun callLocalServer(
        endpointUrl: String,
        modelName: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 8192
    ): AiResponse = withContext(Dispatchers.IO) {
        val entry = ApiKeyEntry(
            id = "local_hf",
            label = modelName,
            provider = ProviderType.CUSTOM,
            apiKey = "",
            model = modelName,
            customEndpointUrl = endpointUrl
        )
        callOpenAiCompatible(entry, modelName, enforceMaxWords(systemPrompt, 10000), userPrompt, null, maxTokens)
    }

    suspend fun callTogether(
        entries: List<ApiKeyEntry>,
        systemPrompt: String,
        userPrompt: String,
        imageBase64: String? = null,
        maxTokens: Int = 8192
    ): AiResponse = coroutineScope {
        val active = entries.filter { it.enabled && (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank()) }
        if (active.isEmpty()) {
            throw IllegalStateException("No connected AI keys found. Connect a key in Settings first.")
        }

        val deferred = active.map { entry ->
            async {
                runCatching { callSingle(entry, systemPrompt, userPrompt, imageBase64 = imageBase64, maxTokens = maxTokens) }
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
            appendLine("Synthesize the strongest architecture, code, design, logic, physics, and bug fixes from these responses into one clean complete solution:")
            succeeded.forEachIndexed { index, (label, resp) ->
                appendLine("=== MODEL ${index + 1}: $label ===")
                appendLine(resp.text.take(9000))
                appendLine()
            }
        }

        val finalOutput = runCatching {
            callSingle(active.first(), systemPrompt, mergePrompt, maxTokens = maxTokens).text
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
        imageBase64: String?,
        maxTokens: Int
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

        val isReasoning = isReasoningModel(targetModel)
        val payload = JSONObject()
            .put("model", targetModel)
            .put("messages", messages)
            .apply {
                if (isReasoning) {
                    put("max_completion_tokens", maxTokens)
                } else {
                    put("max_tokens", maxTokens)
                    put("temperature", 0.35)
                }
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
        if (entry.provider == ProviderType.FREEPI) {
            rb.header("x-session-id", java.util.UUID.randomUUID().toString())
            rb.header("x-client-version", FreepiRepository.CLI_VERSION)
        }
        if (entry.provider == ProviderType.FREEPI) {
            rb.header("x-session-id", java.util.UUID.randomUUID().toString())
            rb.header("x-client-version", FreepiRepository.CLI_VERSION)
        }

        client.newCall(rb.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${entry.provider.displayName} ($targetModel) HTTP ${resp.code}: ${raw.take(260)}")
            }
            val obj = JSONObject(raw)
            val text = obj.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("response").takeIf { it.isNotBlank() }
                ?: obj.optString("output_text")
            if (text.isBlank()) throw IllegalStateException("${entry.provider.displayName} ($targetModel) returned empty text.")
            return AiResponse(text = text, modelLabel = targetModel)
        }
    }

    private fun callGemini(
        entry: ApiKeyEntry,
        targetModel: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64: String?,
        maxTokens: Int
    ): AiResponse {
        val url = "${entry.provider.endpointUrl}/models/$targetModel:generateContent?key=${entry.apiKey.trim()}"
        val parts = JSONArray().put(JSONObject().put("text", userPrompt))
        if (!imageBase64.isNullOrBlank()) {
            parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", imageBase64)))
        }

        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.35)
                    .put("maxOutputTokens", maxTokens.coerceAtMost(16384))
            )
        if (systemPrompt.isNotBlank()) {
            body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
        }

        val req = Request.Builder().url(url).post(body.toString().toRequestBody(jsonMedia)).build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini ($targetModel) HTTP ${resp.code}: ${raw.take(260)}")
            }
            val obj = JSONObject(raw)
            val outParts = obj.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
            val text = buildString {
                if (outParts != null) {
                    for (i in 0 until outParts.length()) {
                        val part = outParts.optJSONObject(i) ?: continue
                        // CRITICAL: Skip Gemini 2.5 / 3 internal thinking parts so code/HTML/SVG stays pure!
                        if (part.optBoolean("thought", false)) continue
                        append(part.optString("text").orEmpty())
                    }
                }
            }
            if (text.isBlank()) throw IllegalStateException("Gemini ($targetModel) returned empty text.")
            return AiResponse(text = text, modelLabel = targetModel)
        }
    }

    private fun callClaude(
        entry: ApiKeyEntry,
        targetModel: String,
        systemPrompt: String,
        userPrompt: String,
        imageBase64: String?,
        maxTokens: Int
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
            .put("max_tokens", maxTokens.coerceAtMost(8192))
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
                throw IllegalStateException("Claude ($targetModel) HTTP ${resp.code}: ${raw.take(260)}")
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
            if (text.isBlank()) throw IllegalStateException("Claude ($targetModel) returned empty text.")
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
