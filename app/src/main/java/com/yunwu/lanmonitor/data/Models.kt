package com.yunwu.lanmonitor.data
import kotlinx.serialization.Serializable

@Serializable
data class DeviceStatus(
    val deviceId: String, val alias: String, val batteryLevel: Int,
    val batteryTemperature: Float?, val charging: Boolean, val chargingState: String,
    val networkType: String, val wifiSsid: String?, val localIp: String?, val timestamp: Long
)
@Serializable
data class DiscoveryPacket(val deviceId: String, val alias: String, val port: Int = 8080, val protocolVersion: Int = 1)
data class Peer(val deviceId: String, val alias: String, val host: String, val port: Int, val lastSeen: Long)
