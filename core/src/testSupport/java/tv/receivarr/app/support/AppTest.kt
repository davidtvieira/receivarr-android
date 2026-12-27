package tv.receivarr.app.support

import tv.receivarr.app.core.HasContainer
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.data.SecretBox
import javax.crypto.spec.SecretKeySpec
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import tv.receivarr.app.core.data.Servers
import tv.receivarr.app.core.data.Stage
import tv.receivarr.app.core.data.UserStore
import tv.receivarr.app.core.model.Credentials

/** The real app, started against a [FakeServer]. */
@RunWith(RobolectricTestRunner::class)
abstract class AppTest {
    protected lateinit var server: FakeServer
    protected lateinit var app: CoreContainer
    /** Null: an app built without the companion module. */
    protected open val companionProvider: tv.receivarr.app.core.companion.CompanionProvider? = tv.receivarr.companion.CompanionServer
    protected val login = Credentials("ana", "secret")
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")

    @Before fun startApp() {
        server = FakeServer()
        SecretBox.key = { key }
        // The app's own container where there is an app; core's tests make one.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        app = (context as? HasContainer)?.container ?: CoreContainer(context, "1.0.0", "receivarr-tv", companion = companionProvider)
    }

    @After fun stopApp() {
        // What the app started is let finish first: a write to the store left halfway when a quick test
        // ends would keep it locked for every test after it.
        settleApp()
        app.playback.release()
        // One store per process: leave a new install behind, and no timers of this test running.
        app.scope.cancel()
        settleApp()
        runBlocking {
            app.settings.clear()
            UserStore(ApplicationProvider.getApplicationContext()).clear()
        }
        server.close()
    }

    private fun settleApp() = repeat(20) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }

    /** Lets the app run (its main thread and its timers) until [done]; fails after 30 real seconds (a busy build machine is slow). */
    protected fun waitFor(what: String = "condition", done: () -> Boolean) {
        val until = System.nanoTime() + 30_000_000_000L
        while (!done()) {
            check(System.nanoTime() < until) { "Timed out waiting for $what" }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(5)
        }
    }

    /** Runs a suspending call on the app's scope while keeping its main thread moving. */
    protected fun <T> await(block: suspend () -> T): T {
        var result: Result<T>? = null
        Thread { result = runCatching { runBlocking { block() } } }.start()
        waitFor("a suspending call") { result != null }
        return result!!.getOrThrow()
    }

    /** Signed in and loaded, through the companion or straight to Dispatcharr. */
    protected fun signIn(companion: Boolean = true) {
        await { app.session.saveServers(Servers(server.url, if (companion) server.url else null)) }
        await { app.session.signIn(login) }
        waitFor("the app to be ready") { app.session.stage.value == Stage.Ready }
        waitFor("channels and guide") { app.tv.data.value.guide.isNotEmpty() && app.tv.data.value.channels.isNotEmpty() }
    }

    protected fun channel(id: String) = app.tv.data.value.channel(id)!!
}
