package com.saleone.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavHostController
import com.saleone.core.UrlCheck
import com.saleone.core.UrlValidator
import com.saleone.core.net.ExtractedProduct
import com.saleone.core.net.PriceChecker
import com.saleone.core.net.ProductExtractor
import com.saleone.data.IdeaEntity
import com.saleone.ui.LocalApp
import com.saleone.ui.Routes
import com.saleone.ui.money
import com.saleone.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONTokener
import java.net.URLEncoder

/**
 * In-app browser. Pages render fully (incl. JavaScript sites like Daraz), then "Import" reads the
 * rendered page the same way a person would see it. No login, captcha or bot-protection is bypassed.
 *
 * mode = "import": create a new product / save idea
 * mode = "source": add the current page as a price source of product [pid]
 * mode = "image":  long-press any image to add it to product [pid]
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(nav: NavHostController, startUrl: String, mode: String, pid: Long) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    var webView by remember { mutableStateOf<WebView?>(null) }
    var address by remember { mutableStateOf(startUrl) }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var canBack by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pickedImage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = canBack) { webView?.goBack() }
    DisposableEffect(Unit) { onDispose { webView?.apply { stopLoading(); destroy() } } }

    fun go(text: String) {
        val t = text.trim()
        val url = when (val c = UrlValidator.validate(t)) {
            is UrlCheck.Valid -> if (t.contains(' ') || !t.contains('.')) "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8") else c.url
            is UrlCheck.Invalid -> "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8")
        }
        webView?.loadUrl(url)
    }

    /** Reads the rendered page HTML and parses product data from it. */
    fun readPage(onResult: (ExtractedProduct?) -> Unit) {
        val wv = webView ?: return
        busy = true
        wv.evaluateJavascript("(function(){return document.documentElement.outerHTML;})()") { raw ->
            scope.launch {
                val html = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                val url = wv.url ?: currentUrl
                val parsed = if (html == null) null else withContext(Dispatchers.Default) {
                    runCatching { ProductExtractor.parse(html, url) }.getOrNull()
                }
                // Shopify: exact price from product JSON
                var e = parsed
                if (e != null && PriceChecker.isShopifyProductUrl(url)) {
                    val pc = withContext(Dispatchers.IO) { runCatching { PriceChecker.check(url) }.getOrNull() }
                    if (pc?.price != null) e = e.copy(pricePaisa = pc.price)
                }
                busy = false
                onResult(e?.takeIf { it.hasUsefulData })
            }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Filled.Close, contentDescription = "Close") }
            OutlinedTextField(
                value = address, onValueChange = { address = it }, singleLine = true,
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(50),
                textStyle = MaterialTheme.typography.bodySmall,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go(address) })
            )
            IconButton(onClick = { webView?.goBack() }, enabled = canBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            IconButton(onClick = { webView?.reload() }) { Icon(Icons.Filled.Refresh, contentDescription = "Reload") }
            IconButton(onClick = {
                val u = webView?.url ?: currentUrl
                val host = UrlValidator.host(u)
                if (host.isBlank() || host.contains("google.")) { ctx.toast("Supplier website kholein"); return@IconButton }
                scope.launch {
                    if (sites.any { UrlValidator.host(it.homeUrl).equals(host, true) }) { ctx.toast("Already in supplier database"); return@launch }
                    val base = "https://" + (if (u.contains("://www.")) "www." else "") + host
                    val platform = detectPlatform(base)
                    app.repo.saveSite(com.saleone.data.SiteEntity(
                        name = host.substringBefore('.').replaceFirstChar { it.uppercase() }, homeUrl = base, saleUrl = u,
                        searchUrl = if (platform == com.saleone.data.Platform.SHOPIFY) "$base/search?q={q}" else "", platform = platform, sort = sites.size + 1
                    ))
                    ctx.toast("🏬 Supplier saved: $host")
                }
            }) { Icon(Icons.Filled.Add, contentDescription = "Save supplier") }
        }
        if (progress in 1..99 || busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val u = request?.url?.toString() ?: return false
                            // Keep http(s) inside; hand intent:// / market:// etc. nowhere (avoids app hijacks)
                            return !(u.startsWith("http://") || u.startsWith("https://"))
                        }
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            url?.let { currentUrl = it; address = it }
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            canBack = view?.canGoBack() == true
                            url?.let { currentUrl = it; address = it }
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) { progress = newProgress }
                    }
                    setOnLongClickListener { v ->
                        val hit = (v as WebView).hitTestResult
                        if (hit.type == WebView.HitTestResult.IMAGE_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                            val src = hit.extra
                            if (!src.isNullOrBlank() && src.startsWith("http")) { pickedImage = src; true } else false
                        } else false
                    }
                    loadUrl(startUrl)
                    webView = this
                }
            }
        )

        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (mode) {
                    "source" -> Button(onClick = {
                        readPage { e ->
                            val url = webView?.url ?: currentUrl
                            scope.launch {
                                app.repo.addSource(pid, siteNameFor(url, sites), url, e?.pricePaisa)
                                ctx.toast(if (e?.pricePaisa != null) "Source add: ${money(e.pricePaisa)}" else "Source add (price khud likhein)")
                                nav.popBackStack()
                            }
                        }
                    }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("➕ Is page ko source banao") }
                    "image" -> Text("Kisi bhi image par lamba dabayein → product mein add ho jayegi.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(6.dp))
                    else -> {
                        OutlinedButton(onClick = {
                            readPage { e ->
                                if (e == null) { ctx.toast("Is page par product nahi mila"); return@readPage }
                                val url = webView?.url ?: currentUrl
                                scope.launch {
                                    app.repo.saveIdea(IdeaEntity(title = e.title ?: "Idea", site = siteNameFor(url, sites), url = url,
                                        price = e.pricePaisa, imageUrl = e.images.firstOrNull().orEmpty()))
                                    ctx.toast("Idea board mein save ⭐")
                                }
                            }
                        }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("⭐ Idea") }
                        Button(onClick = {
                            readPage { e ->
                                if (e == null) { ctx.toast("Is page par product nahi mila — product page kholein"); return@readPage }
                                app.pendingDraft = e.copy(originalUrl = webView?.url ?: currentUrl)
                                nav.navigate(Routes.edit(draft = true))
                            }
                        }, enabled = !busy, modifier = Modifier.weight(1.4f)) { Text("📥 Product import") }
                    }
                }
            }
        }
    }

    pickedImage?.let { img ->
        AlertDialog(
            onDismissRequest = { pickedImage = null },
            title = { Text("Image") },
            text = { Text(if (pid > 0) "Ye image product mein add karein?" else "Image link copy karein?") },
            confirmButton = {
                TextButton(onClick = {
                    pickedImage = null
                    if (pid > 0) scope.launch {
                        val p = app.repo.getProduct(pid) ?: return@launch
                        app.repo.saveProduct(p.copy(images = (p.imageList + img).distinct().joinToString("\n")))
                        ctx.toast("Image add ho gayi ✓")
                    } else {
                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("image", img)); ctx.toast("Copied")
                    }
                }) { Text(if (pid > 0) "Add" else "Copy") }
            },
            dismissButton = { TextButton(onClick = { pickedImage = null }) { Text("Cancel") } }
        )
    }
}

@Suppress("unused")
private fun View.noop() = Unit
