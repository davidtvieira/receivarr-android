package tv.receivarr.app.core.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * What follows the viewer to every device and app, by the names the companion keeps it under (the
 * web app uses the same): favourites, look, language, rewind step, stretched pictures,
 * and what they watched and searched for. The rest depends on the device and stays on it.
 */
object SyncedSettings {
    /** Newest first; only what is new is sent, so two devices don't lose each other's. */
    private val HISTORY = setOf("recents", "searches")

    /** Of the device, one copy for whoever is signed in (the others are kept per viewer). */
    val OF_DEVICE = setOf("theme", "accent", "lang", "rewindStep", "stretch", "searches")

    class Changes(val set: Map<String, JsonElement>, val add: Map<String, JsonElement>) {
        val none get() = set.isEmpty() && add.isEmpty()
    }

    /** What of [now] changed here since the server last said [agreed]. Keys it never had are not changes. */
    fun changes(now: Map<String, JsonElement>, agreed: Map<String, JsonElement>): Changes {
        val set = mutableMapOf<String, JsonElement>()
        val add = mutableMapOf<String, JsonElement>()
        for ((k, v) in now) {
            val old = agreed[k] ?: continue
            if (v == old) continue
            val list = (v as? JsonArray).orEmpty()
            if (k !in HISTORY || list.isEmpty()) {
                set[k] = v
                continue
            }
            val known = list.indexOf((old as? JsonArray)?.firstOrNull())
            val fresh = if (known < 0) list else list.take(known)
            if (fresh.isNotEmpty()) add[k] = JsonArray(fresh)
        }
        return Changes(set, add)
    }

    /** The viewer's own part, without what was never touched; [agreed]'s keys are always there. */
    fun of(d: UserData, agreed: Set<String>): Map<String, JsonElement> {
        fun all(x: UserData) = mapOf(
            "favs" to strings(x.profile.favs),
            "favCats" to strings(x.profile.favCats),
            "recents" to strings(x.recents),
            "lastWatched" to buildJsonObject {
                x.lastWatched?.let { w ->
                    put("id", w.channelId)
                    w.programmeStart?.let { put("start", it) }
                }
            },
        )
        val untouched = all(UserData())
        return all(d).filter { (k, v) -> k in agreed || v != untouched[k] }
    }

    /** [d] with the server's [values]. */
    fun into(d: UserData, values: Map<String, JsonElement>): UserData {
        val watched = values["lastWatched"] as? JsonObject
        return d.copy(
            recents = values["recents"]?.let(::texts) ?: d.recents,
            lastWatched = if (watched == null) d.lastWatched else text(watched["id"])?.let { LastWatched(it, (watched["start"] as? JsonPrimitive)?.longOrNull) },
            profile = d.profile.copy(
                favs = values["favs"]?.let(::texts) ?: d.profile.favs,
                favCats = values["favCats"]?.let(::texts) ?: d.profile.favCats,
            ),
        )
    }

    fun strings(l: List<String>) = JsonArray(l.map(::JsonPrimitive))
    fun texts(v: JsonElement): List<String> = (v as? JsonArray).orEmpty().mapNotNull(::text)
    fun text(v: JsonElement?): String? = (v as? JsonPrimitive)?.content
    fun flag(v: JsonElement?): Boolean? = (v as? JsonPrimitive)?.booleanOrNull
    fun number(v: JsonElement?): Int? = (v as? JsonPrimitive)?.intOrNull
}

/** The accent colours by the names shared with the web app. */
internal val ACCENT_NAMES = mapOf(Accent.GREEN to "green", Accent.OCEAN to "blue", Accent.VIOLET to "purple", Accent.AMBER to "orange", Accent.MONO to "mono")
