package net.wzmn.wrappli.shell

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import java.util.concurrent.Executor

/**
 * Routes this app's WebView traffic through the proxy in [ShellConfig.proxy], or clears the
 * override when blank. Process-wide for this shell APK (each Wrappli app is its own process).
 */
object SiteProxy {
    private val onThread: Executor = Executor { it.run() }

    /** True when this WebView build can honour an in-app proxy. */
    val supported: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)

    /**
     * Apply or clear. [then] runs when the change is in effect (or immediately if unsupported).
     * Prefer calling before the first [android.webkit.WebView.loadUrl].
     */
    fun apply(config: ShellConfig, then: () -> Unit = {}) {
        if (!supported) {
            then()
            return
        }
        val rule = net.wzmn.wrappli.webmanifest.ProxySetting.rule(config.proxy)
        try {
            if (rule == null) {
                ProxyController.getInstance().clearProxyOverride(onThread, then)
            } else {
                val proxy = ProxyConfig.Builder()
                    .addProxyRule(rule)
                    .addBypassRule("localhost")
                    .addBypassRule("127.0.0.1")
                    .addBypassRule("[::1]")
                    .build()
                ProxyController.getInstance().setProxyOverride(proxy, onThread, then)
            }
        } catch (_: Exception) {
            then()
        }
    }
}
