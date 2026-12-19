package com.frypan.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.frypan.app.data.model.AttachedFile
import com.frypan.app.data.model.ProjectFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * Reads & analyzes ANY file picked from Android Gallery or File Manager:
 * Images, ZIP project archives, APK packages (static structure inspection),
 * source code, JSON, XML, HTML, SQL, Markdown, and arbitrary documents.
 */
class FileAnalyzerEngine(private val context: Context) {

    suspend fun readUri(uri: Uri): AttachedFile = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val mime = cr.getType(uri) ?: "application/octet-stream"
        var name = "uploaded_file"
        var size = 0L

        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0) name = c.getString(nIdx) ?: name
                if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
            }
        }

        val lower = name.lowercase()
        val isImage = mime.startsWith("image/") || lower.endsWithAny(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")
        val isZip = mime.contains("zip") || lower.endsWith(".zip") || lower.endsWith(".jar")
        val isApk = lower.endsWith(".apk") || lower.endsWith(".aab") || mime == "application/vnd.android.package-archive"

        val bytes = cr.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            val maxBytes = 40 * 1024 * 1024 // Guard against OOM on huge binary files
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                if (total + read > maxBytes) break
                out.write(buf, 0, read)
                total += read
            }
            out.toByteArray()
        } ?: ByteArray(0)
        if (size <= 0L) size = bytes.size.toLong()

        when {
            isImage -> {
                val b64 = encodeImageBytesToBase64(bytes)
                AttachedFile(
                    name = name,
                    mimeType = mime,
                    kind = "image",
                    sizeBytes = size,
                    summary = "Image attached (${formatSize(size)})",
                    imageBase64 = b64
                )
            }

            isApk -> analyzeApk(name, mime, bytes)

            isZip -> analyzeZip(name, mime, bytes)

            isLikelyText(bytes, lower) -> {
                val text = String(bytes, Charsets.UTF_8)
                val lang = guessLanguage(lower)
                AttachedFile(
                    name = name,
                    mimeType = mime,
                    kind = "code",
                    sizeBytes = size,
                    summary = "Readable $lang file (${text.lines().size} lines, ${formatSize(size)})",
                    textContent = text.take(40_000),
                    extractedFiles = listOf(ProjectFile(path = name, language = lang, content = text.take(80_000)))
                )
            }

            else -> {
                val hexPreview = bytes.take(64).joinToString(" ") { "%02X".format(it) }
                AttachedFile(
                    name = name,
                    mimeType = mime,
                    kind = "binary",
                    sizeBytes = size,
                    summary = "Binary file (${formatSize(size)}, MIME: $mime)",
                    textContent = "Binary file: $name\nSize: $size bytes\nMIME: $mime\nHeader bytes (hex): $hexPreview"
                )
            }
        }
    }

    private fun analyzeZip(name: String, mime: String, bytes: ByteArray): AttachedFile {
        val entries = mutableListOf<String>()
        val extracted = mutableListOf<ProjectFile>()
        val stackHints = mutableSetOf<String>()
        var totalTextChars = 0

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val path = entry.name
                        entries.add(path)
                        val lower = path.lowercase()
                        detectStackHints(lower, stackHints)

                        if (extracted.size < 60 && isLikelyTextExtension(lower) && totalTextChars < 90_000) {
                            val data = zis.readBytes()
                            if (data.size <= 120_000) {
                                val text = String(data, Charsets.UTF_8)
                                extracted.add(ProjectFile(path, guessLanguage(lower), text))
                                totalTextChars += text.length
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }

        val summaryText = buildString {
            appendLine("=== UPLOADED ZIP PROJECT: $name ===")
            appendLine("Total files: ${entries.size} | Size: ${formatSize(bytes.size.toLong())}")
            if (stackHints.isNotEmpty()) appendLine("Detected tech stack: ${stackHints.joinToString(", ")}")
            appendLine("File tree (first 120):")
            entries.take(120).forEach { appendLine("  - $it") }
            if (entries.size > 120) appendLine("  ... (+${entries.size - 120} more files)")
            appendLine()
            appendLine("=== READABLE SOURCE FILES (${extracted.size}) ===")
            extracted.take(20).forEach { pf ->
                appendLine("--- FILE: ${pf.path} (${pf.language}) ---")
                appendLine(pf.content.take(3500))
                appendLine()
            }
        }

        return AttachedFile(
            name = name,
            mimeType = mime,
            kind = "zip",
            sizeBytes = bytes.size.toLong(),
            summary = "ZIP project: ${entries.size} files (${stackHints.ifEmpty { setOf("multi-file") }.joinToString(", ")})",
            textContent = summaryText,
            extractedFiles = extracted
        )
    }

    private fun analyzeApk(name: String, mime: String, bytes: ByteArray): AttachedFile {
        val entries = mutableListOf<String>()
        val dexFiles = mutableListOf<String>()
        val nativeAbis = mutableSetOf<String>()
        val extractedAssets = mutableListOf<ProjectFile>()
        val frameworkHints = mutableSetOf<String>()
        val manifestStrings = mutableSetOf<String>()
        var hasV1Sig = false

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val path = entry.name
                        val lower = path.lowercase()
                        entries.add(path)

                        when {
                            lower.endsWith(".dex") -> dexFiles.add(path)
                            lower.startsWith("lib/") && lower.endsWith(".so") -> {
                                val abi = path.split('/').getOrNull(1)
                                if (!abi.isNullOrBlank()) nativeAbis.add(abi)
                                if (lower.contains("libflutter")) frameworkHints.add("Flutter (Dart)")
                                if (lower.contains("libreactnative") || lower.contains("libhermes")) frameworkHints.add("React Native")
                                if (lower.contains("libunity")) frameworkHints.add("Unity Engine (C#)")
                                if (lower.contains("libgodot")) frameworkHints.add("Godot Engine (GDScript/C#)")
                                if (lower.contains("libmonodroid")) frameworkHints.add(".NET MAUI / Xamarin (C#)")
                                if (lower.contains("libpython")) frameworkHints.add("Python (Kivy/Chaquopy)")
                            }
                            lower.startsWith("meta-inf/") && (lower.endsWith(".rsa") || lower.endsWith(".dsa") || lower.endsWith(".ec")) -> hasV1Sig = true
                            lower == "androidmanifest.xml" -> {
                                val raw = zis.readBytes()
                                extractPrintableStrings(raw).forEach { s ->
                                    if (s.contains("android.permission.") || s.startsWith("com.") || s.startsWith("org.")) {
                                        manifestStrings.add(s)
                                    }
                                }
                            }
                            lower.startsWith("assets/") && isLikelyTextExtension(lower) && extractedAssets.size < 15 -> {
                                val data = zis.readBytes()
                                if (data.size <= 80_000) {
                                    extractedAssets.add(ProjectFile(path, guessLanguage(lower), String(data, Charsets.UTF_8)))
                                }
                                if (lower.endsWith(".html") || lower.endsWith(".js")) frameworkHints.add("Hybrid WebView / HTML5")
                                if (lower.contains("flutter_assets")) frameworkHints.add("Flutter (Dart)")
                                if (lower.contains("index.android.bundle")) frameworkHints.add("React Native JS Bundle")
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }

        if (frameworkHints.isEmpty()) frameworkHints.add("Native Android (Kotlin / Java)")

        val report = buildString {
            appendLine("=== STATIC APK ANALYSIS REPORT: $name ===")
            appendLine("APK Size: ${formatSize(bytes.size.toLong())} | Total entries: ${entries.size}")
            appendLine("Detected Tech Stack: ${frameworkHints.joinToString(", ")}")
            appendLine("DEX Bytecode files (${dexFiles.size}): ${dexFiles.joinToString(", ").ifBlank { "none" }}")
            appendLine("Native CPU ABIs: ${nativeAbis.joinToString(", ").ifBlank { "Pure JVM/DEX (universal)" }}")
            appendLine("Legacy v1 signature present: $hasV1Sig")
            appendLine()
            val perms = manifestStrings.filter { it.startsWith("android.permission.") }.sorted()
            if (perms.isNotEmpty()) {
                appendLine("Permissions detected (${perms.size}):")
                perms.take(30).forEach { appendLine("  - $it") }
            }
            val pkgs = manifestStrings.filter { !it.startsWith("android.permission.") }.take(25)
            if (pkgs.isNotEmpty()) {
                appendLine("Package / Component identifiers:")
                pkgs.forEach { appendLine("  - $it") }
            }
            if (extractedAssets.isNotEmpty()) {
                appendLine()
                appendLine("Readable assets (${extractedAssets.size}):")
                extractedAssets.take(8).forEach { pf ->
                    appendLine("--- ASSET: ${pf.path} ---")
                    appendLine(pf.content.take(2000))
                }
            }
            appendLine()
            appendLine("Sample entries (first 60):")
            entries.take(60).forEach { appendLine("  - $it") }
        }

        return AttachedFile(
            name = name,
            mimeType = mime,
            kind = "apk",
            sizeBytes = bytes.size.toLong(),
            summary = "APK: ${frameworkHints.joinToString(", ")} · ${dexFiles.size} DEX · ${formatSize(bytes.size.toLong())}",
            textContent = report,
            extractedFiles = extractedAssets
        )
    }

    private fun extractPrintableStrings(bytes: ByteArray): List<String> {
        val out = mutableListOf<String>()
        // Extract ASCII strings
        val sb = StringBuilder()
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c in 32..126) sb.append(c.toChar())
            else {
                if (sb.length >= 6) out.add(sb.toString())
                sb.clear()
            }
        }
        // Extract UTF-16LE strings (Android binary XML stores string pool in UTF-16LE)
        val u16 = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            if (hi == 0 && lo in 32..126) {
                u16.append(lo.toChar())
            } else {
                if (u16.length >= 6) out.add(u16.toString())
                u16.clear()
            }
            i += 2
        }
        return out.distinct().take(250)
    }

    private fun detectStackHints(lower: String, hints: MutableSet<String>) {
        when {
            lower.endsWith(".kt") -> hints.add("Kotlin")
            lower.endsWith(".java") -> hints.add("Java")
            lower.endsWith(".swift") -> hints.add("Swift")
            lower.endsWith(".m") || lower.endsWith(".mm") -> hints.add("Objective-C")
            lower.endsWith(".dart") -> hints.add("Flutter/Dart")
            lower.endsWith(".tsx") || lower.endsWith(".ts") -> hints.add("TypeScript")
            lower.endsWith(".jsx") -> hints.add("React/React Native")
            lower.endsWith(".js") || lower.endsWith(".mjs") -> hints.add("JavaScript")
            lower.endsWith(".py") -> hints.add("Python")
            lower.endsWith(".cs") -> hints.add("C#")
            lower.endsWith(".cpp") || lower.endsWith(".hpp") || lower.endsWith(".cc") -> hints.add("C++")
            lower.endsWith(".gd") -> hints.add("GDScript/Godot")
            lower.endsWith(".rs") -> hints.add("Rust")
            lower.endsWith(".go") -> hints.add("Go")
            lower.endsWith(".php") -> hints.add("PHP")
            lower.endsWith(".rb") -> hints.add("Ruby")
            lower.endsWith(".lua") -> hints.add("Lua")
            lower.endsWith("pubspec.yaml") -> hints.add("Flutter")
            lower.endsWith("build.gradle.kts") || lower.endsWith("build.gradle") -> hints.add("Gradle/Android")
            lower.endsWith("package.json") -> hints.add("Node.js")
        }
    }

    private fun isLikelyTextExtension(lower: String): Boolean = lower.endsWithAny(
        ".kt", ".java", ".xml", ".json", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".jsx",
        ".html", ".htm", ".css", ".scss", ".py", ".dart", ".swift", ".m", ".mm", ".h",
        ".c", ".cpp", ".cc", ".hpp", ".cs", ".gd", ".rs", ".go", ".php", ".rb", ".lua",
        ".sql", ".md", ".txt", ".yml", ".yaml", ".toml", ".gradle", ".kts", ".pro",
        ".properties", ".sh", ".bat", ".env", ".svg", ".csv"
    )

    private fun isLikelyText(bytes: ByteArray, lower: String): Boolean {
        if (isLikelyTextExtension(lower)) return true
        if (bytes.isEmpty()) return true
        val sample = bytes.take(1024)
        val nonPrintable = sample.count { b ->
            val v = b.toInt() and 0xFF
            v == 0 || (v < 9) || (v in 14..31)
        }
        return nonPrintable < sample.size * 0.05
    }

    private fun guessLanguage(lower: String): String = when {
        lower.endsWith(".kt") || lower.endsWith(".kts") -> "kotlin"
        lower.endsWith(".java") -> "java"
        lower.endsWith(".swift") -> "swift"
        lower.endsWith(".m") || lower.endsWith(".mm") -> "objc"
        lower.endsWith(".dart") -> "dart"
        lower.endsWith(".ts") || lower.endsWith(".tsx") -> "typescript"
        lower.endsWith(".js") || lower.endsWith(".jsx") || lower.endsWith(".mjs") -> "javascript"
        lower.endsWith(".py") -> "python"
        lower.endsWith(".cs") -> "csharp"
        lower.endsWith(".cpp") || lower.endsWith(".cc") || lower.endsWith(".c") || lower.endsWith(".h") -> "cpp"
        lower.endsWith(".gd") -> "gdscript"
        lower.endsWith(".rs") -> "rust"
        lower.endsWith(".go") -> "go"
        lower.endsWith(".html") || lower.endsWith(".htm") -> "html"
        lower.endsWith(".css") || lower.endsWith(".scss") -> "css"
        lower.endsWith(".xml") -> "xml"
        lower.endsWith(".svg") -> "svg"
        lower.endsWith(".json") -> "json"
        lower.endsWith(".sql") -> "sql"
        lower.endsWith(".yml") || lower.endsWith(".yaml") -> "yaml"
        lower.endsWith(".md") -> "markdown"
        else -> "text"
    }

    private fun encodeImageBytesToBase64(bytes: ByteArray): String? = runCatching {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
        val maxSide = 1024
        val ratio = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
        val scaled = if (ratio < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
        } else bmp
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    private fun String.endsWithAny(vararg suffixes: String): Boolean = suffixes.any { this.endsWith(it) }

    private fun formatSize(bytes: Long): String = HuggingFaceRepository.formatBytes(bytes)
}
