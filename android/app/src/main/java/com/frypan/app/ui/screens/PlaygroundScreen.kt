package com.frypan.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.ui.components.HtmlLiveWebView
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun PlaygroundScreen(
    code: String,
    language: String,
    isBusy: Boolean,
    onCodeChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf("split") } // "code", "preview"
    val langs = listOf("HTML / CSS / JS", "Kotlin", "Java", "Swift", "Dart / Flutter", "GDScript", "C#", "C++", "Python", "TypeScript")
    val isWebPreviewable = language.startsWith("HTML", ignoreCase = true) || code.contains("<html", ignoreCase = true) || code.contains("<!doctype", ignoreCase = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Coding AI Playground", fontSize = 18.sp, fontWeight = FontWeight.Black)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TogglePill("Code", mode == "code") { mode = "code" }
                TogglePill("Preview", mode == "preview") { mode = "preview" }
                TogglePill("Split", mode == "split") { mode = "split" }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            langs.forEach { l ->
                TogglePill(l, language == l) { onLanguageChange(l) }
            }
        }

        if (isBusy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = FryPanColors.Black,
                trackColor = FryPanColors.BorderLight
            )
        }

        if (mode == "code" || mode == "split") {
            OutlinedTextField(
                value = code,
                onValueChange = onCodeChange,
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = FryPanColors.Black),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FryPanColors.Black,
                    unfocusedBorderColor = FryPanColors.Black,
                    cursorColor = FryPanColors.Black,
                    focusedContainerColor = FryPanColors.SurfaceAlt,
                    unfocusedContainerColor = FryPanColors.SurfaceAlt
                )
            )
        }

        if (mode == "preview" || mode == "split") {
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, FryPanColors.Black),
                color = FryPanColors.SurfaceAlt,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (isWebPreviewable) {
                    HtmlLiveWebView(html = code, modifier = Modifier.fillMaxSize())
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "$language Preview",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = FryPanColors.Black
                        )
                        Text(
                            "Live WebView preview runs HTML / CSS / JS code. For $language, edit & test your logic here or open App/Game Builder to generate a full runnable project.",
                            fontSize = 12.sp,
                            color = FryPanColors.TextSecondary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = if (active) FryPanColors.Black else FryPanColors.White,
        border = BorderStroke(1.2.dp, FryPanColors.Black),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) FryPanColors.White else FryPanColors.Black,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
