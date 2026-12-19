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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import java.util.UUID

@Composable
fun SettingsScreen(
    apiKeys: List<ApiKeyEntry>,
    systemPrompt: String,
    backendUrl: String,
    localInferenceUrl: String,
    githubToken: String,
    githubRepo: String,
    onDetectProvider: (String) -> DetectionResult,
    onAddApiKey: (ApiKeyEntry) -> Unit,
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
    var modelInput by remember { mutableStateOf(ProviderType.GEMINI.defaultModel) }
    var labelInput by remember { mutableStateOf("") }
    var customEndpointInput by remember { mutableStateOf("") }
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
            .background(FryPanColors.White),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text("Manage multi-provider AI keys, custom endpoints, Hugging Face local models & your 10,000-word system prompt.", fontSize = 12.sp, color = FryPanColors.TextSecondary)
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
                        Text("Search & download models directly into Fry Pan with RAM/Storage & live Notification Bar %", fontSize = 11.sp, color = FryPanColors.SurfaceMuted)
                    }
                    Text("OPEN ›", fontWeight = FontWeight.Black, color = FryPanColors.White, fontSize = 12.sp)
                }
            }
        }

        // Add AI API Key / Custom Endpoint Card
        item {
            SectionCard("AI Provider API Keys & Auto-Detect") {
                Text("Select Company (or paste key to auto-detect)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextSecondary)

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
                            modifier = Modifier.clickable {
                                selectedProvider = p
                                modelInput = p.defaultModel
                            }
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
                        if (det.confidence == "high" || (det.confidence == "medium" && selectedProvider == ProviderType.GEMINI)) {
                            selectedProvider = det.provider
                            modelInput = det.provider.defaultModel
                        }
                    },
                    label = { Text("Paste API Key (${selectedProvider.keyHint})", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )

                if (detectionNote.isNotBlank()) {
                    Text("Auto-detect: $detectionNote", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextSecondary)
                }

                if (selectedProvider == ProviderType.CUSTOM) {
                    OutlinedTextField(
                        value = customEndpointInput,
                        onValueChange = { customEndpointInput = it },
                        label = { Text("Custom OpenAI-Compatible Endpoint URL", fontSize = 11.sp) },
                        placeholder = { Text("https://api.example.com/v1/chat/completions", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = blackFieldColors()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        label = { Text("Model Name", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = blackFieldColors()
                    )
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Display Label", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = blackFieldColors()
                    )
                }

                Button(
                    onClick = {
                        if (keyInput.isNotBlank() || customEndpointInput.isNotBlank()) {
                            onAddApiKey(
                                ApiKeyEntry(
                                    id = UUID.randomUUID().toString(),
                                    label = labelInput.trim().ifBlank { "${selectedProvider.displayName} Key" },
                                    provider = selectedProvider,
                                    apiKey = keyInput.trim(),
                                    model = modelInput.trim().ifBlank { selectedProvider.defaultModel },
                                    customEndpointUrl = if (selectedProvider == ProviderType.CUSTOM) customEndpointInput.trim() else "",
                                    enabled = true
                                )
                            )
                            keyInput = ""
                            labelInput = ""
                            customEndpointInput = ""
                            detectionNote = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Connect & Save AI Key", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Connected API keys list
        if (apiKeys.isNotEmpty()) {
            item { Text("CONNECTED KEYS & ENDPOINTS (${apiKeys.size})", fontSize = 11.sp, fontWeight = FontWeight.Black) }
            items(apiKeys, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FryPanColors.SurfaceAlt,
                    border = BorderStroke(1.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.label, fontSize = 13.sp, fontWeight = FontWeight.Black)
                            Text("${entry.provider.displayName} · ${entry.model}", fontSize = 11.sp, color = FryPanColors.TextSecondary, fontFamily = FontFamily.Monospace)
                        }
                        Switch(
                            checked = entry.enabled,
                            onCheckedChange = { onToggleApiKey(entry.id) },
                            colors = SwitchDefaults.colors(checkedThumbColor = FryPanColors.White, checkedTrackColor = FryPanColors.Black)
                        )
                        IconButton(onClick = { onDeleteApiKey(entry.id) }) {
                            Icon(Icons.Outlined.Delete, "Delete key", tint = FryPanColors.Black)
                        }
                    }
                }
            }
        }

        // 10,000-Word System Prompt Editor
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
                        color = if (wordCount > SecurePreferences.MAX_SYSTEM_PROMPT_WORDS) FryPanColors.Black else FryPanColors.TextSecondary
                    )
                    Text(
                        "Reset Default",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { sysPromptDraft = SecurePreferences.DEFAULT_SYSTEM_PROMPT }
                    )
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PresetPill("App Architect") {
                        sysPromptDraft = "You are Fry Pan App Architect. Design clean folder hierarchies (frontend, api, backend, database, assets/icon), local-first SQLite persistence, and crisp 1:1 SVG app icons."
                    }
                    PresetPill("Game Physics") {
                        sysPromptDraft = "You are Fry Pan Game Physics Engineer. Build rock-solid 60fps loops, delta-time integration, AABB/circle collisions, input buffering, particle juice, and crisp monochrome visuals."
                    }
                    PresetPill("Security Auditor") {
                        sysPromptDraft = "You are Fry Pan Defensive Security Architect. Follow OWASP Mobile & API Top 10, encrypted secret storage, prepared SQL queries, strict validation, and safe authorized tooling."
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
                    colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save System Prompt", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Backend & GitHub APK Builder Settings
        item {
            SectionCard("Backend, Local Inference & GitHub APK Builder") {
                OutlinedTextField(
                    value = backendDraft,
                    onValueChange = { backendDraft = it },
                    label = { Text("Fry Pan Backend Server URL (optional)", fontSize = 11.sp) },
                    placeholder = { Text("https://your-server.example.com", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                OutlinedButton(
                    onClick = { onSaveBackendUrl(backendDraft) },
                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Backend URL", fontWeight = FontWeight.Bold) }

                HorizontalDivider(color = FryPanColors.BorderLight)

                OutlinedTextField(
                    value = localUrlDraft,
                    onValueChange = { localUrlDraft = it },
                    label = { Text("Local HF Model Server URL (llama.cpp / Ollama)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                OutlinedButton(
                    onClick = { onSaveLocalInferenceUrl(localUrlDraft) },
                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Local Inference URL", fontWeight = FontWeight.Bold) }

                HorizontalDivider(color = FryPanColors.BorderLight)

                OutlinedTextField(
                    value = ghRepoDraft,
                    onValueChange = { ghRepoDraft = it },
                    label = { Text("GitHub Repo for Generated APKs (owner/repo)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                OutlinedTextField(
                    value = ghTokenDraft,
                    onValueChange = { ghTokenDraft = it },
                    label = { Text("GitHub Personal Access Token (contents + workflow)", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = blackFieldColors()
                )
                Button(
                    onClick = { onSaveGithubConfig(ghTokenDraft, ghRepoDraft) },
                    colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save GitHub APK Builder Config", fontWeight = FontWeight.Bold) }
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
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Black)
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
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

@Composable
private fun blackFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FryPanColors.Black,
    unfocusedBorderColor = FryPanColors.BorderLight,
    focusedLabelColor = FryPanColors.Black,
    cursorColor = FryPanColors.Black
)
