package id.pairing.nearby

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val nm = (application as App).nm
        setContent {
            val ac = Color(0xFF4F46E5)
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF818CF8))
                else lightColorScheme(primary = ac)
            ) { Surface(Modifier.fillMaxSize()) { Screen(nm) } }
        }
    }
}

private fun requiredPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.NEARBY_WIFI_DEVICES,
        Manifest.permission.POST_NOTIFICATIONS
    )
    Build.VERSION.SDK_INT >= 31 -> arrayOf(
        Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_FINE_LOCATION
    )
    else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

@Composable
private fun Screen(nm: NearbyManager) {
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.filterKeys { it != Manifest.permission.POST_NOTIFICATIONS }.values.all { it }) { denied = false; nm.start() } else denied = true
    }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Pairing Perangkat Terdekat", style = MaterialTheme.typography.titleLarge)
        Text(
            "Tanpa kode. Perangkat di sekitar Anda muncul, lalu pilih Lanjutkan atau Tidak. Hingga 6 perangkat bisa terhubung.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (!nm.running) {
            Button(onClick = { launcher.launch(requiredPermissions()) }, Modifier.fillMaxWidth()) {
                Text("Cari perangkat terdekat")
            }
            if (denied) Text("Izin diperlukan untuk menemukan perangkat terdekat.", color = Color(0xFFDC2626))
            if (nm.error.isNotEmpty()) Text(nm.error, color = Color(0xFFDC2626))
        } else Live(nm)
    }
}

@Composable
private fun ColumnScope.Live(nm: NearbyManager) {
    val cands = nm.peers.values.filter { it.state != PeerState.CONNECTED }.sortedBy { it.id }
    val full = nm.connectedCount >= NearbyManager.MAX
    Text("Saya ${nm.myName} · Terhubung: ${nm.connectedCount + 1}/${NearbyManager.MAX + 1} · terdeteksi: ${nm.peers.size}")
    if (nm.error.isNotEmpty()) Text(nm.error, color = Color(0xFFDC2626))
    if (!full) cands.forEach { p ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when (p.state) {
                        PeerState.REQUESTED -> "Menghubungi perangkat ${p.name}…"
                        PeerState.WAITING -> "Menunggu persetujuan perangkat ${p.name}…"
                        PeerState.CONFIRM -> "Perangkat ${p.name}: pastikan kode ${p.digits} sama di kedua layar, lalu setujui."
                        else -> "Perangkat ${p.name} ditemukan di dekat Anda. Lanjutkan?"
                    }
                )
                if (p.state == PeerState.FOUND || p.state == PeerState.CONFIRM) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nm.accept(p.id) }) { Text(if (p.state == PeerState.CONFIRM) "Kode cocok" else "Lanjutkan") }
                    OutlinedButton(onClick = { nm.decline(p.id) }) { Text("Tidak") }
                }
            }
        }
    }
    if (nm.connectedCount > 0) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(nm.messages) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (m.mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            (if (m.mine) "" else "Perangkat ${m.from}: ") + m.text,
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            color = if (m.mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        var txt by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(txt, { txt = it }, Modifier.weight(1f), placeholder = { Text("Tulis pesan…") }, singleLine = true)
            Button(onClick = { nm.send(txt); txt = "" }) { Text("Kirim") }
        }
    } else Spacer(Modifier.weight(1f))
    OutlinedButton(onClick = { nm.stop() }, Modifier.fillMaxWidth()) { Text("Berhenti") }
}
