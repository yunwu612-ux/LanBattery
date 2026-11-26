package com.yunwu.lanmonitor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunwu.lanmonitor.battery.BatteryCollector
import com.yunwu.lanmonitor.data.DeviceStatus
import com.yunwu.lanmonitor.data.PeerRepository
import com.yunwu.lanmonitor.discovery.DiscoveryManager
import com.yunwu.lanmonitor.network.NetworkCollector
import com.yunwu.lanmonitor.server.StatusServer
import kotlinx.coroutines.delay
import java.util.UUID
import fi.iki.elonen.NanoHTTPD

class MainActivity : ComponentActivity() {
    private lateinit var battery: BatteryCollector
    private lateinit var network: NetworkCollector
    private lateinit var discovery: DiscoveryManager
    private lateinit var server: StatusServer
    private val deviceId by lazy {
        val prefs = getSharedPreferences("device", MODE_PRIVATE)
        prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("device_id", it).apply() }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("device", MODE_PRIVATE)
        val alias = prefs.getString("alias", android.os.Build.MODEL ?: "Android") ?: "Android"
        val token = prefs.getString("shared_token", "change-this-shared-secret") ?: ""
        battery = BatteryCollector(this); network = NetworkCollector(this)
        battery.start(); network.start()
        val statusProvider = {
            val b = battery.info.value; val n = network.info.value
            DeviceStatus(deviceId, alias, b.level, b.temperatureC, b.charging, b.state, n.type, n.ssid, n.localIp, System.currentTimeMillis())
        }
        server = StatusServer(8080, { prefs.getString("shared_token", token) ?: "" }, statusProvider)
        runCatching { server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
        discovery = DiscoveryManager(this, deviceId, alias); discovery.start()
        setContent {
            MaterialTheme {
                MonitorScreen(battery, network, discovery, token) { newToken -> prefs.edit().putString("shared_token", newToken).apply() }
            }
        }
    }
    override fun onDestroy() {
        runCatching { discovery.stop() }; runCatching { server.stop() }; battery.stop(); network.stop(); super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonitorScreen(battery: BatteryCollector, network: NetworkCollector, discovery: DiscoveryManager, initialToken: String, onSaveToken: (String) -> Unit) {
    val b by battery.info.collectAsState(); val n by network.info.collectAsState(); val peers by discovery.devices.collectAsState()
    var token by remember { mutableStateOf(initialToken) }; var settings by remember { mutableStateOf(false) }
    val repo = remember { PeerRepository() }; val statuses = remember { mutableStateMapOf<String, DeviceStatus>() }
    LaunchedEffect(peers, token) {
        while (true) { peers.forEach { peer -> repo.fetchStatus(peer.host, peer.port, token)?.let { statuses[peer.deviceId] = it } }; delay(5000) }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("LAN Battery Monitor") }, actions = { TextButton(onClick = { settings = !settings }) { Text("Settings") } }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("This device", style = MaterialTheme.typography.titleLarge)
                    Text("${b.level}%  ·  ${b.temperatureC?.let { "%.1f°C".format(it) } ?: "N/A"}")
                    Text("${b.state}  ·  ${n.type}"); Text("SSID: ${n.ssid ?: "Unavailable"}"); Text("IP: ${n.localIp ?: "Unavailable"}")
                } }
            }
            if (settings) item {
                Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Shared pairing token", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = token, onValueChange = { token = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Same token on every phone") })
                    Button(onClick = { onSaveToken(token) }, enabled = token.length >= 16) { Text("Save token") }
                    Text("V1 uses a manually shared secret. Use a long random token. HTTP is not encrypted.", style = MaterialTheme.typography.bodySmall)
                } }
            }
            item { Text("Discovered devices (${peers.size})", style = MaterialTheme.typography.titleLarge) }
            if (peers.isEmpty()) item { Text("No peers found. Confirm the same LAN and that multicast is allowed.") }
            items(peers, key = { it.deviceId }) { peer ->
                val remote = statuses[peer.deviceId]
                Card(shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(peer.alias, style = MaterialTheme.typography.titleMedium)
                    Text("${peer.host}:${peer.port} · ${if (remote != null) "Connected" else "Waiting for status"}")
                    if (remote != null) {
                        Text("Battery ${remote.batteryLevel}% · ${remote.batteryTemperature?.let { "%.1f°C".format(it) } ?: "N/A"}")
                        Text("${remote.chargingState} · ${remote.networkType}"); Text("SSID: ${remote.wifiSsid ?: "Unavailable"}"); Text("IP: ${remote.localIp ?: peer.host}")
                    } else Text("Check that both devices use the same shared token.")
                } }
            }
        }
    }
}
