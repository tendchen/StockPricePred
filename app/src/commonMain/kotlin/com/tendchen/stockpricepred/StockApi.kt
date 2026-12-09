package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

expect fun createHttpClient(): HttpClient
expect fun wrapUrl(url: String): String

class StockApi(private val client: HttpClient = createHttpClient()) {

    suspend fun getChart(symbol: String, range: String = "3mo", interval: String = "1d"): String {
        val targetUrl = wrapUrl("https://query1.finance.yahoo.com/v8/finance/chart/$symbol")
        return client.get(targetUrl) {
            parameter("range", range)
            parameter("interval", interval)
        }.body()
    }

    suspend fun searchSymbolJson(query: String, quotesCount: Int = 10, newsCount: Int = 0): String {
        val targetUrl = wrapUrl("https://query1.finance.yahoo.com/v1/finance/search")
        return client.get(targetUrl) {
            parameter("q", query)
            parameter("quotesCount", quotesCount)
            parameter("newsCount", newsCount)
        }.body()
    }

    suspend fun getTwseStocks(): String {
        return client.get(wrapUrl("https://openapi.twse.com.tw/v1/opendata/t187ap03_L")).body()
    }

    suspend fun getTpexStocks(): String {
        return client.get(wrapUrl("https://www.tpex.org.tw/openapi/v1/mopsfin_t187ap03_O")).body()
    }

    suspend fun getTwseRealtime(exCh: String): String {
        val targetUrl = wrapUrl("https://mis.twse.com.tw/stock/api/getStockInfo.jsp")
        return client.get(targetUrl) {
            parameter("ex_ch", exCh)
            parameter("_", kotlin.random.Random.nextLong())
        }.body()
    }
}

data class YahooSearchQuote(
    val symbol: String,
    val shortname: String? = null,
    val longname: String? = null,
    val exchDisp: String? = null,
    val typeDisp: String? = null
)
