package com.frypan.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frypan.app.data.model.BuildStepInfo
import com.frypan.app.data.model.BuildStepState
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.ProjectFile
import com.frypan.app.data.model.ResearchResult
import com.frypan.app.data.model.TargetDevice
import com.frypan.app.ui.components.HtmlLiveWebView
import com.frypan.app.ui.components.SvgPreviewBox
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun BuilderScreen(
    buildType: BuildType,
    targetDevice: TargetDevice,
    autoDetectedStack: String,
    customLogoPrompt: String,
    customSvgIcon: String?,
    activeProject: GeneratedProject?,
    isBuilding: Boolean,
    currentBuildStatus: String,
    buildSteps: List<BuildStepInfo>,
    livePlanText: String,
    liveCodeFiles: List<ProjectFile>,
    activeCodeFileName: String,
    elapsedSeconds: Int,
    lastBuildPrompt: String,
    terminalOutput: String,
    lastResearch: List<ResearchResult>,
    onSelectBuildType: (BuildType) -> Unit,
    onSelectDevice: (TargetDevice) -> Unit,
    onCustomLogoPromptChange: (String) -> Unit,
    onPickCustomSvg: () -> Unit,
    onPasteCustomSvg: (String) -> Unit,
    onClearCustomSvg: () -> Unit,
    onStopBuild: () -> Unit,
    onSaveZipToDownloads: (GeneratedProject) -> Unit,
    onSaveHtmlToDownloads: (GeneratedProject) -> Unit,
    onSaveSvgToDownloads: (GeneratedProject) -> Unit,
    onShareZip: (GeneratedProject) -> Unit,
    onBuildApkOnGithub: (GeneratedProject) -> Unit,
    onRunTerminalCommand: (String, GeneratedProject?) -> Unit,
    onOpenGithubPlugin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by remember(activeProject?.id) { mutableStateOf("preview") }
    var previewReloadKey by remember(activeProject?.id) { mutableStateOf(0) }
    var terminalCmd by remember { mutableStateOf("check") }
    var selectedFile by remember(activeProject?.id) {
        mutableStateOf<ProjectFile?>(
            activeProject?.files?.firstOrNull { it.path.equals("PLAN.md", true) }
                ?: activeProject?.files?.firstOrNull()
        )
    }
    var showSvgPasteDialog by remember { mutableStateOf(false) }
    var svgPasteDraft by remember { mutableStateOf("") }
    var showLiveCodeModal by remember { mutableStateOf(false) }
    var showFullScreenPreview by remember { mutableStateOf(false) }
    var showPlanBody by remember { mutableStateOf(true) }

    val elapsedFormatted = remember(elapsedSeconds) {
        val m = elapsedSeconds / 60
        val s = elapsedSeconds % 60
        "%02d:%02d".format(m, s)
    }

    val codeViewerFiles = remember(liveCodeFiles, activeProject?.files) {
        if (liveCodeFiles.isNotEmpty()) liveCodeFiles else activeProject?.files.orEmpty()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Clean unified selector for both Apps & Games + Custom 1:1 SVG Icon controls
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FryPanColors.White,
                border = BorderStroke(1.5.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SelectableChip(
                            label = "Application",
                            icon = Icons.Outlined.Build,
                            selected = buildType == BuildType.APPLICATION,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectBuildType(BuildType.APPLICATION) }
                        )
                        SelectableChip(
                            label = "Game",
                            icon = Icons.Outlined.SportsEsports,
                            selected = buildType == BuildType.GAME,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectBuildType(BuildType.GAME) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SelectableChip(
                            label = "Android",
                            icon = Icons.Outlined.Android,
                            selected = targetDevice == TargetDevice.ANDROID,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectDevice(TargetDevice.ANDROID) }
                        )
                        SelectableChip(
                            label = "iOS",
                            icon = Icons.Outlined.PhoneIphone,
                            selected = targetDevice == TargetDevice.IOS,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectDevice(TargetDevice.IOS) }
                        )
                        SelectableChip(
                            label = "Both",
                            icon = Icons.Outlined.Code,
                            selected = targetDevice == TargetDevice.BOTH,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectDevice(TargetDevice.BOTH) }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = FryPanColors.SurfaceAlt,
                        border = BorderStroke(1.dp, FryPanColors.BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (buildType == BuildType.GAME) {
                                "Game Engine / Language (auto): $autoDetectedStack"
                            } else {
                                "Auto Stack: $autoDetectedStack"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = FryPanColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    OutlinedTextField(
                        value = customLogoPrompt,
                        onValueChange = onCustomLogoPromptChange,
                        label = { Text("1:1 SVG app logo prompt (optional)", fontSize = 11.sp, color = FryPanColors.Black) },
                        placeholder = { Text("Auto-generated for every app — or upload/paste custom SVG", fontSize = 11.sp, color = FryPanColors.TextMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = FryPanColors.Black,
                            unfocusedTextColor = FryPanColors.Black,
                            focusedBorderColor = FryPanColors.Black,
                            unfocusedBorderColor = FryPanColors.BorderLight,
                            cursorColor = FryPanColors.Black
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onPickCustomSvg,
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = FryPanColors.White,
                                contentColor = FryPanColors.Black
                            ),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.UploadFile, null, tint = FryPanColors.Black, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Upload SVG", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                        }
                        OutlinedButton(
                            onClick = {
                                svgPasteDraft = customSvgIcon.orEmpty()
                                showSvgPasteDialog = true
                            },
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = FryPanColors.White,
                                contentColor = FryPanColors.Black
                            ),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.Image, null, tint = FryPanColors.Black, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Paste SVG", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                        }
                    }

                    if (!customSvgIcon.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = FryPanColors.SurfaceAlt,
                            border = BorderStroke(1.dp, FryPanColors.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SvgPreviewBox(svg = customSvgIcon, size = 40.dp)
                                Text(
                                    "Custom 1:1 SVG logo active",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FryPanColors.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onClearCustomSvg, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Outlined.Close, "Remove custom SVG", tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Persistent User Prompt Card (NEVER disappears when building or viewing an app/game!)
        val visiblePrompt = lastBuildPrompt.ifBlank { activeProject?.prompt.orEmpty() }
        if (visiblePrompt.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FryPanColors.Black,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "YOUR PROMPT (${buildType.label.uppercase()})",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = FryPanColors.SurfaceMuted
                        )
                        Text(
                            text = visiblePrompt,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = FryPanColors.White
                        )
                    }
                }
            }
        }

        // Live Step-by-Step Build Progress Card + </> Code Icon Button (opens Live Code Viewer!)
        if (isBuilding || currentBuildStatus.isNotBlank() || buildSteps.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FryPanColors.SurfaceAlt,
                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentBuildStatus.ifBlank { "Working..." },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = FryPanColors.Black,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isBuilding && activeCodeFileName.isNotBlank()) {
                                    Text(
                                        text = "Active: $activeCodeFileName · $elapsedFormatted (runs in background)",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = FryPanColors.TextMuted
                                    )
                                }
                            }

                            if (isBuilding) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = FryPanColors.White,
                                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                                    modifier = Modifier.clickable(onClick = onStopBuild)
                                ) {
                                    Icon(
                                        Icons.Outlined.Stop,
                                        contentDescription = "Stop Build",
                                        tint = FryPanColors.Black,
                                        modifier = Modifier
                                            .padding(7.dp)
                                            .size(16.dp)
                                    )
                                }
                            }

                            // Clickable </> Code Icon to inspect live building & built code!
                            if (codeViewerFiles.isNotEmpty() || isBuilding) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = FryPanColors.Black,
                                    modifier = Modifier.clickable { showLiveCodeModal = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Code,
                                            contentDescription = "View Live Code",
                                            tint = FryPanColors.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        if (codeViewerFiles.isNotEmpty()) {
                                            Text(
                                                "${codeViewerFiles.size}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Black,
                                                color = FryPanColors.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isBuilding) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = FryPanColors.Black,
                                trackColor = FryPanColors.BorderLight
                            )
                        }

                        // Step-by-step live build checklist
                        if (buildSteps.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                buildSteps.forEach { step ->
                                    BuildStepRow(step = step)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Plan Card — visible immediately as soon as PLAN.md is built!
        if (livePlanText.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FryPanColors.White,
                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPlanBody = !showPlanBody },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                if (isBuilding) "LIVE PLAN — BUILDING FROM THIS PLAN" else "BUILD PLAN (PLAN.md)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = FryPanColors.Black
                            )
                            Icon(
                                if (showPlanBody) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = "Toggle Plan",
                                tint = FryPanColors.Black,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (showPlanBody) {
                            HorizontalDivider(color = FryPanColors.BorderLight)
                            Text(
                                livePlanText.take(2600),
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = FryPanColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Live Internet Research Sources (only when Research toggle is ON)
        if (lastResearch.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lastResearch.take(10).forEach { src ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, FryPanColors.Black),
                            color = FryPanColors.White,
                            modifier = Modifier.clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url)))
                                }
                            }
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(src.site, fontSize = 10.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                                Text(src.title.take(24), fontSize = 10.sp, color = FryPanColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Active Real Built Project — 1:1 SVG Logo, Live Preview First, Direct Download Without GitHub!
        if (activeProject != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FryPanColors.White,
                    border = BorderStroke(2.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SvgPreviewBox(svg = activeProject.svgIcon, size = 64.dp, fallbackLabel = activeProject.name)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeProject.name, fontSize = 18.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                                Text(
                                    "${activeProject.buildType.label} · ${activeProject.targetDevice.label} · ${activeProject.files.size} files",
                                    fontSize = 11.sp,
                                    color = FryPanColors.TextSecondary
                                )
                                if (activeProject.narration.isNotBlank()) {
                                    Text(
                                        activeProject.narration,
                                        fontSize = 11.sp,
                                        color = FryPanColors.TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { showLiveCodeModal = true }) {
                                Icon(Icons.Outlined.Code, "View project code", tint = FryPanColors.Black)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            TabButton("Preview", Icons.Outlined.PlayArrow, activeTab == "preview", Modifier.weight(1f)) { activeTab = "preview" }
                            TabButton("Files (${activeProject.files.size})", Icons.Outlined.Folder, activeTab == "files", Modifier.weight(1f)) { activeTab = "files" }
                            TabButton("Terminal", Icons.Outlined.Code, activeTab == "terminal", Modifier.weight(1f)) { activeTab = "terminal" }
                            TabButton("Export", Icons.Outlined.Download, activeTab == "download", Modifier.weight(1f)) { activeTab = "download" }
                        }

                        HorizontalDivider(color = FryPanColors.BorderLight)

                        when (activeTab) {
                            "preview" -> {
                                val html = activeProject.files.firstOrNull { it.path.equals("index.html", true) }?.content
                                    ?: activeProject.files.firstOrNull { it.path.endsWith(".html", true) }?.content
                                    ?: "<html><body style='font-family:sans-serif;padding:24px'><h3>No live HTML preview in this project yet.</h3></body></html>"
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { showFullScreenPreview = true },
                                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = FryPanColors.White,
                                                contentColor = FryPanColors.Black
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Fullscreen, null, tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Full-Screen Preview", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                                        }
                                        OutlinedButton(
                                            onClick = { previewReloadKey++ },
                                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = FryPanColors.White,
                                                contentColor = FryPanColors.Black
                                            )
                                        ) {
                                            Icon(Icons.Outlined.Refresh, "Reload", tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Reload", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(500.dp)
                                    ) {
                                        HtmlLiveWebView(
                                            html = html,
                                            modifier = Modifier.fillMaxSize(),
                                            reloadKey = previewReloadKey
                                        )
                                    }
                                }
                            }

                            "terminal" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("check", "files", "ls").forEach { quick ->
                                            OutlinedButton(
                                                onClick = {
                                                    terminalCmd = quick
                                                    onRunTerminalCommand(quick, activeProject)
                                                },
                                                border = BorderStroke(1.dp, FryPanColors.Black),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text(quick, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onOpenGithubPlugin,
                                            border = BorderStroke(1.dp, FryPanColors.Black),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("GitHub 1-Tap", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = terminalCmd,
                                            onValueChange = { terminalCmd = it },
                                            singleLine = true,
                                            placeholder = { Text("check | files | python print(1+1) | ls", fontSize = 11.sp, color = FryPanColors.TextMuted) },
                                            modifier = Modifier.weight(1f),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = FryPanColors.Black,
                                                unfocusedTextColor = FryPanColors.Black,
                                                focusedBorderColor = FryPanColors.Black,
                                                unfocusedBorderColor = FryPanColors.BorderLight,
                                                cursorColor = FryPanColors.Black
                                            )
                                        )
                                        Button(
                                            onClick = { onRunTerminalCommand(terminalCmd, activeProject) },
                                            colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White)
                                        ) {
                                            Text("Run", color = FryPanColors.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = FryPanColors.Black,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = terminalOutput.ifBlank { "$ Fry Pan Diagnostics Ready\nTap 'check' to validate HTML/SVG/JSON/Kotlin/JS, 'files' for project sizes, 'python <code>' or shell commands (via Backend URL)." },
                                            color = FryPanColors.White,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 15.sp,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }

                            "download" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onSaveZipToDownloads(activeProject) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FryPanColors.Black,
                                            contentColor = FryPanColors.White
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.Download, null, tint = FryPanColors.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text("Save Project (.zip) to Downloads", color = FryPanColors.White, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { onSaveHtmlToDownloads(activeProject) },
                                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = FryPanColors.White,
                                            contentColor = FryPanColors.Black
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.PlayArrow, null, tint = FryPanColors.Black, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Save Live App (.html) — Offline Ready", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { onSaveSvgToDownloads(activeProject) },
                                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = FryPanColors.White,
                                            contentColor = FryPanColors.Black
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.Image, null, tint = FryPanColors.Black, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Save 1:1 SVG App Logo (.svg)", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { onShareZip(activeProject) },
                                        border = BorderStroke(1.2.dp, FryPanColors.BorderLight),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = FryPanColors.SurfaceAlt,
                                            contentColor = FryPanColors.Black
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.Share, null, tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Share Project (.zip)", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                                    }

                                    Text(
                                        "No GitHub required — saves directly into Downloads/FryPan/ on your phone.",
                                        fontSize = 11.sp,
                                        color = FryPanColors.TextMuted
                                    )

                                    HorizontalDivider(color = FryPanColors.BorderLight)

                                    TextButton(
                                        onClick = { onBuildApkOnGithub(activeProject) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.Android, null, tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Optional: Compile Native .APK via GitHub", fontSize = 12.sp, color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                                    }

                                    if (!activeProject.apkUrl.isNullOrBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeProject.apkUrl)))
                                                }
                                            },
                                            border = BorderStroke(1.5.dp, FryPanColors.Black),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = FryPanColors.White,
                                                contentColor = FryPanColors.Black
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Outlined.OpenInNew, null, tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text("Open GitHub .APK Link", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            "files" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    activeProject.files.forEach { pf ->
                                        val isCur = selectedFile?.path == pf.path
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isCur) FryPanColors.Black else FryPanColors.SurfaceAlt,
                                            border = BorderStroke(1.dp, if (isCur) FryPanColors.Black else FryPanColors.BorderLight),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedFile = pf }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    pf.path,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isCur) FryPanColors.White else FryPanColors.Black,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    pf.language,
                                                    fontSize = 10.sp,
                                                    color = if (isCur) FryPanColors.SurfaceMuted else FryPanColors.TextMuted
                                                )
                                            }
                                        }
                                    }
                                    selectedFile?.let { file ->
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = FryPanColors.SurfaceAlt,
                                            border = BorderStroke(1.5.dp, FryPanColors.Black),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(
                                                    file.path,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Black,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = FryPanColors.Black
                                                )
                                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = FryPanColors.BorderLight)
                                                Text(
                                                    file.content.take(5000),
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    lineHeight = 15.sp,
                                                    color = FryPanColors.Black
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (!isBuilding) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FryPanColors.SurfaceAlt,
                    border = BorderStroke(1.dp, FryPanColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Build anything live.", fontSize = 17.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                        Text(
                            "Describe any simple or massive app or game below. Fry Pan creates PLAN.md, designs a 1:1 SVG logo, builds live step-by-step, auto-retries busy models (HTTP 503 safe), auto-fixes code errors, and lets you tap </> anytime to view live code.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = FryPanColors.TextSecondary
                        )
                    }
                }
            }
        }
    }

    // Live Code Viewer Dialog — opens when user clicks the </> Code icon!
    if (showLiveCodeModal) {
        LiveCodeViewerDialog(
            files = codeViewerFiles,
            activeFileName = activeCodeFileName,
            isBuilding = isBuilding,
            onDismiss = { showLiveCodeModal = false }
        )
    }

    // Full-Screen Live Interactive App/Game Preview Dialog!
    if (showFullScreenPreview && activeProject != null) {
        val fullHtml = activeProject.files.firstOrNull { it.path.equals("index.html", true) }?.content
            ?: activeProject.files.firstOrNull { it.path.endsWith(".html", true) }?.content
            ?: "<html><body style='font-family:sans-serif;padding:24px'><h3>No preview available.</h3></body></html>"
        Dialog(
            onDismissRequest = { showFullScreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                color = FryPanColors.White
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(FryPanColors.Black)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${activeProject.name} — Live Test",
                            color = FryPanColors.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showFullScreenPreview = false }) {
                            Icon(Icons.Outlined.Close, "Close Preview", tint = FryPanColors.White)
                        }
                    }
                    HtmlLiveWebView(html = fullHtml, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    if (showSvgPasteDialog) {
        AlertDialog(
            onDismissRequest = { showSvgPasteDialog = false },
            containerColor = FryPanColors.White,
            title = { Text("Paste Custom SVG Icon", color = FryPanColors.Black, fontWeight = FontWeight.Black) },
            text = {
                OutlinedTextField(
                    value = svgPasteDraft,
                    onValueChange = { svgPasteDraft = it },
                    placeholder = { Text("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 512 512\">...</svg>", fontSize = 11.sp) },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = FryPanColors.Black,
                        unfocusedTextColor = FryPanColors.Black,
                        focusedBorderColor = FryPanColors.Black,
                        unfocusedBorderColor = FryPanColors.BorderLight,
                        cursorColor = FryPanColors.Black
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPasteCustomSvg(svgPasteDraft)
                        showSvgPasteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FryPanColors.Black,
                        contentColor = FryPanColors.White
                    )
                ) {
                    Text("Apply SVG", color = FryPanColors.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSvgPasteDialog = false }) {
                    Text("Cancel", color = FryPanColors.Black)
                }
            }
        )
    }
}

@Composable
private fun BuildStepRow(step: BuildStepInfo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (step.state) {
            BuildStepState.PENDING -> Icon(
                Icons.Outlined.RadioButtonUnchecked,
                contentDescription = "Pending",
                tint = FryPanColors.TextMuted,
                modifier = Modifier.size(16.dp)
            )
            BuildStepState.ACTIVE -> CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                strokeWidth = 2.dp,
                color = FryPanColors.Black
            )
            BuildStepState.RETRYING -> Icon(
                Icons.Outlined.Refresh,
                contentDescription = "Retrying",
                tint = FryPanColors.Black,
                modifier = Modifier.size(16.dp)
            )
            BuildStepState.FIXED -> Icon(
                Icons.Outlined.AutoFixHigh,
                contentDescription = "Auto-fixed",
                tint = FryPanColors.Black,
                modifier = Modifier.size(16.dp)
            )
            BuildStepState.DONE -> Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = "Done",
                tint = FryPanColors.Black,
                modifier = Modifier.size(16.dp)
            )
            BuildStepState.FAILED -> Icon(
                Icons.Outlined.ErrorOutline,
                contentDescription = "Failed",
                tint = FryPanColors.Black,
                modifier = Modifier.size(16.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${step.index + 1}. ${step.title}",
                fontSize = 11.sp,
                fontWeight = if (step.state == BuildStepState.ACTIVE || step.state == BuildStepState.RETRYING || step.state == BuildStepState.DONE || step.state == BuildStepState.FIXED) FontWeight.Bold else FontWeight.Normal,
                color = if (step.state == BuildStepState.PENDING) FryPanColors.TextMuted else FryPanColors.Black
            )
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = FryPanColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LiveCodeViewerDialog(
    files: List<ProjectFile>,
    activeFileName: String,
    isBuilding: Boolean,
    onDismiss: () -> Unit
) {
    var selectedPath by remember(files.size) {
        mutableStateOf(
            files.firstOrNull { it.path == activeFileName }?.path
                ?: files.lastOrNull()?.path
                ?: ""
        )
    }

    LaunchedEffect(activeFileName, files.size) {
        if (isBuilding && files.any { it.path == activeFileName }) {
            selectedPath = activeFileName
        } else if (selectedPath.isBlank() && files.isNotEmpty()) {
            selectedPath = files.first().path
        }
    }

    val currentFile = files.firstOrNull { it.path == selectedPath } ?: files.firstOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f)
                .navigationBarsPadding(),
            shape = RoundedCornerShape(16.dp),
            color = FryPanColors.White,
            border = BorderStroke(2.dp, FryPanColors.Black)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FryPanColors.Black)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Code, null, tint = FryPanColors.White, modifier = Modifier.size(18.dp))
                        Column {
                            Text(
                                if (isBuilding) "Live Code (Building...)" else "Built Code (${files.size} files)",
                                color = FryPanColors.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            if (isBuilding && activeFileName.isNotBlank()) {
                                Text(
                                    "Writing: $activeFileName",
                                    color = FryPanColors.SurfaceMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, "Close", tint = FryPanColors.White)
                    }
                }

                if (files.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (isBuilding) {
                                CircularProgressIndicator(color = FryPanColors.Black)
                                Text("Generating first file ($activeFileName)...", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                            } else {
                                Text("No built code yet.", fontSize = 13.sp, color = FryPanColors.TextSecondary)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        files.forEach { f ->
                            val isSelected = f.path == currentFile?.path
                            val isNow = isBuilding && f.path == activeFileName
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) FryPanColors.Black else FryPanColors.SurfaceAlt,
                                border = BorderStroke(1.dp, FryPanColors.Black),
                                modifier = Modifier.clickable { selectedPath = f.path }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isNow) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(if (isSelected) FryPanColors.White else FryPanColors.Black, CircleShape)
                                        )
                                    }
                                    Text(
                                        f.path.substringAfterLast('/'),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) FryPanColors.White else FryPanColors.Black
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = FryPanColors.BorderLight)

                    currentFile?.let { file ->
                        val localCtx = LocalContext.current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${file.path}  (${file.content.length} chars)",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = FryPanColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val cm = localCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText(file.path, file.content))
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, "Copy code", tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(FryPanColors.SurfaceAlt)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = file.content,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                color = FryPanColors.Black
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) FryPanColors.Black else FryPanColors.White,
        border = BorderStroke(1.5.dp, FryPanColors.Black),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) FryPanColors.White else FryPanColors.Black,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.size(4.dp))
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) FryPanColors.White else FryPanColors.Black,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) FryPanColors.Black else FryPanColors.White,
        border = BorderStroke(1.2.dp, FryPanColors.Black),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = if (active) FryPanColors.White else FryPanColors.Black, modifier = Modifier.size(14.dp))
            Spacer(Modifier.size(4.dp))
            Text(
                label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) FryPanColors.White else FryPanColors.Black,
                maxLines = 1
            )
        }
    }
}
