package com.saleone.core.net

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

sealed class FetchResult {
    data class Success(val html: String, val finalUrl: String) : FetchResult()
    data class Failure(val kind: FailureKind, val message: String) : FetchResult()
}

enum class FailureKind { OFFLINE, TIMEOUT, NOT_FOUND, RESTRICTED, UNSUPPORTED, SERVER, TOO_LARGE, OTHER }

object HttpClient {
    private const val MAX_HTML_BYTES = 4L * 1024 * 1024
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10; Redmi 9C) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36 SaleOne"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** Fetches a page as a normal browser would. No CAPTCHA/login/anti-bot circumvention. */
    fun fetchHtml(url: String): FetchResult {
        val req = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                val code = resp.code
                when {
                    code == 404 || code == 410 -> return FetchResult.Failure(FailureKind.NOT_FOUND, "The page was not found (HTTP $code).")
                    code == 401 || code == 403 || code == 429 -> return FetchResult.Failure(
                        FailureKind.RESTRICTED,
                        "This website restricts automated access (HTTP $code). Use manual entry or copy details from the page."
                    )
                    code >= 500 -> return FetchResult.Failure(FailureKind.SERVER, "The website had a server error (HTTP $code). Try again later.")
                    !resp.isSuccessful -> return FetchResult.Failure(FailureKind.OTHER, "Unexpected response (HTTP $code).")
                }
                val body = resp.body ?: return FetchResult.Failure(FailureKind.OTHER, "Empty response.")
                val type = body.contentType()?.toString().orEmpty()
                if (type.isNotEmpty() && !type.contains("html") && !type.contains("xml") && !type.contains("text")) {
                    return FetchResult.Failure(FailureKind.UNSUPPORTED, "The link is not a web page ($type).")
                }
                if (body.contentLength() > MAX_HTML_BYTES) return FetchResult.Failure(FailureKind.TOO_LARGE, "The page is too large to import.")
                val source = body.source()
                source.request(MAX_HTML_BYTES)
                val html = source.buffer.snapshot().utf8().let { if (it.length > MAX_HTML_BYTES) it.take(MAX_HTML_BYTES.toInt()) else it }
                if (looksLikeChallenge(html)) {
                    return FetchResult.Failure(FailureKind.RESTRICTED, "The website showed a security check (CAPTCHA/bot protection). Sale One does not bypass it — please enter details manually.")
                }
                FetchResult.Success(html, resp.request.url.toString())
            }
        } catch (e: UnknownHostException) {
            FetchResult.Failure(FailureKind.OFFLINE, "No internet connection or the website address does not exist.")
        } catch (e: SocketTimeoutException) {
            FetchResult.Failure(FailureKind.TIMEOUT, "The website took too long to respond.")
        } catch (e: SSLException) {
            FetchResult.Failure(FailureKind.OTHER, "Secure connection failed: ${e.message}")
        } catch (e: IOException) {
            FetchResult.Failure(FailureKind.OFFLINE, "Connection failed: ${e.message ?: "network error"}")
        } catch (e: IllegalArgumentException) {
            FetchResult.Failure(FailureKind.OTHER, "Invalid URL.")
        }
    }

    /** Fetches a JSON endpoint (Shopify .js / products.json, Daraz ajax search). Returns body text or a failure. */
    fun fetchJson(url: String): FetchResult {
        val req = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json,text/javascript,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                val code = resp.code
                if (code == 404 || code == 410) return FetchResult.Failure(FailureKind.NOT_FOUND, "Not found (HTTP $code).")
                if (code == 401 || code == 403 || code == 429) return FetchResult.Failure(FailureKind.RESTRICTED, "Website ne automatic access rok diya (HTTP $code).")
                if (!resp.isSuccessful) return FetchResult.Failure(FailureKind.SERVER, "HTTP $code")
                val body = resp.body ?: return FetchResult.Failure(FailureKind.OTHER, "Empty response.")
                val source = body.source()
                source.request(MAX_HTML_BYTES)
                val text = source.buffer.snapshot().utf8()
                val trimmed = text.trimStart()
                if (!(trimmed.startsWith("{") || trimmed.startsWith("["))) {
                    return if (looksLikeChallenge(text)) FetchResult.Failure(FailureKind.RESTRICTED, "Website ne security check (captcha) dikhaya. Browser mein khol kar dekhein.")
                    else FetchResult.Failure(FailureKind.UNSUPPORTED, "Website ne data nahi diya.")
                }
                FetchResult.Success(text, resp.request.url.toString())
            }
        } catch (e: UnknownHostException) {
            FetchResult.Failure(FailureKind.OFFLINE, "Internet connection nahi hai.")
        } catch (e: SocketTimeoutException) {
            FetchResult.Failure(FailureKind.TIMEOUT, "Website ne jawab dene mein bohat der lagayi.")
        } catch (e: IOException) {
            FetchResult.Failure(FailureKind.OFFLINE, "Connection failed: ${e.message ?: "network error"}")
        } catch (e: IllegalArgumentException) {
            FetchResult.Failure(FailureKind.OTHER, "Invalid URL.")
        }
    }

    fun looksLikeChallenge(html: String): Boolean {
        val h = html.take(20_000).lowercase()
        return (h.contains("captcha") && (h.contains("verify you are human") || h.contains("are you a robot") || h.contains("g-recaptcha") || h.contains("h-captcha"))) ||
            h.contains("cf-challenge") || h.contains("challenge-platform") || h.contains("attention required! | cloudflare") ||
            h.contains("_incapsula_resource") || h.contains("punish?x5secdata") || h.contains("slide to verify")
    }

    /** Downloads an image to [target]; resumable through a .part file. Returns bytes written. */
    @Throws(IOException::class)
    fun downloadTo(url: String, target: File, maxBytes: Long = 15L * 1024 * 1024): Long {
        val part = File(target.parentFile, target.name + ".part")
        val existing = if (part.exists()) part.length() else 0L
        val builder = Request.Builder().url(url).header("User-Agent", USER_AGENT).header("Accept", "image/*")
        if (existing > 0) builder.header("Range", "bytes=$existing-")
        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 403 || resp.code == 401) throw IOException("Image access denied (HTTP ${resp.code})")
            if (!resp.isSuccessful) throw IOException("Image download failed (HTTP ${resp.code})")
            val body = resp.body ?: throw IOException("Empty image response")
            val type = body.contentType()?.type
            if (type != null && type != "image" && type != "application") throw IOException("Link is not an image")
            val append = resp.code == 206 && existing > 0
            target.parentFile?.mkdirs()
            java.io.FileOutputStream(part, append).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    var total = if (append) existing else 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw IOException("Image is larger than ${maxBytes / 1024 / 1024} MB")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) throw IOException("Could not save image")
            return target.length()
        }
    }
}
