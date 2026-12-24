package com.nuvio.app.nawflix

import com.nuvio.app.core.storage.DesktopStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.Socket
import java.net.URI
import java.net.URLEncoder
import java.util.UUID

/**
 * Finds Nawflix on a projector or TV of the local network and gives it the playlists. The projector asks once
 * whether it trusts this computer, then remembers it through a token. Same protocol as PlaylistReceiver on TV.
 */
internal object ProjectorSender {
    private const val PORT = 47113
    private const val PROBE_TIMEOUT_MS = 500
    private const val REPLY_TIMEOUT_MS = 10_000

    /** The projector waits a minute for an answer on its screen. */
    private const val APPROVAL_TIMEOUT_MS = 75_000
    private const val PARALLEL_PROBES = 64

    private const val KEY_COMPUTER = "computer_id"
    private const val KEY_LAST_HOST = "last_host"

    private class Projector(val host: String, val id: String, val name: String)
    private class Reply(val code: Int, val body: String)

    private val store = DesktopStorage.store("nawflix_projector")

    suspend fun send(playlists: String, onStep: (ProjectorStep) -> Unit): ProjectorResult = withContext(Dispatchers.IO) {
        onStep(ProjectorStep.SEARCHING)
        val projector = find() ?: return@withContext ProjectorResult.NotFound
        store.putString(KEY_LAST_HOST, projector.host)

        val tokenKey = "token_${projector.id}"
        store.getString(tokenKey)?.let { token ->
            onStep(ProjectorStep.SENDING)
            val reply = push(projector, token, playlists)
            if (reply?.code != HttpURLConnection.HTTP_UNAUTHORIZED) return@withContext result(projector, reply)
            store.remove(tokenKey)
        }

        onStep(ProjectorStep.WAITING_FOR_APPROVAL)
        val pairing = call(projector.host, "/pair?name=${encode(computerName())}", APPROVAL_TIMEOUT_MS, body = "")
        val token = pairing?.takeIf { it.code == HttpURLConnection.HTTP_OK }?.field("token")
            ?: return@withContext if (pairing?.code == HttpURLConnection.HTTP_FORBIDDEN) ProjectorResult.Refused else ProjectorResult.Failed
        store.putString(tokenKey, token)
        onStep(ProjectorStep.SENDING)
        result(projector, push(projector, token, playlists))
    }

    private fun result(projector: Projector, reply: Reply?): ProjectorResult =
        if (reply?.code == HttpURLConnection.HTTP_OK) ProjectorResult.Sent(projector.name) else ProjectorResult.Failed

    private fun push(projector: Projector, token: String, playlists: String): Reply? =
        call(projector.host, "/playlists", REPLY_TIMEOUT_MS, playlists, token)

    /** The address that worked last time answers at once; otherwise every address of the local network is tried. */
    private suspend fun find(): Projector? = coroutineScope {
        store.getString(KEY_LAST_HOST)?.let(::identify)?.let { return@coroutineScope it }
        val slots = Semaphore(PARALLEL_PROBES)
        neighbours().map { host -> async { slots.withPermit { identify(host) } } }.awaitAll().firstNotNullOfOrNull { it }
    }

    private fun identify(host: String): Projector? {
        val open = runCatching {
            Socket(Proxy.NO_PROXY).use { it.connect(InetSocketAddress(host, PORT), PROBE_TIMEOUT_MS) }
        }.isSuccess
        if (!open) return null
        val reply = call(host, "/nawflix", REPLY_TIMEOUT_MS)?.takeIf { it.code == HttpURLConnection.HTTP_OK } ?: return null
        val id = reply.field("id") ?: return null
        return Projector(host, id, reply.field("name") ?: "ton téléviseur")
    }

    /** The 254 addresses around each private address of this computer. */
    private fun neighbours(): List<String> = NetworkInterface.getNetworkInterfaces().asSequence()
        .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
        .flatMap { it.inetAddresses.asSequence() }
        .filterIsInstance<Inet4Address>()
        .filter { it.isSiteLocalAddress }
        .flatMap { own ->
            val prefix = own.hostAddress.substringBeforeLast('.')
            (1..254).asSequence().map { "$prefix.$it" }.filter { it != own.hostAddress }
        }
        .distinct()
        .toList()

    private fun call(host: String, path: String, timeoutMs: Int, body: String? = null, token: String? = null): Reply? =
        runCatching {
            val connection = URI("http://$host:$PORT$path").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
            try {
                connection.connectTimeout = PROBE_TIMEOUT_MS * 4
                connection.readTimeout = timeoutMs
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("X-Nawflix-Computer", computerId())
                token?.let { connection.setRequestProperty("X-Nawflix-Token", it) }
                if (body != null) {
                    val bytes = body.encodeToByteArray()
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                }
                val code = connection.responseCode
                val stream = if (code < 400) connection.inputStream else connection.errorStream
                Reply(code, stream?.use { it.readNBytes(MAX_REPLY_BYTES).decodeToString() }.orEmpty())
            } finally {
                connection.disconnect()
            }
        }.getOrNull()

    private fun Reply.field(name: String): String? =
        runCatching { Json.parseToJsonElement(body).jsonObject[name]?.jsonPrimitive?.content }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun computerId(): String = store.getString(KEY_COMPUTER)
        ?: UUID.randomUUID().toString().also { store.putString(KEY_COMPUTER, it) }

    private fun computerName(): String = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() } ?: "PC"

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    private const val MAX_REPLY_BYTES = 64 * 1024
}
