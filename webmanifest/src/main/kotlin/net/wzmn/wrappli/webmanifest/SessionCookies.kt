package net.wzmn.wrappli.webmanifest

/**
 * Session cookies the user pastes so an app opens already signed in. Formats accepted:
 * - Browser "Cookie" header: `name=value; name2=value2`
 * - One `name=value` (or full `Set-Cookie` line) per line
 * - JSON array from Cookie-Editor / EditThisCookie: `[{ "name", "value", "domain", "path", ... }]`
 *
 * Only the user's own session should be pasted. Kept in Wrappli and sent to the app; not shared
 * in share links.
 */
object SessionCookies {
    /** Room under the live-config size cap for the rest of the settings. */
    const val MAX_CHARS = 48_000

    data class Entry(val url: String, /** Argument for [android.webkit.CookieManager.setCookie]. */ val setCookie: String)

    /** Trimmed paste for storage, or null if empty. Truncated to [MAX_CHARS]. */
    fun normalize(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_CHARS)

    /**
     * Turns [raw] into CookieManager rows for [siteUrl] (the app's start address). Unknown shapes
     * yield an empty list (the paste is kept; the user can fix it).
     */
    fun parse(raw: String, siteUrl: String): List<Entry> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val base = siteOrigin(siteUrl) ?: return emptyList()
        if (text.startsWith("[")) return parseJson(text, base)
        return parseText(text, base)
    }

    private fun parseJson(text: String, base: String): List<Entry> = runCatching {
        val list = Json.parse(text) as? List<*> ?: return emptyList()
        list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val name = (m["name"] as? String)?.trim().orEmpty()
            val value = m["value"] as? String ?: return@mapNotNull null
            if (name.isEmpty() || !cookieNameOk(name)) return@mapNotNull null
            val domain = (m["domain"] as? String)?.trim().orEmpty()
            val path = (m["path"] as? String)?.trim()?.ifEmpty { "/" } ?: "/"
            val secure = m["secure"] == true
            val httpOnly = m["httpOnly"] == true || m["httponly"] == true
            val url = if (domain.isNotEmpty()) cookieUrl(domain, base) else base
            val attrs = buildString {
                append(name).append('=').append(value)
                if (domain.isNotEmpty()) append("; Domain=").append(domain)
                append("; Path=").append(path)
                if (secure) append("; Secure")
                if (httpOnly) append("; HttpOnly")
            }
            Entry(url, attrs)
        }
    }.getOrDefault(emptyList())

    private fun parseText(text: String, base: String): List<Entry> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        // Netscape cookie file: tab-separated domain, flag, path, secure, expiry, name, value
        if (lines.any { it.split('\t').size >= 7 }) {
            return lines.mapNotNull { line ->
                val p = line.split('\t')
                if (p.size < 7) return@mapNotNull null
                val domain = p[0].trim()
                val path = p[2].trim().ifEmpty { "/" }
                val secure = p[3].equals("TRUE", true)
                val name = p[5].trim()
                val value = p[6]
                if (!cookieNameOk(name)) return@mapNotNull null
                val attrs = buildString {
                    append(name).append('=').append(value)
                    append("; Domain=").append(domain)
                    append("; Path=").append(path)
                    if (secure) append("; Secure")
                }
                Entry(cookieUrl(domain, base), attrs)
            }
        }
        // One cookie per line, or a single Cookie header on one line.
        val parts = if (lines.size == 1 && ';' in lines[0] && !lines[0].contains("Domain=", ignoreCase = true)) {
            lines[0].removePrefix("Cookie:").removePrefix("cookie:").split(';').map { it.trim() }
        } else {
            lines.map { it.removePrefix("Set-Cookie:").removePrefix("set-cookie:").trim() }
        }
        return parts.mapNotNull { part ->
            if (part.isEmpty()) return@mapNotNull null
            val name = part.substringBefore('=', "").trim()
            if (!cookieNameOk(name)) return@mapNotNull null
            // Already a Set-Cookie-like line with attributes, or name=value only.
            Entry(base, part)
        }
    }

    private fun cookieNameOk(name: String) =
        name.isNotEmpty() && name.none { it <= ' ' || it == ';' || it == ',' } && !name.startsWith("$")

    private fun siteOrigin(siteUrl: String): String? = runCatching {
        val u = java.net.URI(siteUrl)
        if (u.scheme.isNullOrBlank() || u.host.isNullOrBlank()) null
        else "${u.scheme.lowercase()}://${u.host.lowercase()}" +
            if (u.port != -1 && u.port != u.toURL().defaultPort) ":${u.port}" else ""
    }.getOrNull()

    private fun cookieUrl(domain: String, fallback: String): String {
        val host = domain.trim().removePrefix(".").lowercase()
        if (host.isEmpty()) return fallback
        val scheme = fallback.substringBefore("://").ifEmpty { "https" }
        return "$scheme://$host/"
    }
}
