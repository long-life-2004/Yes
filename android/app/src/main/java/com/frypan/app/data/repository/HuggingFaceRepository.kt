package com.frypan.app.data.repository

import com.frypan.app.data.model.HuggingFaceFile
import com.frypan.app.data.model.HuggingFaceModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class HuggingFaceRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun searchModels(query: String, limit: Int = 18): List<HuggingFaceModel> = withContext(Dispatchers.IO) {
        val q = query.trim()
        val url = if (q.isEmpty()) {
            "https://huggingface.co/api/models?filter=gguf&sort=downloads&direction=-1&limit=$limit&full=true"
        } else {
            "https://huggingface.co/api/models?search=${URLEncoder.encode(q, "UTF-8")}&sort=downloads&direction=-1&limit=$limit&full=true"
        }

        val req = Request.Builder().url(url).header("User-Agent", "FryPanAndroid/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Hugging Face HTTP ${resp.code}")
            val arr = JSONArray(resp.body?.string().orEmpty())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val siblings = obj.optJSONArray("siblings")
                    val files = parseFiles(id, siblings)
                    val primary = files.firstOrNull { it.filename.contains("Q4_K_M", true) || it.filename.contains("q4_0", true) }
                        ?: files.firstOrNull()
                    val storageBytes = primary?.sizeBytes ?: files.sumOf { it.sizeBytes }
                    add(
                        HuggingFaceModel(
                            id = id,
                            author = obj.optString("author", id.substringBefore('/')),
                            downloads = obj.optLong("downloads"),
                            likes = obj.optLong("likes"),
                            pipelineTag = obj.optString("pipeline_tag", "text-generation"),
                            estimatedStorageLabel = if (storageBytes > 0) formatBytes(storageBytes) else "Tap to inspect files",
                            estimatedStorageBytes = storageBytes,
                            estimatedRamGb = estimateRamGb(storageBytes, id),
                            files = files
                        )
                    )
                }
            }
        }
    }

    suspend fun fetchModelFiles(modelId: String): List<HuggingFaceFile> = withContext(Dispatchers.IO) {
        val safePath = modelId.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        val url = "https://huggingface.co/api/models/$safePath?blobs=true"
        val req = Request.Builder().url(url).header("User-Agent", "FryPanAndroid/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val obj = JSONObject(resp.body?.string().orEmpty())
            parseFiles(modelId, obj.optJSONArray("siblings"))
        }
    }

    private fun parseFiles(modelId: String, siblings: JSONArray?): List<HuggingFaceFile> {
        if (siblings == null) return emptyList()
        return buildList {
            for (i in 0 until siblings.length()) {
                val s = siblings.optJSONObject(i) ?: continue
                val fname = s.optString("rfilename")
                if (fname.endsWith(".gguf", true) ||
                    fname.endsWith(".bin", true) ||
                    fname.endsWith(".onnx", true) ||
                    fname.endsWith(".pte", true) ||
                    fname.endsWith(".task", true)
                ) {
                    val bytes = s.optLong("size").takeIf { it > 0 }
                        ?: s.optJSONObject("lfs")?.optLong("size") ?: 0L
                    add(
                        HuggingFaceFile(
                            filename = fname,
                            sizeBytes = bytes,
                            sizeLabel = formatBytes(bytes),
                            estimatedRamGb = estimateRamGb(bytes, modelId),
                            downloadUrl = "https://huggingface.co/$modelId/resolve/main/$fname"
                        )
                    )
                }
            }
        }.sortedBy { if (it.filename.contains("Q4", true)) 0 else 1 }.take(12)
    }

    companion object {
        fun estimateRamGb(bytes: Long, modelId: String): Double {
            if (bytes > 0) {
                val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                return String.format(Locale.US, "%.2f", gb * 1.28 + 0.5).toDouble()
            }
            val match = Regex("(\\d+(?:\\.\\d+)?)b\\b", RegexOption.IGNORE_CASE).find(modelId)
            if (match != null) {
                val b = match.groupValues[1].toDoubleOrNull() ?: 3.0
                return String.format(Locale.US, "%.2f", b * 0.62 + 0.6).toDouble()
            }
            return 2.0
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "Unknown"
            val units = arrayOf("B", "KB", "MB", "GB", "TB")
            var v = bytes.toDouble()
            var i = 0
            while (v >= 1024 && i < units.lastIndex) {
                v /= 1024
                i++
            }
            return if (i == 0) "$bytes B" else String.format(Locale.US, "%.2f %s", v, units[i])
        }
    }
}
