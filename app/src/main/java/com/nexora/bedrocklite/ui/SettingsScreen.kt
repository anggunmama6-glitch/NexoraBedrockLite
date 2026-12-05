package com.nexora.bedrocklite.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexora.bedrocklite.SettingsViewModel
import com.nexora.bedrocklite.diagnostics.LogLevel
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber

@Composable
fun SettingsScreen(vm: SettingsViewModel = viewModel()) {
    val settings by vm.state.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.setThermalNotifications(true)
            message = "Izin notifikasi diberikan." to false
        } else {
            message = "Izin notifikasi ditolak, jadi notifikasi termal tetap mati. Kamu bisa mengizinkannya di pengaturan sistem." to true
        }
    }

    Text("Pengaturan", color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    message?.let { (text, error) -> FeedbackBanner(text, error) { message = null } }

    NeonCard("Notifikasi termal") {
        SettingSwitch("Peringatan saat perangkat panas", settings.thermalNotifications) { wantOn ->
            if (!wantOn) {
                vm.setThermalNotifications(false)
            } else if (vm.hasNotificationPermission()) {
                vm.setThermalNotifications(true)
            } else if (Build.VERSION.SDK_INT >= 33) {
                // Penjelasan izin: notifikasi hanya dipakai untuk peringatan suhu; tanpa izin fitur ini tidak aktif.
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                message = "Notifikasi dinonaktifkan di pengaturan sistem untuk Nexora." to true
            }
        }
        SettingSwitch("Beri tahu saat suhu kembali normal", settings.thermalRecoveryNotifications, enabled = settings.thermalNotifications) {
            vm.setRecoveryNotifications(it)
        }
        Text(
            "Notifikasi hanya muncul saat Nexora sedang berjalan; tidak ada service latar. Satu notifikasi per tingkat tiap 10 menit. " +
                "Nexora memakai status termal resmi Android dan tidak menampilkan suhu derajat karena Android tidak memberikannya.",
            color = TextDim, fontSize = 11.sp,
        )
        OutlinedButton(onClick = {
            val ok = vm.sendTestNotification()
            message = (if (ok) "Notifikasi uji dikirim." else "Notifikasi tidak bisa ditampilkan (izin atau pengaturan sistem).") to !ok
        }) { Text("Kirim notifikasi uji") }
    }

    NeonCard("Log diagnostik") {
        Text("Tingkat log minimum yang dicatat", color = TextDim, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LogLevel.entries.forEach { l ->
                FilterChip(selected = settings.minLogLevel == l, onClick = { vm.setLogLevel(l) }, label = { Text(l.name, fontSize = 10.sp) })
            }
        }
        if (settings.minLogLevel == LogLevel.DEBUG) {
            Text("DEBUG mencatat lebih banyak entri dan sedikit menambah pemakaian penyimpanan.", color = WarnAmber, fontSize = 11.sp)
        }
    }

    NeonCard("Data & izin") {
        InfoRow("Folder resource pack", if (settings.resourceTreeUri != null) "Dipilih" else "Belum dipilih")
        InfoRow("Konfirmasi Vibrant manual", settings.vibrantConfirmedVersion ?: "Tidak ada")
        Text("Folder dan konfirmasi diatur dari halaman Sumber Daya dan Kompatibilitas.", color = TextDim, fontSize = 11.sp)
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = if (enabled) androidx.compose.ui.graphics.Color.Unspecified else TextDim)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
