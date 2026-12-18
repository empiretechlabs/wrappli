package net.wzmn.wrappli.shell

import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * When Desktop site is on: lay the page out like a PC browser (~1280px wide), not a phone.
 * Spoofs viewport / screen size for layout only — does not change DRM or media keys.
 */
internal object DesktopLayout {
    private const val WIDTH = 1280
    private const val HEIGHT = 800
    private val scripts = java.util.WeakHashMap<WebView, ScriptHandler>()

    fun applyTo(w: WebView, desktop: Boolean) {
        scripts.remove(w)?.remove()
        if (!desktop || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        runCatching { scripts[w] = WebViewCompat.addDocumentStartJavaScript(w, SCRIPT, setOf("*")) }
    }

    private const val SCRIPT = """
(function(){
  var W=$WIDTH, H=$HEIGHT;
  function viewport(){
    var m=document.querySelector('meta[name=viewport]');
    if(!m){ m=document.createElement('meta'); m.name='viewport'; (document.head||document.documentElement).appendChild(m); }
    m.setAttribute('content','width='+W+', initial-scale=1, maximum-scale=5, user-scalable=yes');
  }
  try{
    Object.defineProperty(screen,'width',{get:function(){return W}});
    Object.defineProperty(screen,'availWidth',{get:function(){return W}});
    Object.defineProperty(screen,'height',{get:function(){return H}});
    Object.defineProperty(screen,'availHeight',{get:function(){return H}});
    Object.defineProperty(window,'innerWidth',{get:function(){return W}});
    Object.defineProperty(window,'outerWidth',{get:function(){return W}});
    Object.defineProperty(window,'devicePixelRatio',{get:function(){return 1}});
    Object.defineProperty(navigator,'maxTouchPoints',{get:function(){return 0}});
  }catch(e){}
  if(document.documentElement) viewport();
  else document.addEventListener('DOMContentLoaded', viewport, {once:true});
})();
"""
}
