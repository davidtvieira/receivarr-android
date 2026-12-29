package tv.receivarr.app.core.tailnet

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.Build
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import tailnet.Interfaces
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.net.LocalProxy
import tailnet.Tailnet as Native

/** What Settings shows. [state] is Tailscale's own name for it (Off, Starting, NeedsLogin, Running…). */
data class TailnetState(
    val on: Boolean = false, val state: String = "Off", val loginUrl: String = "", val tailnet: String = "",
    /** This device's own name there. */
    val node: String = "",
) {
    /** False where this copy of the app has no Tailscale that runs: the switch can't be used. */
    val available get() = state != Tailnet.UNAVAILABLE
}

/** Whether the libraries in [libraryDir] ("…/lib/arm64") are ARM ones on a device whose own processor is x86. */
internal fun isTranslated(deviceAbi: String, libraryDir: String) =
    deviceAbi.startsWith("x86") && libraryDir.substringAfterLast('/').startsWith("arm")

/**
 * The app's own place on the viewer's tailnet (no VPN, no Tailscale app): when on, requests to home
 * and Tailscale addresses go through a proxy inside the app.
 */
object Tailnet {
    /** [TailnetState.state] when this copy of the app has no Tailscale that runs on this processor. */
    const val UNAVAILABLE = "Unavailable"

    private val state_ = MutableStateFlow(TailnetState())
    val state = state_.asStateFlow()

    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("tailnet", Context.MODE_PRIVATE)
    @Volatile private var on = false
    /** Open once it is known whether Tailscale can be used: requests made meanwhile wait. */
    @Volatile private var ready = CountDownLatch(1)
    private var watching = false

    /** Set at the first connection, cleared by signing out: from then on there is no direct way home. */
    private var signedIn: Boolean
        get() = prefs.getBoolean("signed_in", false)
        set(value) = prefs.edit().putBoolean("signed_in", value).apply()

    /** An ARM copy on an x86 device (an emulator) goes through a translator, where Go can take the app down. */
    private val translated: Boolean
        get() = isTranslated(Build.SUPPORTED_ABIS.firstOrNull().orEmpty(), app.applicationInfo.nativeLibraryDir.orEmpty())

    /** Starts in a row that ended with the app itself (a crash in the Go code can't be caught). */
    private var unfinished: Int
        get() = prefs.getInt("unfinished", 0)
        set(value) { prefs.edit().putInt("unfinished", value).commit() }

    fun init(context: Context) {
        app = context.applicationContext
        state_.value = if (translated) TailnetState(state = UNAVAILABLE) else TailnetState()
        if (translated) return
        if (!prefs.getBoolean("on", false)) return
        // Turned off after taking the app down, or it would never open again. Once it has worked
        // here, a single one can also be the app being closed at that moment.
        if (unfinished > (if (signedIn) 1 else 0)) {
            unfinished = 0
            prefs.edit().putBoolean("on", false).apply()
        } else {
            set(true)
        }
    }

    fun set(enable: Boolean) {
        if (enable == on) return
        on = enable
        prefs.edit().putBoolean("on", enable).apply()
        state_.value = TailnetState(enable, if (enable) "Starting" else "Off")
        if (!enable) {
            Http.via = null
            ready.countDown()
            unfinished = 0
            thread { synchronized(this) { ifThere { Native.stop() } }; Http.client.connectionPool.evictAll() }
            return
        }
        val latch = CountDownLatch(1).also { ready = it }
        Http.via = LocalProxy(user = "app") {
            latch.await(15, TimeUnit.SECONDS)
            val running = state_.value.state == "Running"
            proxyPort(state_.value.state, signedIn, if (running) Native.port().toInt() else 0) to (if (running) Native.secret() else "")
        }
        thread(name = "tailnet") {
            // What is open directly (a channel playing) is cut and made again through Tailscale.
            if (signedIn) Http.dropDirect()
            if (synchronized(this) { start(latch) }) poll(latch)
        }
    }

    /** False if there is nothing to follow. */
    private fun start(latch: CountDownLatch): Boolean {
        try {
            if (!on) return false
            if (translated) throw UnsatisfiedLinkError("translated")
            unfinished++
            Native.setInterfaces(object : Interfaces {
                override fun list() = interfaces()
            })
            watchNetwork()
            val name = "receivarr-" + Build.MODEL.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
            Native.start(app.filesDir.resolve("tailnet").apply { mkdirs() }.path, name, EncryptedState(app))
            return true
        } catch (e: Exception) {
            state_.value = TailnetState(on, "Failed: ${e.message}")
        } catch (e: LinkageError) {
            // This copy of the app has no Tailscale for the device's processor: the switch goes back and stays off.
            on = false
            Http.via = null
            state_.value = TailnetState(state = UNAVAILABLE)
        }
        unfinished = 0
        latch.countDown()
        return false
    }

    /** Runs [call] unless the Go code isn't there for this processor. */
    private fun ifThere(call: () -> Unit) {
        if (translated) return
        try {
            call()
        } catch (_: LinkageError) {
        }
    }

    /** Follows the state while this [latch]'s run is the current one. */
    private fun poll(latch: CountDownLatch) {
        var asked = false
        var counted = true
        val since = System.nanoTime()
        while (on && ready === latch && Native.port() > 0) {
            val (now, url, name, node) = (Native.status() + "\n\n\n").split('\n')
            if (!on) break
            // It got somewhere, or has been alive for a while (no network): not what ends the app.
            if (counted && ((now != "Starting" && now != "NoState") || System.nanoTime() - since > 10_000_000_000)) {
                counted = false
                unfinished = 0
            }
            val before = state_.value.state
            state_.value = TailnetState(true, now, url, name, node)
            if (now == "Running") signedIn = true
            // Signed in, a request is worth holding until it can go; otherwise until it is known it can't.
            if (now == "Running" || (!signedIn && now != "Starting" && now != "NoState")) latch.countDown()
            // Connections made the other way are cut.
            if (before != now) {
                if (now == "Running") Http.dropDirect() else Http.client.connectionPool.evictAll()
            }
            if (now == "NeedsLogin" && url.isEmpty() && !asked) {
                asked = true
                Native.login()
            }
            Thread.sleep(if (now == "Running") 5_000 else 1_000)
        }
    }

    /** Forgets the Tailscale login on this phone and turns the setting off. */
    fun signOut() {
        thread {
            runCatching { ifThere { Native.logout() } }
            signedIn = false
            set(false)
            synchronized(this) {
                ifThere { Native.stop() }
                EncryptedState(app).clear()
            }
        }
    }

    private fun watchNetwork() {
        if (watching) return
        watching = true
        app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onLinkPropertiesChanged(network: Network, props: LinkProperties) {
                    Native.networkChanged(props.interfaceName.orEmpty())
                    Http.client.connectionPool.evictAll()
                }
            },
        )
    }

    private fun interfaces(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().joinToString("\n") { i ->
            val addresses = i.interfaceAddresses.mapNotNull { a ->
                a.address?.hostAddress?.substringBefore('%')?.let { "$it/${a.networkPrefixLength}" }
            }
            runCatching { "${i.name} ${i.index} ${i.mtu} ${i.isUp} ${i.isLoopback} | ${addresses.joinToString(" ")}" }.getOrDefault("")
        }
    }.getOrDefault("")
}
