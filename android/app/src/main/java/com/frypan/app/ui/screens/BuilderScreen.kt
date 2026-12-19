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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.FryPanApp
import com.frypan.app.data.model.BuildType
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.data.model.LanguageCatalog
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
    selectedLanguage: String,
    customLogoPrompt: String,
    activeProject: GeneratedProject?,
    isBuilding: Boolean,
    buildLog: List<String>,
    lastResearch: List<ResearchResult>,
    onSelectBuildType: (BuildType) -> Unit,
    onSelectDevice: (TargetDevice) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onCustomLogoPromptChange: (String) -> Unit,
    onExportZip: (GeneratedProject) -> Unit,
    onExportSvg: (GeneratedProject) -> Unit,
    onBuildApkOnGithub: (GeneratedProject) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAllLanguages by remember { mutableStateOf(false) }
    var customLangInput by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf("files") } // "files", "preview", "download"
    var selectedFile by remember(activeProject?.id) { mutableStateOf<ProjectFile?>(activeProject?.files?.firstOrNull()) }

    val languageOptions = if (showAllLanguages) {
        LanguageCatalog.all
    } else {
        LanguageCatalog.filterFor(buildType, targetDevice).ifEmpty { LanguageCatalog.all }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pre-Build Selection Card (App/Game + Device + Language)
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
                    Text(
                        "1. Select What To Build",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = FryPanColors.Black
                    )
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

                    Text(
                        "2. Select Target Device",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = FryPanColors.Black
                    )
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "3. Language / Stack",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = FryPanColors.Black
                        )
                        Text(
                            text = if (showAllLanguages) "Recommended" else "Show all (${LanguageCatalog.all.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = FryPanColors.Black,
                            modifier = Modifier.clickable { showAllLanguages = !showAllLanguages }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        languageOptions.forEach { spec ->
                            val isSel = selectedLanguage.equals(spec.name, true)
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = if (isSel) FryPanColors.Black else FryPanColors.White,
                                border = BorderStroke(1.2.dp, FryPanColors.Black),
                                modifier = Modifier.clickable { onSelectLanguage(spec.name) }
                            ) {
                                Text(
                                    text = spec.name,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSel) FryPanColors.White else FryPanColors.Black,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customLangInput,
                            onValueChange = { customLangInput = it },
                            placeholder = { Text("Custom language (e.g. Rust, Godot 4...)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FryPanColors.Black,
                                unfocusedBorderColor = FryPanColors.BorderLight,
                                cursorColor = FryPanColors.Black
                            )
                        )
                        OutlinedButton(
                            onClick = {
                                if (customLangInput.isNotBlank()) {
                                    onSelectLanguage(customLangInput.trim())
                                    customLangInput = ""
                                }
                            },
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FryPanColors.Black)
                        ) {
                            Text("Use", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedTextField(
                        value = customLogoPrompt,
                        onValueChange = onCustomLogoPromptChange,
                        label = { Text("1:1 SVG Logo instructions (optional)", fontSize = 11.sp) },
                        placeholder = { Text("Auto-generated if empty — e.g. black rocket on white", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FryPanColors.Black,
                            unfocusedBorderColor = FryPanColors.BorderLight,
                            cursorColor = FryPanColors.Black
                        )
                    )
                }
            }
        }

        // Live Build Progress Log
        if (isBuilding || buildLog.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FryPanColors.SurfaceAlt,
                    border = BorderStroke(1.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (isBuilding) "BUILDING PROJECT..." else "BUILD LOG",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = FryPanColors.Black
                        )
                        if (isBuilding) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                color = FryPanColors.Black,
                                trackColor = FryPanColors.BorderLight
                            )
                        }
                        buildLog.takeLast(6).forEach { line ->
                            Text(
                                "› $line",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = FryPanColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Live Internet Research Results (when research toggle was ON)
        if (lastResearch.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FryPanColors.White,
                    border = BorderStroke(1.dp, FryPanColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("INTERNET RESEARCH SOURCES (${lastResearch.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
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
                                        Text(src.site, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                        Text(src.title.take(26), fontSize = 10.sp, color = FryPanColors.TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Generated Project Workspace
        if (activeProject != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FryPanColors.White,
                    border = BorderStroke(2.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SvgPreviewBox(svg = activeProject.svgIcon, size = 68.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeProject.name, fontSize = 18.sp, fontWeight = FontWeight.Black)
                                Text(
                                    "${activeProject.buildType.label} · ${activeProject.targetDevice.label} · ${activeProject.files.size} files",
                                    fontSize = 11.sp,
                                    color = FryPanColors.TextSecondary
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = FryPanColors.SurfaceMuted,
                                    border = BorderStroke(1.dp, FryPanColors.Black),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = if (activeProject.storageMode == "cloud") "Storage: Cloud (${activeProject.cloudProvider})" else "Storage: Local On-Device",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        // Tabs: Files / Preview / Download
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TabButton("Files (${activeProject.files.size})", Icons.Outlined.Folder, activeTab == "files", Modifier.weight(1f)) { activeTab = "files" }
                            TabButton("Live Preview", Icons.Outlined.PlayArrow, activeTab == "preview", Modifier.weight(1f)) { activeTab = "preview" }
                            TabButton("Download", Icons.Outlined.Download, activeTab == "download", Modifier.weight(1f)) { activeTab = "download" }
                        }

                        HorizontalDivider(color = FryPanColors.BorderLight)

                        when (activeTab) {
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
                                                    color = if (isCur) FryPanColors.White else FryPanColors.Black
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
                                                Text(file.path, fontSize = 11.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = FryPanColors.BorderLight)
                                                Text(
                                                    file.content.take(2500),
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    lineHeight = 15.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            "preview" -> {
                                val html = activeProject.files.firstOrNull { it.path.endsWith(".html") }?.content
                                    ?: "<html><body><h3>No HTML preview available for this stack.</h3></body></html>"
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(420.dp)
                                ) {
                                    HtmlLiveWebView(html = html, modifier = Modifier.fillMaxSize())
                                }
                            }

                            "download" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onExportZip(activeProject) },
                                        colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text("Download Full Source Code (.zip)", fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { onExportSvg(activeProject) },
                                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FryPanColors.Black),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Export 1:1 SVG App Icon", fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { onBuildApkOnGithub(activeProject) },
                                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FryPanColors.Black),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Outlined.Android, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text("Build Real .APK via GitHub Actions", fontWeight = FontWeight.Bold)
                                    }

                                    if (!activeProject.apkUrl.isNullOrBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeProject.apkUrl)))
                                                }
                                            },
                                            border = BorderStroke(1.5.dp, FryPanColors.Black),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FryPanColors.Black),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text("Open Direct APK Download Link", fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    HorizontalDivider(color = FryPanColors.BorderLight)
                                    Text(
                                        "Fry Pan Official APK Release:",
                                        fontSize = 11.sp,
                                        color = FryPanColors.TextSecondary
                                    )
                                    Text(
                                        FryPanApp.FRYPAN_RELEASES_URL,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = FryPanColors.Black,
                                        modifier = Modifier.clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FryPanApp.FRYPAN_RELEASES_URL)))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Empty Hero Guidance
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
                        Text("Ready to cook your app or game.", fontSize = 17.sp, fontWeight = FontWeight.Black)
                        Text(
                            "Select App/Game, Device (Android, iOS, or Both), and Language above — then describe your idea in the typing bar below. Fry Pan generates folders, frontend, API, backend, database, 1:1 SVG logo, and APK workflow automatically.",
                            fontSize = 12.sp,
                            color = FryPanColors.TextSecondary
                        )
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
