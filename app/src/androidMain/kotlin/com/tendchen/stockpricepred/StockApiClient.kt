package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

actual fun createHttpClient(): HttpClient {
    return HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(20, TimeUnit.SECONDS)
                readTimeout(90, TimeUnit.SECONDS)
                writeTimeout(30, TimeUnit.SECONDS)
            }
        }
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
            })
        }
    }
}

actual fun wrapUrl(url: String): String = url

private object YahooQuoteSummarySession {
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val hostKey = url.topPrivateDomain() ?: url.host
            val existing = cookieStore[hostKey].orEmpty().associateBy { it.name }.toMutableMap()
            cookies.forEach { existing[it.name] = it }
            cookieStore[hostKey] = existing.values.toList()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val hostKey = url.topPrivateDomain() ?: url.host
            return cookieStore[hostKey].orEmpty()
        }
    }

    private val okHttp = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedCrumb: String? = null

    @Volatile
    private var cachedAtMs: Long = 0L

    private fun refreshCrumb(): String? {
        val now = System.currentTimeMillis()
        val existing = cachedCrumb
        if (!existing.isNullOrBlank() && (now - cachedAtMs) <= 1_800_000L) {
            return existing
        }
        return try {
            val seedReq = Request.Builder()
                .url("https://fc.yahoo.com")
                .header("User-Agent", UA)
                .get()
                .build()
            okHttp.newCall(seedReq).execute().use { /* collects A3/B cookies */ }

            val crumbReq = Request.Builder()
                .url("https://query1.finance.yahoo.com/v1/test/getcrumb")
                .header("User-Agent", UA)
                .get()
                .build()
            val crumb = okHttp.newCall(crumbReq).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.trim() else null
            }
            if (!crumb.isNullOrBlank() && !crumb.startsWith("{") && !crumb.startsWith("<")) {
                cachedCrumb = crumb
                cachedAtMs = now
                crumb
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun fetch(symbol: String, modules: String): String? {
        val crumb = refreshCrumb() ?: return null
        val encSymbol = URLEncoder.encode(symbol.uppercase().trim(), "UTF-8")
        val encModules = URLEncoder.encode(modules, "UTF-8")
        val encCrumb = URLEncoder.encode(crumb, "UTF-8")
        val url =
            "https://query2.finance.yahoo.com/v10/finance/quoteSummary/$encSymbol?modules=$encModules&crumb=$encCrumb"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .get()
            .build()
        return try {
            okHttp.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    resp.body?.string()
                } else {
                    if (resp.code == 401 || resp.code == 403) {
                        cachedCrumb = null
                    }
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }
}

actual suspend fun fetchYahooQuoteSummaryDirect(symbol: String, modules: String): String? =
    withContext(Dispatchers.IO) {
        YahooQuoteSummarySession.fetch(symbol, modules)
    }

private val secOkHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

actual suspend fun fetchSecEdgarJson(url: String): String? =
    withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "StockPricePredApp/1.0 (tendchen@github.com)")
                .header("Accept", "application/json")
                .get()
                .build()
            secOkHttp.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (_: Throwable) {
            null
        }
    }
