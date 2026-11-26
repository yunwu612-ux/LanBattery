package com.yunwu.lanmonitor.discovery
import android.content.Context
import android.net.wifi.WifiManager
import com.yunwu.lanmonitor.data.DiscoveryPacket
import com.yunwu.lanmonitor.data.Peer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import java.net.*
import java.util.concurrent.ConcurrentHashMap

class DiscoveryManager(context: Context, private val deviceId: String, private val alias: String, private val port: Int = 8080) {
    companion object { private const val GROUP = "224.0.0.167"; private const val UDP_PORT = 53317; private const val INTERVAL_MS = 3000L; private const val OFFLINE_MS = 12000L }
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val lock = wifi.createMulticastLock("LanBatteryMonitor").apply { setReferenceCounted(false) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val peers = ConcurrentHashMap<String, Peer>()
    private val _devices = MutableStateFlow<List<Peer>>(emptyList())
    val devices: StateFlow<List<Peer>> = _devices
    @Volatile private var socket: MulticastSocket? = null
    @Volatile private var started = false
    fun start() {
        if (started) return
        started = true
        if (!lock.isHeld) lock.acquire()
        scope.launch {
            var s: MulticastSocket? = null
            try {
                val group = InetAddress.getByName(GROUP)
                s = MulticastSocket(null).apply { reuseAddress = true; soTimeout = 1000; bind(InetSocketAddress(UDP_PORT)); joinGroup(group) }
                socket = s
                coroutineScope { launch { listen(s) }; launch { announce(s, group) } }
            } catch (_: Exception) {
                // Discovery may be blocked by the router or hotspot; retry by restarting the app.
            } finally {
                runCatching { s?.leaveGroup(InetAddress.getByName(GROUP)) }; s?.close(); socket = null; started = false; releaseLock()
            }
        }
    }
    private suspend fun listen(s: MulticastSocket) {
        val buffer = ByteArray(2048)
        while (currentCoroutineContext().isActive && !s.isClosed) {
            try {
                val packet = DatagramPacket(buffer, buffer.size); s.receive(packet)
                val raw = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                val msg = runCatching { json.decodeFromString<DiscoveryPacket>(raw) }.getOrNull() ?: continue
                if (msg.deviceId == deviceId || msg.port !in 1..65535) continue
                val host = packet.address.hostAddress ?: continue
                peers[msg.deviceId] = Peer(msg.deviceId, msg.alias.take(48), host, msg.port, System.currentTimeMillis()); publish()
            } catch (_: SocketTimeoutException) { expire() } catch (_: Exception) { if (!s.isClosed) delay(150) }
        }
    }
    private suspend fun announce(s: MulticastSocket, group: InetAddress) {
        val bytes = json.encodeToString(DiscoveryPacket(deviceId, alias, port)).toByteArray(Charsets.UTF_8)
        while (currentCoroutineContext().isActive && !s.isClosed) {
            runCatching { s.send(DatagramPacket(bytes, bytes.size, group, UDP_PORT)) }; expire(); delay(INTERVAL_MS)
        }
    }
    private fun expire() { val now = System.currentTimeMillis(); peers.entries.removeIf { now - it.value.lastSeen > OFFLINE_MS }; publish() }
    private fun publish() { _devices.value = peers.values.sortedBy { it.alias.lowercase() } }
    fun stop() { started = false; runCatching { socket?.close() }; socket = null; releaseLock() }
    private fun releaseLock() { if (lock.isHeld) runCatching { lock.release() } }
}
