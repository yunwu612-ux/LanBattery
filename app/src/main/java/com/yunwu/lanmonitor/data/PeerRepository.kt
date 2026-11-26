package com.yunwu.lanmonitor.data
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
class PeerRepository {
    private val json = Json { ignoreUnknownKeys = true }
    suspend fun fetchStatus(host: String, port: Int, sharedToken: String): DeviceStatus? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = URL("http://$host:$port/status").openConnection() as HttpURLConnection
            connection.connectTimeout = 2500; connection.readTimeout = 2500; connection.requestMethod = "GET"
            connection.setRequestProperty("Authorization", "Bearer $sharedToken")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            connection.inputStream.bufferedReader().use { json.decodeFromString<DeviceStatus>(it.readText()) }
        } catch (_: Exception) { null } finally { connection?.disconnect() }
    }
}
