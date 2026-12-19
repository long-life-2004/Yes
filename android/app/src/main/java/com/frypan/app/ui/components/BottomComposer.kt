package com.frypan.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.data.model.AttachedFile
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun BottomComposer(
    text: String,
    onTextChange: (String) -> Unit,
    placeholder: String,
    researchEnabled: Boolean,
    attachedFile: AttachedFile?,
    busy: Boolean,
    onToggleResearch: () -> Unit,
    onMicClick: () -> Unit,
    onPickImageClick: () -> Unit,
    onPickAnyFileClick: () -> Unit,
    onClearAttachment: () -> Unit,
    onSend: () -> Unit
) {
    var showUploadMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FryPanColors.White)
            .navigationBarsPadding()
            .imePadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = FryPanColors.Black)

        if (attachedFile != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, FryPanColors.Black),
                    color = FryPanColors.SurfaceAlt,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (attachedFile.kind == "image") Icons.Outlined.Image else Icons.Filled.AttachFile,
                            contentDescription = null,
                            tint = FryPanColors.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = attachedFile.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = FryPanColors.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = attachedFile.summary,
                                fontSize = 10.sp,
                                color = FryPanColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove file",
                            tint = FryPanColors.Black,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable(onClick = onClearAttachment)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = FryPanColors.White,
                border = BorderStroke(1.5.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = TextStyle(
                            color = FryPanColors.Black,
                            fontSize = 15.sp,
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(FryPanColors.Black),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        decorationBox = { inner ->
                            if (text.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    color = androidx.compose.ui.graphics.Color(0xFF4A4A4A),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal
                                )
                            }
                            inner()
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // LEFT GROUP: Upload (Gallery + File Manager) & Internet Research toggle icon
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Surface(
                                    shape = CircleShape,
                                    color = FryPanColors.White,
                                    border = BorderStroke(1.dp, FryPanColors.BorderLight),
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable { showUploadMenu = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AttachFile,
                                        contentDescription = "Upload from Gallery or File Manager",
                                        tint = FryPanColors.Black,
                                        modifier = Modifier.padding(9.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showUploadMenu,
                                    onDismissRequest = { showUploadMenu = false },
                                    modifier = Modifier.background(FryPanColors.White)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Gallery / Photo",
                                                color = FryPanColors.Black,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Image, null, tint = FryPanColors.Black)
                                        },
                                        onClick = {
                                            showUploadMenu = false
                                            onPickImageClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "File Manager (ZIP, APK, Code, Any)",
                                                color = FryPanColors.Black,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.FolderOpen, null, tint = FryPanColors.Black)
                                        },
                                        onClick = {
                                            showUploadMenu = false
                                            onPickAnyFileClick()
                                        }
                                    )
                                }
                            }

                            // Internet Research Toggle Button (Just Icon — ON/OFF)
                            Surface(
                                shape = CircleShape,
                                color = if (researchEnabled) FryPanColors.Black else FryPanColors.White,
                                border = BorderStroke(1.5.dp, FryPanColors.Black),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clickable(onClick = onToggleResearch)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = if (researchEnabled) "Internet research ON" else "Internet research OFF",
                                    tint = if (researchEnabled) FryPanColors.White else FryPanColors.Black,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }
                        }

                        // RIGHT GROUP: Microphone (just left of Send) + Send Button (far right)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = FryPanColors.White,
                                border = BorderStroke(1.dp, FryPanColors.BorderLight),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clickable(onClick = onMicClick)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = "Voice input",
                                    tint = FryPanColors.Black,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }

                            val canSend = (text.isNotBlank() || attachedFile != null) && !busy
                            Surface(
                                shape = CircleShape,
                                color = if (canSend) FryPanColors.Black else FryPanColors.SurfaceMuted,
                                border = BorderStroke(1.5.dp, FryPanColors.Black),
                                modifier = Modifier.size(40.dp)
                            ) {
                                IconButton(
                                    onClick = onSend,
                                    enabled = canSend
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send prompt",
                                        tint = if (canSend) FryPanColors.White else FryPanColors.Black,
                                        modifier = Modifier.size(19.dp)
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
