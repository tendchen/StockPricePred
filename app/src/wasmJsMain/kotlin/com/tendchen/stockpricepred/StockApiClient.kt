package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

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

private external fun encodeURIComponent(uri: String): String

actual fun wrapUrl(url: String): String {
    return "https://api.allorigins.win/raw?url=" + encodeURIComponent(url)
}
