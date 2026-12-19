package com.frypan.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.frypan.app.FryPanApp
import com.frypan.app.MainActivity
import com.frypan.app.R
import com.frypan.app.data.local.FryPanDatabase
import com.frypan.app.data.local.SecurePreferences
import com.frypan.app.data.model.ApiKeyEntry
import com.frypan.app.data.model.BuildStepInfo
import com.frypan.app.data.model.BuildStepState
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.PendingBuildRequest
import com.frypan.app.data.model.ProjectFile
import com.frypan.app.data.model.ResearchResult
import com.frypan.app.data.model.SelectedModelRef
import com.frypan.app.data.model.TargetDevice
import com.frypan.app.data.repository.AiProviderRepository
import com.frypan.app.data.repository.ProjectBuilderEngine
import com.frypan.app.data.repository.ResearchRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-wide Foreground Service that keeps Fry Pan's autonomous multi-step
 * AI App & Game Builder running reliably in the BACKGROUND even if the user
 * minimizes the app or locks the phone during multi-minute builds!
 */
class ProjectBuildService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var buildJob: Job? = null
    private var timerJob: Job? = null
    private lateinit var nm: NotificationManager
    private lateinit var db: FryPanDatabase
    private lateinit var prefs: SecurePreferences
    private lateinit var builderEngine: ProjectBuilderEngine
    private val aiRepo = AiProviderRepository()
    private val researchRepo = ResearchRepository()

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
        db = FryPanDatabase(this)
        prefs = SecurePreferences(this)
        builderEngine = ProjectBuilderEngine(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                buildJob?.cancel()
                timerJob?.cancel()
                _isBuilding.value = false
                _currentStatus.value = "Build stopped by user."
                val activeIdx = _steps.value.indexOfFirst {
                    it.state == BuildStepState.ACTIVE || it.state == BuildStepState.RETRYING
                }
                if (activeIdx >= 0) updateStep(activeIdx, BuildStepState.FAILED, "Stopped")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_RUN_PENDING -> {
                val payload = pendingPayload ?: return START_NOT_STICKY
                pendingPayload = null
                startForegroundBuild(payload)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundBuild(payload: BuildJobPayload) {
        buildJob?.cancel()
        timerJob?.cancel()

        val initialNotif = buildNotification("Starting build...", 0, 6, running = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, initialNotif)
        }

        _isBuilding.value = true
        _elapsedSeconds.value = 0
        _steps.value = initialSteps()
        _livePlan.value = ""
        _liveFiles.value = emptyList()
        _activeFileName.value = "PLAN.md"
        _lastPrompt.value = payload.request.prompt
        _currentStatus.value = "Starting full build pipeline..."

        val startMs = System.currentTimeMillis()
        timerJob = serviceScope.launch {
            while (_isBuilding.value) {
                _elapsedSeconds.value = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
                delay(1000L)
            }
        }

        buildJob = serviceScope.launch {
            try {
                executePipeline(payload)
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Cancelled cleanly via ACTION_STOP
            } catch (e: Exception) {
                val activeIdx = _steps.value.indexOfFirst {
                    it.state == BuildStepState.ACTIVE || it.state == BuildStepState.RETRYING
                }
                if (activeIdx >= 0) updateStep(activeIdx, BuildStepState.FAILED, e.message?.take(90) ?: "Failed")
                val errMsg = "Build error: ${e.message ?: "Unexpected failure"}"
                _currentStatus.value = errMsg
                _lastEvent.value = errMsg
                nm.notify(NOTIF_ID, buildNotification(errMsg, activeIdx.coerceAtLeast(0), 6, running = false))
            } finally {
                _isBuilding.value = false
                timerJob?.cancel()
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
    }

    private suspend fun executePipeline(payload: BuildJobPayload) {
        val req = payload.request
        val storageMode = payload.storageMode
        val cloudProvider = payload.cloudProvider
        val sel = payload.selectedModel
        val keys = payload.apiKeys
        val sysPrompt = payload.systemPrompt
        val localUrl = payload.localInferenceUrl

        val stack = builderEngine.autoSelectStack(req.prompt, req.buildType, req.targetDevice)
        val includeBackend = builderEngine.needsBackendAndApi(req.prompt) || storageMode == "cloud"
        val isGame = req.buildType == BuildType.GAME

        val callAi: suspend (String, String?, Int) -> com.frypan.app.data.repository.AiResponse = { prompt, imgB64, maxTok ->
            val onStatus: (String) -> Unit = { msg ->
                _currentStatus.value = msg
                val idx = _steps.value.indexOfFirst {
                    it.state == BuildStepState.ACTIVE || it.state == BuildStepState.RETRYING
                }
                if (idx >= 0) {
                    if (msg.contains("retry", true) || msg.contains("fallback", true) || msg.contains("Switching", true) || msg.contains("trying next", true)) {
                        updateStep(idx, BuildStepState.RETRYING, msg)
                    }
                    nm.notify(NOTIF_ID, buildNotification(msg, idx + 1, 6, running = true))
                }
            }
            when (sel.mode) {
                "together" -> aiRepo.callTogether(keys, sysPrompt, prompt, imgB64, maxTokens = maxTok)
                "local_hf" -> aiRepo.callLocalServer(localUrl, sel.entryId, sysPrompt, prompt, maxTokens = maxTok)
                else -> {
                    val primary = keys.firstOrNull { it.id == sel.entryId && it.enabled }
                        ?: keys.firstOrNull { it.enabled && (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank()) }
                        ?: throw IllegalStateException("No active API key configured. Open Settings first.")
                    val override = sel.modelName.takeIf { it.isNotBlank() }
                    aiRepo.callWithResilience(
                        primaryEntry = primary,
                        allEntries = keys,
                        systemPrompt = sysPrompt,
                        userPrompt = prompt,
                        overrideModel = override,
                        imageBase64 = imgB64,
                        maxTokens = maxTok,
                        onStatus = onStatus
                    )
                }
            }
        }

        // Optional web research
        var researchContext = ""
        if (req.useResearch) {
            _currentStatus.value = "Researching live docs & references..."
            val results = researchRepo.searchAll(req.prompt)
            _lastResearch.value = results
            researchContext = researchRepo.formatForPrompt(results)
        }

        val uploadContext = if (req.attachment != null && req.attachment.textContent.isNotBlank()) {
            "\n[UPLOADED FILE: ${req.attachment.name} — ${req.attachment.summary}]\n${req.attachment.textContent.take(24_000)}\n"
        } else ""

        // STEP 1: Live Plan & Architecture (`PLAN.md` & `README.md`)
        updateStep(0, BuildStepState.ACTIVE, "Creating PLAN.md...")
        _activeFileName.value = "PLAN.md"
        _currentStatus.value = "Step 1/6: Planning architecture & UI colors..."
        nm.notify(NOTIF_ID, buildNotification("Step 1/6: Writing PLAN.md...", 1, 6, running = true))

        val planPrompt = buildString {
            appendLine("You are Fry Pan, a world-class autonomous AI App & Game Architect (at the level of Cursor, Replit Agent, Lovable, Claude Code, and Android Studio).")
            appendLine("Design a COMPLETE, PRODUCTION-QUALITY architecture plan for this ${req.buildType.label} (${req.targetDevice.label}).")
            appendLine("RULES:")
            appendLine("- First line MUST be `# <Clean App Name>`.")
            appendLine("- Explicitly include a `## Color Palette` section with 4–6 exact hex codes (`#RRGGBB`) matching the app's exact vibe, theme, and purpose — zero UI/color restrictions!")
            appendLine("- Only plan Backend/API if genuinely needed. Detected Backend/API needed: ${if (includeBackend) "YES (design real REST/API + DB schema!)" else "NO (clean powerful standalone local app/game!)"}.")
            if (isGame) {
                appendLine("- For this GAME, specify real game loop, controls, physics/collisions, levels/progression, scoring, Web Audio SFX, AND native game engine language ($stack).")
            }
            appendLine("- Include: Concept, Color Palette (`#hex`), Screens/Features or Mechanics, Data/State Architecture, Exact File List, and QA Checklist.")
            appendLine()
            appendLine("Stack: $stack")
            appendLine("Storage: ${if (storageMode == "cloud") "Cloud ($cloudProvider)" else "Local on-device"}")
            appendLine("User Request: ${req.prompt}")
            append(uploadContext)
            if (researchContext.isNotBlank()) appendLine("\n[RESEARCH]\n$researchContext")
        }

        val planResp = callAi(planPrompt, req.attachment?.imageBase64, 4096)
        val planMd = planResp.text.trim()
        val palette = builderEngine.extractColorPaletteFromPlan(planMd)
        val appName = req.projectName.trim()
            .ifBlank { builderEngine.extractTitleFromPlan(planMd) ?: "" }
            .ifBlank { builderEngine.deriveName(req.prompt, req.buildType, req.attachment) }

        val readmeMd = buildString {
            appendLine("# $appName")
            appendLine()
            appendLine("Built with **Fry Pan AI Builder** (`${planResp.modelLabel}`).")
            appendLine()
            appendLine("- **Type:** ${req.buildType.label}")
            appendLine("- **Target:** ${req.targetDevice.label}")
            appendLine("- **Stack:** $stack")
            appendLine("- **Storage:** ${if (storageMode == "cloud") "Cloud ($cloudProvider)" else "Local on-device"}")
            appendLine("- **Backend/API:** ${if (includeBackend) "Included (required by prompt)" else "Not needed (standalone)"}")
            if (palette.isNotEmpty()) appendLine("- **Palette:** ${palette.joinToString(", ")}")
            appendLine()
            appendLine("## Live Run")
            appendLine("Open `index.html` in any browser or Fry Pan Live Preview.")
            appendLine()
            if (req.targetDevice != TargetDevice.IOS) {
                appendLine("## Build Real Android APK")
                appendLine("The `android/` folder is a complete Gradle project with `build.gradle.kts`, `AndroidManifest.xml`, `MainActivity.kt`, your embedded app (`assets/index.html`), and `.github/workflows/build-apk.yml`.")
                appendLine()
            }
            appendLine("## Prompt")
            appendLine(req.prompt)
        }

        _livePlan.value = planMd
        pushLiveFile(ProjectFile("PLAN.md", "markdown", planMd))
        pushLiveFile(ProjectFile("README.md", "markdown", readmeMd))
        updateStep(0, BuildStepState.DONE, "PLAN.md & README.md ready")

        // STEP 2: Color-Matched 1:1 SVG App Logo
        updateStep(1, BuildStepState.ACTIVE, "Generating color-matched 1:1 SVG logo...")
        _activeFileName.value = "assets/app_icon.svg"
        _currentStatus.value = "Step 2/6: Creating 1:1 SVG logo matching app colors..."
        nm.notify(NOTIF_ID, buildNotification("Step 2/6: Designing 1:1 SVG logo...", 2, 6, running = true))

        val finalSvg: String = if (!payload.customSvgIcon.isNullOrBlank()) {
            builderEngine.extractSvg(payload.customSvgIcon) ?: payload.customSvgIcon
        } else {
            val svgPrompt = buildString {
                appendLine("Create a stunning, professional, crisp 1:1 SVG APP ICON LOGO for:")
                appendLine("App Name: $appName")
                appendLine("Type: ${req.buildType.label}")
                appendLine("Purpose: ${req.prompt}")
                if (palette.isNotEmpty()) {
                    appendLine("MATCH THESE EXACT APP UI COLORS: ${palette.joinToString(", ")}")
                }
                if (req.customLogoPrompt.isNotBlank()) appendLine("User Icon Instructions: ${req.customLogoPrompt}")
                appendLine("STRICT RULES:")
                appendLine("- Output ONLY raw `<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 512 512\" width=\"512\" height=\"512\">...</svg>`.")
                appendLine("- NO text/letters unless requested; bold iconic symbol representing the app concept cleanly.")
                appendLine("- Use modern rounded square background with tasteful gradient matching the app UI colors, clean depth, highlights, and centered vector shapes.")
                appendLine("- Zero external images or fonts.")
            }
            runCatching {
                builderEngine.extractSvg(callAi(svgPrompt, null, 2048).text)
            }.getOrNull() ?: builderEngine.generateFallbackSvgIcon(appName, req.prompt, req.buildType)
        }
        pushLiveFile(ProjectFile("assets/app_icon.svg", "svg", finalSvg))
        updateStep(1, BuildStepState.DONE, "1:1 SVG logo ready & matched")

        // STEP 3: Full Powerful Interactive Live App / Game (`index.html`) WITH AUTO-CONTINUATION!
        updateStep(2, BuildStepState.ACTIVE, "Coding full interactive index.html...")
        _activeFileName.value = "index.html"
        _currentStatus.value = "Step 3/6: Coding full live $appName (real features, zero stubs)..."
        nm.notify(NOTIF_ID, buildNotification("Step 3/6: Building live $appName...", 3, 6, running = true))

        val liveAppPrompt = buildString {
            appendLine("Build a STUDIO-GRADE, ULTRA-POLISHED, ZERO-AI-SLOP interactive ${req.buildType.label} as a single self-contained `index.html` file (inline CSS + inline JavaScript, ZERO broken external CDNs!).")
            appendLine("App Name: $appName")
            if (palette.isNotEmpty()) appendLine("Use this exact color palette: ${palette.joinToString(", ")}")
            appendLine("DESIGN & ENGINEERING STANDARDS:")
            appendLine("- NO generic template cards, NO fake buttons, NO dead links, NO TODOs, NO lorem ipsum, NO broken handlers — every single visible button, slider, tab, switch, form, and gesture MUST actually work!")
            appendLine("- NO UI/color restrictions: craft a bold, bespoke, high-contrast visual design with sharp typography hierarchy, smooth micro-interactions, real inline SVG icons, responsive mobile-first layout (360px–430px phone AND desktop), and explicit non-blank visible content on load!")
            appendLine("- NEVER output a pure black screen while waiting for hardware or network: ALWAYS render the complete interactive UI immediately on DOMContentLoaded with clear controls and status indicators.")
            appendLine("- NATIVE ANDROID LIVE PREVIEW BRIDGE (already injected as `window.FryPanNative`):")
            appendLine("  • If app is a flashlight/torch: call `window.FryPanNative?.setTorch(true/false)` AND show a bright screen-light mode fallback so it visibly works everywhere!")
            appendLine("  • Haptics: `window.FryPanNative?.vibrate(40)`")
            appendLine("  • Native toast: `window.FryPanNative?.toast('msg')`")
            appendLine("  • Copy: `window.FryPanNative?.copyText(str)`")
            appendLine("  • Camera/Mic/GPS: standard `navigator.mediaDevices.getUserMedia(...)` / `navigator.geolocation` (live permissions are granted inside Fry Pan preview!) with graceful UI fallback if denied.")
            if (isGame) {
                appendLine("- REAL PLAYABLE GAME: smooth 60fps requestAnimationFrame loop, crisp Canvas 2D / WebGL / 3D math graphics, responsive touch/drag/on-screen buttons, accurate physics & collision detection, score + high score (localStorage), levels/waves, particles, Web Audio API SFX, pause & restart!")
            } else {
                appendLine("- REAL FULL-FEATURE APP: full working state management, edit/delete/search/filter, charts/visuals (inline SVG/Canvas), modals, settings, keyboard/touch polish, and persistent `localStorage` / `IndexedDB`.")
            }
            if (!includeBackend) appendLine("- Run 100% locally with smooth offline persistence — NO fake failing fetch() calls.")
            appendLine("- Return ONLY the complete file starting with `<!DOCTYPE html>` and ending with `</html>`.")
            appendLine()
            appendLine("User Request: ${req.prompt}")
            appendLine("\n[APPROVED PLAN]\n${planMd.take(6500)}")
            append(uploadContext)
        }

        val htmlResp = callAi(liveAppPrompt, req.attachment?.imageBase64, 16384)
        var rawHtml = builderEngine.extractHtmlDocument(htmlResp.text)
            ?: throw IllegalStateException("AI did not return HTML code. Please try again with your prompt.")

        // Auto-continuation loop (up to 2 passes) if massive app truncated before </html>!
        var contPass = 0
        while (!rawHtml.contains("</html>", ignoreCase = true) && contPass < 2) {
            contPass++
            updateStep(2, BuildStepState.RETRYING, "Finishing large index.html (part ${contPass + 1})...")
            _currentStatus.value = "Step 3/6: Continuing large $appName code (part ${contPass + 1})..."
            val tail = rawHtml.takeLast(800)
            val contPrompt = buildString {
                appendLine("Your previous `index.html` was cut off before `</html>`.")
                appendLine("Continue EXACTLY from the very next character after the snippet below until `</html>`. Do NOT repeat previous code or add markdown fences:")
                appendLine(tail)
            }
            val contChunk = runCatching { callAi(contPrompt, null, 8192).text }.getOrDefault("")
                .replace(Regex("^```[a-zA-Z]*\\n?"), "")
                .replace(Regex("```\\s*$"), "")
            if (contChunk.isNotBlank()) {
                rawHtml = rawHtml + "\n" + contChunk
            } else {
                break
            }
        }

        val liveHtml = builderEngine.embedSvgIconIntoHtml(rawHtml, finalSvg)
        pushLiveFile(ProjectFile("index.html", "html", liveHtml))
        updateStep(2, BuildStepState.DONE, "index.html ready (${liveHtml.length / 1024} KB)")

        // STEP 4: Real Native Android Gradle Project + Platform/Game Engine Source Files (+ Backend ONLY if needed!)
        updateStep(3, BuildStepState.ACTIVE, "Generating Gradle APK project & source code...")
        _currentStatus.value = if (includeBackend) {
            "Step 4/6: Generating full-stack source, Android Gradle APK project & backend..."
        } else {
            "Step 4/6: Generating ${req.targetDevice.label} source & Gradle APK project..."
        }
        nm.notify(NOTIF_ID, buildNotification("Step 4/6: Generating source files...", 4, 6, running = true))

        // Always include real compilable Gradle Android wrapper when targeting Android/Both!
        val gradleFiles = builderEngine.buildNativeAndroidGradleScaffold(
            appName = appName,
            htmlContent = liveHtml,
            svgIcon = finalSvg,
            targetDevice = req.targetDevice
        )
        gradleFiles.forEach { gf ->
            _activeFileName.value = gf.path
            pushLiveFile(gf)
        }

        val sourcePrompt = buildString {
            appendLine("Now generate additional real source code files for `$appName` (${req.buildType.label}, ${req.targetDevice.label}, stack: $stack).")
            appendLine("Format EACH file strictly as:")
            appendLine("<<<FILE: relative/path/file.ext>>>")
            appendLine("...complete code...")
            appendLine("<<<END_FILE>>>")
            appendLine()
            if (isGame) {
                appendLine("- Include real game engine/language source files appropriate for this game (e.g., GDScript for Godot 4, C# MonoBehaviour for Unity 3D, C++ for Unreal 5, Lua for LÖVE2D, Dart for Flutter Flame, Kotlin/LibGDX, or Swift SpriteKit).")
            }
            if (req.targetDevice == TargetDevice.IOS || req.targetDevice == TargetDevice.BOTH) {
                appendLine("- Include complete iOS SwiftUI app files inside `ios/`.")
            }
            if (includeBackend) {
                appendLine("- Because this app requires backend/API: generate REAL `backend/server.js` (or FastAPI), `backend/routes/`, `database/schema.sql`, and `.env.example` (no hardcoded secrets!).")
            } else {
                appendLine("- Do NOT generate backend/, api/, endpoints.json, or server.js files! Keep it clean local.")
            }
            appendLine("- Do NOT overwrite `android/app/src/main/assets/index.html` or `android/app/build.gradle.kts`.")
            appendLine()
            appendLine("User Request: ${req.prompt}")
            appendLine("\n[PLAN]\n${planMd.take(3500)}")
        }

        var extraCount = 0
        runCatching { callAi(sourcePrompt, null, 8192) }.onSuccess { srcResp ->
            val parsed = builderEngine.parseAiFiles(srcResp.text).filter { pf ->
                val lp = pf.path.lowercase()
                val blockedOverwrite = lp == "android/app/src/main/assets/index.html" || lp == "android/app/build.gradle.kts"
                val blockedBackend = !includeBackend && (lp.startsWith("backend/") || lp.startsWith("api/") || lp.contains("endpoints.json") || lp.contains("server.js"))
                !blockedOverwrite && !blockedBackend
            }
            parsed.forEach { pf ->
                _activeFileName.value = pf.path
                pushLiveFile(pf)
            }
            extraCount = parsed.size
        }
        updateStep(3, BuildStepState.DONE, "${gradleFiles.size + extraCount} source/Gradle file(s) ready")

        // Merge uploaded ZIP/APK source files when upgrading
        var finalFiles = if (req.attachment != null && req.attachment.extractedFiles.isNotEmpty()) {
            builderEngine.mergeFiles(req.attachment.extractedFiles, _liveFiles.value)
        } else {
            _liveFiles.value
        }
        _liveFiles.value = finalFiles

        // STEP 5: 3-Pass Auto Check & Self-Fix Loop
        updateStep(4, BuildStepState.ACTIVE, "Checking HTML, SVG, JSON, XML & braces...")
        _currentStatus.value = "Step 5/6: Verifying code & auto-fixing errors..."
        nm.notify(NOTIF_ID, buildNotification("Step 5/6: Auto-checking & fixing...", 5, 6, running = true))

        var totalFixed = 0
        for (pass in 1..3) {
            val issues = builderEngine.validateProjectFiles(finalFiles)
            if (issues.isEmpty()) break
            totalFixed += issues.size
            _activeFileName.value = issues.first().filePath
            updateStep(4, BuildStepState.RETRYING, "Auto-fixing ${issues.size} issue(s) (pass $pass/3)...")
            _currentStatus.value = "Step 5/6: Auto-fixing ${issues.size} issue(s)..."
            val fixPrompt = buildString {
                appendLine("Fix ALL errors below and return ONLY the corrected complete files using <<<FILE: path>>> ... <<<END_FILE>>>:")
                issues.forEach { appendLine("- ${it.filePath}: ${it.message}") }
                appendLine()
                issues.map { it.filePath }.distinct().take(4).forEach { p ->
                    val f = finalFiles.firstOrNull { it.path == p }
                    if (f != null) {
                        appendLine("=== BROKEN FILE: ${f.path} ===")
                        appendLine(f.content.take(15_000))
                    }
                }
            }
            val fixed = runCatching {
                builderEngine.parseAiFiles(callAi(fixPrompt, null, 16384).text)
            }.getOrDefault(emptyList())
            if (fixed.isNotEmpty()) {
                finalFiles = builderEngine.mergeFiles(finalFiles, fixed)
                _liveFiles.value = finalFiles
            } else {
                break
            }
        }
        val remaining = builderEngine.validateProjectFiles(finalFiles)
        if (totalFixed > 0 && remaining.isEmpty()) {
            updateStep(4, BuildStepState.FIXED, "Auto-fixed $totalFixed issue(s) — clean!")
        } else if (remaining.isEmpty()) {
            updateStep(4, BuildStepState.DONE, "All ${finalFiles.size} files verified!")
        } else {
            updateStep(4, BuildStepState.DONE, "${remaining.size} warning(s) logged")
        }

        // STEP 6: Disk-Backed Save (NO 2 MB Limit!) + Live Preview Ready
        updateStep(5, BuildStepState.ACTIVE, "Saving $appName (${finalFiles.size} files)...")
        _currentStatus.value = "Step 6/6: Saving $appName..."
        val narration = buildString {
            append("Built $appName (${req.buildType.label} · ${req.targetDevice.label}) via ${htmlResp.modelLabel}. ")
            append(if (includeBackend) "Full-stack backend/API included. " else "Clean standalone local build. ")
            append("Color-matched 1:1 SVG logo + ${finalFiles.size} real file(s)")
            if (req.targetDevice != TargetDevice.IOS) append(" + Gradle APK project ready.") else " ready."
        }

        val project = builderEngine.assembleRealProject(
            name = appName,
            prompt = req.prompt,
            buildType = req.buildType,
            targetDevice = req.targetDevice,
            stack = stack,
            storageMode = storageMode,
            cloudProvider = cloudProvider,
            cloudReason = req.analysis.reasons.joinToString(" | ").ifBlank { null },
            svgIcon = finalSvg,
            files = finalFiles,
            narration = narration
        )

        db.saveProject(project)
        _lastCompletedProject.value = project
        _activeFileName.value = "index.html"
        updateStep(5, BuildStepState.DONE, "Ready — Live Preview, ZIP & APK project!")
        val doneMsg = "✓ Built $appName (${finalFiles.size} files)!"
        _currentStatus.value = doneMsg
        _lastEvent.value = doneMsg
        nm.notify(NOTIF_ID, buildNotification(doneMsg, 6, 6, running = false))
    }

    private fun initialSteps(): List<BuildStepInfo> = listOf(
        BuildStepInfo(0, "Plan & UI Color Palette", "PLAN.md & README.md"),
        BuildStepInfo(1, "Matched 1:1 SVG Logo", "assets/app_icon.svg"),
        BuildStepInfo(2, "Live App / Game Build", "index.html (full code)"),
        BuildStepInfo(3, "Gradle APK & Source Code", "Native / Game engine files"),
        BuildStepInfo(4, "Auto Check & Error Fix", "3-pass verification"),
        BuildStepInfo(5, "Save & Live Preview", "Unlimited disk storage")
    )

    private fun updateStep(index: Int, state: BuildStepState, detail: String? = null) {
        _steps.value = _steps.value.map { step ->
            if (step.index == index) step.copy(state = state, detail = detail ?: step.detail) else step
        }
    }

    private fun pushLiveFile(file: ProjectFile) {
        _liveFiles.value = builderEngine.mergeFiles(_liveFiles.value, listOf(file))
    }

    private fun buildNotification(text: String, step: Int, total: Int, running: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, FryPanApp.CHANNEL_APP_BUILDS)
            .setSmallIcon(R.drawable.ic_fry_pan_mark)
            .setContentTitle(if (running) "Fry Pan Building ($step/$total)" else "Fry Pan Build Finished")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(running)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (running) {
            builder.setProgress(total, step.coerceIn(0, total), step == 0)
            val stopIntent = PendingIntent.getService(
                this, 1,
                Intent(this, ProjectBuildService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop", stopIntent)
        } else {
            builder.setAutoCancel(true)
        }
        return builder.build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    data class BuildJobPayload(
        val request: PendingBuildRequest,
        val storageMode: String,
        val cloudProvider: String?,
        val selectedModel: SelectedModelRef,
        val apiKeys: List<ApiKeyEntry>,
        val systemPrompt: String,
        val localInferenceUrl: String,
        val customSvgIcon: String?
    )

    companion object {
        private const val NOTIF_ID = 9001
        private const val ACTION_RUN_PENDING = "com.frypan.app.action.RUN_BUILD"
        private const val ACTION_STOP = "com.frypan.app.action.STOP_BUILD"

        @Volatile
        private var pendingPayload: BuildJobPayload? = null

        private val _isBuilding = MutableStateFlow(false)
        val isBuilding: StateFlow<Boolean> = _isBuilding.asStateFlow()

        private val _currentStatus = MutableStateFlow("")
        val currentStatus: StateFlow<String> = _currentStatus.asStateFlow()

        private val _steps = MutableStateFlow<List<BuildStepInfo>>(emptyList())
        val steps: StateFlow<List<BuildStepInfo>> = _steps.asStateFlow()

        private val _livePlan = MutableStateFlow("")
        val livePlan: StateFlow<String> = _livePlan.asStateFlow()

        private val _liveFiles = MutableStateFlow<List<ProjectFile>>(emptyList())
        val liveFiles: StateFlow<List<ProjectFile>> = _liveFiles.asStateFlow()

        private val _activeFileName = MutableStateFlow("")
        val activeFileName: StateFlow<String> = _activeFileName.asStateFlow()

        private val _elapsedSeconds = MutableStateFlow(0)
        val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

        private val _lastResearch = MutableStateFlow<List<ResearchResult>>(emptyList())
        val lastResearch: StateFlow<List<ResearchResult>> = _lastResearch.asStateFlow()

        private val _lastCompletedProject = MutableStateFlow<GeneratedProject?>(null)
        val lastCompletedProject: StateFlow<GeneratedProject?> = _lastCompletedProject.asStateFlow()

        private val _lastEvent = MutableStateFlow<String?>(null)
        val lastEvent: StateFlow<String?> = _lastEvent.asStateFlow()

        private val _lastPrompt = MutableStateFlow("")
        val lastPrompt: StateFlow<String> = _lastPrompt.asStateFlow()

        fun clearEvent() { _lastEvent.value = null }

        fun startBuild(context: Context, payload: BuildJobPayload) {
            pendingPayload = payload
            _lastPrompt.value = payload.request.prompt
            val intent = Intent(context, ProjectBuildService::class.java).apply {
                action = ACTION_RUN_PENDING
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopBuild(context: Context) {
            val intent = Intent(context, ProjectBuildService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
