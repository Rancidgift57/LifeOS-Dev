package com.lifeos.dev.integrations.tv

import android.annotation.SuppressLint
import android.content.Context
import com.lifeos.dev.core.security.SecretStore
import com.lifeos.dev.integrations.jenkins.isAllowedUrl
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.UUID
import org.json.JSONArray
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONException
import org.json.JSONObject

enum class TvCommand(val label: String, val uri: String? = null, val button: String? = null) {
    VOLUME_UP("Volume +", "audio/volumeUp"),
    VOLUME_DOWN("Volume −", "audio/volumeDown"),
    MUTE("Mute", "audio/setMute"),
    UNMUTE("Unmute", "audio/setMute"),
    PLAY("Play", "media.controls/play"),
    PAUSE("Pause", "media.controls/pause"),
    STOP("Stop", "media.controls/stop"),
    POWER_OFF("Power off", "system/turnOff"),
    UP("▲", button = "UP"),
    DOWN("▼", button = "DOWN"),
    LEFT("◀", button = "LEFT"),
    RIGHT("▶", button = "RIGHT"),
    OK("OK", button = "ENTER"),
    BACK("Back", button = "BACK"),
    HOME("Home", button = "HOME"),
    CHANNEL_UP("Channel +", button = "CHANNELUP"),
    CHANNEL_DOWN("Channel −", button = "CHANNELDOWN")
}

data class Tv(val id: String, val name: String, val ip: String, val mac: String)

data class TvInfo(val model: String, val services: Set<String>, val inputs: List<Pair<String, String>>)

/** LG webOS TVs on the home network. Each request opens a short authenticated session. */
class LgTv(private val context: Context, tvId: String? = null) {
    private val prefs = context.getSharedPreferences("tv", Context.MODE_PRIVATE)
    val current: Tv? = list().let { all ->
        all.firstOrNull { it.id == (tvId ?: prefs.getString("selected", null)) } ?: all.firstOrNull()
    }
    private val key = SecretStore(context, "tv_${current?.id}")
    private val pinName = "pin_${current?.id}"

    val address get() = current?.ip.orEmpty()
    val paired get() = key.read() != null

    fun list(): List<Tv> {
        val array = JSONArray(prefs.getString("list", "[]"))
        return List(array.length()) {
            val o = array.getJSONObject(it)
            Tv(o.getString("id"), o.getString("name"), o.getString("ip"), o.optString("mac"))
        }
    }

    private fun store(all: List<Tv>) {
        val array = JSONArray()
        all.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("ip", it.ip).put("mac", it.mac)) }
        prefs.edit().putString("list", array.toString()).apply()
    }

    /** Adds a TV, or updates the one with the same address. Private addresses only. */
    fun add(name: String, ip: String, mac: String): Boolean {
        if (!isAllowedUrl("http://${ip.trim()}")) return false
        val old = list().firstOrNull { it.ip == ip.trim() }
        val tv = Tv(old?.id ?: UUID.randomUUID().toString(), name.trim().ifEmpty { "TV ${ip.trim()}" }, ip.trim(), mac.trim())
        store(list().filter { it.id != tv.id } + tv)
        select(tv.id)
        return true
    }

    fun select(id: String) = prefs.edit().putString("selected", id).apply()

    fun forget() {
        key.clear()
        prefs.edit().remove(pinName).apply()
        store(list().filter { it.id != current?.id })
    }

    /** Wake-on-LAN. The TV sends no answer, so success cannot be confirmed. */
    suspend fun powerOn(): String = withContext(Dispatchers.IO) {
        val packet = current?.mac?.let(::magicPacket)
            ?: return@withContext "Add the TV's MAC address to use power on."
        try {
            val broadcast = address.substringBeforeLast('.') + ".255"
            DatagramSocket().use { socket ->
                socket.broadcast = true
                listOf("255.255.255.255", broadcast).forEach {
                    socket.send(DatagramPacket(packet, packet.size, InetAddress.getByName(it), 9))
                }
            }
            "Wake signal sent. It works only if the TV allows network wake-up."
        } catch (e: IOException) {
            "Could not send the wake signal."
        }
    }

    /** Asks the TV what it offers. Empty values mean unknown, not unsupported. */
    suspend fun info(): TvInfo? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (current == null) return@withContext null
            var session: Session? = null
            try {
                val active = connect()
                session = active
                suspend fun ask(uri: String): JSONObject? {
                    active.send("request", uri, uri, JSONObject())
                    val reply = active.next({ it.optString("id") == uri })
                    return if (reply.optString("type") == "response") reply.optJSONObject("payload") else null
                }
                fun items(o: JSONObject?, name: String) =
                    o?.optJSONArray(name)?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
                TvInfo(
                    ask("system/getSystemInfo")?.optString("modelName").orEmpty(),
                    items(ask("api/getServiceList"), "services").map { it.optString("name") }.toSet(),
                    items(ask("tv/getExternalInputList"), "devices").map { it.optString("id") to it.optString("label") }
                )
            } catch (e: TimeoutCancellationException) {
                null
            } catch (e: IOException) {
                null
            } catch (e: JSONException) {
                null
            } finally {
                session?.socket?.close(1000, null)
            }
        }
    }

    suspend fun switchInput(inputId: String): String = lock.withLock {
        withContext(Dispatchers.IO) {
            var session: Session? = null
            try {
                val active = connect()
                session = active
                active.send("request", "input", "tv/switchInput", JSONObject().put("inputId", inputId))
                val reply = active.next({ it.optString("id") == "input" })
                if (reply.optString("type") == "response") "Input changed." else "The TV rejected that input."
            } catch (e: TimeoutCancellationException) {
                "The TV did not answer in time."
            } catch (e: IOException) {
                "Could not control the TV."
            } finally {
                session?.socket?.close(1000, null)
            }
        }
    }

    private suspend fun connect(): Session {
        val client = client()
        return try {
            register(client, "wss://$address:3001")
        } catch (e: IOException) {
            register(client, "ws://$address:3000") // older TVs; needs cleartext allowed
        }
    }

    private class Session(val socket: WebSocket, val incoming: Channel<String>)

    private fun open(client: OkHttpClient, url: String): Session {
        val incoming = Channel<String>(Channel.UNLIMITED)
        val socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                incoming.trySend(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                incoming.close(IOException(t))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                incoming.close(IOException("Closed by TV"))
            }
        })
        return Session(socket, incoming)
    }

    /** Trusts the certificate seen at first connection and rejects any other afterwards. */
    private fun client(): OkHttpClient {
        @SuppressLint("CustomX509TrustManager")
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) =
                throw CertificateException()

            override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) {
                val print = MessageDigest.getInstance("SHA-256").digest(chain[0].encoded)
                    .joinToString("") { "%02x".format(it) }
                val pinned = prefs.getString(pinName, null)
                if (pinned == null) prefs.edit().putString(pinName, print).apply()
                else if (pinned != print) throw CertificateException("TV certificate changed")
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        val host = address
        return OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, trust)
            .hostnameVerifier { name, _ -> name == host }
            .connectTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun Session.next(match: (JSONObject) -> Boolean, millis: Long = 5_000): JSONObject =
        withTimeout(millis) {
            var message: JSONObject
            do message = JSONObject(incoming.receive()) while (!match(message))
            message
        }

    private fun Session.send(type: String, id: String, uri: String?, payload: JSONObject) {
        val message = JSONObject().put("type", type).put("id", id).put("payload", payload)
        if (uri != null) message.put("uri", "ssap://$uri")
        socket.send(message.toString())
    }

    private suspend fun register(client: OkHttpClient, url: String): Session {
        val session = open(client, url)
        try {
            val payload = JSONObject(context.assets.open("webos_register.json").bufferedReader().use { it.readText() })
            val saved = key.read()
            if (saved != null) payload.put("client-key", saved)
            session.send("register", "reg", null, payload)
            // Without a saved key the TV shows a prompt, so wait longer
            val done = session.next(
                { it.optString("type") == "registered" || it.optString("type") == "error" },
                if (saved == null) 60_000 else 5_000
            )
            if (done.optString("type") == "error") throw IOException("Pairing was refused")
            done.getJSONObject("payload").optString("client-key").takeIf { it.isNotEmpty() }?.let(key::save)
            return session
        } catch (e: Throwable) {
            session.socket.cancel()
            throw e
        }
    }

    suspend fun send(command: TvCommand): String = lock.withLock {
        withContext(Dispatchers.IO) {
            if (current == null) return@withContext "Add a TV on the TV screen first."
            val client = client()
            var session: Session? = null
            var input: Session? = null
            try {
                val active = connect()
                session = active
                val button = command.button
                if (button == null) {
                    val payload = JSONObject()
                    if (command == TvCommand.MUTE || command == TvCommand.UNMUTE) {
                        payload.put("mute", command == TvCommand.MUTE)
                    }
                    active.send("request", "cmd", command.uri, payload)
                    val reply = active.next({ it.optString("id") == "cmd" })
                    val ok = reply.optString("type") == "response" &&
                            reply.optJSONObject("payload")?.optBoolean("returnValue", true) != false
                    if (ok) "TV accepted: ${command.label}" else "The TV rejected: ${command.label}"
                } else {
                    active.send("request", "input",
                        "com.webos.service.networkinput/getPointerInputSocket", JSONObject())
                    val path = active.next({ it.optString("id") == "input" })
                        .getJSONObject("payload").getString("socketPath")
                    val pointer = open(client, path)
                    input = pointer
                    if (!pointer.socket.send("type:button\nname:$button\n\n")) throw IOException("Not sent")
                    kotlinx.coroutines.delay(300)
                    "Sent: ${command.label} (the TV does not confirm buttons)"
                }
            } catch (e: TimeoutCancellationException) {
                "The TV did not answer in time."
            } catch (e: IOException) {
                "Could not control the TV: ${e.message}"
            } catch (e: JSONException) {
                "The TV sent a response I could not read."
            } finally {
                input?.socket?.close(1000, null)
                session?.socket?.close(1000, null)
            }
        }
    }

    private companion object {
        val lock = Mutex()
    }
}

fun magicPacket(mac: String): ByteArray? {
    val parts = mac.trim().split(':', '-')
    if (parts.size != 6 || !parts.all { it.matches(Regex("[0-9A-Fa-f]{2}")) }) return null
    val bytes = parts.map { it.toInt(16).toByte() }.toByteArray()
    var packet = ByteArray(6) { 0xFF.toByte() }
    repeat(16) { packet += bytes }
    return packet
}

/** One user-started SSDP search of about three seconds. Returns the addresses that answer. */
suspend fun discoverTvs(): List<String> = withContext(Dispatchers.IO) {
    val found = linkedSetOf<String>()
    val request = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\n" +
            "MX: 2\r\nST: urn:lge-com:service:webos-second-screen:1\r\n\r\n").toByteArray()
    try {
        DatagramSocket().use { socket ->
            socket.soTimeout = 1_000
            socket.send(DatagramPacket(request, request.size, InetAddress.getByName("239.255.255.250"), 1900))
            val end = System.currentTimeMillis() + 3_000
            while (System.currentTimeMillis() < end) {
                val answer = DatagramPacket(ByteArray(2_048), 2_048)
                try {
                    socket.receive(answer)
                    answer.address.hostAddress?.let(found::add)
                } catch (e: SocketTimeoutException) {
                    continue
                }
            }
        }
    } catch (e: IOException) {
        // Multicast is blocked on some networks; manual entry still works
    }
    found.toList()
}
