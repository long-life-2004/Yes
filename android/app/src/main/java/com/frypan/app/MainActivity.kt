package com.frypan.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frypan.app.data.model.AppScreen
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.DownloadStatus
import com.frypan.app.ui.components.BottomComposer
import com.frypan.app.ui.components.CloudDecisionDialog
import com.frypan.app.ui.components.FryPanDrawerContent
import com.frypan.app.ui.components.FryPanTopBar
import com.frypan.app.ui.components.ModelSelectorSheet
import com.frypan.app.ui.screens.BuilderScreen
import com.frypan.app.ui.screens.ChatScreen
import com.frypan.app.ui.screens.DownloadsScreen
import com.frypan.app.ui.screens.FreepiHubScreen
import com.frypan.app.ui.screens.GithubPluginScreen
import com.frypan.app.ui.screens.PlaygroundScreen
import com.frypan.app.ui.screens.ProjectsScreen
import com.frypan.app.ui.screens.SettingsScreen
import com.frypan.app.ui.theme.FryPanColors
import com.frypan.app.ui.theme.FryPanTheme
import com.frypan.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Pure white status bar with dark icons; pure black navigation bar with white icons
        window.statusBarColor = android.graphics.Color.WHITE
        window.navigationBarColor = android.graphics.Color.BLACK
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = false
        setContent {
            FryPanTheme {
                FryPanRootApp()
            }
        }
    }
}

@Composable
private fun FryPanRootApp(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val screen by vm.screen.collectAsState()
    val apiKeys by vm.apiKeys.collectAsState()
    val isDetectingModels by vm.isDetectingModels.collectAsState()
    val modelDetectStatus by vm.modelDetectStatus.collectAsState()
    val selectedModel by vm.selectedModel.collectAsState()
    val systemPrompt by vm.systemPrompt.collectAsState()
    val backendUrl by vm.backendUrl.collectAsState()
    val localInferenceUrl by vm.localInferenceUrl.collectAsState()
    val githubToken by vm.githubToken.collectAsState()
    val githubRepo by vm.githubRepo.collectAsState()
    val githubAutoBuildApk by vm.githubAutoBuildApk.collectAsState()
    val githubRepos by vm.githubRepos.collectAsState()
    val githubPluginBusy by vm.githubPluginBusy.collectAsState()
    val githubPluginStatus by vm.githubPluginStatus.collectAsState()
    val latestGithubApkUrl by vm.latestGithubApkUrl.collectAsState()

    val freepiToken by vm.freepiToken.collectAsState()
    val freepiModel by vm.freepiModel.collectAsState()
    val freepiPendingDevice by vm.freepiPendingDevice.collectAsState()
    val freepiAuthBusy by vm.freepiAuthBusy.collectAsState()
    val freepiAuthStatus by vm.freepiAuthStatus.collectAsState()

    val reasoningMode by vm.reasoningMode.collectAsState()
    val structuredJsonMode by vm.structuredJsonMode.collectAsState()
    val temperature by vm.temperature.collectAsState()
    val lastBuildPrompt by vm.lastBuildPrompt.collectAsState()
    val terminalOutput by vm.terminalOutput.collectAsState()

    val buildType by vm.selectedBuildType.collectAsState()
    val targetDevice by vm.selectedDevice.collectAsState()
    val customLogoPrompt by vm.customLogoPrompt.collectAsState()
    val customSvgIcon by vm.customSvgIcon.collectAsState()
    val activeProject by vm.activeProject.collectAsState()
    val projects by vm.projects.collectAsState()
    val pendingCloud by vm.pendingCloudDecision.collectAsState()
    val isBuilding by vm.isBuilding.collectAsState()
    val currentBuildStatus by vm.currentBuildStatus.collectAsState()
    val buildSteps by vm.buildSteps.collectAsState()
    val livePlanText by vm.livePlanText.collectAsState()
    val liveCodeFiles by vm.liveCodeFiles.collectAsState()
    val activeCodeFileName by vm.activeCodeFileName.collectAsState()
    val buildElapsedSeconds by vm.buildElapsedSeconds.collectAsState()
    val lastResearch by vm.lastResearch.collectAsState()

    val chatMessages by vm.chatMessages.collectAsState()
    val isChatBusy by vm.isChatBusy.collectAsState()

    val playgroundCode by vm.playgroundCode.collectAsState()
    val playgroundLang by vm.playgroundLanguage.collectAsState()
    val isPlaygroundBusy by vm.isPlaygroundBusy.collectAsState()

    val hfResults by vm.hfResults.collectAsState()
    val hfSearching by vm.hfSearching.collectAsState()
    val hfError by vm.hfError.collectAsState()
    val downloads by vm.downloads.collectAsState()

    val researchEnabled by vm.researchEnabled.collectAsState()
    val attachedFile by vm.attachedFile.collectAsState()
    val toast by vm.statusToast.collectAsState()

    var showModelSheet by remember { mutableStateOf(false) }
    var composerText by remember { mutableStateOf("") }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Gallery image picker
    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.attachUri(uri)
    }

    // Universal File Manager picker (ZIP, APK, Code, TXT, JSON, PDF, Any File!)
    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.attachUri(uri)
    }

    // Custom SVG app icon picker
    val svgPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadCustomSvgFromUri(uri)
    }

    // Speech-to-text microphone launcher
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                composerText = if (composerText.isBlank()) spoken else "$composerText $spoken"
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your prompt to Fry Pan...")
                }
                speechLauncher.launch(intent)
            }
        }
    }

    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearToast()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            FryPanDrawerContent(
                currentScreen = screen,
                currentBuildType = buildType,
                projectCount = projects.size,
                downloadCount = downloads.values.count { it.status == DownloadStatus.COMPLETED },
                onSelectAppBuilder = {
                    vm.openAppBuilder()
                    scope.launch { drawerState.close() }
                },
                onSelectGameBuilder = {
                    vm.openGameBuilder()
                    scope.launch { drawerState.close() }
                },
                onNavigate = { target ->
                    vm.navigate(target)
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(FryPanColors.White)
                .statusBarsPadding(),
            containerColor = FryPanColors.White,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                FryPanTopBar(
                    modelLabel = selectedModel.label,
                    isTogether = selectedModel.mode == "together",
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onModelClick = { showModelSheet = true },
                    onSettingsClick = { vm.navigate(AppScreen.SETTINGS) }
                )
            },
            bottomBar = {
                if (screen == AppScreen.BUILDER || screen == AppScreen.PLAYGROUND || screen == AppScreen.CHAT) {
                    BottomComposer(
                        text = composerText,
                        onTextChange = { composerText = it },
                        placeholder = "Message to Fry Pan",
                        researchEnabled = researchEnabled,
                        attachedFile = attachedFile,
                        busy = isBuilding || isChatBusy || isPlaygroundBusy,
                        onToggleResearch = { vm.toggleResearch() },
                        onMicClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                runCatching {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your prompt to Fry Pan...")
                                    }
                                    speechLauncher.launch(intent)
                                }
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onPickImageClick = {
                            imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onPickAnyFileClick = {
                            filePickerLauncher.launch(arrayOf("*/*"))
                        },
                        onClearAttachment = { vm.clearAttachment() },
                        onSend = {
                            val toSend = composerText
                            composerText = ""
                            when (screen) {
                                AppScreen.BUILDER -> vm.startBuilderPrompt(toSend)
                                AppScreen.PLAYGROUND -> vm.askPlaygroundAi(toSend)
                                AppScreen.CHAT -> vm.sendChat(toSend)
                                else -> Unit
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    when (screen) {
                        AppScreen.BUILDER -> BuilderScreen(
                            buildType = buildType,
                            targetDevice = targetDevice,
                            autoDetectedStack = vm.getAutoStackPreview(),
                            customLogoPrompt = customLogoPrompt,
                            customSvgIcon = customSvgIcon,
                            activeProject = activeProject,
                            isBuilding = isBuilding,
                            currentBuildStatus = currentBuildStatus,
                            buildSteps = buildSteps,
                            livePlanText = livePlanText,
                            liveCodeFiles = liveCodeFiles,
                            activeCodeFileName = activeCodeFileName,
                            elapsedSeconds = buildElapsedSeconds,
                            lastBuildPrompt = lastBuildPrompt,
                            terminalOutput = terminalOutput,
                            lastResearch = lastResearch,
                            onSelectBuildType = vm::setBuildType,
                            onSelectDevice = vm::setTargetDevice,
                            onCustomLogoPromptChange = vm::setCustomLogoPrompt,
                            onPickCustomSvg = { svgPickerLauncher.launch(arrayOf("image/svg+xml", "text/xml", "*/*")) },
                            onPasteCustomSvg = vm::setCustomSvgIcon,
                            onClearCustomSvg = vm::clearCustomSvgIcon,
                            onStopBuild = vm::stopActiveBuild,
                            onSaveZipToDownloads = vm::saveProjectZipToDownloads,
                            onSaveHtmlToDownloads = vm::saveStandaloneHtmlToDownloads,
                            onSaveSvgToDownloads = vm::saveSvgToDownloads,
                            onShareZip = vm::shareProjectZip,
                            onBuildApkOnGithub = vm::buildProjectApkOnGithub,
                            onRunTerminalCommand = vm::runBuilderTerminalCommand,
                            onOpenGithubPlugin = { vm.navigate(AppScreen.GITHUB_PLUGIN) }
                        )

                        AppScreen.PLAYGROUND -> PlaygroundScreen(
                            code = playgroundCode,
                            language = playgroundLang,
                            isBusy = isPlaygroundBusy,
                            onCodeChange = vm::updatePlaygroundCode,
                            onLanguageChange = vm::setPlaygroundLanguage
                        )

                        AppScreen.CHAT -> ChatScreen(
                            messages = chatMessages,
                            isBusy = isChatBusy,
                            onClearChat = vm::clearChat
                        )

                        AppScreen.PROJECTS -> ProjectsScreen(
                            projects = projects,
                            onOpenProject = vm::openProject,
                            onExportZip = vm::shareProjectZip,
                            onDeleteProject = vm::deleteProject
                        )

                        AppScreen.FREEPI -> FreepiHubScreen(
                            freepiToken = freepiToken,
                            activeFreepiModel = freepiModel,
                            pendingDeviceCode = freepiPendingDevice,
                            isAuthBusy = freepiAuthBusy,
                            authStatus = freepiAuthStatus,
                            onStartGithubDeviceLogin = vm::startFreepiGithubLogin,
                            onCheckDeviceApproval = vm::checkFreepiDeviceApproval,
                            onStartGuestTrial = vm::startFreepiGuestTrial,
                            onSignOut = vm::signOutFreepi,
                            onSelectModel = vm::selectFreepiModel
                        )

                        AppScreen.GITHUB_PLUGIN -> GithubPluginScreen(
                            githubToken = githubToken,
                            connectedRepo = githubRepo,
                            autoBuildApk = githubAutoBuildApk,
                            repos = githubRepos,
                            isBusy = githubPluginBusy,
                            statusMessage = githubPluginStatus,
                            latestApkUrl = latestGithubApkUrl,
                            onSaveTokenAndLoadRepos = vm::saveGithubTokenAndLoadRepos,
                            onSelectRepo = vm::selectGithubRepo,
                            onPullRepo = vm::pullProjectFromGithubRepo,
                            onCreateRepo = vm::createGithubRepo,
                            onToggleAutoApk = vm::toggleGithubAutoApk,
                            onRefreshLatestApk = vm::refreshLatestGithubApk
                        )

                        AppScreen.DOWNLOADS -> DownloadsScreen(
                            hfResults = hfResults,
                            hfSearching = hfSearching,
                            hfError = hfError,
                            downloads = downloads,
                            onSearch = vm::searchHuggingFace,
                            onLoadFiles = vm::loadModelFiles,
                            onStartDownload = vm::startModelDownload,
                            onPause = vm::pauseModelDownload,
                            onResume = vm::resumeModelDownload,
                            onStop = vm::stopModelDownload,
                            onDeleteLocal = vm::deleteDownloadedModel
                        )

                        AppScreen.SETTINGS -> SettingsScreen(
                            apiKeys = apiKeys,
                            isDetectingModels = isDetectingModels,
                            modelDetectStatus = modelDetectStatus,
                            systemPrompt = systemPrompt,
                            backendUrl = backendUrl,
                            localInferenceUrl = localInferenceUrl,
                            githubToken = githubToken,
                            githubRepo = githubRepo,
                            reasoningMode = reasoningMode,
                            structuredJsonMode = structuredJsonMode,
                            temperature = temperature,
                            onToggleReasoningMode = vm::toggleReasoningMode,
                            onToggleStructuredJsonMode = vm::toggleStructuredJsonMode,
                            onTemperatureChange = vm::setTemperature,
                            onExportFinetuneJsonl = vm::exportFinetuneDatasetJsonl,
                            onOpenFreepiHub = { vm.navigate(AppScreen.FREEPI) },
                            onOpenGithubPlugin = { vm.navigate(AppScreen.GITHUB_PLUGIN) },
                            onDetectProvider = vm::detectProviderForKey,
                            onAutoConnectApiKey = vm::autoConnectApiKey,
                            onRefreshEntryModels = vm::refreshEntryModels,
                            onSelectEntryDefaultModel = vm::selectEntryDefaultModel,
                            onToggleApiKey = vm::toggleApiKey,
                            onDeleteApiKey = vm::deleteApiKey,
                            onSaveSystemPrompt = vm::saveSystemPrompt,
                            onSaveBackendUrl = vm::saveBackendUrl,
                            onSaveLocalInferenceUrl = vm::saveLocalInferenceUrl,
                            onSaveGithubConfig = vm::saveGithubConfig,
                            onOpenHuggingFaceHub = { vm.navigate(AppScreen.DOWNLOADS) }
                        )
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        ModelSelectorSheet(
            selectedModel = selectedModel,
            apiKeys = apiKeys,
            localModels = downloads.values.filter { it.status == DownloadStatus.COMPLETED },
            onSelect = vm::selectModel,
            onOpenSettings = { vm.navigate(AppScreen.SETTINGS) },
            onOpenDownloads = { vm.navigate(AppScreen.DOWNLOADS) },
            onDismiss = { showModelSheet = false }
        )
    }

    pendingCloud?.let { req ->
        CloudDecisionDialog(
            pending = req,
            onChoose = vm::resolveCloudDecision,
            onCancel = vm::dismissCloudDecision
        )
    }
}
