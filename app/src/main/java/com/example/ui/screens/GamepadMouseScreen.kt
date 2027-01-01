package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gamepad.GamepadMouseService
import com.example.ui.MainViewModel
import kotlinx.coroutines.delay

private val BrandGreen = Color(0xFF00A884)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamepadMouseScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(GamepadMouseService.isEnabled(context)) }
    var active by remember { mutableStateOf(GamepadMouseService.isActive(context)) }
    var autoOff by remember { mutableStateOf(GamepadMouseService.isAutoOffGame(context)) }
    var exempt by remember { mutableStateOf(GamepadMouseService.getExemptGames(context)) }
    var showPicker by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(Unit) {
        while (true) {
            enabled = GamepadMouseService.isEnabled(context)
            delay(700)
        }
    }

    BackHandler { onBackClick() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Gamepad Mouse", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            StatusCard(enabled)

            Spacer(Modifier.height(14.dp))

            if (!enabled) {
                Button(
                    onClick = { GamepadMouseService.openAccessibilitySettings(context) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandGreen)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Aktifkan Izin Aksesibilitas", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Buka daftar Layanan, pilih \"Gamepad Mouse\", lalu izinkan. Ini diperlukan agar app bisa mengirim tap/scroll.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                ControlCard(
                    active = active,
                    autoOff = autoOff,
                    onActive = {
                        active = it
                        GamepadMouseService.setActive(context, it)
                    },
                    onAutoOff = {
                        autoOff = it
                        GamepadMouseService.setAutoOffGame(context, it)
                    }
                )
            }

            Spacer(Modifier.height(14.dp))

            ExemptCard(
                exempt = exempt,
                onAdd = {
                    apps = loadLaunchableApps(context)
                    showPicker = true
                },
                onRemove = {
                    GamepadMouseService.removeExemptGame(context, it)
                    exempt = GamepadMouseService.getExemptGames(context)
                }
            )

            Spacer(Modifier.height(14.dp))

            MappingCard()

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showPicker) {
        GamePickerDialog(
            apps = apps,
            onPick = { pkg ->
                GamepadMouseService.addExemptGame(context, pkg)
                exempt = GamepadMouseService.getExemptGames(context)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun StatusCard(enabled: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (enabled) Icons.Default.CheckCircle else Icons.Default.Error,
                contentDescription = null,
                tint = if (enabled) BrandGreen else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    if (enabled) "Layanan Aktif" else "Belum Diaktifkan",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (enabled) "Gamepad Mouse siap dikendalikan dari controller." else "Aktifkan izin aksesibilitas untuk memakai fitur ini.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ControlCard(
    active: Boolean,
    autoOff: Boolean,
    onActive: (Boolean) -> Unit,
    onAutoOff: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            SwitchRow(
                title = "Mode Mouse Aktif",
                subtitle = "Saat ON, controller mengontrol HP. Saat OFF, controller bebas untuk aplikasi/game.",
                checked = active,
                onChecked = onActive
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            SwitchRow(
                title = "Auto-off saat Game",
                subtitle = "Lepas controller otomatis ketika game terdeteksi di foreground, aktif lagi saat keluar.",
                checked = autoOff,
                onChecked = onAutoOff
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(checkedTrackColor = BrandGreen)
        )
    }
}

@Composable
private fun ExemptCard(
    exempt: Set<String>,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Game yang dikecualikan", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                "Tambah game di sini agar Auto-off selalu menonaktifkan mouse saat game itu dibuka (deteksi otomatis kadang meleset).",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            if (exempt.isEmpty()) {
                Text("Belum ada game ditambahkan.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                exempt.forEach { pkg ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pkg, fontSize = 12.5.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                        IconButton(onClick = { onRemove(pkg) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tambah dari aplikasi terpasang")
            }
        }
    }
}

private val mappings: List<Triple<String, String, ImageVector>> = listOf(
    Triple("Segitiga (Y)", "Home", Icons.Default.Gamepad),
    Triple("Bulat (B)", "Kembali / Back", Icons.Default.Gamepad),
    Triple("Silang (A)", "Tap / Buka di kursor", Icons.Default.Gamepad),
    Triple("Kotak (X)", "Recent Apps", Icons.Default.Gamepad),
    Triple("D-Pad", "Kotak seleksi (best-effort)", Icons.Default.Gamepad),
    Triple("L1 / R1", "Scroll Atas / Bawah", Icons.Default.Gamepad),
    Triple("L2 / R2", "Scroll Kiri / Kanan", Icons.Default.Gamepad),
    Triple("Stik Kiri", "Gerak kursor", Icons.Default.Gamepad),
    Triple("L3", "Klik kiri / Tap", Icons.Default.Gamepad),
    Triple("Stik Kanan", "Scroll vertikal / horizontal", Icons.Default.Gamepad),
    Triple("R3", "Klik kanan / Menu (long-press)", Icons.Default.Gamepad)
)

@Composable
private fun MappingCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Pemetaan tombol", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(
                "Label memakai nama tombol PlayStation. Catatan jujur: kursor adalah pointer gambar (bukan pointer sistem), R3 didekati sebagai long-press, dan kotak seleksi D-Pad bisa tidak konsisten di sebagian aplikasi.",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            mappings.forEach { (key, action, _) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(BrandGreen.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Gamepad, contentDescription = null, tint = BrandGreen, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(key, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.width(120.dp), color = MaterialTheme.colorScheme.onSurface)
                    Text(action, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun GamePickerDialog(
    apps: List<Pair<String, String>>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih game / aplikasi") },
        text = {
            if (apps.isEmpty()) {
                Text("Tidak ada aplikasi yang bisa dipilih.")
            } else {
                Column(modifier = Modifier.height(360.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { (label, pkg) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(pkg) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(pkg, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

private fun loadLaunchableApps(context: android.content.Context): List<Pair<String, String>> {
    return try {
        val pm = context.packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)
        resolved.asSequence()
            .map { ri ->
                val label = ri.loadLabel(pm).toString()
                val pkg = ri.activityInfo.packageName
                label to pkg
            }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
            .toList()
    } catch (_: Exception) {
        emptyList()
    }
}
