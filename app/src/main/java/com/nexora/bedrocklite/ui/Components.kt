package com.nexora.bedrocklite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import com.nexora.bedrocklite.device.Measured
import com.nexora.bedrocklite.ui.theme.CardSurface
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.NeonPurple
import com.nexora.bedrocklite.ui.theme.TextDim

@Composable
fun NeonCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, Brush.linearGradient(listOf(NeonCyan.copy(alpha = 0.6f), NeonPurple.copy(alpha = 0.6f)))),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = NeonCyan, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            content()
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, dimReason: String? = null) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextDim, style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
        }
        if (dimReason != null) Text(dimReason, color = TextDim, fontSize = 11.sp)
    }
}

@Composable
fun <T> MeasuredRow(label: String, measured: Measured<T>, format: (T) -> String = { it.toString() }) {
    when (measured) {
        is Measured.Value -> InfoRow(label, format(measured.value))
        is Measured.Unavailable -> InfoRow(label, "Tidak tersedia", measured.reason)
    }
}
