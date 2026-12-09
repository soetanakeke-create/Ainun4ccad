package com.example.data

import com.example.model.HotspotActiveSession
import com.example.model.MikrotikRouter
import com.example.model.PppActiveSession
import com.example.model.PppSecretItem
import com.example.model.RouterInterfaceStats
import com.example.model.RouterLiveTelemetry
import com.example.model.RouterSystemResource
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Native MikroTik RouterOS Binary API client (TCP port 8728 / API-SSL port 8729).
 * Supports RouterOS < 6.43 (MD5 challenge), >= 6.43 (plaintext), and RouterOS v7+.
 */
class MikroTikBinaryApiClient(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 12_000
) {
    fun fetchTelemetry(router: MikrotikRouter): RouterLiveTelemetry {
        val started = System.currentTimeMillis()
        var session: ApiSession? = null
        return try {
            session = openAndLogin(router)
            val latency = System.currentTimeMillis() - started

            val resourceRow = session.execute("/system/resource/print").firstOrNull().orEmpty()
            val resource = RouterSystemResource(
                boardName = resourceRow["board-name"] ?: "-",
                version = resourceRow["version"] ?: "-",
                cpuLoadPercent = resourceRow["cpu-load"]?.toIntOrNull() ?: 0,
                freeMemoryBytes = resourceRow["free-memory"]?.toLongOrNull() ?: 0L,
                totalMemoryBytes = resourceRow["total-memory"]?.toLongOrNull() ?: 0L,
                uptime = resourceRow["uptime"] ?: "-",
                architecture = resourceRow["architecture-name"] ?: "-"
            )

            val interfaces = runCatching {
                session.execute("/interface/print").map { row ->
                    RouterInterfaceStats(
                        id = row[".id"] ?: "",
                        name = row["name"] ?: "-",
                        type = row["type"] ?: "-",
                        rxBytes = row["rx-byte"]?.toLongOrNull() ?: 0L,
                        txBytes = row["tx-byte"]?.toLongOrNull() ?: 0L,
                        running = row["running"] == "true",
                        disabled = row["disabled"] == "true"
                    )
                }
            }.getOrDefault(emptyList())

            val pppActive = runCatching {
                session.execute("/ppp/active/print").map { row ->
                    PppActiveSession(
                        id = row[".id"] ?: "",
                        name = row["name"] ?: "-",
                        service = row["service"] ?: "pppoe",
                        callerId = row["caller-id"] ?: "-",
                        address = row["address"] ?: "-",
                        uptime = row["uptime"] ?: "-"
                    )
                }
            }.getOrDefault(emptyList())

            val hotspotActive = runCatching {
                session.execute("/ip/hotspot/active/print").map { row ->
                    HotspotActiveSession(
                        id = row[".id"] ?: "",
                        user = row["user"] ?: "-",
                        address = row["address"] ?: "-",
                        macAddress = row["mac-address"] ?: "-",
                        uptime = row["uptime"] ?: "-",
                        bytesIn = row["bytes-in"]?.toLongOrNull() ?: 0L,
                        bytesOut = row["bytes-out"]?.toLongOrNull() ?: 0L
                    )
                }
            }.getOrDefault(emptyList())

            val pppSecrets = runCatching {
                session.execute("/ppp/secret/print").map { row ->
                    PppSecretItem(
                        id = row[".id"] ?: "",
                        name = row["name"] ?: "-",
                        profile = row["profile"] ?: "default",
                        service = row["service"] ?: "any",
                        disabled = row["disabled"] == "true",
                        comment = row["comment"] ?: ""
                    )
                }
            }.getOrDefault(emptyList())

            RouterLiveTelemetry(
                routerId = router.id,
                routerName = router.name,
                isReachable = true,
                latencyMs = latency,
                resource = resource,
                interfaces = interfaces,
                pppActive = pppActive,
                hotspotActive = hotspotActive,
                pppSecrets = pppSecrets
            )
        } catch (e: Exception) {
            RouterLiveTelemetry(
                routerId = router.id,
                routerName = router.name,
                isReachable = false,
                latencyMs = System.currentTimeMillis() - started,
                errorMessage = formatConnectionError(e, router)
            )
        } finally {
            runCatching { session?.close() }
        }
    }

    fun setPppSecretDisabled(
        router: MikrotikRouter,
        pppoeUsername: String,
        disabled: Boolean
    ): Result<String> {
        var session: ApiSession? = null
        return try {
            session = openAndLogin(router)
            val secrets = session.execute(
                "/ppp/secret/print",
                listOf("?name=$pppoeUsername")
            )
            val secretId = secrets.firstOrNull()?.get(".id")
                ?: return Result.failure(
                    IllegalStateException("Secret PPPoE '$pppoeUsername' tidak ditemukan di router ${router.name}")
                )

            session.execute(
                "/ppp/secret/set",
                listOf(
                    "=.id=$secretId",
                    "=disabled=${if (disabled) "yes" else "no"}"
                )
            )

            if (disabled) {
                runCatching {
                    val actives = session.execute(
                        "/ppp/active/print",
                        listOf("?name=$pppoeUsername")
                    )
                    actives.forEach { activeRow ->
                        val activeId = activeRow[".id"]
                        if (!activeId.isNullOrBlank()) {
                            session.execute("/ppp/active/remove", listOf("=.id=$activeId"))
                        }
                    }
                }
            }

            val statusText = if (disabled) "diisolir (disabled)" else "diaktifkan kembali"
            Result.success("Akun PPPoE '$pppoeUsername' berhasil $statusText via RouterOS API")
        } catch (e: Exception) {
            Result.failure(IOException(formatConnectionError(e, router), e))
        } finally {
            runCatching { session?.close() }
        }
    }

    private fun openAndLogin(router: MikrotikRouter): ApiSession {
        val host = router.cleanHost()
        val port = router.port.toInt()
        val address = InetAddress.getByName(host)
        val rawSocket = Socket()
        rawSocket.connect(InetSocketAddress(address, port), connectTimeoutMs)
        rawSocket.soTimeout = readTimeoutMs

        val socket: Socket = if (router.useHttps) {
            val sslSocket = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(rawSocket, host, port, true) as SSLSocket
            sslSocket.soTimeout = readTimeoutMs
            sslSocket.startHandshake()
            sslSocket
        } else {
            rawSocket
        }

        val session = ApiSession(socket)
        try {
            // Try modern RouterOS >= 6.43 / v7 single-step login first.
            val firstAttempt = runCatching {
                session.executeRaw(
                    listOf(
                        "/login",
                        "=name=${router.username}",
                        "=password=${router.password}"
                    )
                )
            }

            if (firstAttempt.isSuccess) {
                val doneSentence = firstAttempt.getOrThrow().firstOrNull { it.type == "!done" }
                val challengeHex = doneSentence?.attributes?.get("ret")
                if (!challengeHex.isNullOrBlank()) {
                    // Legacy RouterOS (< 6.43) returned challenge token
                    loginWithMd5Challenge(session, router, challengeHex)
                }
                return session
            } else {
                val err = firstAttempt.exceptionOrNull()
                // If an older RouterOS (< 6.43) trapped on =password, retry bare /login for challenge
                val bareAttempt = runCatching { session.executeRaw(listOf("/login")) }
                val challengeHex = bareAttempt.getOrNull()
                    ?.firstOrNull { it.type == "!done" }
                    ?.attributes
                    ?.get("ret")
                if (!challengeHex.isNullOrBlank()) {
                    loginWithMd5Challenge(session, router, challengeHex)
                    return session
                }
                throw err ?: IOException("Login RouterOS gagal")
            }
        } catch (e: Exception) {
            runCatching { session.close() }
            throw e
        }
    }

    private fun loginWithMd5Challenge(
        session: ApiSession,
        router: MikrotikRouter,
        challengeHex: String
    ) {
        val challengeBytes = hexToBytes(challengeHex)
        val md = MessageDigest.getInstance("MD5")
        md.update(0)
        md.update(router.password.toByteArray(Charsets.UTF_8))
        md.update(challengeBytes)
        val responseHex = "00" + bytesToHex(md.digest())
        session.execute(
            "/login",
            listOf(
                "=name=${router.username}",
                "=response=$responseHex"
            )
        )
    }

    private fun formatConnectionError(e: Exception, router: MikrotikRouter): String {
        val host = router.cleanHost()
        val port = router.port
        val isPrivateIp = isPrivateIpv4(host)

        return when (e) {
            is UnknownHostException ->
                "Host '$host' tidak ditemukan (DNS gagal). Periksa penulisan domain VPN tanpa spasi atau http://."
            is SocketTimeoutException ->
                if (isPrivateIp) {
                    "Timeout ke IP lokal $host:$port. IP lokal tidak bisa dijangkau dari Emulator Cloud—gunakan IP Publik/VPN atau install APK di HP yang satu jaringan."
                } else {
                    "Timeout ke $host:$port (10 detik). TCP tidak mendapat balasan—cek apakah tunnel VPN di MikroTik aktif, port forwarding $port mengarah ke 8728, atau Firewall Input tidak memblokir."
                }
            is ConnectException ->
                "TCP terhubung ke $host namun port $port ditolak (Connection Refused). Pastikan service 'api' aktif (/ip service) dan port tujuan tunnel mengarah ke 8728."
            is EOFException ->
                "TCP terhubung ke $host:$port, lalu koneksi diputus oleh server/router. Kemungkinan port $port mengarah ke service lain (misalnya Winbox 8291 atau API-SSL 8729), bukan API 8728."
            is SSLHandshakeException ->
                "Sertifikat API-SSL ($host:$port) ditolak (self-signed/tidak cocok). Matikan opsi API-SSL dan gunakan API biasa (non-SSL)."
            else ->
                "Gagal di ${router.name} ($host:$port): ${e.localizedMessage ?: e.javaClass.simpleName}."
        }
    }

    private fun isPrivateIpv4(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        return a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || a == 127
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    private data class ApiSentence(
        val type: String,
        val attributes: Map<String, String>
    )

    private class ApiSession(private val socket: Socket) : AutoCloseable {
        private val input = DataInputStream(socket.getInputStream())
        private val output: OutputStream = socket.getOutputStream()

        fun execute(command: String, args: List<String> = emptyList()): List<Map<String, String>> {
            val sentences = executeRaw(listOf(command) + args)
            return sentences.filter { it.type == "!re" }.map { it.attributes }
        }

        fun executeRaw(words: List<String>): List<ApiSentence> {
            writeSentence(words)
            val results = mutableListOf<ApiSentence>()
            var trapMessage: String? = null
            while (true) {
                val sentenceWords = readSentence() ?: throw EOFException("Koneksi API terputus dari router")
                if (sentenceWords.isEmpty()) continue
                val type = sentenceWords[0]
                val attrs = mutableMapOf<String, String>()
                for (i in 1 until sentenceWords.size) {
                    val w = sentenceWords[i]
                    if (w.startsWith("=")) {
                        val eqIdx = w.indexOf('=', startIndex = 1)
                        if (eqIdx > 1) {
                            attrs[w.substring(1, eqIdx)] = w.substring(eqIdx + 1)
                        } else {
                            attrs[w.substring(1)] = ""
                        }
                    }
                }
                val sentence = ApiSentence(type, attrs)
                results.add(sentence)
                when (type) {
                    "!trap", "!fatal" -> {
                        trapMessage = attrs["message"] ?: "Perintah ditolak oleh RouterOS ($type)"
                        if (type == "!fatal") {
                            throw IOException(trapMessage)
                        }
                    }
                    "!done" -> {
                        if (trapMessage != null) {
                            throw IOException(trapMessage)
                        }
                        return results
                    }
                }
            }
        }

        private fun writeSentence(words: List<String>) {
            val buffer = ByteArrayOutputStream()
            for (word in words) {
                val bytes = word.toByteArray(Charsets.UTF_8)
                writeLength(buffer, bytes.size)
                buffer.write(bytes)
            }
            buffer.write(0)
            output.write(buffer.toByteArray())
            output.flush()
        }

        private fun readSentence(): List<String>? {
            val words = mutableListOf<String>()
            while (true) {
                val len = readLength() ?: return if (words.isEmpty()) null else words
                if (len == 0) return words
                val bytes = ByteArray(len)
                input.readFully(bytes)
                words.add(String(bytes, Charsets.UTF_8))
            }
        }

        private fun writeLength(out: ByteArrayOutputStream, len: Int) {
            when {
                len < 0x80 -> out.write(len)
                len < 0x4000 -> {
                    val v = len or 0x8000
                    out.write((v shr 8) and 0xFF)
                    out.write(v and 0xFF)
                }
                len < 0x200000 -> {
                    val v = len or 0xC00000
                    out.write((v shr 16) and 0xFF)
                    out.write((v shr 8) and 0xFF)
                    out.write(v and 0xFF)
                }
                len < 0x10000000 -> {
                    val v = len or 0xE0000000.toInt()
                    out.write((v shr 24) and 0xFF)
                    out.write((v shr 16) and 0xFF)
                    out.write((v shr 8) and 0xFF)
                    out.write(v and 0xFF)
                }
                else -> {
                    out.write(0xF0)
                    out.write((len shr 24) and 0xFF)
                    out.write((len shr 16) and 0xFF)
                    out.write((len shr 8) and 0xFF)
                    out.write(len and 0xFF)
                }
            }
        }

        private fun readLength(): Int? {
            val first = input.read()
            if (first == -1) return null
            val b0 = first and 0xFF
            return when {
                (b0 and 0x80) == 0 -> b0
                (b0 and 0xC0) == 0x80 -> {
                    val b1 = input.readUnsignedByte()
                    ((b0 and 0x3F) shl 8) or b1
                }
                (b0 and 0xE0) == 0xC0 -> {
                    val b1 = input.readUnsignedByte()
                    val b2 = input.readUnsignedByte()
                    ((b0 and 0x1F) shl 16) or (b1 shl 8) or b2
                }
                (b0 and 0xF0) == 0xE0 -> {
                    val b1 = input.readUnsignedByte()
                    val b2 = input.readUnsignedByte()
                    val b3 = input.readUnsignedByte()
                    ((b0 and 0x0F) shl 24) or (b1 shl 16) or (b2 shl 8) or b3
                }
                else -> {
                    val b1 = input.readUnsignedByte()
                    val b2 = input.readUnsignedByte()
                    val b3 = input.readUnsignedByte()
                    val b4 = input.readUnsignedByte()
                    (b1 shl 24) or (b2 shl 16) or (b3 shl 8) or b4
                }
            }
        }

        override fun close() {
            socket.close()
        }
    }
}
