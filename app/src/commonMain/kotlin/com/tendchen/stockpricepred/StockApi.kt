package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

expect fun createHttpClient(): HttpClient

class StockApi(private val client: HttpClient = createHttpClient()) {

    suspend fun getChart(symbol: String, range: String = "3mo", interval: String = "1d"): String {
        return client.get("https://query1.finance.yahoo.com/v8/finance/chart/$symbol") {
            parameter("range", range)
            parameter("interval", interval)
        }.body()
    }

    suspend fun searchSymbolJson(query: String, quotesCount: Int = 10, newsCount: Int = 0): String {
        return client.get("https://query1.finance.yahoo.com/v1/finance/search") {
            parameter("q", query)
            parameter("quotesCount", quotesCount)
            parameter("newsCount", newsCount)
        }.body()
    }

    suspend fun getTwseStocks(): String {
        return client.get("https://openapi.twse.com.tw/v1/opendata/t187ap03_L").body()
    }

    suspend fun getTpexStocks(): String {
        return client.get("https://www.tpex.org.tw/openapi/v1/mopsfin_t187ap03_O").body()
    }

    suspend fun getTwseRealtime(exCh: String): String {
        return client.get("https://mis.twse.com.tw/stock/api/getStockInfo.jsp") {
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
