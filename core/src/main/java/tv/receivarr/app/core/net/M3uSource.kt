package tv.receivarr.app.core.net

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Duration
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.Group
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.model.XtreamAccount

/** One entry of a playlist. */
data class M3uEntry(val id: String, val url: String, val name: String, val num: Int, val group: String, val logo: String?, val tvgId: String?)

/** A playlist's channels and the guide address it names (if any). */
data class M3uList(val entries: List<M3uEntry>, val guide: String?)

private val ATTRIBUTE = Regex("([\\w-]+)=\"([^\"]*)\"")
private val COMMA_OUTSIDE_QUOTES = Regex(",(?=[^\"]*$)")

/** A number from the first [bytes] of the SHA-1 of [text], without its first 4 bits. */
private fun number(text: String, bytes: Int): Long =
    MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).take(bytes)
        .fold(0L) { n, b -> n * 256 + (b.toInt() and 0xff) } and ((1L shl (bytes * 8 - 4)) - 1)

/** Two addresses that come to the same short number get a longer one, both, whichever is first. */
private fun withIds(entries: List<M3uEntry>): List<M3uEntry> {
    val shared = entries.map { it.url }.distinct().groupingBy { number(it, 4) }.eachCount().filterValues { it > 1 }.keys
    val taken = HashSet<Long>()
    return entries.map { e ->
        var id = number(e.url, 4)
        if (id in shared) id = number(e.url, 7)
        var again = 2
        while (!taken.add(id)) id = number("${e.url}\n${again++}", 7) // the same address twice
        e.copy(id = id.toString())
    }
}

/** Reads M3U text. A channel's id comes from its stream address, so it survives the list changing order. */
fun parseM3u(text: String): M3uList {
    val entries = ArrayList<M3uEntry>()
    var guide: String? = null
    var attrs: Map<String, String>? = null
    var title = ""
    var group = ""
    for (raw in text.removePrefix("\uFEFF").lineSequence()) {
        val line = raw.trim()
        when {
            line.isEmpty() -> Unit
            line.startsWith("#EXTM3U") -> {
                val a = attributes(line)
                guide = (a["url-tvg"] ?: a["x-tvg-url"])?.substringBefore(',')?.trim()?.ifEmpty { null }
            }
            line.startsWith("#EXTINF") -> {
                attrs = attributes(line)
                title = COMMA_OUTSIDE_QUOTES.find(line)?.let { line.substring(it.range.first + 1).trim() }.orEmpty()
                group = ""
            }
            line.startsWith("#EXTGRP:") -> group = line.substring(8).trim()
            !line.startsWith("#") -> attrs?.let { a ->
                val order = entries.size + 1
                entries += M3uEntry(
                    id = "", // once all are known
                    url = line,
                    name = a["tvg-name"]?.ifEmpty { null } ?: title.ifEmpty { "Channel $order" },
                    num = a["tvg-chno"]?.toDoubleOrNull()?.toInt() ?: a["channel-number"]?.toDoubleOrNull()?.toInt() ?: order,
                    group = a["group-title"]?.ifEmpty { null } ?: group.ifEmpty { "Channels" },
                    logo = a["tvg-logo"]?.ifEmpty { null },
                    tvgId = a["tvg-id"]?.ifEmpty { null },
                )
                attrs = null
            }
        }
    }
    return M3uList(withIds(entries), guide)
}

private fun attributes(line: String) = ATTRIBUTE.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

/**
 * An M3U playlist at [url] with its guide at [guideUrl] (else the one the list names). The last copy
 * read is kept in [copy], so the channels still play when the list's server can't be reached.
 */
class M3uSource(private val url: String, private val guideUrl: String?, private val copy: File) : ChannelSource {
    @Volatile private var list: M3uList? = null
    @Volatile private var urls: Map<String, String> = emptyMap()

    private suspend fun load(): M3uList = withContext(Dispatchers.IO) {
        val text = try {
            fetch(url).also { runCatching { copy.writeText(it) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (copy.exists()) copy.readText() else throw e
        }
        read(text)
    }

    private fun read(text: String) = parseM3u(text).also {
        if (it.entries.isEmpty()) throw IOException("The playlist has no channels")
        list = it
        urls = it.entries.associate { e -> e.id to e.url }
    }

    /** Reads the saved copy, without the network; false when there is none. */
    suspend fun openCopy(): Boolean = withContext(Dispatchers.IO) { runCatching { read(copy.readText()) }.isSuccess }

    private suspend fun fetch(from: String): String {
        val req = Request.Builder().url(from).build()
        return Http.execute(Http.client.newBuilder().readTimeout(Duration.ofSeconds(120)).build(), req) {
            it.body.byteStream().unzipped().reader().readText()
        }
    }

    override suspend fun version(): String? = null

    override suspend fun login(c: Credentials): XtreamAccount {
        try {
            if (list == null) load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw LoginError.Unreachable
        }
        return XtreamAccount("Active", maxConnections = 0, activeConnections = 0)
    }

    override suspend fun groups(c: Credentials): List<Group> =
        (list ?: load()).entries.map { it.group }.distinct().map { Group(it, it) }

    override suspend fun channels(c: Credentials): List<Channel> = load().entries
        .map { Channel(id = it.id, name = it.name, num = it.num, archiveDays = 0, groupId = it.group, icon = it.logo, epgId = it.tvgId) }
        .sortedBy { it.num }

    override suspend fun guide(c: Credentials, window: LongRange): Map<String, List<Programme>> {
        val from = guideUrl?.ifBlank { null } ?: (list ?: load()).guide ?: return emptyMap()
        if (from.toHttpUrlOrNull() == null) return emptyMap()
        val req = Request.Builder().url(from).build()
        return Http.execute(Http.client.newBuilder().readTimeout(Duration.ofSeconds(120)).build(), req) {
            XmltvParser.parse(it.body.byteStream().unzipped(), window)
        }
    }

    override fun liveUrl(c: Credentials, channelId: String, hls: Boolean): String = urls[channelId].orEmpty()

    /** A playlist has no catch-up (no channel says it has). */
    override fun timeshiftUrl(c: Credentials, channelId: String, startUtc: String, minutes: Int): String = liveUrl(c, channelId)
}

/** The stream as it is, or unpacked when it is a gzip file. */
private fun java.io.InputStream.unzipped(): java.io.InputStream {
    val buffered = buffered()
    buffered.mark(2)
    val gzip = buffered.read() == 0x1f && buffered.read() == 0x8b
    buffered.reset()
    return if (gzip) GZIPInputStream(buffered) else buffered
}
