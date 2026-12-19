package com.frypan.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.data.local.SecurePreferences
import com.frypan.app.data.model.ApiKeyEntry
import com.frypan.app.data.model.ProviderType
import com.frypan.app.data.repository.DetectionResult
import com.frypan.app.ui.theme.FryPanColors
import com.frypan.app.ui.viewmodel.MainViewModel

@Composable
fun SettingsScreen(
    apiKeys: List<ApiKeyEntry>,
    isDetectingModels: Boolean,
    modelDetectStatus: String,
    systemPrompt: String,
    backendUrl: String,
    localInferenceUrl: String,
    githubToken: String,
    githubRepo: String,
    reasoningMode: Boolean,
    structuredJsonMode: Boolean,
    temperature: Float,
    onToggleReasoningMode: (Boolean) -> Unit,
    onToggleStructuredJsonMode: (Boolean) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onExportFinetuneJsonl: () -> Unit,
    onOpenFreepiHub: () -> Unit,
    onOpenGithubPlugin: () -> Unit,
    onDetectProvider: (String) -> DetectionResult,
    onAutoConnectApiKey: (ProviderType, String, String, String) -> Unit,
    onRefreshEntryModels: (ApiKeyEntry) -> Unit,
    onSelectEntryDefaultModel: (String, String) -> Unit,
    onToggleApiKey: (String) -> Unit,
    onDeleteApiKey: (String) -> Unit,
    onSaveSystemPrompt: (String) -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onSaveLocalInferenceUrl: (String) -> Unit,
    onSaveGithubConfig: (String, String) -> Unit,
    onOpenHuggingFaceHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedProvider by remember { mutableStateOf(ProviderType.GEMINI) }
    var keyInput by remember { mutableStateOf("") }
    var customEndpointInput by remember { mutableStateOf("") }
    var customModelNameInput by remember { mutableStateOf("") }
    var detectionNote by remember { mutableStateOf("") }

    var sysPromptDraft by remember(systemPrompt) { mutableStateOf(systemPrompt) }
    var backendDraft by remember(backendUrl) { mutableStateOf(backendUrl) }
    var localUrlDraft by remember(localInferenceUrl) { mutableStateOf(localInferenceUrl) }
    var ghTokenDraft by remember(githubToken) { mutableStateOf(githubToken) }
    var ghRepoDraft by remember(githubRepo) { mutableStateOf(githubRepo) }

    val wordCount = MainViewModel.countWords(sysPromptDraft)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
            Text(
                "Select a company & paste your API key — Fry Pan automatically detects and connects all real available models.",
                fontSize = 12.sp,
                color = FryPanColors.TextSecondary
            )
        }

        // Hugging Face Quick Hub Entry
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FryPanColors.Black,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenHuggingFaceHub)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.CloudDownload, null, tint = FryPanColors.White)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hugging Face Model Hub", fontSize = 15.sp, fontWeight = FontWeight.Black, color = FryPanColors.White)
                        Text(
                            "Search & download models directly into Fry Pan with RAM/Storage & live Notification Bar %",
                            fontSize = 11.sp,
                            color = FryPanColors.SurfaceMuted
                        )
                    }
                    Text("OPEN ›", fontWeight = FontWeight.Black, color = FryPanColors.White, fontSize = 12.sp)
                }
            }
        }

        // Simplified 1-Step AI Provider API Key Connector (Probes & connects ONLY the 1 verified working model!)
        item {
            SectionCard("AI Provider API Keys (Auto-Connect Working Model)") {
                Text(
                    "1. Pick Company (or just paste API key to auto-detect)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = FryPanColors.TextSecondary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProviderType.entries.forEach { p ->
                        val active = selectedProvider == p
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (active) FryPanColors.Black else FryPanColors.White,
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            modifier = Modifier.clickable { selectedProvider = p }
                        ) {
                            Text(
                                p.displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) FryPanColors.White else FryPanColors.Black,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { pasted ->
                        keyInput = pasted
                        val det = onDetectProvider(pasted)
                        detectionNote = det.reason
                        if (det.confidence == "high") {
                            selectedProvider = det.provider
                        }
                    },
                    label = { Text("2. Paste API Key (${selectedProvider.keyHint})", fontSize = 11.sp, color = FryPanColors.Black) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )

                if (detectionNote.isNotBlank()) {
                    Text(detectionNote, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextSecondary)
                }

                // Only show URL / Model fields for Custom Endpoint!
                if (selectedProvider == ProviderType.CUSTOM) {
                    OutlinedTextField(
                        value = customEndpointInput,
                        onValueChange = { customEndpointInput = it },
                        label = { Text("Custom Endpoint URL", fontSize = 11.sp, color = FryPanColors.Black) },
                        placeholder = { Text("https://api.example.com/v1/chat/completions", fontSize = 11.sp, color = FryPanColors.TextMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = blackFieldColors()
                    )
                    OutlinedTextField(
                        value = customModelNameInput,
                        onValueChange = { customModelNameInput = it },
                        label = { Text("Custom Model Name", fontSize = 11.sp, color = FryPanColors.Black) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = blackFieldColors()
                    )
                } else {
                    Text(
                        "No model name or URL needed — Fry Pan tests ${selectedProvider.displayName} models with your key and auto-connects to the real working model.",
                        fontSize = 11.sp,
                        color = FryPanColors.TextMuted
                    )
                }

                if (isDetectingModels) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = FryPanColors.Black,
                        trackColor = FryPanColors.BorderLight
                    )
                }

                if (modelDetectStatus.isNotBlank()) {
                    Text(
                        modelDetectStatus,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = FryPanColors.Black
                    )
                }

                Button(
                    onClick = {
                        if (keyInput.isNotBlank() || customEndpointInput.isNotBlank()) {
                            onAutoConnectApiKey(
                                selectedProvider,
                                keyInput.trim(),
                                customEndpointInput.trim(),
                                customModelNameInput.trim()
                            )
                            keyInput = ""
                            customEndpointInput = ""
                            customModelNameInput = ""
                            detectionNote = ""
                        }
                    },
                    enabled = !isDetectingModels,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FryPanColors.Black,
                        contentColor = FryPanColors.White,
                        disabledContainerColor = FryPanColors.SurfaceMuted,
                        disabledContentColor = FryPanColors.TextMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isDetectingModels) "Testing Models..." else "Connect & Detect From All Models",
                        color = if (isDetectingModels) FryPanColors.TextMuted else FryPanColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Connected API keys list — strictly shows the 1 verified connected model per key!
        if (apiKeys.isNotEmpty()) {
            item {
                Text(
                    "CONNECTED KEYS (${apiKeys.size})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = FryPanColors.Black
                )
            }
            items(apiKeys, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FryPanColors.SurfaceAlt,
                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.model, fontSize = 13.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                            Text(
                                "${entry.provider.displayName} · Verified & Connected",
                                fontSize = 10.sp,
                                color = FryPanColors.TextSecondary,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (entry.provider != ProviderType.CUSTOM) {
                            IconButton(onClick = { onRefreshEntryModels(entry) }) {
                                Icon(Icons.Outlined.Refresh, "Re-verify working model", tint = FryPanColors.Black)
                            }
                        }
                        Switch(
                            checked = entry.enabled,
                            onCheckedChange = { onToggleApiKey(entry.id) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FryPanColors.White,
                                checkedTrackColor = FryPanColors.Black,
                                uncheckedThumbColor = FryPanColors.Black,
                                uncheckedTrackColor = FryPanColors.White
                            )
                        )
                        IconButton(onClick = { onDeleteApiKey(entry.id) }) {
                            Icon(Icons.Outlined.Delete, "Delete key", tint = FryPanColors.Black)
                        }
                    }
                }
            }
        }

        // 10,000-Word System Prompt Editor (Fixed visible white text on black button!)
        item {
            SectionCard("System Prompt (Max 10,000 Words)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "$wordCount / 10,000 words",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = FryPanColors.TextSecondary
                    )
                    Text(
                        "Reset Default",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = FryPanColors.Black,
                        modifier = Modifier.clickable { sysPromptDraft = SecurePreferences.DEFAULT_SYSTEM_PROMPT }
                    )
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PresetPill("App Architect") {
                        sysPromptDraft = "You are Fry Pan Autonomous App Architect. Plan folders cleanly (frontend, api, backend, database, assets/icon), write complete runnable code across all languages, prefer local SQLite unless cloud DB is required, generate crisp 1:1 SVG icons, and self-verify every file."
                    }
                    PresetPill("Game Physics") {
                        sysPromptDraft = "You are Fry Pan Game Physics Engineer. Build smooth 60fps loops, delta-time integration, accurate collision detection, input buffering, particle effects, and complete runnable code."
                    }
                    PresetPill("Reverse & Security") {
                        sysPromptDraft = "You are Fry Pan Defensive Security & Static Analysis Engineer. Inspect uploaded ZIP/APK structures thoroughly, explain architecture & logic, identify bugs or security flaws using OWASP best practices, and produce clean upgraded implementations."
                    }
                }

                OutlinedTextField(
                    value = sysPromptDraft,
                    onValueChange = { next ->
                        if (MainViewModel.countWords(next) <= SecurePreferences.MAX_SYSTEM_PROMPT_WORDS) {
                            sysPromptDraft = next
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    colors = blackFieldColors()
                )

                Button(
                    onClick = { onSaveSystemPrompt(sysPromptDraft) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FryPanColors.Black,
                        contentColor = FryPanColors.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Save System Prompt",
                        color = FryPanColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // AI Capabilities & Fine-Tuning (All 7 Requested Capabilities!)
        item {
            SectionCard("AI Capabilities & Fine-Tuning") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenFreepiHub,
                        colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Freepi Hub", color = FryPanColors.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenGithubPlugin,
                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("GitHub Plugin", color = FryPanColors.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = FryPanColors.BorderLight)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Advanced Reasoning Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                        Text("Step-by-step problem solving before coding", fontSize = 10.sp, color = FryPanColors.TextMuted)
                    }
                    Switch(
                        checked = reasoningMode,
                        onCheckedChange = onToggleReasoningMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FryPanColors.White,
                            checkedTrackColor = FryPanColors.Black,
                            uncheckedThumbColor = FryPanColors.Black,
                            uncheckedTrackColor = FryPanColors.White
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Structured JSON Output", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                        Text("Force strict machine-readable JSON replies", fontSize = 10.sp, color = FryPanColors.TextMuted)
                    }
                    Switch(
                        checked = structuredJsonMode,
                        onCheckedChange = onToggleStructuredJsonMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FryPanColors.White,
                            checkedTrackColor = FryPanColors.Black,
                            uncheckedThumbColor = FryPanColors.Black,
                            uncheckedTrackColor = FryPanColors.White
                        )
                    )
                }

                Column {
                    Text(
                        "Creativity (Temperature): ${"%.2f".format(temperature)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = FryPanColors.Black
                    )
                    Slider(
                        value = temperature,
                        onValueChange = onTemperatureChange,
                        valueRange = 0f..1.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = FryPanColors.Black,
                            activeTrackColor = FryPanColors.Black,
                            inactiveTrackColor = FryPanColors.BorderLight
                        )
                    )
                }

                Text(
                    "Tools built-in: Web Search Agent · Code Validator · Python Runner (via Backend URL /api/tools/python) · Function Calling.",
                    fontSize = 10.sp,
                    color = FryPanColors.TextSecondary
                )

                OutlinedButton(
                    onClick = onExportFinetuneJsonl,
                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Fine-Tuning Dataset (.jsonl)", color = FryPanColors.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Backend & GitHub APK Builder Settings (All button texts explicitly colored for 100% visibility!)
        item {
            SectionCard("Backend, Local Inference & GitHub APK Builder") {
                OutlinedTextField(
                    value = backendDraft,
                    onValueChange = { backendDraft = it },
                    label = { Text("Fry Pan Backend Server URL (optional)", fontSize = 11.sp, color = FryPanColors.Black) },
                    placeholder = { Text("https://your-server.example.com", fontSize = 11.sp, color = FryPanColors.TextMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                OutlinedButton(
                    onClick = { onSaveBackendUrl(backendDraft) },
                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = FryPanColors.White,
                        contentColor = FryPanColors.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Backend URL", color = FryPanColors.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                HorizontalDivider(color = FryPanColors.BorderLight)

                OutlinedTextField(
                    value = localUrlDraft,
                    onValueChange = { localUrlDraft = it },
                    label = { Text("Local HF Model Server URL (llama.cpp / Ollama)", fontSize = 11.sp, color = FryPanColors.Black) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                OutlinedButton(
                    onClick = { onSaveLocalInferenceUrl(localUrlDraft) },
                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = FryPanColors.White,
                        contentColor = FryPanColors.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Local Inference URL", color = FryPanColors.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                HorizontalDivider(color = FryPanColors.BorderLight)

                OutlinedTextField(
                    value = ghRepoDraft,
                    onValueChange = { ghRepoDraft = it },
                    label = { Text("GitHub Repo for Generated APKs (owner/repo)", fontSize = 11.sp, color = FryPanColors.Black) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                OutlinedTextField(
                    value = ghTokenDraft,
                    onValueChange = { ghTokenDraft = it },
                    label = { Text("GitHub Personal Access Token (contents + workflow)", fontSize = 11.sp, color = FryPanColors.Black) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                Button(
                    onClick = { onSaveGithubConfig(ghTokenDraft, ghRepoDraft) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FryPanColors.Black,
                        contentColor = FryPanColors.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Save GitHub APK Builder Config",
                        color = FryPanColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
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
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
            content()
        }
    }
}

@Composable
private fun PresetPill(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = FryPanColors.SurfaceAlt,
        border = BorderStroke(1.dp, FryPanColors.Black),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = FryPanColors.Black,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun blackFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = FryPanColors.Black,
    unfocusedTextColor = FryPanColors.Black,
    focusedBorderColor = FryPanColors.Black,
    unfocusedBorderColor = FryPanColors.BorderLight,
    focusedLabelColor = FryPanColors.Black,
    unfocusedLabelColor = FryPanColors.TextSecondary,
    cursorColor = FryPanColors.Black
)
