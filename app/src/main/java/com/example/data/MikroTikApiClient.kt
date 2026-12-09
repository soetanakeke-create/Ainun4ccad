package com.example.data

import com.example.model.HotspotActiveSession
import com.example.model.MikrotikRouter
import com.example.model.PppActiveSession
import com.example.model.PppSecretItem
import com.example.model.RouterInterfaceStats
import com.example.model.RouterLiveTelemetry
import com.example.model.RouterProtocol
import com.example.model.RouterSystemResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MikroTikApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val binaryApiClient: MikroTikBinaryApiClient = MikroTikBinaryApiClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchTelemetry(router: MikrotikRouter): RouterLiveTelemetry = withContext(Dispatchers.IO) {
        if (router.resolvedProtocol() == RouterProtocol.API) {
            return@withContext binaryApiClient.fetchTelemetry(router)
        }
        val started = System.currentTimeMillis()
        try {
            val resourceJson = executeGetObject(router, "/system/resource")
            val latency = System.currentTimeMillis() - started

            val resource = RouterSystemResource(
                boardName = resourceJson.optString("board-name", "-"),
                version = resourceJson.optString("version", "-"),
                cpuLoadPercent = resourceJson.optString("cpu-load", "0").toIntOrNull() ?: 0,
                freeMemoryBytes = resourceJson.optString("free-memory", "0").toLongOrNull() ?: 0L,
                totalMemoryBytes = resourceJson.optString("total-memory", "0").toLongOrNull() ?: 0L,
                uptime = resourceJson.optString("uptime", "-"),
                architecture = resourceJson.optString("architecture-name", "-")
            )

            val interfaces = runCatching { fetchInterfaces(router) }.getOrDefault(emptyList())
            val pppActive = runCatching { fetchPppActive(router) }.getOrDefault(emptyList())
            val hotspotActive = runCatching { fetchHotspotActive(router) }.getOrDefault(emptyList())
            val pppSecrets = runCatching { fetchPppSecrets(router) }.getOrDefault(emptyList())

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
                errorMessage = formatRouterError(e, router)
            )
        }
    }

    suspend fun diagnoseConnection(router: MikrotikRouter): String = withContext(Dispatchers.IO) {
        val host = router.cleanHost()
        val port = router.port.toInt()
        val report = StringBuilder()

        val resolvedIp = try {
            val addr = java.net.InetAddress.getByName(host)
            val ip = addr.hostAddress ?: host
            report.appendLine("1. DNS OK: $host -> $ip")
            ip
        } catch (e: Exception) {
            report.appendLine("1. DNS GAGAL: Host '$host' tidak dapat di-resolve (${e.localizedMessage}).")
            return@withContext report.toString().trim()
        }

        val tcpStart = System.currentTimeMillis()
        try {
            java.net.Socket().use { sock ->
                sock.connect(java.net.InetSocketAddress(resolvedIp, port), 8000)
                val tcpMs = System.currentTimeMillis() - tcpStart
                report.appendLine("2. TCP Connect OK: $resolvedIp:$port terbuka (${tcpMs} ms)")
            }
        } catch (e: Exception) {
            report.appendLine("2. TCP Connect GAGAL ke $resolvedIp:$port: ${e.localizedMessage ?: e.javaClass.simpleName}.")
            report.appendLine("   -> Pastikan VPN Remote aktif, port forward mengarah ke port 8728/80 MikroTik, dan tidak diblokir firewall.")
            return@withContext report.toString().trim()
        }

        // Probe HTTP / REST vs RouterOS API
        val httpReq = Request.Builder().url("http://$host:$port/rest/system/resource").get().build()
        val httpCode = runCatching {
            client.newCall(httpReq).execute().use { it.code }
        }.getOrNull()

        if (httpCode != null) {
            report.appendLine("3. Protokol terdeteksi: HTTP/REST (status $httpCode). Jika router memakai RouterOS v7+ www, pilih protokol 'REST API v7+' (tanpa HTTPS jika lewat VPN HTTP).")
        } else {
            val apiAttempt = binaryApiClient.fetchTelemetry(router.copy(protocol = RouterProtocol.API.name, useHttps = false))
            if (apiAttempt.isReachable) {
                report.appendLine("3. Protokol terdeteksi: RouterOS Binary API OK (${apiAttempt.resource?.boardName}, ROS ${apiAttempt.resource?.version}). Pilih protokol 'RouterOS API (8728)'!")
            } else {
                report.appendLine("3. Uji API: ${apiAttempt.errorMessage}")
            }
        }

        report.toString().trim()
    }

    suspend fun setPppSecretDisabled(
        router: MikrotikRouter,
        pppoeUsername: String,
        disabled: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        if (router.resolvedProtocol() == RouterProtocol.API) {
            return@withContext binaryApiClient.setPppSecretDisabled(router, pppoeUsername, disabled)
        }
        try {
            val encodedName = URLEncoder.encode(pppoeUsername, "UTF-8")
            val secrets = executeGetArray(router, "/ppp/secret?name=$encodedName")
            if (secrets.length() == 0) {
                return@withContext Result.failure(
                    IllegalStateException("Secret PPPoE '$pppoeUsername' tidak ditemukan di router ${router.name}")
                )
            }
            val secretObj = secrets.getJSONObject(0)
            val secretId = secretObj.optString(".id")
            if (secretId.isBlank()) {
                return@withContext Result.failure(IllegalStateException("ID secret PPPoE tidak valid"))
            }

            val patchBody = JSONObject().apply {
                put("disabled", if (disabled) "true" else "false")
            }.toString().toRequestBody(jsonMediaType)

            val request = Request.Builder()
                .url("${router.baseUrl()}/ppp/secret/$secretId")
                .header("Authorization", Credentials.basic(router.username, router.password))
                .patch(patchBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    throw IOException("RouterOS HTTP ${response.code}: $body")
                }
            }

            if (disabled) {
                // Disconnect any active PPPoE session so isolation takes effect immediately
                runCatching { kickActivePppSession(router, pppoeUsername) }
            }

            val statusText = if (disabled) "diisolir (disabled)" else "diaktifkan kembali"
            Result.success("Akun PPPoE '$pppoeUsername' berhasil $statusText di MikroTik")
        } catch (e: Exception) {
            Result.failure(IOException(formatRouterError(e, router), e))
        }
    }

    private fun kickActivePppSession(router: MikrotikRouter, pppoeUsername: String) {
        val encodedName = URLEncoder.encode(pppoeUsername, "UTF-8")
        val actives = executeGetArray(router, "/ppp/active?name=$encodedName")
        for (i in 0 until actives.length()) {
            val activeId = actives.getJSONObject(i).optString(".id")
            if (activeId.isNotBlank()) {
                val body = JSONObject().apply { put(".id", activeId) }
                    .toString()
                    .toRequestBody(jsonMediaType)
                val req = Request.Builder()
                    .url("${router.baseUrl()}/ppp/active/remove")
                    .header("Authorization", Credentials.basic(router.username, router.password))
                    .post(body)
                    .build()
                client.newCall(req).execute().close()
            }
        }
    }

    private fun fetchInterfaces(router: MikrotikRouter): List<RouterInterfaceStats> {
        val arr = executeGetArray(router, "/interface")
        val list = mutableListOf<RouterInterfaceStats>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                RouterInterfaceStats(
                    id = obj.optString(".id", ""),
                    name = obj.optString("name", "-"),
                    type = obj.optString("type", "-"),
                    rxBytes = obj.optString("rx-byte", "0").toLongOrNull() ?: 0L,
                    txBytes = obj.optString("tx-byte", "0").toLongOrNull() ?: 0L,
                    running = obj.optString("running", "false") == "true",
                    disabled = obj.optString("disabled", "false") == "true"
                )
            )
        }
        return list
    }

    private fun fetchPppActive(router: MikrotikRouter): List<PppActiveSession> {
        val arr = executeGetArray(router, "/ppp/active")
        val list = mutableListOf<PppActiveSession>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                PppActiveSession(
                    id = obj.optString(".id", ""),
                    name = obj.optString("name", "-"),
                    service = obj.optString("service", "pppoe"),
                    callerId = obj.optString("caller-id", "-"),
                    address = obj.optString("address", "-"),
                    uptime = obj.optString("uptime", "-")
                )
            )
        }
        return list
    }

    private fun fetchHotspotActive(router: MikrotikRouter): List<HotspotActiveSession> {
        val arr = executeGetArray(router, "/ip/hotspot/active")
        val list = mutableListOf<HotspotActiveSession>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                HotspotActiveSession(
                    id = obj.optString(".id", ""),
                    user = obj.optString("user", "-"),
                    address = obj.optString("address", "-"),
                    macAddress = obj.optString("mac-address", "-"),
                    uptime = obj.optString("uptime", "-"),
                    bytesIn = obj.optString("bytes-in", "0").toLongOrNull() ?: 0L,
                    bytesOut = obj.optString("bytes-out", "0").toLongOrNull() ?: 0L
                )
            )
        }
        return list
    }

    private fun fetchPppSecrets(router: MikrotikRouter): List<PppSecretItem> {
        val arr = executeGetArray(router, "/ppp/secret")
        val list = mutableListOf<PppSecretItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                PppSecretItem(
                    id = obj.optString(".id", ""),
                    name = obj.optString("name", "-"),
                    profile = obj.optString("profile", "default"),
                    service = obj.optString("service", "any"),
                    disabled = obj.optString("disabled", "false") == "true",
                    comment = obj.optString("comment", "")
                )
            )
        }
        return list
    }

    private fun executeGetObject(router: MikrotikRouter, path: String): JSONObject {
        val body = executeGetRaw(router, path)
        return JSONObject(body)
    }

    private fun executeGetArray(router: MikrotikRouter, path: String): JSONArray {
        val body = executeGetRaw(router, path)
        return JSONArray(body)
    }

    private fun executeGetRaw(router: MikrotikRouter, path: String): String {
        val request = Request.Builder()
            .url("${router.baseUrl()}$path")
            .header("Authorization", Credentials.basic(router.username, router.password))
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${raw.ifBlank { response.message }}")
            }
            return raw
        }
    }

    private fun formatRouterError(e: Exception, router: MikrotikRouter): String {
        val cleanHost = router.cleanHost()
        val detail = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            detail.contains("401") ->
                "Login REST API ditolak (HTTP 401) di $cleanHost:${router.port}. Periksa username & password user MikroTik."
            detail.contains("404") || detail.contains("400") ->
                "Endpoint /rest tidak ditemukan (HTTP 404) di $cleanHost:${router.port}. REST API hanya tersedia di RouterOS v7.1+; untuk RouterOS v6 atau port api 8728, ubah protokol ke 'RouterOS API (8728)'."
            e is javax.net.ssl.SSLHandshakeException ->
                "Sertifikat HTTPS router ($cleanHost:${router.port}) tidak valid/self-signed. Gunakan HTTP lewat VPN atau ganti ke protokol RouterOS API."
            e is java.net.SocketTimeoutException ->
                "Timeout ke $cleanHost:${router.port} (12 detik). Pastikan port forward VPN / firewall mengizinkan akses ke port ${router.port}."
            else ->
                "Gagal terhubung ke ${router.name} ($cleanHost:${router.port}): $detail."
        }
    }
}
