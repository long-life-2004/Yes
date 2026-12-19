package com.frypan.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.data.model.GeneratedProject
import com.frypan.app.ui.components.SvgPreviewBox
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun ProjectsScreen(
    projects: List<GeneratedProject>,
    onOpenProject: (GeneratedProject) -> Unit,
    onExportZip: (GeneratedProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding()
    ) {
        Text(
            "Saved Projects (${projects.size})",
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        if (projects.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No generated projects yet. Build an App or Game first!", color = FryPanColors.TextSecondary, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(projects, key = { it.id }) { proj ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = FryPanColors.White,
                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProject(proj) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SvgPreviewBox(svg = proj.svgIcon, size = 56.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.name, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                Text(
                                    "${proj.buildType.label} · ${proj.targetDevice.label} · ${proj.files.size} files",
                                    fontSize = 11.sp,
                                    color = FryPanColors.TextSecondary
                                )
                                Text(
                                    "Storage: ${proj.storageMode.uppercase()}${proj.cloudProvider?.let { " ($it)" } ?: ""}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FryPanColors.TextMuted
                                )
                            }
                            IconButton(onClick = { onExportZip(proj) }) {
                                Icon(Icons.Outlined.Download, "Download ZIP", tint = FryPanColors.Black)
                            }
                            IconButton(onClick = { onDeleteProject(proj.id) }) {
                                Icon(Icons.Outlined.Delete, "Delete", tint = FryPanColors.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
