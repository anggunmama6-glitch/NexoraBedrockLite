package com.nexora.bedrocklite.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexora.bedrocklite.DiagFeedback
import com.nexora.bedrocklite.DiagnosticsViewModel
import com.nexora.bedrocklite.diagnostics.LogCategory
import com.nexora.bedrocklite.diagnostics.LogLevel
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(vm: DiagnosticsViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    // Penyegaran ringan hanya saat halaman ini terlihat.
    LaunchedEffect(Unit) {
        while (true) {
            vm.refresh()
            delay(2_000)
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.exportTo(uri)
    }

    Text("Diagnostik", color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    state.feedback?.let {
        FeedbackBanner(
            when (it) {
                DiagFeedback.EXPORTED -> "Log diekspor."
                DiagFeedback.EXPORT_FAILED -> "Gagal mengekspor log."
                DiagFeedback.CLEARED -> "Riwayat log dihapus."
            },
            it == DiagFeedback.EXPORT_FAILED, vm::dismissFeedback,
        )
    }

    NeonCard("Filter") {
        Text("Tingkat minimum", color = TextDim, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LogLevel.entries.forEach { l ->
                FilterChip(selected = state.filter.minLevel == l, onClick = { vm.setMinLevel(l) }, label = { Text(l.name, fontSize = 10.sp) })
            }
        }
        Text("Kategori (kosong = semua)", color = TextDim, fontSize = 12.sp)
        LogCategory.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { c ->
                    FilterChip(selected = c in state.filter.categories, onClick = { vm.toggleCategory(c) }, label = { Text(c.name, fontSize = 10.sp) })
                }
            }
        }
        OutlinedTextField(
            value = state.filter.textContains.orEmpty(), onValueChange = vm::setText,
            label = { Text("Cari teks") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { exportLauncher.launch("nexora-log.txt") }, enabled = state.entries.isNotEmpty()) { Text("Ekspor") }
            OutlinedButton(onClick = { confirmClear = true }) { Text("Hapus riwayat", color = BadRed) }
        }
        Text("Log berisi peristiwa aplikasi saja. Path berkas, URI, email, dan token disamarkan sebelum dicatat.", color = TextDim, fontSize = 11.sp)
        if (state.sinkFailures > 0) Text("Penyimpanan log gagal ${state.sinkFailures}x; riwayat hanya di memori.", color = WarnAmber, fontSize = 12.sp)
    }

    NeonCard("Riwayat (${state.entries.size})") {
        if (state.entries.isEmpty()) {
            Text("Tidak ada entri yang cocok dengan filter.", color = TextDim, fontSize = 13.sp)
        } else {
            val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            state.entries.take(200).forEach { e ->
                val color = when (e.level) {
                    LogLevel.ERROR -> BadRed
                    LogLevel.WARN -> WarnAmber
                    LogLevel.INFO -> Color.Unspecified
                    LogLevel.DEBUG -> TextDim
                }
                Text("${fmt.format(Date(e.timeMillis))} ${e.level.name.first()} ${e.category.name}\n${e.message}", color = color, fontSize = 12.sp)
            }
            if (state.entries.size > 200) Text("Menampilkan 200 entri terbaru; ekspor untuk semuanya.", color = TextDim, fontSize = 11.sp)
        }
    }

    if (confirmClear) {
        ConfirmDialog("Hapus riwayat log?", "Semua riwayat diagnostik di memori dan penyimpanan akan dihapus permanen.", "Hapus",
            onConfirm = { confirmClear = false; vm.clear() }, onDismiss = { confirmClear = false })
    }
}
