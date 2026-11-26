package com.yunwu.lanmonitor.server
import com.yunwu.lanmonitor.data.DeviceStatus
import fi.iki.elonen.NanoHTTPD
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

class StatusServer(port: Int, private val tokenProvider: () -> String, private val statusProvider: () -> DeviceStatus) : NanoHTTPD("0.0.0.0", port) {
    private val json = Json { encodeDefaults = true }
    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.GET && session.uri == "/ping") return newFixedLengthResponse(Response.Status.OK, "text/plain", "pong")
        if (session.method != Method.GET || session.uri != "/status") return newFixedLengthResponse(Response.Status.NOT_FOUND, "application/json", "{\"error\":\"not_found\"}")
        val token = tokenProvider()
        val supplied = session.headers["authorization"].orEmpty()
        val expected = "Bearer $token"
        val authorized = token.isNotBlank() && MessageDigest.isEqual(supplied.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))
        if (!authorized) return newFixedLengthResponse(Response.Status.UNAUTHORIZED, "application/json", "{\"error\":\"unauthorized\"}")
        return runCatching { newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", json.encodeToString(statusProvider())) }
            .getOrElse { newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "application/json", "{\"error\":\"internal_error\"}") }
    }
}
