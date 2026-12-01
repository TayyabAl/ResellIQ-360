package com.saleone.core.net

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Second network path: loads a public URL in an invisible WebView (Chrome engine, same as the
 * in-app Ad Library) and returns the page text. Used when the normal HTTP client cannot connect
 * on a phone / network (e.g. "Failed to connect to …:443") although the browser engine can.
 */
object WebFetcher {

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun text(context: Context, url: String, timeoutMs: Long = 30_000): String? = withContext(Dispatchers.Main) {
        val web = WebView(context.applicationContext)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        try {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<String?> { cont ->
                    web.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, u: String?) {
                            view?.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})();") { r ->
                                val txt = runCatching { JSONTokener(r).nextValue() as? String }.getOrNull()
                                if (cont.isActive) cont.resume(txt)
                            }
                        }

                        override fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {
                            if (failingUrl == url && cont.isActive) cont.resume(null)
                        }
                    }
                    web.loadUrl(url)
                }
            }
        } finally {
            web.stopLoading()
            web.destroy()
        }
    }
}
