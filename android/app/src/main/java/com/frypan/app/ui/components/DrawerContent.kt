package com.frypan.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.R
import com.frypan.app.data.model.AppScreen
import com.frypan.app.data.model.BuildType
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun FryPanDrawerContent(
    currentScreen: AppScreen,
    currentBuildType: BuildType,
    projectCount: Int,
    downloadCount: Int,
    onSelectAppBuilder: () -> Unit,
    onSelectGameBuilder: () -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    ModalDrawerSheet(
        modifier = Modifier.width(292.dp),
        drawerContainerColor = FryPanColors.White,
        drawerContentColor = FryPanColors.Black
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .background(FryPanColors.White)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FryPanColors.White,
                    border = BorderStroke(1.5.dp, FryPanColors.Black)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_fry_pan_mark),
                        contentDescription = "Fry Pan Logo",
                        modifier = Modifier
                            .size(46.dp)
                            .padding(4.dp)
                    )
                }
                Column {
                    Text("Fry Pan", fontSize = 22.sp, fontWeight = FontWeight.Black, color = FryPanColors.Black)
                    Text("AI App & Game Builder", fontSize = 11.sp, color = FryPanColors.TextSecondary)
                }
            }

            HorizontalDivider(thickness = 1.dp, color = FryPanColors.Black, modifier = Modifier.padding(vertical = 4.dp))

            Text("BUILDERS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextMuted)
            DrawerItem("Application Builder", Icons.Outlined.Build, currentScreen == AppScreen.BUILDER && currentBuildType == BuildType.APPLICATION, onSelectAppBuilder)
            DrawerItem("Game Builder", Icons.Outlined.SportsEsports, currentScreen == AppScreen.BUILDER && currentBuildType == BuildType.GAME, onSelectGameBuilder)

            HorizontalDivider(thickness = 1.dp, color = FryPanColors.BorderLight, modifier = Modifier.padding(vertical = 4.dp))

            Text("WORKSPACE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FryPanColors.TextMuted)
            DrawerItem("Coding AI Playground", Icons.Outlined.Code, currentScreen == AppScreen.PLAYGROUND) { onNavigate(AppScreen.PLAYGROUND) }
            DrawerItem("AI Chat", Icons.Outlined.ChatBubbleOutline, currentScreen == AppScreen.CHAT) { onNavigate(AppScreen.CHAT) }
            DrawerItem("Projects ($projectCount)", Icons.Outlined.FolderOpen, currentScreen == AppScreen.PROJECTS) { onNavigate(AppScreen.PROJECTS) }
            DrawerItem("Freepi AI Hub (Free)", Icons.Outlined.CloudDownload, currentScreen == AppScreen.FREEPI) { onNavigate(AppScreen.FREEPI) }
            DrawerItem("GitHub Plugin (.APK)", Icons.Outlined.Build, currentScreen == AppScreen.GITHUB_PLUGIN) { onNavigate(AppScreen.GITHUB_PLUGIN) }
            DrawerItem("HF Model Hub ($downloadCount)", Icons.Outlined.CloudDownload, currentScreen == AppScreen.DOWNLOADS) { onNavigate(AppScreen.DOWNLOADS) }

            HorizontalDivider(thickness = 1.dp, color = FryPanColors.BorderLight, modifier = Modifier.padding(vertical = 4.dp))

            DrawerItem("Settings & API Keys", Icons.Outlined.Settings, currentScreen == AppScreen.SETTINGS) { onNavigate(AppScreen.SETTINGS) }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Bottom) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FryPanColors.SurfaceAlt,
                    border = BorderStroke(1.dp, FryPanColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Fry Pan v1.7.0", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                        Text("Live Torch/Perms · Terminal · Solid Logo", fontSize = 11.sp, color = FryPanColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) FryPanColors.Black else FryPanColors.White,
        border = if (selected) BorderStroke(1.5.dp, FryPanColors.Black) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) FryPanColors.White else FryPanColors.Black,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) FryPanColors.White else FryPanColors.Black
            )
        }
    }
}
