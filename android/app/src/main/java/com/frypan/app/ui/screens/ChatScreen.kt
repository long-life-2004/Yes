package com.frypan.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frypan.app.data.model.ChatMessage
import com.frypan.app.ui.components.HtmlLiveWebView
import com.frypan.app.ui.components.SvgPreviewBox
import com.frypan.app.ui.theme.FryPanColors

private data class ChatPreviewArtifacts(
    val htmlSnippet: String?,
    val svgSnippet: String?
)

private fun extractChatPreviews(content: String): ChatPreviewArtifacts {
    val htmlFence = Regex("```html\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(content)?.groupValues?.get(1)?.trim()
    val rawHtml = if (htmlFence == null && (content.contains("<!doctype html", true) || content.contains("<html", true))) {
        val s = content.indexOf("<!doctype html", ignoreCase = true).takeIf { it >= 0 }
            ?: content.indexOf("<html", ignoreCase = true)
        val e = content.lastIndexOf("</html>", ignoreCase = true)
        if (s >= 0 && e > s) content.substring(s, e + 7).trim() else null
    } else null
    val html = htmlFence ?: rawHtml

    val svgFence = Regex("```(?:svg|xml)\\s*([\\s\\S]*?<svg[\\s\\S]*?</svg>[\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        .find(content)?.groupValues?.get(1)?.trim()
    val rawSvg = if (svgFence == null && content.contains("<svg", true) && content.contains("</svg>", true)) {
        val s = content.indexOf("<svg", ignoreCase = true)
        val e = content.lastIndexOf("</svg>", ignoreCase = true)
        if (s >= 0 && e > s) content.substring(s, e + 6).trim() else null
    } else null
    val svg = svgFence ?: rawSvg

    return ChatPreviewArtifacts(htmlSnippet = html, svgSnippet = svg)
}

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    isBusy: Boolean,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var fullScreenHtml by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding()
    ) {
        if (messages.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("AI Chat (${messages.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextSecondary)
                TextButton(onClick = onClearChat) {
                    Text("Clear", fontSize = 12.sp, color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (isBusy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = FryPanColors.Black,
                trackColor = FryPanColors.BorderLight
            )
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ask Fry Pan anything", fontSize = 22.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                    Text(
                        "Live HTML & SVG preview built directly into chat! Toggle the globe icon below for live web research.",
                        fontSize = 13.sp,
                        color = FryPanColors.TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isUser = msg.role == "user"
                    val artifacts = remember(msg.id, msg.content) {
                        if (!isUser) extractChatPreviews(msg.content) else ChatPreviewArtifacts(null, null)
                    }
                    var showInlineHtml by remember(msg.id) { mutableStateOf(false) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isUser) FryPanColors.Black else FryPanColors.SurfaceAlt,
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            modifier = Modifier.fillMaxWidth(0.92f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isUser && msg.modelUsed.isNotBlank()) {
                                    Text(
                                        msg.modelUsed,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = FryPanColors.TextMuted
                                    )
                                }
                                Text(
                                    msg.content,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = if (isUser) FryPanColors.White else FryPanColors.Black
                                )

                                // Inline 1:1 SVG Live Preview right inside AI Chat!
                                if (!artifacts.svgSnippet.isNullOrBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        SvgPreviewBox(svg = artifacts.svgSnippet, size = 92.dp, fallbackLabel = "SV")
                                        Text(
                                            "Live 1:1 SVG Preview",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = FryPanColors.Black
                                        )
                                    }
                                }

                                // Inline HTML Live Preview + Full Screen right inside AI Chat!
                                if (!artifacts.htmlSnippet.isNullOrBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { showInlineHtml = !showInlineHtml },
                                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.PlayArrow, null, tint = FryPanColors.Black, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(
                                                if (showInlineHtml) "Hide Preview" else "Live HTML Preview",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = FryPanColors.Black
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { fullScreenHtml = artifacts.htmlSnippet },
                                            border = BorderStroke(1.2.dp, FryPanColors.Black)
                                        ) {
                                            Icon(Icons.Outlined.Fullscreen, null, tint = FryPanColors.Black, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Full", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                                        }
                                    }
                                    if (showInlineHtml) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.5.dp, FryPanColors.Black),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(340.dp)
                                        ) {
                                            HtmlLiveWebView(html = artifacts.htmlSnippet, modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                }

                                if (!msg.attachedFileName.isNullOrBlank()) {
                                    Text(
                                        "Attached: ${msg.attachedFileName}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isUser) FryPanColors.SurfaceMuted else FryPanColors.TextSecondary
                                    )
                                }
                                if (msg.researchResults.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        msg.researchResults.take(8).forEach { res ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = FryPanColors.White,
                                                border = BorderStroke(1.dp, FryPanColors.Black),
                                                modifier = Modifier.clickable {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.url)))
                                                    }
                                                }
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    Text(res.site, fontSize = 10.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                                                    Text(res.title.take(24), fontSize = 10.sp, color = FryPanColors.TextSecondary)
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
        }
    }

    fullScreenHtml?.let { html ->
        Dialog(
            onDismissRequest = { fullScreenHtml = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FryPanColors.White)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FryPanColors.Black)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Live HTML Preview", color = FryPanColors.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    IconButton(onClick = { fullScreenHtml = null }) {
                        Icon(Icons.Outlined.Close, "Close", tint = FryPanColors.White)
                    }
                }
                HtmlLiveWebView(html = html, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
