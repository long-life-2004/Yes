package com.frypan.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.data.model.ApiKeyEntry
import com.frypan.app.data.model.LocalModelDownload
import com.frypan.app.data.model.SelectedModelRef
import com.frypan.app.ui.theme.FryPanColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectorSheet(
    selectedModel: SelectedModelRef,
    apiKeys: List<ApiKeyEntry>,
    localModels: List<LocalModelDownload>,
    onSelect: (SelectedModelRef) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = FryPanColors.White,
        contentColor = FryPanColors.Black
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text("Select AI Model", fontSize = 20.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
            Text(
                "Choose any auto-detected live model, a downloaded Hugging Face model, or Together AI.",
                fontSize = 12.sp,
                color = FryPanColors.TextSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )

            val enabledCount = apiKeys.count { it.enabled }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
            ) {
                item {
                    ModelOptionCard(
                        title = "Together AI (All Connected Models)",
                        subtitle = if (enabledCount > 0) "Runs $enabledCount active provider(s) together & synthesizes" else "Add API keys in Settings to enable multi-model synthesis",
                        selected = selectedModel.mode == "together",
                        icon = {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                null,
                                tint = if (selectedModel.mode == "together") FryPanColors.White else FryPanColors.Black,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            onSelect(SelectedModelRef("together", "together", "", "Together AI"))
                            onDismiss()
                        }
                    )
                }

                item {
                    ModelOptionCard(
                        title = "Fry Pan Core (Built-in Offline)",
                        subtitle = "Instant scaffolding, 1:1 SVG icon, static checks & local SQLite",
                        selected = selectedModel.mode == "smart_local",
                        icon = {
                            Icon(
                                Icons.Filled.SmartToy,
                                null,
                                tint = if (selectedModel.mode == "smart_local") FryPanColors.White else FryPanColors.Black,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            onSelect(SelectedModelRef("smart_local", "", "", "Fry Pan Core"))
                            onDismiss()
                        }
                    )
                }

                apiKeys.forEach { entry ->
                    val modelList = entry.availableModels.ifEmpty {
                        listOf(entry.model.ifBlank { entry.provider.defaultModel })
                    }
                    item {
                        Text(
                            "${entry.provider.displayName.uppercase()} (${modelList.size} MODEL${if (modelList.size == 1) "" else "S"})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = FryPanColors.TextMuted,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(modelList.take(25)) { modelId ->
                        val isSel = selectedModel.mode == "api" &&
                            selectedModel.entryId == entry.id &&
                            (selectedModel.modelName.ifBlank { entry.model }) == modelId
                        ModelOptionCard(
                            title = modelId,
                            subtitle = "${entry.label.ifBlank { entry.provider.displayName }} · ${if (entry.enabled) "Live" else "Paused"}",
                            selected = isSel,
                            icon = {
                                Icon(
                                    Icons.Filled.SmartToy,
                                    null,
                                    tint = if (isSel) FryPanColors.White else FryPanColors.Black,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onSelect(
                                    SelectedModelRef(
                                        mode = "api",
                                        entryId = entry.id,
                                        modelName = modelId,
                                        label = "${entry.provider.displayName} · $modelId"
                                    )
                                )
                                onDismiss()
                            }
                        )
                    }
                }

                if (localModels.isNotEmpty()) {
                    item {
                        Text(
                            "DOWNLOADED HUGGING FACE MODELS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = FryPanColors.TextMuted,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(localModels) { lm ->
                        val isSel = selectedModel.mode == "local_hf" && selectedModel.entryId == lm.filename
                        ModelOptionCard(
                            title = lm.filename,
                            subtitle = "${lm.modelId} · Est. RAM ${lm.estimatedRamGb} GB",
                            selected = isSel,
                            icon = {
                                Icon(
                                    Icons.Filled.Memory,
                                    null,
                                    tint = if (isSel) FryPanColors.White else FryPanColors.Black,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                onSelect(SelectedModelRef("local_hf", lm.filename, lm.filename, lm.filename))
                                onDismiss()
                            }
                        )
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = FryPanColors.BorderLight)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { onDismiss(); onOpenSettings() }) {
                            Text("+ Connect API Key", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { onDismiss(); onOpenDownloads() }) {
                            Text("Hugging Face Hub", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) FryPanColors.Black else FryPanColors.White,
        border = BorderStroke(1.5.dp, FryPanColors.Black),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            icon()
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) FryPanColors.White else FryPanColors.Black
                )
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = if (selected) FryPanColors.SurfaceMuted else FryPanColors.TextSecondary
                )
            }
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = FryPanColors.White)
            }
        }
    }
}
