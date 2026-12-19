package com.frypan.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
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
    val activeKeys = apiKeys.filter { it.enabled && it.model.isNotBlank() }
    val totalConnected = activeKeys.size + localModels.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = FryPanColors.White,
        contentColor = FryPanColors.Black,
        contentWindowInsets = { WindowInsets.navigationBars }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Text("Connected AI Models", fontSize = 19.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
            Text(
                if (totalConnected > 0) "Showing only your verified API & downloaded models."
                else "No live API key or local model connected yet.",
                fontSize = 12.sp,
                color = FryPanColors.TextSecondary,
                modifier = Modifier.padding(top = 3.dp, bottom = 12.dp)
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                // Show Together AI only when 2+ live API keys are active
                if (activeKeys.size >= 2) {
                    item {
                        ModelOptionCard(
                            title = "Together AI (${activeKeys.size} Connected)",
                            subtitle = "Runs all connected models together & synthesizes",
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
                }

                // Show ONLY 1 verified working model per connected API key
                items(activeKeys, key = { it.id }) { entry ->
                    val isSel = selectedModel.mode == "api" && selectedModel.entryId == entry.id
                    ModelOptionCard(
                        title = entry.model,
                        subtitle = "${entry.provider.displayName} · Connected & Verified",
                        selected = isSel,
                        icon = {
                            Icon(
                                Icons.Filled.SmartToy,
                                null,
                                tint = if (isSel) FryPanColors.White else FryPanColors.Black,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        onClick = {
                            onSelect(
                                SelectedModelRef(
                                    mode = "api",
                                    entryId = entry.id,
                                    modelName = entry.model,
                                    label = entry.model
                                )
                            )
                            onDismiss()
                        }
                    )
                }

                // Show downloaded Hugging Face local models
                items(localModels, key = { it.id }) { lm ->
                    val isSel = selectedModel.mode == "local_hf" && selectedModel.entryId == lm.filename
                    ModelOptionCard(
                        title = lm.filename,
                        subtitle = "Downloaded · Est. RAM ${lm.estimatedRamGb} GB",
                        selected = isSel,
                        icon = {
                            Icon(
                                Icons.Filled.Memory,
                                null,
                                tint = if (isSel) FryPanColors.White else FryPanColors.Black,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        onClick = {
                            onSelect(SelectedModelRef("local_hf", lm.filename, lm.filename, lm.filename))
                            onDismiss()
                        }
                    )
                }

                // Fallback offline core only when no live API or downloaded model exists
                if (totalConnected == 0) {
                    item {
                        ModelOptionCard(
                            title = "Fry Pan Core (Offline)",
                            subtitle = "Add an API key in Settings or download a local model",
                            selected = selectedModel.mode == "smart_local",
                            icon = {
                                Icon(
                                    Icons.Filled.SmartToy,
                                    null,
                                    tint = if (selectedModel.mode == "smart_local") FryPanColors.White else FryPanColors.Black,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                onSelect(SelectedModelRef("smart_local", "", "", "Fry Pan Core"))
                                onDismiss()
                            }
                        )
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = FryPanColors.BorderLight)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { onDismiss(); onOpenSettings() }) {
                            Text("+ Connect API Key", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { onDismiss(); onOpenDownloads() }) {
                            Text("Download Model", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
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
