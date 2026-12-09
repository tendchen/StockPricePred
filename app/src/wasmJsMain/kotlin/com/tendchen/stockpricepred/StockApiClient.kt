package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.browser.window

actual fun createHttpClient(): HttpClient {
    return HttpClient(Js) {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
            })
        }
    }
}

actual fun wrapUrl(url: String): String {
    val origin = try { window.location.origin } catch (e: Throwable) { "" }
    val isLocalhost = origin.contains("localhost") || origin.contains("127.0.0.1")

    return if (isLocalhost) {
        url.replace("https://query2.finance.yahoo.com", "/api/yahoo")
           .replace("https://query1.finance.yahoo.com", "/api/yahoo")
           .replace("https://mis.twse.com.tw", "/api/twse")
    } else {
        "https://api.allorigins.win/raw?url=" + url
    }
}
