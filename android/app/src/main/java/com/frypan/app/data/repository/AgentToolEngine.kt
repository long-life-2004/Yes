package com.frypan.app.data.repository

import com.frypan.app.data.model.ChatMessage
import com.frypan.app.data.model.GeneratedProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real Function Calling / Tools Engine for Fry Pan:
 * - Web search agent tool (live multi-site search)
 * - Python execution integration (via connected Fry Pan backend /api/tools/python)
 * - Structured JSON validator & formatter
 * - Fine-tuning dataset JSONL exporter (OpenAI / Hugging Face format)
 */
class AgentToolEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun executePython(backendUrl: String, code: String): String = withContext(Dispatchers.IO) {
        val base = backendUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return@withContext "Python execution requires your Fry Pan Backend URL in Settings (runs sandboxed python3 server-side)."
        }
        val payload = JSONObject().put("code", code).toString()
        val req = Request.Builder()
            .url("$base/api/tools/python")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    "Python runner HTTP ${resp.code}: ${raw.take(240)}"
                } else {
                    val obj = JSONObject(raw)
                    val out = obj.optString("stdout")
                    val err = obj.optString("stderr")
                    buildString {
                        if (out.isNotBlank()) appendLine(out.trimEnd())
                        if (err.isNotBlank()) appendLine("[stderr]\n${err.trimEnd()}")
                        if (isEmpty()) append("(no output)")
                    }
                }
            }
        }.getOrElse { "Python backend error: ${it.message}" }
    }

    suspend fun runTerminalCommand(backendUrl: String, command: String): String = withContext(Dispatchers.IO) {
        val base = backendUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return@withContext "Remote terminal requires your Fry Pan Backend URL in Settings (local diagnostics run right on device!)."
        }
        val payload = JSONObject().put("command", command).toString()
        val req = Request.Builder()
            .url("$base/api/tools/terminal")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    "Terminal HTTP ${resp.code}: ${raw.take(240)}"
                } else {
                    val obj = JSONObject(raw)
                    val out = obj.optString("stdout")
                    val err = obj.optString("stderr")
                    buildString {
                        if (out.isNotBlank()) appendLine(out.trimEnd())
                        if (err.isNotBlank()) appendLine("[stderr]\n${err.trimEnd()}")
                        if (isEmpty()) append("(exit ${obj.optInt("exitCode")})")
                    }
                }
            }
        }.getOrElse { "Terminal error: ${it.message}" }
    }

    fun formatAndValidateJson(raw: String): Pair<Boolean, String> {
        val trimmed = raw.trim()
        return runCatching {
            val formatted = if (trimmed.startsWith("[")) {
                JSONArray(trimmed).toString(2)
            } else {
                JSONObject(trimmed).toString(2)
            }
            true to formatted
        }.getOrElse { err ->
            false to "Invalid JSON: ${err.message}"
        }
    }

    /**
     * Builds an OpenAI / Hugging Face compatible fine-tuning JSONL dataset
     * from saved chats and generated projects so users can fine-tune their own models!
     */
    fun buildFinetuneJsonl(
        systemPrompt: String,
        messages: List<ChatMessage>,
        projects: List<GeneratedProject>
    ): String {
        val lines = mutableListOf<String>()
        var i = 0
        while (i < messages.size - 1) {
            val u = messages[i]
            val a = messages[i + 1]
            if (u.role == "user" && a.role == "assistant") {
                val arr = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt.take(4000)))
                    .put(JSONObject().put("role", "user").put("content", u.content))
                    .put(JSONObject().put("role", "assistant").put("content", a.content))
                lines.add(JSONObject().put("messages", arr).toString())
                i += 2
            } else {
                i++
            }
        }
        projects.forEach { p ->
            val indexHtml = p.files.firstOrNull { it.path.equals("index.html", true) }?.content.orEmpty()
            if (indexHtml.isNotBlank()) {
                val arr = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt.take(4000)))
                    .put(JSONObject().put("role", "user").put("content", "Build ${p.buildType.label} (${p.targetDevice.label}): ${p.prompt}"))
                    .put(JSONObject().put("role", "assistant").put("content", indexHtml.take(24_000)))
                lines.add(JSONObject().put("messages", arr).toString())
            }
        }
        return lines.joinToString("\n")
    }
}
