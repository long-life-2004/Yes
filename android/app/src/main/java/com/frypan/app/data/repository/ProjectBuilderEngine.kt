package com.frypan.app.data.repository

import android.content.Context
import android.util.Base64
import com.frypan.app.data.model.AttachedFile
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.CloudAnalysis
import com.frypan.app.data.model.CloudOption
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.ProjectFile
import com.frypan.app.data.model.TargetDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ValidationIssue(
    val filePath: String,
    val message: String
)

class ProjectBuilderEngine(private val context: Context) {

    private val client = OkHttpClient()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /**
     * Automatically selects the ideal language & stack based on Target Device, Build Type,
     * and any technologies mentioned in the prompt — zero manual selection required!
     */
    fun autoSelectStack(prompt: String, buildType: BuildType, targetDevice: TargetDevice): String {
        val p = prompt.lowercase()
        val explicit = when {
            p.contains("flutter") || p.contains("dart") -> "Flutter (Dart)"
            p.contains("react native") -> "React Native (TypeScript)"
            p.contains("maui") || p.contains(".net") -> ".NET MAUI (C#)"
            p.contains("godot") || p.contains("gdscript") -> "GDScript (Godot 4)"
            p.contains("unity") -> "C# (Unity Engine)"
            p.contains("unreal") -> "C++ (Unreal Engine)"
            p.contains("objective-c") || p.contains("objc") -> "Objective-C"
            p.contains("swiftui") || p.contains("swift") -> "Swift / SwiftUI"
            p.contains("jetpack") || p.contains("compose") -> "Kotlin (Jetpack Compose)"
            p.contains("kotlin") -> "Kotlin (Android SDK)"
            p.contains("java ") -> "Java (Android SDK)"
            p.contains("ndk") || p.contains("c++") -> "C++ (NDK / Native)"
            p.contains("python") || p.contains("pygame") || p.contains("kivy") || p.contains("fastapi") -> "Python"
            p.contains("rust") -> "Rust + Native Wrapper"
            p.contains("golang") || Regex("\\bgo\\b").containsMatchIn(p) -> "Go + Mobile Client"
            p.contains("typescript") -> "TypeScript + Hybrid"
            p.contains("html") || p.contains("canvas") || p.contains("webgl") || p.contains("three.js") -> "HTML / CSS / JS"
            p.contains("php") -> "PHP + Mobile Client"
            p.contains("ruby") -> "Ruby + Mobile Client"
            p.contains("lua") || p.contains("love2d") -> "Lua + Mobile Engine"
            else -> null
        }
        if (explicit != null) return explicit

        return when (buildType) {
            BuildType.GAME -> when (targetDevice) {
                TargetDevice.ANDROID -> "Kotlin + HTML5/Canvas Physics Engine"
                TargetDevice.IOS -> "Swift / SpriteKit + HTML5 Preview"
                TargetDevice.BOTH -> "Flutter / HTML5 Canvas + Native Wrappers (Android & iOS)"
            }
            BuildType.APPLICATION -> when (targetDevice) {
                TargetDevice.ANDROID -> "Kotlin (Jetpack Compose) + Node.js API + SQLite"
                TargetDevice.IOS -> "Swift / SwiftUI + Node.js API + SQLite"
                TargetDevice.BOTH -> "Flutter (Dart) + Kotlin/Swift Targets + Node.js API"
            }
        }
    }

    fun analyzeCloudRequirement(prompt: String): CloudAnalysis {
        val reasons = mutableListOf<String>()
        val checks = listOf(
            Regex("\\b(firebase|supabase|mongodb|postgres|postgresql|mysql|dynamodb|firestore|aws|gcp|azure|cloud\\s*db|cloud\\s*database|hosting|deploy\\s*server|heroku|vercel|render)\\b", RegexOption.IGNORE_CASE)
                to "Your prompt explicitly requests a cloud database or remote hosting.",
            Regex("\\b(login|sign\\s*up|signup|multi[- ]?user|user\\s*accounts?|oauth|social\\s*network|followers?|friend\\s*list)\\b", RegexOption.IGNORE_CASE)
                to "Multi-user accounts & authentication require a cloud backend.",
            Regex("\\b(real[- ]?time\\s*chat|messaging\\s*app|group\\s*chat|multiplayer|online\\s*leaderboard|matchmaking|live\\s*sync|cloud\\s*sync)\\b", RegexOption.IGNORE_CASE)
                to "Real-time sync, online chat, or multiplayer requires cloud hosting.",
            Regex("\\b(e[- ]?commerce|payment|stripe|checkout|marketplace|booking\\s*system|delivery\\s*app|orders?)\\b", RegexOption.IGNORE_CASE)
                to "Payments, checkout, and shared inventory require a secure server & cloud DB."
        )
        checks.forEach { (rx, reason) ->
            if (rx.containsMatchIn(prompt)) reasons += reason
        }
        val options = if (reasons.isNotEmpty()) {
            listOf(
                CloudOption("supabase", "Supabase (PostgreSQL Cloud)", "Managed SQL DB, Auth & Realtime APIs"),
                CloudOption("firebase", "Firebase (Firestore Cloud)", "NoSQL cloud database, Auth & Hosting"),
                CloudOption("postgres", "Custom Backend + PostgreSQL", "Node/Python REST API + SQL schema"),
                CloudOption("local", "Run on Local Storage Instead", "Offline SQLite/Room on-device (no cloud needed)")
            )
        } else emptyList()

        return CloudAnalysis(requiresCloud = reasons.isNotEmpty(), reasons = reasons, options = options)
    }

    /**
     * Parses structured multi-file output emitted by powerful AI models:
     * <<<FILE: path/to/file.ext>>>
     * ...code...
     * <<<END_FILE>>>
     */
    fun parseAiFiles(aiText: String): List<ProjectFile> {
        val result = mutableListOf<ProjectFile>()
        val blockRegex = Regex("<<<FILE:\\s*([^>\\n]+?)\\s*>>>\\s*\\n([\\s\\S]*?)\\n?<<<END_FILE>>>")
        blockRegex.findAll(aiText).forEach { match ->
            val path = match.groupValues[1].trim().removePrefix("/").removePrefix("./")
            var body = match.groupValues[2]
            if (body.startsWith("```")) {
                body = body.substringAfter("\n").substringBeforeLast("```")
            }
            if (path.isNotBlank() && body.isNotBlank()) {
                result.add(ProjectFile(path, guessLang(path), body.trimEnd() + "\n"))
            }
        }
        if (result.isNotEmpty()) return result

        // Fallback: look for markdown headers or comments naming a file right before a code fence
        val fenceRegex = Regex("(?:###?\\s*`?([a-zA-Z0-9_./-]+\\.[a-zA-Z0-9]+)`?\\s*\\n)```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```")
        fenceRegex.findAll(aiText).forEach { match ->
            val path = match.groupValues[1].trim().removePrefix("/")
            val body = match.groupValues[2]
            if (path.isNotBlank() && body.isNotBlank()) {
                result.add(ProjectFile(path, guessLang(path), body.trimEnd() + "\n"))
            }
        }
        return result
    }

    fun extractNarration(aiText: String): String {
        val stripped = aiText
            .replace(Regex("<<<FILE:[\\s\\S]*?<<<END_FILE>>>"), "")
            .replace(Regex("```[\\s\\S]*?```"), "")
            .trim()
        return stripped.take(1800)
    }

    /**
     * Real static verification pass over generated project files so the autonomous
     * builder can detect syntax/JSON/SVG/manifest issues and self-repair them!
     */
    fun validateProjectFiles(files: List<ProjectFile>): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        files.forEach { file ->
            val lower = file.path.lowercase()
            if (file.content.isBlank()) {
                issues.add(ValidationIssue(file.path, "File is empty."))
                return@forEach
            }
            if (lower.endsWith(".json")) {
                val trimmed = file.content.trim()
                val ok = runCatching {
                    if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
                }.isSuccess
                if (!ok) issues.add(ValidationIssue(file.path, "Invalid JSON syntax."))
            }
            if (lower.endsWith(".svg")) {
                if (!file.content.contains("<svg") || !file.content.contains("</svg>")) {
                    issues.add(ValidationIssue(file.path, "SVG is missing <svg> or </svg> tags."))
                }
                if (!file.content.contains("viewBox=")) {
                    issues.add(ValidationIssue(file.path, "SVG missing viewBox for 1:1 scaling."))
                }
            }
            if (lower.endsWith("androidmanifest.xml")) {
                if (!file.content.contains("<manifest") || !file.content.contains("</manifest>")) {
                    issues.add(ValidationIssue(file.path, "AndroidManifest.xml missing root <manifest> tags."))
                }
            }
            if (lower.endsWith(".kt") || lower.endsWith(".java") || lower.endsWith(".js") || lower.endsWith(".ts") || lower.endsWith(".swift") || lower.endsWith(".dart") || lower.endsWith(".cs") || lower.endsWith(".cpp")) {
                val openB = file.content.count { it == '{' }
                val closeB = file.content.count { it == '}' }
                if (openB != closeB) {
                    issues.add(ValidationIssue(file.path, "Unbalanced curly braces: $openB '{' vs $closeB '}'."))
                }
            }
        }
        return issues
    }

    fun mergeFiles(base: List<ProjectFile>, updates: List<ProjectFile>): List<ProjectFile> {
        val map = linkedMapOf<String, ProjectFile>()
        base.forEach { map[it.path] = it }
        updates.forEach { map[it.path] = it }
        return map.values.toList()
    }

    fun generateSvgIcon(
        appName: String,
        prompt: String,
        buildType: BuildType,
        customLogoPrompt: String = ""
    ): String {
        val text = "$appName $prompt $customLogoPrompt".lowercase()
        val invert = text.contains("black background") || text.contains("dark background")
        val bg = if (invert) "#000000" else "#FFFFFF"
        val fg = if (invert) "#FFFFFF" else "#000000"
        val safe = appName.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val motif = when {
            buildType == BuildType.GAME && Regex("space|rocket|star|alien|shooter").containsMatchIn(text) -> """
                <path d="M256 88 L322 250 L292 250 L292 332 L220 332 L220 250 L190 250 Z" fill="$fg"/>
                <circle cx="256" cy="202" r="24" fill="$bg"/>
                <path d="M180 280 L144 358 L220 332 Z" fill="$fg"/>
                <path d="M332 280 L368 358 L292 332 Z" fill="$fg"/>
                <path d="M228 352 L256 420 L284 352 Z" fill="$fg"/>
            """.trimIndent()

            buildType == BuildType.GAME && Regex("ball|brick|bounce|pong|soccer").containsMatchIn(text) -> """
                <rect x="110" y="106" width="84" height="36" rx="8" fill="$fg"/>
                <rect x="214" y="106" width="84" height="36" rx="8" fill="$fg"/>
                <rect x="318" y="106" width="84" height="36" rx="8" fill="$fg"/>
                <circle cx="256" cy="252" r="46" fill="$fg"/>
                <rect x="136" y="366" width="240" height="36" rx="18" fill="$fg"/>
            """.trimIndent()

            buildType == BuildType.GAME -> """
                <rect x="86" y="156" width="340" height="200" rx="82" fill="$fg"/>
                <rect x="158" y="218" width="26" height="76" rx="8" fill="$bg"/>
                <rect x="133" y="243" width="76" height="26" rx="8" fill="$bg"/>
                <circle cx="330" cy="238" r="18" fill="$bg"/>
                <circle cx="366" cy="274" r="18" fill="$bg"/>
            """.trimIndent()

            Regex("chat|message|social|mail").containsMatchIn(text) -> """
                <rect x="96" y="118" width="320" height="224" rx="56" fill="$fg"/>
                <path d="M188 338 L156 410 L264 338 Z" fill="$fg"/>
                <circle cx="192" cy="230" r="20" fill="$bg"/>
                <circle cx="256" cy="230" r="20" fill="$bg"/>
                <circle cx="320" cy="230" r="20" fill="$bg"/>
            """.trimIndent()

            Regex("music|audio|sound|beat|radio").containsMatchIn(text) -> """
                <rect x="120" y="206" width="40" height="100" rx="20" fill="$fg"/>
                <rect x="184" y="138" width="40" height="236" rx="20" fill="$fg"/>
                <rect x="248" y="176" width="40" height="160" rx="20" fill="$fg"/>
                <rect x="312" y="116" width="40" height="280" rx="20" fill="$fg"/>
                <rect x="376" y="220" width="28" height="72" rx="14" fill="$fg"/>
            """.trimIndent()

            Regex("wallet|bank|money|finance|expense|budget|pay|shop").containsMatchIn(text) -> """
                <rect x="96" y="146" width="320" height="220" rx="34" fill="$fg"/>
                <rect x="96" y="198" width="320" height="32" fill="$bg"/>
                <rect x="140" y="278" width="96" height="28" rx="10" fill="$bg"/>
                <circle cx="348" cy="292" r="22" fill="$bg"/>
            """.trimIndent()

            Regex("task|todo|note|habit|calendar|check").containsMatchIn(text) -> """
                <rect x="116" y="106" width="280" height="300" rx="42" fill="none" stroke="$fg" stroke-width="28"/>
                <path d="M182 256 L232 308 L334 198" fill="none" stroke="$fg" stroke-width="32" stroke-linecap="round" stroke-linejoin="round"/>
            """.trimIndent()

            Regex("calc|math|convert|meter|tool").containsMatchIn(text) -> """
                <rect x="116" y="88" width="280" height="336" rx="40" fill="$fg"/>
                <rect x="152" y="128" width="208" height="68" rx="16" fill="$bg"/>
                <circle cx="184" cy="252" r="22" fill="$bg"/>
                <circle cx="256" cy="252" r="22" fill="$bg"/>
                <circle cx="328" cy="252" r="22" fill="$bg"/>
                <circle cx="184" cy="324" r="22" fill="$bg"/>
                <circle cx="256" cy="324" r="22" fill="$bg"/>
                <rect x="306" y="302" width="44" height="72" rx="22" fill="$bg"/>
            """.trimIndent()

            Regex("pan|fry|cook|food|recipe").containsMatchIn(text) -> """
                <path d="M336 196 L432 132 C446 122 464 134 456 150 L446 164 L356 226 Z" fill="$fg"/>
                <ellipse cx="222" cy="272" rx="144" ry="116" transform="rotate(-14 222 272)" fill="$fg"/>
                <ellipse cx="218" cy="256" rx="122" ry="94" transform="rotate(-14 218 256)" fill="$bg"/>
                <path d="M182 224 L138 256 L182 288 L182 270 L160 256 L182 242 Z" fill="$fg"/>
                <path d="M254 224 L298 256 L254 288 L254 270 L276 256 L254 242 Z" fill="$fg"/>
                <path d="M232 200 L194 260 L220 260 L204 312 L246 248 L218 248 Z" fill="$fg"/>
            """.trimIndent()

            else -> {
                val letter = (appName.trim().firstOrNull() ?: 'F').uppercaseChar()
                """
                    <rect x="92" y="92" width="328" height="328" rx="76" fill="$fg"/>
                    <text x="256" y="314" text-anchor="middle" font-family="sans-serif" font-weight="900" font-size="196" fill="$bg">$letter</text>
                """.trimIndent()
            }
        }

        return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512" role="img" aria-label="$safe">
  <rect width="512" height="512" rx="96" fill="$bg"/>
  <rect x="12" y="12" width="488" height="488" rx="86" fill="none" stroke="$fg" stroke-width="8"/>
  $motif
</svg>"""
    }

    fun buildProject(
        requestedName: String,
        prompt: String,
        buildType: BuildType,
        targetDevice: TargetDevice,
        detectedStack: String,
        storageMode: String,
        cloudProvider: String?,
        cloudReason: String?,
        customLogoPrompt: String,
        attachment: AttachedFile? = null,
        aiGeneratedFiles: List<ProjectFile> = emptyList(),
        aiImplementationNotes: String = "",
        narration: String = ""
    ): GeneratedProject {
        val name = requestedName.trim().ifBlank { deriveName(prompt, buildType, attachment) }
        val slug = slugify(name)
        val pkg = "com.frypan.generated.${slug.replace("-", "").ifBlank { "app" }}"
        val svg = generateSvgIcon(name, prompt, buildType, customLogoPrompt)
        val previewHtml = buildPreviewHtml(name, buildType, prompt)

        val baseFiles = mutableListOf(
            ProjectFile(
                path = "README.md",
                language = "markdown",
                content = buildString {
                    appendLine("# $name")
                    appendLine()
                    appendLine("Built with **Fry Pan Autonomous AI App & Game Builder**.")
                    appendLine()
                    appendLine("- Type: **${buildType.label}**")
                    appendLine("- Target: **${targetDevice.label}**")
                    appendLine("- Auto-Selected Stack: **$detectedStack**")
                    appendLine("- Storage: **${if (storageMode == "cloud") "Cloud (${cloudProvider ?: "Configured"})" else "Local On-Device (SQLite)"}**")
                    if (attachment != null) appendLine("- Upgraded from upload: **${attachment.name}** (${attachment.summary})")
                    appendLine()
                    appendLine("## Prompt")
                    appendLine(prompt)
                }
            ),
            ProjectFile("assets/icon/app_icon.svg", "svg", svg),
            ProjectFile("frontend/preview/index.html", "html", previewHtml),
            ProjectFile(
                "api/endpoints.json",
                "json",
                """
                {
                  "app": "$name",
                  "stack": "$detectedStack",
                  "storage": "$storageMode",
                  "cloudProvider": ${cloudProvider?.let { "\"$it\"" } ?: "null"},
                  "endpoints": [
                    { "method": "GET", "path": "/api/health" },
                    { "method": "GET", "path": "/api/items" },
                    { "method": "POST", "path": "/api/items" },
                    { "method": "DELETE", "path": "/api/items/:id" }
                  ]
                }
                """.trimIndent()
            ),
            ProjectFile(
                "database/schema.sql",
                "sql",
                if (storageMode == "cloud") {
                    "-- Cloud DB Schema (${cloudProvider ?: "PostgreSQL"})\nCREATE TABLE IF NOT EXISTS items (\n  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),\n  title TEXT NOT NULL,\n  data JSONB DEFAULT '{}'::jsonb,\n  created_at TIMESTAMPTZ DEFAULT NOW()\n);\n"
                } else {
                    "-- Local On-Device SQLite Schema\nCREATE TABLE IF NOT EXISTS items (\n  id INTEGER PRIMARY KEY AUTOINCREMENT,\n  title TEXT NOT NULL,\n  data TEXT DEFAULT '{}',\n  created_at INTEGER NOT NULL\n);\n"
                }
            ),
            ProjectFile(
                "backend/server.js",
                "javascript",
                """
                import express from 'express';
                import cors from 'cors';
                const app = express();
                app.use(cors());
                app.use(express.json());
                const items = [];
                app.get('/api/health', (_, res) => res.json({ ok: true, app: '$name', storage: '$storageMode' }));
                app.get('/api/items', (_, res) => res.json(items));
                app.post('/api/items', (req, res) => {
                  const item = { id: Date.now(), title: req.body?.title || 'Item' };
                  items.unshift(item);
                  res.status(201).json(item);
                });
                app.delete('/api/items/:id', (req, res) => {
                  const idx = items.findIndex(i => String(i.id) === req.params.id);
                  if (idx >= 0) items.splice(idx, 1);
                  res.json({ deleted: idx >= 0 });
                });
                app.listen(process.env.PORT || 3000, '0.0.0.0');
                """.trimIndent()
            )
        )

        if (targetDevice == TargetDevice.ANDROID || targetDevice == TargetDevice.BOTH) {
            baseFiles += listOf(
                ProjectFile(
                    "android/app/src/main/AndroidManifest.xml",
                    "xml",
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                      <uses-permission android:name="android.permission.INTERNET" />
                      <application android:label="$name" android:theme="@android:style/Theme.Material.Light.NoActionBar">
                        <activity android:name=".MainActivity" android:exported="true">
                          <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                          </intent-filter>
                        </activity>
                      </application>
                    </manifest>
                    """.trimIndent()
                ),
                ProjectFile(
                    "android/app/src/main/java/${pkg.replace('.', '/')}/MainActivity.kt",
                    "kotlin",
                    """
                    package $pkg

                    import android.os.Bundle
                    import android.webkit.WebView
                    import android.webkit.WebViewClient
                    import androidx.activity.ComponentActivity

                    class MainActivity : ComponentActivity() {
                        override fun onCreate(savedInstanceState: Bundle?) {
                            super.onCreate(savedInstanceState)
                            val webView = WebView(this).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = WebViewClient()
                                loadUrl("file:///android_asset/index.html")
                            }
                            setContentView(webView)
                        }
                    }
                    """.trimIndent()
                ),
                ProjectFile("android/app/src/main/assets/index.html", "html", previewHtml),
                ProjectFile(
                    ".github/workflows/build-apk.yml",
                    "yaml",
                    """
                    name: Build $name APK
                    on:
                      push:
                        branches: [main]
                      workflow_dispatch:
                    permissions:
                      contents: write
                    jobs:
                      build:
                        runs-on: ubuntu-latest
                        steps:
                          - uses: actions/checkout@v4
                          - uses: actions/setup-java@v4
                            with:
                              distribution: temurin
                              java-version: '17'
                          - uses: gradle/actions/setup-gradle@v4
                            with:
                              gradle-version: '8.10.2'
                          - run: gradle assembleDebug
                            working-directory: android
                          - uses: actions/upload-artifact@v4
                            with:
                              name: $slug-apk
                              path: android/app/build/outputs/apk/debug/*.apk
                    """.trimIndent()
                )
            )
        }

        if (targetDevice == TargetDevice.IOS || targetDevice == TargetDevice.BOTH) {
            baseFiles += ProjectFile(
                "ios/$slug/ContentView.swift",
                "swift",
                """
                import SwiftUI

                struct ContentView: View {
                    var body: some View {
                        VStack(alignment: .leading, spacing: 12) {
                            Text("$name").font(.largeTitle.bold())
                            Text("Built for ${targetDevice.label} ($detectedStack)")
                            Text("Storage: $storageMode")
                        }
                        .padding()
                        .background(Color.white)
                        .foregroundColor(.black)
                    }
                }
                """.trimIndent()
            )
        }

        // Start with uploaded ZIP/APK extracted source files if upgrading an existing project!
        var merged = if (attachment != null && attachment.extractedFiles.isNotEmpty()) {
            mergeFiles(baseFiles, attachment.extractedFiles)
        } else {
            baseFiles
        }

        // Overlay REAL AI-generated files directly into the project tree!
        if (aiGeneratedFiles.isNotEmpty()) {
            merged = mergeFiles(merged, aiGeneratedFiles)
        }

        if (aiImplementationNotes.isNotBlank()) {
            merged = mergeFiles(
                merged,
                listOf(ProjectFile("docs/AI_PLAN_AND_NOTES.md", "markdown", aiImplementationNotes))
            )
        }

        if (attachment?.kind == "apk") {
            merged = mergeFiles(
                merged,
                listOf(ProjectFile("docs/APK_STATIC_ANALYSIS.md", "markdown", attachment.textContent))
            )
        }

        return GeneratedProject(
            id = UUID.randomUUID().toString(),
            name = name,
            prompt = prompt,
            buildType = buildType,
            targetDevice = targetDevice,
            language = detectedStack,
            storageMode = storageMode,
            cloudProvider = if (storageMode == "cloud") cloudProvider else null,
            cloudReason = cloudReason,
            svgIcon = svg,
            files = merged,
            narration = narration
        )
    }

    suspend fun exportProjectZip(project: GeneratedProject): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = slugify(project.name)
        val zipFile = File(dir, "$safeName-source.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            project.files.forEach { file ->
                zos.putNextEntry(ZipEntry(file.path))
                zos.write(file.content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        zipFile
    }

    suspend fun exportSvgIcon(project: GeneratedProject): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${slugify(project.name)}-icon-1x1.svg")
        file.writeText(project.svgIcon, Charsets.UTF_8)
        file
    }

    suspend fun pushProjectToGithubAndBuildApk(
        token: String,
        repoSlug: String,
        project: GeneratedProject
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val parts = repoSlug.trim().split("/")
        require(parts.size == 2) { "GitHub repo must be in format owner/repo" }
        val owner = parts[0]
        val repo = parts[1]
        val safeDir = slugify(project.name)

        project.files.forEach { pf ->
            val path = if (pf.path.startsWith(".github/")) pf.path else "generated/$safeDir/${pf.path}"
            val apiUrl = "https://api.github.com/repos/$owner/$repo/contents/$path"
            var sha: String? = null
            val getReq = Request.Builder().url(apiUrl)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(getReq).execute().use { r ->
                if (r.isSuccessful) {
                    sha = runCatching { JSONObject(r.body?.string().orEmpty()).optString("sha") }.getOrNull()
                }
            }
            val payload = JSONObject()
                .put("message", "Fry Pan: build ${project.name} ($path)")
                .put("content", Base64.encodeToString(pf.content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                .apply { if (!sha.isNullOrBlank()) put("sha", sha) }
            val putReq = Request.Builder().url(apiUrl)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
                .put(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(putReq).execute().use { r ->
                if (!r.isSuccessful) {
                    throw IllegalStateException("GitHub upload failed for $path (HTTP ${r.code})")
                }
            }
        }
        val repoUrl = "https://github.com/$owner/$repo"
        val releaseUrl = "https://github.com/$owner/$repo/releases/latest"
        repoUrl to releaseUrl
    }

    private fun guessLang(path: String): String = when {
        path.endsWith(".kt") || path.endsWith(".kts") -> "kotlin"
        path.endsWith(".java") -> "java"
        path.endsWith(".swift") -> "swift"
        path.endsWith(".m") || path.endsWith(".mm") -> "objc"
        path.endsWith(".dart") -> "dart"
        path.endsWith(".ts") || path.endsWith(".tsx") -> "typescript"
        path.endsWith(".js") || path.endsWith(".jsx") -> "javascript"
        path.endsWith(".py") -> "python"
        path.endsWith(".cs") -> "csharp"
        path.endsWith(".cpp") || path.endsWith(".h") || path.endsWith(".c") -> "cpp"
        path.endsWith(".gd") -> "gdscript"
        path.endsWith(".rs") -> "rust"
        path.endsWith(".go") -> "go"
        path.endsWith(".html") -> "html"
        path.endsWith(".css") -> "css"
        path.endsWith(".xml") -> "xml"
        path.endsWith(".svg") -> "svg"
        path.endsWith(".json") -> "json"
        path.endsWith(".sql") -> "sql"
        path.endsWith(".yml") || path.endsWith(".yaml") -> "yaml"
        path.endsWith(".md") -> "markdown"
        else -> "text"
    }

    private fun slugify(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(36).ifBlank { "frypan-app" }

    private fun deriveName(prompt: String, type: BuildType, attachment: AttachedFile?): String {
        if (attachment != null && (attachment.kind == "zip" || attachment.kind == "apk")) {
            val base = attachment.name.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9]+"), " ").trim()
            if (base.isNotBlank()) return "$base Upgraded"
        }
        val cleaned = prompt
            .replace(Regex("^(build|create|make|develop|generate|upgrade|fix)\\s+(me\\s+)?(an?|the)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(android|ios|app|application|game|with|for)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val words = cleaned.split(" ").filter { it.isNotBlank() }.take(3)
        if (words.isEmpty()) return if (type == BuildType.GAME) "FryPanGame" else "FryPanApp"
        return words.joinToString(" ") { it.replaceFirstChar { c -> c.uppercaseChar() } }
    }

    private fun buildPreviewHtml(name: String, buildType: BuildType, prompt: String): String {
        val safePrompt = prompt.take(140).replace("<", "&lt;")
        return if (buildType == BuildType.GAME) {
            """<!doctype html><html><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no"/>
<style>*{box-sizing:border-box;margin:0;padding:0}body{background:#fff;color:#000;font-family:sans-serif;display:flex;flex-direction:column;align-items:center;padding:12px}
header{width:100%;max-width:360px;display:flex;justify-content:space-between;border-bottom:2px solid #000;padding-bottom:6px;margin-bottom:10px}
canvas{border:2px solid #000;background:#fff;touch-action:none}button{background:#000;color:#fff;border:none;padding:8px 18px;font-weight:700;margin-top:10px}</style></head>
<body><header><b>$name</b><span id="s">SCORE: 0</span></header>
<canvas id="c" width="330" height="360"></canvas>
<button onclick="reset()">Restart</button>
<script>
const c=document.getElementById('c'),x=c.getContext('2d'),sEl=document.getElementById('s');
let s=0,px=120,pw=90,b={x:165,y:250,vx:2.8,vy:-3.2,r:8},br=[];
function reset(){s=0;sEl.textContent='SCORE: 0';b={x:165,y:250,vx:2.8,vy:-3.2,r:8};br=[];for(let r=0;r<4;r++)for(let col=0;col<5;col++)br.push({x:15+col*62,y:26+r*26,w:54,h:18,a:1});}
function mv(cx){const rt=c.getBoundingClientRect();px=Math.max(0,Math.min(c.width-pw,(cx-rt.left)*(c.width/rt.width)-pw/2));}
c.addEventListener('pointermove',e=>mv(e.clientX));c.addEventListener('pointerdown',e=>mv(e.clientX));
function loop(){x.clearRect(0,0,c.width,c.height);b.x+=b.vx;b.y+=b.vy;
if(b.x<b.r||b.x>c.width-b.r)b.vx*=-1;if(b.y<b.r)b.vy*=-1;
if(b.y+b.r>=328&&b.y-b.r<=340&&b.x>=px&&b.x<=px+pw&&b.vy>0){b.vx=((b.x-(px+pw/2))/(pw/2))*4;b.vy=-Math.abs(b.vy);}
if(b.y>c.height+16)reset();
for(const k of br){if(!k.a)continue;if(b.x+b.r>k.x&&b.x-b.r<k.x+k.w&&b.y+b.r>k.y&&b.y-b.r<k.y+k.h){k.a=0;b.vy*=-1;s+=10;sEl.textContent='SCORE: '+s;}x.fillRect(k.x,k.y,k.w,k.h);}
x.fillRect(px,328,pw,10);x.beginPath();x.arc(b.x,b.y,b.r,0,6.28);x.fill();requestAnimationFrame(loop);}
reset();loop();</script></body></html>"""
        } else {
            """<!doctype html><html><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1"/>
<style>*{box-sizing:border-box;margin:0;padding:0}body{background:#fff;color:#000;font-family:sans-serif;padding:16px}
header{border-bottom:2px solid #000;padding-bottom:8px;margin-bottom:12px}p{font-size:12px;color:#444;margin-top:4px}
form{display:flex;gap:8px;margin-bottom:12px}input{flex:1;border:2px solid #000;padding:8px;background:#fff;color:#000}
button{background:#000;color:#fff;border:none;padding:8px 14px;font-weight:700}li{list-style:none;border:1.5px solid #000;padding:8px;margin-bottom:6px;display:flex;justify-content:space-between}</style></head>
<body><header><h3>$name</h3><p>$safePrompt</p></header>
<form id="f"><input id="i" placeholder="Add entry..." required/><button>Add</button></form>
<ul id="l"></ul><script>
const k='fp_${slugify(name)}';let a=JSON.parse(localStorage.getItem(k)||'["Local storage active"]');
function r(){const u=document.getElementById('l');u.innerHTML='';a.forEach((v,idx)=>{const li=document.createElement('li');const s=document.createElement('span');s.textContent=v;const b=document.createElement('button');b.textContent='×';b.onclick=()=>{a.splice(idx,1);sv();};li.append(s,b);u.append(li);});}
function sv(){localStorage.setItem(k,JSON.stringify(a));r();}
document.getElementById('f').onsubmit=e=>{e.preventDefault();const v=document.getElementById('i').value.trim();if(!v)return;a.unshift(v);document.getElementById('i').value='';sv();};r();</script></body></html>"""
        }
    }
}
