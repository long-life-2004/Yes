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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.data.model.ChatMessage
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    isBusy: Boolean,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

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
                    Text("Ask Fry Pan anything", fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text(
                        "Toggle the globe icon below to run live research across Wikipedia, GitHub, Reddit, Stack Overflow, ResearchGate, IMDb, NVD Security & OWASP.",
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isUser) FryPanColors.Black else FryPanColors.SurfaceAlt,
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            modifier = Modifier.fillMaxWidth(0.9f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                                    Text(res.site, fontSize = 10.sp, fontWeight = FontWeight.Black)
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
}
