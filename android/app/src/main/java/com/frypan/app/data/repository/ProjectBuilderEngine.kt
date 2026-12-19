package com.frypan.app.data.repository

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
     * Most apps & games do NOT need an API or backend server.
     * Return true ONLY when the prompt genuinely requires external APIs, auth, server logic, or cloud sync.
     */
    fun needsBackendAndApi(prompt: String): Boolean {
        val rx = Regex(
            "\\b(api\\s*key|rest\\s*api|graphql|backend|express|fastapi|django|flask|node\\.?js\\s*server|server[- ]?side|webhook|oauth|login|sign\\s*up|signup|auth|authentication|multi[- ]?user|cloud\\s*db|cloud\\s*database|firebase|supabase|mongodb|postgres|postgresql|mysql|firestore|stripe|payment|checkout|marketplace|multiplayer|real[- ]?time\\s*chat|online\\s*leaderboard|live\\s*weather|fetch\\s*from\\s*api|custom\\s*api|external\\s*api|admin\\s*panel\\s*server)\\b",
            RegexOption.IGNORE_CASE
        )
        return rx.containsMatchIn(prompt)
    }

    /**
     * Automatically selects the ideal language & stack based on Target Device, Build Type,
     * and prompt — never forces backend/API when the app doesn't ask for it.
     */
    fun autoSelectStack(prompt: String, buildType: BuildType, targetDevice: TargetDevice): String {
        val p = prompt.lowercase()
        val explicit = when {
            p.contains("flutter") || p.contains("flame") || p.contains("dart") -> if (buildType == BuildType.GAME) "Flutter Flame (Dart)" else "Flutter (Dart)"
            p.contains("react native") -> "React Native (TypeScript)"
            p.contains("maui") || p.contains(".net") -> ".NET MAUI (C#)"
            p.contains("godot") || p.contains("gdscript") -> "GDScript (Godot 4)"
            p.contains("unity") -> "C# (Unity Engine)"
            p.contains("unreal") -> "C++ (Unreal Engine 5)"
            p.contains("libgdx") -> "Kotlin / Java (LibGDX)"
            p.contains("phaser") -> "TypeScript (Phaser 3)"
            p.contains("bevy") -> "Rust (Bevy Game Engine)"
            p.contains("objective-c") || p.contains("objc") -> "Objective-C"
            p.contains("spritekit") -> "Swift (SpriteKit)"
            p.contains("scenekit") || p.contains("metal") -> "Swift (Metal / SceneKit)"
            p.contains("swiftui") || p.contains("swift") -> "Swift / SwiftUI"
            p.contains("jetpack") || p.contains("compose") -> "Kotlin (Jetpack Compose)"
            p.contains("kotlin") -> "Kotlin (Android SDK)"
            p.contains("java ") -> "Java (Android SDK)"
            p.contains("ndk") || p.contains("c++") -> "C++ (NDK / Native)"
            p.contains("pygame") -> "Python (Pygame)"
            p.contains("python") || p.contains("kivy") || p.contains("fastapi") -> "Python"
            p.contains("rust") -> "Rust + Native Client"
            p.contains("golang") || Regex("\\bgo\\b").containsMatchIn(p) -> "Go + Client"
            p.contains("typescript") || p.contains("react") || p.contains("next") -> "TypeScript / HTML5"
            p.contains("three.js") || p.contains("webgl") || p.contains("3d") -> if (buildType == BuildType.GAME) "Three.js / WebGL + Native Engine" else "TypeScript / WebGL"
            p.contains("love2d") || p.contains("lua") -> "Lua (LÖVE2D)"
            p.contains("html") || p.contains("canvas") -> "HTML5 / CSS3 / JS"
            p.contains("php") -> "PHP + Client"
            p.contains("ruby") -> "Ruby + Client"
            else -> null
        }
        val is3dGame = buildType == BuildType.GAME && Regex("\\b(3d|fps|shooter|racing|car|open[- ]?world|rpg|survival|battle\\s*royale|minecraft|flight)\\b").containsMatchIn(p)
        val base = explicit ?: when (buildType) {
            BuildType.GAME -> when (targetDevice) {
                TargetDevice.ANDROID -> if (is3dGame) "C# (Unity 3D) / Kotlin + WebGL Preview" else "GDScript (Godot 4) / Kotlin + HTML5 Canvas"
                TargetDevice.IOS -> if (is3dGame) "C# (Unity 3D) / Swift (Metal) + WebGL Preview" else "Swift (SpriteKit) / Lua + HTML5 Canvas"
                TargetDevice.BOTH -> if (is3dGame) "C# (Unity 3D) / C++ (Unreal) + WebGL Preview" else "GDScript (Godot 4) / Flutter Flame + HTML5 Canvas"
            }
            BuildType.APPLICATION -> when (targetDevice) {
                TargetDevice.ANDROID -> "Kotlin (Jetpack Compose) + Interactive HTML5 App"
                TargetDevice.IOS -> "Swift / SwiftUI + Interactive HTML5 App"
                TargetDevice.BOTH -> "Flutter (Dart) + Interactive HTML5 App"
            }
        }
        return if (prompt.isNotBlank() && needsBackendAndApi(prompt)) "$base + Backend/API" else base
    }

    fun analyzeCloudRequirement(prompt: String): CloudAnalysis {
        val reasons = mutableListOf<String>()
        val checks = listOf(
            Regex("\\b(firebase|supabase|mongodb|postgres|postgresql|mysql|dynamodb|firestore|aws|gcp|azure|cloud\\s*db|cloud\\s*database|hosting|deploy\\s*server|heroku|vercel|render)\\b", RegexOption.IGNORE_CASE)
                to "Your prompt requests a cloud database or remote hosting.",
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
                CloudOption("local", "Run on Local Storage Instead", "Offline on-device storage (no cloud needed)")
            )
        } else emptyList()

        return CloudAnalysis(requiresCloud = reasons.isNotEmpty(), reasons = reasons, options = options)
    }

    /**
     * Parses structured multi-file output emitted by AI:
     * <<<FILE: path/to/file.ext>>>
     * ...code...
     * <<<END_FILE>>>
     */
    fun parseAiFiles(aiText: String): List<ProjectFile> {
        val result = mutableListOf<ProjectFile>()
        val blockRegex = Regex("<<<FILE:\\s*([^>\\n]+?)\\s*>>>\\s*\\n([\\s\\S]*?)\\n?<<<END_FILE>>>")
        blockRegex.findAll(aiText).forEach { match ->
            val path = match.groupValues[1].trim().removePrefix("/").removePrefix("./")
            var body = match.groupValues[2].trim()
            if (body.startsWith("```")) {
                body = body.substringAfter("\n")
                if (body.endsWith("```")) body = body.substringBeforeLast("```")
            }
            if (path.isNotBlank() && body.isNotBlank()) {
                result.add(ProjectFile(path, guessLang(path), body.trimEnd() + "\n"))
            }
        }
        if (result.isNotEmpty()) return result

        // Fallback: markdown file headings followed by fenced code block
        val fenceRegex = Regex("(?:###?\\s*`?([a-zA-Z0-9_./-]+\\.[a-zA-Z0-9]+)`?\\s*\\n)```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```")
        fenceRegex.findAll(aiText).forEach { match ->
            val path = match.groupValues[1].trim().removePrefix("/").removePrefix("./")
            val body = match.groupValues[2]
            if (path.isNotBlank() && body.isNotBlank()) {
                result.add(ProjectFile(path, guessLang(path), body.trimEnd() + "\n"))
            }
        }
        return result
    }

    /**
     * Extracts a standalone HTML document if AI responded with fenced HTML directly.
     */
    fun extractHtmlDocument(aiText: String): String? {
        val direct = Regex("(<!doctype html>[\\s\\S]*?</html>|<html[\\s\\S]*?</html>)", RegexOption.IGNORE_CASE)
            .find(aiText)?.value?.trim()
        if (!direct.isNullOrBlank() && direct.length > 150) return direct

        val fenced = Regex("```html\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
            .find(aiText)?.groupValues?.get(1)?.trim()
        if (!fenced.isNullOrBlank() && fenced.length > 120) return fenced

        // Even if truncated before </html>, return the start so continuation can finish it cleanly!
        val partialStart = aiText.indexOf("<!doctype html", ignoreCase = true)
            .takeIf { it >= 0 } ?: aiText.indexOf("<html", ignoreCase = true)
        if (partialStart >= 0) {
            return aiText.substring(partialStart).replace(Regex("```\\s*$"), "").trim()
        }
        return null
    }

    /**
     * Extracts hex color codes from PLAN.md so the generated 1:1 SVG logo matches the app's exact UI colors!
     */
    fun extractColorPaletteFromPlan(planMd: String): List<String> {
        return Regex("#[0-9A-Fa-f]{6}")
            .findAll(planMd)
            .map { it.value.uppercase() }
            .distinct()
            .take(6)
            .toList()
    }

    /**
     * Builds a real, compilable Gradle Android wrapper around the generated live app/game
     * + GitHub Actions workflow so the exported ZIP actually builds a real installable .APK!
     */
    fun buildNativeAndroidGradleScaffold(
        appName: String,
        htmlContent: String,
        svgIcon: String,
        targetDevice: TargetDevice
    ): List<ProjectFile> {
        if (targetDevice == TargetDevice.IOS) return emptyList()
        val slug = slugify(appName)
        val pkg = "com.frypan.generated.${slug.replace("-", "").ifBlank { "app" }}"
        val pkgPath = pkg.replace('.', '/')
        val safeXmlName = appName.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "")

        return listOf(
            ProjectFile(
                "android/settings.gradle.kts",
                "kotlin",
                """
                pluginManagement {
                    repositories {
                        google()
                        mavenCentral()
                        gradlePluginPortal()
                    }
                }
                dependencyResolutionManagement {
                    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                    repositories {
                        google()
                        mavenCentral()
                    }
                }
                rootProject.name = "$slug"
                include(":app")
                """.trimIndent() + "\n"
            ),
            ProjectFile(
                "android/build.gradle.kts",
                "kotlin",
                """
                plugins {
                    id("com.android.application") version "8.7.3" apply false
                    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
                }
                """.trimIndent() + "\n"
            ),
            ProjectFile(
                "android/gradle.properties",
                "text",
                "org.gradle.jvmargs=-Xmx2048m\nandroid.useAndroidX=true\n"
            ),
            ProjectFile(
                "android/app/build.gradle.kts",
                "kotlin",
                """
                plugins {
                    id("com.android.application")
                    id("org.jetbrains.kotlin.android")
                }
                android {
                    namespace = "$pkg"
                    compileSdk = 35
                    defaultConfig {
                        applicationId = "$pkg"
                        minSdk = 24
                        targetSdk = 35
                        versionCode = 1
                        versionName = "1.0.0"
                    }
                    buildTypes {
                        release {
                            isMinifyEnabled = false
                            signingConfig = signingConfigs.getByName("debug")
                        }
                    }
                    compileOptions {
                        sourceCompatibility = JavaVersion.VERSION_17
                        targetCompatibility = JavaVersion.VERSION_17
                    }
                    kotlinOptions { jvmTarget = "17" }
                }
                dependencies {
                    implementation("androidx.core:core-ktx:1.15.0")
                    implementation("androidx.appcompat:appcompat:1.7.0")
                    implementation("androidx.activity:activity-ktx:1.9.3")
                }
                """.trimIndent() + "\n"
            ),
            ProjectFile(
                "android/app/src/main/res/values/strings.xml",
                "xml",
                """<resources><string name="app_name">$safeXmlName</string></resources>""" + "\n"
            ),
            ProjectFile(
                "android/app/src/main/AndroidManifest.xml",
                "xml",
                """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <uses-permission android:name="android.permission.INTERNET" />
                    <application
                        android:allowBackup="true"
                        android:label="@string/app_name"
                        android:theme="@android:style/Theme.Material.NoActionBar"
                        android:usesCleartextTraffic="true">
                        <activity
                            android:name=".MainActivity"
                            android:configChanges="orientation|screenSize|keyboardHidden"
                            android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
                """.trimIndent() + "\n"
            ),
            ProjectFile(
                "android/app/src/main/java/$pkgPath/MainActivity.kt",
                "kotlin",
                """
                package $pkg

                import android.annotation.SuppressLint
                import android.os.Bundle
                import android.webkit.WebChromeClient
                import android.webkit.WebSettings
                import android.webkit.WebView
                import android.webkit.WebViewClient
                import androidx.activity.ComponentActivity
                import androidx.activity.OnBackPressedCallback

                class MainActivity : ComponentActivity() {
                    private lateinit var webView: WebView

                    @SuppressLint("SetJavaScriptEnabled")
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        webView = WebView(this).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.allowFileAccess = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            webViewClient = WebViewClient()
                            webChromeClient = WebChromeClient()
                            loadUrl("file:///android_asset/index.html")
                        }
                        setContentView(webView)
                        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                            override fun handleOnBackPressed() {
                                if (webView.canGoBack()) webView.goBack() else finish()
                            }
                        })
                    }
                }
                """.trimIndent() + "\n"
            ),
            ProjectFile("android/app/src/main/assets/index.html", "html", htmlContent),
            ProjectFile("android/app/src/main/res/raw/app_icon.svg", "svg", svgIcon),
            ProjectFile(
                ".github/workflows/build-apk.yml",
                "yaml",
                """
                name: Build $appName APK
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
                      - name: Build Debug & Release APK
                        working-directory: android
                        run: gradle assembleDebug assembleRelease --no-daemon
                      - uses: actions/upload-artifact@v4
                        with:
                          name: $slug-apk
                          path: android/app/build/outputs/apk/**/*.apk
                """.trimIndent() + "\n"
            )
        )
    }

    /**
     * Extracts a clean valid 1:1 SVG logo from AI output or user paste.
     * Built apps have NO color restrictions — vibrant gradients, neon, dark, minimal, anything allowed!
     */
    fun extractSvg(raw: String): String? {
        val cleaned = raw
            .replace(Regex("```[a-zA-Z]*"), "")
            .replace("```", "")
            .trim()
        var match = Regex("<svg[\\s\\S]*?</svg>", RegexOption.IGNORE_CASE).find(cleaned)?.value ?: return null
        if (!match.contains("xmlns=", ignoreCase = true)) {
            match = match.replaceFirst("<svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"")
        }
        if (!match.contains("viewBox", ignoreCase = true)) {
            match = match.replaceFirst("<svg", "<svg viewBox=\"0 0 512 512\"")
        }
        if (!Regex("width\\s*=", RegexOption.IGNORE_CASE).containsMatchIn(match.substringBefore(">"))) {
            match = match.replaceFirst("<svg", "<svg width=\"512\" height=\"512\"")
        }
        return match
    }

    /**
     * Embeds the built app's 1:1 SVG logo right inside index.html as the app icon favicon.
     */
    fun embedSvgIconIntoHtml(html: String, svg: String): String {
        val b64 = Base64.encodeToString(svg.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val tag = """<link rel="icon" type="image/svg+xml" href="data:image/svg+xml;base64,$b64" />"""
        return when {
            html.contains("rel=\"icon\"", ignoreCase = true) -> html
            html.contains("</head>", ignoreCase = true) ->
                html.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "  $tag\n</head>")
            else -> "$tag\n$html"
        }
    }

    /**
     * Vibrant domain-matched SVG fallback ONLY if AI couldn't return valid SVG.
     */
    fun generateFallbackSvgIcon(
        appName: String,
        prompt: String,
        buildType: BuildType
    ): String {
        val t = "$appName $prompt".lowercase()
        val (c1, c2) = when {
            Regex("fire|flame|food|recipe|cook|pizza|burger").containsMatchIn(t) -> "#FF512F" to "#DD2476"
            Regex("game|arcade|space|neon|cyber|shoot|race|battle").containsMatchIn(t) -> "#6A11CB" to "#2575FC"
            Regex("money|finance|bank|wallet|crypto|invest|budget").containsMatchIn(t) -> "#11998E" to "#38EF7D"
            Regex("music|audio|beat|podcast|radio").containsMatchIn(t) -> "#FC466B" to "#3F5EFB"
            Regex("health|fitness|workout|yoga|med|sport").containsMatchIn(t) -> "#00B09B" to "#96C93D"
            Regex("chat|social|message|video|camera").containsMatchIn(t) -> "#4776E6" to "#8E54E9"
            Regex("weather|sky|travel|map|ocean|water").containsMatchIn(t) -> "#00C6FF" to "#0072FF"
            else -> "#141E30" to "#243B55"
        }
        val letter = (appName.trim().firstOrNull() ?: 'A').uppercaseChar()
        val glyph = if (buildType == BuildType.GAME) {
            """<rect x="108" y="180" width="296" height="156" rx="68" fill="#FFFFFF" fill-opacity="0.96"/>
               <rect x="166" y="226" width="22" height="64" rx="6" fill="$c1"/>
               <rect x="145" y="247" width="64" height="22" rx="6" fill="$c1"/>
               <circle cx="322" cy="242" r="15" fill="$c2"/>
               <circle cx="352" cy="272" r="15" fill="$c1"/>"""
        } else {
            """<circle cx="256" cy="256" r="128" fill="#FFFFFF" fill-opacity="0.18"/>
               <text x="256" y="316" text-anchor="middle" font-family="sans-serif" font-weight="900" font-size="192" fill="#FFFFFF">$letter</text>"""
        }
        return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="$c1"/>
      <stop offset="100%" stop-color="$c2"/>
    </linearGradient>
  </defs>
  <rect width="512" height="512" rx="108" fill="url(#bg)"/>
  $glyph
</svg>"""
    }

    fun deriveName(prompt: String, type: BuildType, attachment: AttachedFile?): String {
        if (attachment != null && (attachment.kind == "zip" || attachment.kind == "apk")) {
            val base = attachment.name.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9]+"), " ").trim()
            if (base.isNotBlank()) return "$base Upgraded"
        }
        val cleaned = prompt
            .replace(Regex("^(build|create|make|develop|generate|upgrade|fix|design)\\s+(me\\s+)?(an?|the)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(android|ios|app|application|game|with|for|that|using|modern|beautiful)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val words = cleaned.split(" ").filter { it.isNotBlank() }.take(3)
        if (words.isEmpty()) return if (type == BuildType.GAME) "New Game" else "New App"
        return words.joinToString(" ") { it.replaceFirstChar { c -> c.uppercaseChar() } }
    }

    fun extractTitleFromPlan(planMd: String): String? {
        val m = Regex("^#\\s+([^\\n#]{2,48})", RegexOption.MULTILINE).find(planMd) ?: return null
        val cleaned = m.groupValues[1]
            .replace(Regex("^(PLAN|Plan|Project Plan|Architecture Plan)\\s*[:\\-–]\\s*", RegexOption.IGNORE_CASE), "")
            .replace("*", "")
            .trim()
        return cleaned.takeIf { it.length in 2..42 }
    }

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
                if (!file.content.contains("<svg", ignoreCase = true) || !file.content.contains("</svg>", ignoreCase = true)) {
                    issues.add(ValidationIssue(file.path, "SVG is missing <svg> or </svg> tags."))
                }
            }
            if (lower.endsWith(".html")) {
                val opens = Regex("<script\\b", RegexOption.IGNORE_CASE).findAll(file.content).count()
                val closes = Regex("</script>", RegexOption.IGNORE_CASE).findAll(file.content).count()
                if (opens != closes) {
                    issues.add(ValidationIssue(file.path, "Unbalanced <script> tags ($opens open vs $closes close)."))
                }
                val sOpens = Regex("<style\\b", RegexOption.IGNORE_CASE).findAll(file.content).count()
                val sCloses = Regex("</style>", RegexOption.IGNORE_CASE).findAll(file.content).count()
                if (sOpens != sCloses) {
                    issues.add(ValidationIssue(file.path, "Unbalanced <style> tags ($sOpens open vs $sCloses close)."))
                }
                if (!file.content.contains("</html>", ignoreCase = true)) {
                    issues.add(ValidationIssue(file.path, "HTML file looks truncated (missing </html>)."))
                }
            }
            if (lower.endsWith("androidmanifest.xml")) {
                if (!file.content.contains("<manifest") || !file.content.contains("</manifest>")) {
                    issues.add(ValidationIssue(file.path, "AndroidManifest.xml missing root <manifest> tags."))
                }
            }
            if (lower.endsWith(".kt") || lower.endsWith(".java") || lower.endsWith(".js") || lower.endsWith(".ts") || lower.endsWith(".swift") || lower.endsWith(".dart") || lower.endsWith(".cs") || lower.endsWith(".cpp") || lower.endsWith(".rs") || lower.endsWith(".go")) {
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

    /**
     * Assembles ONLY real project files produced by the AI pipeline (plus optional uploaded archive files).
     * NO fake pre-made brick-breaker/todo templates, NO forced API/Backend/Frontend boilerplate!
     */
    fun assembleRealProject(
        name: String,
        prompt: String,
        buildType: BuildType,
        targetDevice: TargetDevice,
        stack: String,
        storageMode: String,
        cloudProvider: String?,
        cloudReason: String?,
        svgIcon: String,
        files: List<ProjectFile>,
        narration: String
    ): GeneratedProject {
        // Ensure icon file matches active svgIcon
        val withIcon = mergeFiles(
            files,
            listOf(ProjectFile("assets/app_icon.svg", "svg", svgIcon))
        )
        return GeneratedProject(
            id = UUID.randomUUID().toString(),
            name = name,
            prompt = prompt,
            buildType = buildType,
            targetDevice = targetDevice,
            language = stack,
            storageMode = storageMode,
            cloudProvider = if (storageMode == "cloud") cloudProvider else null,
            cloudReason = cloudReason,
            svgIcon = svgIcon,
            files = withIcon,
            narration = narration
        )
    }

    /**
     * Directly writes a file into the user's phone Downloads/FryPan/ folder (NO GitHub needed!).
     * Returns a user-readable saved location string.
     */
    suspend fun saveToPhoneDownloads(
        fileName: String,
        bytes: ByteArray,
        mimeType: String
    ): String = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FryPan")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads/FryPan.")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Could not write to Downloads/FryPan.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/FryPan/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "FryPan"
            ).apply { mkdirs() }
            val out = File(dir, fileName)
            out.writeBytes(bytes)
            out.absolutePath
        }
    }

    suspend fun exportProjectZip(project: GeneratedProject): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = slugify(project.name)
        val zipFile = File(dir, "$safeName.zip")
        val seenEntries = mutableSetOf<String>()
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            project.files.forEach { file ->
                val cleanPath = file.path
                    .replace('\\', '/')
                    .trim()
                    .removePrefix("/")
                    .split("/")
                    .filter { it.isNotBlank() && it != "." && it != ".." }
                    .joinToString("/")
                if (cleanPath.isBlank() || !seenEntries.add(cleanPath)) return@forEach
                zos.putNextEntry(ZipEntry(cleanPath))
                zos.write(file.content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            if (seenEntries.isEmpty()) {
                val fallback = "# ${project.name}\n\n${project.prompt}\n"
                zos.putNextEntry(ZipEntry("README.md"))
                zos.write(fallback.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        check(zipFile.exists() && zipFile.length() > 0L) { "Generated ZIP file was empty." }
        zipFile
    }

    suspend fun exportProjectZipBytes(project: GeneratedProject): ByteArray =
        exportProjectZip(project).readBytes()

    suspend fun exportSvgIcon(project: GeneratedProject): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${slugify(project.name)}-icon.svg")
        file.writeText(project.svgIcon, Charsets.UTF_8)
        file
    }

    suspend fun saveProjectZipToDownloads(project: GeneratedProject): String {
        val bytes = exportProjectZipBytes(project)
        val name = "${slugify(project.name)}.zip"
        return saveToPhoneDownloads(name, bytes, "application/zip")
    }

    suspend fun saveStandaloneHtmlToDownloads(project: GeneratedProject): String {
        val htmlFile = project.files.firstOrNull { it.path.equals("index.html", true) }
            ?: project.files.firstOrNull { it.path.endsWith(".html", true) }
            ?: throw IllegalStateException("No HTML app preview found in this project.")
        val name = "${slugify(project.name)}.html"
        return saveToPhoneDownloads(name, htmlFile.content.toByteArray(Charsets.UTF_8), "text/html")
    }

    suspend fun saveSvgToDownloads(project: GeneratedProject): String {
        val name = "${slugify(project.name)}-icon.svg"
        return saveToPhoneDownloads(name, project.svgIcon.toByteArray(Charsets.UTF_8), "image/svg+xml")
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

    fun slugify(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(36).ifBlank { "frypan-app" }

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
}
