package com.triberdashboard

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.triberdashboard.obd.PidRegistry
import com.triberdashboard.ui.*
import kotlinx.coroutines.delay

private const val STALE_MS = 3000L

class MainActivity : ComponentActivity() {
    private val vm: DashboardViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF0B0F14), surface = Color(0xFF141A22), primary = Color(0xFF3AA0FF))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Screen(vm) }
            }
        }
    }
}

@Composable
private fun Screen(vm: DashboardViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(Build.VERSION.SDK_INT < 31) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; if (it) vm.loadPaired() }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 31) launcher.launch(Manifest.permission.BLUETOOTH_CONNECT) else vm.loadPaired() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Triber Dashboard", fontSize = 22.sp)
        Text("Status: ${s.status}  ${s.message}", color = if (s.status == Status.LIVE) Color(0xFF3DDC84) else Color.Unspecified)
        if (s.protocol.isNotEmpty()) Text("Protocol: ${s.protocol}", fontSize = 12.sp)
        if (!granted) Text("Bluetooth permission needed to list paired adapters.")

        if (s.status == Status.LIVE) {
            Button(onClick = vm::disconnect) { Text("Disconnect") }
            // adapter voltage is the OBD port supply as seen by the adapter, not an ECU PID
            Text("Adapter voltage (ATRV): ${s.adapterVolts?.let { "%.1f V".format(it) } ?: "N/A"}")
            PidRegistry.liveOrder.forEach { id ->
                val pid = PidRegistry.byId.getValue(id)
                val r = s.readings[id]
                val fresh = r != null && now - r.atMs < STALE_MS
                val txt = when {
                    id !in s.supported -> "N/A (not supported)"
                    !fresh -> "N/A (no fresh data)"
                    else -> "%.1f %s".format(r!!.value, pid.unit)
                }
                Text("${pid.name}: $txt", fontSize = 18.sp)
            }
        } else if (s.status != Status.CONNECTING && s.status != Status.INITIALISING) {
            Text("Paired devices (pair your ELM327 in Android settings first):", fontSize = 13.sp)
            s.devices.forEach { (name, addr) ->
                OutlinedButton(onClick = { vm.connect(addr) }, Modifier.fillMaxWidth()) { Text("$name  ($addr)") }
            }
        }
        Text("Raw log", fontSize = 12.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(s.log.reversed()) { Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        }
    }
}
