package net.wzmn.wrappli.webmanifest

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8

/**
 * Per-app HTTP or SOCKS5 proxy for WebView traffic. Stored as a single URL-like string:
 * `http://[user:pass@]host:port` or `socks5://…`. Blank / null = off (direct).
 *
 * Not included in share links (credentials). Applied with AndroidX ProxyController in the shell.
 */
object ProxySetting {
    const val MAX_CHARS = 512

    data class Parts(
        val host: String,
        val port: Int,
        val user: String = "",
        val pass: String = "",
        val socks: Boolean = false,
    )

    /** Trimmed canonical form for storage, or null if empty / invalid. */
    fun normalize(raw: String?): String? = parse(raw)?.let(::format)

    fun format(p: Parts): String {
        val scheme = if (p.socks) "socks5" else "http"
        val auth = if (p.user.isNotEmpty()) {
            "${enc(p.user)}:${enc(p.pass)}@"
        } else {
            ""
        }
        return "$scheme://$auth${p.host}:${p.port}"
    }

    /**
     * Rule for `ProxyConfig.Builder.addProxyRule`. Null when off.
     * Credentials are embedded when present (WebView / Chromium style).
     */
    fun rule(raw: String?): String? = normalize(raw)

    fun parse(raw: String?): Parts? {
        val t = raw?.trim()?.take(MAX_CHARS)?.takeIf { it.isNotEmpty() } ?: return null
        val withScheme = if ("://" in t) t else "http://$t"
        val u = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val host = u.host?.trim()?.lowercase()?.takeIf { hostOk(it) } ?: return null
        val scheme = u.scheme.orEmpty().lowercase()
        val socks = scheme == "socks5" || scheme == "socks"
        val port = when {
            u.port in 1..65535 -> u.port
            socks -> 1080
            else -> 8080
        }
        val info = u.userInfo.orEmpty()
        val user = if (info.isEmpty()) "" else dec(info.substringBefore(':'))
        val pass = if (':' in info) dec(info.substringAfter(':')) else ""
        if (user.length > 200 || pass.length > 200) return null
        return Parts(host, port, user, pass, socks)
    }

    private fun enc(s: String) = URLEncoder.encode(s, UTF_8).replace("+", "%20")
    private fun dec(s: String) = runCatching { URLDecoder.decode(s, UTF_8) }.getOrDefault(s)

    private fun hostOk(h: String): Boolean {
        if (h.length !in 1..253 || h.any { it <= ' ' || it == '/' }) return false
        if (':' in h) return false
        return h.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
    }
}
