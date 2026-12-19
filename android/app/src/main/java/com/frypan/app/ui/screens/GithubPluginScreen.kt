package com.frypan.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.frypan.app.data.model.GithubRepoInfo
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun GithubPluginScreen(
    githubToken: String,
    connectedRepo: String,
    autoBuildApk: Boolean,
    repos: List<GithubRepoInfo>,
    isBusy: Boolean,
    statusMessage: String,
    latestApkUrl: String?,
    onSaveTokenAndLoadRepos: (String) -> Unit,
    onSelectRepo: (GithubRepoInfo) -> Unit,
    onPullRepo: (GithubRepoInfo) -> Unit,
    onCreateRepo: (String, Boolean) -> Unit,
    onToggleAutoApk: (Boolean) -> Unit,
    onRefreshLatestApk: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tokenDraft by remember(githubToken) { mutableStateOf(githubToken) }
    var newRepoName by remember { mutableStateOf("") }
    var newRepoPrivate by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FryPanColors.White)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("GitHub Plugin", fontSize = 22.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
            Text(
                "Connect ANY repository to get a real direct .APK download link every time you build or upgrade an app.",
                fontSize = 12.sp,
                color = FryPanColors.TextSecondary
            )
        }

        // Token & Repo Loader
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FryPanColors.SurfaceAlt,
                border = BorderStroke(1.5.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tokenDraft,
                        onValueChange = { tokenDraft = it },
                        label = { Text("GitHub Personal Access Token (repo + workflow)", fontSize = 11.sp, color = FryPanColors.Black) },
                        placeholder = { Text("ghp_...", fontSize = 11.sp, color = FryPanColors.TextMuted) },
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveTokenAndLoadRepos(tokenDraft.trim()) },
                            enabled = !isBusy && tokenDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FryPanColors.Black,
                                contentColor = FryPanColors.White,
                                disabledContainerColor = FryPanColors.SurfaceMuted,
                                disabledContentColor = FryPanColors.TextMuted
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "Connect Repos",
                                fontWeight = FontWeight.Bold,
                                color = if (!isBusy && tokenDraft.isNotBlank()) FryPanColors.White else FryPanColors.TextMuted
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://github.com/settings/tokens/new?scopes=repo,workflow&description=FryPan")
                                        )
                                    )
                                }
                            },
                            border = BorderStroke(1.2.dp, FryPanColors.Black),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black)
                        ) {
                            Text("1-Tap Token", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                        }
                    }

                    if (connectedRepo.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = FryPanColors.Black, modifier = Modifier.size(18.dp))
                            Text(
                                "Connected: $connectedRepo",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                color = FryPanColors.Black,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-build .APK on every build", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                            Text("Pushes Gradle project & creates direct Release APK link", fontSize = 10.sp, color = FryPanColors.TextMuted)
                        }
                        Switch(
                            checked = autoBuildApk,
                            onCheckedChange = onToggleAutoApk,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FryPanColors.White,
                                checkedTrackColor = FryPanColors.Black,
                                uncheckedThumbColor = FryPanColors.Black,
                                uncheckedTrackColor = FryPanColors.White
                            )
                        )
                    }

                    if (isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = FryPanColors.Black, trackColor = FryPanColors.BorderLight)
                    }
                    if (statusMessage.isNotBlank()) {
                        Text(statusMessage, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                    }
                }
            }
        }

        // Latest Direct APK Link
        if (!latestApkUrl.isNullOrBlank()) {
            item {
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestApkUrl)))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Download, null, tint = FryPanColors.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Download Latest Real .APK", fontWeight = FontWeight.Black, color = FryPanColors.White)
                }
            }
        } else if (connectedRepo.isNotBlank()) {
            item {
                OutlinedButton(
                    onClick = onRefreshLatestApk,
                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = FryPanColors.White, contentColor = FryPanColors.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Check Latest Release .APK Link", fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                }
            }
        }

        // Create New Repository right from Fry Pan
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FryPanColors.White,
                border = BorderStroke(1.2.dp, FryPanColors.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Or Create a Brand-New Repo", fontSize = 13.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newRepoName,
                            onValueChange = { newRepoName = it },
                            placeholder = { Text("my-frypan-app", fontSize = 12.sp, color = FryPanColors.TextMuted) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = FryPanColors.Black,
                                unfocusedTextColor = FryPanColors.Black,
                                focusedBorderColor = FryPanColors.Black,
                                unfocusedBorderColor = FryPanColors.BorderLight,
                                cursorColor = FryPanColors.Black
                            )
                        )
                        Button(
                            onClick = {
                                if (newRepoName.isNotBlank()) {
                                    onCreateRepo(newRepoName.trim(), newRepoPrivate)
                                    newRepoName = ""
                                }
                            },
                            enabled = !isBusy && githubToken.isNotBlank() && newRepoName.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = FryPanColors.Black, contentColor = FryPanColors.White)
                        ) {
                            Icon(Icons.Outlined.Add, null, tint = FryPanColors.White, modifier = Modifier.size(16.dp))
                            Text("Create", color = FryPanColors.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Public repo (recommended for free APK links)", fontSize = 10.sp, color = FryPanColors.TextMuted, modifier = Modifier.weight(1f))
                        Switch(
                            checked = newRepoPrivate,
                            onCheckedChange = { newRepoPrivate = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = FryPanColors.White,
                                checkedTrackColor = FryPanColors.Black,
                                uncheckedThumbColor = FryPanColors.Black,
                                uncheckedTrackColor = FryPanColors.White
                            )
                        )
                        Text("Private", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                    }
                }
            }
        }

        // User Repository List
        if (repos.isNotEmpty()) {
            item {
                Text("YOUR REPOSITORIES (${repos.size})", fontSize = 11.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
            }
            items(repos, key = { it.fullName }) { repo ->
                val isSelected = connectedRepo.equals(repo.fullName, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) FryPanColors.Black else FryPanColors.White,
                    border = BorderStroke(1.2.dp, FryPanColors.Black),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectRepo(repo) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Folder,
                            null,
                            tint = if (isSelected) FryPanColors.White else FryPanColors.Black,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                repo.fullName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) FryPanColors.White else FryPanColors.Black
                            )
                            Text(
                                "${if (repo.isPrivate) "Private" else "Public"} · branch: ${repo.defaultBranch}",
                                fontSize = 10.sp,
                                color = if (isSelected) FryPanColors.SurfaceMuted else FryPanColors.TextMuted
                            )
                        }
                        if (isSelected) {
                            Text("ACTIVE", fontSize = 10.sp, fontWeight = FontWeight.Black, color = FryPanColors.White)
                        }
                        OutlinedButton(
                            onClick = { onPullRepo(repo) },
                            enabled = !isBusy,
                            border = BorderStroke(1.dp, if (isSelected) FryPanColors.White else FryPanColors.Black),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "Pull",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) FryPanColors.White else FryPanColors.Black
                            )
                        }
                    }
                }
            }
        }
    }
}
