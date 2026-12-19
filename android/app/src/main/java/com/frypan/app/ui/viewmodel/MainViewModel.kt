package com.frypan.app.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.frypan.app.data.local.FryPanDatabase
import com.frypan.app.data.local.SecurePreferences
import com.frypan.app.data.model.ApiKeyEntry
import com.frypan.app.data.model.AppScreen
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.ChatMessage
import com.frypan.app.data.model.DownloadStatus
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.HuggingFaceFile
import com.frypan.app.data.model.HuggingFaceModel
import com.frypan.app.data.model.LocalModelDownload
import com.frypan.app.data.model.PendingBuildRequest
import com.frypan.app.data.model.ProviderType
import com.frypan.app.data.model.ResearchResult
import com.frypan.app.data.model.SelectedModelRef
import com.frypan.app.data.model.TargetDevice
import com.frypan.app.data.repository.AiProviderRepository
import com.frypan.app.data.repository.DetectionResult
import com.frypan.app.data.repository.HuggingFaceRepository
import com.frypan.app.data.repository.ProjectBuilderEngine
import com.frypan.app.data.repository.ResearchRepository
import com.frypan.app.service.ModelDownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appCtx = application.applicationContext
    private val db = FryPanDatabase(appCtx)
    private val prefs = SecurePreferences(appCtx)
    private val aiRepo = AiProviderRepository()
    private val researchRepo = ResearchRepository()
    private val hfRepo = HuggingFaceRepository()
    private val builderEngine = ProjectBuilderEngine(appCtx)

    private val _screen = MutableStateFlow(AppScreen.BUILDER)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _apiKeys = MutableStateFlow(prefs.getApiKeys())
    val apiKeys: StateFlow<List<ApiKeyEntry>> = _apiKeys.asStateFlow()

    private val _selectedModel = MutableStateFlow(prefs.getSelectedModel())
    val selectedModel: StateFlow<SelectedModelRef> = _selectedModel.asStateFlow()

    private val _systemPrompt = MutableStateFlow(prefs.getSystemPrompt())
    val systemPrompt: StateFlow<String> = _systemPrompt.asStateFlow()

    private val _backendUrl = MutableStateFlow(prefs.getBackendUrl())
    val backendUrl: StateFlow<String> = _backendUrl.asStateFlow()

    private val _localInferenceUrl = MutableStateFlow(prefs.getLocalInferenceUrl())
    val localInferenceUrl: StateFlow<String> = _localInferenceUrl.asStateFlow()

    private val _githubToken = MutableStateFlow(prefs.getGithubToken())
    val githubToken: StateFlow<String> = _githubToken.asStateFlow()

    private val _githubRepo = MutableStateFlow(prefs.getGithubRepo())
    val githubRepo: StateFlow<String> = _githubRepo.asStateFlow()

    // Pre-build selections
    private val _selectedBuildType = MutableStateFlow(BuildType.APPLICATION)
    val selectedBuildType: StateFlow<BuildType> = _selectedBuildType.asStateFlow()

    private val _selectedDevice = MutableStateFlow(TargetDevice.ANDROID)
    val selectedDevice: StateFlow<TargetDevice> = _selectedDevice.asStateFlow()

    private val _selectedLanguage = MutableStateFlow("Kotlin (Jetpack Compose)")
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    private val _hasConfirmedBuildSetup = MutableStateFlow(false)
    val hasConfirmedBuildSetup: StateFlow<Boolean> = _hasConfirmedBuildSetup.asStateFlow()

    private val _customLogoPrompt = MutableStateFlow("")
    val customLogoPrompt: StateFlow<String> = _customLogoPrompt.asStateFlow()

    // Composer shared toggles
    private val _researchEnabled = MutableStateFlow(false)
    val researchEnabled: StateFlow<Boolean> = _researchEnabled.asStateFlow()

    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    // Projects
    private val _projects = MutableStateFlow(db.getProjects())
    val projects: StateFlow<List<GeneratedProject>> = _projects.asStateFlow()

    private val _activeProject = MutableStateFlow<GeneratedProject?>(null)
    val activeProject: StateFlow<GeneratedProject?> = _activeProject.asStateFlow()

    private val _pendingCloudDecision = MutableStateFlow<PendingBuildRequest?>(null)
    val pendingCloudDecision: StateFlow<PendingBuildRequest?> = _pendingCloudDecision.asStateFlow()

    private val _isBuilding = MutableStateFlow(false)
    val isBuilding: StateFlow<Boolean> = _isBuilding.asStateFlow()

    private val _buildLog = MutableStateFlow<List<String>>(emptyList())
    val buildLog: StateFlow<List<String>> = _buildLog.asStateFlow()

    private val _lastResearch = MutableStateFlow<List<ResearchResult>>(emptyList())
    val lastResearch: StateFlow<List<ResearchResult>> = _lastResearch.asStateFlow()

    // Chat
    private val _chatMessages = MutableStateFlow(db.getChatMessages())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatBusy = MutableStateFlow(false)
    val isChatBusy: StateFlow<Boolean> = _isChatBusy.asStateFlow()

    // Playground
    private val _playgroundCode = MutableStateFlow(DEFAULT_PLAYGROUND_CODE)
    val playgroundCode: StateFlow<String> = _playgroundCode.asStateFlow()

    private val _playgroundLanguage = MutableStateFlow("HTML / CSS / JS")
    val playgroundLanguage: StateFlow<String> = _playgroundLanguage.asStateFlow()

    private val _isPlaygroundBusy = MutableStateFlow(false)
    val isPlaygroundBusy: StateFlow<Boolean> = _isPlaygroundBusy.asStateFlow()

    // Hugging Face search
    private val _hfResults = MutableStateFlow<List<HuggingFaceModel>>(emptyList())
    val hfResults: StateFlow<List<HuggingFaceModel>> = _hfResults.asStateFlow()

    private val _hfSearching = MutableStateFlow(false)
    val hfSearching: StateFlow<Boolean> = _hfSearching.asStateFlow()

    private val _hfError = MutableStateFlow<String?>(null)
    val hfError: StateFlow<String?> = _hfError.asStateFlow()

    val downloads: StateFlow<Map<String, LocalModelDownload>> = ModelDownloadService.downloads

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    init {
        ModelDownloadService.loadInitialFromDb(appCtx)
        if (_activeProject.value == null) {
            _activeProject.value = _projects.value.firstOrNull()
        }
    }

    fun navigate(target: AppScreen) {
        _screen.value = target
    }

    fun openGameBuilder() {
        _selectedBuildType.value = BuildType.GAME
        _selectedLanguage.value = "HTML / CSS / JS"
        _hasConfirmedBuildSetup.value = false
        _screen.value = AppScreen.BUILDER
    }

    fun openAppBuilder() {
        _selectedBuildType.value = BuildType.APPLICATION
        _selectedLanguage.value = "Kotlin (Jetpack Compose)"
        _hasConfirmedBuildSetup.value = false
        _screen.value = AppScreen.BUILDER
    }

    fun setBuildType(type: BuildType) {
        _selectedBuildType.value = type
    }

    fun setTargetDevice(device: TargetDevice) {
        _selectedDevice.value = device
    }

    fun setLanguage(lang: String) {
        _selectedLanguage.value = lang
    }

    fun confirmBuildSetup() {
        _hasConfirmedBuildSetup.value = true
    }

    fun setCustomLogoPrompt(text: String) {
        _customLogoPrompt.value = text
    }

    fun toggleResearch() {
        _researchEnabled.value = !_researchEnabled.value
    }

    fun setAttachedImage(uri: Uri?) {
        _attachedImageUri.value = uri
    }

    fun clearToast() {
        _statusToast.value = null
    }

    fun selectModel(ref: SelectedModelRef) {
        _selectedModel.value = ref
        prefs.saveSelectedModel(ref)
    }

    fun detectProviderForKey(key: String): DetectionResult = aiRepo.detectProvider(key)

    fun addOrUpdateApiKey(entry: ApiKeyEntry) {
        val list = _apiKeys.value.toMutableList()
        val idx = list.indexOfFirst { it.id == entry.id }
        if (idx >= 0) list[idx] = entry else list.add(entry)
        _apiKeys.value = list
        prefs.saveApiKeys(list)
        if (_selectedModel.value.mode == "smart_local" && entry.enabled) {
            selectModel(
                SelectedModelRef(
                    mode = "api",
                    entryId = entry.id,
                    label = "${entry.provider.displayName} · ${entry.model.ifBlank { entry.provider.defaultModel }}"
                )
            )
        }
        _statusToast.value = "Saved ${entry.provider.displayName} API key"
    }

    fun toggleApiKey(id: String) {
        val list = _apiKeys.value.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
        _apiKeys.value = list
        prefs.saveApiKeys(list)
    }

    fun deleteApiKey(id: String) {
        val list = _apiKeys.value.filterNot { it.id == id }
        _apiKeys.value = list
        prefs.saveApiKeys(list)
        if (_selectedModel.value.entryId == id) {
            selectModel(SelectedModelRef())
        }
    }

    fun saveSystemPrompt(text: String) {
        val words = countWords(text)
        val finalText = if (words > SecurePreferences.MAX_SYSTEM_PROMPT_WORDS) {
            text.trim().split(Regex("\\s+")).take(SecurePreferences.MAX_SYSTEM_PROMPT_WORDS).joinToString(" ")
        } else text
        _systemPrompt.value = finalText
        prefs.saveSystemPrompt(finalText)
        _statusToast.value = "System prompt saved (${countWords(finalText)} / 10,000 words)"
    }

    fun saveBackendUrl(url: String) {
        _backendUrl.value = url.trim()
        prefs.saveBackendUrl(url.trim())
        _statusToast.value = "Backend URL saved"
    }

    fun saveLocalInferenceUrl(url: String) {
        _localInferenceUrl.value = url.trim()
        prefs.saveLocalInferenceUrl(url.trim())
        _statusToast.value = "Local inference URL saved"
    }

    fun saveGithubConfig(token: String, repo: String) {
        _githubToken.value = token.trim()
        _githubRepo.value = repo.trim()
        prefs.saveGithubToken(token.trim())
        prefs.saveGithubRepo(repo.trim())
        _statusToast.value = "GitHub APK build config saved"
    }

    fun startBuilderPrompt(rawPrompt: String, projectName: String = "") {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return

        _hasConfirmedBuildSetup.value = true
        val uri = _attachedImageUri.value
        val useResearch = _researchEnabled.value
        val type = _selectedBuildType.value
        val device = _selectedDevice.value
        val lang = _selectedLanguage.value
        val logoHint = _customLogoPrompt.value

        viewModelScope.launch {
            val imgB64 = uri?.let { encodeUriToBase64(it) }
            _attachedImageUri.value = null
            val analysis = builderEngine.analyzeCloudRequirement(prompt)
            val request = PendingBuildRequest(
                projectName = projectName,
                prompt = prompt,
                buildType = type,
                targetDevice = device,
                language = lang,
                customLogoPrompt = logoHint,
                imageBase64 = imgB64,
                useResearch = useResearch,
                analysis = analysis
            )
            // Smart DB rule: ask BEFORE finishing ONLY when cloud DB / hosting is genuinely needed
            if (analysis.requiresCloud) {
                _pendingCloudDecision.value = request
            } else {
                executeBuild(request, storageMode = "local", cloudProvider = null)
            }
        }
    }

    fun resolveCloudDecision(optionId: String) {
        val req = _pendingCloudDecision.value ?: return
        _pendingCloudDecision.value = null
        if (optionId == "local") {
            executeBuild(req, storageMode = "local", cloudProvider = null)
        } else {
            executeBuild(req, storageMode = "cloud", cloudProvider = optionId)
        }
    }

    fun dismissCloudDecision() {
        _pendingCloudDecision.value = null
    }

    private fun executeBuild(req: PendingBuildRequest, storageMode: String, cloudProvider: String?) {
        _isBuilding.value = true
        _buildLog.value = listOf("Analyzing prompt logic, architecture & physics...")

        viewModelScope.launch {
            try {
                var researchContext = ""
                if (req.useResearch) {
                    appendLog("Researching Wikipedia, GitHub, Reddit, Stack Overflow, ResearchGate, IMDb, NVD & OWASP...")
                    val results = researchRepo.searchAll(req.prompt)
                    _lastResearch.value = results
                    researchContext = researchRepo.formatForPrompt(results)
                    appendLog("Collected ${results.size} live research references.")
                }

                appendLog("Generating crisp 1:1 SVG app icon...")
                appendLog("Scaffolding folders: frontend/, api/, backend/, database/, assets/icon/...")
                if (req.targetDevice == TargetDevice.ANDROID || req.targetDevice == TargetDevice.BOTH) {
                    appendLog("Adding Android Kotlin + GitHub Actions APK workflow...")
                }
                if (req.targetDevice == TargetDevice.IOS || req.targetDevice == TargetDevice.BOTH) {
                    appendLog("Adding iOS SwiftUI target...")
                }

                val aiPrompt = buildString {
                    appendLine("Generate complete architecture, logic, physics (if game), security best practices, and key code files for:")
                    appendLine("Type: ${req.buildType.label}")
                    appendLine("Target Device: ${req.targetDevice.label}")
                    appendLine("Language / Stack: ${req.language}")
                    appendLine("Storage Mode: ${if (storageMode == "cloud") "Cloud ($cloudProvider)" else "Local On-Device SQLite"}")
                    appendLine("Prompt: ${req.prompt}")
                    if (req.customLogoPrompt.isNotBlank()) appendLine("Custom Logo Instructions: ${req.customLogoPrompt}")
                    if (researchContext.isNotBlank()) {
                        appendLine()
                        appendLine("[Live Internet Research Context]")
                        appendLine(researchContext)
                    }
                }

                var aiNotes = ""
                val sel = _selectedModel.value
                if (sel.mode != "smart_local") {
                    appendLog("Consulting ${sel.label}...")
                    runCatching {
                        callSelectedAi(aiPrompt, req.imageBase64)
                    }.onSuccess { resp ->
                        aiNotes = resp.text
                        appendLog("Received implementation plan from ${resp.modelLabel}.")
                    }.onFailure { err ->
                        appendLog("AI call note: ${err.message} — completing scaffold with built-in Fry Pan engine.")
                    }
                } else {
                    appendLog("Built with Fry Pan Core (add API keys or local HF models for expanded AI reasoning).")
                }

                val project = builderEngine.buildProject(
                    requestedName = req.projectName,
                    prompt = req.prompt,
                    buildType = req.buildType,
                    targetDevice = req.targetDevice,
                    language = req.language,
                    storageMode = storageMode,
                    cloudProvider = cloudProvider,
                    cloudReason = req.analysis.reasons.joinToString(" | ").ifBlank { null },
                    customLogoPrompt = req.customLogoPrompt,
                    aiImplementationNotes = aiNotes
                )

                db.saveProject(project)
                _projects.value = db.getProjects()
                _activeProject.value = project
                appendLog("Done! ${project.files.size} files generated · Storage: ${project.storageMode.uppercase()} · 1:1 SVG Icon ready.")
                _statusToast.value = "Built ${project.name} (${project.files.size} files)"
            } finally {
                _isBuilding.value = false
            }
        }
    }

    fun openProject(project: GeneratedProject) {
        _activeProject.value = project
        _screen.value = AppScreen.BUILDER
    }

    fun deleteProject(id: String) {
        db.deleteProject(id)
        _projects.value = db.getProjects()
        if (_activeProject.value?.id == id) {
            _activeProject.value = _projects.value.firstOrNull()
        }
    }

    fun shareProjectZip(project: GeneratedProject) {
        viewModelScope.launch {
            runCatching {
                val zip = builderEngine.exportProjectZip(project)
                shareFile(zip, "application/zip", "Download ${project.name} Full Source Code")
            }.onFailure { _statusToast.value = "ZIP export error: ${it.message}" }
        }
    }

    fun shareProjectSvg(project: GeneratedProject) {
        viewModelScope.launch {
            runCatching {
                val svg = builderEngine.exportSvgIcon(project)
                shareFile(svg, "image/svg+xml", "Save ${project.name} 1:1 SVG Icon")
            }.onFailure { _statusToast.value = "SVG export error: ${it.message}" }
        }
    }

    fun buildProjectApkOnGithub(project: GeneratedProject) {
        val token = _githubToken.value
        val repo = _githubRepo.value
        if (token.isBlank() || repo.isBlank()) {
            _statusToast.value = "Add your GitHub Token & Repo (owner/repo) in Settings to trigger cloud APK builds."
            _screen.value = AppScreen.SETTINGS
            return
        }
        viewModelScope.launch {
            _isBuilding.value = true
            appendLog("Uploading ${project.name} to GitHub ($repo) to build real APK...")
            runCatching {
                builderEngine.pushProjectToGithubAndBuildApk(token, repo, project)
            }.onSuccess { (repoUrl, releaseUrl) ->
                val updated = project.copy(repoUrl = repoUrl, apkUrl = releaseUrl)
                db.saveProject(updated)
                _projects.value = db.getProjects()
                _activeProject.value = updated
                appendLog("APK workflow pushed! Check: $releaseUrl")
                _statusToast.value = "Pushed to GitHub! APK build started."
            }.onFailure {
                appendLog("GitHub APK trigger error: ${it.message}")
                _statusToast.value = "GitHub error: ${it.message}"
            }
            _isBuilding.value = false
        }
    }

    fun sendChat(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val uri = _attachedImageUri.value
        val useResearch = _researchEnabled.value

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = text,
            imageUri = uri?.toString()
        )
        db.saveChatMessage(userMsg)
        _chatMessages.value = _chatMessages.value + userMsg
        _attachedImageUri.value = null
        _isChatBusy.value = true

        viewModelScope.launch {
            try {
                val imgB64 = uri?.let { encodeUriToBase64(it) }
                val researchResults = if (useResearch) researchRepo.searchAll(text) else emptyList()
                val promptWithResearch = if (researchResults.isNotEmpty()) {
                    "$text\n\n[Live Internet Research Sources]\n${researchRepo.formatForPrompt(researchResults)}"
                } else text

                val sel = _selectedModel.value
                val reply = if (sel.mode == "smart_local") {
                    val hint = if (researchResults.isNotEmpty()) {
                        "\n\nLive research found ${researchResults.size} references across Wikipedia, GitHub, Reddit, Stack Overflow, Research papers, IMDb, NVD Security & more — tap any citation below."
                    } else ""
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = "Fry Pan Core is active in offline mode. Add an API key (Gemini, OpenRouter, ChatGPT, Grok, DeepSeek, Kimi, Claude, Qwen, or Custom Endpoint) in Settings — or download a local Hugging Face model — for full live AI conversations.$hint",
                        modelUsed = sel.label,
                        researchResults = researchResults
                    )
                } else {
                    val resp = callSelectedAi(promptWithResearch, imgB64)
                    val extra = if (resp.contributors.size > 1) "\n\n_Synthesized from: ${resp.contributors.joinToString(", ")}_" else ""
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = resp.text + extra,
                        modelUsed = resp.modelLabel,
                        researchResults = researchResults
                    )
                }
                db.saveChatMessage(reply)
                _chatMessages.value = _chatMessages.value + reply
            } catch (e: Exception) {
                val errMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    content = "Error: ${e.message ?: "Unable to reach AI provider."}",
                    modelUsed = _selectedModel.value.label
                )
                db.saveChatMessage(errMsg)
                _chatMessages.value = _chatMessages.value + errMsg
            } finally {
                _isChatBusy.value = false
            }
        }
    }

    fun clearChat() {
        db.clearChatMessages()
        _chatMessages.value = emptyList()
    }

    fun updatePlaygroundCode(code: String) {
        _playgroundCode.value = code
    }

    fun setPlaygroundLanguage(lang: String) {
        _playgroundLanguage.value = lang
    }

    fun askPlaygroundAi(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        _isPlaygroundBusy.value = true
        val useResearch = _researchEnabled.value

        viewModelScope.launch {
            try {
                val research = if (useResearch) researchRepo.formatForPrompt(researchRepo.searchAll(clean)) else ""
                val fullPrompt = buildString {
                    appendLine("Language: ${_playgroundLanguage.value}")
                    appendLine("Return clean, runnable code ONLY (no unnecessary prose). If HTML/CSS/JS, include everything inline so it renders directly in WebView.")
                    appendLine("Task: $clean")
                    appendLine()
                    appendLine("Current code:")
                    appendLine(_playgroundCode.value.take(4000))
                    if (research.isNotBlank()) {
                        appendLine()
                        appendLine("[Research]")
                        appendLine(research)
                    }
                }
                val resp = if (_selectedModel.value.mode == "smart_local") {
                    _statusToast.value = "Connect an AI API key in Settings to rewrite playground code with live AI."
                    return@launch
                } else {
                    callSelectedAi(fullPrompt, null)
                }
                val extracted = extractCodeBlock(resp.text)
                _playgroundCode.value = extracted
                _statusToast.value = "Code updated by ${resp.modelLabel}"
            } catch (e: Exception) {
                _statusToast.value = "Playground AI error: ${e.message}"
            } finally {
                _isPlaygroundBusy.value = false
            }
        }
    }

    // Hugging Face Hub
    fun searchHuggingFace(query: String) {
        _hfSearching.value = true
        _hfError.value = null
        viewModelScope.launch {
            runCatching { hfRepo.searchModels(query) }
                .onSuccess { _hfResults.value = it }
                .onFailure { _hfError.value = it.message ?: "Search failed" }
            _hfSearching.value = false
        }
    }

    fun loadModelFiles(modelId: String, onLoaded: (List<HuggingFaceFile>) -> Unit) {
        viewModelScope.launch {
            val files = hfRepo.fetchModelFiles(modelId)
            onLoaded(files)
        }
    }

    fun startModelDownload(modelId: String, file: HuggingFaceFile) {
        ModelDownloadService.start(
            context = appCtx,
            modelId = modelId,
            filename = file.filename,
            downloadUrl = file.downloadUrl,
            totalBytes = file.sizeBytes,
            estRamGb = file.estimatedRamGb
        )
        _statusToast.value = "Downloading ${file.filename} — check Notification Bar for live % & controls"
    }

    fun pauseModelDownload(id: String) = ModelDownloadService.pause(appCtx, id)
    fun resumeModelDownload(id: String) = ModelDownloadService.resume(appCtx, id)
    fun stopModelDownload(id: String) {
        ModelDownloadService.stop(appCtx, id)
        _statusToast.value = "Stopped & reset download to 0%"
    }

    fun deleteDownloadedModel(model: LocalModelDownload) {
        ModelDownloadService.remove(appCtx, model)
        _statusToast.value = "Removed ${model.filename}"
    }

    fun getDownloadedLocalModels(): List<LocalModelDownload> =
        downloads.value.values.filter { it.status == DownloadStatus.COMPLETED }

    private suspend fun callSelectedAi(prompt: String, imageBase64: String?) = when (_selectedModel.value.mode) {
        "together" -> aiRepo.callTogether(_apiKeys.value, _systemPrompt.value, prompt, imageBase64)
        "local_hf" -> aiRepo.callLocalServer(
            _localInferenceUrl.value,
            _selectedModel.value.entryId,
            _systemPrompt.value,
            prompt
        )
        else -> {
            val entry = _apiKeys.value.firstOrNull { it.id == _selectedModel.value.entryId && it.enabled }
                ?: _apiKeys.value.firstOrNull { it.enabled }
                ?: throw IllegalStateException("No active API key configured. Open Settings to add one.")
            aiRepo.callSingle(entry, _systemPrompt.value, prompt, imageBase64)
        }
    }

    private suspend fun encodeUriToBase64(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            appCtx.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                val maxSide = 1024
                val ratio = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
                val scaled = if (ratio < 1f) {
                    Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
                } else bmp
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            }
        }.getOrNull()
    }

    private fun shareFile(file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appCtx.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun appendLog(line: String) {
        _buildLog.value = _buildLog.value + line
    }

    private fun extractCodeBlock(text: String): String {
        val regex = Regex("```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```")
        return regex.find(text)?.groupValues?.get(1)?.trim() ?: text.trim()
    }

    companion object {
        fun countWords(text: String): Int =
            text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

        val DEFAULT_PLAYGROUND_CODE = """<!doctype html>
<html>
<head>
  <meta name="viewport" content="width=device-width,initial-scale=1"/>
  <style>
    body { background: #fff; color: #000; font-family: sans-serif; padding: 20px; text-align: center; }
    .box { border: 2px solid #000; padding: 24px; border-radius: 12px; }
    button { background: #000; color: #fff; border: none; padding: 12px 20px; font-weight: 700; margin-top: 12px; }
  </style>
</head>
<body>
  <div class="box">
    <h2>Fry Pan Coding Playground</h2>
    <p id="out">Tap the button or ask AI below to edit this code live.</p>
    <button onclick="document.getElementById('out').textContent='Live JS works! ' + new Date().toLocaleTimeString()">Run Test</button>
  </div>
</body>
</html>"""
    }
}
