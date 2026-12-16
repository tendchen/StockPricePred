package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import kotlinx.browser.window

private val webSecClient: HttpClient by lazy { HttpClient(Js) }

actual fun createHttpClient(): HttpClient {
    return HttpClient(Js)
}

actual fun wrapUrl(url: String): String {
    val origin = try { window.location.origin } catch (e: Throwable) { "" }
    val isLocalhost = origin.contains("localhost") || origin.contains("127.0.0.1")

    return if (isLocalhost) {
        url.replace("https://query2.finance.yahoo.com", "/api/yahoo")
           .replace("https://query1.finance.yahoo.com", "/api/yahoo")
           .replace("https://mis.twse.com.tw", "/api/twse")
           .replace("https://openapi.twse.com.tw", "/api/openapi_twse")
           .replace("https://www.tpex.org.tw", "/api/tpex")
    } else {
        "https://stock-proxy.tend-chen.workers.dev/?url=" + url.encodeURLParameter()
    }
}

actual suspend fun fetchYahooQuoteSummaryDirect(symbol: String, modules: String): String? = null

actual suspend fun fetchSecEdgarJson(url: String): String? = try {
    val resp = webSecClient.get(wrapUrl(url))
    if (resp.status.value in 200..299) {
        val text = resp.bodyAsText()
        if (text.trimStart().startsWith("{")) text else null
    } else null
} catch (_: Throwable) {
    null
}
