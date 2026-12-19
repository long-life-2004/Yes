package com.frypan.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.frypan.app.data.model.FreepiModelInfo
import com.frypan.app.data.repository.FreepiDeviceCode
import com.frypan.app.data.repository.FreepiRepository
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun FreepiHubScreen(
    freepiToken: String,
    activeFreepiModel: String,
    pendingDeviceCode: FreepiDeviceCode?,
    isAuthBusy: Boolean,
    authStatus: String,
    onStartGithubDeviceLogin: () -> Unit,
    onCheckDeviceApproval: () -> Unit,
    onStartGuestTrial: () -> Unit,
    onSignOut: () -> Unit,
    onSelectModel: (FreepiModelInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var filterTier by remember { mutableStateOf("all") }

    val filtered = remember(search, filterTier) {
        FreepiRepository.CATALOG.filter { m ->
            val matchTier = filterTier == "all" || m.tier == filterTier
            val q = search.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                m.id.lowercase().contains(q) ||
                m.name.lowercase().contains(q) ||
                m.provider.lowercase().contains(q)
            matchTier && matchQuery
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Freepi AI Hub", fontSize = 22.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                    Text(
                        "Cloud AI models via freepi.ai (zero API key needed!)",
                        fontSize = 11.sp,
                        color = FryPanColors.TextSecondary
                    )
                }
                IconButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FreepiRepository.MODELS_PAGE_URL)))
                        }
                    }
                ) {
                    Icon(Icons.Outlined.OpenInNew, "Open freepi.ai/models", tint = FryPanColors.Black)
                }
            }
        }

        // Auth Card (GitHub Device Code / Guest Trial — no paid API key!)
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FryPanColors.SurfaceAlt,
                border = BorderStroke(1.5.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (freepiToken.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = FryPanColors.Black, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Connected to Freepi", fontSize = 13.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                                Text("Active model: $activeFreepiModel", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = FryPanColors.TextSecondary)
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                border = BorderStroke(1.dp, FryPanColors.Black),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black)
                            ) {
                                Text("Sign Out", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                            }
                        }
                    } else {
                        Text("Connect Free (Fixed Protocol)", fontSize = 13.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                        Text(
                            "Tap Guest Trial for quick no-signup access (when Freepi allows it) OR GitHub Login for Free Unlimited DeepSeek V4.1 Flash, Particle-1 & GLM 5.3 Flash. Freepi's server controls sign-in.",
                            fontSize = 11.sp,
                            color = FryPanColors.TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onStartGithubDeviceLogin,
                                enabled = !isAuthBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("GitHub Login", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.White)
                            }
                            OutlinedButton(
                                onClick = onStartGuestTrial,
                                enabled = !isAuthBusy,
                                border = BorderStroke(1.2.dp, FryPanColors.Black),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Guest Trial", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                            }
                        }
                    }

                    if (pendingDeviceCode != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = FryPanColors.White,
                            border = BorderStroke(1.5.dp, FryPanColors.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Enter this code on GitHub:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                                Text(
                                    pendingDeviceCode.userCode,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    color = FryPanColors.Black
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("code", pendingDeviceCode.userCode))
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pendingDeviceCode.verificationUri)))
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Copy & Open GitHub", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.White)
                                    }
                                    OutlinedButton(
                                        onClick = onCheckDeviceApproval,
                                        border = BorderStroke(1.2.dp, FryPanColors.Black),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black)
                                    ) {
                                        Text("Verify", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                                    }
                                }
                            }
                        }
                    }

                    if (isAuthBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = FryPanColors.Black, trackColor = FryPanColors.BorderLight)
                    }
                    if (authStatus.isNotBlank()) {
                        Text(authStatus, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                    }
                }
            }
        }

        // CLI Install Reference
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = FryPanColors.Black,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("CLI (Termux / Desktop — pre-bundled in backend/)", fontSize = 10.sp, color = FryPanColors.SurfaceMuted)
                        Text(
                            "npx -y free-pi-cli@latest --model $activeFreepiModel",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = FryPanColors.White
                        )
                    }
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("freepi-cmd", "npx -y free-pi-cli@latest --model $activeFreepiModel"))
                        }
                    ) {
                        Icon(Icons.Outlined.ContentCopy, "Copy CLI command", tint = FryPanColors.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Transparent model availability note
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = FryPanColors.SurfaceAlt,
                border = BorderStroke(1.dp, FryPanColors.BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Note: Freepi hosts cloud models (no weight download needed). DeepSeek V4.1 Flash, Particle-1 & GLM 5.3 Flash are Free Unlimited; GPT-6.3 Astra & Defense models require Freepi credits. Claude Fable 5.2 is not currently offered on freepi.ai/models.",
                    fontSize = 11.sp,
                    color = FryPanColors.TextSecondary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Search & Filter chips
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search GPT-6.3 Astra, DeepSeek V4.1, Uncensored...", fontSize = 12.sp, color = FryPanColors.TextMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = FryPanColors.Black,
                    unfocusedTextColor = FryPanColors.Black,
                    focusedBorderColor = FryPanColors.Black,
                    unfocusedBorderColor = FryPanColors.BorderLight,
                    cursorColor = FryPanColors.Black
                )
            )
            Spacer(Modifier.size(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "all" to "All (${FreepiRepository.CATALOG.size})",
                    "free_unlimited" to "Free ∞",
                    "free_daily" to "Free Daily",
                    "credits" to "Credits",
                    "defense" to "Defense / Uncensored"
                ).forEach { (id, label) ->
                    val active = filterTier == id
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (active) FryPanColors.Black else FryPanColors.White,
                        border = BorderStroke(1.2.dp, FryPanColors.Black),
                        modifier = Modifier.clickable { filterTier = id }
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
            }
        }

        items(filtered, key = { it.id }) { m ->
            val isSelected = activeFreepiModel == m.id
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) FryPanColors.SurfaceAlt else FryPanColors.White,
                border = BorderStroke(if (isSelected) 2.dp else 1.2.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(m.name, fontSize = 14.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                        Text(
                            "${m.provider} · ${m.multiplier} · ${m.contextLabel}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = FryPanColors.TextSecondary
                        )
                        Text(
                            "/model ${m.id}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = FryPanColors.TextMuted
                        )
                    }
                    Button(
                        onClick = { onSelectModel(m) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) FryPanColors.White else FryPanColors.Black,
                            contentColor = if (isSelected) FryPanColors.Black else FryPanColors.White
                        ),
                        border = BorderStroke(1.2.dp, FryPanColors.Black),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (isSelected) "Active" else "Use",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) FryPanColors.Black else FryPanColors.White
                        )
                    }
                }
            }
        }
    }
}
