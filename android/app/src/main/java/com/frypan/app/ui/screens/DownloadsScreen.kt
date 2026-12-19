package com.frypan.app.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.runtime.mutableStateMapOf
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
import com.frypan.app.data.model.DownloadStatus
import com.frypan.app.data.model.HuggingFaceFile
import com.frypan.app.data.model.HuggingFaceModel
import com.frypan.app.data.model.LocalModelDownload
import com.frypan.app.data.repository.HuggingFaceRepository
import com.frypan.app.ui.theme.FryPanColors
import java.util.Locale

@Composable
fun DownloadsScreen(
    hfResults: List<HuggingFaceModel>,
    hfSearching: Boolean,
    hfError: String?,
    downloads: Map<String, LocalModelDownload>,
    onSearch: (String) -> Unit,
    onLoadFiles: (String, (List<HuggingFaceFile>) -> Unit) -> Unit,
    onStartDownload: (String, HuggingFaceFile) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onStop: (String) -> Unit,
    onDeleteLocal: (LocalModelDownload) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val expandedFiles = remember { mutableStateMapOf<String, List<HuggingFaceFile>>() }

    val (availRamGb, totalRamGb) = remember { readRamInfo(context) }
    val freeStorageGb = remember { readFreeStorageGb() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Hugging Face Model Hub", fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text(
                "Search and download AI models directly inside Fry Pan with live Notification Bar progress, Pause, Resume & Stop.",
                fontSize = 12.sp,
                color = FryPanColors.TextSecondary
            )
        }

        // Device RAM / Storage live card
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FryPanColors.SurfaceAlt,
                border = BorderStroke(1.5.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("FREE STORAGE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextMuted)
                        Text("${String.format(Locale.US, "%.1f", freeStorageGb)} GB", fontSize = 16.sp, fontWeight = FontWeight.Black)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("AVAILABLE / TOTAL RAM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextMuted)
                        Text(
                            "${String.format(Locale.US, "%.1f", availRamGb)} / ${String.format(Locale.US, "%.1f", totalRamGb)} GB",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }

        // Direct Search Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Type any model (e.g. Qwen2.5, Llama, Gemma, DeepSeek...)", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FryPanColors.Black,
                        unfocusedBorderColor = FryPanColors.Black,
                        cursorColor = FryPanColors.Black
                    )
                )
                Button(
                    onClick = { onSearch(query) },
                    colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White)
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "Search", tint = FryPanColors.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (hfSearching) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = FryPanColors.Black,
                    trackColor = FryPanColors.BorderLight
                )
            }
        }

        hfError?.let { err ->
            item {
                Text("Search error: $err", color = FryPanColors.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Active / Saved Downloads section
        if (downloads.isNotEmpty()) {
            item {
                Text("DOWNLOADS & LOCAL MODELS (${downloads.size})", fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            items(downloads.values.toList(), key = { it.id }) { dl ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FryPanColors.White,
                    border = BorderStroke(1.5.dp, FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dl.filename, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                Text(dl.modelId, fontSize = 11.sp, color = FryPanColors.TextSecondary)
                            }
                            Text(
                                "${dl.progressPercent}%",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        LinearProgressIndicator(
                            progress = { (dl.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = FryPanColors.Black,
                            trackColor = FryPanColors.BorderLight
                        )

                        Text(
                            "${dl.status.name} · ${HuggingFaceRepository.formatBytes(dl.downloadedBytes)} / ${HuggingFaceRepository.formatBytes(dl.totalBytes)} · Est. RAM ${dl.estimatedRamGb} GB",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = FryPanColors.TextSecondary
                        )

                        dl.errorMessage?.let { e ->
                            Text(e, fontSize = 11.sp, color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (dl.status == DownloadStatus.DOWNLOADING) {
                                OutlinedButton(
                                    onClick = { onPause(dl.id) },
                                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black)
                                ) {
                                    Icon(Icons.Filled.Pause, null, tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Pause", color = FryPanColors.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            } else if (dl.status == DownloadStatus.PAUSED || dl.status == DownloadStatus.ERROR || dl.status == DownloadStatus.STOPPED) {
                                Button(
                                    onClick = { onResume(dl.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, tint = FryPanColors.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(if (dl.status == DownloadStatus.STOPPED) "Start" else "Resume", color = FryPanColors.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (dl.status == DownloadStatus.DOWNLOADING || dl.status == DownloadStatus.PAUSED) {
                                OutlinedButton(
                                    onClick = { onStop(dl.id) },
                                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black)
                                ) {
                                    Icon(Icons.Filled.Stop, null, tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Stop (0%)", color = FryPanColors.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onDeleteLocal(dl) },
                                    border = BorderStroke(1.dp, FryPanColors.BorderLight),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black)
                                ) {
                                    Icon(Icons.Outlined.Delete, null, tint = FryPanColors.Black, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Remove", color = FryPanColors.Black, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            item { HorizontalDivider(color = FryPanColors.BorderLight) }
        }

        // Hugging Face Search Results
        items(hfResults, key = { it.id }) { model ->
            val files = expandedFiles[model.id] ?: model.files
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FryPanColors.White,
                border = BorderStroke(1.2.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(model.id, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Text(
                        "${model.pipelineTag} · ${model.downloads} downloads · ${model.likes} likes",
                        fontSize = 11.sp,
                        color = FryPanColors.TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoBadge("Storage: ${model.estimatedStorageLabel}")
                        InfoBadge("RAM: ~${model.estimatedRamGb} GB")
                    }

                    if (files.isEmpty()) {
                        OutlinedButton(
                            onClick = {
                                onLoadFiles(model.id) { fetched ->
                                    expandedFiles[model.id] = fetched
                                }
                            },
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black)
                        ) {
                            Text("Load Downloadable Files", color = FryPanColors.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        files.take(4).forEach { file ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = FryPanColors.SurfaceAlt,
                                border = BorderStroke(1.dp, FryPanColors.BorderLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(file.filename, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                        Text("Size: ${file.sizeLabel} · Est. RAM: ${file.estimatedRamGb} GB", fontSize = 10.sp, color = FryPanColors.TextSecondary)
                                    }
                                    Button(
                                        onClick = { onStartDownload(model.id, file) },
                                        colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Outlined.CloudDownload, null, tint = FryPanColors.White, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Get", color = FryPanColors.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = FryPanColors.SurfaceMuted,
        border = BorderStroke(1.dp, FryPanColors.Black)
    ) {
        Text(
            text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun readRamInfo(context: Context): Pair<Double, Double> {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mem)
    val gb = 1024.0 * 1024.0 * 1024.0
    return (mem.availMem / gb) to (mem.totalMem / gb)
}

private fun readFreeStorageGb(): Double {
    val stat = StatFs(Environment.getDataDirectory().path)
    return (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
}
