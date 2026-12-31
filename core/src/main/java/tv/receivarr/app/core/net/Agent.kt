package tv.receivarr.app.core.net

/** Who the app says it is when it asks a server for something (the User-Agent header): some providers only serve players they know. */
enum class AgentKind { RECEIVARR, VLC, FIREFOX, CUSTOM }

data class Agent(val kind: AgentKind = AgentKind.RECEIVARR, val custom: String = "") {
    /** The header, for this [version] of the app. One's own text left empty is the app's own name. */
    fun header(version: String): String = when (kind) {
        AgentKind.RECEIVARR -> "Receivarr/$version"
        AgentKind.VLC -> "VLC/3.0.21 LibVLC/3.0.21"
        AgentKind.FIREFOX -> "Mozilla/5.0 (X11; Linux x86_64; rv:140.0) Gecko/20100101 Firefox/140.0"
        // A header holds plain characters only.
        AgentKind.CUSTOM -> custom.filter { it in ' '..'~' }.trim().ifEmpty { "Receivarr/$version" }
    }
}
