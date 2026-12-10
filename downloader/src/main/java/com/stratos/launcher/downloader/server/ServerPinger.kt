package com.stratos.launcher.downloader.server

import com.stratos.launcher.core.model.SavedServer
import com.stratos.launcher.core.model.ServerPingResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServerPinger @Inject constructor(
    private val json: Json
) {
    suspend fun ping(server: SavedServer, timeoutMs: Int = 4500): ServerPingResult = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress(server.host, server.port), timeoutMs)

                val out = DataOutputStream(socket.getOutputStream())
                val input = DataInputStream(socket.getInputStream())

                // 1. Handshake packet (Packet ID 0x00, Next State = 1 for Status)
                val handshake = ByteArrayOutputStream()
                val hsOut = DataOutputStream(handshake)
                writeVarInt(hsOut, 0x00)
                writeVarInt(hsOut, 767) // Protocol 1.21.x compatible status query
                writeString(hsOut, server.host)
                hsOut.writeShort(server.port)
                writeVarInt(hsOut, 1)
                sendPacket(out, handshake.toByteArray())

                // 2. Status Request packet (Packet ID 0x00, empty payload)
                sendPacket(out, byteArrayOf(0x00))

                // 3. Status Response packet
                readVarInt(input) // packet length
                val packetId = readVarInt(input)
                if (packetId != 0x00) error("Unexpected status packet ID: $packetId")
                val jsonPayload = readString(input)

                // 4. Ping / Pong for exact RTT latency
                val pingStart = System.currentTimeMillis()
                val pingPacket = ByteArrayOutputStream()
                val pingOut = DataOutputStream(pingPacket)
                writeVarInt(pingOut, 0x01)
                pingOut.writeLong(pingStart)
                sendPacket(out, pingPacket.toByteArray())

                readVarInt(input) // pong length
                val pongId = readVarInt(input)
                val latency = if (pongId == 0x01) {
                    input.readLong()
                    (System.currentTimeMillis() - pingStart).coerceAtLeast(1L)
                } else {
                    -1L
                }

                parseStatusJson(server.id, jsonPayload, latency)
            }
        }.getOrElse { error ->
            ServerPingResult(
                serverId = server.id,
                online = false,
                motd = "Server unreachable",
                error = error.message
            )
        }
    }

    private fun parseStatusJson(serverId: String, rawJson: String, latencyMs: Long): ServerPingResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val playersObj = root["players"]?.jsonObject
        val versionObj = root["version"]?.jsonObject
        val rawMotd = extractChatText(root["description"])
            .replace(Regex("§[0-9a-fk-orA-FK-OR]"), "")
            .trim()
        val favicon = root["favicon"]?.jsonPrimitive?.content
            ?.removePrefix("data:image/png;base64,")

        return ServerPingResult(
            serverId = serverId,
            online = true,
            motd = rawMotd.ifBlank { "Minecraft Server" },
            playersOnline = playersObj?.get("online")?.jsonPrimitive?.intOrNull ?: 0,
            playersMax = playersObj?.get("max")?.jsonPrimitive?.intOrNull ?: 0,
            versionName = versionObj?.get("name")?.jsonPrimitive?.content.orEmpty(),
            protocolVersion = versionObj?.get("protocol")?.jsonPrimitive?.intOrNull ?: -1,
            latencyMs = latencyMs,
            faviconBase64 = favicon
        )
    }

    private fun extractChatText(element: JsonElement?): String {
        if (element == null) return ""
        return when (element) {
            is JsonPrimitive -> element.content
            is JsonObject -> buildString {
                element["text"]?.jsonPrimitive?.content?.let { append(it) }
                val extra = element["extra"]
                if (extra is JsonArray) {
                    extra.forEach { append(extractChatText(it)) }
                }
            }
            is JsonArray -> element.joinToString("") { extractChatText(it) }
        }
    }

    private fun sendPacket(out: DataOutputStream, payload: ByteArray) {
        writeVarInt(out, payload.size)
        out.write(payload)
        out.flush()
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeVarInt(out, bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream): String {
        val length = readVarInt(input)
        val buffer = ByteArray(length)
        input.readFully(buffer)
        return String(buffer, StandardCharsets.UTF_8)
    }

    private fun writeVarInt(out: DataOutputStream, value: Int) {
        var v = value
        while (true) {
            if ((v and 0x7F.inv()) == 0) {
                out.writeByte(v)
                return
            }
            out.writeByte((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    private fun readVarInt(input: DataInputStream): Int {
        var numRead = 0
        var result = 0
        while (true) {
            val read = input.read()
            if (read == -1) throw EOFException("Stream ended while reading VarInt")
            val value = read and 0x7F
            result = result or (value shl (7 * numRead))
            numRead++
            if (numRead > 5) error("VarInt exceeds maximum length")
            if ((read and 0x80) == 0) break
        }
        return result
    }
}
