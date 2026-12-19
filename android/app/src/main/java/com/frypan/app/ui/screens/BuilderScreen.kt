package com.frypan.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
    lastResearch: List<ResearchResult>,
    onSelectBuildType: (BuildType) -> Unit,
    onSelectDevice: (TargetDevice) -> Unit,
    onCustomLogoPromptChange: (String) -> Unit,
    onPickCustomSvg: () -> Unit,
    onPasteCustomSvg: (String) -> Unit,
    onClearCustomSvg: () -> Unit,
    onSaveZipToDownloads: (GeneratedProject) -> Unit,
    onSaveHtmlToDownloads: (GeneratedProject) -> Unit,
    onSaveSvgToDownloads: (GeneratedProject) -> Unit,
    onShareZip: (GeneratedProject) -> Unit,
    onBuildApkOnGithub: (GeneratedProject) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by remember(activeProject?.id) { mutableStateOf("preview") }
    var selectedFile by remember(activeProject?.id) {
        mutableStateOf<ProjectFile?>(
            activeProject?.files?.firstOrNull { it.path.equals("PLAN.md", true) }
                ?: activeProject?.files?.firstOrNull()
        )
    }
    var showSvgPasteDialog by remember { mutableStateOf(false) }
    var svgPasteDraft by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Clean 2-step selector + Custom SVG Icon controls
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

                    OutlinedTextField(
                        value = customLogoPrompt,
                        onValueChange = onCustomLogoPromptChange,
                        label = { Text("App icon SVG design (optional)", fontSize = 11.sp, color = FryPanColors.Black) },
                        placeholder = { Text("Auto-designed in matching app colors — or add custom SVG", fontSize = 11.sp, color = FryPanColors.TextMuted) },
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

                    // Custom SVG Icon Upload / Paste Row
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
                                    "Custom SVG logo active",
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

        // Single crisp live 1-line build status (NO verbose API/Backend/Frontend log dump!)
        if (isBuilding || currentBuildStatus.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FryPanColors.SurfaceAlt,
                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = currentBuildStatus.ifBlank { "Working..." },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = FryPanColors.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isBuilding) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = FryPanColors.Black,
                                trackColor = FryPanColors.BorderLight
                            )
                        }
                    }
                }
            }
        }

        // Live Internet Research Sources (only shown when user toggled Research ON)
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

        // Active Real Built Project — Live Preview First, Zero Fake Boilerplate!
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
                            SvgPreviewBox(svg = activeProject.svgIcon, size = 64.dp)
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
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TabButton("Live Preview", Icons.Outlined.PlayArrow, activeTab == "preview", Modifier.weight(1f)) { activeTab = "preview" }
                            TabButton("Download", Icons.Outlined.Download, activeTab == "download", Modifier.weight(1f)) { activeTab = "download" }
                            TabButton("Files (${activeProject.files.size})", Icons.Outlined.Folder, activeTab == "files", Modifier.weight(1f)) { activeTab = "files" }
                        }

                        HorizontalDivider(color = FryPanColors.BorderLight)

                        when (activeTab) {
                            "preview" -> {
                                val html = activeProject.files.firstOrNull { it.path.equals("index.html", true) }?.content
                                    ?: activeProject.files.firstOrNull { it.path.endsWith(".html", true) }?.content
                                    ?: "<html><body style='font-family:sans-serif;padding:24px'><h3>No live HTML preview in this project yet.</h3></body></html>"
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(500.dp)
                                ) {
                                    HtmlLiveWebView(html = html, modifier = Modifier.fillMaxSize())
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
                                        Text("Save SVG App Logo (1:1)", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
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
                                        "No GitHub required — files save directly into Downloads/FryPan/ on your phone.",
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
                                                    file.content.take(4500),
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
                            "Describe any simple or massive app or game below. Fry Pan plans PLAN.md & README.md, designs a custom SVG logo (or uses yours), builds your live app with zero color/UI limits, checks & fixes errors, and saves it straight to your phone without GitHub.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = FryPanColors.TextSecondary
                        )
                    }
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
