package com.frypan.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frypan.app.data.model.PendingBuildRequest
import com.frypan.app.ui.theme.FryPanColors

@Composable
fun CloudDecisionDialog(
    pending: PendingBuildRequest,
    onChoose: (String) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = FryPanColors.White,
        titleContentColor = FryPanColors.Black,
        textContentColor = FryPanColors.Black,
        title = {
            Text("Cloud Database / Hosting Detected", fontWeight = FontWeight.Black, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Before finishing this project, Fry Pan detected that your request may need cloud storage or hosting:",
                    fontSize = 13.sp,
                    color = FryPanColors.Black
                )
                pending.analysis.reasons.forEach { reason ->
                    Text("• $reason", fontSize = 12.sp, color = FryPanColors.TextSecondary)
                }
                Text(
                    "Choose how to finish your project:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
                pending.analysis.options.forEach { opt ->
                    val isLocal = opt.id == "local"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isLocal) FryPanColors.SurfaceAlt else FryPanColors.White,
                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChoose(opt.id) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(opt.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FryPanColors.Black)
                            Text(opt.description, fontSize = 11.sp, color = FryPanColors.TextSecondary)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Row {
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = FryPanColors.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}
