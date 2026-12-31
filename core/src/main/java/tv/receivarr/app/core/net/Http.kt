package tv.receivarr.app.core.net

import java.io.IOException
import javax.net.SocketFactory
import java.util.concurrent.ConcurrentHashMap
import java.net.Socket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** A non-2xx answer. [code] lets callers tell "wrong login" from "server down". */
class HttpException(val code: Int, val body: String) : IOException("HTTP $code")

val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
}

/**
 * A proxy inside the app that reaches home and Tailscale addresses (the phone's Tailscale setting).
 * [endpoint] gives its port and password, waiting for it to start; port 0 = not there, go direct;
 * [BLOCKED] = it must be used and isn't connected, so requests for home fail.
 */
class LocalProxy(val user: String, val endpoint: () -> Pair<Int, String>) {
    companion object {
        const val BLOCKED = -1
    }
}

/** Whether [host] is one only the home network or the tailnet knows. */
internal fun isHomeHost(host: String): Boolean {
    val h = host.lowercase()
    if (':' in h) return h.startsWith("fd") || h.startsWith("fc")
    val ip = h.split('.').map { it.toIntOrNull() }.takeIf { p -> p.size == 4 && p.all { it != null && it in 0..255 } }?.filterNotNull()
    if (ip != null) {
        val (a, b) = ip
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 100 && b in 64..127)
    }
    if (h == "localhost") return false
    return '.' !in h || listOf(".ts.net", ".local", ".lan", ".home", ".home.arpa", ".internal").any { h.endsWith(it) }
}

object Http {
    @Volatile var via: LocalProxy? = null

    private val route = object : ProxySelector() {
        override fun select(uri: URI): List<Proxy> {
            val direct = listOf(Proxy.NO_PROXY)
            val host = uri.host?.removeSurrounding("[", "]") ?: return direct
            val proxy = via?.takeIf { isHomeHost(host) } ?: return system?.select(uri) ?: direct
            val port = proxy.endpoint().first
            // Blocked: port 1, where nothing can listen, so the connection is refused.
            return if (port == 0) direct else listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", if (port > 0) port else 1)))
        }

        private val system: ProxySelector? = ProxySelector.getDefault()

        override fun connectFailed(uri: URI, sa: SocketAddress, ioe: IOException) = Unit
    }

    /** Connections open now, to find those made without the proxy. */
    private val open: MutableSet<Tracked> = ConcurrentHashMap.newKeySet()

    private class Tracked : Socket() {
        @Volatile var home = false

        override fun connect(endpoint: SocketAddress, timeout: Int) {
            val to = endpoint as? InetSocketAddress
            home = to != null && (isHomeHost(to.hostString) || to.address?.hostAddress?.let(::isHomeHost) == true)
            open += this
            super.connect(endpoint, timeout)
        }

        override fun close() {
            open -= this
            super.close()
        }
    }

    private val sockets = object : SocketFactory() {
        override fun createSocket(): Socket = Tracked()
        override fun createSocket(host: String, port: Int) = createSocket().apply { connect(InetSocketAddress(host, port)) }
        override fun createSocket(host: InetAddress, port: Int) = createSocket().apply { connect(InetSocketAddress(host, port)) }
        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int) =
            createSocket().apply { bind(InetSocketAddress(localHost, localPort)); connect(InetSocketAddress(host, port)) }
        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int) =
            createSocket().apply { bind(InetSocketAddress(localAddress, localPort)); connect(InetSocketAddress(address, port)) }
    }

    /** Closes every connection made straight to a home or tailnet address, playing ones included. */
    fun dropDirect() {
        open.filter { it.home }.forEach { runCatching { it.close() } }
        client.connectionPool.evictAll()
    }

    /** Whether a request for [host] may go over a connection made through [proxy]. */
    private fun allowed(host: String, proxy: Proxy?): Boolean {
        val mine = via?.takeIf { isHomeHost(host) } ?: return true
        val port = mine.endpoint().first
        val address = proxy?.address() as? InetSocketAddress
        return port == 0 || (port > 0 && address?.port == port && address.hostString == "127.0.0.1")
    }

    /** The password header, when [proxy] is ours. */
    private fun pass(proxy: Proxy?): String? {
        val mine = via ?: return null
        val address = proxy?.address() as? InetSocketAddress ?: return null
        val (port, secret) = mine.endpoint()
        return if (address.port == port && address.hostString == "127.0.0.1") Credentials.basic(mine.user, secret) else null
    }

    /**
     * A bearer token for requests that need one but are made by others (the video player opening
     * a recording file in Dispatcharr mode): given the URL, the token, or null to leave it as is.
     */
    @Volatile var authorise: ((String) -> String?)? = null

    /** Settings' User agent, and the version it says when that is the app itself. */
    @Volatile var agent = Agent()
    @Volatile var version = ""

    val client: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(route)
        .socketFactory(sockets)
        // https: the password goes on the CONNECT, never to the server itself.
        .proxyAuthenticator { r, res -> if (res.request.header("Proxy-Authorization") != null) null else pass(r?.proxy)?.let { res.request.newBuilder().header("Proxy-Authorization", it).build() } }
        .addNetworkInterceptor { chain ->
            // A connection made before the proxy was required is not used for another request.
            if (!allowed(chain.request().url.host, chain.connection()?.route()?.proxy)) throw IOException("Tailscale is not connected")
            val pass = if (chain.request().isHttps) null else pass(chain.connection()?.route()?.proxy)
            chain.proceed(if (pass != null) chain.request().newBuilder().header("Proxy-Authorization", pass).build() else chain.request())
        }
        .addInterceptor { chain ->
            val req = chain.request()
            val token = if (req.header("Authorization") == null) authorise?.invoke(req.url.toString()) else null
            chain.proceed(
                req.newBuilder().apply {
                    if (token != null) header("Authorization", "Bearer $token")
                    if (req.header("User-Agent") == null) header("User-Agent", agent.header(version))
                }.build(),
            )
        }
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Same pool, short timeouts: used for "is this server there?" checks. */
    val quick: OkHttpClient get() = if (via == null) quickDirect else quickAway

    private val quickDirect by lazy { client.newBuilder().callTimeout(5, TimeUnit.SECONDS).build() }
    /** Away from home the first connection takes longer. */
    private val quickAway by lazy { client.newBuilder().connectTimeout(20, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build() }

    private val JSON_TYPE = "application/json".toMediaType()

    suspend fun getJson(url: String, token: String? = null, client: OkHttpClient = this.client): JsonElement =
        json.parseToJsonElement(getText(url, token, client))

    suspend fun getText(url: String, token: String? = null, client: OkHttpClient = this.client): String =
        execute(client, request(url, token).build()) { it.body.string() }

    suspend fun postJson(url: String, body: JsonElement, token: String? = null): JsonElement {
        val req = request(url, token).post(body.toString().toRequestBody(JSON_TYPE)).build()
        return json.parseToJsonElement(execute(client, req) { it.body.string() })
    }

    /** POST without a body, or DELETE ([delete] = true); answers are ignored, failures throw. */
    suspend fun send(url: String, token: String?, delete: Boolean = false) {
        val req = request(url, token).apply { if (delete) delete() else post(ByteArray(0).toRequestBody(null)) }.build()
        execute(client, req) { }
    }

    /** Runs [req] and hands the open response to [read]; non-2xx answers throw [HttpException]. */
    suspend fun <T> execute(client: OkHttpClient, req: Request, read: (Response) -> T): T =
        withContext(Dispatchers.IO) {
            client.newCall(req).await().use { res ->
                if (!res.isSuccessful) throw HttpException(res.code, res.body.string().take(500))
                read(res)
            }
        }

    private fun request(url: String, token: String?) = Request.Builder().url(url).apply {
        if (token != null) header("Authorization", "Bearer $token")
    }
}

/** Suspends on an OkHttp call; cancelling the coroutine cancels the request. */
suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
    cont.invokeOnCancellation { cancel() }
}

/** Percent-encoded for a URL's query. */
fun String.urlEncoded(): String = URLEncoder.encode(this, "UTF-8")
