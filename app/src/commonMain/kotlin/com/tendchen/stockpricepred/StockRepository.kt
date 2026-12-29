package com.tendchen.stockpricepred

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.round
import kotlin.math.roundToLong
import kotlin.math.sqrt

internal const val QUOTE_POLL_INTERVAL_MS = 20_000L
private const val INDEX_STAGGER_DELAY_MS = 400L

expect fun cleanTwNameRaw(name: String, description: String, symbol: String): String

class StockRepository(private val api: StockApi = StockApi()) {

    data class TwStockEntry(
        val name: String,
        val symbol: String,
        val description: String
    )

    private val defaultTwStockEntries = listOf(
        TwStockEntry("台積電", "2330.TW", "台灣積體電路製造"),
        TwStockEntry("鴻海", "2317.TW", "鴻海精密工業"),
        TwStockEntry("聯發科", "2454.TW", "聯發科技"),
        TwStockEntry("長榮", "2603.TW", "長榮海運"),
        TwStockEntry("聯電", "2303.TW", "聯華電子"),
        TwStockEntry("台達電", "2308.TW", "台達電子"),
        TwStockEntry("廣達", "2382.TW", "廣達電腦"),
        TwStockEntry("元大台灣50", "0050.TW", "元大台灣卓越50")
    )



    data class UsStockEntry(
        val symbol: String,
        val name: String,
        val aliases: List<String> = emptyList()
    )

    private val defaultUsStockEntries = listOf(
        UsStockEntry("NVDA", "NVIDIA Corporation", listOf("輝達", "英偉達")),
        UsStockEntry("TSLA", "Tesla, Inc.", listOf("特斯拉")),
        UsStockEntry("AAPL", "Apple Inc.", listOf("蘋果")),
        UsStockEntry("MSFT", "Microsoft Corporation", listOf("微軟")),
        UsStockEntry("GOOG", "Alphabet Inc.", listOf("Google", "谷歌")),
        UsStockEntry("GOOGL", "Alphabet Inc. (Class A)", listOf("Google", "谷歌")),
        UsStockEntry("AMZN", "Amazon.com, Inc.", listOf("亞馬遜")),
        UsStockEntry("META", "Meta Platforms, Inc.", listOf("Facebook", "臉書")),
        UsStockEntry("AMD", "Advanced Micro Devices, Inc.", listOf("超微")),
        UsStockEntry("INTC", "Intel Corporation", listOf("英特爾")),
        UsStockEntry("TSM", "Taiwan Semiconductor Manufacturing (ADR)", listOf("台積電", "TSMC")),
        UsStockEntry("AVGO", "Broadcom Inc.", listOf("博通")),
        UsStockEntry("QCOM", "Qualcomm Incorporated", listOf("高通")),
        UsStockEntry("MU", "Micron Technology, Inc.", listOf("美光")),
        UsStockEntry("ARM", "Arm Holdings plc", listOf("安謀")),
        UsStockEntry("ASML", "ASML Holding N.V.", listOf("艾司摩爾")),
        UsStockEntry("SMCI", "Super Micro Computer, Inc.", listOf("美超微")),
        UsStockEntry("NFLX", "Netflix, Inc.", listOf("網飛")),
        UsStockEntry("ORCL", "Oracle Corporation", listOf("甲骨文")),
        UsStockEntry("CRM", "Salesforce, Inc.", listOf("賽富時")),
        UsStockEntry("ADBE", "Adobe Inc.", listOf("奧多比")),
        UsStockEntry("CSCO", "Cisco Systems, Inc.", listOf("思科")),
        UsStockEntry("IBM", "International Business Machines", listOf("IBM")),
        UsStockEntry("PLTR", "Palantir Technologies Inc.", listOf("帕蘭泰爾")),
        UsStockEntry("UBER", "Uber Technologies, Inc.", listOf("優步")),
        UsStockEntry("ABNB", "Airbnb, Inc.", listOf("愛彼迎")),
        UsStockEntry("COIN", "Coinbase Global, Inc.", listOf("Coinbase")),
        UsStockEntry("MSTR", "Strategy (MicroStrategy)", listOf("微策略")),
        UsStockEntry("HOOD", "Robinhood Markets, Inc.", listOf("羅賓漢")),
        UsStockEntry("SOFI", "SoFi Technologies, Inc."),
        UsStockEntry("RIVN", "Rivian Automotive, Inc."),
        UsStockEntry("LCID", "Lucid Group, Inc."),
        UsStockEntry("NIO", "NIO Inc.", listOf("蔚來")),
        UsStockEntry("BABA", "Alibaba Group Holding Limited", listOf("阿里巴巴")),
        UsStockEntry("BRK-B", "Berkshire Hathaway Inc.", listOf("波克夏", "巴菲特")),
        UsStockEntry("JPM", "JPMorgan Chase & Co.", listOf("摩根大通")),
        UsStockEntry("V", "Visa Inc.", listOf("威士")),
        UsStockEntry("MA", "Mastercard Incorporated", listOf("萬事達")),
        UsStockEntry("DIS", "The Walt Disney Company", listOf("迪士尼")),
        UsStockEntry("WMT", "Walmart Inc.", listOf("沃爾瑪")),
        UsStockEntry("COST", "Costco Wholesale Corporation", listOf("好市多")),
        UsStockEntry("KO", "The Coca-Cola Company", listOf("可口可樂")),
        UsStockEntry("PEP", "PepsiCo, Inc.", listOf("百事可樂")),
        UsStockEntry("MCD", "McDonald's Corporation", listOf("麥當勞")),
        UsStockEntry("SBUX", "Starbucks Corporation", listOf("星巴克")),
        UsStockEntry("NKE", "NIKE, Inc.", listOf("耐吉")),
        UsStockEntry("BA", "The Boeing Company", listOf("波音")),
        UsStockEntry("LLY", "Eli Lilly and Company", listOf("禮來")),
        UsStockEntry("UNH", "UnitedHealth Group Incorporated", listOf("聯合健康")),
        UsStockEntry("JNJ", "Johnson & Johnson", listOf("嬌生")),
        UsStockEntry("XOM", "Exxon Mobil Corporation", listOf("埃克森美孚")),
        UsStockEntry("VIR", "Vir Biotechnology, Inc."),
        UsStockEntry("ANT", "Anthem, Inc."),
        UsStockEntry("SPCX", "SPOK Holdings, Inc."),
        UsStockEntry("SPY", "SPDR S&P 500 ETF Trust", listOf("標普500")),
        UsStockEntry("QQQ", "Invesco QQQ Trust", listOf("那斯達克100")),
        UsStockEntry("VOO", "Vanguard S&P 500 ETF", listOf("標普500")),
        UsStockEntry("VTI", "Vanguard Total Stock Market ETF"),
        UsStockEntry("SOXX", "iShares Semiconductor ETF", listOf("費城半導體")),
        UsStockEntry("SMH", "VanEck Semiconductor ETF", listOf("半導體ETF"))
    )

    private val usCompanyNameMap = defaultUsStockEntries.associate { it.symbol to it.name }

    private val storage = SettingsStorage()

    private fun safeParseJson(raw: String): JsonElement? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("<")) return null
        return try {
            Json.parseToJsonElement(trimmed)
        } catch (e: Throwable) {
            null
        }
    }

    private fun loadDiskCachedTwStocks(): List<TwStockEntry> {
        return try {
            val jsonStr = storage.getString("tw_stocks_json_cache", "")
            if (jsonStr.isNotBlank()) {
                val element = safeParseJson(jsonStr)
                if (element is JsonArray) {
                    element.mapNotNull { item ->
                        if (item is JsonObject) {
                            val name = item["name"]?.jsonPrimitive?.contentOrNull
                            val sym = item["symbol"]?.jsonPrimitive?.contentOrNull
                            val desc = item["description"]?.jsonPrimitive?.contentOrNull ?: ""
                            if (!name.isNullOrBlank() && !sym.isNullOrBlank()) {
                                TwStockEntry(name, sym, desc)
                            } else null
                        } else null
                    }
                } else emptyList()
            } else emptyList()
        } catch (e: Throwable) {
            emptyList()
        }
    }

    private fun saveDiskCachedTwStocks(list: List<TwStockEntry>) {
        try {
            val jsonArray = buildJsonArray {
                for (entry in list) {
                    add(buildJsonObject {
                        put("name", entry.name)
                        put("symbol", entry.symbol)
                        put("description", entry.description)
                    })
                }
            }
            storage.putString("tw_stocks_json_cache", jsonArray.toString())
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    private var cachedTwStocks: List<TwStockEntry> = defaultTwStockEntries + loadDiskCachedTwStocks()

    private fun cleanTwNameRaw(name: String, description: String = "", symbol: String = ""): String {
        return com.tendchen.stockpricepred.cleanTwNameRaw(name, description, symbol)
    }

    private fun sanitizeTwName(name: String, maxChineseChars: Int = 6): String {
        val cleaned = cleanTwNameRaw(name)
        val maxUnits = maxChineseChars * 2
        var currentUnits = 0
        val sb = StringBuilder()

        for (c in cleaned) {
            val unitCost = if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9') 1 else 2
            if (currentUnits + unitCost > maxUnits) {
                break
            }
            sb.append(c)
            currentUnits += unitCost
        }
        return sb.toString()
    }

    suspend fun refreshTwStocks() {
        withContext(Dispatchers.Default) {
            try {
                val dynamicList = mutableListOf<TwStockEntry>()

                // 1. Fetch TWSE (上市)
                try {
                    val twseStr = api.getTwseStocks()
                    val element = safeParseJson(twseStr)
                    if (element is JsonArray) {
                        for (item in element) {
                            if (item is JsonObject) {
                                val code = getJsonString(item, listOf("公司代號", "SecuritiesCode", "code"))
                                val name = getJsonString(item, listOf("公司名稱", "CompanyName", "name"))
                                val desc = getJsonString(item, listOf("英文簡稱", "Abbreviation", "desc")) ?: ""
                                if (!code.isNullOrBlank() && !name.isNullOrBlank()) {
                                    dynamicList.add(TwStockEntry(cleanTwNameRaw(name, desc, "$code.TW"), "$code.TW", desc.trim()))
                                }
                            }
                        }
                    }
                } catch (e: Throwable) {
                    e.printStackTrace()
                }

                // 2. Fetch TPEX (上櫃)
                try {
                    val tpexStr = api.getTpexStocks()
                    val element = safeParseJson(tpexStr)
                    if (element is JsonArray) {
                        for (item in element) {
                            if (item is JsonObject) {
                                val code = getJsonString(item, listOf("公司代號", "SecuritiesCode", "code"))
                                val name = getJsonString(item, listOf("公司名稱", "CompanyName", "name"))
                                val desc = getJsonString(item, listOf("英文簡稱", "Abbreviation", "desc")) ?: ""
                                if (!code.isNullOrBlank() && !name.isNullOrBlank()) {
                                    dynamicList.add(TwStockEntry(cleanTwNameRaw(name, desc, "$code.TWO"), "$code.TWO", desc.trim()))
                                }
                            }
                        }
                    }
                } catch (e: Throwable) {
                    e.printStackTrace()
                }

                if (dynamicList.isNotEmpty()) {
                    cachedTwStocks = defaultTwStockEntries + dynamicList
                    saveDiskCachedTwStocks(dynamicList)
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }

    private fun getJsonString(obj: JsonObject, keys: List<String>): String? {
        for (key in keys) {
            val value = obj[key]?.jsonPrimitive?.contentOrNull
            if (!value.isNullOrBlank()) {
                return value
            }
        }
        for ((key, value) in obj) {
            if (keys.any { key.contains(it, ignoreCase = true) }) {
                val str = value.jsonPrimitive?.contentOrNull
                if (!str.isNullOrBlank()) {
                    return str
                }
            }
        }
        return null
    }

    fun getTwNameMap(maxChineseChars: Int = 6): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (stock in cachedTwStocks) {
            val name = sanitizeTwName(stock.name, maxChineseChars)
            val fullSym = stock.symbol.uppercase().trim()
            val codeOnly = fullSym.removeSuffix(".TW").removeSuffix(".TWO")
            map[fullSym] = name
            map[codeOnly] = name
            map["$codeOnly.TW"] = name
            map["$codeOnly.TWO"] = name
        }
        return map
    }

    private fun damerauLevenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }

    private fun isFuzzyWordMatch(queryLower: String, targetText: String): Boolean {
        if (queryLower.length < 3 || !queryLower.all { it in 'a'..'z' || it in '0'..'9' }) return false
        val maxDist = if (queryLower.length >= 6) 2 else 1
        val tokens = targetText.lowercase()
            .split(' ', ',', '.', '-', '(', ')', '/', '&')
            .filter { it.length >= 3 }
        return tokens.any { token ->
            kotlin.math.abs(token.length - queryLower.length) <= maxDist &&
                damerauLevenshteinDistance(queryLower, token) <= maxDist
        }
    }

    fun searchLocalSymbols(query: String, isTwMarket: Boolean = false): List<YahooSearchQuote> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val queryLower = cleanQuery.lowercase()

        if (isTwMarket) {
            val rawUpper = cleanQuery.uppercase()
            val bareQuery = rawUpper.removeSuffix(".TW").removeSuffix(".TWO")
            val isNumericQuery = bareQuery.isNotEmpty() && bareQuery.all { it.isDigit() }

            val scored = cachedTwStocks.mapNotNull { stock ->
                val symUpper = stock.symbol.uppercase()
                val bareSym = symUpper.removeSuffix(".TW").removeSuffix(".TWO")
                val tier = when {
                    symUpper == rawUpper ||
                        (bareQuery.isNotEmpty() && bareSym == bareQuery) ||
                        stock.name.equals(cleanQuery, ignoreCase = true) -> 0
                    (bareQuery.isNotEmpty() && bareSym.startsWith(bareQuery)) ||
                        stock.name.startsWith(cleanQuery, ignoreCase = true) -> 1
                    (bareQuery.isNotEmpty() && bareSym.contains(bareQuery)) ||
                        stock.name.contains(cleanQuery, ignoreCase = true) ||
                        stock.description.contains(cleanQuery, ignoreCase = true) -> 2
                    !isNumericQuery && (
                        cleanQuery.all { char ->
                            stock.name.contains(char, ignoreCase = true) ||
                                stock.description.contains(char, ignoreCase = true)
                        } || isFuzzyWordMatch(queryLower, stock.description)
                    ) -> 3
                    else -> null
                }
                tier?.let { Triple(it, bareSym, stock) }
            }
                .distinctBy { it.third.symbol.uppercase() }
                .sortedWith(compareBy<Triple<Int, String, TwStockEntry>>({ it.first }, { it.second.length }, { it.second }))

            return scored.take(15).map { (_, _, stock) ->
                YahooSearchQuote(
                    symbol = stock.symbol,
                    shortname = stock.name,
                    longname = stock.description,
                    exchDisp = "TW",
                    typeDisp = "Equity"
                )
            }
        } else {
            val scored = defaultUsStockEntries.mapNotNull { stock ->
                val tier = when {
                    stock.symbol.equals(cleanQuery, ignoreCase = true) -> 0
                    stock.symbol.startsWith(cleanQuery, ignoreCase = true) ||
                            stock.aliases.any { it.equals(cleanQuery, ignoreCase = true) } -> 1
                    stock.symbol.contains(cleanQuery, ignoreCase = true) ||
                            stock.name.contains(cleanQuery, ignoreCase = true) ||
                            stock.aliases.any { it.contains(cleanQuery, ignoreCase = true) } -> 2
                    isFuzzyWordMatch(queryLower, stock.symbol) ||
                            isFuzzyWordMatch(queryLower, stock.name) ||
                            stock.aliases.any { isFuzzyWordMatch(queryLower, it) } -> 3
                    else -> null
                }
                tier?.let { it to stock }
            }.sortedBy { it.first }

            return scored.take(10).map { (_, stock) ->
                YahooSearchQuote(
                    symbol = stock.symbol,
                    shortname = stock.name,
                    longname = stock.name,
                    exchDisp = "US",
                    typeDisp = "Equity"
                )
            }
        }
    }

    suspend fun searchRemoteSymbols(query: String, existingSymbols: Set<String> = emptySet()): List<YahooSearchQuote> {
        val remoteResults = mutableListOf<YahooSearchQuote>()
        try {
            val searchStr = api.searchSymbolJson(query)
            val searchRoot = safeParseJson(searchStr)?.jsonObject
            val quotesArray = searchRoot?.get("quotes")?.jsonArray
            quotesArray?.let { quotes ->
                val seen = existingSymbols.map { it.uppercase() }.toMutableSet()
                for (qElem in quotes) {
                    val qObj = qElem.jsonObject
                    val sym = qObj["symbol"]?.jsonPrimitive?.content ?: continue
                    if (seen.add(sym.uppercase())) {
                        remoteResults.add(
                            YahooSearchQuote(
                                symbol = sym,
                                shortname = qObj["shortname"]?.jsonPrimitive?.contentOrNull,
                                longname = qObj["longname"]?.jsonPrimitive?.contentOrNull,
                                exchDisp = qObj["exchDisp"]?.jsonPrimitive?.contentOrNull,
                                typeDisp = qObj["typeDisp"]?.jsonPrimitive?.contentOrNull
                            )
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e.printStackTrace()
        }
        return remoteResults
    }

    suspend fun searchSymbols(query: String, isTwMarket: Boolean = false): List<YahooSearchQuote> {
        val localResults = searchLocalSymbols(query, isTwMarket)
        val existingSymbols = localResults.map { it.symbol.uppercase() }.toSet()
        val remoteQuery = if (!isTwMarket && localResults.isNotEmpty() && query.any { it.code > 127 }) {
            localResults.first().symbol
        } else {
            query
        }
        val remoteResults = searchRemoteSymbols(remoteQuery, existingSymbols)
        return localResults + remoteResults
    }

    data class BacktestResult(
        val probability: Float,
        val returnRate: Float,
        val hasData: Boolean = true,
        val sampleCount: Int = 0,
        val payoffRatio: Float? = null,
        val maxDrawdown: Float? = null,
        val confidence: BacktestConfidence = BacktestConfidence.NONE
    )

    private data class WeightedReturnSample(
        val returnRate: Double,
        val weight: Double = 1.0
    )

    private fun summarizeWeightedSamples(
        samples: List<WeightedReturnSample>,
        applyBayesianPrior: Boolean = false,
        priorPseudoCount: Double = 2.0
    ): BacktestResult {
        if (samples.isEmpty()) {
            return BacktestResult(0.5f, 0.0f, hasData = false)
        }
        var totalWeight = 0.0
        var totalWeightSq = 0.0
        var winWeight = 0.0
        var weightedReturnSum = 0.0
        var gainWeight = 0.0
        var gainSum = 0.0
        var lossWeight = 0.0
        var lossSum = 0.0
        var worstReturn = 0.0

        for (s in samples) {
            val w = s.weight.coerceAtLeast(1e-9)
            val r = s.returnRate
            totalWeight += w
            totalWeightSq += w * w
            weightedReturnSum += r * w
            if (r >= 0.0) {
                winWeight += w
                gainWeight += w
                gainSum += r * w
            } else {
                lossWeight += w
                lossSum += (-r) * w
                if (r < worstReturn) worstReturn = r
            }
        }
        if (totalWeight <= 0.0) {
            return BacktestResult(0.5f, 0.0f, hasData = false)
        }

        val rawProb = (winWeight / totalWeight).coerceIn(0.0, 1.0)
        val effectiveN = if (totalWeightSq > 0.0) (totalWeight * totalWeight) / totalWeightSq else samples.size.toDouble()
        val finalProb = if (applyBayesianPrior && priorPseudoCount > 0.0) {
            ((rawProb * effectiveN + 0.5 * priorPseudoCount) / (effectiveN + priorPseudoCount)).coerceIn(0.0, 1.0)
        } else {
            rawProb
        }
        val expectedReturn = weightedReturnSum / totalWeight
        val avgGain = if (gainWeight > 0.0) gainSum / gainWeight else 0.0
        val avgLoss = if (lossWeight > 0.0) lossSum / lossWeight else 0.0
        val payoffRatio = if (avgLoss > 1e-6 && avgGain > 0.0) {
            (avgGain / avgLoss).toFloat().coerceAtMost(9.99f)
        } else {
            null
        }
        val maxDd = if (worstReturn < 0.0) worstReturn.toFloat() else null
        val confidence = when {
            samples.size >= 15 -> BacktestConfidence.HIGH
            samples.size >= 6 -> BacktestConfidence.MEDIUM
            else -> BacktestConfidence.LOW
        }

        return BacktestResult(
            probability = finalProb.toFloat(),
            returnRate = expectedReturn.toFloat(),
            hasData = true,
            sampleCount = samples.size,
            payoffRatio = payoffRatio,
            maxDrawdown = maxDd,
            confidence = confidence
        )
    }

    private fun withLiveClose(closes: List<Double>, currentPrice: Double): List<Double> {
        if (closes.isEmpty() || !currentPrice.isFinite() || currentPrice <= 0.0) return closes
        if (abs(closes.last() - currentPrice) <= 1e-4) return closes
        return closes.toMutableList().apply { this[lastIndex] = currentPrice }
    }

    private fun computeSimpleMa(period: Int, data: List<Double>): DoubleArray {
        val result = DoubleArray(data.size)
        var sum = 0.0
        for (i in data.indices) {
            sum += data[i]
            if (i >= period) sum -= data[i - period]
            result[i] = if (i >= period - 1) sum / period else sum / (i + 1)
        }
        return result
    }

    private fun computeRsi14Series(closes: List<Double>): DoubleArray {
        val n = closes.size
        val rsi = DoubleArray(n) { Double.NaN }
        if (n <= 14) return rsi
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..14) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0.0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / 14.0
        var avgLoss = lossSum / 14.0
        rsi[14] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in 15 until n) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0.0) diff else 0.0
            val loss = if (diff < 0.0) -diff else 0.0
            avgGain = (avgGain * 13.0 + gain) / 14.0
            avgLoss = (avgLoss * 13.0 + loss) / 14.0
            rsi[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return rsi
    }

    private fun computeKd9Series(
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>
    ): Pair<DoubleArray, DoubleArray> {
        val n = minOf(highs.size, lows.size, closes.size)
        val kArr = DoubleArray(n) { Double.NaN }
        val dArr = DoubleArray(n) { Double.NaN }
        if (n < 9) return kArr to dArr
        var prevK = 50.0
        var prevD = 50.0
        for (i in 8 until n) {
            var hi = highs[i]
            var lo = lows[i]
            for (j in (i - 8)..i) {
                if (highs[j] > hi) hi = highs[j]
                if (lows[j] < lo) lo = lows[j]
            }
            val span = hi - lo
            val rsv = if (span > 1e-9) ((closes[i] - lo) / span * 100.0).coerceIn(0.0, 100.0) else 50.0
            val k = prevK * (2.0 / 3.0) + rsv * (1.0 / 3.0)
            val d = prevD * (2.0 / 3.0) + k * (1.0 / 3.0)
            kArr[i] = k
            dArr[i] = d
            prevK = k
            prevD = d
        }
        return kArr to dArr
    }

    internal fun calculateRangeBacktest(
        currentPrice: Double,
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        historyDays: Int,
        forecastDays: Int,
        filterByMaTrend: Boolean = true
    ): BacktestResult {
        val n = minOf(highs.size, lows.size, closes.size)
        if (n == 0 || n <= forecastDays || currentPrice <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val effectiveCloses = withLiveClose(closes.take(n), currentPrice)
        val windowStart = (n - historyDays).coerceAtLeast(0)
        val windowHighs = highs.subList(windowStart, n)
        val windowLows = lows.subList(windowStart, n)
        val windowCloses = effectiveCloses.subList(windowStart, n)

        val minLow = windowLows.minOrNull() ?: currentPrice
        val maxHigh = windowHighs.maxOrNull() ?: currentPrice
        val searchEnd = n - forecastDays

        // Breakout above window high: backtest historical rolling-high breakouts instead of hardcoding 100%
        if (currentPrice > maxHigh) {
            val lookback = minOf(20, maxOf(5, (searchEnd - windowStart) / 3))
            val breakoutSamples = mutableListOf<WeightedReturnSample>()
            for (i in maxOf(windowStart + 1, lookback) until searchEnd) {
                val prevStart = maxOf(windowStart, i - lookback)
                var prevMax = Double.NEGATIVE_INFINITY
                for (j in prevStart until i) {
                    if (highs[j] > prevMax) prevMax = highs[j]
                }
                if (highs[i] >= prevMax && effectiveCloses[i] > 0.0) {
                    val ret = (effectiveCloses[i + forecastDays] - effectiveCloses[i]) / effectiveCloses[i]
                    breakoutSamples.add(WeightedReturnSample(ret))
                }
            }
            if (breakoutSamples.isNotEmpty()) {
                return summarizeWeightedSamples(breakoutSamples)
            }
            val totalChangeSum = if (windowCloses.size > 1) windowCloses.zipWithNext { a, b -> b - a }.sum() else 0.0
            val totalDays = windowCloses.size.toFloat()
            val expectedReturn = if (totalDays > 0 && currentPrice > 0.0) {
                ((totalChangeSum * forecastDays.toFloat()) / (totalDays * currentPrice)).toFloat()
            } else 0.0f
            return BacktestResult(1.0f, expectedReturn, hasData = true, sampleCount = 0, confidence = BacktestConfidence.LOW)
        }

        // Breakdown below window low: backtest historical rolling-low breakdowns instead of hardcoding 0%
        if (currentPrice < minLow) {
            val lookback = minOf(20, maxOf(5, (searchEnd - windowStart) / 3))
            val breakdownSamples = mutableListOf<WeightedReturnSample>()
            for (i in maxOf(windowStart + 1, lookback) until searchEnd) {
                val prevStart = maxOf(windowStart, i - lookback)
                var prevMin = Double.POSITIVE_INFINITY
                for (j in prevStart until i) {
                    if (lows[j] < prevMin) prevMin = lows[j]
                }
                if (lows[i] <= prevMin && effectiveCloses[i] > 0.0) {
                    val ret = (effectiveCloses[i + forecastDays] - effectiveCloses[i]) / effectiveCloses[i]
                    breakdownSamples.add(WeightedReturnSample(ret))
                }
            }
            if (breakdownSamples.isNotEmpty()) {
                return summarizeWeightedSamples(breakdownSamples)
            }
            val totalChangeSum = if (windowCloses.size > 1) windowCloses.zipWithNext { a, b -> b - a }.sum() else 0.0
            val totalDays = windowCloses.size.toFloat()
            val expectedReturn = if (totalDays > 0 && currentPrice > 0.0) {
                ((totalChangeSum * forecastDays.toFloat()) / (totalDays * currentPrice)).toFloat()
            } else 0.0f
            return BacktestResult(0.0f, expectedReturn, hasData = true, sampleCount = 0, confidence = BacktestConfidence.LOW)
        }

        val samples = mutableListOf<WeightedReturnSample>()

        if (!filterByMaTrend) {
            // 策略 1：原始歷史股價回溯預測（不限均線斜率方向）
            for (i in windowStart until searchEnd) {
                val low = lows[i]
                val high = highs[i]
                if (currentPrice in low..high) {
                    val futureClose = effectiveCloses[i + forecastDays]
                    samples.add(WeightedReturnSample((futureClose - currentPrice) / currentPrice))
                }
            }
        } else {
            // 策略 0：歷史股價回溯配合均線走勢預測（M >= 20 用 20MA 月線，M < 20 用 5MA 周線，含 ±1% 平盤模糊區間）
            val maPeriod = if (forecastDays >= 20) 20 else 5
            if (n < maPeriod + 1) {
                return BacktestResult(0.5f, 0.0f, false)
            }

            val ma = computeSimpleMa(maPeriod, effectiveCloses)
            val flatThreshold = 0.01 // ±1% 漲跌內視為平盤（斜率接近 0）
            val isCurrentUptrend = (ma[n - 1] - ma[n - 2]) >= 0.0

            val searchStart = maxOf(windowStart, maPeriod)
            for (i in searchStart until searchEnd) {
                val low = lows[i]
                val high = highs[i]
                val prevMa = ma[i - 1]
                val daySlopeRate = if (prevMa > 0.0) (ma[i] - prevMa) / prevMa else 0.0
                val isTrendMatched = if (isCurrentUptrend) {
                    daySlopeRate >= -flatThreshold
                } else {
                    daySlopeRate <= flatThreshold
                }
                if (currentPrice in low..high && isTrendMatched) {
                    val futureClose = effectiveCloses[i + forecastDays]
                    samples.add(WeightedReturnSample((futureClose - currentPrice) / currentPrice))
                }
            }
        }

        return summarizeWeightedSamples(samples)
    }

    internal fun calculateBollingerBacktest(
        currentPrice: Double,
        closes: List<Double>,
        historyDays: Int,
        forecastDays: Int
    ): BacktestResult {
        val n = closes.size
        if (n < 22 || n <= forecastDays || currentPrice <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val effectiveCloses = withLiveClose(closes, currentPrice)
        val recentCloses = effectiveCloses.takeLast(20)
        val recentMid = recentCloses.average()
        val recentVariance = recentCloses.map { (it - recentMid) * (it - recentMid) }.average()
        val recentStdDev = sqrt(recentVariance)
        val recentUpper = recentMid + 2.0 * recentStdDev
        val recentLower = recentMid - 2.0 * recentStdDev

        val currentZone = when {
            currentPrice > recentUpper -> 1
            currentPrice >= recentMid -> 2
            currentPrice >= recentLower -> 3
            else -> 4
        }

        val startIndex = (n - historyDays).coerceAtLeast(20)
        val endIndex = n - forecastDays
        val samples = mutableListOf<WeightedReturnSample>()

        for (i in startIndex until endIndex) {
            val window = effectiveCloses.subList(i - 19, i + 1)
            val mid = window.average()
            val variance = window.map { (it - mid) * (it - mid) }.average()
            val stdDev = sqrt(variance)
            val upper = mid + 2.0 * stdDev
            val lower = mid - 2.0 * stdDev
            val p = effectiveCloses[i]
            if (p <= 0.0) continue

            val zone = when {
                p > upper -> 1
                p >= mid -> 2
                p >= lower -> 3
                else -> 4
            }

            if (zone == currentZone) {
                val futureClose = effectiveCloses[i + forecastDays]
                samples.add(WeightedReturnSample((futureClose - p) / p))
            }
        }

        return summarizeWeightedSamples(samples)
    }

    private fun isSlopeDirectionMatched(isCurrentUptrend: Boolean, ma: DoubleArray, index: Int, flatThreshold: Double = 0.01): Boolean {
        val prevMa = ma[index - 1]
        val daySlopeRate = if (prevMa > 0.0) (ma[index] - prevMa) / prevMa else 0.0
        return if (isCurrentUptrend) {
            daySlopeRate >= -flatThreshold
        } else {
            daySlopeRate <= flatThreshold
        }
    }

    internal fun calculateMaStateBacktest(
        currentPrice: Double,
        closes: List<Double>,
        historyDays: Int,
        forecastDays: Int
    ): BacktestResult {
        val n = closes.size
        if (n < 21 || n <= forecastDays || currentPrice <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val effectiveCloses = withLiveClose(closes, currentPrice)
        val maDaily = computeSimpleMa(1, effectiveCloses)
        val maWeekly = computeSimpleMa(5, effectiveCloses)
        val maMonthly = computeSimpleMa(20, effectiveCloses)

        fun getAlignmentAt(i: Int): Int {
            if (i < 20) return -1
            val d = maDaily[i]
            val w = maWeekly[i]
            val m = maMonthly[i]

            return when {
                d >= w && w >= m -> 1
                d >= m && m >= w -> 2
                w >= d && d >= m -> 3
                w >= m && m >= d -> 4
                m >= d && d >= w -> 5
                else -> 6
            }
        }

        val currentAlignment = getAlignmentAt(n - 1)
        if (currentAlignment == -1) return BacktestResult(0.5f, 0.0f, false)

        val currentDUp = (maDaily[n - 1] - maDaily[n - 2]) >= 0.0
        val currentWUp = (maWeekly[n - 1] - maWeekly[n - 2]) >= 0.0
        val currentMUp = (maMonthly[n - 1] - maMonthly[n - 2]) >= 0.0

        val startIndex = (n - historyDays).coerceAtLeast(20)
        val endIndex = n - forecastDays
        val samples = mutableListOf<WeightedReturnSample>()

        for (i in startIndex until endIndex) {
            val isMatched = getAlignmentAt(i) == currentAlignment &&
                isSlopeDirectionMatched(currentDUp, maDaily, i) &&
                isSlopeDirectionMatched(currentWUp, maWeekly, i) &&
                isSlopeDirectionMatched(currentMUp, maMonthly, i)

            if (isMatched) {
                val p = effectiveCloses[i]
                if (p <= 0.0) continue
                val futureClose = effectiveCloses[i + forecastDays]
                samples.add(WeightedReturnSample((futureClose - p) / p))
            }
        }

        return summarizeWeightedSamples(samples)
    }

    internal fun calculateAlignmentBacktest(
        currentPrice: Double,
        closes: List<Double>,
        historyDays: Int,
        forecastDays: Int
    ): BacktestResult {
        val n = closes.size
        if (n < 20 || n <= forecastDays || currentPrice <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val effectiveCloses = withLiveClose(closes, currentPrice)
        val maDaily = computeSimpleMa(1, effectiveCloses)
        val maWeekly = computeSimpleMa(5, effectiveCloses)
        val maMonthly = computeSimpleMa(20, effectiveCloses)

        fun getAlignmentAt(i: Int): Int {
            if (i < 19 || i >= effectiveCloses.size) return -1
            val d = maDaily[i]
            val w = maWeekly[i]
            val m = maMonthly[i]
            return when {
                d >= w && w >= m -> 1
                d >= m && m >= w -> 2
                w >= d && d >= m -> 3
                w >= m && m >= d -> 4
                m >= d && d >= w -> 5
                else -> 6
            }
        }

        val currentState = getAlignmentAt(n - 1)
        if (currentState == -1) return BacktestResult(0.5f, 0.0f, false)

        val startIndex = (n - historyDays).coerceAtLeast(19)
        val endIndex = n - forecastDays
        val samples = mutableListOf<WeightedReturnSample>()

        for (i in startIndex until endIndex) {
            if (getAlignmentAt(i) == currentState) {
                val p = effectiveCloses[i]
                if (p <= 0.0) continue
                val futureClose = effectiveCloses[i + forecastDays]
                samples.add(WeightedReturnSample((futureClose - p) / p))
            }
        }

        return summarizeWeightedSamples(samples)
    }

    internal fun calculateSlopeBacktest(
        currentPrice: Double,
        closes: List<Double>,
        historyDays: Int,
        forecastDays: Int
    ): BacktestResult {
        val n = closes.size
        if (n < 21 || n <= forecastDays || currentPrice <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val effectiveCloses = withLiveClose(closes, currentPrice)
        val maDaily = computeSimpleMa(1, effectiveCloses)
        val maWeekly = computeSimpleMa(5, effectiveCloses)
        val maMonthly = computeSimpleMa(20, effectiveCloses)

        val currentDUp = (maDaily[n - 1] - maDaily[n - 2]) >= 0.0
        val currentWUp = (maWeekly[n - 1] - maWeekly[n - 2]) >= 0.0
        val currentMUp = (maMonthly[n - 1] - maMonthly[n - 2]) >= 0.0

        val startIndex = (n - historyDays).coerceAtLeast(20)
        val endIndex = n - forecastDays
        val samples = mutableListOf<WeightedReturnSample>()

        for (i in startIndex until endIndex) {
            val isMatched = isSlopeDirectionMatched(currentDUp, maDaily, i) &&
                isSlopeDirectionMatched(currentWUp, maWeekly, i) &&
                isSlopeDirectionMatched(currentMUp, maMonthly, i)

            if (isMatched) {
                val p = effectiveCloses[i]
                if (p <= 0.0) continue
                val futureClose = effectiveCloses[i + forecastDays]
                samples.add(WeightedReturnSample((futureClose - p) / p))
            }
        }

        return summarizeWeightedSamples(samples)
    }

    /**
     * 策略 6：形態相似 K 線回測 (KNN Pattern Matching)
     * 將近 5 日報酬序列（依 20 日波動度標準化）、5MA/20MA 乖離率、RSI14 與量能比組合成多維特徵向量，
     * 找出歷史中最相似的前 K 段走勢，依相似度與時間衰減加權計算勝率、期望報酬與盈虧比。
     */
    internal fun calculateKnnPatternBacktest(
        currentPrice: Double,
        closes: List<Double>,
        volumes: List<Double>,
        historyDays: Int,
        forecastDays: Int
    ): BacktestResult {
        val n = closes.size
        if (n < 25 || n <= forecastDays || currentPrice <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val effectiveCloses = withLiveClose(closes, currentPrice)
        val ma5 = computeSimpleMa(5, effectiveCloses)
        val ma20 = computeSimpleMa(20, effectiveCloses)
        val rsi14 = computeRsi14Series(effectiveCloses)

        val dailyReturns = DoubleArray(n) { 0.0 }
        for (i in 1 until n) {
            val prev = effectiveCloses[i - 1]
            dailyReturns[i] = if (prev > 0.0) (effectiveCloses[i] - prev) / prev else 0.0
        }

        val vol20 = DoubleArray(n) { 0.015 }
        for (i in 20 until n) {
            var mean = 0.0
            for (j in (i - 19)..i) mean += dailyReturns[j]
            mean /= 20.0
            var varSum = 0.0
            for (j in (i - 19)..i) {
                val d = dailyReturns[j] - mean
                varSum += d * d
            }
            vol20[i] = sqrt(varSum / 20.0).coerceAtLeast(0.005)
        }

        val hasVolumes = volumes.size >= n && volumes.any { it > 0.0 }
        val avgVol5 = DoubleArray(n) { 0.0 }
        if (hasVolumes) {
            var vSum = 0.0
            for (i in 0 until n) {
                val v = volumes[i].coerceAtLeast(0.0)
                vSum += v
                if (i >= 5) vSum -= volumes[i - 5].coerceAtLeast(0.0)
                avgVol5[i] = if (i >= 4) vSum / 5.0 else vSum / (i + 1)
            }
        }

        fun buildFeatureVector(i: Int): DoubleArray {
            val scale = vol20[i]
            val f = DoubleArray(9)
            // 5-day volatility-normalized return shape
            for (k in 0 until 5) {
                f[k] = (dailyReturns[i - 4 + k] / scale).coerceIn(-3.5, 3.5)
            }
            // 5MA & 20MA bias scaled by volatility
            val c = effectiveCloses[i]
            f[5] = if (ma5[i] > 0.0) ((c - ma5[i]) / ma5[i] / scale).coerceIn(-3.5, 3.5) else 0.0
            f[6] = if (ma20[i] > 0.0) ((c - ma20[i]) / ma20[i] / (scale * 2.0)).coerceIn(-3.5, 3.5) else 0.0
            // RSI14 normalized
            val r = rsi14[i]
            f[7] = if (r.isFinite()) ((r - 50.0) / 25.0).coerceIn(-2.0, 2.0) else 0.0
            // Relative log-volume ratio (down-weighted slightly vs price shape)
            f[8] = if (hasVolumes && avgVol5[i] > 0.0 && volumes[i] > 0.0) {
                (ln(volumes[i] / avgVol5[i]) * 0.7).coerceIn(-1.5, 1.5)
            } else {
                0.0
            }
            return f
        }

        val targetVec = buildFeatureVector(n - 1)
        val startIndex = (n - historyDays).coerceAtLeast(20)
        val endIndex = n - forecastDays
        if (startIndex >= endIndex) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        data class Neighbor(val index: Int, val dist: Double, val forwardReturn: Double)

        val candidates = ArrayList<Neighbor>(endIndex - startIndex)
        for (i in startIndex until endIndex) {
            val p = effectiveCloses[i]
            if (p <= 0.0) continue
            val vec = buildFeatureVector(i)
            var sqSum = 0.0
            for (d in 0 until 9) {
                val diff = targetVec[d] - vec[d]
                sqSum += diff * diff
            }
            val dist = sqrt(sqSum)
            val fwdRet = (effectiveCloses[i + forecastDays] - p) / p
            candidates.add(Neighbor(i, dist, fwdRet))
        }
        if (candidates.isEmpty()) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        candidates.sortBy { it.dist }
        val targetK = minOf(25, maxOf(8, candidates.size / 4)).coerceAtMost(candidates.size)

        // De-cluster adjacent days (keep >= 2 trading days apart when enough candidates exist)
        val selected = ArrayList<Neighbor>(targetK)
        for (cand in candidates) {
            if (selected.none { abs(it.index - cand.index) < 2 }) {
                selected.add(cand)
                if (selected.size >= targetK) break
            }
        }
        if (selected.size < minOf(5, candidates.size)) {
            selected.clear()
            selected.addAll(candidates.take(targetK))
        }

        val samples = selected.map { nb ->
            val age = (n - 1 - nb.index).coerceAtLeast(1)
            val simWeight = exp(-nb.dist * 0.55)
            val recencyWeight = exp(-age / 250.0)
            WeightedReturnSample(
                returnRate = nb.forwardReturn,
                weight = (simWeight * recencyWeight).coerceAtLeast(1e-4)
            )
        }

        return summarizeWeightedSamples(samples, applyBayesianPrior = true, priorPseudoCount = 2.0)
    }

    /**
     * 策略 7：量價動能複合策略 (RSI14 / KD9 ＋ 成交量比 ＋ 20MA 趨勢)
     * 綜合股價相對 20MA 趨勢、RSI/KD 超買超賣位階與相對 5 日均量（量增／平量／量縮），
     * 統計歷史相同量價狀態之後續表現。
     */
    internal fun calculateVolumeMomentumBacktest(
        currentPrice: Double,
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        volumes: List<Double>,
        historyDays: Int,
        forecastDays: Int
    ): BacktestResult {
        val n = minOf(highs.size, lows.size, closes.size)
        if (n < 22 || n <= forecastDays || currentPrice <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val effectiveCloses = withLiveClose(closes.take(n), currentPrice)
        val effectiveHighs = highs.take(n).toMutableList().apply {
            if (currentPrice > this[lastIndex]) this[lastIndex] = currentPrice
        }
        val effectiveLows = lows.take(n).toMutableList().apply {
            if (currentPrice < this[lastIndex]) this[lastIndex] = currentPrice
        }

        val ma20 = computeSimpleMa(20, effectiveCloses)
        val rsi14 = computeRsi14Series(effectiveCloses)
        val (k9, d9) = computeKd9Series(effectiveHighs, effectiveLows, effectiveCloses)

        val hasVolumes = volumes.size >= n && volumes.any { it > 0.0 }
        val avgVol5 = DoubleArray(n) { 0.0 }
        if (hasVolumes) {
            var vSum = 0.0
            for (i in 0 until n) {
                val v = volumes[i].coerceAtLeast(0.0)
                vSum += v
                if (i >= 5) vSum -= volumes[i - 5].coerceAtLeast(0.0)
                avgVol5[i] = if (i >= 4) vSum / 5.0 else vSum / (i + 1)
            }
        }

        fun trendState(i: Int): Int = if (effectiveCloses[i] >= ma20[i]) 1 else -1

        fun momentumZone(i: Int): Int {
            val r = rsi14[i]
            val k = k9[i]
            val d = d9[i]
            val isOversold = (r.isFinite() && r <= 35.0) || (k.isFinite() && k <= 25.0)
            val isOverbought = (r.isFinite() && r >= 65.0) || (k.isFinite() && k >= 75.0)
            return when {
                isOversold -> -2
                isOverbought -> 2
                k.isFinite() && d.isFinite() && k >= d -> 1
                else -> -1
            }
        }

        fun volumeZone(i: Int): Int {
            if (!hasVolumes || avgVol5[i] <= 0.0 || volumes[i] <= 0.0) return 0
            val ratio = volumes[i] / avgVol5[i]
            return when {
                ratio >= 1.25 -> 1   // 量增
                ratio <= 0.80 -> -1  // 量縮
                else -> 0            // 平量
            }
        }

        val curTrend = trendState(n - 1)
        val curMom = momentumZone(n - 1)
        val curVol = volumeZone(n - 1)

        val startIndex = (n - historyDays).coerceAtLeast(20)
        val endIndex = n - forecastDays
        if (startIndex >= endIndex) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val exactSamples = mutableListOf<WeightedReturnSample>()
        val relaxedVolSamples = mutableListOf<WeightedReturnSample>()
        val broadSamples = mutableListOf<WeightedReturnSample>()

        for (i in startIndex until endIndex) {
            val p = effectiveCloses[i]
            if (p <= 0.0) continue
            val t = trendState(i)
            val m = momentumZone(i)
            val v = volumeZone(i)
            val age = (n - 1 - i).coerceAtLeast(1)
            val recencyW = exp(-age / 300.0)
            val fwdRet = (effectiveCloses[i + forecastDays] - p) / p

            if (t == curTrend && m == curMom && v == curVol) {
                exactSamples.add(WeightedReturnSample(fwdRet, recencyW))
            }
            if (t == curTrend && m == curMom) {
                val volMatchFactor = if (v == curVol) 1.0 else 0.55
                relaxedVolSamples.add(WeightedReturnSample(fwdRet, recencyW * volMatchFactor))
            }
            // Broad fallback: same trend + same side of overbought/oversold/neutral
            if (t == curTrend && (m * curMom > 0)) {
                broadSamples.add(WeightedReturnSample(fwdRet, recencyW * 0.5))
            }
        }

        val chosen = when {
            exactSamples.size >= 5 -> exactSamples
            relaxedVolSamples.size >= 4 -> relaxedVolSamples
            broadSamples.isNotEmpty() -> broadSamples
            else -> exactSamples
        }

        return summarizeWeightedSamples(chosen, applyBayesianPrior = true, priorPseudoCount = 2.0)
    }

    /**
     * 策略 8：多策略綜合集成 (Multi-Factor Ensemble 共識模型)
     * 結合「形態相似 KNN (35%)」、「量價動能 RSI/KD+量比 (25%)」、「布林通道位階 (20%)」、
     * 「區間均線趨勢 (20%)」，依各模型樣本可靠度動態加權並評估多因子共識信心度。
     */
    internal fun calculateEnsembleBacktest(
        currentPrice: Double,
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        volumes: List<Double>,
        historyDays: Int,
        forecastDays: Int
    ): BacktestResult {
        val knn = calculateKnnPatternBacktest(currentPrice, closes, volumes, historyDays, forecastDays)
        val volMom = calculateVolumeMomentumBacktest(currentPrice, highs, lows, closes, volumes, historyDays, forecastDays)
        val bollinger = calculateBollingerBacktest(currentPrice, closes, historyDays, forecastDays)
        val rangeTrend = calculateRangeBacktest(currentPrice, highs, lows, closes, historyDays, forecastDays, filterByMaTrend = true)
        val maAlign = calculateAlignmentBacktest(currentPrice, closes, historyDays, forecastDays)

        // Use rangeTrend as 4th factor when it has samples; fall back to maAlign when price is near extremes
        val trendFactor = if (rangeTrend.hasData && rangeTrend.sampleCount >= 3) rangeTrend else maAlign

        val weightedModels = listOf(
            knn to 0.35,
            volMom to 0.25,
            bollinger to 0.20,
            trendFactor to 0.20
        ).filter { (res, _) -> res.hasData }

        if (weightedModels.isEmpty()) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        var wSum = 0.0
        var probSum = 0.0
        var retSum = 0.0
        var payoffWSum = 0.0
        var payoffSum = 0.0
        var worstDd: Float? = null
        var totalSamples = 0
        var bullishCount = 0
        var bearishCount = 0

        for ((res, baseW) in weightedModels) {
            val effectiveN = res.sampleCount.coerceAtLeast(1)
            val reliability = sqrt(minOf(effectiveN, 15).toDouble() / 15.0)
            val w = baseW * reliability
            wSum += w
            probSum += res.probability.toDouble() * w
            retSum += res.returnRate.toDouble() * w
            totalSamples += res.sampleCount

            if (res.payoffRatio != null) {
                payoffWSum += w
                payoffSum += res.payoffRatio.toDouble() * w
            }
            if (res.maxDrawdown != null) {
                val cur = worstDd
                worstDd = if (cur == null) res.maxDrawdown else minOf(cur, res.maxDrawdown)
            }
            if (res.probability >= 0.52f) bullishCount++
            else if (res.probability <= 0.48f) bearishCount++
        }

        if (wSum <= 0.0) {
            return BacktestResult(0.5f, 0.0f, false)
        }

        val combinedProb = (probSum / wSum).coerceIn(0.0, 1.0)
        val combinedRet = retSum / wSum
        val combinedPayoff = if (payoffWSum > 0.0) (payoffSum / payoffWSum).toFloat().coerceAtMost(9.99f) else null
        val avgSamplesPerModel = (totalSamples.toDouble() / weightedModels.size).roundToLong().toInt()

        val activeModelCount = weightedModels.size
        val maxDirectionalAgreement = maxOf(bullishCount, bearishCount)
        val confidence = when {
            activeModelCount >= 3 && maxDirectionalAgreement == activeModelCount && avgSamplesPerModel >= 8 -> BacktestConfidence.HIGH
            activeModelCount >= 3 && maxDirectionalAgreement >= activeModelCount - 1 && avgSamplesPerModel >= 5 -> BacktestConfidence.MEDIUM
            else -> BacktestConfidence.LOW
        }

        return BacktestResult(
            probability = combinedProb.toFloat(),
            returnRate = combinedRet.toFloat(),
            hasData = true,
            sampleCount = avgSamplesPerModel.coerceAtLeast(1),
            payoffRatio = combinedPayoff,
            maxDrawdown = worstDd,
            confidence = confidence
        )
    }

    private fun formatEpochMsToTime(epochMs: Long): String {
    if (epochMs <= 0) return ""
    val totalSeconds = (epochMs / 1000) % 86400
    val localSeconds = (totalSeconds + 28800) % 86400
    val hours = (localSeconds / 3600) % 24
    val minutes = (localSeconds % 3600) / 60
    val seconds = localSeconds % 60

    fun pad(n: Long): String = if (n < 10) "0$n" else "$n"
    return "${pad(hours)}:${pad(minutes)}:${pad(seconds)}"
}

internal data class TwRealtimeQuote(
        val price: Double,
        val change: Double,
        val percentChange: Double,
        val open: Double?,
        val high: Double?,
        val low: Double?,
        val prevClose: Double,
        val time: String?,
        val timestampSec: Long?,
        val volumeLots: Float?,
        val hasRealTrade: Boolean
    )

    private suspend fun fetchTwMisItem(symbol: String): JsonObject? {
        val cleanSymbol = symbol.uppercase().trim()
        val twIndex = TwMarketIndex.fromSymbol(cleanSymbol)
        if (twIndex != null) {
            val jsonStr = api.getTwseRealtime(twIndex.misChannel)
            val root = safeParseJson(jsonStr)?.jsonObject ?: return null
            val msgArray = root["msgArray"]?.jsonArray ?: return null
            return msgArray.mapNotNull { it as? JsonObject }.firstOrNull()
        }
        val code = cleanSymbol.removeSuffix(".TW").removeSuffix(".TWO")
        if (code.isBlank()) return null
        val isOtc = cleanSymbol.endsWith(".TWO")
        val primaryExCh = if (isOtc) "otc_${code}.tw" else "tse_${code}.tw"
        val fallbackExCh = if (isOtc) "tse_${code}.tw" else "otc_${code}.tw"

        suspend fun queryExCh(exCh: String): JsonObject? {
            val jsonStr = api.getTwseRealtime(exCh)
            val root = safeParseJson(jsonStr)?.jsonObject ?: return null
            val msgArray = root["msgArray"]?.jsonArray ?: return null
            return msgArray.mapNotNull { it as? JsonObject }.firstOrNull { obj ->
                obj["c"]?.jsonPrimitive?.contentOrNull == code
            }
        }

        return queryExCh(primaryExCh) ?: queryExCh(fallbackExCh)
    }

    private fun formatTwMisTime(tStr: String?, tlong: Long?): String {
        val trimmed = tStr?.trim().orEmpty()
        return if (trimmed.isNotBlank() && trimmed != "-") {
            if (trimmed.length == 6 && !trimmed.contains(":")) {
                "${trimmed.substring(0, 2)}:${trimmed.substring(2, 4)}:${trimmed.substring(4, 6)}"
            } else {
                trimmed
            }
        } else if (tlong != null && tlong > 0) {
            formatEpochMsToTime(tlong)
        } else {
            ""
        }
    }

    private suspend fun fetchTwRealtime(symbol: String): TwRealtimeQuote? {
        return try {
            val item = fetchTwMisItem(symbol) ?: return null

            val zStr = item["z"]?.jsonPrimitive?.contentOrNull ?: "-"
            val yStr = item["y"]?.jsonPrimitive?.contentOrNull ?: "0"
            val oStr = item["o"]?.jsonPrimitive?.contentOrNull ?: "-"
            val hStr = item["h"]?.jsonPrimitive?.contentOrNull ?: "-"
            val lStr = item["l"]?.jsonPrimitive?.contentOrNull ?: "-"
            val tStr = item["t"]?.jsonPrimitive?.contentOrNull ?: ""
            val tlong = item["tlong"]?.jsonPrimitive?.longOrNull
            val tvVal = item["tv"]?.jsonPrimitive?.floatOrNull
            val vVal = item["v"]?.jsonPrimitive?.floatOrNull
            val aStr = item["a"]?.jsonPrimitive?.contentOrNull?.split("_")?.firstOrNull() ?: "-"
            val bStr = item["b"]?.jsonPrimitive?.contentOrNull?.split("_")?.firstOrNull() ?: "-"

            val prevClose = yStr.toDoubleOrNull() ?: return null
            val zPrice = zStr.toDoubleOrNull()?.takeIf { it > 0.0 }
            val hasRealTrade = zPrice != null

            val rawPrice = zPrice
                ?: aStr.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: bStr.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: prevClose

            if (rawPrice <= 0.0) return null

            val price = rawPrice
            val change = price - prevClose
            val percentChange = if (prevClose > 0) (change / prevClose) * 100 else 0.0
            val open = oStr.toDoubleOrNull()?.takeIf { it > 0.0 }
            val high = hStr.toDoubleOrNull()?.takeIf { it > 0.0 }
            val low = lStr.toDoubleOrNull()?.takeIf { it > 0.0 }
            val timestampSec = tlong?.takeIf { it > 0L }?.let { it / 1000L }
            val volumeLots = (tvVal ?: vVal)?.coerceAtLeast(0f)

            val formattedTime = formatTwMisTime(tStr, tlong)

            TwRealtimeQuote(
                price = price,
                change = change,
                percentChange = percentChange,
                open = open,
                high = high,
                low = low,
                prevClose = prevClose,
                time = formattedTime,
                timestampSec = timestampSec,
                volumeLots = volumeLots,
                hasRealTrade = hasRealTrade
            )
        } catch (e: Throwable) {
            null
        }
    }

    internal fun parseTaiexMisJson(jsonStr: String): TwRealtimeQuote? {
        val parsed = safeParseJson(jsonStr)?.jsonObject ?: return null
        val msgArray = parsed["msgArray"]?.jsonArray ?: return null
        val item = msgArray.firstOrNull()?.jsonObject ?: return null

        val zStr = item["z"]?.jsonPrimitive?.contentOrNull ?: "-"
        val yStr = item["y"]?.jsonPrimitive?.contentOrNull ?: "0"
        val oStr = item["o"]?.jsonPrimitive?.contentOrNull ?: "-"
        val hStr = item["h"]?.jsonPrimitive?.contentOrNull ?: "-"
        val lStr = item["l"]?.jsonPrimitive?.contentOrNull ?: "-"
        val tStr = item["t"]?.jsonPrimitive?.contentOrNull ?: ""
        val tlong = item["tlong"]?.jsonPrimitive?.longOrNull

        val prevClose = yStr.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        val zPrice = zStr.toDoubleOrNull()?.takeIf { it > 0.0 }
        val hasRealTrade = zPrice != null
        val price = zPrice ?: prevClose
        val change = price - prevClose
        val percentChange = (change / prevClose) * 100.0
        val open = oStr.toDoubleOrNull()?.takeIf { it > 0.0 }
        val high = hStr.toDoubleOrNull()?.takeIf { it > 0.0 }
        val low = lStr.toDoubleOrNull()?.takeIf { it > 0.0 }
        val timestampSec = tlong?.takeIf { it > 0L }?.let { it / 1000L }
        val formattedTime = formatTwMisTime(tStr, tlong)

        return TwRealtimeQuote(
            price = price,
            change = change,
            percentChange = percentChange,
            open = open,
            high = high,
            low = low,
            prevClose = prevClose,
            time = formattedTime,
            timestampSec = timestampSec,
            volumeLots = null,
            hasRealTrade = hasRealTrade
        )
    }

    fun getTaiexQuoteFlow(): Flow<StockQuote> = flow {
        while (true) {
            try {
                fetchTwIndexQuote(TwMarketIndex.TAIEX)?.let { emit(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep previous quote on transient failure
            }
            delay(QUOTE_POLL_INTERVAL_MS)
        }
    }

    fun getTwIndicesQuoteFlow(
        indices: List<TwMarketIndex>,
        initialDelayMs: Long = 0L
    ): Flow<Map<TwMarketIndex, StockQuote>> = flow {
        if (indices.isEmpty()) return@flow
        if (initialDelayMs > 0L) delay(initialDelayMs)
        val currentMap = mutableMapOf<TwMarketIndex, StockQuote>()
        while (true) {
            indices.forEachIndexed { idxPos, idx ->
                if (idxPos > 0) delay(INDEX_STAGGER_DELAY_MS)
                val quote = try {
                    fetchTwIndexQuote(idx)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                if (quote != null) {
                    currentMap[idx] = quote
                    emit(currentMap.toMap())
                }
            }
            delay(QUOTE_POLL_INTERVAL_MS)
        }
    }

    internal suspend fun fetchTwIndexQuote(index: TwMarketIndex): StockQuote? {
        val misQuote = try {
            parseTaiexMisJson(api.getTwseRealtime(index.misChannel))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }

        val chartObj = try {
            parseTwRealtimeChartPayload(api.getTwRealtimeChart(index.yahooSymbol))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } ?: if (index == TwMarketIndex.TAIEX) {
            try {
                val fallbackStr = api.getChart(index.yahooSymbol, range = "1d", interval = "1m")
                safeParseJson(fallbackStr)?.jsonObject
                    ?.get("chart")?.jsonObject
                    ?.get("result")?.jsonArray
                    ?.firstOrNull()?.jsonObject
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

        val meta = chartObj?.get("meta")?.jsonObject
        val timestampsRaw = chartObj?.get("timestamp")?.jsonArray?.mapNotNull { it.jsonPrimitive.longOrNull } ?: emptyList()
        val quoteIndicators = chartObj?.get("indicators")?.jsonObject
            ?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
        val closeArr = quoteIndicators?.get("close")?.jsonArray
        val highArr = quoteIndicators?.get("high")?.jsonArray
        val lowArr = quoteIndicators?.get("low")?.jsonArray
        val volArr = quoteIndicators?.get("volume")?.jsonArray

        val intradayTs = mutableListOf<Long>()
        val intradayCloses = mutableListOf<Double>()
        val intradayVols = mutableListOf<Float>()
        var chartDayHigh: Double? = null
        var chartDayLow: Double? = null

        for (i in timestampsRaw.indices) {
            val c = closeArr?.getOrNull(i)?.jsonPrimitive?.doubleOrNull
            if (c != null && c.isFinite() && c > 0.0) {
                val h = highArr?.getOrNull(i)?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 } ?: c
                val l = lowArr?.getOrNull(i)?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 } ?: c
                val v = volArr?.getOrNull(i)?.jsonPrimitive?.floatOrNull?.takeIf { it.isFinite() && it >= 0f } ?: 0f
                intradayTs.add(timestampsRaw[i])
                intradayCloses.add(c)
                intradayVols.add(v)
                chartDayHigh = if (chartDayHigh == null) h else maxOf(chartDayHigh, h)
                chartDayLow = if (chartDayLow == null) l else minOf(chartDayLow, l)
            }
        }

        val resolved = resolveTwIntradaySeries(
            intradayTimestamps = intradayTs,
            intradayCloses = intradayCloses,
            intradayVolumes = intradayVols,
            realtimeTimestampSec = misQuote?.timestampSec,
            realtimePrice = misQuote?.price,
            realtimeOpen = misQuote?.open,
            realtimeVolumeLots = misQuote?.volumeLots,
            hasRealTrade = misQuote?.hasRealTrade == true
        )

        val metaPrevClose = meta?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull
            ?: meta?.get("previousClose")?.jsonPrimitive?.doubleOrNull
        val prevClose = misQuote?.prevClose
            ?: metaPrevClose
            ?: resolved.second.firstOrNull()
            ?: 0.0

        val metaPrice = meta?.get("regularMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val rawPrice = misQuote?.price
            ?: metaPrice
            ?: resolved.second.lastOrNull()
            ?: prevClose

        if (rawPrice <= 0.0) return null

        val change = rawPrice - prevClose
        val pct = if (prevClose > 0.0) (change / prevClose) * 100.0 else 0.0
        val rawHigh = misQuote?.high ?: chartDayHigh ?: resolved.second.maxOrNull()
        val rawLow = misQuote?.low ?: chartDayLow ?: resolved.second.minOrNull()

        val metaTimeSec = meta?.get("regularMarketTime")?.jsonPrimitive?.longOrNull
        val lastUpdated = misQuote?.time?.takeIf { it.isNotBlank() }
            ?: metaTimeSec?.takeIf { it > 0L }?.let { formatEpochMsToTime(it * 1000L) }
            ?: resolved.first.lastOrNull()?.let { formatEpochMsToTime(it * 1000L) }
            ?: ""

        return StockQuote(
            currentPrice = round(rawPrice * 100.0) / 100.0,
            change = round(change * 100.0) / 100.0,
            percentChange = round(pct * 100.0) / 100.0,
            dayHigh = rawHigh?.let { round(it * 100.0) / 100.0 },
            dayLow = rawLow?.let { round(it * 100.0) / 100.0 },
            afterHoursPrice = null,
            afterHoursChange = null,
            afterHoursPercentChange = null,
            afterHoursTime = null,
            lastUpdated = lastUpdated,
            chartPoints = resolved.second.map { it.toFloat() },
            chartTimestamps = resolved.first,
            chartVolumes = resolved.third,
            previousClose = prevClose.toFloat(),
            backtestProbability = 0f,
            backtestReturn = 0f,
            hasBacktestData = false,
            companyName = index.displayName
        )
    }

    fun getUsIndicesQuoteFlow(
        indices: List<UsMarketIndex>,
        initialDelayMs: Long = 0L
    ): Flow<Map<UsMarketIndex, StockQuote>> = flow {
        if (indices.isEmpty()) return@flow
        if (initialDelayMs > 0L) delay(initialDelayMs)
        val currentMap = mutableMapOf<UsMarketIndex, StockQuote>()
        while (true) {
            indices.forEachIndexed { idxPos, idx ->
                if (idxPos > 0) delay(INDEX_STAGGER_DELAY_MS)
                val quote = try {
                    fetchUsIndexQuote(idx)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                if (quote != null) {
                    currentMap[idx] = quote
                    emit(currentMap.toMap())
                }
            }
            delay(QUOTE_POLL_INTERVAL_MS)
        }
    }

    internal suspend fun fetchUsIndexQuote(index: UsMarketIndex): StockQuote? {
        val primary = try {
            parseUsIndexChart(api.getChart(index.symbol, range = "1d", interval = "1m"), index)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (primary != null && primary.currentPrice > 0.0) return primary

        return try {
            parseUsIndexChart(api.getChart(index.symbol, range = "5d", interval = "5m"), index)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseUsIndexChart(jsonStr: String, index: UsMarketIndex): StockQuote? {
        val chartObj = safeParseJson(jsonStr)?.jsonObject
            ?.get("chart")?.jsonObject
            ?.get("result")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?: return null

        val meta = chartObj["meta"]?.jsonObject
        val timestampsRaw = chartObj["timestamp"]?.jsonArray?.mapNotNull { it.jsonPrimitive.longOrNull } ?: emptyList()
        val quoteIndicators = chartObj["indicators"]?.jsonObject
            ?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
        val closeArr = quoteIndicators?.get("close")?.jsonArray
        val highArr = quoteIndicators?.get("high")?.jsonArray
        val lowArr = quoteIndicators?.get("low")?.jsonArray
        val volArr = quoteIndicators?.get("volume")?.jsonArray

        val intradayTs = mutableListOf<Long>()
        val intradayCloses = mutableListOf<Double>()
        val intradayVols = mutableListOf<Float>()
        var chartDayHigh: Double? = null
        var chartDayLow: Double? = null

        for (i in timestampsRaw.indices) {
            val c = closeArr?.getOrNull(i)?.jsonPrimitive?.doubleOrNull
            if (c != null && c.isFinite() && c > 0.0) {
                val h = highArr?.getOrNull(i)?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 } ?: c
                val l = lowArr?.getOrNull(i)?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 } ?: c
                val v = volArr?.getOrNull(i)?.jsonPrimitive?.floatOrNull?.takeIf { it.isFinite() && it >= 0f } ?: 0f
                intradayTs.add(timestampsRaw[i])
                intradayCloses.add(c)
                intradayVols.add(v)
                chartDayHigh = if (chartDayHigh == null) h else maxOf(chartDayHigh, h)
                chartDayLow = if (chartDayLow == null) l else minOf(chartDayLow, l)
            }
        }

        val prevClose = meta?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
            ?: meta?.get("previousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
            ?: intradayCloses.firstOrNull()
            ?: 0.0

        val metaPrice = meta?.get("regularMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
        val rawPrice = metaPrice ?: intradayCloses.lastOrNull() ?: prevClose
        if (rawPrice <= 0.0) return null

        val change = rawPrice - prevClose
        val pct = if (prevClose > 0.0) (change / prevClose) * 100.0 else 0.0
        val metaHigh = meta?.get("regularMarketDayHigh")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
        val metaLow = meta?.get("regularMarketDayLow")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
        val rawHigh = metaHigh ?: chartDayHigh ?: intradayCloses.maxOrNull()
        val rawLow = metaLow ?: chartDayLow ?: intradayCloses.minOrNull()

        val metaTimeSec = meta?.get("regularMarketTime")?.jsonPrimitive?.longOrNull
        val lastUpdated = metaTimeSec?.takeIf { it > 0L }?.let { formatEpochMsToTime(it * 1000L) }
            ?: intradayTs.lastOrNull()?.let { formatEpochMsToTime(it * 1000L) }
            ?: ""

        val usPeriods = parseUsTradingPeriods(meta)
        val hasRegularBounds = usPeriods.regStart != null && usPeriods.regEnd != null && intradayTs.isNotEmpty()

        return StockQuote(
            currentPrice = round(rawPrice * 100.0) / 100.0,
            change = round(change * 100.0) / 100.0,
            percentChange = round(pct * 100.0) / 100.0,
            dayHigh = rawHigh?.let { round(it * 100.0) / 100.0 },
            dayLow = rawLow?.let { round(it * 100.0) / 100.0 },
            afterHoursPrice = null,
            afterHoursChange = null,
            afterHoursPercentChange = null,
            afterHoursTime = null,
            lastUpdated = lastUpdated,
            chartPoints = intradayCloses.map { it.toFloat() },
            chartTimestamps = intradayTs,
            chartVolumes = intradayVols,
            previousClose = prevClose.toFloat(),
            backtestProbability = 0f,
            backtestReturn = 0f,
            hasBacktestData = false,
            companyName = index.displayName,
            chartSessionStartTimestamp = if (hasRegularBounds) usPeriods.regStart else null,
            chartSessionEndTimestamp = if (hasRegularBounds) usPeriods.regEnd else null
        )
    }

    internal fun parseTwRealtimeChartPayload(jsonStr: String): JsonObject? {
        val parsed = safeParseJson(jsonStr) ?: return null
        val arr = parsed as? JsonArray ?: return null
        val chartObj = arr.firstOrNull()?.jsonObject?.get("chart")?.jsonObject ?: return null
        if (chartObj["meta"]?.jsonObject == null) return null
        return chartObj
    }

    internal fun resolveTwIntradaySeries(
        intradayTimestamps: List<Long>,
        intradayCloses: List<Double>,
        intradayVolumes: List<Float>,
        realtimeTimestampSec: Long?,
        realtimePrice: Double?,
        realtimeOpen: Double?,
        realtimeVolumeLots: Float?,
        hasRealTrade: Boolean
    ): Triple<List<Long>, List<Double>, List<Float>> {
        if (hasRealTrade && realtimeTimestampSec != null && realtimePrice != null && realtimePrice > 0.0) {
            val taipeiOffsetSec = 8L * 3600L
            val twDay = (realtimeTimestampSec + taipeiOffsetSec) / 86400L
            val chartDay = intradayTimestamps.lastOrNull()?.let { (it + taipeiOffsetSec) / 86400L }
            if (chartDay == null || chartDay < twDay) {
                val sessionOpenSec = twDay * 86400L - taipeiOffsetSec + 9L * 3600L
                val vol = (realtimeVolumeLots ?: 0f).coerceAtLeast(0f)
                return if (realtimeOpen != null && realtimeOpen > 0.0 && realtimeTimestampSec > sessionOpenSec + 30L) {
                    Triple(
                        listOf(sessionOpenSec, realtimeTimestampSec),
                        listOf(realtimeOpen, realtimePrice),
                        listOf(0f, vol)
                    )
                } else {
                    Triple(
                        listOf(realtimeTimestampSec),
                        listOf(realtimePrice),
                        listOf(vol)
                    )
                }
            }
        }
        return Triple(intradayTimestamps, intradayCloses, intradayVolumes)
    }

    private fun getRangeString(historyDays: Int, strategy: Int, forecastDays: Int = 5): String {
        val effectiveDays = when (strategy) {
            0 -> historyDays + (if (forecastDays >= 20) 20 else 5)
            1 -> historyDays
            2, 3, 4, 5 -> historyDays + 20
            6, 7, 8 -> historyDays + 25
            else -> historyDays
        }
        return when {
            effectiveDays <= 20 -> "1mo"
            effectiveDays <= 58 -> "3mo"
            effectiveDays <= 120 -> "6mo"
            effectiveDays <= 245 -> "1y"
            effectiveDays <= 490 -> "2y"
            else -> "5y"
        }
    }

    fun getStockQuoteFlow(symbol: String, historyDays: Int, forecastDays: Int, strategy: Int): Flow<StockQuote> = flow {
        var hasEmittedValidQuote = false
        while (true) {
            val quote = fetchStockQuoteOnce(
                symbol = symbol,
                historyDays = historyDays,
                forecastDays = forecastDays,
                strategy = strategy,
                hasExistingValidQuote = hasEmittedValidQuote
            )
            if (quote != null) {
                emit(quote)
                if (quote.currentPrice > 0.0) {
                    hasEmittedValidQuote = true
                }
            }
            delay(QUOTE_POLL_INTERVAL_MS)
        }
    }

    internal suspend fun fetchStockQuoteOnce(
        symbol: String,
        historyDays: Int,
        forecastDays: Int,
        strategy: Int,
        hasExistingValidQuote: Boolean
    ): StockQuote? {
        val isTwSymbol = symbol.uppercase().endsWith(".TW") || symbol.uppercase().endsWith(".TWO")
        return try {
                val intradayResult: JsonObject? = if (isTwSymbol) {
                    val twChart = try {
                        parseTwRealtimeChartPayload(api.getTwRealtimeChart(symbol))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                    twChart ?: run {
                        val fallbackStr = api.getChart(symbol, range = "1d", interval = "5m")
                        safeParseJson(fallbackStr)?.jsonObject
                            ?.get("chart")?.jsonObject
                            ?.get("result")?.jsonArray
                            ?.firstOrNull()?.jsonObject
                    }
                } else {
                    val intradayStr = api.getChart(symbol, range = "1d", interval = "5m", includePrePost = true)
                    safeParseJson(intradayStr)?.jsonObject
                        ?.get("chart")?.jsonObject
                        ?.get("result")?.jsonArray
                        ?.firstOrNull()?.jsonObject
                }
                val metaObj = intradayResult?.get("meta")?.jsonObject
                val timestampsArr = intradayResult?.get("timestamp")?.jsonArray ?: emptyList()
                val indicatorsObj = intradayResult?.get("indicators")?.jsonObject
                val quoteArr = indicatorsObj?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
                val closeArr = quoteArr?.get("close")?.jsonArray ?: emptyList()
                val highArr = quoteArr?.get("high")?.jsonArray ?: emptyList()
                val lowArr = quoteArr?.get("low")?.jsonArray ?: emptyList()

                val volumeArr = quoteArr?.get("volume")?.jsonArray ?: emptyList()
                val rawVolumes = volumeArr.map { it.jsonPrimitive.floatOrNull ?: 0f }
                val rawCloses = closeArr.map { it.jsonPrimitive.doubleOrNull }
                val rawTimestamps = timestampsArr.map { it.jsonPrimitive.longOrNull ?: 0L }

                val validPairs = rawCloses.indices.filter { i ->
                    i < rawTimestamps.size && rawCloses[i] != null && rawCloses[i]!! > 0.0
                }.map { i ->
                    Triple(rawTimestamps[i], rawCloses[i]!!, if (i < rawVolumes.size) rawVolumes[i] else 0f)
                }

                val intradayTimestamps = validPairs.map { it.first }
                val intradayCloses = validPairs.map { it.second }
                val intradayVolumes = validPairs.map { it.third }
                val intradayHighFallback = highArr.mapNotNull { it.jsonPrimitive.doubleOrNull }.filter { it > 0.0 }.maxOrNull()
                val intradayLowFallback = lowArr.mapNotNull { it.jsonPrimitive.doubleOrNull }.filter { it > 0.0 }.minOrNull()

                val rangeStr = getRangeString(historyDays, strategy, forecastDays)

                val shouldFetchUsOvernight = !isTwSymbol && isUsEquityForOvernight(symbol)
                val (historyStr, rhOvernightJson) = coroutineScope {
                    val histDeferred = async { api.getChart(symbol, range = rangeStr, interval = "1d") }
                    val rhDeferred = if (shouldFetchUsOvernight) {
                        async {
                            try {
                                api.getRobinhood24x5Historicals(symbol)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                null
                            }
                        }
                    } else {
                        null
                    }
                    Pair(histDeferred.await(), rhDeferred?.await())
                }
                val historyRoot = safeParseJson(historyStr)?.jsonObject
                val historyResult = historyRoot?.get("chart")?.jsonObject?.get("result")?.jsonArray?.firstOrNull()?.jsonObject
                val historyIndicators = historyResult?.get("indicators")?.jsonObject
                val historyQuoteArr = historyIndicators?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
                val historyCloseArr = historyQuoteArr?.get("close")?.jsonArray ?: emptyList()
                val historyHighArr = historyQuoteArr?.get("high")?.jsonArray ?: emptyList()
                val historyLowArr = historyQuoteArr?.get("low")?.jsonArray ?: emptyList()
                val historyTimestampArr = historyResult?.get("timestamp")?.jsonArray ?: emptyList()
                val historyVolumeArr = historyQuoteArr?.get("volume")?.jsonArray ?: emptyList()

                val validHistoryIndices = historyCloseArr.indices.filter { i ->
                    i < historyTimestampArr.size &&
                        i < historyHighArr.size &&
                        i < historyLowArr.size &&
                        (historyCloseArr[i].jsonPrimitive.doubleOrNull ?: 0.0) > 0.0
                }
                val filteredHistoryCloses = validHistoryIndices.map { historyCloseArr[it].jsonPrimitive.doubleOrNull ?: 0.0 }
                val filteredHistoryHighs = validHistoryIndices.map { i ->
                    historyHighArr[i].jsonPrimitive.doubleOrNull ?: (historyCloseArr[i].jsonPrimitive.doubleOrNull ?: 0.0)
                }
                val filteredHistoryLows = validHistoryIndices.map { i ->
                    historyLowArr[i].jsonPrimitive.doubleOrNull ?: (historyCloseArr[i].jsonPrimitive.doubleOrNull ?: 0.0)
                }
                val filteredHistoryTimestamps = validHistoryIndices.map { historyTimestampArr[it].jsonPrimitive.longOrNull ?: 0L }
                val filteredHistoryVolumes = validHistoryIndices.map { i ->
                    if (i < historyVolumeArr.size) historyVolumeArr[i].jsonPrimitive.floatOrNull ?: 0f else 0f
                }

                val regularMarketPrice = metaObj?.get("regularMarketPrice")?.jsonPrimitive?.doubleOrNull
                val regularMarketTime = metaObj?.get("regularMarketTime")?.jsonPrimitive?.longOrNull
                val chartPreviousClose = metaObj?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull
                val metaPreviousClose = metaObj?.get("previousClose")?.jsonPrimitive?.doubleOrNull
                val regularMarketDayHigh = metaObj?.get("regularMarketDayHigh")?.jsonPrimitive?.doubleOrNull ?: intradayHighFallback
                val regularMarketDayLow = metaObj?.get("regularMarketDayLow")?.jsonPrimitive?.doubleOrNull ?: intradayLowFallback

                val fetchedCompanyName = metaObj?.get("shortName")?.jsonPrimitive?.contentOrNull
                    ?: metaObj?.get("longName")?.jsonPrimitive?.contentOrNull
                    ?: metaObj?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: usCompanyNameMap[symbol.uppercase().trim()]

                val lastTradeTime = regularMarketTime ?: intradayTimestamps.lastOrNull()
                val yahooTime = if (lastTradeTime != null && lastTradeTime > 0) formatEpochMsToTime(lastTradeTime * 1000) else ""

                val realtimeTw = if (isTwSymbol) {
                    fetchTwRealtime(symbol)
                } else {
                    null
                }
                // Only stamp MIS clock time when MIS actually returned a real trade (z != "-").
                // Otherwise the price falls back to Yahoo regularMarketPrice, so keep Yahoo's trade timestamp.
                val currentTime = if (realtimeTw?.hasRealTrade == true && !realtimeTw.time.isNullOrBlank()) {
                    realtimeTw.time
                } else {
                    yahooTime.ifBlank { realtimeTw?.time.orEmpty() }
                }

                if (metaObj != null) {
                    val isTw = symbol.uppercase().endsWith(".TW") || symbol.uppercase().endsWith(".TWO")
                    val usPeriods = if (!isTw) parseUsTradingPeriods(metaObj) else null
                    val usOvernightBars = if (!isTw && !rhOvernightJson.isNullOrBlank()) {
                        extractRelevantUsOvernightBars(
                            rh = parseRobinhood24x5Historicals(rhOvernightJson),
                            yahooPeriods = usPeriods,
                            lastYahooTs = intradayTimestamps.lastOrNull(),
                            firstYahooTs = intradayTimestamps.firstOrNull()
                        )
                    } else {
                        emptyList()
                    }

                    val usSparkline = if (!isTwSymbol) {
                        resolveUsCardSparklineSeries(
                            intradayTimestamps = intradayTimestamps,
                            intradayCloses = intradayCloses,
                            intradayVolumes = intradayVolumes,
                            usOvernightBars = usOvernightBars,
                            usPeriods = usPeriods,
                            regularMarketPrice = regularMarketPrice,
                            regularMarketTime = regularMarketTime
                        )
                    } else {
                        null
                    }

                    val (resolvedTimestamps, resolvedCloses, resolvedVolumes) = if (isTwSymbol) {
                        resolveTwIntradaySeries(
                            intradayTimestamps = intradayTimestamps,
                            intradayCloses = intradayCloses,
                            intradayVolumes = intradayVolumes,
                            realtimeTimestampSec = realtimeTw?.timestampSec,
                            realtimePrice = realtimeTw?.price,
                            realtimeOpen = realtimeTw?.open,
                            realtimeVolumeLots = realtimeTw?.volumeLots,
                            hasRealTrade = realtimeTw?.hasRealTrade == true
                        )
                    } else {
                        Triple(
                            usSparkline?.timestamps.orEmpty(),
                            usSparkline?.closes.orEmpty(),
                            usSparkline?.volumes.orEmpty()
                        )
                    }
                    val overnightStartTs = usSparkline?.overnightStartTs
                    val overnightEndTs = usSparkline?.overnightEndTs

                    val useIntraday = resolvedCloses.isNotEmpty()
                    val chartTimestamps = if (useIntraday) resolvedTimestamps else filteredHistoryTimestamps.takeLast(20)
                    val chartPoints = if (useIntraday) resolvedCloses.map { it.toFloat() } else filteredHistoryCloses.takeLast(20).map { it.toFloat() }
                    val chartVolumes = if (useIntraday) resolvedVolumes else filteredHistoryVolumes.takeLast(20)
                    val chartSessionStartTs = if (useIntraday) usSparkline?.sessionStartTs else null
                    val chartSessionEndTs = if (useIntraday) usSparkline?.sessionEndTs else null

                    // Prefer actual live TWSE MIS trade price (z). When MIS returns z="-" (hasRealTrade=false),
                    // prefer Yahoo zero-delay regularMarketPrice over MIS ask/bid fallback so price matches last trade.
                    val regPrice: Double = if (realtimeTw?.hasRealTrade == true) {
                        realtimeTw.price
                    } else {
                        regularMarketPrice ?: realtimeTw?.price ?: filteredHistoryCloses.lastOrNull() ?: 0.0
                    }
                    val prevClose = resolveQuotePreviousClose(
                        realtimeTwPrevClose = realtimeTw?.prevClose,
                        metaPreviousClose = metaPreviousClose,
                        metaChartPreviousClose = chartPreviousClose,
                        filteredHistoryCloses = filteredHistoryCloses,
                        regularPrice = regPrice
                    )
                    val regChange = regPrice - prevClose
                    val regPercentChange = if (prevClose != 0.0) (regChange / prevClose) * 100 else 0.0
                    val finalDayHigh = realtimeTw?.high ?: regularMarketDayHigh
                    val finalDayLow = realtimeTw?.low ?: regularMarketDayLow

                    val resolvedExt = if (!isTw && usPeriods != null) {
                        val lastPostPrice = usPeriods.regEnd?.let { rEnd ->
                            validPairs.lastOrNull { it.first >= rEnd }?.second
                        }
                        val lastBarPair = validPairs.lastOrNull()
                        val baseExt = resolveUsExtendedQuote(
                            metaObj = metaObj,
                            regularPrice = regPrice,
                            periods = usPeriods,
                            lastBarTimestampSec = lastBarPair?.first,
                            lastBarPrice = lastBarPair?.second,
                            lastPostBarPrice = lastPostPrice,
                            nowEpochSec = currentEpochSeconds()
                        )
                        val activeOvernightTail = usOvernightBars.lastOrNull()?.takeIf { bar ->
                            val postEnd = usPeriods.postEnd ?: intradayTimestamps.lastOrNull() ?: Long.MAX_VALUE
                            bar.timestampSec >= postEnd
                        }
                        if (baseExt != null) {
                            baseExt
                        } else if (activeOvernightTail != null && regPrice > 0.0 && abs(activeOvernightTail.close - regPrice) > 0.0001) {
                            val diff = activeOvernightTail.close - regPrice
                            ResolvedUsExtendedQuote(
                                session = UsExtendedSession.OVERNIGHT,
                                price = activeOvernightTail.close,
                                change = diff,
                                percentChange = (diff / regPrice) * 100.0,
                                timeLabel = formatEpochSecToHHmm(activeOvernightTail.timestampSec, usPeriods.tzOffsetSec)
                            )
                        } else {
                            null
                        }
                    } else {
                        null
                    }

                    val historyVolumesDouble = filteredHistoryVolumes.map { it.toDouble() }
                    val backtest = when (strategy) {
                        0 -> calculateRangeBacktest(regPrice, filteredHistoryHighs, filteredHistoryLows, filteredHistoryCloses, historyDays, forecastDays, filterByMaTrend = true)
                        1 -> calculateRangeBacktest(regPrice, filteredHistoryHighs, filteredHistoryLows, filteredHistoryCloses, historyDays, forecastDays, filterByMaTrend = false)
                        2 -> calculateBollingerBacktest(regPrice, filteredHistoryCloses, historyDays, forecastDays)
                        3 -> calculateMaStateBacktest(regPrice, filteredHistoryCloses, historyDays, forecastDays)
                        4 -> calculateAlignmentBacktest(regPrice, filteredHistoryCloses, historyDays, forecastDays)
                        5 -> calculateSlopeBacktest(regPrice, filteredHistoryCloses, historyDays, forecastDays)
                        6 -> calculateKnnPatternBacktest(regPrice, filteredHistoryCloses, historyVolumesDouble, historyDays, forecastDays)
                        7 -> calculateVolumeMomentumBacktest(regPrice, filteredHistoryHighs, filteredHistoryLows, filteredHistoryCloses, historyVolumesDouble, historyDays, forecastDays)
                        8 -> calculateEnsembleBacktest(regPrice, filteredHistoryHighs, filteredHistoryLows, filteredHistoryCloses, historyVolumesDouble, historyDays, forecastDays)
                        else -> calculateRangeBacktest(regPrice, filteredHistoryHighs, filteredHistoryLows, filteredHistoryCloses, historyDays, forecastDays, filterByMaTrend = true)
                    }

                    val quote = StockQuote(
                        currentPrice = regPrice,
                        change = round(regChange * 100.0) / 100.0,
                        percentChange = round(regPercentChange * 100.0) / 100.0,
                        dayHigh = finalDayHigh,
                        dayLow = finalDayLow,
                        afterHoursPrice = resolvedExt?.price,
                        afterHoursChange = resolvedExt?.let { round(it.change * 100.0) / 100.0 },
                        afterHoursPercentChange = resolvedExt?.let { round(it.percentChange * 100.0) / 100.0 },
                        afterHoursTime = resolvedExt?.timeLabel,
                        afterHoursLabel = resolvedExt?.session?.label,
                        lastUpdated = currentTime,
                        chartPoints = chartPoints,
                        chartTimestamps = chartTimestamps,
                        chartVolumes = chartVolumes,
                        previousClose = prevClose.toFloat(),
                        backtestProbability = backtest.probability,
                        backtestReturn = backtest.returnRate,
                        hasBacktestData = backtest.hasData,
                        companyName = fetchedCompanyName,
                        backtestSampleCount = backtest.sampleCount,
                        backtestPayoffRatio = backtest.payoffRatio,
                        backtestMaxDrawdown = backtest.maxDrawdown,
                        backtestConfidence = backtest.confidence,
                        overnightStartTimestamp = overnightStartTs,
                        overnightEndTimestamp = overnightEndTs,
                        chartSessionStartTimestamp = chartSessionStartTs,
                        chartSessionEndTimestamp = chartSessionEndTs
                    )
                    quote
                } else if (!hasExistingValidQuote) {
                    StockQuote(-1.0, 0.0, 0.0, null, null, null, null, null, null, currentTime, emptyList(), emptyList(), emptyList(), 0f, 0.5f, 0f, false, companyName = fetchedCompanyName)
                } else {
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                if (!hasExistingValidQuote) {
                    val isTw = symbol.uppercase().endsWith(".TW") || symbol.uppercase().endsWith(".TWO")
                    val fallbackTwName = getTwNameMap(6)[symbol.uppercase()]
                    val fallbackUsName = usCompanyNameMap[symbol.uppercase()] ?: symbol
                    val compName = if (isTw) (fallbackTwName ?: symbol) else fallbackUsName
                    StockQuote(
                        currentPrice = -1.0,
                        change = 0.0,
                        percentChange = 0.0,
                        dayHigh = null,
                        dayLow = null,
                        afterHoursPrice = null,
                        afterHoursChange = null,
                        afterHoursPercentChange = null,
                        afterHoursTime = null,
                        lastUpdated = "",
                        chartPoints = emptyList(),
                        chartTimestamps = emptyList(),
                        chartVolumes = emptyList(),
                        previousClose = 0f,
                        backtestProbability = 0.5f,
                        backtestReturn = 0.0f,
                        hasBacktestData = false,
                        companyName = compName
                    )
                } else {
                    null
                }
            }
    }

    internal fun formatDetailPrice(price: Double): String {
        val scaled = (price * 100.0).roundToLong()
        val isNeg = scaled < 0
        val absScaled = kotlin.math.abs(scaled)
        val whole = absScaled / 100
        val frac = absScaled % 100
        val fracStr = if (frac < 10) "0$frac" else "$frac"
        return "${if (isNeg) "-" else ""}$whole.$fracStr"
    }

    internal fun parseTwOrderBook(
        aStr: String?,
        fStr: String?,
        bStr: String?,
        gStr: String?
    ): TwOrderBook? {
        fun parseSide(priceStr: String?, volStr: String?): List<OrderBookLevel> {
            val prices = priceStr?.split("_")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            val vols = volStr?.split("_")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            val count = minOf(5, maxOf(prices.size, vols.size))
            val levels = mutableListOf<OrderBookLevel>()
            for (idx in 0 until count) {
                val rawPrice = prices.getOrNull(idx).orEmpty()
                val rawVol = vols.getOrNull(idx).orEmpty()
                if ((rawPrice.isEmpty() || rawPrice == "-") && (rawVol.isEmpty() || rawVol == "-")) {
                    continue
                }
                val parsedPrice = rawPrice.toDoubleOrNull()
                val parsedVol = rawVol.toLongOrNull() ?: 0L
                val (finalPrice, priceLabel) = when {
                    parsedPrice == null -> null to "-"
                    parsedPrice == 0.0 -> null to "市價"
                    else -> parsedPrice to formatDetailPrice(parsedPrice)
                }
                if (finalPrice == null && priceLabel == "-" && parsedVol <= 0L) {
                    continue
                }
                levels.add(
                    OrderBookLevel(
                        level = idx + 1,
                        price = finalPrice,
                        priceLabel = priceLabel,
                        volume = parsedVol
                    )
                )
            }
            return levels
        }

        val asks = parseSide(aStr, fStr)
        val bids = parseSide(bStr, gStr)
        if (asks.isEmpty() && bids.isEmpty()) return null
        return TwOrderBook(bids = bids, asks = asks)
    }

    internal fun parseYahooIntradayTrades(
        jsonStr: String,
        isTwMarket: Boolean,
        limit: Int = 10
    ): Pair<Double?, List<TradeTick>> {
        val twChart = parseTwRealtimeChartPayload(jsonStr)
        val volumeAlreadyInLots = twChart != null
        val result = twChart ?: run {
            val root = safeParseJson(jsonStr)?.jsonObject ?: return null to emptyList()
            root["chart"]?.jsonObject?.get("result")?.jsonArray?.firstOrNull()?.jsonObject
                ?: return null to emptyList()
        }
        val metaObj = result["meta"]?.jsonObject
        val referencePrice = metaObj?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull
            ?: metaObj?.get("previousClose")?.jsonPrimitive?.doubleOrNull

        val timestampsArr = result["timestamp"]?.jsonArray ?: emptyList()
        val quoteArr = result["indicators"]?.jsonObject?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
        val closeArr = quoteArr?.get("close")?.jsonArray ?: emptyList()
        val volumeArr = quoteArr?.get("volume")?.jsonArray ?: emptyList()

        val maxIdx = minOf(timestampsArr.size, closeArr.size) - 1
        if (maxIdx < 0) return referencePrice to emptyList()

        fun buildTick(i: Int): TradeTick? {
            val ts = timestampsArr[i].jsonPrimitive.longOrNull ?: return null
            val close = closeArr[i].jsonPrimitive.doubleOrNull ?: return null
            if (close <= 0.0) return null
            val rawVol = if (i < volumeArr.size) {
                volumeArr[i].jsonPrimitive.doubleOrNull ?: 0.0
            } else {
                0.0
            }
            val displayVol = if (isTwMarket) {
                if (volumeAlreadyInLots) {
                    round(rawVol).coerceAtLeast(0.0)
                } else {
                    when {
                        rawVol >= 1000.0 -> round(rawVol / 1000.0)
                        rawVol > 0.0 -> (round(rawVol / 100.0) / 10.0).coerceAtLeast(0.1)
                        else -> 0.0
                    }
                }
            } else {
                round(rawVol).coerceAtLeast(0.0)
            }
            return TradeTick(
                time = formatEpochMsToTime(ts * 1000),
                price = close,
                volume = displayVol,
                isLots = isTwMarket
            )
        }

        // First collect bars with positive volume (skipping incomplete trailing vol=0 bars)
        val nonZeroTrades = mutableListOf<TradeTick>()
        for (i in maxIdx downTo 0) {
            val tick = buildTick(i) ?: continue
            if (tick.volume > 0.0) {
                nonZeroTrades.add(tick)
                if (nonZeroTrades.size >= limit) break
            }
        }
        if (nonZeroTrades.isNotEmpty()) {
            return referencePrice to nonZeroTrades
        }

        // Fallback if all available bars report 0 volume
        val fallbackTrades = mutableListOf<TradeTick>()
        for (i in maxIdx downTo 0) {
            val tick = buildTick(i) ?: continue
            fallbackTrades.add(tick)
            if (fallbackTrades.size >= limit) break
        }
        return referencePrice to fallbackTrades
    }

    internal fun mergeTwTrades(
        liveTicks: List<TradeTick>,
        yahooTrades: List<TradeTick>,
        limit: Int = 10
    ): List<TradeTick> {
        if (liveTicks.isEmpty()) return yahooTrades.take(limit)
        val result = mutableListOf<TradeTick>()
        result.addAll(liveTicks.take(limit))
        if (result.size >= limit) return result

        val oldestLiveMinute = liveTicks.last().time.take(5)
        for (tick in yahooTrades) {
            val tickMinute = tick.time.take(5)
            val isOlderMinute = oldestLiveMinute.length == 5 && tickMinute.length == 5 && tickMinute < oldestLiveMinute
            if (isOlderMinute) {
                result.add(tick)
                if (result.size >= limit) break
            }
        }
        return result
    }

    internal fun parseTwPriceVolumes(jsonStr: String): List<PriceVolumeLevel> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val arr = root["priceByVolumes"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val rawPriceStr = obj["price"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val price = rawPriceStr.toDoubleOrNull() ?: return@mapNotNull null
            val volLots = obj["volumeK"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.replace(",", "")
                ?.toDoubleOrNull()
                ?.roundToLong()
                ?: return@mapNotNull null
            if (price <= 0.0 || volLots <= 0L) return@mapNotNull null
            PriceVolumeLevel(
                price = price,
                priceLabel = rawPriceStr.ifBlank { formatDetailPrice(price) },
                volumeLots = volLots
            )
        }.sortedByDescending { it.price }
    }

    internal data class TwQuoteExtra(
        val openPrice: Double? = null,
        val dayHigh: Double? = null,
        val dayLow: Double? = null,
        val previousClose: Double? = null,
        val limitUpPrice: Double? = null,
        val limitDownPrice: Double? = null,
        val totalVolumeLots: Long? = null,
        val avgPrice: Double? = null,
        val innerVolumeLots: Long? = null,
        val outerVolumeLots: Long? = null,
        val innerPercent: Double? = null,
        val outerPercent: Double? = null
    )

    internal fun parseTwStockQuoteDetails(jsonStr: String): TwQuoteExtra? {
        val parsed = safeParseJson(jsonStr) ?: return null
        val item = when (parsed) {
            is JsonArray -> parsed.firstOrNull() as? JsonObject
            is JsonObject -> parsed["list"]?.jsonArray?.firstOrNull() as? JsonObject ?: parsed
            else -> null
        } ?: return null

        fun extractRawString(key: String): String? {
            val elem = item[key] ?: return null
            return when (elem) {
                is JsonPrimitive -> elem.contentOrNull?.trim()
                is JsonObject -> elem["raw"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: elem["fmt"]?.jsonPrimitive?.contentOrNull?.trim()
                else -> null
            }?.takeIf { it.isNotEmpty() && it != "-" && it != "null" }
        }

        fun extractPositiveDouble(key: String): Double? =
            extractRawString(key)?.replace(",", "")?.toDoubleOrNull()?.takeIf { it > 0.0 }

        fun extractNonNegLong(key: String): Long? =
            extractRawString(key)?.replace(",", "")?.toDoubleOrNull()?.roundToLong()?.takeIf { it >= 0L }

        fun extractPercent(key: String): Double? =
            extractRawString(key)?.replace("%", "")?.replace(",", "")?.trim()?.toDoubleOrNull()
                ?.takeIf { it in 0.0..100.0 }

        val openPrice = extractPositiveDouble("regularMarketOpen") ?: extractPositiveDouble("openPrice")
        val dayHigh = extractPositiveDouble("regularMarketDayHigh")
        val dayLow = extractPositiveDouble("regularMarketDayLow")
        val prevClose = extractPositiveDouble("regularMarketPreviousClose")
        val limitUp = extractPositiveDouble("limitUpPrice")
        val limitDown = extractPositiveDouble("limitDownPrice")
        val avgPrice = extractPositiveDouble("avgPrice")
        val volumeK = extractNonNegLong("volumeK")
            ?: extractNonNegLong("volume")?.let { if (it >= 1000L) it / 1000L else it }
            ?: extractNonNegLong("regularMarketVolume")?.let { if (it >= 1000L) it / 1000L else it }
        val inMarket = extractNonNegLong("inMarket")
        val outMarket = extractNonNegLong("outMarket")
        var inPct = extractPercent("inMarketPercentage")
        var outPct = extractPercent("outMarketPercentage")
        if (inPct == null && outPct == null && inMarket != null && outMarket != null) {
            val sum = (inMarket + outMarket).toDouble()
            if (sum > 0.0) {
                inPct = (inMarket / sum) * 100.0
                outPct = (outMarket / sum) * 100.0
            }
        }

        if (openPrice == null && dayHigh == null && dayLow == null && limitUp == null &&
            limitDown == null && avgPrice == null && volumeK == null &&
            inMarket == null && outMarket == null
        ) {
            return null
        }

        return TwQuoteExtra(
            openPrice = openPrice,
            dayHigh = dayHigh,
            dayLow = dayLow,
            previousClose = prevClose,
            limitUpPrice = limitUp,
            limitDownPrice = limitDown,
            totalVolumeLots = volumeK,
            avgPrice = avgPrice,
            innerVolumeLots = inMarket,
            outerVolumeLots = outMarket,
            innerPercent = inPct,
            outerPercent = outPct
        )
    }

    internal fun formatEpochSecToHHmm(epochSec: Long, tzOffsetSec: Long): String {
        if (epochSec <= 0L) return ""
        val localSec = (((epochSec + tzOffsetSec) % 86400L) + 86400L) % 86400L
        val hours = localSec / 3600L
        val minutes = (localSec % 3600L) / 60L
        val hStr = if (hours < 10L) "0$hours" else "$hours"
        val mStr = if (minutes < 10L) "0$minutes" else "$minutes"
        return "$hStr:$mStr"
    }

    internal fun buildIntradayPointsWithVwap(
        timestamps: List<Long>,
        prices: List<Double>,
        volumes: List<Double>,
        tzOffsetSec: Long,
        typicalPrices: List<Double> = emptyList(),
        officialAvgPrice: Double? = null,
        sessions: List<IntradaySession> = emptyList()
    ): List<IntradayPoint> {
        val count = minOf(timestamps.size, prices.size)
        if (count == 0) return emptyList()
        val points = ArrayList<IntradayPoint>(count)
        var cumPV = 0.0
        var cumV = 0.0
        var sumPrice = 0.0
        var validCount = 0

        for (i in 0 until count) {
            val ts = timestamps[i]
            val price = prices[i]
            if (ts <= 0L || !price.isFinite() || price <= 0.0) continue
            val vol = volumes.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val barVwapPrice = typicalPrices.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: price
            validCount++
            sumPrice += barVwapPrice
            if (vol > 0.0) {
                cumPV += barVwapPrice * vol
                cumV += vol
            }
            val vwap = if (cumV > 0.0) cumPV / cumV else sumPrice / validCount
            val session = sessions.getOrNull(i) ?: IntradaySession.REGULAR
            points.add(
                IntradayPoint(
                    timestampSec = ts,
                    timeLabel = formatEpochSecToHHmm(ts, tzOffsetSec),
                    price = price,
                    vwap = vwap,
                    volume = vol,
                    session = session
                )
            )
        }

        if (points.isNotEmpty() && officialAvgPrice != null && officialAvgPrice > 0.0) {
            val computedLast = points.last().vwap
            val delta = officialAvgPrice - computedLast
            if (kotlin.math.abs(delta) / officialAvgPrice <= 0.05) {
                val n = points.size.toDouble()
                for (i in points.indices) {
                    val progress = (i + 1).toDouble() / n
                    val pt = points[i]
                    points[i] = pt.copy(vwap = pt.vwap + delta * progress)
                }
            }
        }
        return points
    }

    internal data class UsTradingPeriods(
        val preStart: Long? = null,
        val preEnd: Long? = null,
        val regStart: Long? = null,
        val regEnd: Long? = null,
        val postStart: Long? = null,
        val postEnd: Long? = null,
        val tzOffsetSec: Long = -18000L
    )

    internal data class ResolvedUsExtendedQuote(
        val session: UsExtendedSession,
        val price: Double,
        val change: Double,
        val percentChange: Double,
        val timeLabel: String? = null
    )

    internal fun parseUsTradingPeriods(metaObj: JsonObject?): UsTradingPeriods {
        val tzOffsetSec = metaObj?.get("gmtoffset")?.jsonPrimitive?.longOrNull ?: -18000L
        val ctp = metaObj?.get("currentTradingPeriod")?.jsonObject
        val pre = ctp?.get("pre")?.jsonObject
        val reg = ctp?.get("regular")?.jsonObject
        val post = ctp?.get("post")?.jsonObject
        return UsTradingPeriods(
            preStart = pre?.get("start")?.jsonPrimitive?.longOrNull,
            preEnd = pre?.get("end")?.jsonPrimitive?.longOrNull,
            regStart = reg?.get("start")?.jsonPrimitive?.longOrNull,
            regEnd = reg?.get("end")?.jsonPrimitive?.longOrNull,
            postStart = post?.get("start")?.jsonPrimitive?.longOrNull,
            postEnd = post?.get("end")?.jsonPrimitive?.longOrNull,
            tzOffsetSec = tzOffsetSec
        )
    }

    /**
     * Checks whether [epochSec] falls in the US Blue Ocean ATS overnight window:
     * Sun-Thu 20:00-23:59 ET or Mon-Fri 00:00-03:59 ET.
     */
    internal fun isUsOvernightWindow(epochSec: Long, tzOffsetSec: Long): Boolean {
        if (epochSec <= 0L) return false
        val localSec = epochSec + tzOffsetSec
        val dayNum = if (localSec >= 0L) localSec / 86400L else (localSec - 86399L) / 86400L
        // 1970-01-01 was Thursday (4); 0=Sun, 1=Mon, ..., 5=Fri, 6=Sat
        val dow = (((dayNum + 4L) % 7L) + 7L) % 7L
        val secOfDay = (((localSec % 86400L) + 86400L) % 86400L)
        val hour = secOfDay / 3600L
        return (dow in 0L..4L && hour >= 20L) || (dow in 1L..5L && hour < 4L)
    }

    internal fun resolveUsExtendedQuote(
        metaObj: JsonObject?,
        regularPrice: Double,
        periods: UsTradingPeriods,
        lastBarTimestampSec: Long? = null,
        lastBarPrice: Double? = null,
        lastPostBarPrice: Double? = null,
        nowEpochSec: Long = currentEpochSeconds()
    ): ResolvedUsExtendedQuote? {
        if (regularPrice <= 0.0) return null

        val regStart = periods.regStart
        val regEnd = periods.regEnd
        val preStart = periods.preStart
        val preEnd = periods.preEnd
        val postStart = periods.postStart
        val postEnd = periods.postEnd

        // During live Regular US session, regularMarketPrice is already live; no extended-hours badge needed
        if (regStart != null && regEnd != null && nowEpochSec in regStart until regEnd) {
            return null
        }

        val preMarketPrice = metaObj?.get("preMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val postMarketPrice = metaObj?.get("postMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val overnightMarketPrice = metaObj?.get("overnightMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val fulldayPrice = metaObj?.get("fulldayPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }

        val preTime = metaObj?.get("preMarketTime")?.jsonPrimitive?.longOrNull
        val postTime = metaObj?.get("postMarketTime")?.jsonPrimitive?.longOrNull
        val overnightTime = metaObj?.get("overnightMarketTime")?.jsonPrimitive?.longOrNull
        val fulldayTime = metaObj?.get("fulldayTime")?.jsonPrimitive?.longOrNull

        val inPre = preStart != null && preEnd != null && nowEpochSec in preStart until preEnd
        val inPost = postStart != null && postEnd != null && nowEpochSec in postStart until postEnd

        val session: UsExtendedSession
        val price: Double?
        val timeSec: Long?

        when {
            inPre -> {
                session = UsExtendedSession.PRE_MARKET
                val preBarPrice = if (lastBarTimestampSec != null && lastBarTimestampSec in preStart until preEnd) {
                    lastBarPrice?.takeIf { it > 0.0 }
                } else {
                    null
                }
                price = preMarketPrice ?: fulldayPrice ?: preBarPrice
                timeSec = preTime ?: fulldayTime ?: lastBarTimestampSec?.takeIf { it in preStart until preEnd }
            }
            inPost -> {
                session = UsExtendedSession.POST_MARKET
                val postBarPrice = if (lastBarTimestampSec != null && lastBarTimestampSec >= postStart) {
                    lastBarPrice?.takeIf { it > 0.0 }
                } else {
                    null
                }
                price = postMarketPrice ?: fulldayPrice ?: postBarPrice
                timeSec = postTime ?: fulldayTime ?: lastBarTimestampSec?.takeIf { it >= postStart }
            }
            else -> {
                val candidatePrice = overnightMarketPrice
                    ?: fulldayPrice
                    ?: postMarketPrice
                    ?: preMarketPrice
                    ?: lastPostBarPrice?.takeIf { it > 0.0 }
                val movedAfterPost = candidatePrice != null &&
                    lastPostBarPrice != null &&
                    abs(candidatePrice - lastPostBarPrice) > 0.005
                val isOvernight = overnightMarketPrice != null ||
                    movedAfterPost ||
                    (fulldayPrice != null && isUsOvernightWindow(nowEpochSec, periods.tzOffsetSec))

                session = if (isOvernight) UsExtendedSession.OVERNIGHT else UsExtendedSession.POST_MARKET
                price = candidatePrice
                timeSec = when (session) {
                    UsExtendedSession.OVERNIGHT -> overnightTime ?: fulldayTime
                    UsExtendedSession.POST_MARKET -> postTime ?: fulldayTime ?: lastBarTimestampSec?.takeIf { regEnd != null && it >= regEnd }
                    UsExtendedSession.PRE_MARKET -> preTime
                }
            }
        }

        if (price == null || price <= 0.0) return null
        val diff = price - regularPrice
        val hasDistinctPrice = abs(diff) > 0.0001
        val hasActivePrePostBar = (inPre && lastBarTimestampSec != null && lastBarTimestampSec >= preStart) ||
            (inPost && lastBarTimestampSec != null && lastBarTimestampSec >= postStart)
        if (!hasDistinctPrice && !hasActivePrePostBar) return null

        val pct = (diff / regularPrice) * 100.0
        val timeLabel = timeSec?.takeIf { it > 0L }?.let { formatEpochSecToHHmm(it, periods.tzOffsetSec) }
        return ResolvedUsExtendedQuote(
            session = session,
            price = price,
            change = diff,
            percentChange = pct,
            timeLabel = timeLabel
        )
    }

    internal fun isUsEquityForOvernight(symbol: String): Boolean {
        val norm = symbol.uppercase().trim()
        if (norm.isBlank()) return false
        if (norm.endsWith(".TW") || norm.endsWith(".TWO")) return false
        if (norm.startsWith("^") || norm.contains("=") || norm.endsWith("-USD")) return false
        return true
    }

    internal data class RobinhoodBar(
        val timestampSec: Long,
        val open: Double,
        val high: Double,
        val low: Double,
        val close: Double,
        val volume: Double,
        val session: IntradaySession,
        val interpolated: Boolean
    )

    internal data class ParsedRobinhood24x5(
        val openTimeSec: Long? = null,
        val bars: List<RobinhoodBar> = emptyList()
    )

    internal fun parseIsoUtcToEpochSec(iso: String): Long? {
        val s = iso.trim()
        // Expected: YYYY-MM-DDTHH:MM:SSZ (or with optional fractional seconds)
        if (s.length < 19 || s[4] != '-' || s[7] != '-' || (s[10] != 'T' && s[10] != ' ')) return null
        val year = s.substring(0, 4).toIntOrNull() ?: return null
        val month = s.substring(5, 7).toIntOrNull() ?: return null
        val day = s.substring(8, 10).toIntOrNull() ?: return null
        val hour = s.substring(11, 13).toIntOrNull() ?: return null
        val minute = s.substring(14, 16).toIntOrNull() ?: return null
        val second = s.substring(17, 19).toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null

        val y = year - if (month <= 2) 1 else 0
        val era = if (y >= 0) y / 400 else (y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val days = era * 146097L + doe - 719468L
        return days * 86400L + hour * 3600L + minute * 60L + second
    }

    internal fun parseRobinhood24x5Historicals(jsonStr: String): ParsedRobinhood24x5 {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return ParsedRobinhood24x5()
        val openTimeSec = root["open_time"]?.jsonPrimitive?.contentOrNull?.let { parseIsoUtcToEpochSec(it) }
        val arr = root["historicals"]?.jsonArray ?: return ParsedRobinhood24x5(openTimeSec = openTimeSec)
        val bars = ArrayList<RobinhoodBar>(arr.size)
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val ts = obj["begins_at"]?.jsonPrimitive?.contentOrNull?.let { parseIsoUtcToEpochSec(it) } ?: continue
            val close = obj["close_price"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: continue
            val open = obj["open_price"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: close
            val high = obj["high_price"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: maxOf(open, close)
            val low = obj["low_price"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: minOf(open, close)
            val vol = obj["volume"]?.jsonPrimitive?.doubleOrNull?.coerceAtLeast(0.0) ?: 0.0
            val interpolated = obj["interpolated"]?.jsonPrimitive?.booleanOrNull ?: false
            val session = when (obj["session"]?.jsonPrimitive?.contentOrNull?.lowercase()) {
                "overnight" -> IntradaySession.OVERNIGHT
                "pre" -> IntradaySession.PRE_MARKET
                "post" -> IntradaySession.POST_MARKET
                else -> IntradaySession.REGULAR
            }
            bars.add(
                RobinhoodBar(
                    timestampSec = ts,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol,
                    session = session,
                    interpolated = interpolated
                )
            )
        }
        bars.sortBy { it.timestampSec }
        return ParsedRobinhood24x5(openTimeSec = openTimeSec, bars = bars)
    }

    /**
     * Extracts the relevant US Overnight (20:00-04:00 ET) 5m bars from Robinhood's rolling 24h series:
     * 1. During active overnight (after Yahoo's 20:00 post-market close): returns tonight's bars >= postEnd.
     * 2. During Pre/Regular/Post (04:00-20:00 ET): returns the immediately preceding overnight bars [preStart - 8h, preStart).
     * Requires at least one real (non-interpolated or volume > 0) overnight bar so non-24h stocks stay clean.
     */
    internal fun extractRelevantUsOvernightBars(
        rh: ParsedRobinhood24x5,
        yahooPeriods: UsTradingPeriods?,
        lastYahooTs: Long?,
        firstYahooTs: Long?
    ): List<RobinhoodBar> {
        if (rh.bars.isEmpty()) return emptyList()
        val overnightOnly = rh.bars.filter { it.session == IntradaySession.OVERNIGHT }
        if (overnightOnly.isEmpty()) return emptyList()

        val postEnd = yahooPeriods?.postEnd ?: lastYahooTs?.let { it + 60L }
        if (postEnd != null) {
            val afterPost = overnightOnly.filter { it.timestampSec >= postEnd }
            if (afterPost.any { !it.interpolated || it.volume > 0.0 }) {
                return afterPost
            }
        }

        val preStart = yahooPeriods?.preStart ?: firstYahooTs
        if (preStart != null) {
            val beforePre = overnightOnly.filter { it.timestampSec in (preStart - 8 * 3600L) until preStart }
            if (beforePre.any { !it.interpolated || it.volume > 0.0 }) {
                return beforePre
            }
        }

        return emptyList()
    }

    internal data class ResolvedUsCardSparkline(
        val timestamps: List<Long>,
        val closes: List<Double>,
        val volumes: List<Float>,
        val overnightStartTs: Long? = null,
        val overnightEndTs: Long? = null,
        val sessionStartTs: Long? = null,
        val sessionEndTs: Long? = null
    )

    /**
     * Resolves the US Home-card sparkline series so that once Regular trading opens ([UsTradingPeriods.regStart]),
     * the mini-chart resets and draws left-to-right from market open across the regular session (matching TW stocks).
     * Before regular open (pre-market), it keeps overnight + pre-market; after post-market close when new overnight
     * bars arrive, it appends the active overnight segment.
     */
    internal fun resolveUsCardSparklineSeries(
        intradayTimestamps: List<Long>,
        intradayCloses: List<Double>,
        intradayVolumes: List<Float>,
        usOvernightBars: List<RobinhoodBar>,
        usPeriods: UsTradingPeriods?,
        regularMarketPrice: Double? = null,
        regularMarketTime: Long? = null,
        nowEpochSec: Long = currentEpochSeconds()
    ): ResolvedUsCardSparkline {
        val regStart = usPeriods?.regStart
        val regEnd = usPeriods?.regEnd
        val preStart = usPeriods?.preStart

        val ovTs = usOvernightBars.map { it.timestampSec }
        val ovCloses = usOvernightBars.map { it.close }
        val ovVols = usOvernightBars.map { it.volume.toFloat() }
        val ovStartTs = usOvernightBars.firstOrNull()?.timestampSec
        val ovEndTs = usOvernightBars.lastOrNull()?.timestampSec

        fun preAndOvernightSeries(): ResolvedUsCardSparkline {
            if (usOvernightBars.isNotEmpty() && intradayTimestamps.isNotEmpty()) {
                val isAfterYahoo = usOvernightBars.first().timestampSec >= intradayTimestamps.last()
                return if (isAfterYahoo) {
                    ResolvedUsCardSparkline(
                        timestamps = intradayTimestamps + ovTs,
                        closes = intradayCloses + ovCloses,
                        volumes = intradayVolumes + ovVols,
                        overnightStartTs = ovStartTs,
                        overnightEndTs = ovEndTs
                    )
                } else {
                    val startAnchor = minOf(ovTs.first(), preStart ?: ovTs.first())
                    ResolvedUsCardSparkline(
                        timestamps = ovTs + intradayTimestamps,
                        closes = ovCloses + intradayCloses,
                        volumes = ovVols + intradayVolumes,
                        overnightStartTs = ovStartTs,
                        overnightEndTs = ovEndTs,
                        sessionStartTs = startAnchor,
                        sessionEndTs = regStart
                    )
                }
            }
            if (intradayTimestamps.isEmpty() && usOvernightBars.isNotEmpty()) {
                return ResolvedUsCardSparkline(
                    timestamps = ovTs,
                    closes = ovCloses,
                    volumes = ovVols,
                    overnightStartTs = ovStartTs,
                    overnightEndTs = ovEndTs,
                    sessionStartTs = ovTs.first(),
                    sessionEndTs = regStart
                )
            }
            return ResolvedUsCardSparkline(
                timestamps = intradayTimestamps,
                closes = intradayCloses,
                volumes = intradayVolumes,
                sessionStartTs = preStart?.takeIf { regStart != null && nowEpochSec < regStart },
                sessionEndTs = regStart?.takeIf { nowEpochSec < it }
            )
        }

        if (regStart == null || regEnd == null || regEnd <= regStart) {
            return preAndOvernightSeries()
        }

        val regularOnwardIndices = intradayTimestamps.indices.filter { intradayTimestamps[it] >= regStart }

        // 1. Live Regular session: draw fresh from market open [regStart, regEnd]
        if (nowEpochSec in regStart until regEnd) {
            if (regularOnwardIndices.isNotEmpty()) {
                return ResolvedUsCardSparkline(
                    timestamps = regularOnwardIndices.map { intradayTimestamps[it] },
                    closes = regularOnwardIndices.map { intradayCloses[it] },
                    volumes = regularOnwardIndices.map { intradayVolumes[it] },
                    sessionStartTs = regStart,
                    sessionEndTs = regEnd
                )
            }
            if (regularMarketTime != null && regularMarketTime >= regStart &&
                regularMarketPrice != null && regularMarketPrice.isFinite() && regularMarketPrice > 0.0
            ) {
                return ResolvedUsCardSparkline(
                    timestamps = listOf(regularMarketTime),
                    closes = listOf(regularMarketPrice),
                    volumes = listOf(0f),
                    sessionStartTs = regStart,
                    sessionEndTs = regEnd
                )
            }
            return preAndOvernightSeries()
        }

        // 2. After Regular close (Post-market, Closed/Weekend, or Active Overnight after Post-market)
        if (nowEpochSec >= regEnd) {
            val regTs = regularOnwardIndices.map { intradayTimestamps[it] }
            val regCloses = regularOnwardIndices.map { intradayCloses[it] }
            val regVols = regularOnwardIndices.map { intradayVolumes[it] }

            val hasActiveOvernightAfterDay = usOvernightBars.isNotEmpty() &&
                intradayTimestamps.isNotEmpty() &&
                usOvernightBars.first().timestampSec >= intradayTimestamps.last()

            if (hasActiveOvernightAfterDay) {
                return if (regTs.isNotEmpty()) {
                    ResolvedUsCardSparkline(
                        timestamps = regTs + ovTs,
                        closes = regCloses + ovCloses,
                        volumes = regVols + ovVols,
                        overnightStartTs = ovStartTs,
                        overnightEndTs = ovEndTs,
                        sessionStartTs = regStart,
                        sessionEndTs = ovTs.last()
                    )
                } else {
                    ResolvedUsCardSparkline(
                        timestamps = intradayTimestamps + ovTs,
                        closes = intradayCloses + ovCloses,
                        volumes = intradayVolumes + ovVols,
                        overnightStartTs = ovStartTs,
                        overnightEndTs = ovEndTs
                    )
                }
            }

            if (regTs.isNotEmpty()) {
                return ResolvedUsCardSparkline(
                    timestamps = regTs,
                    closes = regCloses,
                    volumes = regVols,
                    sessionStartTs = regStart,
                    sessionEndTs = maxOf(regEnd, regTs.last())
                )
            }
        }

        // 3. Before Regular open (Pre-market / Overnight): show overnight + pre-market
        return preAndOvernightSeries()
    }

    /**
     * Resolves yesterday's official closing price for daily change & sparkline baseline.
     * Prefers TWSE MIS official previous close (TW) and Yahoo 1d meta `previousClose` / `chartPreviousClose`
     * over `filteredHistoryCloses[size - 2]`, because Yahoo's `1d` daily history array can omit/null out
     * the previous trading day's bar (or not yet include today's bar), which would shift `size - 2` back by a day.
     */
    internal fun resolveQuotePreviousClose(
        realtimeTwPrevClose: Double?,
        metaPreviousClose: Double?,
        metaChartPreviousClose: Double?,
        filteredHistoryCloses: List<Double>,
        regularPrice: Double
    ): Double {
        return realtimeTwPrevClose?.takeIf { it.isFinite() && it > 0.0 }
            ?: metaPreviousClose?.takeIf { it.isFinite() && it > 0.0 }
            ?: metaChartPreviousClose?.takeIf { it.isFinite() && it > 0.0 }
            ?: (if (filteredHistoryCloses.size >= 2) filteredHistoryCloses[filteredHistoryCloses.size - 2].takeIf { it.isFinite() && it > 0.0 } else null)
            ?: regularPrice
    }

    internal fun mergeUsOvernightIntoParsedChart(
        base: ParsedIntradayChart,
        rh: ParsedRobinhood24x5,
        nowEpochSec: Long = currentEpochSeconds()
    ): Pair<ParsedIntradayChart, List<RobinhoodBar>> {
        val ovBars = extractRelevantUsOvernightBars(
            rh = rh,
            yahooPeriods = base.usPeriods,
            lastYahooTs = base.timestamps.lastOrNull(),
            firstYahooTs = base.timestamps.firstOrNull()
        )
        if (ovBars.isEmpty()) return Pair(base, emptyList())

        val ovTs = ovBars.map { it.timestampSec }
        val ovPrices = ovBars.map { it.close }
        val ovTypical = ovBars.map { (it.open + it.high + it.low + it.close) / 4.0 }
        val ovVols = ovBars.map { it.volume }
        val ovSessions = List(ovBars.size) { IntradaySession.OVERNIGHT }

        val isAfterBase = base.timestamps.isEmpty() || ovBars.first().timestampSec >= base.timestamps.last()
        val mergedTs = ArrayList<Long>(base.timestamps.size + ovTs.size + 1)
        val mergedPrices = ArrayList<Double>(base.prices.size + ovPrices.size + 1)
        val mergedTypical = ArrayList<Double>(base.typicalPrices.size + ovTypical.size + 1)
        val mergedVols = ArrayList<Double>(base.volumes.size + ovVols.size + 1)
        val mergedSessions = ArrayList<IntradaySession>(base.sessions.size + ovSessions.size + 1)

        if (isAfterBase) {
            mergedTs.addAll(base.timestamps)
            mergedPrices.addAll(base.prices)
            mergedTypical.addAll(base.typicalPrices)
            mergedVols.addAll(base.volumes)
            mergedSessions.addAll(base.sessions)

            mergedTs.addAll(ovTs)
            mergedPrices.addAll(ovPrices)
            mergedTypical.addAll(ovTypical)
            mergedVols.addAll(ovVols)
            mergedSessions.addAll(ovSessions)

            // Sync right-edge overnight tip with live Yahoo fulldayPrice when fresher than the latest 5m bar
            val liveOv = base.extendedQuote
            if (liveOv?.session == UsExtendedSession.OVERNIGHT && liveOv.price > 0.0 && mergedTs.isNotEmpty()) {
                val lastOvTs = mergedTs.last()
                val lastOvPrice = mergedPrices.last()
                if (nowEpochSec >= lastOvTs + 60L && nowEpochSec <= lastOvTs + 15 * 60L) {
                    mergedTs.add(nowEpochSec)
                    mergedPrices.add(liveOv.price)
                    mergedTypical.add(liveOv.price)
                    mergedVols.add(0.0)
                    mergedSessions.add(IntradaySession.OVERNIGHT)
                } else if (abs(lastOvPrice - liveOv.price) > 0.0001) {
                    mergedPrices[mergedPrices.lastIndex] = liveOv.price
                }
            }
        } else {
            mergedTs.addAll(ovTs)
            mergedPrices.addAll(ovPrices)
            mergedTypical.addAll(ovTypical)
            mergedVols.addAll(ovVols)
            mergedSessions.addAll(ovSessions)

            mergedTs.addAll(base.timestamps)
            mergedPrices.addAll(base.prices)
            mergedTypical.addAll(base.typicalPrices)
            mergedVols.addAll(base.volumes)
            mergedSessions.addAll(base.sessions)
        }

        val effectiveExt = base.extendedQuote ?: run {
            val regClose = base.regularClosePrice
            val lastOv = ovBars.lastOrNull()
            if (isAfterBase && regClose != null && regClose > 0.0 && lastOv != null && abs(lastOv.close - regClose) > 0.0001) {
                val diff = lastOv.close - regClose
                ResolvedUsExtendedQuote(
                    session = UsExtendedSession.OVERNIGHT,
                    price = lastOv.close,
                    change = diff,
                    percentChange = (diff / regClose) * 100.0,
                    timeLabel = formatEpochSecToHHmm(lastOv.timestampSec, base.tzOffsetSec)
                )
            } else {
                null
            }
        }

        val mergedChart = base.copy(
            timestamps = mergedTs,
            prices = mergedPrices,
            typicalPrices = mergedTypical,
            volumes = mergedVols,
            sessions = mergedSessions,
            extendedQuote = effectiveExt
        )
        return Pair(mergedChart, ovBars)
    }

    internal data class ParsedIntradayChart(
        val referencePrice: Double? = null,
        val regularClosePrice: Double? = null,
        val openPrice: Double? = null,
        val dayHigh: Double? = null,
        val dayLow: Double? = null,
        val totalVolume: Long? = null,
        val tzOffsetSec: Long = 28800L,
        val usPeriods: UsTradingPeriods? = null,
        val timestamps: List<Long> = emptyList(),
        val prices: List<Double> = emptyList(),
        val typicalPrices: List<Double> = emptyList(),
        val volumes: List<Double> = emptyList(),
        val sessions: List<IntradaySession> = emptyList(),
        val recentTrades: List<TradeTick> = emptyList(),
        val extendedQuote: ResolvedUsExtendedQuote? = null
    )

    internal fun parseIntradayChart(
        jsonStr: String,
        isTwMarket: Boolean,
        tradesLimit: Int = 10,
        nowEpochSec: Long = currentEpochSeconds()
    ): ParsedIntradayChart {
        val twChart = parseTwRealtimeChartPayload(jsonStr)
        val volumeAlreadyInLots = twChart != null
        val result = twChart ?: run {
            val root = safeParseJson(jsonStr)?.jsonObject ?: return ParsedIntradayChart()
            root["chart"]?.jsonObject?.get("result")?.jsonArray?.firstOrNull()?.jsonObject
                ?: return ParsedIntradayChart()
        }
        val metaObj = result["meta"]?.jsonObject
        val referencePrice = metaObj?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
            ?: metaObj?.get("previousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val regularMarketPrice = metaObj?.get("regularMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val usPeriods = if (!isTwMarket) parseUsTradingPeriods(metaObj) else null
        val tzOffsetSec = if (isTwMarket) {
            28800L
        } else {
            usPeriods?.tzOffsetSec ?: -18000L
        }
        val metaDayHigh = metaObj?.get("regularMarketDayHigh")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val metaDayLow = metaObj?.get("regularMarketDayLow")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val metaVolRaw = metaObj?.get("regularMarketVolume")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }

        val timestampsArr = result["timestamp"]?.jsonArray ?: emptyList()
        val quoteArr = result["indicators"]?.jsonObject?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
        val openArr = quoteArr?.get("open")?.jsonArray ?: emptyList()
        val highArr = quoteArr?.get("high")?.jsonArray ?: emptyList()
        val lowArr = quoteArr?.get("low")?.jsonArray ?: emptyList()
        val closeArr = quoteArr?.get("close")?.jsonArray ?: emptyList()
        val volumeArr = quoteArr?.get("volume")?.jsonArray ?: emptyList()

        val count = minOf(timestampsArr.size, closeArr.size)
        val tsList = ArrayList<Long>(count)
        val priceList = ArrayList<Double>(count)
        val typicalList = ArrayList<Double>(count)
        val volList = ArrayList<Double>(count)
        val sessionList = ArrayList<IntradaySession>(count)

        var firstAnyOpen: Double? = null
        var firstRegularOpen: Double? = null
        var seriesHigh: Double? = null
        var seriesLow: Double? = null
        var lastPostPrice: Double? = null

        val regStart = usPeriods?.regStart
        val regEnd = usPeriods?.regEnd

        for (i in 0 until count) {
            val ts = timestampsArr[i].jsonPrimitive.longOrNull ?: continue
            val close = closeArr[i].jsonPrimitive.doubleOrNull ?: continue
            if (close <= 0.0) continue

            val session = if (isTwMarket || regStart == null || regEnd == null) {
                IntradaySession.REGULAR
            } else {
                when {
                    ts < regStart -> IntradaySession.PRE_MARKET
                    ts >= regEnd -> IntradaySession.POST_MARKET
                    else -> IntradaySession.REGULAR
                }
            }

            val barOpen = openArr.getOrNull(i)?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
            if (firstAnyOpen == null) firstAnyOpen = barOpen ?: close
            if (firstRegularOpen == null && session == IntradaySession.REGULAR) {
                firstRegularOpen = barOpen ?: close
            }
            if (session == IntradaySession.POST_MARKET) {
                lastPostPrice = close
            }

            val barHigh = highArr.getOrNull(i)?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 } ?: close
            val barLow = lowArr.getOrNull(i)?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 } ?: close
            val effectiveOpen = barOpen ?: close
            val typical = (effectiveOpen + barHigh + barLow + close) / 4.0
            seriesHigh = if (seriesHigh == null) maxOf(barHigh, close) else maxOf(seriesHigh, barHigh, close)
            seriesLow = if (seriesLow == null) minOf(barLow, close) else minOf(seriesLow, barLow, close)

            val rawVol = volumeArr.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: 0.0
            val normalizedVol = if (isTwMarket) {
                if (volumeAlreadyInLots) {
                    round(rawVol).coerceAtLeast(0.0)
                } else {
                    when {
                        rawVol >= 1000.0 -> round(rawVol / 1000.0)
                        rawVol > 0.0 -> (round(rawVol / 100.0) / 10.0).coerceAtLeast(0.1)
                        else -> 0.0
                    }
                }
            } else {
                round(rawVol).coerceAtLeast(0.0)
            }

            tsList.add(ts)
            priceList.add(close)
            typicalList.add(typical)
            volList.add(normalizedVol)
            sessionList.add(session)
        }

        val (_, recentTrades) = parseYahooIntradayTrades(jsonStr, isTwMarket = isTwMarket, limit = tradesLimit)

        val totalVolume = if (metaVolRaw != null) {
            if (isTwMarket) {
                if (volumeAlreadyInLots) metaVolRaw.roundToLong() else (metaVolRaw / 1000.0).roundToLong()
            } else {
                metaVolRaw.roundToLong()
            }
        } else {
            volList.sum().roundToLong().takeIf { it > 0L }
        }

        val extendedQuote = if (!isTwMarket && usPeriods != null && regularMarketPrice != null) {
            resolveUsExtendedQuote(
                metaObj = metaObj,
                regularPrice = regularMarketPrice,
                periods = usPeriods,
                lastBarTimestampSec = tsList.lastOrNull(),
                lastBarPrice = priceList.lastOrNull(),
                lastPostBarPrice = lastPostPrice,
                nowEpochSec = nowEpochSec
            )
        } else {
            null
        }

        return ParsedIntradayChart(
            referencePrice = referencePrice,
            regularClosePrice = regularMarketPrice,
            openPrice = firstRegularOpen ?: firstAnyOpen,
            dayHigh = metaDayHigh ?: seriesHigh,
            dayLow = metaDayLow ?: seriesLow,
            totalVolume = totalVolume,
            tzOffsetSec = tzOffsetSec,
            usPeriods = usPeriods,
            timestamps = tsList,
            prices = priceList,
            typicalPrices = typicalList,
            volumes = volList,
            sessions = sessionList,
            recentTrades = recentTrades,
            extendedQuote = extendedQuote
        )
    }

    internal fun computeAmplitudePercent(dayHigh: Double?, dayLow: Double?, referencePrice: Double?): Double? {
        if (dayHigh == null || dayLow == null || referencePrice == null) return null
        if (dayHigh <= 0.0 || dayLow <= 0.0 || referencePrice <= 0.0 || dayHigh < dayLow) return null
        return ((dayHigh - dayLow) / referencePrice) * 100.0
    }

    fun getStockDetailFlow(
        symbol: String,
        isTwMarket: Boolean,
        manualRefreshSignals: ReceiveChannel<CompletableDeferred<Unit>>? = null
    ): Flow<StockDetail> = flow {
        val isTw = isTwMarket || symbol.uppercase().endsWith(".TW") || symbol.uppercase().endsWith(".TWO")
        emit(StockDetail(symbol = symbol, isTwMarket = isTw, isLoading = true))

        val liveTwTicks = mutableListOf<TradeTick>()
        var lastLiveTickSignature: String? = null
        var cachedYahooTrades: List<TradeTick> = emptyList()
        var cachedPriceVolumes: List<PriceVolumeLevel> = emptyList()
        var cachedTwExtra: TwQuoteExtra? = null
        var cachedIntradayChart = ParsedIntradayChart()
        var cachedReferencePrice: Double? = null
        var overnightTrackHigh: Double? = null
        var overnightTrackLow: Double? = null
        var overnightTrackCount = 0
        var lastTrackedOvernightPrice: Double? = null
        var activeRefreshAck: CompletableDeferred<Unit>? = null

        while (true) {
            try {
                if (isTw) {
                    var orderBook: TwOrderBook? = null
                    var lastUpdated = ""
                    var misOpen: Double? = null
                    var misHigh: Double? = null
                    var misLow: Double? = null
                    var misLimitUp: Double? = null
                    var misLimitDown: Double? = null
                    var misTotalVolLots: Long? = null
                    var misTradePrice: Double? = null
                    var misTimestampSec: Long? = null
                    var misHasRealTrade = false

                    // 1. Fetch live TWSE/TPEX MIS (5-level order book + latest trade tick + live OHLC/limits/volume)
                    val misItem = try {
                        fetchTwMisItem(symbol)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }

                    if (misItem != null) {
                        orderBook = parseTwOrderBook(
                            aStr = misItem["a"]?.jsonPrimitive?.contentOrNull,
                            fStr = misItem["f"]?.jsonPrimitive?.contentOrNull,
                            bStr = misItem["b"]?.jsonPrimitive?.contentOrNull,
                            gStr = misItem["g"]?.jsonPrimitive?.contentOrNull
                        )
                        misItem["y"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }?.let { cachedReferencePrice = it }
                        misOpen = misItem["o"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                        misHigh = misItem["h"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                        misLow = misItem["l"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                        misLimitUp = misItem["u"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                        misLimitDown = misItem["w"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                        misTotalVolLots = misItem["v"]?.jsonPrimitive?.contentOrNull?.replace(",", "")
                            ?.toDoubleOrNull()?.roundToLong()?.takeIf { it >= 0L }

                        val misTlong = misItem["tlong"]?.jsonPrimitive?.longOrNull
                        misTimestampSec = misTlong?.let { it / 1000L }

                        val misTime = formatTwMisTime(
                            misItem["t"]?.jsonPrimitive?.contentOrNull,
                            misTlong
                        )
                        if (misTime.isNotBlank()) {
                            lastUpdated = misTime
                        }

                        val tradePrice = misItem["z"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                        misTradePrice = tradePrice
                        val tradeLots = misItem["tv"]?.jsonPrimitive?.longOrNull
                            ?: misItem["s"]?.jsonPrimitive?.longOrNull
                        val totalDailyVol = misItem["v"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        misHasRealTrade = tradePrice != null && ((misTotalVolLots ?: 0L) > 0L || (tradeLots ?: 0L) > 0L)

                        if (tradePrice != null && tradeLots != null && tradeLots > 0L && misTime.isNotBlank()) {
                            val signature = "$misTime|$tradePrice|$tradeLots|$totalDailyVol"
                            if (signature != lastLiveTickSignature) {
                                lastLiveTickSignature = signature
                                liveTwTicks.add(
                                    0,
                                    TradeTick(
                                        time = misTime,
                                        price = tradePrice,
                                        volume = tradeLots.toDouble(),
                                        isLots = true
                                    )
                                )
                                if (liveTwTicks.size > 10) {
                                    liveTwTicks.removeAt(liveTwTicks.lastIndex)
                                }
                            }
                        }
                    }

                    // 2. Refresh real-time 1m intraday chart + trades every 20s poll
                    try {
                        val twChartStr = try {
                            api.getTwRealtimeChart(symbol)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                        val parsedTw = if (twChartStr != null) {
                            parseIntradayChart(twChartStr, isTwMarket = true, tradesLimit = 10)
                        } else {
                            ParsedIntradayChart()
                        }
                        val parsedChart = if (parsedTw.timestamps.isNotEmpty() || parsedTw.recentTrades.isNotEmpty()) {
                            parsedTw
                        } else {
                            val intradayStr = api.getChart(symbol, range = "1d", interval = "1m")
                            parseIntradayChart(intradayStr, isTwMarket = true, tradesLimit = 10)
                        }
                        if (cachedReferencePrice == null && parsedChart.referencePrice != null) {
                            cachedReferencePrice = parsedChart.referencePrice
                        }
                        if (parsedChart.recentTrades.isNotEmpty()) {
                            cachedYahooTrades = parsedChart.recentTrades
                        }
                        if (parsedChart.timestamps.isNotEmpty()) {
                            cachedIntradayChart = parsedChart
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Keep existing cached chart/trades if transient error occurs
                    }

                    // 3. Refresh TW detailed quote fields (內外盤、均價、漲跌停、開盤、總量) every 20s poll
                    try {
                        val extraStr = api.getTwStockQuoteDetails(symbol)
                        val parsedExtra = parseTwStockQuoteDetails(extraStr)
                        if (parsedExtra != null) {
                            cachedTwExtra = parsedExtra
                            if (cachedReferencePrice == null && parsedExtra.previousClose != null) {
                                cachedReferencePrice = parsedExtra.previousClose
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Keep existing cached quote extra if transient error occurs
                    }

                    // 4. Refresh TW intraday price-volume distribution (分價量表) every 20s poll (not applicable for market indices)
                    if (!isMarketIndexSymbol(symbol)) {
                        try {
                            val pvStr = api.getTwPriceVolumes(symbol)
                            val parsedPv = parseTwPriceVolumes(pvStr)
                            if (parsedPv.isNotEmpty()) {
                                cachedPriceVolumes = parsedPv
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            // Keep existing cached price-volume table if transient error occurs
                        }
                    }

                    val mergedTrades = mergeTwTrades(liveTwTicks, cachedYahooTrades, limit = 10)
                    if (lastUpdated.isBlank()) {
                        lastUpdated = mergedTrades.firstOrNull()?.time.orEmpty()
                    }

                    // Resolve intraday series against live TWSE MIS so 09:00 open switches immediately to today's live session
                    val (resolvedTs, resolvedPrices, resolvedVolsFloat) = resolveTwIntradaySeries(
                        intradayTimestamps = cachedIntradayChart.timestamps,
                        intradayCloses = cachedIntradayChart.prices,
                        intradayVolumes = cachedIntradayChart.volumes.map { it.toFloat() },
                        realtimeTimestampSec = misTimestampSec,
                        realtimePrice = misTradePrice,
                        realtimeOpen = misOpen,
                        realtimeVolumeLots = misTotalVolLots?.toFloat(),
                        hasRealTrade = misHasRealTrade
                    )
                    val useCachedTypical = resolvedTs.size == cachedIntradayChart.typicalPrices.size
                    val baseIntradayPoints = buildIntradayPointsWithVwap(
                        timestamps = resolvedTs,
                        prices = resolvedPrices,
                        volumes = resolvedVolsFloat.map { it.toDouble() },
                        tzOffsetSec = 28800L,
                        typicalPrices = if (useCachedTypical) cachedIntradayChart.typicalPrices else emptyList(),
                        officialAvgPrice = cachedTwExtra?.avgPrice
                    )

                    // Reconcile the freshest actual TW trade across MIS real trade (z), recentTrades (交易明細), and chart tail
                    val misRealTime = if (misHasRealTrade && misTradePrice != null) {
                        lastUpdated.takeIf { it.isNotBlank() }
                            ?: misTimestampSec?.let { formatEpochSecToHHmm(it, 28800L) }
                    } else null
                    val latestMergedTick = mergedTrades.firstOrNull()?.takeIf { it.price.isFinite() && it.price > 0.0 }
                    val lastChartPoint = baseIntradayPoints.lastOrNull { it.price.isFinite() && it.price > 0.0 }

                    val candidates = buildList {
                        if (misHasRealTrade && misTradePrice != null && misTradePrice > 0.0) {
                            add(Pair(misTradePrice, misRealTime))
                        }
                        if (latestMergedTick != null) {
                            add(Pair(latestMergedTick.price, latestMergedTick.time.takeIf { it.isNotBlank() }))
                        }
                        if (lastChartPoint != null) {
                            add(Pair(lastChartPoint.price, lastChartPoint.timeLabel.takeIf { it.isNotBlank() }))
                        }
                    }
                    val bestTrade = candidates.maxWithOrNull(
                        compareBy<Pair<Double, String?>> { parseHHmmssToSeconds(it.second) ?: -1 }
                    )
                    val detailLatestPrice = bestTrade?.first ?: cachedIntradayChart.regularClosePrice
                    val detailLatestTime = bestTrade?.second

                    // Ensure intraday chart points always reflect the freshest trade shown in 交易明細
                    val intradayPoints = if (detailLatestPrice != null && baseIntradayPoints.isNotEmpty()) {
                        syncIntradayPointsWithLiveQuote(
                            points = baseIntradayPoints,
                            livePrice = detailLatestPrice,
                            officialAvgPrice = cachedTwExtra?.avgPrice,
                            liveTimeLabel = detailLatestTime,
                            isTwMarket = true
                        )
                    } else {
                        baseIntradayPoints
                    }

                    val effectiveOpen = misOpen
                        ?: cachedTwExtra?.openPrice
                        ?: cachedIntradayChart.openPrice
                        ?: intradayPoints.firstOrNull()?.price
                    val effectiveHigh = listOfNotNull(
                        misHigh,
                        cachedTwExtra?.dayHigh,
                        cachedIntradayChart.dayHigh,
                        misTradePrice,
                        detailLatestPrice
                    ).maxOrNull() ?: intradayPoints.maxOfOrNull { it.price }
                    val effectiveLow = listOfNotNull(
                        misLow,
                        cachedTwExtra?.dayLow,
                        cachedIntradayChart.dayLow,
                        misTradePrice,
                        detailLatestPrice
                    ).minOrNull() ?: intradayPoints.minOfOrNull { it.price }
                    val effectiveLimitUp = misLimitUp ?: cachedTwExtra?.limitUpPrice
                    val effectiveLimitDown = misLimitDown ?: cachedTwExtra?.limitDownPrice
                    val effectiveTotalVol = misTotalVolLots?.takeIf { it > 0L }
                        ?: cachedTwExtra?.totalVolumeLots
                        ?: cachedIntradayChart.totalVolume
                        ?: intradayPoints.sumOf { it.volume }.roundToLong().takeIf { it > 0L }
                    val effectiveAvgPrice = cachedTwExtra?.avgPrice ?: intradayPoints.lastOrNull()?.vwap
                    val effectiveAmplitude = computeAmplitudePercent(effectiveHigh, effectiveLow, cachedReferencePrice)

                    emit(
                        StockDetail(
                            symbol = symbol,
                            isTwMarket = true,
                            referencePrice = cachedReferencePrice,
                            openPrice = effectiveOpen,
                            dayHigh = effectiveHigh,
                            dayLow = effectiveLow,
                            limitUpPrice = effectiveLimitUp,
                            limitDownPrice = effectiveLimitDown,
                            totalVolume = effectiveTotalVol,
                            innerVolume = cachedTwExtra?.innerVolumeLots,
                            outerVolume = cachedTwExtra?.outerVolumeLots,
                            innerPercent = cachedTwExtra?.innerPercent,
                            outerPercent = cachedTwExtra?.outerPercent,
                            avgPrice = effectiveAvgPrice,
                            amplitudePercent = effectiveAmplitude,
                            intradayPoints = intradayPoints,
                            recentTrades = mergedTrades,
                            orderBook = orderBook,
                            priceVolumes = cachedPriceVolumes,
                            latestPrice = detailLatestPrice,
                            latestPriceTime = detailLatestTime,
                            lastUpdated = lastUpdated,
                            isLoading = false,
                            errorMessage = if (mergedTrades.isEmpty() && orderBook == null && cachedPriceVolumes.isEmpty()) "目前無法取得成交與五檔資料" else null
                        )
                    )
                } else {
                    val fetchRh = isUsEquityForOvernight(symbol)
                    val (intradayStr, rhJson) = coroutineScope {
                        val yDeferred = async { api.getChart(symbol, range = "1d", interval = "1m", includePrePost = true) }
                        val rhDeferred = if (fetchRh) {
                            async {
                                try {
                                    api.getRobinhood24x5Historicals(symbol)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    null
                                }
                            }
                        } else {
                            null
                        }
                        Pair(yDeferred.await(), rhDeferred?.await())
                    }
                    val baseParsed = parseIntradayChart(intradayStr, isTwMarket = false, tradesLimit = 10)
                    val (parsedChart, mergedOvernightBars) = if (!rhJson.isNullOrBlank()) {
                        mergeUsOvernightIntoParsedChart(
                            base = baseParsed,
                            rh = parseRobinhood24x5Historicals(rhJson)
                        )
                    } else {
                        Pair(baseParsed, emptyList())
                    }

                    if (parsedChart.referencePrice != null) {
                        cachedReferencePrice = parsedChart.referencePrice
                    }
                    if (parsedChart.recentTrades.isNotEmpty()) {
                        cachedYahooTrades = parsedChart.recentTrades
                    }
                    if (parsedChart.timestamps.isNotEmpty()) {
                        cachedIntradayChart = parsedChart
                    }

                    // Populate overnight high/low from full tonight's Robinhood overnight bars (if active overnight)
                    val postEndAnchor = parsedChart.usPeriods?.postEnd ?: baseParsed.timestamps.lastOrNull() ?: Long.MAX_VALUE
                    val tonightOvernightBars = mergedOvernightBars.filter { it.timestampSec >= postEndAnchor }
                    if (tonightOvernightBars.isNotEmpty()) {
                        val barsHigh = tonightOvernightBars.maxOf { it.high }
                        val barsLow = tonightOvernightBars.minOf { it.low }
                        overnightTrackHigh = overnightTrackHigh?.let { maxOf(it, barsHigh) } ?: barsHigh
                        overnightTrackLow = overnightTrackLow?.let { minOf(it, barsLow) } ?: barsLow
                        overnightTrackCount = maxOf(overnightTrackCount, tonightOvernightBars.size)
                    }

                    val ext = parsedChart.extendedQuote ?: cachedIntradayChart.extendedQuote
                    if (ext?.session == UsExtendedSession.OVERNIGHT && ext.price > 0.0) {
                        if (lastTrackedOvernightPrice == null || abs(ext.price - lastTrackedOvernightPrice!!) > 0.0001) {
                            lastTrackedOvernightPrice = ext.price
                            overnightTrackHigh = overnightTrackHigh?.let { maxOf(it, ext.price) } ?: ext.price
                            overnightTrackLow = overnightTrackLow?.let { minOf(it, ext.price) } ?: ext.price
                            overnightTrackCount++
                        }
                    }

                    val intradayPoints = buildIntradayPointsWithVwap(
                        timestamps = cachedIntradayChart.timestamps,
                        prices = cachedIntradayChart.prices,
                        volumes = cachedIntradayChart.volumes,
                        tzOffsetSec = cachedIntradayChart.tzOffsetSec,
                        typicalPrices = cachedIntradayChart.typicalPrices,
                        sessions = cachedIntradayChart.sessions
                    )
                    val effectiveHigh = cachedIntradayChart.dayHigh ?: intradayPoints.maxOfOrNull { it.price }
                    val effectiveLow = cachedIntradayChart.dayLow ?: intradayPoints.minOfOrNull { it.price }
                    val effectiveAvgPrice = intradayPoints.lastOrNull()?.vwap
                    val effectiveAmplitude = computeAmplitudePercent(effectiveHigh, effectiveLow, cachedReferencePrice)

                    val regularSessionEndMin = cachedIntradayChart.usPeriods?.let { periods ->
                        val regStart = periods.regStart
                        val regEnd = periods.regEnd
                        if (regStart != null && regEnd != null && regEnd > regStart) {
                            val localSec = regEnd + cachedIntradayChart.tzOffsetSec
                            val secOfDay = ((localSec % 86400L) + 86400L) % 86400L
                            val minOfDay = (secOfDay / 60L).toInt()
                            minOfDay.takeIf { it in (10 * 60)..(17 * 60) }
                        } else null
                    }

                    emit(
                        StockDetail(
                            symbol = symbol,
                            isTwMarket = false,
                            referencePrice = cachedReferencePrice,
                            openPrice = cachedIntradayChart.openPrice ?: intradayPoints.firstOrNull()?.price,
                            dayHigh = effectiveHigh,
                            dayLow = effectiveLow,
                            totalVolume = cachedIntradayChart.totalVolume,
                            avgPrice = effectiveAvgPrice,
                            amplitudePercent = effectiveAmplitude,
                            intradayPoints = intradayPoints,
                            recentTrades = cachedYahooTrades,
                            orderBook = null,
                            extendedSessionLabel = ext?.session?.label,
                            extendedPrice = ext?.price,
                            extendedChange = ext?.change,
                            extendedPercentChange = ext?.percentChange,
                            extendedTime = ext?.timeLabel,
                            regularClosePrice = cachedIntradayChart.regularClosePrice,
                            overnightTrackHigh = overnightTrackHigh,
                            overnightTrackLow = overnightTrackLow,
                            overnightTrackCount = overnightTrackCount,
                            regularSessionEndMin = regularSessionEndMin,
                            lastUpdated = cachedYahooTrades.firstOrNull()?.time.orEmpty(),
                            isLoading = false,
                            errorMessage = if (cachedYahooTrades.isEmpty()) "目前無法取得成交資料" else null
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                emit(
                    StockDetail(
                        symbol = symbol,
                        isTwMarket = isTw,
                        referencePrice = cachedReferencePrice,
                        recentTrades = if (isTw) mergeTwTrades(liveTwTicks, cachedYahooTrades, 10) else cachedYahooTrades,
                        orderBook = null,
                        lastUpdated = "",
                        isLoading = false,
                        errorMessage = if (cachedYahooTrades.isEmpty() && liveTwTicks.isEmpty()) "讀取詳細資料失敗，請稍後再試" else null
                    )
                )
            } finally {
                activeRefreshAck?.complete(Unit)
                activeRefreshAck = null
            }

            if (manualRefreshSignals != null) {
                activeRefreshAck = withTimeoutOrNull(QUOTE_POLL_INTERVAL_MS) {
                    manualRefreshSignals.receive()
                }
            } else {
                delay(QUOTE_POLL_INTERVAL_MS)
            }
        }
    }

    internal fun formatEpochSecToDate(epochSec: Long, tzOffsetSec: Long = 28800L): String {
        val shifted = epochSec + tzOffsetSec
        val z = (if (shifted >= 0) shifted / 86400L else (shifted - 86399L) / 86400L) + 719468L
        val era = (if (z >= 0) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + (if (mp < 10L) 3L else -9L)
        val year = y + (if (m <= 2L) 1L else 0L)
        fun pad2(v: Long): String = if (v < 10L) "0$v" else "$v"
        return "$year-${pad2(m)}-${pad2(d)}"
    }

    internal fun computeTechnicalPoints(
        timestamps: List<Long>,
        closes: List<Double>,
        volumes: List<Double>,
        isTwMarket: Boolean,
        tzOffsetSec: Long = if (isTwMarket) 28800L else -18000L,
        opens: List<Double> = emptyList(),
        highs: List<Double> = emptyList(),
        lows: List<Double> = emptyList()
    ): List<TechnicalPoint> {
        val n = minOf(timestamps.size, closes.size)
        if (n == 0) return emptyList()

        val ma5 = arrayOfNulls<Double>(n)
        val ma20 = arrayOfNulls<Double>(n)
        val rsi14 = arrayOfNulls<Double>(n)
        val k9 = arrayOfNulls<Double>(n)
        val d9 = arrayOfNulls<Double>(n)

        val safeOpens = DoubleArray(n)
        val safeHighs = DoubleArray(n)
        val safeLows = DoubleArray(n)
        for (i in 0 until n) {
            val c = closes[i]
            val o = opens.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: c
            val h = highs.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: c
            val l = lows.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: c
            safeOpens[i] = o
            safeHighs[i] = maxOf(h, o, c)
            safeLows[i] = minOf(l, o, c)
        }

        var sum5 = 0.0
        var sum20 = 0.0
        for (i in 0 until n) {
            val c = closes[i]
            sum5 += c
            if (i >= 5) sum5 -= closes[i - 5]
            if (i >= 4) ma5[i] = sum5 / 5.0

            sum20 += c
            if (i >= 20) sum20 -= closes[i - 20]
            if (i >= 19) ma20[i] = sum20 / 20.0
        }

        // Standard 14-day Wilder RSI
        val rsiPeriod = 14
        if (n > rsiPeriod) {
            var gainSum = 0.0
            var lossSum = 0.0
            for (i in 1..rsiPeriod) {
                val diff = closes[i] - closes[i - 1]
                if (diff > 0.0) gainSum += diff else lossSum -= diff
            }
            var avgGain = gainSum / rsiPeriod
            var avgLoss = lossSum / rsiPeriod
            rsi14[rsiPeriod] = when {
                avgLoss == 0.0 -> if (avgGain == 0.0) 50.0 else 100.0
                else -> 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
            }
            for (i in (rsiPeriod + 1) until n) {
                val diff = closes[i] - closes[i - 1]
                val gain = if (diff > 0.0) diff else 0.0
                val loss = if (diff < 0.0) -diff else 0.0
                avgGain = (avgGain * (rsiPeriod - 1) + gain) / rsiPeriod
                avgLoss = (avgLoss * (rsiPeriod - 1) + loss) / rsiPeriod
                rsi14[i] = when {
                    avgLoss == 0.0 -> if (avgGain == 0.0) 50.0 else 100.0
                    else -> 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
                }
            }
        }

        // Standard 9-day Stochastic KD (9, 3, 3): K = 2/3*prevK + 1/3*RSV, D = 2/3*prevD + 1/3*K
        val kdPeriod = 9
        if (n >= kdPeriod) {
            var prevK = 50.0
            var prevD = 50.0
            for (i in (kdPeriod - 1) until n) {
                var highest = safeHighs[i]
                var lowest = safeLows[i]
                for (j in (i - kdPeriod + 1) until i) {
                    if (safeHighs[j] > highest) highest = safeHighs[j]
                    if (safeLows[j] < lowest) lowest = safeLows[j]
                }
                val range = highest - lowest
                val rsv = if (range <= 1e-9) 50.0 else ((closes[i] - lowest) / range * 100.0).coerceIn(0.0, 100.0)
                val currK = ((2.0 / 3.0) * prevK + (1.0 / 3.0) * rsv).coerceIn(0.0, 100.0)
                val currD = ((2.0 / 3.0) * prevD + (1.0 / 3.0) * currK).coerceIn(0.0, 100.0)
                k9[i] = currK
                d9[i] = currD
                prevK = currK
                prevD = currD
            }
        }

        return (0 until n).map { i ->
            val rawVol = if (i < volumes.size) volumes[i].coerceAtLeast(0.0) else 0.0
            val displayVol = if (isTwMarket) {
                when {
                    rawVol >= 1000.0 -> round(rawVol / 1000.0)
                    rawVol > 0.0 -> (round(rawVol / 100.0) / 10.0).coerceAtLeast(0.1)
                    else -> 0.0
                }
            } else {
                round(rawVol)
            }

            TechnicalPoint(
                date = formatEpochSecToDate(timestamps[i], tzOffsetSec),
                close = closes[i],
                ma5 = ma5[i],
                ma20 = ma20[i],
                volume = displayVol,
                rsi14 = rsi14[i],
                isUp = i == 0 || closes[i] >= closes[i - 1],
                open = safeOpens[i],
                high = safeHighs[i],
                low = safeLows[i],
                k9 = k9[i],
                d9 = d9[i]
            )
        }
    }

    internal fun isoDateToTaipeiNoonEpochSec(dateStr: String): Long? {
        val parts = dateStr.trim().split("-")
        if (parts.size < 3) return null
        val y0 = parts[0].toIntOrNull() ?: return null
        val m0 = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m0 !in 1..12 || d !in 1..31) return null
        val y = if (m0 <= 2) y0 - 1 else y0
        val era = if (y >= 0) y / 400 else (y - 399) / 400
        val yoe = y - era * 400
        val mPrime = if (m0 > 2) m0 - 3 else m0 + 9
        val doy = (153 * mPrime + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val daysSinceEpoch = era * 146097L + doe - 719468L
        return daysSinceEpoch * 86400L + 4L * 3600L // 12:00 Asia/Taipei
    }

    internal fun parseFinMindTechnicalPoints(jsonStr: String, isTwMarket: Boolean = true): List<TechnicalPoint> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val data = root["data"]?.jsonArray ?: return emptyList()
        val timestamps = mutableListOf<Long>()
        val opens = mutableListOf<Double>()
        val highs = mutableListOf<Double>()
        val lows = mutableListOf<Double>()
        val closes = mutableListOf<Double>()
        val volumes = mutableListOf<Double>()
        val seenDates = HashSet<String>()

        for (el in data) {
            val obj = el as? JsonObject ?: continue
            val isoDate = extractIsoDatePrefix(obj["date"]?.jsonPrimitive?.contentOrNull) ?: continue
            if (!seenDates.add(isoDate)) continue
            val ts = isoDateToTaipeiNoonEpochSec(isoDate) ?: continue
            val close = jsonDoubleOrNull(obj, "close")?.takeIf { it > 0.0 } ?: continue
            val open = jsonDoubleOrNull(obj, "open")?.takeIf { it > 0.0 } ?: close
            val high = jsonDoubleOrNull(obj, "max")?.takeIf { it > 0.0 } ?: close
            val low = jsonDoubleOrNull(obj, "min")?.takeIf { it > 0.0 } ?: close
            val volShares = jsonDoubleOrNull(obj, "Trading_Volume")?.coerceAtLeast(0.0) ?: 0.0
            timestamps.add(ts)
            opens.add(open)
            highs.add(maxOf(high, open, close))
            lows.add(minOf(low, open, close))
            closes.add(close)
            volumes.add(volShares)
        }
        return computeTechnicalPoints(
            timestamps = timestamps,
            closes = closes,
            volumes = volumes,
            isTwMarket = isTwMarket,
            tzOffsetSec = 28800L,
            opens = opens,
            highs = highs,
            lows = lows
        )
    }

    suspend fun fetchTechnicalData(symbol: String, isTwMarket: Boolean): TechnicalData {
        val twIndex = TwMarketIndex.fromSymbol(symbol)
        val isTw = isTwMarket || twIndex != null || symbol.uppercase().endsWith(".TW") || symbol.uppercase().endsWith(".TWO")
        return try {
            // Yahoo Finance v8 chart does not serve ^TWOII (TPEx); fetch 5y daily OHLCV directly from FinMind
            if (twIndex == TwMarketIndex.TPEX) {
                val startDate = formatEpochSecToDate(
                    (currentEpochSeconds() - 5L * 366L * 86400L).coerceAtLeast(0L),
                    tzOffsetSec = 28800L
                )
                val fmJson = api.getFinMindData("TaiwanStockPrice", "TPEx", startDate)
                val fmPoints = parseFinMindTechnicalPoints(fmJson, isTwMarket = true)
                return TechnicalData(
                    symbol = symbol,
                    isTwMarket = true,
                    points = fmPoints,
                    isLoading = false,
                    errorMessage = if (fmPoints.isEmpty()) "目前無法取得櫃買指數技術面歷史資料" else null
                )
            }

            val jsonStr = api.getChart(symbol, range = "5y", interval = "1d")
            val root = safeParseJson(jsonStr)?.jsonObject
            val result = root?.get("chart")?.jsonObject?.get("result")?.jsonArray?.firstOrNull()?.jsonObject
            val meta = result?.get("meta")?.jsonObject
            val tzOffset = meta?.get("gmtoffset")?.jsonPrimitive?.longOrNull
                ?: if (isTw) 28800L else -18000L

            val timestampsArr = result?.get("timestamp")?.jsonArray ?: emptyList()
            val quoteObj = result?.get("indicators")?.jsonObject?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
            val openArr = quoteObj?.get("open")?.jsonArray ?: emptyList()
            val highArr = quoteObj?.get("high")?.jsonArray ?: emptyList()
            val lowArr = quoteObj?.get("low")?.jsonArray ?: emptyList()
            val closeArr = quoteObj?.get("close")?.jsonArray ?: emptyList()
            val volumeArr = quoteObj?.get("volume")?.jsonArray ?: emptyList()

            val timestamps = mutableListOf<Long>()
            val opens = mutableListOf<Double>()
            val highs = mutableListOf<Double>()
            val lows = mutableListOf<Double>()
            val closes = mutableListOf<Double>()
            val volumes = mutableListOf<Double>()

            val count = minOf(timestampsArr.size, closeArr.size)
            val needsYesterdayBackfill = count >= 2 &&
                closeArr[count - 2].jsonPrimitive.doubleOrNull == null &&
                closeArr[count - 1].jsonPrimitive.doubleOrNull?.let { it.isFinite() && it > 0.0 } == true
            val yesterdayBackfillClose = if (needsYesterdayBackfill) {
                runCatching {
                    val oneDayStr = api.getChart(symbol, range = "1d", interval = "1d")
                    val oneDayMeta = safeParseJson(oneDayStr)?.jsonObject
                        ?.get("chart")?.jsonObject
                        ?.get("result")?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("meta")?.jsonObject
                    oneDayMeta?.get("previousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
                        ?: oneDayMeta?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
                }.getOrNull()
            } else null

            for (i in 0 until count) {
                val ts = timestampsArr[i].jsonPrimitive.longOrNull ?: continue
                val close = (closeArr[i].jsonPrimitive.doubleOrNull
                    ?: if (i == count - 2) yesterdayBackfillClose else null)
                    ?: continue
                if (close <= 0.0) continue
                val open = if (i < openArr.size) openArr[i].jsonPrimitive.doubleOrNull?.takeIf { it > 0.0 } ?: close else close
                val high = if (i < highArr.size) highArr[i].jsonPrimitive.doubleOrNull?.takeIf { it > 0.0 } ?: close else close
                val low = if (i < lowArr.size) lowArr[i].jsonPrimitive.doubleOrNull?.takeIf { it > 0.0 } ?: close else close
                val vol = if (i < volumeArr.size) volumeArr[i].jsonPrimitive.doubleOrNull ?: 0.0 else 0.0
                timestamps.add(ts)
                opens.add(open)
                highs.add(maxOf(high, open, close))
                lows.add(minOf(low, open, close))
                closes.add(close)
                volumes.add(vol)
            }

            var points = computeTechnicalPoints(
                timestamps = timestamps,
                closes = closes,
                volumes = volumes,
                isTwMarket = isTw,
                tzOffsetSec = tzOffset,
                opens = opens,
                highs = highs,
                lows = lows
            )
            // Fallback to FinMind TAIEX if Yahoo returned empty for ^TWII
            if (points.isEmpty() && twIndex == TwMarketIndex.TAIEX) {
                val startDate = formatEpochSecToDate(
                    (currentEpochSeconds() - 5L * 366L * 86400L).coerceAtLeast(0L),
                    tzOffsetSec = 28800L
                )
                val fmJson = api.getFinMindData("TaiwanStockPrice", "TAIEX", startDate)
                points = parseFinMindTechnicalPoints(fmJson, isTwMarket = true)
            }
            TechnicalData(
                symbol = symbol,
                isTwMarket = isTw,
                points = points,
                isLoading = false,
                errorMessage = if (points.isEmpty()) "目前無法取得技術面歷史資料" else null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e.printStackTrace()
            TechnicalData(
                symbol = symbol,
                isTwMarket = isTw,
                points = emptyList(),
                isLoading = false,
                errorMessage = "讀取技術面資料失敗，請稍後再試"
            )
        }
    }

    suspend fun fetchPortfolioIntradaySeries(
        symbol: String,
        isTwMarket: Boolean,
        isFiveDay: Boolean
    ): PortfolioIntradaySeries {
        val isTw = isTwMarket || symbol.uppercase().endsWith(".TW") || symbol.uppercase().endsWith(".TWO")
        val range = if (isFiveDay) "5d" else "1d"
        val interval = if (isFiveDay) "15m" else "5m"
        return try {
            val primaryJson = api.getChart(symbol, range = range, interval = interval, includePrePost = false)
            var result = safeParseJson(primaryJson)?.jsonObject
                ?.get("chart")?.jsonObject
                ?.get("result")?.jsonArray
                ?.firstOrNull()?.jsonObject

            if (!isFiveDay && isTw && (result?.get("timestamp")?.jsonArray?.isEmpty() != false)) {
                val twFallback = try {
                    parseTwRealtimeChartPayload(api.getTwRealtimeChart(symbol))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                if (twFallback != null) {
                    result = twFallback
                }
            }

            if (result == null) return PortfolioIntradaySeries()
            val meta = result["meta"]?.jsonObject
            val tzOffset = meta?.get("gmtoffset")?.jsonPrimitive?.longOrNull
                ?: if (isTw) 28800L else -18000L
            val prevClose = meta?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?: meta?.get("previousClose")?.jsonPrimitive?.doubleOrNull
                    ?.takeIf { it.isFinite() && it > 0.0 }

            val timestampsArr = result["timestamp"]?.jsonArray ?: emptyList()
            val closeArr = result["indicators"]?.jsonObject
                ?.get("quote")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("close")?.jsonArray ?: emptyList()
            val count = minOf(timestampsArr.size, closeArr.size)
            val bars = ArrayList<PortfolioIntradayBar>(count)
            for (i in 0 until count) {
                val ts = timestampsArr[i].jsonPrimitive.longOrNull ?: continue
                val close = closeArr[i].jsonPrimitive.doubleOrNull ?: continue
                if (!close.isFinite() || close <= 0.0) continue
                bars.add(
                    PortfolioIntradayBar(
                        epochSec = ts,
                        date = formatEpochSecToDate(ts, tzOffsetSec = tzOffset),
                        timeHHmm = formatEpochSecToHHmm(ts, tzOffsetSec = tzOffset),
                        price = close
                    )
                )
            }
            PortfolioIntradaySeries(bars = bars, previousClose = prevClose)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            PortfolioIntradaySeries()
        }
    }

    internal fun formatQuarterLabel(dateStr: String): String {
        val parts = dateStr.split("-")
        if (parts.size < 2) return dateStr
        val year = parts[0].toIntOrNull() ?: return dateStr
        val month = parts[1].toIntOrNull() ?: return dateStr
        val quarter = ((month - 1) / 3) + 1
        val shortYear = year % 100
        val yearStr = if (shortYear < 10) "0$shortYear" else "$shortYear"
        return "${yearStr}Q$quarter"
    }

    internal fun parseFinMindMonthlyRevenue(jsonStr: String): List<MonthlyRevenuePoint> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val dataArr = root["data"]?.jsonArray ?: return emptyList()

        val byYearMonth = LinkedHashMap<Pair<Int, Int>, Double>()
        for (el in dataArr) {
            val obj = el as? JsonObject ?: continue
            val year = obj["revenue_year"]?.jsonPrimitive?.intOrNull ?: continue
            val month = obj["revenue_month"]?.jsonPrimitive?.intOrNull ?: continue
            val rev = obj["revenue"]?.jsonPrimitive?.doubleOrNull ?: continue
            if (month in 1..12 && rev >= 0.0) {
                byYearMonth[year to month] = rev
            }
        }
        if (byYearMonth.isEmpty()) return emptyList()

        val recentYears = byYearMonth.keys.map { it.first }.distinct().sorted().takeLast(5).toSet()
        return byYearMonth.entries
            .filter { it.key.first in recentYears }
            .map { MonthlyRevenuePoint(year = it.key.first, month = it.key.second, revenue = it.value) }
            .sortedWith(compareBy({ it.year }, { it.month }))
    }

    internal data class ParsedFinancialMetrics(
        val quarterlyRevenues: List<FundamentalMetricPoint>,
        val grossMargins: List<FundamentalMetricPoint>,
        val epsSeries: List<FundamentalMetricPoint>,
        val annualEpsSummaries: List<AnnualEpsSummary>,
        val currency: String = "TWD",
        val accountsReceivables: List<FundamentalMetricPoint> = emptyList()
    )

    internal fun parseFinMindFinancials(jsonStr: String): ParsedFinancialMetrics {
        val root = safeParseJson(jsonStr)?.jsonObject
            ?: return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList())
        val dataArr = root["data"]?.jsonArray
            ?: return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList())

        val byDate = LinkedHashMap<String, MutableMap<String, Double>>()
        for (el in dataArr) {
            val obj = el as? JsonObject ?: continue
            val date = obj["date"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length >= 7 } ?: continue
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: continue
            val value = obj["value"]?.jsonPrimitive?.doubleOrNull ?: continue
            byDate.getOrPut(date) { mutableMapOf() }[type] = value
        }
        if (byDate.isEmpty()) {
            return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList())
        }

        val sortedDates = byDate.keys.sorted()
        val recentYears = sortedDates
            .mapNotNull { it.take(4).toIntOrNull() }
            .distinct()
            .sorted()
            .takeLast(5)
            .toSet()

        val quarterlyRevs = mutableListOf<FundamentalMetricPoint>()
        val margins = mutableListOf<FundamentalMetricPoint>()
        val epsList = mutableListOf<FundamentalMetricPoint>()

        for (date in sortedDates) {
            val year = date.take(4).toIntOrNull() ?: continue
            if (year !in recentYears) continue
            val map = byDate[date] ?: continue
            val label = formatQuarterLabel(date)

            val rev = map["Revenue"] ?: map["OperatingRevenue"] ?: map["TotalOperatingRevenue"]
            val gp = map["GrossProfit"]
            val eps = map["EPS"]

            if (rev != null && rev > 0.0) {
                quarterlyRevs.add(FundamentalMetricPoint(label = label, periodDate = date, value = rev))
                if (gp != null) {
                    val marginPct = (gp / rev) * 100.0
                    margins.add(FundamentalMetricPoint(label = label, periodDate = date, value = marginPct))
                }
            }
            if (eps != null) {
                epsList.add(FundamentalMetricPoint(label = label, periodDate = date, value = eps))
            }
        }

        val annualSummaries = epsList
            .groupBy { it.periodDate.take(4).toIntOrNull() ?: 0 }
            .filterKeys { it > 0 }
            .entries
            .sortedBy { it.key }
            .map { (year, items) ->
                AnnualEpsSummary(
                    year = year,
                    totalEps = items.sumOf { it.value },
                    quarterCount = items.size
                )
            }

        return ParsedFinancialMetrics(
            quarterlyRevenues = quarterlyRevs,
            grossMargins = margins,
            epsSeries = epsList,
            annualEpsSummaries = annualSummaries,
            currency = "TWD"
        )
    }

    internal fun parseFinMindBalanceSheet(jsonStr: String): List<FundamentalMetricPoint> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val dataArr = root["data"]?.jsonArray ?: return emptyList()

        val byDate = LinkedHashMap<String, MutableMap<String, Double>>()
        for (el in dataArr) {
            val obj = el as? JsonObject ?: continue
            val date = obj["date"]?.jsonPrimitive?.contentOrNull?.takeIf { it.length >= 7 } ?: continue
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: continue
            val value = obj["value"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() } ?: continue
            byDate.getOrPut(date) { mutableMapOf() }[type] = value
        }
        if (byDate.isEmpty()) return emptyList()

        val sortedDates = byDate.keys.sorted()
        val recentYears = sortedDates
            .mapNotNull { it.take(4).toIntOrNull() }
            .distinct()
            .sorted()
            .takeLast(5)
            .toSet()

        val result = mutableListOf<FundamentalMetricPoint>()
        for (date in sortedDates) {
            val year = date.take(4).toIntOrNull() ?: continue
            if (year !in recentYears) continue
            val map = byDate[date] ?: continue

            val baseAr = map["AccountsReceivableNet"]
            val relatedAr = map["AccountsReceivableDuefromRelatedPartiesNet"]
            val totalAr = when {
                baseAr != null -> baseAr + (relatedAr?.takeIf { it > 0.0 } ?: 0.0)
                else -> map["AccountsAndNotesReceivableNet"]
                    ?: map["AccountsReceivable"]
                    ?: map["ReceivablesNet"]
                    ?: relatedAr
            }
            if (totalAr != null && totalAr > 0.0) {
                result.add(
                    FundamentalMetricPoint(
                        label = formatQuarterLabel(date),
                        periodDate = date,
                        value = totalAr
                    )
                )
            }
        }
        return result.takeLast(20)
    }

    internal fun parseYahooFundamentals(jsonStr: String, isTwMarket: Boolean): ParsedFinancialMetrics {
        val defaultCurrency = if (isTwMarket) "TWD" else "USD"
        val root = safeParseJson(jsonStr)?.jsonObject
            ?: return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), defaultCurrency)
        val results = root["timeseries"]?.jsonObject?.get("result")?.jsonArray
            ?: return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), defaultCurrency)

        var detectedCurrency = defaultCurrency
        val seriesByType = mutableMapOf<String, LinkedHashMap<String, Double>>()

        for (el in results) {
            val obj = el as? JsonObject ?: continue
            val typeName = obj["meta"]?.jsonObject?.get("type")?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
                ?: continue
            val entries = obj[typeName]?.jsonArray ?: continue
            val map = seriesByType.getOrPut(typeName) { LinkedHashMap() }
            for (item in entries) {
                val itemObj = item as? JsonObject ?: continue
                val date = itemObj["asOfDate"]?.jsonPrimitive?.contentOrNull ?: continue
                val raw = itemObj["reportedValue"]?.jsonObject?.get("raw")?.jsonPrimitive?.doubleOrNull ?: continue
                itemObj["currencyCode"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                    detectedCurrency = it
                }
                map[date] = raw
            }
        }

        val qRev = seriesByType["quarterlyOperatingRevenue"].orEmpty()
        val aRev = seriesByType["annualOperatingRevenue"].orEmpty()
        val qGp = seriesByType["quarterlyGrossProfit"].orEmpty()
        val aGp = seriesByType["annualGrossProfit"].orEmpty()
        val qNi = seriesByType["quarterlyDilutedNIAvailtoComStockholders"].orEmpty()
        val aNi = seriesByType["annualDilutedNIAvailtoComStockholders"].orEmpty()
        val qShares = seriesByType["quarterlyOrdinarySharesNumber"].orEmpty()
        val aShares = seriesByType["annualOrdinarySharesNumber"].orEmpty()

        val quarterlyRevenues = if (qRev.isNotEmpty()) {
            qRev.entries.sortedBy { it.key }.map { (date, value) ->
                FundamentalMetricPoint(label = formatQuarterLabel(date), periodDate = date, value = value)
            }
        } else {
            aRev.entries.sortedBy { it.key }.takeLast(5).map { (date, value) ->
                FundamentalMetricPoint(label = date.take(4), periodDate = date, value = value)
            }
        }

        val qMargins = qGp.keys.intersect(qRev.keys).sorted().mapNotNull { date ->
            val rev = qRev[date] ?: return@mapNotNull null
            val gp = qGp[date] ?: return@mapNotNull null
            if (rev <= 0.0) return@mapNotNull null
            FundamentalMetricPoint(label = formatQuarterLabel(date), periodDate = date, value = (gp / rev) * 100.0)
        }
        val aMargins = aGp.keys.intersect(aRev.keys).sorted().takeLast(5).mapNotNull { date ->
            val rev = aRev[date] ?: return@mapNotNull null
            val gp = aGp[date] ?: return@mapNotNull null
            if (rev <= 0.0) return@mapNotNull null
            FundamentalMetricPoint(label = date.take(4), periodDate = date, value = (gp / rev) * 100.0)
        }
        val grossMargins = if (qMargins.isNotEmpty()) qMargins else aMargins

        val qEps = qNi.keys.intersect(qShares.keys).sorted().mapNotNull { date ->
            val ni = qNi[date] ?: return@mapNotNull null
            val sh = qShares[date] ?: return@mapNotNull null
            if (sh <= 0.0) return@mapNotNull null
            FundamentalMetricPoint(label = formatQuarterLabel(date), periodDate = date, value = ni / sh)
        }
        val aEps = aNi.keys.intersect(aShares.keys).sorted().takeLast(5).mapNotNull { date ->
            val ni = aNi[date] ?: return@mapNotNull null
            val sh = aShares[date] ?: return@mapNotNull null
            if (sh <= 0.0) return@mapNotNull null
            FundamentalMetricPoint(label = date.take(4), periodDate = date, value = ni / sh)
        }
        val epsSeries = if (qEps.isNotEmpty()) qEps else aEps

        val fiscalEndMonth = aEps.lastOrNull()?.periodDate
            ?.split("-")?.getOrNull(1)?.toIntOrNull()
        val isNonCalendarFy = !isTwMarket && fiscalEndMonth != null && fiscalEndMonth != 12

        val baseAnnualSummaries = aEps.mapNotNull { pt ->
            val yr = pt.periodDate.take(4).toIntOrNull() ?: return@mapNotNull null
            AnnualEpsSummary(
                year = yr,
                totalEps = pt.value,
                quarterCount = 4,
                periodEndDate = pt.periodDate,
                isFiscalYear = isNonCalendarFy
            )
        }

        val latestAnnual = baseAnnualSummaries.lastOrNull()
        val inProgressAnnual = if (latestAnnual != null && latestAnnual.periodEndDate.isNotBlank()) {
            val newerQuarters = qEps.filter { it.periodDate > latestAnnual.periodEndDate }
            if (newerQuarters.isNotEmpty() && newerQuarters.size <= 4) {
                val inferredYear = if (isNonCalendarFy) {
                    latestAnnual.year + 1
                } else {
                    newerQuarters.last().periodDate.take(4).toIntOrNull() ?: (latestAnnual.year + 1)
                }
                AnnualEpsSummary(
                    year = inferredYear,
                    totalEps = newerQuarters.sumOf { it.value },
                    quarterCount = newerQuarters.size,
                    periodEndDate = newerQuarters.last().periodDate,
                    isFiscalYear = isNonCalendarFy
                )
            } else null
        } else null

        val annualSummaries = (if (inProgressAnnual != null) {
            baseAnnualSummaries + inProgressAnnual
        } else {
            baseAnnualSummaries
        }).takeLast(5)

        val qArPrimary = seriesByType["quarterlyAccountsReceivable"].orEmpty()
        val qArFallback = seriesByType["quarterlyReceivables"].orEmpty()
        val aArPrimary = seriesByType["annualAccountsReceivable"].orEmpty()
        val aArFallback = seriesByType["annualReceivables"].orEmpty()
        val qArMap = if (qArPrimary.isNotEmpty()) qArPrimary else qArFallback
        val aArMap = if (aArPrimary.isNotEmpty()) aArPrimary else aArFallback
        val accountsReceivables = if (qArMap.isNotEmpty()) {
            qArMap.entries.filter { it.value > 0.0 }.sortedBy { it.key }.takeLast(20).map { (date, value) ->
                FundamentalMetricPoint(label = formatQuarterLabel(date), periodDate = date, value = value)
            }
        } else {
            aArMap.entries.filter { it.value > 0.0 }.sortedBy { it.key }.takeLast(5).map { (date, value) ->
                FundamentalMetricPoint(label = date.take(4), periodDate = date, value = value)
            }
        }

        return ParsedFinancialMetrics(
            quarterlyRevenues = quarterlyRevenues,
            grossMargins = grossMargins,
            epsSeries = epsSeries,
            annualEpsSummaries = annualSummaries,
            currency = detectedCurrency,
            accountsReceivables = accountsReceivables
        )
    }

    internal data class StockSplitEvent(
        val date: String,
        val ratio: Double // e.g., 10.0 for 10-for-1 split
    )

    private var secTickerCikCache: Map<String, String>? = null

    internal fun parseYahooSplits(
        jsonStr: String,
        defaultTzOffsetSec: Long = -18000L
    ): List<StockSplitEvent> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val result = root["chart"]?.jsonObject?.get("result")?.jsonArray?.firstOrNull()?.jsonObject
            ?: return emptyList()
        val tzOffset = result["meta"]?.jsonObject?.get("gmtoffset")?.jsonPrimitive?.longOrNull
            ?: defaultTzOffsetSec
        val splitsObj = result["events"]?.jsonObject?.get("splits")?.jsonObject ?: return emptyList()
        return splitsObj.values.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val epochSec = obj["date"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val num = obj["numerator"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val den = obj["denominator"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            if (!num.isFinite() || !den.isFinite() || num <= 0.0 || den <= 0.0) return@mapNotNull null
            val ratio = num / den
            if (!ratio.isFinite() || abs(ratio - 1.0) < 1e-6) return@mapNotNull null
            StockSplitEvent(date = formatEpochSecToDate(epochSec, tzOffset), ratio = ratio)
        }.sortedBy { it.date }
    }

    internal fun parseSecTickerCikMap(jsonStr: String): Map<String, String> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyMap()
        val map = HashMap<String, String>(root.size)
        for (elem in root.values) {
            val obj = elem as? JsonObject ?: continue
            val ticker = obj["ticker"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase()
                ?.takeIf { it.isNotBlank() } ?: continue
            val cikRaw = obj["cik_str"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.filter { it.isDigit() }
                ?.takeIf { it.isNotBlank() } ?: continue
            map[ticker] = cikRaw.padStart(10, '0')
        }
        return map
    }

    private fun parseSecIsoToEpochDay(dateStr: String): Long? {
        val clean = dateStr.trim().take(10)
        val parts = clean.split("-")
        if (parts.size < 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (y !in 1990..2100 || m !in 1..12 || d !in 1..31) return null
        val yy = if (m <= 2) y - 1L else y.toLong()
        val era = if (yy >= 0L) yy / 400L else (yy - 399L) / 400L
        val yoe = yy - era * 400L
        val mp = m + if (m > 2) -3 else 9
        val doy = (153L * mp + 2L) / 5L + d - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    private fun formatSecQuarterLabel(endDate: String): String {
        val parts = endDate.split("-")
        if (parts.size == 3) {
            val month = parts[1].toIntOrNull()
            val day = parts[2].toIntOrNull()
            // 52/53-week fiscal quarters occasionally spill 1..5 days into the start of next calendar quarter
            if (month != null && day != null && day in 1..5 && month in listOf(1, 4, 7, 10)) {
                val epochDay = parseSecIsoToEpochDay(endDate)
                if (epochDay != null) {
                    val shiftedDate = formatEpochSecToDate((epochDay - 5L) * 86400L, tzOffsetSec = 0L)
                    return formatQuarterLabel(shiftedDate)
                }
            }
        }
        return formatQuarterLabel(endDate)
    }

    internal fun parseSecCompanyFacts(
        jsonStr: String,
        splits: List<StockSplitEvent> = emptyList()
    ): ParsedFinancialMetrics {
        val root = safeParseJson(jsonStr)?.jsonObject
            ?: return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), "USD")
        val factsObj = root["facts"]?.jsonObject ?: return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), "USD")
        val gaap = factsObj["us-gaap"]?.jsonObject ?: factsObj["ifrs-full"]?.jsonObject
            ?: return ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), "USD")

        val validForms = setOf("10-Q", "10-K", "10-Q/A", "10-K/A", "20-F", "6-K")

        data class SecFactEntry(
            val startDay: Long,
            val endDay: Long,
            val endDate: String,
            val value: Double,
            val filed: String,
            val tagPriority: Int
        )

        fun adjustForSplits(rawVal: Double, filedDate: String, isPerShare: Boolean): Double {
            if (!isPerShare || splits.isEmpty() || filedDate.length < 10) return rawVal
            var adjusted = rawVal
            for (split in splits) {
                // Filings submitted before a stock split report pre-split EPS; later comparative filings are restated
                if (filedDate < split.date && split.ratio > 0.0) {
                    adjusted /= split.ratio
                }
            }
            return adjusted
        }

        fun extractSeries(
            tagNames: List<String>,
            unitKey: String,
            isPerShare: Boolean
        ): Pair<LinkedHashMap<String, Double>, LinkedHashMap<String, Double>> {
            val rawQuarterly = mutableListOf<SecFactEntry>()
            val rawYtd9m = mutableListOf<SecFactEntry>()
            val rawAnnual = mutableListOf<SecFactEntry>()

            tagNames.forEachIndexed { priority, tag ->
                val unitsObj = gaap[tag]?.jsonObject?.get("units")?.jsonObject ?: return@forEachIndexed
                val arr = unitsObj[unitKey]?.jsonArray ?: return@forEachIndexed
                for (el in arr) {
                    val item = el as? JsonObject ?: continue
                    val form = item["form"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase().orEmpty()
                    if (form !in validForms) continue
                    val startStr = item["start"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                    val endStr = item["end"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                    val filedStr = item["filed"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val rawVal = item["val"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() } ?: continue
                    val startDay = parseSecIsoToEpochDay(startStr) ?: continue
                    val endDay = parseSecIsoToEpochDay(endStr) ?: continue
                    val duration = endDay - startDay
                    val value = adjustForSplits(rawVal, filedStr, isPerShare)
                    val entry = SecFactEntry(startDay, endDay, endStr, value, filedStr, priority)
                    when (duration) {
                        in 70L..115L -> rawQuarterly.add(entry)
                        in 250L..295L -> rawYtd9m.add(entry)
                        in 340L..385L -> rawAnnual.add(entry)
                    }
                }
            }

            // Deduplicate entries representing the same period (within 10 days): prefer latest filed date, then higher tag priority
            fun dedupeByPeriod(entries: List<SecFactEntry>): List<SecFactEntry> {
                val sorted = entries.sortedWith(
                    compareBy<SecFactEntry> { it.endDay }
                        .thenByDescending { it.filed }
                        .thenBy { it.tagPriority }
                )
                val kept = mutableListOf<SecFactEntry>()
                for (e in sorted) {
                    val existingIdx = kept.indexOfLast { abs(it.endDay - e.endDay) <= 12L && abs(it.startDay - e.startDay) <= 15L }
                    if (existingIdx < 0) {
                        kept.add(e)
                    } else {
                        val cur = kept[existingIdx]
                        // Prefer newer filing (captures split restatements & amendments), tie-break by primary tag priority
                        val replace = when {
                            e.filed > cur.filed -> true
                            e.filed == cur.filed && e.tagPriority < cur.tagPriority -> true
                            else -> false
                        }
                        if (replace) kept[existingIdx] = e
                    }
                }
                return kept.sortedBy { it.endDay }
            }

            val qEntries = dedupeByPeriod(rawQuarterly).toMutableList()
            val ytd9mEntries = dedupeByPeriod(rawYtd9m)
            val annualEntries = dedupeByPeriod(rawAnnual)

            // Reconstruct Q4 for each annual 10-K period missing a standalone Q4 entry
            for (ann in annualEntries) {
                val hasQ4 = qEntries.any { abs(it.endDay - ann.endDay) <= 12L }
                if (hasQ4) continue

                val matchingYtd = ytd9mEntries.firstOrNull { ytd ->
                    abs(ytd.startDay - ann.startDay) <= 15L && (ann.endDay - ytd.endDay) in 65L..120L
                }
                val q4Val = if (matchingYtd != null) {
                    ann.value - matchingYtd.value
                } else {
                    val inYearQs = qEntries.filter { q ->
                        q.startDay >= ann.startDay - 12L && q.endDay <= ann.endDay - 45L
                    }
                    if (inYearQs.size == 3) {
                        ann.value - inYearQs.sumOf { it.value }
                    } else null
                }
                if (q4Val != null && q4Val.isFinite()) {
                    qEntries.add(
                        SecFactEntry(
                            startDay = matchingYtd?.endDay ?: (ann.endDay - 91L),
                            endDay = ann.endDay,
                            endDate = ann.endDate,
                            value = q4Val,
                            filed = ann.filed,
                            tagPriority = ann.tagPriority
                        )
                    )
                }
            }

            val qMap = LinkedHashMap<String, Double>()
            qEntries.sortedBy { it.endDay }.forEach { qMap[it.endDate] = it.value }
            val aMap = LinkedHashMap<String, Double>()
            annualEntries.sortedBy { it.endDay }.forEach { aMap[it.endDate] = it.value }
            return qMap to aMap
        }

        fun extractInstantSeries(
            tagNames: List<String>,
            unitKey: String
        ): LinkedHashMap<String, Double> {
            val rawPoints = mutableListOf<SecFactEntry>()
            tagNames.forEachIndexed { priority, tag ->
                val unitsObj = gaap[tag]?.jsonObject?.get("units")?.jsonObject ?: return@forEachIndexed
                val arr = unitsObj[unitKey]?.jsonArray ?: return@forEachIndexed
                for (el in arr) {
                    val item = el as? JsonObject ?: continue
                    val form = item["form"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase().orEmpty()
                    if (form !in validForms) continue
                    // Balance sheet items are instantaneous snapshots (no start date)
                    if (item["start"] != null) continue
                    val endStr = item["end"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                    val filedStr = item["filed"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val rawVal = item["val"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() } ?: continue
                    val endDay = parseSecIsoToEpochDay(endStr) ?: continue
                    rawPoints.add(SecFactEntry(endDay, endDay, endStr, rawVal, filedStr, priority))
                }
            }
            val sorted = rawPoints.sortedWith(
                compareBy<SecFactEntry> { it.endDay }
                    .thenByDescending { it.filed }
                    .thenBy { it.tagPriority }
            )
            val kept = mutableListOf<SecFactEntry>()
            for (e in sorted) {
                val existingIdx = kept.indexOfLast { abs(it.endDay - e.endDay) <= 12L }
                if (existingIdx < 0) {
                    kept.add(e)
                } else {
                    val cur = kept[existingIdx]
                    val replace = when {
                        e.filed > cur.filed -> true
                        e.filed == cur.filed && e.tagPriority < cur.tagPriority -> true
                        else -> false
                    }
                    if (replace) kept[existingIdx] = e
                }
            }
            val map = LinkedHashMap<String, Double>()
            kept.sortedBy { it.endDay }.forEach { map[it.endDate] = it.value }
            return map
        }

        val revTags = listOf(
            "Revenues",
            "RevenueFromContractWithCustomerExcludingAssessedTax",
            "SalesRevenueNet",
            "RevenueFromContractWithCustomerIncludingAssessedTax",
            "SalesRevenueGoodsNet"
        )
        val gpTags = listOf("GrossProfit")
        val costTags = listOf(
            "CostOfGoodsAndServicesSold",
            "CostOfRevenue",
            "CostOfGoodsAndServiceExcludingDepreciationDepletionAndAmortization"
        )
        val epsTags = listOf("EarningsPerShareDiluted")
        val arTags = listOf(
            "AccountsReceivableNetCurrent",
            "AccountsReceivableNet",
            "ReceivablesNetCurrent",
            "AccountsNotesAndLoansReceivableNetCurrent",
            "TradeAndOtherCurrentReceivables",
            "AccountsReceivableGrossCurrent"
        )

        val (qRev, _) = extractSeries(revTags, "USD", isPerShare = false)
        val (qGpDirect, _) = extractSeries(gpTags, "USD", isPerShare = false)
        val (qCost, _) = if (qGpDirect.size < qRev.size) {
            extractSeries(costTags, "USD", isPerShare = false)
        } else {
            LinkedHashMap<String, Double>() to LinkedHashMap<String, Double>()
        }
        val (qEpsMap, aEpsMap) = extractSeries(epsTags, "USD/shares", isPerShare = true)
        val qArMap = extractInstantSeries(arTags, "USD")

        // Match GrossProfit (or Revenue - CostOfRevenue) to Revenue dates (allowing +-5 day end-date variance across tags)
        val qRevDays = qRev.entries.mapNotNull { (d, v) -> parseSecIsoToEpochDay(d)?.let { Triple(it, d, v) } }
        val qGpDays = qGpDirect.entries.mapNotNull { (d, v) -> parseSecIsoToEpochDay(d)?.let { Triple(it, d, v) } }
        val qCostDays = qCost.entries.mapNotNull { (d, v) -> parseSecIsoToEpochDay(d)?.let { Triple(it, d, v) } }

        val quarterlyRevenues = qRevDays
            .filter { it.third > 0.0 }
            .sortedBy { it.first }
            .takeLast(20)
            .map { (_, date, value) ->
                FundamentalMetricPoint(
                    label = formatSecQuarterLabel(date),
                    periodDate = date,
                    value = value
                )
            }

        val grossMargins = qRevDays
            .filter { it.third > 0.0 }
            .sortedBy { it.first }
            .mapNotNull { (revDay, revDate, revVal) ->
                val gpVal = qGpDays.firstOrNull { abs(it.first - revDay) <= 7L }?.third
                    ?: qCostDays.firstOrNull { abs(it.first - revDay) <= 7L }?.third?.let { revVal - it }
                    ?: return@mapNotNull null
                val marginPct = (gpVal / revVal) * 100.0
                if (!marginPct.isFinite() || marginPct !in -200.0..100.5) return@mapNotNull null
                FundamentalMetricPoint(
                    label = formatSecQuarterLabel(revDate),
                    periodDate = revDate,
                    value = marginPct
                )
            }
            .takeLast(20)

        val qEpsSeries = qEpsMap.entries
            .sortedBy { it.key }
            .takeLast(20)
            .map { (date, value) ->
                FundamentalMetricPoint(
                    label = formatSecQuarterLabel(date),
                    periodDate = date,
                    value = value
                )
            }

        val aEpsList = aEpsMap.entries
            .sortedBy { it.key }
            .takeLast(5)
            .map { (date, value) ->
                FundamentalMetricPoint(label = date.take(4), periodDate = date, value = value)
            }

        val fiscalEndMonth = aEpsList.lastOrNull()?.periodDate
            ?.split("-")?.getOrNull(1)?.toIntOrNull()
        val isNonCalendarFy = fiscalEndMonth != null && fiscalEndMonth != 12

        val baseAnnualSummaries = aEpsList.mapNotNull { pt ->
            val yr = pt.periodDate.take(4).toIntOrNull() ?: return@mapNotNull null
            AnnualEpsSummary(
                year = yr,
                totalEps = pt.value,
                quarterCount = 4,
                periodEndDate = pt.periodDate,
                isFiscalYear = isNonCalendarFy
            )
        }
        val latestAnnual = baseAnnualSummaries.lastOrNull()
        val inProgressAnnual = if (latestAnnual != null && latestAnnual.periodEndDate.isNotBlank()) {
            val latestAnnDay = parseSecIsoToEpochDay(latestAnnual.periodEndDate)
            val newerQuarters = qEpsSeries.filter { q ->
                val qDay = parseSecIsoToEpochDay(q.periodDate)
                if (qDay != null && latestAnnDay != null) qDay > latestAnnDay + 15L else q.periodDate > latestAnnual.periodEndDate
            }
            if (newerQuarters.isNotEmpty() && newerQuarters.size <= 4) {
                val inferredYear = if (isNonCalendarFy) {
                    latestAnnual.year + 1
                } else {
                    newerQuarters.last().periodDate.take(4).toIntOrNull() ?: (latestAnnual.year + 1)
                }
                AnnualEpsSummary(
                    year = inferredYear,
                    totalEps = newerQuarters.sumOf { it.value },
                    quarterCount = newerQuarters.size,
                    periodEndDate = newerQuarters.last().periodDate,
                    isFiscalYear = isNonCalendarFy
                )
            } else null
        } else null

        val annualSummaries = (if (inProgressAnnual != null) {
            baseAnnualSummaries + inProgressAnnual
        } else {
            baseAnnualSummaries
        }).takeLast(5)

        val accountsReceivables = qArMap.entries
            .filter { it.value > 0.0 }
            .sortedBy { it.key }
            .takeLast(20)
            .map { (date, value) ->
                FundamentalMetricPoint(
                    label = formatSecQuarterLabel(date),
                    periodDate = date,
                    value = value
                )
            }

        return ParsedFinancialMetrics(
            quarterlyRevenues = quarterlyRevenues,
            grossMargins = grossMargins,
            epsSeries = qEpsSeries,
            annualEpsSummaries = annualSummaries,
            currency = "USD",
            accountsReceivables = accountsReceivables
        )
    }

    internal fun mergeUsFundamentals(
        yahoo: ParsedFinancialMetrics,
        sec: ParsedFinancialMetrics?
    ): ParsedFinancialMetrics {
        if (sec == null) return yahoo

        fun mergeSeries(
            secList: List<FundamentalMetricPoint>,
            yahooList: List<FundamentalMetricPoint>
        ): List<FundamentalMetricPoint> {
            if (secList.size < 6) return if (yahooList.size >= secList.size) yahooList else secList
            val latestSecDay = parseSecIsoToEpochDay(secList.last().periodDate) ?: Long.MIN_VALUE
            val strictlyNewerYahoo = yahooList.filter { pt ->
                val yDay = parseSecIsoToEpochDay(pt.periodDate) ?: return@filter false
                yDay > latestSecDay + 30L
            }
            return (secList + strictlyNewerYahoo).takeLast(20)
        }

        val mergedRevs = mergeSeries(sec.quarterlyRevenues, yahoo.quarterlyRevenues)
        val mergedMargins = mergeSeries(sec.grossMargins, yahoo.grossMargins)
        val mergedEps = mergeSeries(sec.epsSeries, yahoo.epsSeries)
        val mergedAr = mergeSeries(sec.accountsReceivables, yahoo.accountsReceivables)
        val mergedAnnual = when {
            sec.annualEpsSummaries.size >= yahoo.annualEpsSummaries.size && sec.annualEpsSummaries.isNotEmpty() ->
                sec.annualEpsSummaries
            yahoo.annualEpsSummaries.isNotEmpty() -> yahoo.annualEpsSummaries
            else -> sec.annualEpsSummaries
        }
        return ParsedFinancialMetrics(
            quarterlyRevenues = mergedRevs,
            grossMargins = mergedMargins,
            epsSeries = mergedEps,
            annualEpsSummaries = mergedAnnual,
            currency = yahoo.currency.ifBlank { sec.currency },
            accountsReceivables = mergedAr
        )
    }

    private suspend fun fetchSecCompanyFactsJson(symbol: String): String? {
        val cleanTicker = symbol.trim().uppercase()
        if (cleanTicker.isBlank() || cleanTicker.contains(".") || cleanTicker.startsWith("^")) {
            return null
        }
        val tickerMap = secTickerCikCache ?: run {
            val raw = fetchSecEdgarJson("https://www.sec.gov/files/company_tickers.json") ?: return null
            val parsed = parseSecTickerCikMap(raw)
            if (parsed.isNotEmpty()) secTickerCikCache = parsed
            parsed
        }
        val cik10 = tickerMap[cleanTicker] ?: tickerMap[cleanTicker.replace("-", ".")] ?: return null
        return fetchSecEdgarJson("https://data.sec.gov/api/xbrl/companyfacts/CIK$cik10.json")
    }

    internal fun fillContinuousFiveYearDividends(
        summaries: List<AnnualDividendSummary>,
        referenceEndYear: Int? = null
    ): List<AnnualDividendSummary> {
        if (summaries.isEmpty()) return emptyList()
        val byYear = summaries.associateBy { it.year }
        val maxYear = summaries.maxOf { it.year }
        val endYear = if (referenceEndYear != null) maxOf(maxYear, referenceEndYear) else maxYear
        val startYear = endYear - 4
        return (startYear..endYear).map { yr ->
            byYear[yr] ?: AnnualDividendSummary(
                year = yr,
                cashDividend = 0.0,
                stockDividend = 0.0,
                payoutCount = 0,
                payouts = emptyList()
            )
        }
    }

    internal fun parseFinMindDividends(
        jsonStr: String,
        referenceEndYear: Int? = null
    ): List<AnnualDividendSummary> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val dataArr = root["data"]?.jsonArray ?: return emptyList()

        data class Acc(
            var cash: Double = 0.0,
            var stock: Double = 0.0,
            val payouts: MutableList<DividendPayout> = mutableListOf()
        )
        val byYear = LinkedHashMap<Int, Acc>()

        for (el in dataArr) {
            val obj = el as? JsonObject ?: continue
            val cashEarn = obj["CashEarningsDistribution"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val cashSurp = obj["CashStatutorySurplus"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val stockEarn = obj["StockEarningsDistribution"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val stockSurp = obj["StockStatutorySurplus"]?.jsonPrimitive?.doubleOrNull ?: 0.0

            val cash = (cashEarn + cashSurp).coerceAtLeast(0.0)
            val stock = (stockEarn + stockSurp).coerceAtLeast(0.0)
            if (cash <= 0.0 && stock <= 0.0) continue

            val dateCandidate = listOf(
                obj["CashExDividendTradingDate"]?.jsonPrimitive?.contentOrNull,
                obj["StockExDividendTradingDate"]?.jsonPrimitive?.contentOrNull,
                obj["date"]?.jsonPrimitive?.contentOrNull
            ).firstOrNull { !it.isNullOrBlank() && it.length >= 4 } ?: continue

            val yr = dateCandidate.take(4).toIntOrNull() ?: continue
            val acc = byYear.getOrPut(yr) { Acc() }
            acc.cash += cash
            acc.stock += stock
            acc.payouts.add(
                DividendPayout(
                    exDate = dateCandidate.take(10),
                    cashDividend = cash,
                    stockDividend = stock
                )
            )
        }

        val summaries = byYear.entries
            .sortedBy { it.key }
            .map { (yr, acc) ->
                val sortedPayouts = acc.payouts.sortedBy { it.exDate }
                AnnualDividendSummary(
                    year = yr,
                    cashDividend = acc.cash,
                    stockDividend = acc.stock,
                    payoutCount = sortedPayouts.size,
                    payouts = sortedPayouts
                )
            }
        return fillContinuousFiveYearDividends(summaries, referenceEndYear)
    }

    internal fun parseYahooDividends(
        jsonStr: String,
        defaultTzOffsetSec: Long = -18000L,
        referenceEndYear: Int? = null
    ): List<AnnualDividendSummary> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val result = root["chart"]?.jsonObject?.get("result")?.jsonArray?.firstOrNull()?.jsonObject ?: return emptyList()
        val tzOffset = result["meta"]?.jsonObject?.get("gmtoffset")?.jsonPrimitive?.longOrNull ?: defaultTzOffsetSec
        val divObj = result["events"]?.jsonObject?.get("dividends")?.jsonObject ?: return emptyList()

        data class Acc(
            var cash: Double = 0.0,
            val payouts: MutableList<DividendPayout> = mutableListOf()
        )
        val byYear = LinkedHashMap<Int, Acc>()

        for ((_, value) in divObj) {
            val item = value as? JsonObject ?: continue
            val amount = item["amount"]?.jsonPrimitive?.doubleOrNull ?: continue
            val ts = item["date"]?.jsonPrimitive?.longOrNull ?: continue
            if (amount <= 0.0) continue
            val dateStr = formatEpochSecToDate(ts, tzOffset)
            val yr = dateStr.take(4).toIntOrNull() ?: continue
            val acc = byYear.getOrPut(yr) { Acc() }
            acc.cash += amount
            acc.payouts.add(
                DividendPayout(
                    exDate = dateStr,
                    cashDividend = amount,
                    stockDividend = 0.0
                )
            )
        }

        val summaries = byYear.entries
            .sortedBy { it.key }
            .map { (yr, acc) ->
                val sortedPayouts = acc.payouts.sortedBy { it.exDate }
                AnnualDividendSummary(
                    year = yr,
                    cashDividend = acc.cash,
                    stockDividend = 0.0,
                    payoutCount = sortedPayouts.size,
                    payouts = sortedPayouts
                )
            }
        return fillContinuousFiveYearDividends(summaries, referenceEndYear)
    }

    suspend fun fetchFundamentalData(symbol: String, isTwMarket: Boolean): FundamentalData {
        val isTw = isTwMarket || symbol.uppercase().endsWith(".TW") || symbol.uppercase().endsWith(".TWO")
        val nowSec = currentEpochSeconds()
        val nowDate = formatEpochSecToDate(nowSec, 28800L)
        val currentYear = nowDate.take(4).toIntOrNull() ?: 2026
        val currentMonth = nowDate.substring(5, 7).toIntOrNull() ?: 12
        // Avoid showing a premature "0" for the brand-new year in Jan–Jun before annual dividends are declared;
        // once a stock actually declares a dividend for currentYear, maxYear already includes it.
        val dividendEndYear = if (currentMonth >= 7) currentYear else currentYear - 1
        val startDate = "${currentYear - 5}-01-01"
        val yahooTypes = listOf(
            "quarterlyOperatingRevenue",
            "annualOperatingRevenue",
            "quarterlyGrossProfit",
            "annualGrossProfit",
            "quarterlyDilutedNIAvailtoComStockholders",
            "annualDilutedNIAvailtoComStockholders",
            "quarterlyOrdinarySharesNumber",
            "annualOrdinarySharesNumber",
            "quarterlyAccountsReceivable",
            "quarterlyReceivables",
            "annualAccountsReceivable",
            "annualReceivables"
        )

        return try {
            if (isTw) {
                val code = symbol.uppercase().trim().removeSuffix(".TW").removeSuffix(".TWO")

                var monthlyRevs: List<MonthlyRevenuePoint> = emptyList()
                var metrics = ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), "TWD")
                var accountsReceivables: List<FundamentalMetricPoint> = emptyList()
                var dividends: List<AnnualDividendSummary> = emptyList()

                coroutineScope {
                    val revDef = async {
                        try {
                            parseFinMindMonthlyRevenue(
                                api.getFinMindData("TaiwanStockMonthRevenue", code, startDate)
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    }
                    val finDef = async {
                        try {
                            parseFinMindFinancials(
                                api.getFinMindData("TaiwanStockFinancialStatements", code, startDate)
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), "TWD")
                        }
                    }
                    val bsDef = async {
                        try {
                            parseFinMindBalanceSheet(
                                api.getFinMindData("TaiwanStockBalanceSheet", code, startDate)
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    }
                    val divDef = async {
                        try {
                            parseFinMindDividends(
                                api.getFinMindData("TaiwanStockDividend", code, startDate),
                                referenceEndYear = dividendEndYear
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    }
                    monthlyRevs = revDef.await()
                    metrics = finDef.await()
                    accountsReceivables = bsDef.await()
                    dividends = divDef.await()
                }

                // Fallback to Yahoo fundamentals-timeseries if FinMind financial statements or AR unavailable
                if ((metrics.grossMargins.isEmpty() && metrics.epsSeries.isEmpty()) || accountsReceivables.isEmpty()) {
                    try {
                        val sixYearsAgo = nowSec - (6L * 365L * 86400L)
                        val yStr = api.getYahooFundamentals(symbol, yahooTypes, sixYearsAgo, nowSec)
                        val yahooFallback = parseYahooFundamentals(yStr, isTwMarket = true)
                        if (metrics.grossMargins.isEmpty() && metrics.epsSeries.isEmpty()) {
                            metrics = yahooFallback
                        }
                        if (accountsReceivables.isEmpty() && yahooFallback.accountsReceivables.isNotEmpty()) {
                            accountsReceivables = yahooFallback.accountsReceivables
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Keep existing metrics
                    }
                }

                // Fallback to Yahoo chart dividends if FinMind dividend data unavailable
                if (dividends.isEmpty()) {
                    try {
                        val divStr = api.getChartWithDividends(symbol, range = "10y", interval = "1d")
                        dividends = parseYahooDividends(
                            divStr,
                            defaultTzOffsetSec = 28800L,
                            referenceEndYear = dividendEndYear
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Keep empty dividends
                    }
                }

                val hasAny = monthlyRevs.isNotEmpty() ||
                    metrics.grossMargins.isNotEmpty() ||
                    metrics.epsSeries.isNotEmpty() ||
                    accountsReceivables.isNotEmpty() ||
                    dividends.isNotEmpty()
                FundamentalData(
                    symbol = symbol,
                    isTwMarket = true,
                    currency = metrics.currency,
                    monthlyRevenues = monthlyRevs,
                    quarterlyRevenues = metrics.quarterlyRevenues,
                    grossMargins = metrics.grossMargins,
                    epsSeries = metrics.epsSeries,
                    annualEpsSummaries = metrics.annualEpsSummaries,
                    annualDividends = dividends,
                    accountsReceivables = accountsReceivables,
                    isLoading = false,
                    errorMessage = if (!hasAny) "目前查無此標的之基本面財報資料" else null
                )
            } else {
                val sixYearsAgo = nowSec - (6L * 365L * 86400L)
                val (divStr, yahooMetrics, secFactsJson) = coroutineScope {
                    val divDeferred = async {
                        try {
                            api.getChartWithDividends(symbol, range = "10y", interval = "1d")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            ""
                        }
                    }
                    val yahooDeferred = async {
                        try {
                            val yStr = api.getYahooFundamentals(symbol, yahooTypes, sixYearsAgo, nowSec)
                            parseYahooFundamentals(yStr, isTwMarket = false)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            ParsedFinancialMetrics(emptyList(), emptyList(), emptyList(), emptyList(), "USD")
                        }
                    }
                    val secDeferred = async {
                        try {
                            fetchSecCompanyFactsJson(symbol)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    Triple(divDeferred.await(), yahooDeferred.await(), secDeferred.await())
                }

                val dividends = if (divStr.isNotBlank()) {
                    parseYahooDividends(
                        divStr,
                        defaultTzOffsetSec = -18000L,
                        referenceEndYear = dividendEndYear
                    )
                } else emptyList()

                val splits = if (divStr.isNotBlank()) {
                    parseYahooSplits(divStr, defaultTzOffsetSec = -18000L)
                } else emptyList()

                // Parse full 5-year (20 quarters) official US SEC EDGAR filings with split adjustment and merge with Yahoo
                val secMetrics = if (!secFactsJson.isNullOrBlank()) {
                    try {
                        parseSecCompanyFacts(secFactsJson, splits)
                    } catch (_: Throwable) {
                        null
                    }
                } else null
                val metrics = mergeUsFundamentals(yahooMetrics, secMetrics)

                val hasAny = metrics.quarterlyRevenues.isNotEmpty() ||
                    metrics.grossMargins.isNotEmpty() ||
                    metrics.epsSeries.isNotEmpty() ||
                    metrics.accountsReceivables.isNotEmpty() ||
                    dividends.isNotEmpty()

                FundamentalData(
                    symbol = symbol,
                    isTwMarket = false,
                    currency = metrics.currency,
                    monthlyRevenues = emptyList(),
                    quarterlyRevenues = metrics.quarterlyRevenues,
                    grossMargins = metrics.grossMargins,
                    epsSeries = metrics.epsSeries,
                    annualEpsSummaries = metrics.annualEpsSummaries,
                    annualDividends = dividends,
                    accountsReceivables = metrics.accountsReceivables,
                    isLoading = false,
                    errorMessage = if (!hasAny) "目前查無此標的之基本面財報資料" else null
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e.printStackTrace()
            FundamentalData(
                symbol = symbol,
                isTwMarket = isTw,
                currency = if (isTw) "TWD" else "USD",
                isLoading = false,
                errorMessage = "讀取基本面資料失敗，請稍後再試"
            )
        }
    }

    internal fun getTodayTaipeiDate(): String {
        return formatEpochSecToDate(currentEpochSeconds(), tzOffsetSec = 28800L)
    }

    internal fun parseVisitStats(jsonStr: String): VisitStats? {
        val obj = safeParseJson(jsonStr)?.jsonObject ?: return null
        val err = obj["error"]?.jsonPrimitive?.contentOrNull
        if (!err.isNullOrBlank()) {
            return VisitStats(
                isLoading = false,
                errorMessage = err
            )
        }
        val daily = obj["daily"]?.jsonPrimitive?.longOrNull ?: return null
        val total = obj["total"]?.jsonPrimitive?.longOrNull ?: return null
        val date = obj["date"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val webDailyRaw = obj["webDaily"]?.jsonPrimitive?.longOrNull
        val webTotalRaw = obj["webTotal"]?.jsonPrimitive?.longOrNull
        val appDailyRaw = obj["appDaily"]?.jsonPrimitive?.longOrNull
        val appTotalRaw = obj["appTotal"]?.jsonPrimitive?.longOrNull
        val onlineRaw = obj["online"]?.jsonPrimitive?.longOrNull
        val webOnlineRaw = obj["webOnline"]?.jsonPrimitive?.longOrNull
        val appOnlineRaw = obj["appOnline"]?.jsonPrimitive?.longOrNull
        val hasBreakdown = webDailyRaw != null || appDailyRaw != null || onlineRaw != null

        return VisitStats(
            date = date,
            dailyCount = daily.coerceAtLeast(0L),
            totalCount = total.coerceAtLeast(0L),
            webDailyCount = (webDailyRaw ?: daily).coerceAtLeast(0L),
            webTotalCount = (webTotalRaw ?: total).coerceAtLeast(0L),
            appDailyCount = (appDailyRaw ?: 0L).coerceAtLeast(0L),
            appTotalCount = (appTotalRaw ?: 0L).coerceAtLeast(0L),
            onlineCount = onlineRaw?.coerceAtLeast(0L),
            webOnlineCount = (webOnlineRaw ?: 0L).coerceAtLeast(0L),
            appOnlineCount = (appOnlineRaw ?: 0L).coerceAtLeast(0L),
            hasPlatformBreakdown = hasBreakdown,
            isLoading = false,
            errorMessage = null
        )
    }

    suspend fun fetchVisitStats(
        action: String = "get",
        platform: String = "web",
        clientId: String = ""
    ): VisitStats {
        return try {
            val jsonStr = api.getVisitStats(action = action, platform = platform, clientId = clientId)
            parseVisitStats(jsonStr) ?: VisitStats(
                isLoading = false,
                errorMessage = "尚未設定 Cloudflare Worker 計數服務"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            VisitStats(
                isLoading = false,
                errorMessage = "目前無法讀取造訪統計，請確認 Cloudflare Worker /visit 已部署"
            )
        }
    }

    suspend fun fetchAvailableGeminiModels(userApiKey: String): Pair<List<String>, String?> {
        val cleanKey = userApiKey.trim()
        if (cleanKey.isEmpty()) return emptyList<String>() to "請先填入 Gemini API Key"
        return try {
            val raw = api.listGeminiModels(cleanKey)
            val errCode = extractGeminiErrorCode(raw)
            if (errCode != null) {
                val parsedErr = parseGeminiDiagnosisResponse(
                    rawResponse = raw,
                    symbol = "",
                    modelUsed = "",
                    generatedAt = "",
                    sourceMode = "個人 API Key"
                )
                return emptyList<String>() to (parsedErr.errorMessage ?: "無法取得模型清單 ($errCode)")
            }
            val models = rankAvailableGeminiModels(parseAvailableGeminiTextModels(raw))
            if (models.isEmpty()) {
                emptyList<String>() to "此 API Key 未回傳可用的文字模型"
            } else {
                models to null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            emptyList<String>() to "無法連線取得模型清單：${e.message ?: "請檢查網路"}"
        }
    }

    private var cachedGeminiModelsKey: String = ""
    private var cachedGeminiModelsAtSec: Long = 0L
    private var cachedGeminiModelsList: List<String> = emptyList()

    private suspend fun getCachedOrDiscoverGeminiModels(cleanKey: String): List<String> {
        val nowSec = currentEpochSeconds()
        if (cleanKey == cachedGeminiModelsKey &&
            cachedGeminiModelsList.isNotEmpty() &&
            (nowSec - cachedGeminiModelsAtSec) <= 1800L
        ) {
            return cachedGeminiModelsList
        }
        val listRaw = try {
            withTimeout(12_000L) {
                api.listGeminiModels(cleanKey)
            }
        } catch (e: TimeoutCancellationException) {
            ""
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }
        val ranked = rankAvailableGeminiModels(parseAvailableGeminiTextModels(listRaw))
        if (ranked.isNotEmpty()) {
            cachedGeminiModelsKey = cleanKey
            cachedGeminiModelsAtSec = nowSec
            cachedGeminiModelsList = ranked
        }
        return ranked
    }

    private suspend fun callGeminiDirectWithSafeThinking(
        cleanKey: String,
        modelId: String,
        prompt: String,
        timeoutMs: Long
    ): String {
        val primaryBody = buildGeminiGenerateContentBody(
            prompt = prompt,
            modelId = modelId,
            includeThinkingConfig = true
        )
        val raw = withTimeout(timeoutMs) {
            api.postGeminiDirect(
                apiKey = cleanKey,
                modelId = modelId,
                requestJsonBody = primaryBody
            )
        }
        if (isGeminiThinkingConfigError(raw)) {
            val fallbackBody = buildGeminiGenerateContentBody(
                prompt = prompt,
                modelId = modelId,
                includeThinkingConfig = false
            )
            return withTimeout(timeoutMs) {
                api.postGeminiDirect(
                    apiKey = cleanKey,
                    modelId = modelId,
                    requestJsonBody = fallbackBody
                )
            }
        }
        return raw
    }

    suspend fun fetchAiDiagnosis(
        symbol: String,
        displayName: String,
        isTwMarket: Boolean,
        quote: StockQuote?,
        signalReport: TradeSignalReport?,
        technicalData: TechnicalData?,
        fundamentalData: FundamentalData?,
        afterHoursData: AfterHoursData?,
        analystData: AnalystInsightsData?,
        newsData: StockNewsData?,
        holdingPosition: StockPositionSummary?,
        userApiKey: String,
        modelId: String,
        maxNewsCount: Int = AI_DIAGNOSIS_MAX_NEWS_COUNT,
        positionRiskProfile: PositionRiskProfile = PositionRiskProfile.BALANCED,
        onProgress: (modelUsed: String, statusMessage: String) -> Unit = { _, _ -> }
    ): AiDiagnosisResult {
        val cleanKey = userApiKey.trim()
        val normalizedModel = normalizeGeminiModelId(modelId)
        val isAuto = normalizedModel.equals(GeminiModelOption.AUTO.modelId, ignoreCase = true)
        val generatedAt = formatEpochSecToHHmm(currentEpochSeconds(), tzOffsetSec = 28800L)
        val prompt = buildAiDiagnosisPrompt(
            symbol = symbol,
            displayName = displayName,
            isTwMarket = isTwMarket,
            quote = quote,
            signalReport = signalReport,
            technicalData = technicalData,
            fundamentalData = fundamentalData,
            afterHoursData = afterHoursData,
            analystData = analystData,
            newsData = newsData,
            holdingPosition = holdingPosition,
            maxNewsCount = maxNewsCount,
            positionRiskProfile = positionRiskProfile
        )

        return try {
            if (cleanKey.isNotEmpty()) {
                val fallbackDefaults = listOf(
                    GeminiModelOption.HYDROGEN_4.modelId,
                    GeminiModelOption.FLASH_38.modelId,
                    GeminiModelOption.FLASH_LITE_35.modelId,
                    "gemini-3-flash-preview",
                    "gemini-2.5-flash-lite"
                )

                val candidateQueue: List<String> = if (isAuto) {
                    val hasWarmCache = cleanKey == cachedGeminiModelsKey &&
                        cachedGeminiModelsList.isNotEmpty() &&
                        (currentEpochSeconds() - cachedGeminiModelsAtSec) <= 1800L
                    if (!hasWarmCache) {
                        onProgress("auto", "正在偵測你的 API Key 可用模型…")
                    }
                    val discovered = getCachedOrDiscoverGeminiModels(cleanKey)
                    (discovered.ifEmpty { fallbackDefaults }).distinct().take(5)
                } else {
                    listOf(normalizedModel)
                }

                val attempts = mutableListOf<String>()
                var lastModel = candidateQueue.first()
                var lastRaw = ""
                var lastNetworkError: String? = null

                if (isAuto) {
                    for ((idx, candidate) in candidateQueue.withIndex()) {
                        lastModel = candidate
                        val msg = if (idx == 0) {
                            "已選用 $candidate，正在整合最新新聞與數據分析中…"
                        } else {
                            "前一個模型逾時或忙碌，自動切換至 $candidate 分析中…"
                        }
                        onProgress(candidate, msg)

                        val attemptTimeoutMs = if (idx < candidateQueue.lastIndex) 35_000L else 50_000L
                        val raw = try {
                            callGeminiDirectWithSafeThinking(
                                cleanKey = cleanKey,
                                modelId = candidate,
                                prompt = prompt,
                                timeoutMs = attemptTimeoutMs
                            )
                        } catch (e: TimeoutCancellationException) {
                            attempts += "$candidate(逾時)"
                            lastNetworkError = "模型 $candidate 回應逾時（超過 ${attemptTimeoutMs / 1000} 秒）"
                            continue
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            val errText = e.message.orEmpty()
                            val isTimeout = errText.contains("timeout", ignoreCase = true) ||
                                errText.contains("timed out", ignoreCase = true)
                            attempts += "$candidate(${if (isTimeout) "逾時" else "連線失敗"})"
                            lastNetworkError = errText.ifBlank { "網路連線異常" }
                            if (idx < candidateQueue.lastIndex) {
                                delay(400L)
                            }
                            continue
                        }

                        lastRaw = raw
                        lastNetworkError = null
                        val errCode = extractGeminiErrorCode(raw)
                        if (errCode == null) {
                            return parseGeminiDiagnosisResponse(
                                rawResponse = raw,
                                symbol = symbol,
                                modelUsed = candidate,
                                generatedAt = generatedAt,
                                sourceMode = "個人 API Key"
                            )
                        }
                        attempts += "$candidate($errCode)"
                        // Stop cascading on invalid API key (400/401/403)
                        if (errCode == 400 || errCode == 401 || errCode == 403) {
                            break
                        }
                        // Retry next available candidate on 404 / 429 / 500 / 503
                        if (idx < candidateQueue.lastIndex) {
                            delay(500L)
                        }
                    }
                } else {
                    onProgress(lastModel, "正在使用 $lastModel 整合最新新聞與數據分析中…")
                    val manualTimeoutMs = if ("pro" in lastModel.lowercase()) 75_000L else 50_000L
                    try {
                        lastRaw = callGeminiDirectWithSafeThinking(
                            cleanKey = cleanKey,
                            modelId = lastModel,
                            prompt = prompt,
                            timeoutMs = manualTimeoutMs
                        )
                    } catch (e: TimeoutCancellationException) {
                        lastNetworkError = "模型 $lastModel 回應逾時（超過 ${manualTimeoutMs / 1000} 秒），建議在設定中改選「自動選擇」或 Flash-Lite 模型。"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        lastNetworkError = e.message?.ifBlank { null } ?: "請檢查網路狀態或稍後再試"
                    }

                    if (lastNetworkError == null) {
                        val firstErrCode = extractGeminiErrorCode(lastRaw)
                        if (firstErrCode == 503) {
                            onProgress(lastModel, "$lastModel 暫時過載忙碌(503)，自動重試中…")
                            delay(1200L)
                            try {
                                lastRaw = callGeminiDirectWithSafeThinking(
                                    cleanKey = cleanKey,
                                    modelId = lastModel,
                                    prompt = prompt,
                                    timeoutMs = manualTimeoutMs
                                )
                            } catch (e: TimeoutCancellationException) {
                                lastNetworkError = "模型 $lastModel 重試仍逾時，請稍後再試或改選「自動選擇」。"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                lastNetworkError = e.message?.ifBlank { null } ?: "重試連線失敗"
                            }
                        } else if (isGeminiModelNotFoundError(lastRaw)) {
                            attempts += "$lastModel(404)"
                            val fallback = pickBestAvailableGeminiModel(
                                getCachedOrDiscoverGeminiModels(cleanKey),
                                excludeModel = lastModel
                            )
                            if (fallback != null) {
                                lastModel = fallback
                                onProgress(lastModel, "找不到原模型，自動切換至 $lastModel 分析中…")
                                lastRaw = callGeminiDirectWithSafeThinking(
                                    cleanKey = cleanKey,
                                    modelId = lastModel,
                                    prompt = prompt,
                                    timeoutMs = 50_000L
                                )
                            }
                        }
                    }
                }

                if (lastRaw.isBlank() && lastNetworkError != null) {
                    val detailTrail = if (attempts.size > 1) {
                        "\n已自動嘗試：${attempts.joinToString(" → ")}"
                    } else ""
                    return AiDiagnosisResult(
                        symbol = symbol,
                        modelUsed = lastModel,
                        generatedAt = generatedAt,
                        sourceMode = "個人 API Key",
                        errorMessage = "連線 Gemini AI 失敗：$lastNetworkError$detailTrail"
                    )
                }

                val parsed = parseGeminiDiagnosisResponse(
                    rawResponse = lastRaw,
                    symbol = symbol,
                    modelUsed = lastModel,
                    generatedAt = generatedAt,
                    sourceMode = "個人 API Key"
                )
                if (parsed.errorMessage != null && attempts.size > 1) {
                    parsed.copy(
                        errorMessage = "${parsed.errorMessage}\n已自動嘗試：${attempts.joinToString(" → ")}"
                    )
                } else {
                    parsed
                }
            } else {
                val workerModel = if (isAuto) {
                    GeminiModelOption.HYDROGEN_4.modelId
                } else {
                    normalizedModel
                }
                onProgress(workerModel, "正在透過 Cloudflare Worker 使用 $workerModel 分析中…")
                val body = buildWorkerAiProxyBody(prompt = prompt, modelId = workerModel)
                val raw = withTimeout(55_000L) {
                    api.postWorkerAiDiagnose(requestJsonBody = body)
                }
                if (raw.contains("Missing url parameter", ignoreCase = true)) {
                    AiDiagnosisResult(
                        symbol = symbol,
                        modelUsed = workerModel,
                        generatedAt = generatedAt,
                        sourceMode = "未設定 API Key",
                        errorMessage = "尚未設定 Gemini API Key。請點下方按鈕輸入免費 Google AI Studio Key（僅存於本機），或於 Cloudflare Worker 綁定 GEMINI_API_KEY。",
                        needsApiKeyConfig = true
                    )
                } else {
                    parseGeminiDiagnosisResponse(
                        rawResponse = raw,
                        symbol = symbol,
                        modelUsed = workerModel,
                        generatedAt = generatedAt,
                        sourceMode = "Cloudflare Worker"
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            AiDiagnosisResult(
                symbol = symbol,
                modelUsed = normalizedModel,
                generatedAt = generatedAt,
                sourceMode = if (cleanKey.isNotEmpty()) "個人 API Key" else "Cloudflare Worker",
                errorMessage = "Gemini AI 回應逾時，請稍後再試或在設定中改選較快的 Flash-Lite 模型。"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AiDiagnosisResult(
                symbol = symbol,
                modelUsed = normalizedModel,
                generatedAt = generatedAt,
                sourceMode = if (cleanKey.isNotEmpty()) "個人 API Key" else "Cloudflare Worker",
                errorMessage = "連線 Gemini AI 失敗：${e.message ?: "請檢查網路狀態或稍後再試"}"
            )
        }
    }

    private fun extractIsoDatePrefix(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.length < 10) return null
        val prefix = trimmed.substring(0, 10).replace('/', '-')
        val parts = prefix.split('-')
        if (parts.size != 3) return null
        if (parts[0].length != 4 || parts[1].length != 2 || parts[2].length != 2) return null
        if (parts.any { p -> p.any { !it.isDigit() } }) return null
        return prefix
    }

    private fun jsonLongOrZero(obj: JsonObject, key: String): Long {
        val prim = obj[key]?.jsonPrimitive ?: return 0L
        prim.longOrNull?.let { return it }
        prim.doubleOrNull?.let { return it.roundToLong() }
        val text = prim.contentOrNull?.replace(",", "")?.trim() ?: return 0L
        return text.toLongOrNull() ?: text.toDoubleOrNull()?.roundToLong() ?: 0L
    }

    private fun jsonDoubleOrNull(obj: JsonObject, key: String): Double? {
        val prim = obj[key]?.jsonPrimitive ?: return null
        prim.doubleOrNull?.let { return it }
        val text = prim.contentOrNull?.replace(",", "")?.trim() ?: return null
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        return text.toDoubleOrNull()
    }

    private fun formatTrimmedDecimal(value: Double): String {
        val rounded = round(value * 100.0) / 100.0
        val whole = rounded.toLong()
        val frac = round(abs(rounded - whole) * 100.0).toLong()
        val sign = if (rounded < 0 && whole == 0L) "-" else ""
        return when {
            frac == 0L -> "$sign$whole"
            frac % 10L == 0L -> "$sign$whole.${frac / 10L}"
            else -> "$sign$whole.${frac.toString().padStart(2, '0')}"
        }
    }

    internal fun parseTwInstitutionalTrades(jsonStr: String): List<InstitutionalDayRecord> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val list = root["list"]?.jsonArray ?: return emptyList()
        val byDate = LinkedHashMap<String, InstitutionalDayRecord>()

        for (el in list) {
            val obj = el as? JsonObject ?: continue
            val isoDate = extractIsoDatePrefix(obj["date"]?.jsonPrimitive?.contentOrNull)
                ?: extractIsoDatePrefix(obj["formattedDate"]?.jsonPrimitive?.contentOrNull)
                ?: continue
            val displayDate = obj["formattedDate"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: isoDate.replace("-", "/")

            val foreignBuy = jsonLongOrZero(obj, "foreignBuyVolK")
            val foreignSell = jsonLongOrZero(obj, "foreignSellVolK")
            val foreignNet = jsonLongOrZero(obj, "foreignDiffVolK")
            val foreignHold = jsonDoubleOrNull(obj, "foreignHoldPercent")

            val trustBuy = jsonLongOrZero(obj, "investmentTrustBuyVolK")
            val trustSell = jsonLongOrZero(obj, "investmentTrustSellVolK")
            val trustNet = jsonLongOrZero(obj, "investmentTrustDiffVolK")

            val dealerBuy = jsonLongOrZero(obj, "dealerBuyVolK")
            val dealerSell = jsonLongOrZero(obj, "dealerSellVolK")
            val dealerNet = jsonLongOrZero(obj, "dealerDiffVolK")

            val totalBuy = jsonLongOrZero(obj, "totalBuyVolK")
            val totalSell = jsonLongOrZero(obj, "totalSellVolK")
            val totalNet = jsonLongOrZero(obj, "totalDiffVolK")

            val closePrice = jsonDoubleOrNull(obj, "price")
            val changePercent = jsonDoubleOrNull(obj, "changePercent")?.times(100.0)
            val volumeLots = jsonDoubleOrNull(obj, "volumeK")?.roundToLong()?.takeIf { it > 0L }

            byDate[isoDate] = InstitutionalDayRecord(
                date = isoDate,
                displayDate = displayDate,
                foreignBuyLots = foreignBuy,
                foreignSellLots = foreignSell,
                foreignNetLots = foreignNet,
                foreignHoldPercent = foreignHold,
                trustBuyLots = trustBuy,
                trustSellLots = trustSell,
                trustNetLots = trustNet,
                dealerBuyLots = dealerBuy,
                dealerSellLots = dealerSell,
                dealerNetLots = dealerNet,
                totalBuyLots = totalBuy,
                totalSellLots = totalSell,
                totalNetLots = totalNet,
                closePrice = closePrice,
                changePercent = changePercent,
                volumeLots = volumeLots
            )
        }

        return byDate.values.sortedByDescending { it.date }
    }

    internal data class ParsedBrokerTrades(
        val mainForceDays: List<MainForceDayRecord>,
        val mainForce20DaySum: Long,
        val latestBrokerDate: String,
        val latestTotalVolumeLots: Long,
        val topBrokers: List<BrokerTradeRecord>,
        val overnightFlipperSummary: OvernightFlipperSummary? = null
    )

    internal fun parseTwBrokerTrades(
        jsonStr: String,
        institutionalByDate: Map<String, InstitutionalDayRecord> = emptyMap()
    ): ParsedBrokerTrades {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return ParsedBrokerTrades(
            mainForceDays = emptyList(),
            mainForce20DaySum = 0L,
            latestBrokerDate = "",
            latestTotalVolumeLots = 0L,
            topBrokers = emptyList()
        )
        val list = root["list"]?.jsonArray ?: return ParsedBrokerTrades(
            mainForceDays = emptyList(),
            mainForce20DaySum = 0L,
            latestBrokerDate = "",
            latestTotalVolumeLots = 0L,
            topBrokers = emptyList()
        )

        val entriesByDate = LinkedHashMap<String, JsonObject>()
        for (el in list) {
            val obj = el as? JsonObject ?: continue
            val isoDate = extractIsoDatePrefix(obj["date"]?.jsonPrimitive?.contentOrNull) ?: continue
            entriesByDate[isoDate] = obj
        }

        val sortedDates = entriesByDate.keys.sortedDescending()
        val mainForceDays = sortedDates.map { isoDate ->
            val obj = entriesByDate[isoDate]!!
            val inst = institutionalByDate[isoDate]
            MainForceDayRecord(
                date = isoDate,
                displayDate = isoDate.replace("-", "/"),
                netLots = jsonLongOrZero(obj, "totalDifferenceVolK"),
                overbuyLots = jsonLongOrZero(obj, "totalOverbuyVolK"),
                oversellLots = jsonLongOrZero(obj, "totalOversellVolK"),
                tradeVolumeRate = jsonDoubleOrNull(obj, "tradeVolumeRate"),
                closePrice = inst?.closePrice,
                changePercent = inst?.changePercent
            )
        }

        val sum20 = mainForceDays.take(20).sumOf { it.netLots }

        val latestDate = sortedDates.firstOrNull().orEmpty()
        val latestObj = entriesByDate[latestDate]
        if (latestObj == null) {
            return ParsedBrokerTrades(
                mainForceDays = mainForceDays,
                mainForce20DaySum = sum20,
                latestBrokerDate = "",
                latestTotalVolumeLots = 0L,
                topBrokers = emptyList()
            )
        }

        data class RawBroker(val name: String, val buyLots: Long, val sellLots: Long)
        fun extractDayBrokers(dayObj: JsonObject): LinkedHashMap<String, RawBroker> {
            val map = LinkedHashMap<String, RawBroker>()
            fun absorb(arrayKey: String) {
                val arr = dayObj[arrayKey]?.jsonArray ?: return
                for (item in arr) {
                    val bObj = item as? JsonObject ?: continue
                    val name = bObj["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
                    if (name.isEmpty()) continue
                    val buy = jsonLongOrZero(bObj, "buyVolK").coerceAtLeast(0L)
                    val sell = jsonLongOrZero(bObj, "sellVolK").coerceAtLeast(0L)
                    val existing = map[name]
                    if (existing == null || (buy + sell) > (existing.buyLots + existing.sellLots)) {
                        map[name] = RawBroker(name, buy, sell)
                    }
                }
            }
            absorb("buyerRankList")
            absorb("sellerRankList")
            return map
        }

        // Pure data-driven next-day-flipper detection across all consecutive trading days in the window
        val chronologicalDates = sortedDates.reversed()
        val buyAppearances = HashMap<String, Int>()
        val nextDayFlips = HashMap<String, Int>()
        if (chronologicalDates.size >= 2) {
            val dayBrokersList = chronologicalDates.map { d -> extractDayBrokers(entriesByDate[d]!!) }
            for (i in 0 until dayBrokersList.lastIndex) {
                val prevBrokers = dayBrokersList[i]
                val nextBrokers = dayBrokersList[i + 1]
                for ((name, rawPrev) in prevBrokers) {
                    val prevNet = rawPrev.buyLots - rawPrev.sellLots
                    if (prevNet > 0L) {
                        buyAppearances[name] = (buyAppearances[name] ?: 0) + 1
                        val rawNext = nextBrokers[name]
                        if (rawNext != null) {
                            val nextNet = rawNext.buyLots - rawNext.sellLots
                            if (nextNet < 0L) {
                                val flippedLots = minOf(-nextNet, prevNet)
                                val flipRatio = flippedLots.toDouble() / prevNet.toDouble()
                                if (flipRatio >= 0.50) {
                                    nextDayFlips[name] = (nextDayFlips[name] ?: 0) + 1
                                }
                            }
                        }
                    }
                }
            }
        }

        val mergedBrokers = extractDayBrokers(latestObj)

        val instVol = institutionalByDate[latestDate]?.volumeLots?.takeIf { it > 0L }
        val diffAbs = abs(jsonLongOrZero(latestObj, "totalDifferenceVolK"))
        val rate = jsonDoubleOrNull(latestObj, "tradeVolumeRate")?.takeIf { it > 0.0001 }
        val estimatedVolFromRate = if (diffAbs > 0L && rate != null) {
            round(diffAbs.toDouble() / rate).toLong().takeIf { it > 0L }
        } else null
        val brokerSideSum = mergedBrokers.values.sumOf { it.buyLots + it.sellLots }
        val totalVolumeLots = instVol
            ?: estimatedVolFromRate
            ?: (brokerSideSum / 2L).coerceAtLeast(1L)

        val allLatestBrokers = mergedBrokers.values.map { raw ->
            val sharePct = if (totalVolumeLots > 0L) {
                ((raw.buyLots + raw.sellLots).toDouble() / (2.0 * totalVolumeLots.toDouble())) * 100.0
            } else 0.0
            BrokerTradeRecord(
                rank = 0,
                brokerName = raw.name,
                buyLots = raw.buyLots,
                sellLots = raw.sellLots,
                netLots = raw.buyLots - raw.sellLots,
                volumeSharePercent = sharePct,
                nextDayFlipCount = nextDayFlips[raw.name] ?: 0,
                buyAppearances = buyAppearances[raw.name] ?: 0
            )
        }

        val sortedBrokers = allLatestBrokers
            .sortedWith(
                compareByDescending<BrokerTradeRecord> { it.volumeSharePercent }
                    .thenByDescending { it.buyLots + it.sellLots }
                    .thenByDescending { abs(it.netLots) }
            )
            .take(20)
            .mapIndexed { idx, record -> record.copy(rank = idx + 1) }

        val overnightFlipperSummary = if (chronologicalDates.size >= 4 && totalVolumeLots > 0L) {
            val flipperBuyers = allLatestBrokers
                .filter { it.netLots > 0L && it.isDetectedShortFlipper }
                .sortedByDescending { it.netLots }
                .map { rec ->
                    BrokerFlipperMatch(
                        brokerName = rec.brokerName,
                        latestNetBuyLots = rec.netLots,
                        volumeSharePercent = (rec.netLots.toDouble() / totalVolumeLots.toDouble()) * 100.0,
                        nextDayFlipCount = rec.nextDayFlipCount,
                        buyAppearances = rec.buyAppearances
                    )
                }
            val totalFlipLots = flipperBuyers.sumOf { it.latestNetBuyLots }
            val totalFlipSharePct = (totalFlipLots.toDouble() / totalVolumeLots.toDouble()) * 100.0
            val riskLevel = when {
                totalFlipSharePct >= 4.0 || (flipperBuyers.size >= 2 && totalFlipSharePct >= 2.5) ->
                    FlipperRiskLevel.HIGH
                totalFlipSharePct >= 1.5 || flipperBuyers.isNotEmpty() ->
                    FlipperRiskLevel.MODERATE
                else -> FlipperRiskLevel.LOW
            }
            val displayDate = latestDate.replace("-", "/")
            val summaryText = if (flipperBuyers.isNotEmpty()) {
                val topList = flipperBuyers.take(3).joinToString("、") {
                    "${it.brokerName}(+${it.latestNetBuyLots}張，近期${it.nextDayFlipCount}/${it.buyAppearances}次隔日賣)"
                }
                val shareScaled = (totalFlipSharePct * 10.0).roundToLong()
                val shareStr = "${shareScaled / 10L}.${abs(shareScaled % 10L)}%"
                "統計近 ${chronologicalDates.size} 日分點進出，$displayDate 有 ${flipperBuyers.size} 家高頻隔日沖分點合計淨買超 $totalFlipLots 張（佔當日量 $shareStr）：$topList，次交易日開盤留意獲利了結賣壓。"
            } else {
                "統計近 ${chronologicalDates.size} 日分點進出，$displayDate 買超前 15 大分點未見高頻隔日沖集中買超。"
            }
            OvernightFlipperSummary(
                latestDate = displayDate,
                analyzedDays = chronologicalDates.size,
                flipperBuyers = flipperBuyers,
                totalFlipperBuyLots = totalFlipLots,
                totalFlipperVolumeSharePct = totalFlipSharePct,
                riskLevel = riskLevel,
                summary = summaryText
            )
        } else {
            null
        }

        return ParsedBrokerTrades(
            mainForceDays = mainForceDays,
            mainForce20DaySum = sum20,
            latestBrokerDate = latestDate.replace("-", "/"),
            latestTotalVolumeLots = totalVolumeLots,
            topBrokers = sortedBrokers,
            overnightFlipperSummary = overnightFlipperSummary
        )
    }

    internal fun parseTwDayTradingFinMind(
        jsonStr: String,
        institutionalByDate: Map<String, InstitutionalDayRecord> = emptyMap()
    ): List<DayTradeRatioRecord> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val data = root["data"]?.jsonArray ?: return emptyList()
        val byDate = LinkedHashMap<String, DayTradeRatioRecord>()
        for (el in data) {
            val obj = el as? JsonObject ?: continue
            val isoDate = extractIsoDatePrefix(obj["date"]?.jsonPrimitive?.contentOrNull) ?: continue
            val volShares = jsonDoubleOrNull(obj, "Volume") ?: continue
            if (volShares <= 0.0) continue
            val dayTradeLots = round(volShares / 1000.0).toLong().coerceAtLeast(1L)
            val totalVolLots = institutionalByDate[isoDate]?.volumeLots?.takeIf { it > 0L }
            val ratioPct = totalVolLots?.let {
                ((dayTradeLots.toDouble() / it.toDouble()) * 100.0).coerceIn(0.0, 100.0)
            }
            val buyAmt = jsonDoubleOrNull(obj, "BuyAmount") ?: 0.0
            val sellAmt = jsonDoubleOrNull(obj, "SellAmount") ?: 0.0
            val buyAfterSale = obj["BuyAfterSale"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val shortSellSuspended = buyAfterSale.equals("Y", ignoreCase = true)
            byDate[isoDate] = DayTradeRatioRecord(
                date = isoDate,
                displayDate = isoDate.replace("-", "/"),
                dayTradeLots = dayTradeLots,
                totalVolumeLots = totalVolLots,
                dayTradeRatioPercent = ratioPct,
                buyAmount = buyAmt,
                sellAmount = sellAmt,
                shortSellSuspended = shortSellSuspended
            )
        }
        return byDate.values.sortedByDescending { it.date }.take(25)
    }

    internal fun parseTwMarginShortFinMind(
        jsonStr: String,
        institutionalByDate: Map<String, InstitutionalDayRecord> = emptyMap()
    ): List<MarginShortDayRecord> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val data = root["data"]?.jsonArray ?: return emptyList()
        val byDate = LinkedHashMap<String, MarginShortDayRecord>()
        for (el in data) {
            val obj = el as? JsonObject ?: continue
            val isoDate = extractIsoDatePrefix(obj["date"]?.jsonPrimitive?.contentOrNull) ?: continue
            val marginToday = jsonDoubleOrNull(obj, "MarginPurchaseTodayBalance")?.roundToLong()
            val marginYesterday = jsonDoubleOrNull(obj, "MarginPurchaseYesterdayBalance")?.roundToLong()
            val shortToday = jsonDoubleOrNull(obj, "ShortSaleTodayBalance")?.roundToLong()
            val shortYesterday = jsonDoubleOrNull(obj, "ShortSaleYesterdayBalance")?.roundToLong()
            if (marginToday == null && shortToday == null) continue

            val marginBuy = jsonDoubleOrNull(obj, "MarginPurchaseBuy")?.roundToLong() ?: 0L
            val marginSell = jsonDoubleOrNull(obj, "MarginPurchaseSell")?.roundToLong() ?: 0L
            val marginCashRepay = jsonDoubleOrNull(obj, "MarginPurchaseCashRepayment")?.roundToLong() ?: 0L
            val marginLimit = jsonDoubleOrNull(obj, "MarginPurchaseLimit")?.roundToLong() ?: 0L

            val shortBuy = jsonDoubleOrNull(obj, "ShortSaleBuy")?.roundToLong() ?: 0L
            val shortSell = jsonDoubleOrNull(obj, "ShortSaleSell")?.roundToLong() ?: 0L
            val shortCashRepay = jsonDoubleOrNull(obj, "ShortSaleCashRepayment")?.roundToLong() ?: 0L
            val offsetLots = jsonDoubleOrNull(obj, "OffsetLoanAndShort")?.roundToLong() ?: 0L

            val resolvedMarginBal = (marginToday ?: 0L).coerceAtLeast(0L)
            val resolvedMarginChange = if (marginToday != null && marginYesterday != null) {
                marginToday - marginYesterday
            } else {
                marginBuy - marginSell - marginCashRepay
            }
            val resolvedShortBal = (shortToday ?: 0L).coerceAtLeast(0L)
            val resolvedShortChange = if (shortToday != null && shortYesterday != null) {
                shortToday - shortYesterday
            } else {
                shortSell - shortBuy - shortCashRepay
            }
            val instRec = institutionalByDate[isoDate]
            byDate[isoDate] = MarginShortDayRecord(
                date = isoDate,
                displayDate = isoDate.replace("-", "/"),
                marginBuyLots = marginBuy,
                marginSellLots = marginSell,
                marginCashRepaymentLots = marginCashRepay,
                marginChangeLots = resolvedMarginChange,
                marginBalanceLots = resolvedMarginBal,
                marginLimitLots = marginLimit,
                shortBuyLots = shortBuy,
                shortSellLots = shortSell,
                shortCashRepaymentLots = shortCashRepay,
                shortChangeLots = resolvedShortChange,
                shortBalanceLots = resolvedShortBal,
                offsetLots = offsetLots,
                closePrice = instRec?.closePrice,
                changePercent = instRec?.changePercent
            )
        }
        return byDate.values.sortedByDescending { it.date }.take(25)
    }

    internal fun parseTwCalendarEvents(
        yahooCalendarJson: String?,
        finMindDividendJson: String? = null
    ): List<StockCalendarEvent> {
        val dedup = LinkedHashMap<Pair<String, CalendarEventCategory>, StockCalendarEvent>()
        fun putEvent(event: StockCalendarEvent) {
            val key = event.date to event.category
            val existing = dedup[key]
            if (existing == null || event.detail.length > existing.detail.length) {
                dedup[key] = event
            }
        }

        if (!yahooCalendarJson.isNullOrBlank()) {
            val root = safeParseJson(yahooCalendarJson)?.jsonObject
            val calendars = root?.get("calendars")?.jsonArray
            if (calendars != null) {
                for (el in calendars) {
                    val item = el as? JsonObject ?: continue
                    val eventType = item["eventType"]?.jsonPrimitive?.contentOrNull ?: continue
                    val itemDate = extractIsoDatePrefix(item["date"]?.jsonPrimitive?.contentOrNull)
                    val detail = item["detail"] as? JsonObject

                    when (eventType) {
                        "shareHoldersMeeting" -> {
                            val date = extractIsoDatePrefix(detail?.get("date")?.jsonPrimitive?.contentOrNull)
                                ?: itemDate
                                ?: continue
                            val parts = mutableListOf<String>()
                            val cash = detail?.let { jsonDoubleOrNull(it, "cash") }?.takeIf { it > 0.0 }
                            val stock = detail?.let { jsonDoubleOrNull(it, "stock") }?.takeIf { it > 0.0 }
                            val cashIncK = detail?.let { jsonDoubleOrNull(it, "cashCapitalIncreaseK") }?.takeIf { it > 0.0 }
                            val subPrice = detail?.let { jsonDoubleOrNull(it, "subscriptionPrice") }?.takeIf { it > 0.0 }
                            if (cash != null) parts.add("擬配息 ${formatTrimmedDecimal(cash)} 元")
                            if (stock != null) parts.add("擬配股 ${formatTrimmedDecimal(stock)} 元")
                            if (cashIncK != null) {
                                val priceNote = if (subPrice != null) " (${formatTrimmedDecimal(subPrice)}元)" else ""
                                parts.add("擬現增 ${cashIncK.roundToLong()} 張$priceNote")
                            }
                            val lastTransfer = extractIsoDatePrefix(detail?.get("lastTransferDate")?.jsonPrimitive?.contentOrNull)
                            if (lastTransfer != null) parts.add("最後過戶 ${lastTransfer.replace("-", "/")}")
                            val place = detail?.get("place")?.jsonPrimitive?.contentOrNull?.trim()
                            if (!place.isNullOrBlank()) parts.add(place)

                            putEvent(
                                StockCalendarEvent(
                                    date = date,
                                    category = CalendarEventCategory.SHAREHOLDERS_MEETING,
                                    title = "股東會日期",
                                    detail = parts.joinToString(" · ")
                                )
                            )
                        }

                        "dividend" -> {
                            val exDate = extractIsoDatePrefix(detail?.get("exDate")?.jsonPrimitive?.contentOrNull)
                                ?: itemDate
                                ?: continue
                            val payDate = extractIsoDatePrefix(detail?.get("payDate")?.jsonPrimitive?.contentOrNull)
                            val payNote = if (payDate != null) " · 發放日 ${payDate.replace("-", "/")}" else ""
                            val cash = detail?.let { jsonDoubleOrNull(it, "cash") }?.takeIf { it > 0.0 }
                            val stock = detail?.let { jsonDoubleOrNull(it, "stock") }?.takeIf { it > 0.0 }

                            if (cash != null) {
                                putEvent(
                                    StockCalendarEvent(
                                        date = exDate,
                                        category = CalendarEventCategory.EX_DIVIDEND,
                                        title = "除息日期",
                                        detail = "現金股利 ${formatTrimmedDecimal(cash)} 元$payNote"
                                    )
                                )
                            }
                            if (stock != null) {
                                putEvent(
                                    StockCalendarEvent(
                                        date = exDate,
                                        category = CalendarEventCategory.EX_RIGHTS,
                                        title = "除權日期",
                                        detail = "股票股利 ${formatTrimmedDecimal(stock)} 元$payNote"
                                    )
                                )
                            }
                        }

                        "underWriting" -> {
                            val typeDesc = detail?.get("typeDesc")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                            val price = detail?.let { jsonDoubleOrNull(it, "price") }?.takeIf { it > 0.0 }
                            val priceText = if (price != null) "承銷價 ${formatTrimmedDecimal(price)} 元" else ""
                            val subStart = extractIsoDatePrefix(detail?.get("startOfSubscription")?.jsonPrimitive?.contentOrNull)
                            val subEnd = extractIsoDatePrefix(detail?.get("endOfSubscription")?.jsonPrimitive?.contentOrNull)
                            val subRange = if (subStart != null && subEnd != null) {
                                "申購 ${subStart.replace("-", "/")}~${subEnd.replace("-", "/")}"
                            } else ""
                            val summary = listOf(typeDesc, priceText, subRange).filter { it.isNotBlank() }.joinToString(" · ")

                            val payDate = extractIsoDatePrefix(detail?.get("payDate")?.jsonPrimitive?.contentOrNull)
                            if (payDate != null) {
                                putEvent(
                                    StockCalendarEvent(
                                        date = payDate,
                                        category = CalendarEventCategory.CASH_INCREASE_PAYMENT,
                                        title = "現金增資繳款日期",
                                        detail = summary
                                    )
                                )
                            }
                            val depositoryDate = extractIsoDatePrefix(detail?.get("depositoryDate")?.jsonPrimitive?.contentOrNull)
                            if (depositoryDate != null) {
                                putEvent(
                                    StockCalendarEvent(
                                        date = depositoryDate,
                                        category = CalendarEventCategory.CASH_INCREASE_LISTING,
                                        title = "現增股票上市日期",
                                        detail = summary
                                    )
                                )
                            }
                        }

                        "capitalIncrease" -> {
                            val listingDate = extractIsoDatePrefix(detail?.get("date")?.jsonPrimitive?.contentOrNull)
                                ?: itemDate
                                ?: continue
                            val raiseBaseDate = extractIsoDatePrefix(detail?.get("raiseBaseDate")?.jsonPrimitive?.contentOrNull)
                            val typeCode = detail?.get("type")?.jsonPrimitive?.contentOrNull.orEmpty()
                            val typeName = detail?.get("typeName")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                            val volK = detail?.let { jsonDoubleOrNull(it, "volumeK") }?.takeIf { it > 0.0 }
                            val price = detail?.let { jsonDoubleOrNull(it, "price") }?.takeIf { it > 0.0 }
                            val isCashIncrease = typeCode == "1" || typeName.contains("現金")

                            val detailParts = mutableListOf<String>()
                            if (typeName.isNotBlank()) detailParts.add(typeName)
                            if (volK != null) detailParts.add("${volK.roundToLong()} 張")
                            if (price != null) detailParts.add("認購價 ${formatTrimmedDecimal(price)} 元")
                            if (raiseBaseDate != null) detailParts.add("基準日 ${raiseBaseDate.replace("-", "/")}")

                            putEvent(
                                StockCalendarEvent(
                                    date = listingDate,
                                    category = if (isCashIncrease) {
                                        CalendarEventCategory.CASH_INCREASE_LISTING
                                    } else {
                                        CalendarEventCategory.EX_RIGHTS_LISTING
                                    },
                                    title = if (isCashIncrease) "現增股票上市日期" else "除權股票上市日期",
                                    detail = detailParts.joinToString(" · ")
                                )
                            )

                            if (isCashIncrease && raiseBaseDate != null) {
                                val exParts = mutableListOf<String>()
                                if (volK != null) exParts.add("現增 ${volK.roundToLong()} 張")
                                if (price != null) exParts.add("認購價 ${formatTrimmedDecimal(price)} 元")
                                exParts.add("上市日 ${listingDate.replace("-", "/")}")
                                putEvent(
                                    StockCalendarEvent(
                                        date = raiseBaseDate,
                                        category = CalendarEventCategory.CASH_INCREASE_EX_RIGHTS,
                                        title = "現金增資基準日",
                                        detail = exParts.joinToString(" · ")
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!finMindDividendJson.isNullOrBlank()) {
            val root = safeParseJson(finMindDividendJson)?.jsonObject
            val data = root?.get("data")?.jsonArray
            if (data != null) {
                for (el in data) {
                    val obj = el as? JsonObject ?: continue
                    val cashEx = extractIsoDatePrefix(obj["CashExDividendTradingDate"]?.jsonPrimitive?.contentOrNull)
                    val stockEx = extractIsoDatePrefix(obj["StockExDividendTradingDate"]?.jsonPrimitive?.contentOrNull)
                    val cashPay = extractIsoDatePrefix(obj["CashDividendPaymentDate"]?.jsonPrimitive?.contentOrNull)
                    val cashDiv = (jsonDoubleOrNull(obj, "CashEarningsDistribution") ?: 0.0) +
                        (jsonDoubleOrNull(obj, "CashStatutorySurplus") ?: 0.0)
                    val stockDiv = (jsonDoubleOrNull(obj, "StockEarningsDistribution") ?: 0.0) +
                        (jsonDoubleOrNull(obj, "StockStatutorySurplus") ?: 0.0)
                    val cashIncShares = jsonDoubleOrNull(obj, "TotalNumberOfCashCapitalIncrease") ?: 0.0
                    val subRate = jsonDoubleOrNull(obj, "CashIncreaseSubscriptionRate") ?: 0.0
                    val subPrice = jsonDoubleOrNull(obj, "CashIncreaseSubscriptionpRrice") ?: 0.0

                    if (cashEx != null && cashDiv > 0.0) {
                        val payNote = if (cashPay != null) " · 發放日 ${cashPay.replace("-", "/")}" else ""
                        putEvent(
                            StockCalendarEvent(
                                date = cashEx,
                                category = CalendarEventCategory.EX_DIVIDEND,
                                title = "除息日期",
                                detail = "現金股利 ${formatTrimmedDecimal(cashDiv)} 元$payNote"
                            )
                        )
                    }
                    if (stockEx != null && stockDiv > 0.0) {
                        putEvent(
                            StockCalendarEvent(
                                date = stockEx,
                                category = CalendarEventCategory.EX_RIGHTS,
                                title = "除權日期",
                                detail = "股票股利 ${formatTrimmedDecimal(stockDiv)} 元"
                            )
                        )
                    }
                    if (cashIncShares > 0.0 && stockEx != null) {
                        val parts = mutableListOf<String>()
                        val lots = (cashIncShares / 1000.0).roundToLong()
                        if (lots > 0L) parts.add("現增 $lots 張")
                        if (subPrice > 0.0) parts.add("認購價 ${formatTrimmedDecimal(subPrice)} 元")
                        if (subRate > 0.0) parts.add("認購率 ${formatTrimmedDecimal(subRate)}%")
                        putEvent(
                            StockCalendarEvent(
                                date = stockEx,
                                category = CalendarEventCategory.CASH_INCREASE_EX_RIGHTS,
                                title = "現金增資除權日",
                                detail = parts.joinToString(" · ")
                            )
                        )
                    }
                }
            }
        }

        return dedup.values.sortedWith(
            compareByDescending<StockCalendarEvent> { it.date }
                .thenBy { it.category.ordinal }
        )
    }

    suspend fun fetchAfterHoursData(symbol: String): AfterHoursData = coroutineScope {
        val stockId = symbol.uppercase().trim().removeSuffix(".TW").removeSuffix(".TWO")
        val today = getTodayTaipeiDate()
        val currentYear = today.substring(0, 4).toIntOrNull() ?: 2026
        val divStartDate = "${(currentYear - 5).coerceAtLeast(2018)}-01-01"
        val dayTradeStartDate = formatEpochSecToDate(
            (currentEpochSeconds() - 45L * 86400L).coerceAtLeast(0L),
            tzOffsetSec = 28800L
        )

        val instDeferred = async {
            try {
                api.getTwInstitutionalTrades(symbol, limit = 25)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val brokerDeferred = async {
            try {
                api.getTwBrokerTrades(symbol, limit = 25)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val calendarDeferred = async {
            try {
                api.getTwSymbolCalendars(symbol, limit = 200)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val finMindDivDeferred = async {
            try {
                if (stockId.isNotBlank()) {
                    api.getFinMindData("TaiwanStockDividend", stockId, divStartDate)
                } else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val finMindDayTradeDeferred = async {
            try {
                if (stockId.isNotBlank()) {
                    api.getFinMindData("TaiwanStockDayTrading", stockId, dayTradeStartDate)
                } else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val finMindMarginShortDeferred = async {
            try {
                if (stockId.isNotBlank()) {
                    api.getFinMindData("TaiwanStockMarginPurchaseShortSale", stockId, dayTradeStartDate)
                } else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }

        val instJson = instDeferred.await()
        val brokerJson = brokerDeferred.await()
        val calendarJson = calendarDeferred.await()
        val finMindDivJson = finMindDivDeferred.await()
        val finMindDayTradeJson = finMindDayTradeDeferred.await()
        val finMindMarginShortJson = finMindMarginShortDeferred.await()

        val institutionalDays = instJson?.let { parseTwInstitutionalTrades(it) } ?: emptyList()
        val instByDate = institutionalDays.associateBy { it.date }
        val brokerParsed = brokerJson?.let { parseTwBrokerTrades(it, instByDate) }
            ?: ParsedBrokerTrades(emptyList(), 0L, "", 0L, emptyList(), null)
        val dayTradeDays = finMindDayTradeJson?.let { parseTwDayTradingFinMind(it, instByDate) } ?: emptyList()
        val marginShortDays = finMindMarginShortJson?.let { parseTwMarginShortFinMind(it, instByDate) } ?: emptyList()
        val calendarEvents = parseTwCalendarEvents(calendarJson, finMindDivJson)

        val hasAny = institutionalDays.isNotEmpty() ||
            brokerParsed.mainForceDays.isNotEmpty() ||
            marginShortDays.isNotEmpty() ||
            brokerParsed.topBrokers.isNotEmpty() ||
            dayTradeDays.isNotEmpty() ||
            calendarEvents.isNotEmpty()

        AfterHoursData(
            symbol = symbol,
            institutionalDays = institutionalDays,
            mainForceDays = brokerParsed.mainForceDays,
            mainForce20DaySum = brokerParsed.mainForce20DaySum,
            marginShortDays = marginShortDays,
            brokerDate = brokerParsed.latestBrokerDate,
            brokerTotalVolumeLots = brokerParsed.latestTotalVolumeLots,
            topBrokers = brokerParsed.topBrokers,
            dayTradeDays = dayTradeDays,
            overnightFlipperSummary = brokerParsed.overnightFlipperSummary,
            calendarEvents = calendarEvents,
            isLoading = false,
            errorMessage = if (!hasAny) "目前查無此標的之盤後資訊" else null
        )
    }

    internal fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        val entityRegex = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
        return entityRegex.replace(input) { match ->
            val token = match.groupValues[1]
            when {
                token.startsWith("#x", ignoreCase = true) -> {
                    val code = token.substring(2).toIntOrNull(16)
                    if (code != null && code in 1..0xFFFF) code.toChar().toString() else match.value
                }
                token.startsWith("#") -> {
                    val code = token.substring(1).toIntOrNull()
                    if (code != null && code in 1..0xFFFF) code.toChar().toString() else match.value
                }
                else -> when (token) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    "mdash" -> "—"
                    "ndash" -> "–"
                    "hellip" -> "…"
                    "ldquo" -> "“"
                    "rdquo" -> "”"
                    "lsquo" -> "‘"
                    "rsquo" -> "’"
                    else -> match.value
                }
            }
        }
    }

    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    internal fun parseRfc2822ToTaipeiTime(pubDate: String): String {
        val cleaned = pubDate.trim()
        if (cleaned.isEmpty()) return ""
        val regex = Regex("""(\d{1,2})\s+([A-Za-z]{3})\s+(\d{4})\s+(\d{2}):(\d{2})(?::(\d{2}))?""")
        val m = regex.find(cleaned) ?: return cleaned
        val day = m.groupValues[1].toIntOrNull() ?: return cleaned
        val monthStr = m.groupValues[2].lowercase()
        val month = when (monthStr) {
            "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4
            "may" -> 5; "jun" -> 6; "jul" -> 7; "aug" -> 8
            "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
            else -> return cleaned
        }
        val year = m.groupValues[3].toIntOrNull() ?: return cleaned
        val hour = m.groupValues[4].toIntOrNull() ?: return cleaned
        val minute = m.groupValues[5].toIntOrNull() ?: return cleaned
        val second = m.groupValues[6].toIntOrNull() ?: 0

        val epochSecUtc = daysFromCivil(year, month, day) * 86400L + hour * 3600L + minute * 60L + second
        val dateStr = formatEpochSecToDate(epochSecUtc, tzOffsetSec = 28800L).replace("-", "/")
        val hhmm = formatEpochSecToHHmm(epochSecUtc, tzOffsetSec = 28800L)
        return "$dateStr $hhmm"
    }

    internal fun parseIsoUtcToTaipeiTime(isoDate: String): String {
        val cleaned = isoDate.trim()
        val regex = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?(Z|[+-]\d{2}:?\d{2})?""")
        val m = regex.find(cleaned) ?: return cleaned
        val year = m.groupValues[1].toIntOrNull() ?: return cleaned
        val month = m.groupValues[2].toIntOrNull() ?: return cleaned
        val day = m.groupValues[3].toIntOrNull() ?: return cleaned
        val hour = m.groupValues[4].toIntOrNull() ?: return cleaned
        val minute = m.groupValues[5].toIntOrNull() ?: return cleaned
        val second = m.groupValues[6].toIntOrNull() ?: 0
        val tz = m.groupValues[7]

        val sourceOffsetSec = when {
            tz.isEmpty() || tz == "Z" -> 0L
            else -> {
                val sign = if (tz.startsWith("-")) -1L else 1L
                val digits = tz.substring(1).replace(":", "")
                val offH = digits.take(2).toLongOrNull() ?: 0L
                val offM = digits.drop(2).take(2).toLongOrNull() ?: 0L
                sign * (offH * 3600L + offM * 60L)
            }
        }
        val epochSecUtc = daysFromCivil(year, month, day) * 86400L + hour * 3600L + minute * 60L + second - sourceOffsetSec
        val dateStr = formatEpochSecToDate(epochSecUtc, tzOffsetSec = 28800L).replace("-", "/")
        val hhmm = formatEpochSecToHHmm(epochSecUtc, tzOffsetSec = 28800L)
        return "$dateStr $hhmm"
    }

    internal fun parseTwStockNewsRss(xmlStr: String): List<StockNewsItem> {
        if (xmlStr.isBlank()) return emptyList()
        val itemRegex = Regex("<item>([\\s\\S]*?)</item>", RegexOption.IGNORE_CASE)
        val tagRegexCache = mapOf(
            "title" to Regex("<title>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE),
            "link" to Regex("<link>([\\s\\S]*?)</link>", RegexOption.IGNORE_CASE),
            "pubDate" to Regex("<pubDate>([\\s\\S]*?)</pubDate>", RegexOption.IGNORE_CASE),
            "description" to Regex("<description>([\\s\\S]*?)</description>", RegexOption.IGNORE_CASE)
        )
        val htmlTagRegex = Regex("<[^>]+>")

        fun extractTag(block: String, name: String): String {
            val raw = tagRegexCache[name]?.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val unwrapped = if (raw.startsWith("<![CDATA[") && raw.endsWith("]]>")) {
                raw.removePrefix("<![CDATA[").removeSuffix("]]>").trim()
            } else {
                raw
            }
            val stripped = htmlTagRegex.replace(unwrapped, "")
            return decodeHtmlEntities(stripped).replace(Regex("\\s+"), " ").trim()
        }

        val seenKeys = mutableSetOf<String>()
        val results = mutableListOf<StockNewsItem>()
        for (match in itemRegex.findAll(xmlStr)) {
            val block = match.groupValues[1]
            val title = extractTag(block, "title")
            val link = extractTag(block, "link")
            if (title.isBlank() || link.isBlank()) continue
            val dedupKey = link.ifBlank { title }
            if (!seenKeys.add(dedupKey)) continue

            val summary = extractTag(block, "description")
            val pubRaw = extractTag(block, "pubDate")
            val publishedAt = parseRfc2822ToTaipeiTime(pubRaw)

            results.add(
                StockNewsItem(
                    title = title,
                    summary = summary,
                    link = link,
                    publishedAt = publishedAt,
                    source = "Yahoo股市"
                )
            )
        }
        return results
    }

    internal fun parseFinMindStockNews(jsonStr: String, limit: Int = 25): List<StockNewsItem> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val data = root["data"]?.jsonArray ?: return emptyList()
        val seen = mutableSetOf<String>()
        val items = mutableListOf<StockNewsItem>()
        for (i in data.lastIndex downTo 0) {
            val obj = data[i] as? JsonObject ?: continue
            val rawTitle = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val link = obj["link"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val source = obj["source"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val dateRaw = obj["date"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (rawTitle.isBlank() || link.isBlank()) continue

            val cleanTitle = if (source.isNotBlank() && rawTitle.endsWith(" - $source")) {
                rawTitle.removeSuffix(" - $source").trim()
            } else {
                rawTitle
            }
            if (!seen.add(cleanTitle)) continue

            val displayTime = if (dateRaw.length >= 16) {
                dateRaw.substring(0, 16).replace("-", "/")
            } else {
                dateRaw.replace("-", "/")
            }

            items.add(
                StockNewsItem(
                    title = cleanTitle,
                    summary = "",
                    link = link,
                    publishedAt = displayTime,
                    source = source
                )
            )
            if (items.size >= limit) break
        }
        return items
    }

    internal fun parseYahooNewsArticleHtml(
        html: String,
        fallbackTitle: String,
        fallbackTime: String,
        fallbackSummary: String,
        url: String
    ): NewsArticleContent {
        var title = fallbackTitle
        var source = ""
        var publishedAt = fallbackTime

        // 1. Extract metadata from JSON-LD (NewsArticle)
        val ldRegex = Regex(
            """<script[^>]*type=["']application/ld\+json["'][^>]*>([\s\S]*?)</script>""",
            RegexOption.IGNORE_CASE
        )
        for (match in ldRegex.findAll(html)) {
            val ldText = match.groupValues[1].trim()
            val parsed = safeParseJson(ldText)
            val obj = when (parsed) {
                is JsonObject -> parsed
                is JsonArray -> parsed.firstOrNull {
                    (it as? JsonObject)?.get("@type")?.jsonPrimitive?.contentOrNull?.contains("Article", ignoreCase = true) == true
                } as? JsonObject
                else -> null
            } ?: continue
            val typeStr = obj["@type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (typeStr.contains("Article", ignoreCase = true) || obj["headline"] != null) {
                obj["headline"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.let {
                    title = decodeHtmlEntities(it)
                }
                val authorName = when (val a = obj["author"]) {
                    is JsonObject -> a["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    is JsonArray -> (a.firstOrNull() as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
                    is JsonPrimitive -> a.contentOrNull?.trim()
                    else -> null
                }
                val publisherName = (obj["publisher"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
                val chosenSource = authorName?.takeIf { it.isNotBlank() }
                    ?: publisherName?.takeIf { it.isNotBlank() }
                if (!chosenSource.isNullOrBlank()) {
                    source = decodeHtmlEntities(chosenSource)
                }
                obj["datePublished"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.let {
                    val formatted = parseIsoUtcToTaipeiTime(it)
                    if (formatted.isNotBlank()) publishedAt = formatted
                }
                break
            }
        }

        // 2. Extract full article paragraphs from <article> -> class="atoms" / caas-body
        val articleMatch = Regex(
            """<article[^>]*>([\s\S]*?)</article>""",
            RegexOption.IGNORE_CASE
        ).find(html)
        val articleHtml = articleMatch?.groupValues?.get(1) ?: html

        val atomsIdx = articleHtml.indexOf("""class="atoms"""")
        val caasIdx = if (atomsIdx < 0) articleHtml.indexOf("caas-body") else -1
        val bodyHtml = when {
            atomsIdx >= 0 -> articleHtml.substring(atomsIdx)
            caasIdx >= 0 -> articleHtml.substring(caasIdx)
            else -> articleHtml
        }

        val pRegex = Regex(
            """<p(\s[^>]*)?>([\s\S]*?)</p>""",
            RegexOption.IGNORE_CASE
        )
        val tagStripRegex = Regex("<[^>]+>")
        val skipPrefixes = listOf(
            "將 Yahoo",
            "加入為 Google",
            "相關股票",
            "看更多相關新聞",
            "更多Yahoo奇摩新聞報導",
            "延伸閱讀",
            "The above button links to",
            "Yahoo Finance is not a broker-dealer",
            "Story Continues",
            "See what 10M+ investors",
            "Read Next:",
            "Click here for the latest",
            "Read the latest financial"
        )
        val stopMarkers = setOf(
            "related:",
            "recommended stories",
            "more from yahoo finance"
        )

        val allMatches = pRegex.findAll(bodyHtml).toList()
        // Modern Yahoo Finance US pages mark real body paragraphs with class="... text-block paragraph ..."
        val hasYahooUsBodyClasses = atomsIdx < 0 && caasIdx < 0 &&
            allMatches.any { it.groupValues[1].contains("text-block", ignoreCase = true) }
        val filteredMatches = if (hasYahooUsBodyClasses) {
            allMatches.filter {
                val a = it.groupValues[1]
                a.contains("text-block", ignoreCase = true) || a.contains("paragraph", ignoreCase = true)
            }
        } else {
            allMatches
        }

        val paragraphs = mutableListOf<String>()
        for (pm in filteredMatches) {
            val attrs = pm.groupValues[1]
            if (attrs.contains("read-more-vendor", ignoreCase = true)) continue
            val innerHtml = pm.groupValues[2]
            val plain = decodeHtmlEntities(tagStripRegex.replace(innerHtml, ""))
                .replace(Regex("[\\r\\n\\t]+"), " ")
                .replace(Regex(" {2,}"), " ")
                .trim()
            if (plain.length < 2) continue
            if (plain.lowercase() in stopMarkers) break
            if (skipPrefixes.any { plain.startsWith(it, ignoreCase = true) }) continue
            if (paragraphs.lastOrNull() == plain) continue
            paragraphs.add(plain)
        }

        val finalParagraphs = if (paragraphs.isNotEmpty()) {
            paragraphs
        } else if (fallbackSummary.isNotBlank()) {
            listOf(fallbackSummary)
        } else {
            emptyList()
        }

        return NewsArticleContent(
            url = url,
            title = title,
            source = source,
            publishedAt = publishedAt,
            paragraphs = finalParagraphs,
            isLoading = false,
            errorMessage = if (finalParagraphs.isEmpty()) "無法解析此新聞內文，請點擊下方按鈕以瀏覽器開啟原文" else null
        )
    }

    internal data class UsRssEntry(
        val guid: String,
        val item: StockNewsItem
    )

    internal fun parseUsStockNewsRssEntries(xmlStr: String): List<UsRssEntry> {
        if (xmlStr.isBlank()) return emptyList()
        val itemRegex = Regex("<item>([\\s\\S]*?)</item>", RegexOption.IGNORE_CASE)
        val tagRegexCache = mapOf(
            "title" to Regex("<title>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE),
            "link" to Regex("<link>([\\s\\S]*?)</link>", RegexOption.IGNORE_CASE),
            "pubDate" to Regex("<pubDate>([\\s\\S]*?)</pubDate>", RegexOption.IGNORE_CASE),
            "description" to Regex("<description>([\\s\\S]*?)</description>", RegexOption.IGNORE_CASE),
            "guid" to Regex("<guid[^>]*>([\\s\\S]*?)</guid>", RegexOption.IGNORE_CASE)
        )
        val htmlTagRegex = Regex("<[^>]+>")

        fun extractTag(block: String, name: String): String {
            val raw = tagRegexCache[name]?.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val unwrapped = if (raw.startsWith("<![CDATA[") && raw.endsWith("]]>")) {
                raw.removePrefix("<![CDATA[").removeSuffix("]]>").trim()
            } else {
                raw
            }
            val stripped = htmlTagRegex.replace(unwrapped, "")
            return decodeHtmlEntities(stripped).replace(Regex("\\s+"), " ").trim()
        }

        val seenKeys = mutableSetOf<String>()
        val results = mutableListOf<UsRssEntry>()
        for (match in itemRegex.findAll(xmlStr)) {
            val block = match.groupValues[1]
            val title = extractTag(block, "title")
            val link = extractTag(block, "link")
            if (title.isBlank() || link.isBlank()) continue
            val guid = extractTag(block, "guid")
            val dedupKey = guid.ifBlank { link }
            if (!seenKeys.add(dedupKey)) continue

            val summary = extractTag(block, "description")
            val pubRaw = extractTag(block, "pubDate")
            val publishedAt = parseRfc2822ToTaipeiTime(pubRaw)

            results.add(
                UsRssEntry(
                    guid = guid,
                    item = StockNewsItem(
                        title = title,
                        summary = summary,
                        link = link,
                        publishedAt = publishedAt,
                        source = "Yahoo Finance"
                    )
                )
            )
        }
        return results
    }

    internal fun parseUsStockNewsRss(xmlStr: String): List<StockNewsItem> =
        parseUsStockNewsRssEntries(xmlStr).map { it.item }

    internal fun parseYahooSearchNews(
        jsonStr: String,
        symbol: String,
        rssSummaryByGuid: Map<String, String> = emptyMap(),
        rssSummaryByTitle: Map<String, String> = emptyMap()
    ): List<StockNewsItem> {
        val root = safeParseJson(jsonStr)?.jsonObject ?: return emptyList()
        val newsArray = root["news"]?.jsonArray ?: return emptyList()
        val targetSym = symbol.uppercase().trim()

        val matchedTickerItems = mutableListOf<StockNewsItem>()
        val otherItems = mutableListOf<StockNewsItem>()
        val seenKeys = mutableSetOf<String>()

        for (elem in newsArray) {
            val obj = elem as? JsonObject ?: continue
            val title = decodeHtmlEntities(obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty())
            val link = obj["link"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank() || link.isBlank()) continue
            val uuid = obj["uuid"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val dedupKey = uuid.ifBlank { link }
            if (!seenKeys.add(dedupKey)) continue

            val publisher = obj["publisher"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotBlank() } ?: "Yahoo Finance"
            val publishSec = obj["providerPublishTime"]?.jsonPrimitive?.longOrNull
            val publishedAt = if (publishSec != null && publishSec > 0L) {
                val dateStr = formatEpochSecToDate(publishSec, tzOffsetSec = 28800L).replace("-", "/")
                val hhmm = formatEpochSecToHHmm(publishSec, tzOffsetSec = 28800L)
                "$dateStr $hhmm"
            } else {
                ""
            }
            val summary = rssSummaryByGuid[uuid]
                ?: rssSummaryByTitle[title.lowercase()]
                ?: ""

            val relatedTickers = obj["relatedTickers"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.uppercase()?.trim() }
                .orEmpty()

            val item = StockNewsItem(
                title = title,
                summary = summary,
                link = link,
                publishedAt = publishedAt,
                source = publisher
            )
            if (targetSym.isNotBlank() && relatedTickers.contains(targetSym)) {
                matchedTickerItems.add(item)
            } else {
                otherItems.add(item)
            }
        }

        return matchedTickerItems + otherItems
    }

    suspend fun fetchUsStockNews(symbol: String): StockNewsData = coroutineScope {
        val searchDef = async {
            runCatching { api.searchSymbolJson(symbol, quotesCount = 1, newsCount = 25) }.getOrNull()
        }
        val rssDef = async {
            runCatching { api.getUsStockNewsRss(symbol) }.getOrNull()
        }

        val searchJson = searchDef.await()
        val rssXml = rssDef.await()

        val rssEntries = if (!rssXml.isNullOrBlank()) parseUsStockNewsRssEntries(rssXml) else emptyList()
        val summaryByGuid = buildMap {
            rssEntries.forEach { entry ->
                if (entry.guid.isNotBlank() && entry.item.summary.isNotBlank()) {
                    put(entry.guid, entry.item.summary)
                }
            }
        }
        val summaryByTitle = buildMap {
            rssEntries.forEach { entry ->
                if (entry.item.title.isNotBlank() && entry.item.summary.isNotBlank()) {
                    put(entry.item.title.lowercase(), entry.item.summary)
                }
            }
        }

        val searchItems = if (!searchJson.isNullOrBlank()) {
            parseYahooSearchNews(searchJson, symbol, summaryByGuid, summaryByTitle)
        } else {
            emptyList()
        }

        val merged = mutableListOf<StockNewsItem>()
        val seenTitles = mutableSetOf<String>()
        for (item in searchItems) {
            if (seenTitles.add(item.title.lowercase())) {
                merged.add(item)
            }
        }
        // Append extra unique RSS items (or serve as full fallback if search API failed)
        for (entry in rssEntries) {
            if (merged.size >= 30) break
            if (seenTitles.add(entry.item.title.lowercase())) {
                merged.add(entry.item)
            }
        }

        if (merged.isNotEmpty()) {
            StockNewsData(
                symbol = symbol,
                items = merged,
                isLoading = false,
                errorMessage = null
            )
        } else {
            StockNewsData(
                symbol = symbol,
                items = emptyList(),
                isLoading = false,
                errorMessage = "目前無法取得美股個股新聞，請稍後再試"
            )
        }
    }

    suspend fun fetchStockNews(symbol: String, isTwMarket: Boolean): StockNewsData {
        if (TwMarketIndex.fromSymbol(symbol) != null) {
            return fetchTwMarketIndexNews(symbol)
        }
        if (UsMarketIndex.fromSymbol(symbol) != null) {
            return fetchUsMarketIndexNews(symbol)
        }
        return if (isTwMarket) fetchTwStockNews(symbol) else fetchUsStockNews(symbol)
    }

    private suspend fun fetchTwMarketIndexNews(symbol: String): StockNewsData = coroutineScope {
        val marketDeferred = async {
            try {
                parseTwStockNewsRss(api.getTwMarketCategoryRss("tw-market"))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
        }
        val researchDeferred = async {
            try {
                parseTwStockNewsRss(api.getTwMarketCategoryRss("research"))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
        }
        val marketItems = marketDeferred.await()
        val researchItems = researchDeferred.await()

        val sortedMarket = if (TwMarketIndex.fromSymbol(symbol) == TwMarketIndex.TPEX) {
            val otcKeywords = listOf("櫃買", "上櫃", "OTC", "中小型", "內資")
            marketItems.sortedByDescending { item ->
                if (otcKeywords.any { kw -> item.title.contains(kw, ignoreCase = true) }) 1 else 0
            }
        } else {
            marketItems
        }

        StockNewsData(
            symbol = symbol,
            items = sortedMarket.take(30),
            analystArticles = researchItems.take(20),
            isLoading = false,
            errorMessage = if (sortedMarket.isEmpty() && researchItems.isEmpty()) {
                "目前無法取得台股大盤新聞，請稍後再試"
            } else null
        )
    }

    private suspend fun fetchUsMarketIndexNews(symbol: String): StockNewsData = coroutineScope {
        val usIndex = UsMarketIndex.fromSymbol(symbol)
        val outlookQuery = when (usIndex) {
            UsMarketIndex.SP500 -> "S&P 500 analyst outlook forecast"
            UsMarketIndex.NASDAQ -> "Nasdaq tech stocks analyst outlook"
            UsMarketIndex.DOW -> "Dow Jones Wall Street strategist outlook"
            UsMarketIndex.SOX -> "Semiconductor stocks analyst outlook"
            null -> "US stock market analyst outlook"
        }
        val indexNewsDeferred = async {
            try {
                val json = api.searchSymbolJson(query = symbol, quotesCount = 0, newsCount = 25)
                parseYahooSearchNews(json, symbol, emptyMap(), emptyMap())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
        }
        val analystNewsDeferred = async {
            try {
                val json = api.searchSymbolJson(query = outlookQuery, quotesCount = 0, newsCount = 15)
                parseYahooSearchNews(json, symbol, emptyMap(), emptyMap())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList()
            }
        }
        val indexNews = indexNewsDeferred.await()
        val rawAnalyst = analystNewsDeferred.await()
        val seenNewsTitles = indexNews.map { it.title.lowercase() }.toHashSet()
        val analystArticles = rawAnalyst.filter { it.title.lowercase() !in seenNewsTitles }.ifEmpty { rawAnalyst }

        StockNewsData(
            symbol = symbol,
            items = indexNews.take(30),
            analystArticles = analystArticles.take(15),
            isLoading = false,
            errorMessage = if (indexNews.isEmpty() && analystArticles.isEmpty()) {
                "目前無法取得美股大盤新聞，請稍後再試"
            } else null
        )
    }

    suspend fun fetchTwStockNews(symbol: String): StockNewsData {
        val stockId = symbol.uppercase().trim().removeSuffix(".TW").removeSuffix(".TWO")
        try {
            val rssXml = api.getTwStockNewsRss(symbol)
            val rssItems = parseTwStockNewsRss(rssXml)
            if (rssItems.isNotEmpty()) {
                return StockNewsData(
                    symbol = symbol,
                    items = rssItems,
                    isLoading = false,
                    errorMessage = null
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Fall through to FinMind backup
        }

        // Fallback to FinMind TaiwanStockNews (recent ~30 days)
        if (stockId.isNotBlank()) {
            try {
                val startSec = currentEpochSeconds() - 30L * 86400L
                val startDate = formatEpochSecToDate(startSec, tzOffsetSec = 28800L)
                val finMindJson = api.getFinMindData("TaiwanStockNews", stockId, startDate)
                val finMindItems = parseFinMindStockNews(finMindJson, limit = 25)
                if (finMindItems.isNotEmpty()) {
                    return StockNewsData(
                        symbol = symbol,
                        items = finMindItems,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Ignore
            }
        }

        return StockNewsData(
            symbol = symbol,
            items = emptyList(),
            isLoading = false,
            errorMessage = "目前無法取得個股新聞，請稍後再試"
        )
    }

    suspend fun fetchNewsArticleContent(item: StockNewsItem): NewsArticleContent {
        return try {
            val html = api.getNewsArticleHtml(item.link)
            parseYahooNewsArticleHtml(
                html = html,
                fallbackTitle = item.title,
                fallbackTime = item.publishedAt,
                fallbackSummary = item.summary,
                url = item.link
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            val fallbackList = if (item.summary.isNotBlank()) listOf(item.summary) else emptyList()
            NewsArticleContent(
                url = item.link,
                title = item.title,
                source = item.source,
                publishedAt = item.publishedAt,
                paragraphs = fallbackList,
                isLoading = false,
                errorMessage = if (fallbackList.isEmpty()) "無法載入新聞全文，請點擊下方按鈕以瀏覽器開啟原文" else "暫無法載入全文，以下顯示摘要（可點擊開啟原文）"
            )
        }
    }

    internal fun parseYahooAnalysisHtml(html: String, symbol: String, ratingsLimit: Int = 20): AnalystInsightsData {
        val scriptRegex = Regex(
            """<script[^>]*data-url="[^"]*quoteSummary[^"]*"[^>]*>([\s\S]*?)</script>""",
            RegexOption.IGNORE_CASE
        )

        var quoteSummaryResult: JsonObject? = null
        for (match in scriptRegex.findAll(html)) {
            val outer = safeParseJson(match.groupValues[1].trim())?.jsonObject ?: continue
            val bodyStr = outer["body"]?.jsonPrimitive?.contentOrNull ?: continue
            val inner = safeParseJson(bodyStr)?.jsonObject ?: continue
            val res = inner["quoteSummary"]?.jsonObject
                ?.get("result")?.jsonArray
                ?.firstOrNull() as? JsonObject
            if (res != null && (res["recommendationTrend"] != null || res["financialData"] != null || res["upgradeDowngradeHistory"] != null || res["earningsTrend"] != null)) {
                quoteSummaryResult = res
                break
            }
        }

        // Fallback: if raw quoteSummary JSON was provided directly
        if (quoteSummaryResult == null) {
            val direct = safeParseJson(html)?.jsonObject
            quoteSummaryResult = direct?.get("quoteSummary")?.jsonObject
                ?.get("result")?.jsonArray
                ?.firstOrNull() as? JsonObject
        }

        if (quoteSummaryResult == null) {
            return AnalystInsightsData(
                symbol = symbol,
                isLoading = false,
                errorMessage = "目前查無此標的之分析師評級資料"
            )
        }

        fun extractRawDouble(obj: JsonObject?, key: String): Double? {
            val elem = obj?.get(key) ?: return null
            return when (elem) {
                is JsonObject -> elem["raw"]?.jsonPrimitive?.doubleOrNull
                is JsonPrimitive -> elem.doubleOrNull
                else -> null
            }?.takeIf { it.isFinite() }
        }

        fun extractRawInt(obj: JsonObject?, key: String): Int? {
            val elem = obj?.get(key) ?: return null
            return when (elem) {
                is JsonObject -> elem["raw"]?.jsonPrimitive?.intOrNull
                is JsonPrimitive -> elem.intOrNull
                else -> null
            }
        }

        // 1. Recommendation Trend (chronological: -3m -> -2m -> -1m -> 0m)
        val periodOrder = mapOf("-3m" to 0, "-2m" to 1, "-1m" to 2, "0m" to 3)
        val trendArray = quoteSummaryResult["recommendationTrend"]?.jsonObject
            ?.get("trend")?.jsonArray
        val trendPeriods = trendArray?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val period = obj["period"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (period.isBlank()) return@mapNotNull null
            AnalystTrendPeriod(
                period = period,
                strongBuy = extractRawInt(obj, "strongBuy") ?: 0,
                buy = extractRawInt(obj, "buy") ?: 0,
                hold = extractRawInt(obj, "hold") ?: 0,
                sell = extractRawInt(obj, "sell") ?: 0,
                strongSell = extractRawInt(obj, "strongSell") ?: 0
            )
        }?.sortedBy { periodOrder[it.period] ?: 99 }.orEmpty()

        // 2. Price Targets & Overall Consensus (financialData)
        val finData = quoteSummaryResult["financialData"]?.jsonObject
        val targetLow = extractRawDouble(finData, "targetLowPrice")?.takeIf { it > 0.0 }
        val targetMean = extractRawDouble(finData, "targetMeanPrice")?.takeIf { it > 0.0 }
        val targetMedian = extractRawDouble(finData, "targetMedianPrice")?.takeIf { it > 0.0 }
        val targetHigh = extractRawDouble(finData, "targetHighPrice")?.takeIf { it > 0.0 }
        val currentPrice = extractRawDouble(finData, "currentPrice")?.takeIf { it > 0.0 }
        val analystCount = extractRawInt(finData, "numberOfAnalystOpinions")?.takeIf { it > 0 }
        val recMean = extractRawDouble(finData, "recommendationMean")?.takeIf { it > 0.0 }
        val recKey = finData?.get("recommendationKey")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

        val targetSummary = if (
            targetLow != null || targetMean != null || targetHigh != null || recMean != null || recKey.isNotBlank()
        ) {
            AnalystTargetSummary(
                currentPrice = currentPrice,
                targetLow = targetLow,
                targetMean = targetMean,
                targetMedian = targetMedian,
                targetHigh = targetHigh,
                numberOfAnalysts = analystCount,
                recommendationMean = recMean,
                recommendationKey = recKey
            )
        } else {
            null
        }

        // 3. Recent Upgrade/Downgrade History
        val historyArray = quoteSummaryResult["upgradeDowngradeHistory"]?.jsonObject
            ?.get("history")?.jsonArray
        val recentRatings = historyArray?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val firm = obj["firm"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (firm.isBlank()) return@mapNotNull null
            val epochSec = obj["epochGradeDate"]?.jsonPrimitive?.longOrNull ?: 0L
            val dateStr = if (epochSec > 0L) {
                formatEpochSecToDate(epochSec, tzOffsetSec = 28800L).replace("-", "/")
            } else {
                ""
            }
            val action = obj["action"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
            val fromGrade = obj["fromGrade"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val toGrade = obj["toGrade"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val ptAction = obj["priceTargetAction"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val priorPt = extractRawDouble(obj, "priorPriceTarget")?.takeIf { it > 0.0 }
            val currPt = extractRawDouble(obj, "currentPriceTarget")?.takeIf { it > 0.0 }
            epochSec to AnalystRatingEvent(
                date = dateStr,
                firm = firm,
                action = action,
                fromGrade = fromGrade,
                toGrade = toGrade,
                priceTargetAction = ptAction,
                priorPriceTarget = priorPt,
                currentPriceTarget = currPt
            )
        }?.sortedByDescending { it.first }
            ?.take(ratingsLimit)
            ?.map { it.second }
            .orEmpty()

        // 4. Quarterly Consensus Estimates (earningsTrend: 0q = current quarter, +1q = next quarter)
        val qOrder = mapOf("0q" to 0, "+1q" to 1)
        val earningsTrendArray = quoteSummaryResult["earningsTrend"]?.jsonObject
            ?.get("trend")?.jsonArray
        val quarterlyEstimates = earningsTrendArray?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val period = obj["period"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (period != "0q" && period != "+1q") return@mapNotNull null
            val endDate = obj["endDate"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val label = if (endDate.length >= 7) {
                "${formatQuarterLabel(endDate)}估"
            } else {
                if (period == "0q") "本季估" else "下季估"
            }
            val epsObj = obj["earningsEstimate"]?.jsonObject
            val revObj = obj["revenueEstimate"]?.jsonObject
            val epsAvg = extractRawDouble(epsObj, "avg")
            val epsLow = extractRawDouble(epsObj, "low")
            val epsHigh = extractRawDouble(epsObj, "high")
            val epsAnalysts = extractRawInt(epsObj, "numberOfAnalysts")?.takeIf { it > 0 }
            val epsGrowthPct = (extractRawDouble(epsObj, "growth") ?: extractRawDouble(obj, "growth"))?.let { it * 100.0 }
            val revAvg = extractRawDouble(revObj, "avg")?.takeIf { it > 0.0 }
            val revLow = extractRawDouble(revObj, "low")?.takeIf { it > 0.0 }
            val revHigh = extractRawDouble(revObj, "high")?.takeIf { it > 0.0 }
            val revAnalysts = extractRawInt(revObj, "numberOfAnalysts")?.takeIf { it > 0 }
            val revGrowthPct = extractRawDouble(revObj, "growth")?.let { it * 100.0 }
            if (epsAvg == null && revAvg == null) return@mapNotNull null
            QuarterlyConsensusEstimate(
                period = period,
                endDate = endDate,
                label = label,
                epsAvg = epsAvg,
                epsLow = epsLow,
                epsHigh = epsHigh,
                epsAnalysts = epsAnalysts,
                epsGrowthPct = epsGrowthPct,
                revenueAvg = revAvg,
                revenueLow = revLow,
                revenueHigh = revHigh,
                revenueAnalysts = revAnalysts,
                revenueGrowthPct = revGrowthPct
            )
        }?.sortedBy { qOrder[it.period] ?: 99 }.orEmpty()

        val result = AnalystInsightsData(
            symbol = symbol,
            trendPeriods = trendPeriods,
            targetSummary = targetSummary,
            recentRatings = recentRatings,
            quarterlyEstimates = quarterlyEstimates,
            isLoading = false,
            errorMessage = null
        )
        return if (result.hasAnyData) {
            result
        } else {
            result.copy(errorMessage = "目前查無此標的之分析師評級資料")
        }
    }

    suspend fun fetchAnalystInsights(symbol: String): AnalystInsightsData {
        var htmlParsed: AnalystInsightsData? = null
        try {
            val html = api.getYahooAnalysisHtml(symbol)
            htmlParsed = parseYahooAnalysisHtml(html, symbol)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Fall through to direct quoteSummary fallback
        }

        if (htmlParsed != null && htmlParsed.hasAnyData && htmlParsed.quarterlyEstimates.isNotEmpty()) {
            return htmlParsed
        }

        val directParsed = try {
            val directJson = fetchYahooQuoteSummaryDirect(
                symbol = symbol,
                modules = "earningsTrend,financialData,recommendationTrend,upgradeDowngradeHistory"
            )
            if (!directJson.isNullOrBlank()) parseYahooAnalysisHtml(directJson, symbol) else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }

        if (htmlParsed == null && directParsed == null) {
            return AnalystInsightsData(
                symbol = symbol,
                isLoading = false,
                errorMessage = "暫時無法取得分析師看法，請稍後再試"
            )
        }
        if (htmlParsed == null) return directParsed!!
        if (directParsed == null) return htmlParsed

        val merged = AnalystInsightsData(
            symbol = symbol,
            trendPeriods = htmlParsed.trendPeriods.ifEmpty { directParsed.trendPeriods },
            targetSummary = htmlParsed.targetSummary ?: directParsed.targetSummary,
            recentRatings = htmlParsed.recentRatings.ifEmpty { directParsed.recentRatings },
            quarterlyEstimates = htmlParsed.quarterlyEstimates.ifEmpty { directParsed.quarterlyEstimates },
            isLoading = false,
            errorMessage = null
        )
        return if (merged.hasAnyData) {
            merged
        } else {
            merged.copy(errorMessage = "目前查無此標的之分析師評級資料")
        }
    }

    // --- Market Sectors Performance (台股上市 30 類股指數 / 美股 12 大類股 ETF) ---

    private val twSectorEntries: List<Pair<String, String>> = listOf(
        "t01" to "水泥",
        "t02" to "食品",
        "t03" to "塑膠",
        "t04" to "紡織纖維",
        "t05" to "電機機械",
        "t06" to "電器電纜",
        "t07" to "化學生技",
        "t08" to "玻璃陶瓷",
        "t09" to "造紙",
        "t10" to "鋼鐵",
        "t11" to "橡膠",
        "t12" to "汽車",
        "t13" to "電子工業",
        "t14" to "建材營造",
        "t15" to "航運",
        "t16" to "觀光餐旅",
        "t17" to "金融保險",
        "t18" to "貿易百貨",
        "t20" to "其他",
        "t21" to "化學",
        "t22" to "生技醫療",
        "t23" to "油電燃氣",
        "t24" to "半導體",
        "t25" to "電腦週邊",
        "t26" to "光電",
        "t27" to "通信網路",
        "t28" to "電子零組件",
        "t29" to "電子通路",
        "t30" to "資訊服務",
        "t31" to "其他電子"
    )

    private val twSectorNameByCode: Map<String, String> = twSectorEntries.toMap()

    private val twSectorExChQuery: String =
        twSectorEntries.joinToString("|") { (code, _) -> "tse_${code}.tw" }

    // TPEx (上櫃) 19 live sector indices verified on TWSE MIS
    private val twOtcSectorEntries: List<Pair<String, String>> = listOf(
        "o04" to "紡織纖維",
        "o05" to "電機機械",
        "o10" to "鋼鐵",
        "o13" to "電子工業",
        "o14" to "建材營造",
        "o15" to "航運",
        "o16" to "觀光餐旅",
        "o20" to "其他",
        "o21" to "化學",
        "o22" to "生技醫療",
        "o24" to "半導體",
        "o25" to "電腦週邊",
        "o26" to "光電",
        "o27" to "通信網路",
        "o28" to "電子零組件",
        "o29" to "電子通路",
        "o30" to "資訊服務",
        "o31" to "其他電子",
        "o32" to "文化創意"
    )

    private val twOtcSectorNameByCode: Map<String, String> = twOtcSectorEntries.toMap()

    private val twOtcSectorExChQuery: String =
        twOtcSectorEntries.joinToString("|") { (code, _) -> "otc_${code}.tw" }

    private val usSectorEtfs: List<Pair<String, String>> = listOf(
        "XLK" to "科技",
        "SMH" to "半導體",
        "XLF" to "金融",
        "XLV" to "醫療保健",
        "XLY" to "非必需消費",
        "XLC" to "通訊服務",
        "XLI" to "工業",
        "XLP" to "必需消費",
        "XLE" to "能源",
        "XLU" to "公用事業",
        "XLRE" to "房地產",
        "XLB" to "原材料"
    )

    private val sectorsCache = mutableMapOf<SectorBoard, Pair<Long, MarketSectorsData>>()
    private val sectorsCacheTtlSec: Long = 60L

    internal fun parseTwSectorsMisJson(
        jsonStr: String,
        board: SectorBoard = SectorBoard.TW_LISTED
    ): MarketSectorsData {
        val boardLabel = if (board == SectorBoard.TW_OTC) "上櫃" else "上市"
        val nameLookup = if (board == SectorBoard.TW_OTC) twOtcSectorNameByCode else twSectorNameByCode
        val parsed = safeParseJson(jsonStr)?.jsonObject
        val msgArray = parsed?.get("msgArray")?.jsonArray
            ?: return MarketSectorsData(
                isTwMarket = true,
                board = board,
                isLoading = false,
                errorMessage = "暫時無法取得台股${boardLabel}類股漲跌資料"
            )

        var latestTime = ""
        val items = mutableListOf<SectorPerformanceItem>()
        for (elem in msgArray) {
            val obj = elem as? JsonObject ?: continue
            val code = obj["c"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
            if (code.isBlank()) continue

            val prevClose = obj["y"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: continue
            val zPrice = obj["z"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 }
            val oPrice = obj["o"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 }
            val price = zPrice ?: oPrice ?: prevClose
            val change = price - prevClose
            val pct = (change / prevClose) * 100.0

            val rawName = obj["n"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .removePrefix("櫃買")
                .removeSuffix("業類指數")
                .removeSuffix("類指數")
                .removeSuffix("指數")
                .trim()
            val cleanName = nameLookup[code] ?: rawName.ifBlank { code.uppercase() }

            val tStr = obj["t"]?.jsonPrimitive?.contentOrNull
            val tlong = obj["tlong"]?.jsonPrimitive?.longOrNull
            val formattedTime = formatTwMisTime(tStr, tlong)
            if (formattedTime.isNotBlank() && formattedTime > latestTime) {
                latestTime = formattedTime
            }

            items.add(
                SectorPerformanceItem(
                    code = code.uppercase(),
                    name = cleanName,
                    price = price,
                    change = change,
                    percentChange = pct
                )
            )
        }

        val sorted = items.sortedByDescending { it.percentChange }
        return MarketSectorsData(
            isTwMarket = true,
            board = board,
            sectors = sorted,
            lastUpdated = latestTime,
            isLoading = false,
            errorMessage = if (sorted.isEmpty()) "暫無${boardLabel}類股漲跌資料" else null
        )
    }

    internal fun parseUsSectorChartItem(
        jsonStr: String,
        symbol: String,
        name: String
    ): Pair<SectorPerformanceItem, String>? {
        val chartObj = safeParseJson(jsonStr)?.jsonObject
            ?.get("chart")?.jsonObject
            ?.get("result")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?: return null
        val meta = chartObj["meta"]?.jsonObject ?: return null

        val prevClose = (meta["chartPreviousClose"]?.jsonPrimitive?.doubleOrNull
            ?: meta["previousClose"]?.jsonPrimitive?.doubleOrNull)
            ?.takeIf { it > 0.0 }
            ?: return null

        val closes = chartObj["indicators"]?.jsonObject
            ?.get("quote")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("close")?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.doubleOrNull?.takeIf { v -> v > 0.0 } }
            .orEmpty()

        val price = meta["regularMarketPrice"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
            ?: closes.lastOrNull()
            ?: prevClose

        val change = price - prevClose
        val pct = (change / prevClose) * 100.0
        val regTime = meta["regularMarketTime"]?.jsonPrimitive?.longOrNull ?: 0L
        val tzOffset = meta["gmtoffset"]?.jsonPrimitive?.longOrNull ?: -14400L
        val timeStr = if (regTime > 0L) formatEpochSecToHHmm(regTime, tzOffset) else ""

        return SectorPerformanceItem(
            code = symbol,
            name = name,
            price = price,
            change = change,
            percentChange = pct
        ) to timeStr
    }

    suspend fun fetchMarketSectors(isTwMarket: Boolean, forceRefresh: Boolean = false): MarketSectorsData {
        return fetchMarketSectors(
            board = if (isTwMarket) SectorBoard.TW_LISTED else SectorBoard.US_SECTORS,
            forceRefresh = forceRefresh
        )
    }

    suspend fun fetchMarketSectors(board: SectorBoard, forceRefresh: Boolean = false): MarketSectorsData {
        val now = currentEpochSeconds()
        val cached = sectorsCache[board]
        if (!forceRefresh && cached != null && (now - cached.first) < sectorsCacheTtlSec && cached.second.sectors.isNotEmpty()) {
            return cached.second
        }

        return try {
            val result = when (board) {
                SectorBoard.TW_LISTED -> {
                    val json = api.getTwseRealtime(twSectorExChQuery)
                    parseTwSectorsMisJson(json, board = SectorBoard.TW_LISTED)
                }
                SectorBoard.TW_OTC -> {
                    val json = api.getTwseRealtime(twOtcSectorExChQuery)
                    parseTwSectorsMisJson(json, board = SectorBoard.TW_OTC)
                }
                SectorBoard.US_SECTORS -> {
                    coroutineScope {
                        val fetched = usSectorEtfs.map { (sym, name) ->
                            async {
                                try {
                                    val json = api.getChart(sym, range = "1d", interval = "1d")
                                    parseUsSectorChartItem(json, sym, name)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    null
                                }
                            }
                        }.awaitAll().filterNotNull()

                        val latestTime = fetched.map { it.second }.filter { it.isNotBlank() }.maxOrNull().orEmpty()
                        val sorted = fetched.map { it.first }.sortedByDescending { it.percentChange }
                        MarketSectorsData(
                            isTwMarket = false,
                            board = SectorBoard.US_SECTORS,
                            sectors = sorted,
                            lastUpdated = latestTime,
                            isLoading = false,
                            errorMessage = if (sorted.isEmpty()) "暫時無法取得美股類股漲跌資料" else null
                        )
                    }
                }
            }

            if (result.sectors.isNotEmpty()) {
                sectorsCache[board] = now to result
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            cached?.second ?: MarketSectorsData(
                isTwMarket = board.isTwMarket,
                board = board,
                isLoading = false,
                errorMessage = "暫時無法取得${board.label}漲跌資料"
            )
        }
    }

    private val hotStocksCache = mutableMapOf<Boolean, Pair<Long, List<HotStockCandidate>>>()

    suspend fun fetchHotStocks(
        isTwMarket: Boolean,
        limit: Int = 12,
        forceRefresh: Boolean = false
    ): List<HotStockCandidate> {
        val now = currentEpochSeconds()
        val cached = hotStocksCache[isTwMarket]
        if (!forceRefresh && cached != null && (now - cached.first) <= 900L && cached.second.isNotEmpty()) {
            return cached.second.take(limit)
        }

        val merged = coroutineScope {
            if (isTwMarket) {
                val twseDeferred = async {
                    try {
                        parseTwseTopVolumeStocks(api.getTwseTopVolumeStocks())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        emptyList()
                    }
                }
                val trendingDeferred = async {
                    try {
                        parseYahooTrendingSymbols(api.getYahooTrending("TW", count = 18), isTwMarket = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        emptyList()
                    }
                }
                mergeHotStockCandidates(
                    primary = twseDeferred.await(),
                    secondary = trendingDeferred.await(),
                    isTwMarket = true,
                    limit = limit
                )
            } else {
                val activesDeferred = async {
                    try {
                        parseYahooMostActivesSymbols(api.getYahooMostActives(count = 18))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        emptyList()
                    }
                }
                val trendingDeferred = async {
                    try {
                        parseYahooTrendingSymbols(api.getYahooTrending("US", count = 18), isTwMarket = false)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        emptyList()
                    }
                }
                mergeHotStockCandidates(
                    primary = activesDeferred.await(),
                    secondary = trendingDeferred.await(),
                    isTwMarket = false,
                    limit = limit
                )
            }
        }
        if (merged.isNotEmpty()) {
            hotStocksCache[isTwMarket] = now to merged
        }
        return merged.take(limit)
    }

    private suspend fun fetchRadarItemForSymbol(
        symbol: String,
        isTwMarket: Boolean,
        existingQuote: StockQuote?,
        fallbackName: String?,
        sources: Set<RadarSource>,
        hotReason: String?,
        holdingPosition: StockPositionSummary?,
        horizon: TradeSignalHorizon,
        riskProfile: PositionRiskProfile
    ): RadarScanItem? {
        return try {
            val needFreshQuote = existingQuote == null || existingQuote.currentPrice <= 0.0
            val (jsonStr, oneDayJsonStr) = coroutineScope {
                val histDeferred = async { api.getChart(symbol, range = "2y", interval = "1d") }
                val oneDayDeferred = if (needFreshQuote) {
                    async { runCatching { api.getChart(symbol, range = "1d", interval = "1d") }.getOrNull() }
                } else {
                    null
                }
                histDeferred.await() to oneDayDeferred?.await()
            }
            val result = safeParseJson(jsonStr)?.jsonObject
                ?.get("chart")?.jsonObject
                ?.get("result")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?: return null
            val meta = result["meta"]?.jsonObject
            val tzOffset = meta?.get("gmtoffset")?.jsonPrimitive?.longOrNull
                ?: if (isTwMarket) 28800L else -18000L

            val timestampsArr = result["timestamp"]?.jsonArray ?: emptyList()
            val quoteObj = result["indicators"]?.jsonObject
                ?.get("quote")?.jsonArray
                ?.firstOrNull()?.jsonObject
            val openArr = quoteObj?.get("open")?.jsonArray ?: emptyList()
            val highArr = quoteObj?.get("high")?.jsonArray ?: emptyList()
            val lowArr = quoteObj?.get("low")?.jsonArray ?: emptyList()
            val closeArr = quoteObj?.get("close")?.jsonArray ?: emptyList()
            val volumeArr = quoteObj?.get("volume")?.jsonArray ?: emptyList()

            val timestamps = mutableListOf<Long>()
            val opens = mutableListOf<Double>()
            val highs = mutableListOf<Double>()
            val lows = mutableListOf<Double>()
            val closes = mutableListOf<Double>()
            val volumes = mutableListOf<Double>()

            val oneDayMeta = oneDayJsonStr?.let { raw ->
                safeParseJson(raw)?.jsonObject
                    ?.get("chart")?.jsonObject
                    ?.get("result")?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("meta")?.jsonObject
            }
            val metaPrice = oneDayMeta?.get("regularMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
                ?: meta?.get("regularMarketPrice")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
            // Never use 6mo chartPreviousClose (which is 6 months ago!); use 1d meta previousClose / chartPreviousClose instead.
            val oneDayPrevClose = oneDayMeta?.get("previousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
                ?: oneDayMeta?.get("chartPreviousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
                ?: existingQuote?.previousClose?.toDouble()?.takeIf { it.isFinite() && it > 0.0 }
                ?: meta?.get("previousClose")?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
            val metaName = oneDayMeta?.get("shortName")?.jsonPrimitive?.contentOrNull
                ?: oneDayMeta?.get("longName")?.jsonPrimitive?.contentOrNull
                ?: meta?.get("shortName")?.jsonPrimitive?.contentOrNull
                ?: meta?.get("longName")?.jsonPrimitive?.contentOrNull

            val count = minOf(timestampsArr.size, closeArr.size)
            for (i in 0 until count) {
                val ts = timestampsArr[i].jsonPrimitive.longOrNull ?: continue
                // Backfill Yahoo's occasional missing yesterday bar (close = null during intraday) with official 1d previousClose
                val close = (closeArr[i].jsonPrimitive.doubleOrNull
                    ?: if (i == count - 2) oneDayPrevClose else null)
                    ?: continue
                if (!close.isFinite() || close <= 0.0) continue
                val open = if (i < openArr.size) openArr[i].jsonPrimitive.doubleOrNull?.takeIf { it > 0.0 } ?: close else close
                val high = if (i < highArr.size) highArr[i].jsonPrimitive.doubleOrNull?.takeIf { it > 0.0 } ?: close else close
                val low = if (i < lowArr.size) lowArr[i].jsonPrimitive.doubleOrNull?.takeIf { it > 0.0 } ?: close else close
                val vol = if (i < volumeArr.size) volumeArr[i].jsonPrimitive.doubleOrNull ?: 0.0 else 0.0
                timestamps.add(ts)
                opens.add(open)
                highs.add(maxOf(high, open, close))
                lows.add(minOf(low, open, close))
                closes.add(close)
                volumes.add(vol)
            }

            val techPoints = computeTechnicalPoints(
                timestamps = timestamps,
                closes = closes,
                volumes = volumes,
                isTwMarket = isTwMarket,
                tzOffsetSec = tzOffset,
                opens = opens,
                highs = highs,
                lows = lows
            )
            if (techPoints.size < 10) return null

            val effectiveQuote = existingQuote?.takeIf { it.currentPrice > 0.0 } ?: run {
                val regPrice = metaPrice ?: closes.lastOrNull() ?: return null
                val prevClose = resolveQuotePreviousClose(
                    realtimeTwPrevClose = null,
                    metaPreviousClose = oneDayPrevClose,
                    metaChartPreviousClose = null,
                    filteredHistoryCloses = closes,
                    regularPrice = regPrice
                )
                val diff = regPrice - prevClose
                val pct = if (prevClose > 0.0) (diff / prevClose) * 100.0 else 0.0
                StockQuote(
                    currentPrice = regPrice,
                    change = round(diff * 100.0) / 100.0,
                    percentChange = round(pct * 100.0) / 100.0,
                    dayHigh = null,
                    dayLow = null,
                    afterHoursPrice = null,
                    afterHoursChange = null,
                    afterHoursPercentChange = null,
                    afterHoursTime = null,
                    lastUpdated = "",
                    chartPoints = emptyList(),
                    chartTimestamps = emptyList(),
                    chartVolumes = emptyList(),
                    previousClose = prevClose.toFloat(),
                    backtestProbability = 0.5f,
                    backtestReturn = 0f,
                    hasBacktestData = false,
                    companyName = fallbackName ?: metaName
                )
            }

            val resolvedName = when {
                isTwMarket -> {
                    val twName = getTwNameMap(8)[symbol.uppercase().trim()]
                    if (!twName.isNullOrBlank()) twName
                    else fallbackName?.takeIf { it.isNotBlank() }
                        ?: effectiveQuote.companyName?.takeIf { it.isNotBlank() }
                        ?: symbol
                }
                else -> fallbackName?.takeIf { it.isNotBlank() }
                    ?: usCompanyNameMap[symbol.uppercase().trim()]
                    ?: effectiveQuote.companyName?.takeIf { it.isNotBlank() }
                    ?: metaName?.takeIf { it.isNotBlank() }
                    ?: symbol
            }

            evaluateRadarScanItem(
                symbol = symbol,
                displayName = resolvedName,
                isTwMarket = isTwMarket,
                quote = effectiveQuote,
                technicalPoints = techPoints,
                sources = sources,
                hotReason = hotReason,
                holdingPosition = holdingPosition,
                horizon = horizon,
                riskProfile = riskProfile
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun scanSignalRadar(
        market: String,
        watchlistSymbols: List<String>,
        existingQuotes: Map<String, StockQuote?> = emptyMap(),
        positionsBySymbol: Map<String, StockPositionSummary> = emptyMap(),
        includeHotStocks: Boolean = true,
        horizon: TradeSignalHorizon = TradeSignalHorizon.SHORT,
        riskProfile: PositionRiskProfile = PositionRiskProfile.BALANCED,
        forceRefreshHotList: Boolean = false,
        onProgress: (String) -> Unit = {}
    ): SignalRadarSnapshot {
        val isTw = market.equals("TW", ignoreCase = true)
        onProgress(if (includeHotStocks) "正在取得${if (isTw) "台股" else "美股"}熱門股清單…" else "正在準備名片清單掃描…")

        val hotCandidates = if (includeHotStocks) {
            fetchHotStocks(isTwMarket = isTw, limit = 12, forceRefresh = forceRefreshHotList)
        } else {
            emptyList()
        }

        data class ScanTarget(
            val symbol: String,
            val sources: MutableSet<RadarSource>,
            var fallbackName: String? = null,
            var hotReason: String? = null
        )

        val targets = LinkedHashMap<String, ScanTarget>()
        // 1. Open holdings first
        positionsBySymbol.values.filter { it.isOpen }.forEach { pos ->
            val sym = pos.symbol.uppercase().trim()
            if (sym.isNotBlank() && !isMarketIndexSymbol(sym)) {
                targets.getOrPut(sym) { ScanTarget(sym, mutableSetOf()) }.sources.add(RadarSource.HOLDING)
            }
        }
        // 2. Watchlist (個股名片清單)
        watchlistSymbols.forEach { raw ->
            val sym = raw.uppercase().trim()
            if (sym.isNotBlank() && !isMarketIndexSymbol(sym)) {
                targets.getOrPut(sym) { ScanTarget(sym, mutableSetOf()) }.sources.add(RadarSource.WATCHLIST)
            }
        }
        // 3. Hot stocks
        hotCandidates.forEach { cand ->
            val sym = cand.symbol.uppercase().trim()
            if (sym.isNotBlank() && !isMarketIndexSymbol(sym)) {
                val entry = targets.getOrPut(sym) { ScanTarget(sym, mutableSetOf()) }
                entry.sources.add(RadarSource.HOT)
                if (entry.fallbackName.isNullOrBlank() && !cand.name.isNullOrBlank()) {
                    entry.fallbackName = cand.name
                }
                if (entry.hotReason == null) {
                    entry.hotReason = cand.hotReason
                }
            }
        }

        val targetList = targets.values.toList()
        val total = targetList.size
        val results = mutableListOf<RadarScanItem>()
        var done = 0

        for (chunk in targetList.chunked(4)) {
            val batch = coroutineScope {
                chunk.map { target ->
                    async {
                        val normPosKey = normalizePortfolioSymbol(target.symbol, market)
                        val pos = positionsBySymbol[target.symbol] ?: positionsBySymbol[normPosKey]
                        fetchRadarItemForSymbol(
                            symbol = target.symbol,
                            isTwMarket = isTw,
                            existingQuote = existingQuotes[target.symbol],
                            fallbackName = target.fallbackName,
                            sources = target.sources.toSet(),
                            hotReason = target.hotReason,
                            holdingPosition = pos,
                            horizon = horizon,
                            riskProfile = riskProfile
                        )
                    }
                }.awaitAll().filterNotNull()
            }
            results.addAll(batch)
            done += chunk.size
            onProgress("已掃描 $done / $total 檔標的…")
        }

        val nowSec = currentEpochSeconds()
        val timeLabel = formatEpochSecToHHmm(nowSec, tzOffsetSec = 28800L)

        val triggered = results
            .filter { item ->
                if (item.alertType == RadarAlertType.NONE) return@filter false
                // Unlisted hot stocks (not in Watchlist / Holdings) only alert on buy / day-trade-buy opportunities
                if (!item.isInWatchlist) {
                    item.alertType == RadarAlertType.BUY_TRIGGERED || item.alertType == RadarAlertType.DAY_TRADE_BUY
                } else {
                    true
                }
            }
            .sortedWith(
                compareByDescending<RadarScanItem> { it.alertType.priority }
                    .thenByDescending { if (it.isHolding) 2 else if (it.isInWatchlist) 1 else 0 }
                    .thenByDescending { it.recommendScore }
            )

        val hotRecs = results
            .filter { RadarSource.HOT in it.sources && it.hasBuyOrDayTradeOpportunity }
            .sortedWith(
                compareByDescending<RadarScanItem> { it.alertType.priority }
                    .thenByDescending { it.opportunityTags.size }
                    .thenByDescending { it.recommendScore }
            )

        val watchlistScan = results
            .filter { it.isInWatchlist }
            .sortedWith(
                compareByDescending<RadarScanItem> { it.alertType.priority }
                    .thenByDescending { if (it.isHolding) 1 else 0 }
                    .thenByDescending { it.recommendScore }
            )

        return SignalRadarSnapshot(
            market = if (isTw) "TW" else "US",
            scannedAtEpochSec = nowSec,
            scannedAtLabel = timeLabel,
            triggeredAlerts = triggered,
            hotRecommendations = hotRecs,
            watchlistItems = watchlistScan,
            isLoading = false,
            progressText = "",
            errorMessage = if (results.isEmpty() && total > 0) "目前無法取得掃描資料，請稍後重試" else null
        )
    }
}
