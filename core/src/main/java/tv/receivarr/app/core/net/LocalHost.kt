package tv.receivarr.app.core.net

/**
 * Whether plain http to [url] leaves the password readable by others: true unless the address is
 * https, on the home network, or a Tailscale one (which encrypts by itself).
 */
fun isExposedHttp(url: String): Boolean {
    if (!url.startsWith("http://", ignoreCase = true)) return false
    val authority = url.substringAfter("://").substringBefore('/')
    val host = (if (authority.startsWith("[")) authority.substringAfter('[').substringBefore(']') else authority.substringBefore(':')).lowercase()
    if (':' in host) return !(host == "::1" || host.startsWith("fd") || host.startsWith("fc") || host.startsWith("fe80"))
    val ip = host.split('.').map { it.toIntOrNull() }.takeIf { p -> p.size == 4 && p.all { it != null && it in 0..255 } }?.filterNotNull()
    if (ip != null) {
        val (a, b) = ip
        return !(a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254) || (a == 100 && b in 64..127))
    }
    // A single word is a name on the home network.
    return '.' in host && listOf(".local", ".lan", ".home", ".home.arpa", ".internal", ".ts.net").none { host.endsWith(it) }
}
