package com.frypan.app.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun BottomComposer(
    text: String,
    onTextChange: (String) -> Unit,
    placeholder: String,
    researchEnabled: Boolean,
    attachedImageUri: Uri?,
    busy: Boolean,
    onToggleResearch: () -> Unit,
    onMicClick: () -> Unit,
    onPickImageClick: () -> Unit,
    onClearImage: () -> Unit,
    onSend: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FryPanColors.White)
            .navigationBarsPadding()
            .imePadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = FryPanColors.Black)

        if (attachedImageUri != null) {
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
                    color = FryPanColors.SurfaceAlt
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = null,
                            tint = FryPanColors.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Reference image attached",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = FryPanColors.Black
                        )
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove image",
                            tint = FryPanColors.Black,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable(onClick = onClearImage)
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
                                    color = FryPanColors.TextMuted,
                                    fontSize = 14.sp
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Upload Reference Image Icon
                            Surface(
                                shape = CircleShape,
                                color = FryPanColors.White,
                                border = BorderStroke(1.dp, FryPanColors.BorderLight),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clickable(onClick = onPickImageClick)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = "Upload reference image",
                                    tint = FryPanColors.Black,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }

                            // Microphone Icon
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

                        // Send Icon
                        Surface(
                            shape = CircleShape,
                            color = if (text.isNotBlank() && !busy) FryPanColors.Black else FryPanColors.SurfaceMuted,
                            border = BorderStroke(1.5.dp, FryPanColors.Black),
                            modifier = Modifier.size(40.dp)
                        ) {
                            IconButton(
                                onClick = onSend,
                                enabled = text.isNotBlank() && !busy
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send prompt",
                                    tint = if (text.isNotBlank() && !busy) FryPanColors.White else FryPanColors.Black,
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
