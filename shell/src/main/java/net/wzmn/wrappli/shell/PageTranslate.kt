package net.wzmn.wrappli.shell

import android.content.Context
import android.net.Uri
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Translate the current page with Google Translate. The page stays in this WebView
 * (`https://translate.google.com/translate?…`); the original address is in `u`.
 */
object PageTranslate {
    private val HOSTS = setOf(
        "translate.google.com",
        "translate.googleusercontent.com",
        "translate.google.co.uk",
    )

    fun isTranslated(url: String?): Boolean {
        val host = url?.let { Uri.parse(it).host }?.lowercase() ?: return false
        return host in HOSTS || host.startsWith("translate.google.")
    }

    /** The address that was translated, or [url] if this is not a translate page. */
    fun originalOf(url: String): String {
        if (!isTranslated(url)) return url
        val u = Uri.parse(url).getQueryParameter("u") ?: return url
        return runCatching { URLDecoder.decode(u, Charsets.UTF_8.name()) }.getOrDefault(u)
    }

    fun targetLang(context: Context, appLanguage: String): String {
        val raw = appLanguage.ifBlank {
            context.resources.configuration.locales[0]?.toLanguageTag()
                ?: Locale.getDefault().toLanguageTag()
        }
        val tag = raw.replace('_', '-')
        return when {
            tag.startsWith("zh-TW", true) || tag.startsWith("zh-HK", true) || tag.startsWith("zh-Hant", true) -> "zh-TW"
            tag.startsWith("zh", true) -> "zh-CN"
            else -> tag.substringBefore('-').ifBlank { "en" }.lowercase()
        }
    }

    fun translateUrl(page: String, lang: String): String {
        val original = originalOf(page)
        val encoded = URLEncoder.encode(original, Charsets.UTF_8.name())
        return "https://translate.google.com/translate?sl=auto&tl=$lang&u=$encoded"
    }

    /** True when the page language is already [target] (so auto translate can skip). */
    fun sameLang(pageLang: String?, target: String): Boolean {
        val page = pageLang?.trim()?.trim('"')?.lowercase()?.replace('_', '-') ?: return false
        if (page.isEmpty() || page == "null") return false
        val t = target.lowercase()
        return page == t || page.startsWith("$t-") || t.startsWith("$page-")
    }

    /** JavaScript that reports the page language, as a JSON string (quoted). */
    const val LANG_JS = "(function(){var d=document.documentElement;return (d&&d.lang)||(document.querySelector('meta[http-equiv=content-language]')||{}).content||'';})()"
}
