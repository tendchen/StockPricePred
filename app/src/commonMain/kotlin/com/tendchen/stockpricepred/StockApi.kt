package com.tendchen.stockpricepred

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.encodeURLQueryComponent

expect fun createHttpClient(): HttpClient
expect fun wrapUrl(url: String): String
expect suspend fun fetchYahooQuoteSummaryDirect(symbol: String, modules: String): String?
expect suspend fun fetchSecEdgarJson(url: String): String?

class StockApi(private val client: HttpClient = createHttpClient()) {

    suspend fun getChart(
        symbol: String,
        range: String = "3mo",
        interval: String = "1d",
        includePrePost: Boolean = false
    ): String {
        val encodedSymbol = symbol.encodeURLPathPart()
        val prePostParam = if (includePrePost) "&includePrePost=true" else ""
        val fullUrl = "https://query2.finance.yahoo.com/v8/finance/chart/$encodedSymbol?range=$range&interval=$interval$prePostParam"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getRobinhood24x5Historicals(symbol: String): String {
        val normalized = symbol.uppercase().trim().replace("-", ".")
        val encodedSymbol = normalized.encodeURLPathPart()
        val fullUrl = "https://api.robinhood.com/marketdata/historicals/$encodedSymbol/?interval=5minute&span=day&bounds=24_5"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwRealtimeChart(symbol: String): String {
        val normalized = symbol.uppercase().trim()
        val encodedSymbols = "[\"$normalized\"]".encodeURLQueryComponent()
        val refreshSec = currentEpochSeconds()
        val fullUrl = "https://tw.stock.yahoo.com/_td-stock/api/resource/FinanceChartService.ApacLibraCharts;autoRefresh=$refreshSec;symbols=$encodedSymbols;type=tick"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwPriceVolumes(symbol: String): String {
        val normalized = symbol.uppercase().trim().encodeURLPathPart()
        val nonce = currentEpochSeconds()
        val fullUrl = "https://tw.stock.yahoo.com/_td-stock/api/resource/StockServices.priceByVolumes;symbol=$normalized?_=$nonce"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwStockQuoteDetails(symbol: String): String {
        val normalized = symbol.uppercase().trim().encodeURLPathPart()
        val nonce = currentEpochSeconds()
        val fullUrl = "https://tw.stock.yahoo.com/_td-stock/api/resource/StockServices.stockList;fields=avgPrice,inMarket,outMarket,inMarketPercentage,outMarketPercentage,limitUpPrice,limitDownPrice,openPrice,volume;symbols=$normalized?_=$nonce"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwInstitutionalTrades(symbol: String, limit: Int = 25): String {
        val normalized = symbol.uppercase().trim().encodeURLPathPart()
        val fullUrl = "https://tw.stock.yahoo.com/_td-stock/api/resource/StockServices.tradesWithQuoteStats;limit=$limit;period=day;symbol=$normalized"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwBrokerTrades(symbol: String, limit: Int = 25): String {
        val normalized = symbol.uppercase().trim().encodeURLPathPart()
        val fullUrl = "https://tw.stock.yahoo.com/_td-stock/api/resource/StockServices.brokerTrades;limit=$limit;sortBy=-date;symbol=$normalized"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwSymbolCalendars(symbol: String, limit: Int = 100): String {
        val normalized = symbol.uppercase().trim().encodeURLPathPart()
        val fullUrl = "https://tw.stock.yahoo.com/_td-stock/api/resource/StockServices.symbolCalendars;limit=$limit;symbol=$normalized"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwStockNewsRss(symbol: String): String {
        val normalized = symbol.uppercase().trim().encodeURLQueryComponent()
        val fullUrl = "https://tw.stock.yahoo.com/rss?s=$normalized"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getTwMarketCategoryRss(category: String): String {
        val normalized = category.trim().encodeURLQueryComponent()
        val fullUrl = "https://tw.stock.yahoo.com/rss?category=$normalized"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getUsStockNewsRss(symbol: String): String {
        val normalized = symbol.uppercase().trim().encodeURLQueryComponent()
        val fullUrl = "https://feeds.finance.yahoo.com/rss/2.0/headline?s=$normalized&region=US&lang=en-US"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getNewsArticleHtml(articleUrl: String): String {
        return client.get(wrapUrl(articleUrl)).body()
    }

    suspend fun getYahooAnalysisHtml(symbol: String): String {
        val encodedSymbol = symbol.uppercase().trim().encodeURLPathPart()
        val fullUrl = "https://finance.yahoo.com/quote/$encodedSymbol/analysis/"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getChartWithDividends(symbol: String, range: String = "5y", interval: String = "1d"): String {
        val encodedSymbol = symbol.encodeURLPathPart()
        val fullUrl = "https://query2.finance.yahoo.com/v8/finance/chart/$encodedSymbol?range=$range&interval=$interval&events=div,split"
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
        val encodedExCh = exCh.encodeURLQueryComponent()
        val fullUrl = "https://mis.twse.com.tw/stock/api/getStockInfo.jsp?ex_ch=$encodedExCh&_=$nonce"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getFinMindData(dataset: String, dataId: String, startDate: String): String {
        val encodedDataset = dataset.encodeURLQueryComponent()
        val encodedId = dataId.encodeURLQueryComponent()
        val encodedStart = startDate.encodeURLQueryComponent()
        // FinMind supports Access-Control-Allow-Origin: *, so call directly on both Android and Web
        val fullUrl = "https://api.finmindtrade.com/api/v4/data?dataset=$encodedDataset&data_id=$encodedId&start_date=$encodedStart"
        return client.get(fullUrl).body()
    }

    suspend fun getYahooFundamentals(
        symbol: String,
        types: List<String>,
        period1: Long,
        period2: Long
    ): String {
        val encodedSymbol = symbol.encodeURLPathPart()
        val typeParam = types.joinToString(",")
        val fullUrl = "https://query2.finance.yahoo.com/ws/fundamentals-timeseries/v1/finance/timeseries/$encodedSymbol?type=$typeParam&period1=$period1&period2=$period2"
        return client.get(wrapUrl(fullUrl)).body()
    }

    suspend fun getVisitStats(
        action: String = "get",
        platform: String = "web",
        clientId: String = ""
    ): String {
        val nonce = kotlin.random.Random.nextLong()
        val base = "https://stock-proxy.tend-chen.workers.dev/visit"
        val cleanAction = action.lowercase()
        val cleanPlatform = if (platform.equals("app", ignoreCase = true)) "app" else "web"
        val params = buildList {
            if (cleanAction == "hit" || cleanAction == "ping") {
                add("action=$cleanAction")
                add("platform=$cleanPlatform")
                if (clientId.isNotBlank()) add("cid=$clientId")
            }
            add("_=$nonce")
        }.joinToString("&")
        return client.get("$base?$params").body()
    }

    suspend fun listGeminiModels(apiKey: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"
        val response = client.get(url) {
            header("x-goog-api-key", apiKey.trim())
        }
        return response.bodyAsText()
    }

    suspend fun postGeminiDirect(
        apiKey: String,
        modelId: String,
        requestJsonBody: String
    ): String {
        val cleanModel = modelId.trim().removePrefix("models/").encodeURLPathPart()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val response = client.post(url) {
            header("x-goog-api-key", apiKey.trim())
            contentType(ContentType.Application.Json)
            setBody(requestJsonBody)
        }
        return response.bodyAsText()
    }

    suspend fun postWorkerAiDiagnose(
        requestJsonBody: String,
        userApiKey: String = ""
    ): String {
        val url = "https://stock-proxy.tend-chen.workers.dev/ai-diagnose"
        val response = client.post(url) {
            if (userApiKey.isNotBlank()) {
                header("X-Gemini-Api-Key", userApiKey.trim())
            }
            contentType(ContentType.Application.Json)
            setBody(requestJsonBody)
        }
        return response.bodyAsText()
    }

    suspend fun getYahooTrending(region: String, count: Int = 15): String {
        val cleanRegion = region.uppercase().trim().encodeURLPathPart()
        val url = "https://query1.finance.yahoo.com/v1/finance/trending/$cleanRegion?count=$count"
        return client.get(wrapUrl(url)).bodyAsText()
    }

    suspend fun getYahooMostActives(count: Int = 15): String {
        val url = "https://query1.finance.yahoo.com/v1/finance/screener/predefined/saved?scrIds=most_actives&count=$count"
        return client.get(wrapUrl(url)).bodyAsText()
    }

    suspend fun getTwseTopVolumeStocks(): String {
        val url = "https://openapi.twse.com.tw/v1/exchangeReport/MI_INDEX20"
        return client.get(wrapUrl(url)).bodyAsText()
    }
}

data class YahooSearchQuote(
    val symbol: String,
    val shortname: String? = null,
    val longname: String? = null,
    val exchDisp: String? = null,
    val typeDisp: String? = null
)
