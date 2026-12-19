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
import com.frypan.app.data.model.BuildStepInfo
import com.frypan.app.data.model.BuildStepState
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

    private val _customSvgIcon = MutableStateFlow<String?>(null)
    val customSvgIcon: StateFlow<String?> = _customSvgIcon.asStateFlow()

    // Single live 1-line status + step-by-step live build state + live code viewer state
    private val _currentBuildStatus = MutableStateFlow("")
    val currentBuildStatus: StateFlow<String> = _currentBuildStatus.asStateFlow()

    private val _buildSteps = MutableStateFlow<List<BuildStepInfo>>(emptyList())
    val buildSteps: StateFlow<List<BuildStepInfo>> = _buildSteps.asStateFlow()

    private val _livePlanText = MutableStateFlow("")
    val livePlanText: StateFlow<String> = _livePlanText.asStateFlow()

    private val _liveCodeFiles = MutableStateFlow<List<ProjectFile>>(emptyList())
    val liveCodeFiles: StateFlow<List<ProjectFile>> = _liveCodeFiles.asStateFlow()

    private val _activeCodeFileName = MutableStateFlow("")
    val activeCodeFileName: StateFlow<String> = _activeCodeFileName.asStateFlow()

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
    fun setCustomSvgIcon(rawSvg: String) {
        val valid = builderEngine.extractSvg(rawSvg)
        if (valid != null) {
            _customSvgIcon.value = valid
            _activeProject.value?.let { cur ->
                val updated = cur.copy(
                    svgIcon = valid,
                    files = builderEngine.mergeFiles(cur.files, listOf(ProjectFile("assets/app_icon.svg", "svg", valid)))
                )
                db.saveProject(updated)
                _projects.value = db.getProjects()
                _activeProject.value = updated
            }
            _statusToast.value = "Custom SVG icon applied!"
        } else {
            _statusToast.value = "Invalid SVG — must contain <svg ...>...</svg>"
        }
    }
    fun clearCustomSvgIcon() { _customSvgIcon.value = null }
    fun loadCustomSvgFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching { fileAnalyzer.readUri(uri) }
                .onSuccess { file ->
                    if (file.textContent.contains("<svg", ignoreCase = true)) {
                        setCustomSvgIcon(file.textContent)
                    } else {
                        _statusToast.value = "Selected file is not a valid SVG icon."
                    }
                }
                .onFailure { _statusToast.value = "Could not load SVG: ${it.message}" }
        }
    }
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

    private fun initialSteps(): List<BuildStepInfo> = listOf(
        BuildStepInfo(0, "Plan & Architecture", "PLAN.md & README.md"),
        BuildStepInfo(1, "1:1 SVG App Logo", "assets/app_icon.svg"),
        BuildStepInfo(2, "Live App / Game Build", "index.html"),
        BuildStepInfo(3, "Platform Source Files", "Native / Game engine code"),
        BuildStepInfo(4, "Auto Check & Error Fix", "Static check + self-repair"),
        BuildStepInfo(5, "Package & Live Preview", "Ready to run & download")
    )

    private fun updateStep(index: Int, state: BuildStepState, detail: String? = null) {
        _buildSteps.value = _buildSteps.value.map { step ->
            if (step.index == index) {
                step.copy(state = state, detail = detail ?: step.detail)
            } else {
                step
            }
        }
    }

    private fun pushLiveFile(file: ProjectFile) {
        _liveCodeFiles.value = builderEngine.mergeFiles(_liveCodeFiles.value, listOf(file))
    }

    /**
     * Unified resilient 6-step autonomous AI Builder for BOTH Apps & Games:
     * - Same crisp step-by-step workflow for Apps and Games (Games also use real game languages/engines!)
     * - Resilient retries + latest→older model fallback survives HTTP 503, 429, 5xx, token caps & timeouts!
     * - Publishes live PLAN.md & live code files step-by-step so the user sees progress immediately!
     * - Runs up to 2 automatic AI self-fix passes on any detected issue!
     */
    private fun executeBuild(req: PendingBuildRequest, storageMode: String, cloudProvider: String?) {
        val sel = _selectedModel.value
        val hasActiveKey = _apiKeys.value.any { it.enabled && (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank()) }
        if (sel.mode == "smart_local" && !hasActiveKey) {
            _statusToast.value = "Connect an AI API key in Settings first to build real apps & games."
            _currentBuildStatus.value = "Connect an AI API key in Settings to start building."
            return
        }
        if (sel.mode == "smart_local" && hasActiveKey) {
            val first = _apiKeys.value.first { it.enabled && (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank()) }
            selectModel(SelectedModelRef(mode = "api", entryId = first.id, modelName = first.model, label = first.model))
        }

        _isBuilding.value = true
        val stack = builderEngine.autoSelectStack(req.prompt, req.buildType, req.targetDevice)
        val includeBackend = builderEngine.needsBackendAndApi(req.prompt) || storageMode == "cloud"
        val isGame = req.buildType == BuildType.GAME

        _buildSteps.value = initialSteps()
        _livePlanText.value = ""
        _liveCodeFiles.value = emptyList()
        _activeCodeFileName.value = "PLAN.md"
        _currentBuildStatus.value = "Starting step-by-step ${req.buildType.label.lowercase()} build..."

        val statusBridge: (String) -> Unit = { msg ->
            _currentBuildStatus.value = msg
            val activeIdx = _buildSteps.value.indexOfFirst { it.state == BuildStepState.ACTIVE || it.state == BuildStepState.RETRYING }
            if (activeIdx >= 0 && (msg.contains("retry", true) || msg.contains("fallback", true) || msg.contains("trying next", true) || msg.contains("Switching", true))) {
                updateStep(activeIdx, BuildStepState.RETRYING, msg)
            }
        }

        viewModelScope.launch {
            try {
                // Optional web research
                var researchContext = ""
                if (req.useResearch) {
                    _currentBuildStatus.value = "Researching web docs & references..."
                    val results = researchRepo.searchAll(req.prompt)
                    _lastResearch.value = results
                    researchContext = researchRepo.formatForPrompt(results)
                }

                val uploadContext = if (req.attachment != null && req.attachment.textContent.isNotBlank()) {
                    "\n[UPLOADED FILE: ${req.attachment.name} — ${req.attachment.summary}]\n${req.attachment.textContent.take(24_000)}\n"
                } else ""

                // STEP 1: Live Plan (PLAN.md & README.md)
                updateStep(0, BuildStepState.ACTIVE, "Creating PLAN.md...")
                _activeCodeFileName.value = "PLAN.md"
                _currentBuildStatus.value = "Step 1/6: Planning architecture & writing PLAN.md..."
                val planPrompt = buildString {
                    appendLine("You are Fry Pan, an expert autonomous AI App & Game Architect.")
                    appendLine("Design a REAL, complete plan for this ${req.buildType.label} (${req.targetDevice.label}).")
                    appendLine("RULES:")
                    appendLine("- First line MUST be `# <Short App Name>`.")
                    appendLine("- Only include API/backend if the prompt genuinely needs it. Detected Backend/API needed: ${if (includeBackend) "YES" else "NO (pure local app/game!)"}.")
                    if (isGame) {
                        appendLine("- For this GAME, plan real game loop, controls, physics/collisions, levels/progression, scoring, Web Audio SFX, visual effects, AND recommended game programming language/engine ($stack — e.g. C#/Unity, GDScript/Godot 4, C++/Unreal, Lua/LÖVE2D, Flutter Flame, Kotlin/LibGDX, Three.js/WebGL).")
                    }
                    appendLine("- Zero UI/color restrictions: pick the best modern vibrant/dark/light/neon color palette matching the concept.")
                    appendLine("- Include: Concept, Visual Style & Colors, Screens/Mechanics, Data/State, File List, and Test Checklist.")
                    appendLine()
                    appendLine("Auto-Selected Stack: $stack")
                    appendLine("Storage: ${if (storageMode == "cloud") "Cloud ($cloudProvider)" else "Local on-device"}")
                    appendLine("User Request: ${req.prompt}")
                    append(uploadContext)
                    if (researchContext.isNotBlank()) appendLine("\n[RESEARCH]\n$researchContext")
                }

                val planResp = callSelectedAi(planPrompt, req.attachment?.imageBase64, maxTokens = 4096, onStatus = statusBridge)
                val planMd = planResp.text.trim()
                val appName = req.projectName.trim()
                    .ifBlank { builderEngine.extractTitleFromPlan(planMd) ?: "" }
                    .ifBlank { builderEngine.deriveName(req.prompt, req.buildType, req.attachment) }

                val readmeMd = buildString {
                    appendLine("# $appName")
                    appendLine()
                    appendLine("Built with **Fry Pan Dev** (`${planResp.modelLabel}`).")
                    appendLine()
                    appendLine("- **Type:** ${req.buildType.label}")
                    appendLine("- **Target:** ${req.targetDevice.label}")
                    appendLine("- **Stack:** $stack")
                    appendLine("- **Storage:** ${if (storageMode == "cloud") "Cloud ($cloudProvider)" else "Local on-device"}")
                    appendLine("- **Backend/API:** ${if (includeBackend) "Included (required by prompt)" else "None needed (clean standalone)"}")
                    appendLine()
                    appendLine("## Run")
                    appendLine("- Open `index.html` directly in any browser or Fry Pan Live Preview.")
                    appendLine()
                    appendLine("## Prompt")
                    appendLine(req.prompt)
                }

                _livePlanText.value = planMd
                pushLiveFile(ProjectFile("PLAN.md", "markdown", planMd))
                pushLiveFile(ProjectFile("README.md", "markdown", readmeMd))
                updateStep(0, BuildStepState.DONE, "PLAN.md & README.md ready")

                // STEP 2: Guaranteed 1:1 SVG App Logo
                updateStep(1, BuildStepState.ACTIVE, "Generating 1:1 SVG app logo...")
                _activeCodeFileName.value = "assets/app_icon.svg"
                val existingCustomSvg = _customSvgIcon.value
                val finalSvg: String
                if (existingCustomSvg != null) {
                    _currentBuildStatus.value = "Step 2/6: Applying your custom 1:1 SVG logo..."
                    finalSvg = builderEngine.extractSvg(existingCustomSvg) ?: existingCustomSvg
                } else {
                    _currentBuildStatus.value = "Step 2/6: Designing 1:1 SVG logo for $appName..."
                    val svgPrompt = buildString {
                        appendLine("Design a gorgeous, crisp, modern 1:1 SVG app icon logo for:")
                        appendLine("Name: $appName")
                        appendLine("Type: ${req.buildType.label}")
                        appendLine("Idea: ${req.prompt}")
                        if (req.customLogoPrompt.isNotBlank()) appendLine("Style instructions: ${req.customLogoPrompt}")
                        appendLine("RULES:")
                        appendLine("- Return ONLY raw <svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 512 512\" width=\"512\" height=\"512\">...</svg>.")
                        appendLine("- Use vibrant rich colors, clean gradients, bold geometric shapes matching this app/game brand!")
                        appendLine("- Pure vector SVG only (no external images/fonts).")
                    }
                    finalSvg = runCatching {
                        builderEngine.extractSvg(callSelectedAi(svgPrompt, null, maxTokens = 2048, onStatus = statusBridge).text)
                    }.getOrNull() ?: builderEngine.generateFallbackSvgIcon(appName, req.prompt, req.buildType)
                }
                pushLiveFile(ProjectFile("assets/app_icon.svg", "svg", finalSvg))
                updateStep(1, BuildStepState.DONE, "1:1 SVG logo attached")

                // STEP 3: Real Interactive Live App / Game (`index.html`)
                updateStep(2, BuildStepState.ACTIVE, "Building interactive index.html...")
                _activeCodeFileName.value = "index.html"
                _currentBuildStatus.value = "Step 3/6: Building live interactive $appName..."
                val liveAppPrompt = buildString {
                    appendLine("Build the COMPLETE, REAL, FULLY WORKING interactive ${req.buildType.label} as a single standalone `index.html` file (inline CSS + inline JavaScript, zero broken external CDNs!).")
                    appendLine("App Name: $appName")
                    appendLine("RULES:")
                    appendLine("- ZERO UI/color restrictions: use stunning colors, gradients, dark/light/neon themes, smooth animations, icons, charts, or Canvas/WebGL graphics!")
                    appendLine("- Mobile-first responsive layout (crisp on Android phones 360px–430px and desktop).")
                    if (isGame) {
                        appendLine("- GAME REQUIREMENTS: real requestAnimationFrame loop, responsive touch/drag/on-screen buttons, collision physics, score/high-score (localStorage), levels or difficulty ramp, crisp visual feedback/particles, Web Audio API sound effects, pause & restart!")
                    } else {
                        appendLine("- APP REQUIREMENTS: ALL screens, tabs, forms, controls, filters, animations & localStorage persistence must genuinely work — zero TODOs or fake stubs!")
                    }
                    if (!includeBackend) {
                        appendLine("- Do NOT add fake API calls or fake servers — run 100% locally!")
                    }
                    appendLine("- Output COMPLETE file from `<!DOCTYPE html>` to `</html>`.")
                    appendLine()
                    appendLine("User Request: ${req.prompt}")
                    appendLine("\n[PLAN]\n${planMd.take(6000)}")
                    append(uploadContext)
                }

                val htmlResp = callSelectedAi(liveAppPrompt, req.attachment?.imageBase64, maxTokens = 16384, onStatus = statusBridge)
                val rawHtml = builderEngine.extractHtmlDocument(htmlResp.text)
                    ?: throw IllegalStateException("AI did not return a complete HTML file. Please try again.")
                val liveHtml = builderEngine.embedSvgIconIntoHtml(rawHtml, finalSvg)
                pushLiveFile(ProjectFile("index.html", "html", liveHtml))
                updateStep(2, BuildStepState.DONE, "index.html ready (${liveHtml.length / 1024} KB)")

                // STEP 4: Real Target Platform Source Files (+ Game Languages / Engines!)
                updateStep(3, BuildStepState.ACTIVE, if (includeBackend) "Writing source & required backend..." else "Writing $stack source files...")
                _currentBuildStatus.value = if (includeBackend) {
                    "Step 4/6: Generating source code & required backend..."
                } else {
                    "Step 4/6: Generating ${req.targetDevice.label} source code..."
                }
                val sourcePrompt = buildString {
                    appendLine("Generate clean, real project source files for `$appName` (${req.buildType.label}, ${req.targetDevice.label}, stack: $stack).")
                    appendLine("Format EACH file strictly as:")
                    appendLine("<<<FILE: relative/path/file.ext>>>")
                    appendLine("...complete code...")
                    appendLine("<<<END_FILE>>>")
                    appendLine()
                    if (isGame) {
                        appendLine("GAME ENGINE / LANGUAGE SOURCE: Use real game programming code best suited to this game (e.g., GDScript for Godot 4, C# MonoBehaviour for Unity, C++ for Unreal, Lua for LÖVE2D, Dart for Flutter Flame, Kotlin/LibGDX, or Swift SpriteKit) plus mobile launcher wrapper for ${req.targetDevice.label}.")
                    } else {
                        if (req.targetDevice == TargetDevice.ANDROID || req.targetDevice == TargetDevice.BOTH) {
                            appendLine("- Complete Android Kotlin/Compose or WebView host + AndroidManifest.xml")
                        }
                        if (req.targetDevice == TargetDevice.IOS || req.targetDevice == TargetDevice.BOTH) {
                            appendLine("- Complete iOS SwiftUI view(s) implementing the real UI/state")
                        }
                    }
                    if (includeBackend) {
                        appendLine("- Include real backend server, API routes, and DB schema matching the plan.")
                    } else {
                        appendLine("- CRITICAL: Do NOT generate any backend/, api/, endpoints.json, or server.js files! Not required.")
                    }
                    appendLine()
                    appendLine("User Request: ${req.prompt}")
                    appendLine("[PLAN SUMMARY]\n${planMd.take(3500)}")
                }

                runCatching {
                    callSelectedAi(sourcePrompt, null, maxTokens = 8192, onStatus = statusBridge)
                }.onSuccess { srcResp ->
                    val parsed = builderEngine.parseAiFiles(srcResp.text).filter { pf ->
                        if (!includeBackend) {
                            val lp = pf.path.lowercase()
                            !(lp.startsWith("backend/") || lp.startsWith("api/") || lp.contains("endpoints.json") || lp.contains("server.js"))
                        } else true
                    }
                    parsed.forEach { pf ->
                        _activeCodeFileName.value = pf.path
                        pushLiveFile(pf)
                    }
                    updateStep(3, BuildStepState.DONE, "${parsed.size} source file(s) created")
                }.onFailure { err ->
                    updateStep(3, BuildStepState.DONE, "Standalone index.html ready (${err.message?.take(40)})")
                }

                // Merge uploaded ZIP/APK extracted files when upgrading
                var finalFiles = if (req.attachment != null && req.attachment.extractedFiles.isNotEmpty()) {
                    builderEngine.mergeFiles(req.attachment.extractedFiles, _liveCodeFiles.value)
                } else {
                    _liveCodeFiles.value
                }
                _liveCodeFiles.value = finalFiles

                // STEP 5: Auto Check & Multi-Pass Self-Fix Loop (up to 2 passes!)
                updateStep(4, BuildStepState.ACTIVE, "Checking syntax, HTML, SVG & braces...")
                _currentBuildStatus.value = "Step 5/6: Checking code & auto-fixing errors..."
                var totalFixed = 0
                for (pass in 1..2) {
                    val issues = builderEngine.validateProjectFiles(finalFiles)
                    if (issues.isEmpty()) break
                    totalFixed += issues.size
                    _activeCodeFileName.value = issues.first().filePath
                    updateStep(4, BuildStepState.RETRYING, "Auto-fixing ${issues.size} issue(s) (pass $pass/2)...")
                    _currentBuildStatus.value = "Step 5/6: Auto-fixing ${issues.size} issue(s)..."
                    val fixPrompt = buildString {
                        appendLine("Fix ALL errors below and return ONLY the corrected complete files using <<<FILE: path>>> ... <<<END_FILE>>>:")
                        issues.forEach { appendLine("- ${it.filePath}: ${it.message}") }
                        appendLine()
                        issues.map { it.filePath }.distinct().take(4).forEach { p ->
                            val f = finalFiles.firstOrNull { it.path == p }
                            if (f != null) {
                                appendLine("=== BROKEN FILE: ${f.path} ===")
                                appendLine(f.content.take(14_000))
                            }
                        }
                    }
                    val fixed = runCatching {
                        builderEngine.parseAiFiles(callSelectedAi(fixPrompt, null, maxTokens = 16384, onStatus = statusBridge).text)
                    }.getOrDefault(emptyList())
                    if (fixed.isNotEmpty()) {
                        finalFiles = builderEngine.mergeFiles(finalFiles, fixed)
                        _liveCodeFiles.value = finalFiles
                    } else {
                        break
                    }
                }
                val remaining = builderEngine.validateProjectFiles(finalFiles)
                if (totalFixed > 0 && remaining.isEmpty()) {
                    updateStep(4, BuildStepState.FIXED, "Auto-fixed $totalFixed issue(s) — clean!")
                } else if (remaining.isEmpty()) {
                    updateStep(4, BuildStepState.DONE, "All ${finalFiles.size} files passed checks!")
                } else {
                    updateStep(4, BuildStepState.DONE, "${remaining.size} minor warning(s) noted")
                }

                // STEP 6: Finalize Project & Live Preview
                updateStep(5, BuildStepState.ACTIVE, "Packaging $appName...")
                _currentBuildStatus.value = "Step 6/6: Finalizing $appName..."
                val narration = buildString {
                    append("Built $appName (${req.buildType.label} · ${req.targetDevice.label}) via ${htmlResp.modelLabel}. ")
                    append(if (includeBackend) "Backend/API included as requested. " else "Clean local build — no unnecessary API added. ")
                    append("1:1 SVG logo embedded & ${finalFiles.size} file(s) ready.")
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
                _projects.value = db.getProjects()
                _activeProject.value = project
                _activeCodeFileName.value = "index.html"
                updateStep(5, BuildStepState.DONE, "Live Preview & Downloads ready!")
                _currentBuildStatus.value = "✓ Built $appName — Live Preview & Downloads ready!"
                _statusToast.value = "Built $appName (${project.files.size} files)"
            } catch (e: Exception) {
                val activeIdx = _buildSteps.value.indexOfFirst { it.state == BuildStepState.ACTIVE || it.state == BuildStepState.RETRYING }
                if (activeIdx >= 0) updateStep(activeIdx, BuildStepState.FAILED, e.message?.take(80) ?: "Failed")
                val msg = "Build error: ${e.message ?: "Unknown AI error"}"
                _currentBuildStatus.value = msg
                _statusToast.value = msg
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

    fun saveProjectZipToDownloads(project: GeneratedProject) {
        viewModelScope.launch {
            runCatching { builderEngine.saveProjectZipToDownloads(project) }
                .onSuccess { path -> _statusToast.value = "Saved ZIP to $path" }
                .onFailure { _statusToast.value = "Download error: ${it.message}" }
        }
    }

    fun saveStandaloneHtmlToDownloads(project: GeneratedProject) {
        viewModelScope.launch {
            runCatching { builderEngine.saveStandaloneHtmlToDownloads(project) }
                .onSuccess { path -> _statusToast.value = "Saved live app HTML to $path" }
                .onFailure { _statusToast.value = "HTML save error: ${it.message}" }
        }
    }

    fun saveSvgToDownloads(project: GeneratedProject) {
        viewModelScope.launch {
            runCatching { builderEngine.saveSvgToDownloads(project) }
                .onSuccess { path -> _statusToast.value = "Saved SVG icon to $path" }
                .onFailure { _statusToast.value = "SVG save error: ${it.message}" }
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
            _currentBuildStatus.value = "Pushing ${project.name} to GitHub ($repo)..."
            runCatching {
                builderEngine.pushProjectToGithubAndBuildApk(token, repo, project)
            }.onSuccess { (repoUrl, releaseUrl) ->
                val updated = project.copy(repoUrl = repoUrl, apkUrl = releaseUrl)
                db.saveProject(updated)
                _projects.value = db.getProjects()
                _activeProject.value = updated
                _currentBuildStatus.value = "✓ APK build started on GitHub!"
                _statusToast.value = "APK build started on GitHub!"
            }.onFailure {
                _currentBuildStatus.value = "GitHub APK error: ${it.message}"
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

    private suspend fun callSelectedAi(
        prompt: String,
        imageBase64: String?,
        maxTokens: Int = 8192,
        onStatus: (String) -> Unit = {}
    ) = when (_selectedModel.value.mode) {
        "together" -> aiRepo.callTogether(_apiKeys.value, _systemPrompt.value, prompt, imageBase64, maxTokens = maxTokens)
        "local_hf" -> aiRepo.callLocalServer(_localInferenceUrl.value, _selectedModel.value.entryId, _systemPrompt.value, prompt, maxTokens = maxTokens)
        else -> {
            val entry = _apiKeys.value.firstOrNull { it.id == _selectedModel.value.entryId && it.enabled }
                ?: _apiKeys.value.firstOrNull { it.enabled }
                ?: throw IllegalStateException("No active API key configured. Open Settings to paste your key.")
            val override = _selectedModel.value.modelName.takeIf { it.isNotBlank() }
            aiRepo.callWithResilience(
                primaryEntry = entry,
                allEntries = _apiKeys.value,
                systemPrompt = _systemPrompt.value,
                userPrompt = prompt,
                overrideModel = override,
                imageBase64 = imageBase64,
                maxTokens = maxTokens,
                onStatus = onStatus
            )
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
