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
import com.frypan.app.data.model.FreepiModelInfo
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.GithubRepoInfo
import com.frypan.app.data.model.HuggingFaceFile
import com.frypan.app.data.model.HuggingFaceModel
import com.frypan.app.data.model.LocalModelDownload
import com.frypan.app.data.model.PendingBuildRequest
import com.frypan.app.data.model.ProjectFile
import com.frypan.app.data.model.ProviderType
import com.frypan.app.data.model.ResearchResult
import com.frypan.app.data.model.SelectedModelRef
import com.frypan.app.data.model.TargetDevice
import com.frypan.app.data.repository.AgentToolEngine
import com.frypan.app.data.repository.AiProviderRepository
import com.frypan.app.data.repository.DetectionResult
import com.frypan.app.data.repository.FileAnalyzerEngine
import com.frypan.app.data.repository.FreepiDeviceCode
import com.frypan.app.data.repository.FreepiRepository
import com.frypan.app.data.repository.GithubPluginRepository
import com.frypan.app.data.repository.HuggingFaceRepository
import com.frypan.app.data.repository.ProjectBuilderEngine
import com.frypan.app.data.repository.ResearchRepository
import com.frypan.app.service.ModelDownloadService
import com.frypan.app.service.ProjectBuildService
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
    private val freepiRepo = FreepiRepository()
    private val githubPluginRepo = GithubPluginRepository()
    private val toolEngine = AgentToolEngine()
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

    private val _githubAutoBuildApk = MutableStateFlow(prefs.getGithubAutoBuildApk())
    val githubAutoBuildApk: StateFlow<Boolean> = _githubAutoBuildApk.asStateFlow()

    private val _githubRepos = MutableStateFlow<List<GithubRepoInfo>>(emptyList())
    val githubRepos: StateFlow<List<GithubRepoInfo>> = _githubRepos.asStateFlow()

    private val _githubPluginBusy = MutableStateFlow(false)
    val githubPluginBusy: StateFlow<Boolean> = _githubPluginBusy.asStateFlow()

    private val _githubPluginStatus = MutableStateFlow("")
    val githubPluginStatus: StateFlow<String> = _githubPluginStatus.asStateFlow()

    private val _latestGithubApkUrl = MutableStateFlow<String?>(null)
    val latestGithubApkUrl: StateFlow<String?> = _latestGithubApkUrl.asStateFlow()

    // Freepi AI Hub (zero-API-key GitHub device code + guest session)
    private val _freepiToken = MutableStateFlow(prefs.getFreepiToken())
    val freepiToken: StateFlow<String> = _freepiToken.asStateFlow()

    private val _freepiModel = MutableStateFlow(prefs.getFreepiModel())
    val freepiModel: StateFlow<String> = _freepiModel.asStateFlow()

    private val _freepiPendingDevice = MutableStateFlow<FreepiDeviceCode?>(null)
    val freepiPendingDevice: StateFlow<FreepiDeviceCode?> = _freepiPendingDevice.asStateFlow()

    private val _freepiAuthBusy = MutableStateFlow(false)
    val freepiAuthBusy: StateFlow<Boolean> = _freepiAuthBusy.asStateFlow()

    private val _freepiAuthStatus = MutableStateFlow("")
    val freepiAuthStatus: StateFlow<String> = _freepiAuthStatus.asStateFlow()

    // AI Capabilities & Customization
    private val _reasoningMode = MutableStateFlow(prefs.getReasoningMode())
    val reasoningMode: StateFlow<Boolean> = _reasoningMode.asStateFlow()

    private val _structuredJsonMode = MutableStateFlow(prefs.getStructuredJsonMode())
    val structuredJsonMode: StateFlow<Boolean> = _structuredJsonMode.asStateFlow()

    private val _temperature = MutableStateFlow(prefs.getTemperature())
    val temperature: StateFlow<Float> = _temperature.asStateFlow()

    // Simple 2-step selections (no manual language selection needed!)
    private val _selectedBuildType = MutableStateFlow(BuildType.APPLICATION)
    val selectedBuildType: StateFlow<BuildType> = _selectedBuildType.asStateFlow()

    private val _selectedDevice = MutableStateFlow(TargetDevice.ANDROID)
    val selectedDevice: StateFlow<TargetDevice> = _selectedDevice.asStateFlow()

    private val _customLogoPrompt = MutableStateFlow("")
    val customLogoPrompt: StateFlow<String> = _customLogoPrompt.asStateFlow()

    private val _customSvgIcon = MutableStateFlow<String?>(null)
    val customSvgIcon: StateFlow<String?> = _customSvgIcon.asStateFlow()

    // Live background-build state flows synced directly from ProjectBuildService
    private val _localBuilding = MutableStateFlow(false)
    val isBuilding: StateFlow<Boolean> = ProjectBuildService.isBuilding
    val currentBuildStatus: StateFlow<String> = ProjectBuildService.currentStatus
    val buildSteps: StateFlow<List<BuildStepInfo>> = ProjectBuildService.steps
    val livePlanText: StateFlow<String> = ProjectBuildService.livePlan
    val liveCodeFiles: StateFlow<List<ProjectFile>> = ProjectBuildService.liveFiles
    val activeCodeFileName: StateFlow<String> = ProjectBuildService.activeFileName
    val buildElapsedSeconds: StateFlow<Int> = ProjectBuildService.elapsedSeconds
    val lastBuildPrompt: StateFlow<String> = ProjectBuildService.lastPrompt
    val lastResearch: StateFlow<List<ResearchResult>> = ProjectBuildService.lastResearch

    private val _terminalOutput = MutableStateFlow("")
    val terminalOutput: StateFlow<String> = _terminalOutput.asStateFlow()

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
        // Keep UI synced with Background Build Foreground Service!
        viewModelScope.launch {
            ProjectBuildService.lastCompletedProject.collect { completed ->
                if (completed != null) {
                    _projects.value = db.getProjects()
                    _activeProject.value = completed
                    // Auto-push & generate real direct .APK download link if GitHub Plugin auto-build is enabled!
                    if (_githubAutoBuildApk.value && _githubToken.value.isNotBlank() && _githubRepo.value.isNotBlank()) {
                        buildProjectApkOnGithub(completed)
                    }
                }
            }
        }
        viewModelScope.launch {
            ProjectBuildService.lastEvent.collect { evt ->
                if (!evt.isNullOrBlank()) {
                    _statusToast.value = evt
                    ProjectBuildService.clearEvent()
                }
            }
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

    fun stopActiveBuild() {
        ProjectBuildService.stopBuild(appCtx)
        _statusToast.value = "Build stopped."
    }

    /**
     * Dispatches the full 6-step autonomous build pipeline to ProjectBuildService
     * (Foreground Service) so builds run reliably in the BACKGROUND with live
     * Notification Bar progress, even when minimized or screen is locked!
     */
    private fun executeBuild(req: PendingBuildRequest, storageMode: String, cloudProvider: String?) {
        val sel = _selectedModel.value
        val hasActiveKey = _apiKeys.value.any { it.enabled && (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank()) }
        if (sel.mode == "smart_local" && !hasActiveKey) {
            _statusToast.value = "Connect an AI API key in Settings first to build real apps & games."
            return
        }
        val activeSel = if (sel.mode == "smart_local" && hasActiveKey) {
            val first = _apiKeys.value.first { it.enabled && (it.apiKey.isNotBlank() || it.customEndpointUrl.isNotBlank()) }
            SelectedModelRef(mode = "api", entryId = first.id, modelName = first.model, label = first.model).also { selectModel(it) }
        } else {
            sel
        }

        ProjectBuildService.startBuild(
            context = appCtx,
            payload = ProjectBuildService.BuildJobPayload(
                request = req,
                storageMode = storageMode,
                cloudProvider = cloudProvider,
                selectedModel = activeSel,
                apiKeys = _apiKeys.value,
                systemPrompt = _systemPrompt.value,
                localInferenceUrl = _localInferenceUrl.value,
                customSvgIcon = _customSvgIcon.value
            )
        )
        _statusToast.value = "Building in background — live steps & </> code ready!"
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
            _statusToast.value = "Connect a GitHub repo in GitHub Plugin to get a real direct .APK download link!"
            _screen.value = AppScreen.GITHUB_PLUGIN
            return
        }
        viewModelScope.launch {
            _localBuilding.value = true
            _githubPluginBusy.value = true
            runCatching {
                githubPluginRepo.pushAndBuildReleaseApk(token, repo, project) { msg ->
                    _githubPluginStatus.value = msg
                    _statusToast.value = msg
                }
            }.onSuccess { res ->
                val bestApk = res.directApkUrl ?: res.releaseUrl
                val updated = project.copy(repoUrl = res.repoUrl, apkUrl = bestApk)
                db.saveProject(updated)
                _projects.value = db.getProjects()
                _activeProject.value = updated
                _latestGithubApkUrl.value = res.directApkUrl
                _githubPluginStatus.value = if (res.directApkUrl != null) {
                    "Real APK ready! Direct link attached to project."
                } else {
                    "Pushed to GitHub! APK is building — check Release link."
                }
                _statusToast.value = _githubPluginStatus.value
            }.onFailure {
                _githubPluginStatus.value = "GitHub error: ${it.message}"
                _statusToast.value = "GitHub error: ${it.message}"
            }
            _githubPluginBusy.value = false
            _localBuilding.value = false
        }
    }

    // ---- Freepi AI Hub (free-pi-cli / freepi.ai) ----
    fun startFreepiGithubLogin() {
        viewModelScope.launch {
            _freepiAuthBusy.value = true
            _freepiAuthStatus.value = "Requesting GitHub device code from freepi.ai..."
            runCatching { freepiRepo.startGithubDeviceLogin() }
                .onSuccess { code ->
                    _freepiPendingDevice.value = code
                    _freepiAuthStatus.value = "Tap 'Copy & Open GitHub', approve ${code.userCode}, then tap 'Verify'."
                }
                .onFailure { _freepiAuthStatus.value = "Login failed: ${it.message}" }
            _freepiAuthBusy.value = false
        }
    }

    fun checkFreepiDeviceApproval() {
        val pending = _freepiPendingDevice.value ?: return
        viewModelScope.launch {
            _freepiAuthBusy.value = true
            runCatching { freepiRepo.pollDeviceToken(pending) }
                .onSuccess { auth ->
                    if (auth == null) {
                        _freepiAuthStatus.value = "Still waiting for approval on GitHub — approve ${pending.userCode} then tap Verify again."
                    } else {
                        saveFreepiConnection(auth.token, _freepiModel.value, auth.label)
                        _freepiPendingDevice.value = null
                    }
                }
                .onFailure { _freepiAuthStatus.value = "Verify error: ${it.message}" }
            _freepiAuthBusy.value = false
        }
    }

    fun startFreepiGuestTrial() {
        viewModelScope.launch {
            _freepiAuthBusy.value = true
            _freepiAuthStatus.value = "Starting Freepi guest trial..."
            runCatching { freepiRepo.startGuestTrial() }
                .onSuccess { auth -> saveFreepiConnection(auth.token, _freepiModel.value, auth.label) }
                .onFailure { _freepiAuthStatus.value = it.message ?: "Guest trial unavailable." }
            _freepiAuthBusy.value = false
        }
    }

    fun signOutFreepi() {
        prefs.saveFreepiToken("")
        _freepiToken.value = ""
        _freepiPendingDevice.value = null
        val remaining = _apiKeys.value.filterNot { it.provider == ProviderType.FREEPI }
        prefs.saveApiKeys(remaining)
        _apiKeys.value = remaining
        _freepiAuthStatus.value = "Signed out of Freepi."
    }

    fun selectFreepiModel(model: FreepiModelInfo) {
        _freepiModel.value = model.id
        prefs.saveFreepiModel(model.id)
        if (_freepiToken.value.isNotBlank()) {
            saveFreepiConnection(_freepiToken.value, model.id, "Freepi · ${model.name}")
            _statusToast.value = "Active model: ${model.name} (${model.multiplier})"
        } else {
            _statusToast.value = "Selected ${model.name}. Tap GitHub Login or Guest Trial above to connect!"
        }
    }

    private fun saveFreepiConnection(token: String, modelId: String, label: String) {
        _freepiToken.value = token
        _freepiModel.value = modelId
        prefs.saveFreepiToken(token)
        prefs.saveFreepiModel(modelId)
        val existing = _apiKeys.value.filterNot { it.provider == ProviderType.FREEPI }
        val entry = ApiKeyEntry(
            id = "freepi-session",
            provider = ProviderType.FREEPI,
            apiKey = token,
            label = label,
            model = modelId,
            availableModels = FreepiRepository.CATALOG.map { it.id },
            enabled = true
        )
        val updated = listOf(entry) + existing
        prefs.saveApiKeys(updated)
        _apiKeys.value = updated
        selectModel(SelectedModelRef(mode = "api", entryId = entry.id, modelName = modelId, label = "Freepi: $modelId"))
        _freepiAuthStatus.value = "Connected! Using $modelId"
    }

    // ---- GitHub Plugin (browse/create repos + auto-APK) ----
    fun saveGithubTokenAndLoadRepos(token: String) {
        _githubToken.value = token
        prefs.saveGithubToken(token)
        viewModelScope.launch {
            _githubPluginBusy.value = true
            _githubPluginStatus.value = "Loading your GitHub repositories..."
            runCatching { githubPluginRepo.fetchUserRepos(token) }
                .onSuccess { list ->
                    _githubRepos.value = list
                    _githubPluginStatus.value = "Loaded ${list.size} repos. Tap any repo below to connect!"
                }
                .onFailure { _githubPluginStatus.value = it.message ?: "Failed to load repos." }
            _githubPluginBusy.value = false
        }
    }

    fun selectGithubRepo(repo: GithubRepoInfo) {
        _githubRepo.value = repo.fullName
        prefs.saveGithubRepo(repo.fullName)
        _githubPluginStatus.value = "Connected to ${repo.fullName} — auto-APK enabled!"
        refreshLatestGithubApk()
    }

    fun pullProjectFromGithubRepo(repo: GithubRepoInfo) {
        viewModelScope.launch {
            _githubPluginBusy.value = true
            _githubPluginStatus.value = "Pulling project from ${repo.fullName}..."
            runCatching {
                githubPluginRepo.importProjectFromRepo(_githubToken.value, repo.fullName, repo.defaultBranch) { msg ->
                    _githubPluginStatus.value = msg
                }
            }.onSuccess { imported ->
                db.saveProject(imported)
                _projects.value = db.getProjects()
                _activeProject.value = imported
                _screen.value = AppScreen.BUILDER
                _statusToast.value = "Imported ${imported.name} (${imported.files.size} files) from GitHub!"
            }.onFailure {
                _githubPluginStatus.value = "Pull error: ${it.message}"
                _statusToast.value = "Pull error: ${it.message}"
            }
            _githubPluginBusy.value = false
        }
    }

    fun runBuilderTerminalCommand(rawCommand: String, project: GeneratedProject?) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        viewModelScope.launch {
            val out = when {
                cmd.equals("check", true) || cmd.equals("validate", true) -> {
                    if (project == null) {
                        "No active project yet. Build or import a project first."
                    } else {
                        val issues = builderEngine.validateProjectFiles(project.files)
                        buildString {
                            appendLine("$ check ${project.name} (${project.files.size} files)")
                            if (issues.isEmpty()) {
                                appendLine("PASS: 0 syntax/structure issues found!")
                            } else {
                                issues.forEach { appendLine("WARN [${it.filePath}]: ${it.message}") }
                            }
                            val svgOk = project.svgIcon.contains("<svg", true) && project.svgIcon.contains("</svg>", true)
                            appendLine("SVG Icon: ${if (svgOk) "VALID (${project.svgIcon.length} chars)" else "MISSING/INVALID"}")
                        }
                    }
                }
                cmd.equals("files", true) -> {
                    if (project == null) "No active project."
                    else buildString {
                        appendLine("$ files ${project.name}")
                        var total = 0
                        project.files.forEach { f ->
                            total += f.content.length
                            appendLine("  ${f.path} (${f.content.length} B)")
                        }
                        appendLine("Total: ${project.files.size} files, ${total / 1024} KB")
                    }
                }
                cmd.startsWith("python ", true) || cmd.startsWith("py ", true) -> {
                    val code = cmd.substringAfter(" ").trim()
                    "$ python3 -c \"$code\"\n" + toolEngine.executePython(_backendUrl.value, code)
                }
                else -> {
                    "$ $cmd\n" + toolEngine.runTerminalCommand(_backendUrl.value, cmd)
                }
            }
            _terminalOutput.value = out.trimEnd()
        }
    }

    fun createGithubRepo(name: String, isPrivate: Boolean) {
        val token = _githubToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            _githubPluginBusy.value = true
            _githubPluginStatus.value = "Creating GitHub repo $name..."
            runCatching { githubPluginRepo.createRepo(token, name, isPrivate) }
                .onSuccess { repo ->
                    _githubRepos.value = listOf(repo) + _githubRepos.value
                    _githubRepo.value = repo.fullName
                    prefs.saveGithubRepo(repo.fullName)
                    _githubPluginStatus.value = "Created & connected ${repo.fullName}!"
                }
                .onFailure { _githubPluginStatus.value = it.message ?: "Could not create repo." }
            _githubPluginBusy.value = false
        }
    }

    fun toggleGithubAutoApk(enabled: Boolean) {
        _githubAutoBuildApk.value = enabled
        prefs.saveGithubAutoBuildApk(enabled)
    }

    fun refreshLatestGithubApk() {
        val repo = _githubRepo.value
        if (repo.isBlank()) return
        viewModelScope.launch {
            val url = githubPluginRepo.fetchLatestApkUrl(_githubToken.value, repo)
            _latestGithubApkUrl.value = url
            _githubPluginStatus.value = if (url != null) "Found latest real .APK release!" else "No .APK release yet — build an app to generate one."
        }
    }

    // ---- AI Capabilities (7 features: Reasoning, Coding, Tools, Web Search, Python, JSON, Fine-Tuning) ----
    fun toggleReasoningMode(enabled: Boolean) {
        _reasoningMode.value = enabled
        prefs.saveReasoningMode(enabled)
    }

    fun toggleStructuredJsonMode(enabled: Boolean) {
        _structuredJsonMode.value = enabled
        prefs.saveStructuredJsonMode(enabled)
    }

    fun setTemperature(temp: Float) {
        val clamped = temp.coerceIn(0f, 1.5f)
        _temperature.value = clamped
        prefs.saveTemperature(clamped)
    }

    fun exportFinetuneDatasetJsonl() {
        viewModelScope.launch {
            runCatching {
                val jsonl = toolEngine.buildFinetuneJsonl(_systemPrompt.value, _chatMessages.value, _projects.value)
                check(jsonl.isNotBlank()) { "Chat or build at least 1 app first to export training data." }
                builderEngine.saveToPhoneDownloads(
                    "frypan-finetune-dataset.jsonl",
                    jsonl.toByteArray(Charsets.UTF_8),
                    "application/jsonl"
                )
            }.onSuccess { path ->
                _statusToast.value = "Saved Fine-Tuning JSONL to $path"
            }.onFailure {
                _statusToast.value = "Export failed: ${it.message}"
            }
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
