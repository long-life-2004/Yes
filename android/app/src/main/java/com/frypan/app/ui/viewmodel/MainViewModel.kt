package com.frypan.app.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.frypan.app.data.local.FryPanDatabase
import com.frypan.app.data.local.SecurePreferences
import com.frypan.app.data.model.ApiKeyEntry
import com.frypan.app.data.model.AppScreen
import com.frypan.app.data.model.AttachedFile
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.ChatMessage
import com.frypan.app.data.model.DownloadStatus
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.HuggingFaceFile
import com.frypan.app.data.model.HuggingFaceModel
import com.frypan.app.data.model.LocalModelDownload
import com.frypan.app.data.model.PendingBuildRequest
import com.frypan.app.data.model.ProjectFile
import com.frypan.app.data.model.ProviderType
import com.frypan.app.data.model.ResearchResult
import com.frypan.app.data.model.SelectedModelRef
import com.frypan.app.data.model.TargetDevice
import com.frypan.app.data.repository.AiProviderRepository
import com.frypan.app.data.repository.DetectionResult
import com.frypan.app.data.repository.FileAnalyzerEngine
import com.frypan.app.data.repository.HuggingFaceRepository
import com.frypan.app.data.repository.ProjectBuilderEngine
import com.frypan.app.data.repository.ResearchRepository
import com.frypan.app.service.ModelDownloadService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
    private val fileAnalyzer = FileAnalyzerEngine(appCtx)

    private val _screen = MutableStateFlow(AppScreen.BUILDER)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _apiKeys = MutableStateFlow(prefs.getApiKeys())
    val apiKeys: StateFlow<List<ApiKeyEntry>> = _apiKeys.asStateFlow()

    private val _isDetectingModels = MutableStateFlow(false)
    val isDetectingModels: StateFlow<Boolean> = _isDetectingModels.asStateFlow()

    private val _modelDetectStatus = MutableStateFlow("")
    val modelDetectStatus: StateFlow<String> = _modelDetectStatus.asStateFlow()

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

    // Simple 2-step selections (no manual language selection needed!)
    private val _selectedBuildType = MutableStateFlow(BuildType.APPLICATION)
    val selectedBuildType: StateFlow<BuildType> = _selectedBuildType.asStateFlow()

    private val _selectedDevice = MutableStateFlow(TargetDevice.ANDROID)
    val selectedDevice: StateFlow<TargetDevice> = _selectedDevice.asStateFlow()

    private val _customLogoPrompt = MutableStateFlow("")
    val customLogoPrompt: StateFlow<String> = _customLogoPrompt.asStateFlow()

    // Composer shared toggles + universal file attachment
    private val _researchEnabled = MutableStateFlow(false)
    val researchEnabled: StateFlow<Boolean> = _researchEnabled.asStateFlow()

    private val _attachedFile = MutableStateFlow<AttachedFile?>(null)
    val attachedFile: StateFlow<AttachedFile?> = _attachedFile.asStateFlow()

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

    fun getAutoStackPreview(): String =
        builderEngine.autoSelectStack("", _selectedBuildType.value, _selectedDevice.value)

    fun navigate(target: AppScreen) { _screen.value = target }

    fun openGameBuilder() {
        _selectedBuildType.value = BuildType.GAME
        _screen.value = AppScreen.BUILDER
    }

    fun openAppBuilder() {
        _selectedBuildType.value = BuildType.APPLICATION
        _screen.value = AppScreen.BUILDER
    }

    fun setBuildType(type: BuildType) { _selectedBuildType.value = type }
    fun setTargetDevice(device: TargetDevice) { _selectedDevice.value = device }
    fun setCustomLogoPrompt(text: String) { _customLogoPrompt.value = text }
    fun toggleResearch() { _researchEnabled.value = !_researchEnabled.value }
    fun clearAttachment() { _attachedFile.value = null }
    fun clearToast() { _statusToast.value = null }

    fun attachUri(uri: Uri) {
        viewModelScope.launch {
            _statusToast.value = "Reading file..."
            runCatching { fileAnalyzer.readUri(uri) }
                .onSuccess { file ->
                    _attachedFile.value = file
                    _statusToast.value = "Attached: ${file.name} (${file.summary})"
                }
                .onFailure { err ->
                    _statusToast.value = "Could not read file: ${err.message}"
                }
        }
    }

    fun selectModel(ref: SelectedModelRef) {
        _selectedModel.value = ref
        prefs.saveSelectedModel(ref)
    }

    fun detectProviderForKey(key: String): DetectionResult = aiRepo.detectProvider(key)

    /**
     * Zero-typing API connector: user selects company (or auto-detects from key) and pastes API key.
     * Fry Pan hits the real provider models API, discovers ALL available models, saves them,
     * and connects immediately to the strongest model!
     */
    fun autoConnectApiKey(
        provider: ProviderType,
        apiKey: String,
        customEndpointUrl: String,
        customModelName: String
    ) {
        viewModelScope.launch {
            _isDetectingModels.value = true
            _modelDetectStatus.value = "Scanning ${provider.displayName} models with your key..."

            if (provider == ProviderType.CUSTOM) {
                val model = customModelName.ifBlank { "custom-model" }
                val entry = ApiKeyEntry(
                    id = UUID.randomUUID().toString(),
                    label = model,
                    provider = ProviderType.CUSTOM,
                    apiKey = apiKey,
                    model = model,
                    customEndpointUrl = customEndpointUrl,
                    availableModels = listOf(model),
                    enabled = true
                )
                persistAndSelect(entry, "Connected custom endpoint: $model")
                _isDetectingModels.value = false
                return@launch
            }

            runCatching {
                aiRepo.connectAndDetectWorkingModel(provider, apiKey) { stepMsg ->
                    _modelDetectStatus.value = stepMsg
                }
            }.onSuccess { result ->
                val entry = ApiKeyEntry(
                    id = UUID.randomUUID().toString(),
                    label = result.workingModel,
                    provider = provider,
                    apiKey = apiKey,
                    model = result.workingModel,
                    availableModels = listOf(result.workingModel),
                    enabled = true
                )
                persistAndSelect(entry, "✓ Connected: ${provider.displayName} · ${result.workingModel}")
            }.onFailure { err ->
                val msg = "✗ Connection failed: ${err.message ?: "No working model found"}"
                _modelDetectStatus.value = msg
                _statusToast.value = msg
            }
            _isDetectingModels.value = false
        }
    }

    fun refreshEntryModels(entry: ApiKeyEntry) {
        viewModelScope.launch {
            _isDetectingModels.value = true
            _modelDetectStatus.value = "Re-verifying working model for ${entry.provider.displayName}..."
            runCatching {
                aiRepo.connectAndDetectWorkingModel(entry.provider, entry.apiKey) { stepMsg ->
                    _modelDetectStatus.value = stepMsg
                }
            }.onSuccess { res ->
                val updated = entry.copy(
                    label = res.workingModel,
                    model = res.workingModel,
                    availableModels = listOf(res.workingModel)
                )
                val list = _apiKeys.value.map { if (it.id == entry.id) updated else it }
                _apiKeys.value = list
                prefs.saveApiKeys(list)
                selectModel(
                    SelectedModelRef(
                        mode = "api",
                        entryId = updated.id,
                        modelName = res.workingModel,
                        label = res.workingModel
                    )
                )
                val msg = "✓ Verified: ${entry.provider.displayName} · ${res.workingModel}"
                _modelDetectStatus.value = msg
                _statusToast.value = msg
            }.onFailure { err ->
                val msg = "✗ Verify failed: ${err.message}"
                _modelDetectStatus.value = msg
                _statusToast.value = msg
            }
            _isDetectingModels.value = false
        }
    }

    fun selectEntryDefaultModel(entryId: String, modelId: String) {
        val list = _apiKeys.value.map { if (it.id == entryId) it.copy(model = modelId, label = modelId) else it }
        _apiKeys.value = list
        prefs.saveApiKeys(list)
        val entry = list.firstOrNull { it.id == entryId }
        if (entry != null) {
            selectModel(
                SelectedModelRef(
                    mode = "api",
                    entryId = entry.id,
                    modelName = modelId,
                    label = modelId
                )
            )
        }
    }

    private fun persistAndSelect(entry: ApiKeyEntry, msg: String) {
        // Replace existing entry for same provider + same API key to avoid duplicates
        val filtered = _apiKeys.value.filterNot { it.provider == entry.provider && it.apiKey == entry.apiKey }
        val list = filtered + entry
        _apiKeys.value = list
        prefs.saveApiKeys(list)
        selectModel(
            SelectedModelRef(
                mode = "api",
                entryId = entry.id,
                modelName = entry.model,
                label = entry.model
            )
        )
        _modelDetectStatus.value = msg
        _statusToast.value = msg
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
        if (_selectedModel.value.entryId == id) selectModel(SelectedModelRef())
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
        _statusToast.value = "GitHub APK builder config saved"
    }

    fun startBuilderPrompt(rawPrompt: String, projectName: String = "") {
        val attachment = _attachedFile.value
        val prompt = rawPrompt.trim().ifBlank {
            if (attachment != null) "Analyze, upgrade, and rebuild ${attachment.name}" else ""
        }
        if (prompt.isEmpty()) return

        val useResearch = _researchEnabled.value
        val type = _selectedBuildType.value
        val device = _selectedDevice.value
        val logoHint = _customLogoPrompt.value
        _attachedFile.value = null

        val analysis = builderEngine.analyzeCloudRequirement(prompt)
        val request = PendingBuildRequest(
            projectName = projectName,
            prompt = prompt,
            buildType = type,
            targetDevice = device,
            customLogoPrompt = logoHint,
            attachment = attachment,
            useResearch = useResearch,
            analysis = analysis
        )

        if (analysis.requiresCloud) {
            _pendingCloudDecision.value = request
        } else {
            executeBuild(request, storageMode = "local", cloudProvider = null)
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

    fun dismissCloudDecision() { _pendingCloudDecision.value = null }

    /**
     * Autonomous multi-step AI App Builder pipeline:
     * 1. Auto-selects the ideal languages/stack for the project & device
     * 2. Optionally runs live Internet Research across major sites
     * 3. Reads any uploaded Gallery image, ZIP project, APK archive, or code file
     * 4. Asks AI to narrate & generate real project files (<<<FILE: path>>> ... <<<END_FILE>>>)
     * 5. Runs static verification checks (JSON, XML, SVG 1:1, brace balance)
     * 6. Automatically self-repairs detected bugs if an AI model is connected!
     */
    private fun executeBuild(req: PendingBuildRequest, storageMode: String, cloudProvider: String?) {
        _isBuilding.value = true
        val stack = builderEngine.autoSelectStack(req.prompt, req.buildType, req.targetDevice)
        _buildLog.value = listOf(
            "Step 1/6: Analyzing request & auto-selecting stack -> $stack",
            "Step 2/6: Storage policy -> ${if (storageMode == "cloud") "Cloud ($cloudProvider)" else "Local On-Device SQLite"}"
        )

        viewModelScope.launch {
            try {
                var researchContext = ""
                if (req.useResearch) {
                    appendLog("Researching Wikipedia, GitHub, Reddit, Stack Overflow, OpenAlex, IMDb, NVD & OWASP...")
                    val results = researchRepo.searchAll(req.prompt)
                    _lastResearch.value = results
                    researchContext = researchRepo.formatForPrompt(results)
                    appendLog("Collected ${results.size} live research sources.")
                }

                if (req.attachment != null) {
                    appendLog("Read attached file: ${req.attachment.name} (${req.attachment.summary})")
                }

                val agentPrompt = buildString {
                    appendLine("You are Fry Pan, an autonomous full-stack AI App & Game Builder.")
                    appendLine("First, briefly explain in plain text what you are building, which architecture & logic/physics you chose, and every file you are creating or upgrading.")
                    appendLine("Then output REAL complete source files using this exact format for EACH file:")
                    appendLine("<<<FILE: relative/path/file.ext>>>")
                    appendLine("...full runnable file contents...")
                    appendLine("<<<END_FILE>>>")
                    appendLine()
                    appendLine("Target Type: ${req.buildType.label}")
                    appendLine("Target Device: ${req.targetDevice.label}")
                    appendLine("Auto-Selected Stack: $stack (use any additional languages/frameworks needed!)")
                    appendLine("Storage Mode: ${if (storageMode == "cloud") "Cloud ($cloudProvider)" else "Local SQLite on-device"}")
                    appendLine("User Requirement: ${req.prompt}")
                    if (req.customLogoPrompt.isNotBlank()) appendLine("Logo instructions (1:1 SVG): ${req.customLogoPrompt}")
                    if (req.attachment != null && req.attachment.textContent.isNotBlank()) {
                        appendLine()
                        appendLine("[UPLOADED FILE / ARCHIVE TO ANALYZE, FIX, OR UPGRADE]")
                        appendLine(req.attachment.textContent.take(28_000))
                    }
                    if (researchContext.isNotBlank()) {
                        appendLine()
                        appendLine("[LIVE INTERNET RESEARCH]")
                        appendLine(researchContext)
                    }
                }

                var aiFiles = emptyList<ProjectFile>()
                var aiNotes = ""
                var narration = ""
                val sel = _selectedModel.value

                if (sel.mode != "smart_local") {
                    appendLog("Step 3/6: Calling ${sel.label} to generate architecture & real files...")
                    runCatching {
                        callSelectedAi(agentPrompt, req.attachment?.imageBase64)
                    }.onSuccess { resp ->
                        aiNotes = resp.text
                        aiFiles = builderEngine.parseAiFiles(resp.text)
                        narration = builderEngine.extractNarration(resp.text)
                        appendLog("Step 4/6: AI emitted ${aiFiles.size} file(s) via ${resp.modelLabel}.")
                    }.onFailure { err ->
                        appendLog("AI call issue: ${err.message} — completing build with Fry Pan Core engine.")
                        narration = "Built with Fry Pan Core ($stack). Connect or check your AI API key in Settings for expanded code generation."
                    }
                } else {
                    appendLog("Step 3/6: Generating complete multi-folder scaffold using Fry Pan Core...")
                    narration = "Built ${req.buildType.label} for ${req.targetDevice.label} using auto-selected stack ($stack) with frontend, API, backend, database, 1:1 SVG app icon, and GitHub Actions APK workflow."
                }

                var project = builderEngine.buildProject(
                    requestedName = req.projectName,
                    prompt = req.prompt,
                    buildType = req.buildType,
                    targetDevice = req.targetDevice,
                    detectedStack = stack,
                    storageMode = storageMode,
                    cloudProvider = cloudProvider,
                    cloudReason = req.analysis.reasons.joinToString(" | ").ifBlank { null },
                    customLogoPrompt = req.customLogoPrompt,
                    attachment = req.attachment,
                    aiGeneratedFiles = aiFiles,
                    aiImplementationNotes = aiNotes,
                    narration = narration
                )

                // Step 5: Self-check & autonomous auto-fix loop!
                appendLog("Step 5/6: Running static checks (JSON, XML, SVG 1:1, brace balance)...")
                val issues = builderEngine.validateProjectFiles(project.files)
                if (issues.isNotEmpty()) {
                    appendLog("Detected ${issues.size} issue(s): ${issues.joinToString { "${it.filePath}: ${it.message}" }}")
                    if (sel.mode != "smart_local") {
                        appendLog("Running autonomous self-fix pass...")
                        val fixPrompt = buildString {
                            appendLine("Fix ONLY the following errors in the project files and return corrected files using <<<FILE: path>>> ... <<<END_FILE>>>:")
                            issues.forEach { appendLine("- ${it.filePath}: ${it.message}") }
                            appendLine()
                            issues.map { it.filePath }.distinct().forEach { p ->
                                val f = project.files.firstOrNull { it.path == p }
                                if (f != null) {
                                    appendLine("=== BROKEN FILE: ${f.path} ===")
                                    appendLine(f.content.take(4000))
                                }
                            }
                        }
                        runCatching { callSelectedAi(fixPrompt, null) }.onSuccess { fixResp ->
                            val fixedFiles = builderEngine.parseAiFiles(fixResp.text)
                            if (fixedFiles.isNotEmpty()) {
                                project = project.copy(files = builderEngine.mergeFiles(project.files, fixedFiles))
                                val remaining = builderEngine.validateProjectFiles(project.files)
                                appendLog("Self-fix applied to ${fixedFiles.size} file(s). Remaining issues: ${remaining.size}.")
                            }
                        }
                    }
                } else {
                    appendLog("All ${project.files.size} files passed static verification!")
                }

                db.saveProject(project)
                _projects.value = db.getProjects()
                _activeProject.value = project
                appendLog("Step 6/6: Finished ${project.name}! Ready for Preview, ZIP source download, 1:1 SVG & .APK build.")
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
        if (_activeProject.value?.id == id) _activeProject.value = _projects.value.firstOrNull()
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
            _statusToast.value = "Add GitHub Token & Repo (owner/repo) in Settings to generate a real .APK link."
            _screen.value = AppScreen.SETTINGS
            return
        }
        viewModelScope.launch {
            _isBuilding.value = true
            appendLog("Pushing ${project.name} to GitHub ($repo) to compile APK...")
            runCatching {
                builderEngine.pushProjectToGithubAndBuildApk(token, repo, project)
            }.onSuccess { (repoUrl, releaseUrl) ->
                val updated = project.copy(repoUrl = repoUrl, apkUrl = releaseUrl)
                db.saveProject(updated)
                _projects.value = db.getProjects()
                _activeProject.value = updated
                appendLog("APK workflow pushed! Direct release URL: $releaseUrl")
                _statusToast.value = "APK build started on GitHub!"
            }.onFailure {
                appendLog("GitHub APK error: ${it.message}")
                _statusToast.value = "GitHub error: ${it.message}"
            }
            _isBuilding.value = false
        }
    }

    fun sendChat(rawText: String) {
        val attachment = _attachedFile.value
        val text = rawText.trim().ifBlank {
            if (attachment != null) "Analyze ${attachment.name} and explain its structure, logic, and improvements." else ""
        }
        if (text.isEmpty()) return
        val useResearch = _researchEnabled.value

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = text,
            attachedFileName = attachment?.name
        )
        db.saveChatMessage(userMsg)
        _chatMessages.value = _chatMessages.value + userMsg
        _attachedFile.value = null
        _isChatBusy.value = true

        viewModelScope.launch {
            try {
                val researchResults = if (useResearch) researchRepo.searchAll(text) else emptyList()
                val fullPrompt = buildString {
                    appendLine(text)
                    if (attachment != null && attachment.textContent.isNotBlank()) {
                        appendLine()
                        appendLine("[ATTACHED FILE: ${attachment.name} — ${attachment.summary}]")
                        appendLine(attachment.textContent.take(28_000))
                    }
                    if (researchResults.isNotEmpty()) {
                        appendLine()
                        appendLine("[Live Internet Research Sources]")
                        appendLine(researchRepo.formatForPrompt(researchResults))
                    }
                }

                val sel = _selectedModel.value
                val reply = if (sel.mode == "smart_local") {
                    val fileSummary = attachment?.let { "\n\nFile read locally: **${it.name}** — ${it.summary}\n${it.textContent.take(1200)}" }.orEmpty()
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = "Fry Pan Core is offline. Paste your API key in Settings (zero typing — auto-detects all models!) for full AI answers.$fileSummary",
                        modelUsed = sel.label,
                        researchResults = researchResults
                    )
                } else {
                    val resp = callSelectedAi(fullPrompt, attachment?.imageBase64)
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

    fun updatePlaygroundCode(code: String) { _playgroundCode.value = code }
    fun setPlaygroundLanguage(lang: String) { _playgroundLanguage.value = lang }

    fun askPlaygroundAi(rawPrompt: String) {
        val attachment = _attachedFile.value
        val clean = rawPrompt.trim().ifBlank {
            if (attachment != null) "Load, inspect, and improve ${attachment.name}" else ""
        }
        if (clean.isEmpty()) return
        _attachedFile.value = null
        _isPlaygroundBusy.value = true
        val useResearch = _researchEnabled.value

        viewModelScope.launch {
            try {
                val research = if (useResearch) researchRepo.formatForPrompt(researchRepo.searchAll(clean)) else ""
                val fullPrompt = buildString {
                    appendLine("Language: ${_playgroundLanguage.value}")
                    appendLine("Return clean, runnable code ONLY.")
                    appendLine("Task: $clean")
                    appendLine()
                    appendLine("Current code:")
                    appendLine(_playgroundCode.value.take(4000))
                    if (attachment != null && attachment.textContent.isNotBlank()) {
                        appendLine()
                        appendLine("[ATTACHED FILE: ${attachment.name}]")
                        appendLine(attachment.textContent.take(15_000))
                    }
                    if (research.isNotBlank()) {
                        appendLine()
                        appendLine("[Research]")
                        appendLine(research)
                    }
                }
                if (_selectedModel.value.mode == "smart_local") {
                    if (attachment != null && attachment.textContent.isNotBlank()) {
                        _playgroundCode.value = attachment.textContent
                        _statusToast.value = "Loaded ${attachment.name} into Playground"
                    } else {
                        _statusToast.value = "Connect an AI API key in Settings to rewrite playground code."
                    }
                    return@launch
                }
                val resp = callSelectedAi(fullPrompt, attachment?.imageBase64)
                _playgroundCode.value = extractCodeBlock(resp.text)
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
        viewModelScope.launch { onLoaded(hfRepo.fetchModelFiles(modelId)) }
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
        _statusToast.value = "Downloading ${file.filename} — live % in Notification Bar"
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

    private suspend fun callSelectedAi(prompt: String, imageBase64: String?) = when (_selectedModel.value.mode) {
        "together" -> aiRepo.callTogether(_apiKeys.value, _systemPrompt.value, prompt, imageBase64)
        "local_hf" -> aiRepo.callLocalServer(_localInferenceUrl.value, _selectedModel.value.entryId, _systemPrompt.value, prompt)
        else -> {
            val entry = _apiKeys.value.firstOrNull { it.id == _selectedModel.value.entryId && it.enabled }
                ?: _apiKeys.value.firstOrNull { it.enabled }
                ?: throw IllegalStateException("No active API key configured. Open Settings to paste your key.")
            val override = _selectedModel.value.modelName.takeIf { it.isNotBlank() }
            aiRepo.callSingle(entry, _systemPrompt.value, prompt, overrideModel = override, imageBase64 = imageBase64)
        }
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

    private fun appendLog(line: String) { _buildLog.value = _buildLog.value + line }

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
