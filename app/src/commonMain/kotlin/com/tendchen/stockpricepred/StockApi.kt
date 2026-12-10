package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.encodeURLPathPart
import io.ktor.http.encodeURLQueryComponent

expect fun createHttpClient(): HttpClient
expect fun wrapUrl(url: String): String

class StockApi(private val client: HttpClient = createHttpClient()) {

    suspend fun getChart(symbol: String, range: String = "3mo", interval: String = "1d"): String {
        val encodedSymbol = symbol.encodeURLPathPart()
        val fullUrl = "https://query2.finance.yahoo.com/v8/finance/chart/$encodedSymbol?range=$range&interval=$interval"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun searchSymbolJson(query: String, quotesCount: Int = 10, newsCount: Int = 0): String {
        val encodedQuery = query.encodeURLQueryComponent()
        val fullUrl = "https://query2.finance.yahoo.com/v1/finance/search?q=$encodedQuery&quotesCount=$quotesCount&newsCount=$newsCount"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwseStocks(): String {
        return client.get(wrapUrl("https://openapi.twse.com.tw/v1/opendata/t187ap03_L")).body()
    }

    suspend fun getTpexStocks(): String {
        return client.get(wrapUrl("https://www.tpex.org.tw/openapi/v1/mopsfin_t187ap03_O")).body()
    }

    suspend fun getTwseRealtime(exCh: String): String {
        val nonce = kotlin.random.Random.nextLong()
        val fullUrl = "https://mis.twse.com.tw/stock/api/getStockInfo.jsp?ex_ch=$exCh&_=$nonce"
        return client.get(wrapUrl(fullUrl)).body()
    }
}

data class YahooSearchQuote(
    val symbol: String,
    val shortname: String? = null,
    val longname: String? = null,
    val exchDisp: String? = null,
    val typeDisp: String? = null
)
