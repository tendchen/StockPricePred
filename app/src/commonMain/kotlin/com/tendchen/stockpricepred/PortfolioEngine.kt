package com.tendchen.stockpricepred

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

@Serializable
enum class TradeType {
    BUY,
    SELL
}

enum class PortfolioCostMethod(val label: String, val shortLabel: String) {
    NET_BREAKEVEN("淨投入／回本均價（攤平法）", "淨投入均價"),
    WEIGHTED_AVERAGE("移動加權平均（券商帳面）", "加權均價")
}

data class SellTransactionOutcome(
    val txId: String,
    val sellQty: Double,
    val avgCostAtSell: Double,
    val proceeds: Double,
    val realizedPnl: Double,
    val realizedReturnPct: Double
)

@Serializable
data class TradeTransaction(
    val id: String,
    val market: String,
    val symbol: String,
    val type: TradeType,
    val date: String, // YYYY-MM-DD
    val price: Double,
    val shares: Double,
    val fee: Double = 0.0,
    val note: String = "",
    val createdAtEpochSec: Long = 0L
)

data class StockPositionSummary(
    val symbol: String,
    val market: String,
    val holdingShares: Double,
    val averageCost: Double,
    val investedCost: Double,
    val totalBoughtCost: Double,
    val totalSoldProceeds: Double,
    val currentPrice: Double,
    val previousClose: Double,
    val hasLiveQuote: Boolean,
    val marketValue: Double,
    val unrealizedPnl: Double,
    val unrealizedReturnPct: Double,
    val realizedPnl: Double,
    val cumulativePnl: Double,
    val cumulativeReturnPct: Double,
    val dailyPnl: Double,
    val dailyReturnPct: Double,
    val transactionCount: Int,
    val weightPct: Double = 0.0,
    val bookAverageCost: Double = averageCost,
    val breakevenAverageCost: Double = averageCost,
    val bookUnrealizedPnl: Double = unrealizedPnl
) {
    val isOpen: Boolean get() = holdingShares > PORTFOLIO_EPSILON
}

data class PortfolioSummary(
    val market: String,
    val totalInvestedCost: Double,
    val totalCumulativeBoughtCost: Double,
    val totalMarketValue: Double,
    val totalUnrealizedPnl: Double,
    val totalUnrealizedReturnPct: Double,
    val totalRealizedPnl: Double,
    val totalCumulativePnl: Double,
    val totalCumulativeReturnPct: Double,
    val totalDailyPnl: Double,
    val totalDailyReturnPct: Double,
    val openPositions: List<StockPositionSummary>,
    val closedPositions: List<StockPositionSummary>,
    val positionsBySymbol: Map<String, StockPositionSummary>,
    val allQuotesLoaded: Boolean,
    val costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN,
    val sellOutcomesByTxId: Map<String, SellTransactionOutcome> = emptyMap()
) {
    val hasAnyTransactions: Boolean get() = openPositions.isNotEmpty() || closedPositions.isNotEmpty()
}

internal const val PORTFOLIO_EPSILON = 1e-8

private val portfolioJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal fun serializeTradeTransactions(transactions: List<TradeTransaction>): String {
    return try {
        portfolioJson.encodeToString(transactions)
    } catch (_: Throwable) {
        "[]"
    }
}

internal fun deserializeTradeTransactions(raw: String): List<TradeTransaction> {
    if (raw.isBlank()) return emptyList()
    return try {
        portfolioJson.decodeFromString<List<TradeTransaction>>(raw)
    } catch (_: Throwable) {
        emptyList()
    }
}

internal fun normalizePortfolioSymbol(raw: String, market: String): String {
    val trimmed = raw.trim().uppercase()
    if (trimmed.isEmpty()) return ""
    return if (market.equals("TW", ignoreCase = true) &&
        !trimmed.endsWith(".TW") &&
        !trimmed.endsWith(".TWO") &&
        trimmed.all { it.isDigit() }
    ) {
        "$trimmed.TW"
    } else {
        trimmed
    }
}

internal fun isValidTradeDate(date: String): Boolean {
    val parts = date.trim().split("-")
    if (parts.size != 3) return false
    if (parts[0].length != 4 || parts[1].length != 2 || parts[2].length != 2) return false
    val y = parts[0].toIntOrNull() ?: return false
    val m = parts[1].toIntOrNull() ?: return false
    val d = parts[2].toIntOrNull() ?: return false
    if (y !in 1990..2100 || m !in 1..12) return false
    val isLeap = (y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)
    val maxDay = when (m) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeap) 29 else 28
        else -> return false
    }
    return d in 1..maxDay
}

internal fun portfolioDateStringFromEpochSec(epochSec: Long, tzOffsetSec: Long = 28800L): String {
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

internal fun todayPortfolioDate(offsetDays: Int = 0): String {
    return portfolioDateStringFromEpochSec(currentEpochSeconds() + offsetDays * 86400L, tzOffsetSec = 28800L)
}

/**
 * Calculates position cost basis (supporting both Net-Cost Breakeven and Moving Weighted Average),
 * per-sell realized P&L, unrealized/realized/cumulative P&L, and exact intraday (daily) P&L
 * for all symbols in a given market ("US" or "TW").
 *
 * Daily P&L accounts for same-day buys & sells accurately:
 *   dailyPnl = (currentValue + todaySellProceeds) - (startOfDayShares * prevClose + todayBuyCost)
 */
internal fun calculatePortfolioSummary(
    market: String,
    transactions: List<TradeTransaction>,
    quotes: Map<String, StockQuote?>,
    todayDate: String,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN
): PortfolioSummary {
    val marketTxs = transactions.filter { it.market.equals(market, ignoreCase = true) }
    if (marketTxs.isEmpty()) {
        return PortfolioSummary(
            market = market,
            totalInvestedCost = 0.0,
            totalCumulativeBoughtCost = 0.0,
            totalMarketValue = 0.0,
            totalUnrealizedPnl = 0.0,
            totalUnrealizedReturnPct = 0.0,
            totalRealizedPnl = 0.0,
            totalCumulativePnl = 0.0,
            totalCumulativeReturnPct = 0.0,
            totalDailyPnl = 0.0,
            totalDailyReturnPct = 0.0,
            openPositions = emptyList(),
            closedPositions = emptyList(),
            positionsBySymbol = emptyMap(),
            allQuotesLoaded = true,
            costMethod = costMethod,
            sellOutcomesByTxId = emptyMap()
        )
    }

    val groupedBySymbol = marketTxs.groupBy { normalizePortfolioSymbol(it.symbol, market) }
    val rawPositions = mutableListOf<StockPositionSummary>()
    val sellOutcomesByTxId = mutableMapOf<String, SellTransactionOutcome>()
    var totalDailyBase = 0.0
    var allQuotesLoaded = true

    for ((symbol, symbolTxs) in groupedBySymbol) {
        if (symbol.isBlank()) continue
        // Chronological order: date ASC, BUY before SELL on same day, then creation order
        val ordered = symbolTxs.sortedWith(
            compareBy<TradeTransaction> { it.date }
                .thenBy { if (it.type == TradeType.BUY) 0 else 1 }
                .thenBy { it.createdAtEpochSec }
                .thenBy { it.id }
        )

        var holdingShares = 0.0
        var bookCostBasis = 0.0
        var cycleNetCost = 0.0
        var cycleBoughtCost = 0.0
        var realizedPnl = 0.0
        var totalBoughtCost = 0.0
        var totalSoldProceeds = 0.0

        var startOfDayShares = 0.0
        var todayBuyCost = 0.0
        var todaySellProceeds = 0.0

        for (tx in ordered) {
            val qty = tx.shares.coerceAtLeast(0.0)
            val price = tx.price.coerceAtLeast(0.0)
            val fee = tx.fee.coerceAtLeast(0.0)
            if (qty <= PORTFOLIO_EPSILON || price <= 0.0) continue

            val isBeforeToday = tx.date < todayDate
            val isToday = tx.date == todayDate

            when (tx.type) {
                TradeType.BUY -> {
                    val txCost = qty * price + fee
                    holdingShares += qty
                    bookCostBasis += txCost
                    cycleNetCost += txCost
                    cycleBoughtCost += txCost
                    totalBoughtCost += txCost
                    if (isBeforeToday) {
                        startOfDayShares += qty
                    } else if (isToday) {
                        todayBuyCost += txCost
                    }
                }

                TradeType.SELL -> {
                    val sellQty = minOf(qty, holdingShares)
                    if (sellQty > PORTFOLIO_EPSILON) {
                        val avgBeforeSell = if (holdingShares > PORTFOLIO_EPSILON) bookCostBasis / holdingShares else 0.0
                        val costRemoved = avgBeforeSell * sellQty
                        val proceeds = sellQty * price - fee
                        val txRealizedPnl = proceeds - costRemoved
                        val txRealizedReturnPct = if (costRemoved > PORTFOLIO_EPSILON) {
                            (txRealizedPnl / costRemoved) * 100.0
                        } else {
                            0.0
                        }
                        sellOutcomesByTxId[tx.id] = SellTransactionOutcome(
                            txId = tx.id,
                            sellQty = sellQty,
                            avgCostAtSell = avgBeforeSell,
                            proceeds = proceeds,
                            realizedPnl = txRealizedPnl,
                            realizedReturnPct = txRealizedReturnPct
                        )
                        realizedPnl += txRealizedPnl
                        holdingShares -= sellQty
                        if (holdingShares <= PORTFOLIO_EPSILON) {
                            holdingShares = 0.0
                            bookCostBasis = 0.0
                            cycleNetCost = 0.0
                            cycleBoughtCost = 0.0
                        } else {
                            bookCostBasis = (bookCostBasis - costRemoved).coerceAtLeast(0.0)
                            cycleNetCost -= proceeds
                        }
                        totalSoldProceeds += proceeds
                        if (isBeforeToday) {
                            startOfDayShares = (startOfDayShares - sellQty).coerceAtLeast(0.0)
                        } else if (isToday) {
                            todaySellProceeds += proceeds
                        }
                    }
                }
            }
        }

        val isOpen = holdingShares > PORTFOLIO_EPSILON
        val bookAverageCost = if (isOpen) bookCostBasis / holdingShares else 0.0
        val breakevenAverageCost = if (isOpen) cycleNetCost / holdingShares else 0.0
        val averageCost = when (costMethod) {
            PortfolioCostMethod.NET_BREAKEVEN -> breakevenAverageCost
            PortfolioCostMethod.WEIGHTED_AVERAGE -> bookAverageCost
        }
        val investedCost = if (isOpen) {
            when (costMethod) {
                PortfolioCostMethod.NET_BREAKEVEN -> cycleNetCost
                PortfolioCostMethod.WEIGHTED_AVERAGE -> bookCostBasis
            }
        } else {
            0.0
        }

        val quote = quotes[symbol]
        val hasLiveQuote = quote != null && quote.currentPrice > 0.0
        if (isOpen && !hasLiveQuote) {
            allQuotesLoaded = false
        }

        val currentPrice = if (hasLiveQuote) quote.currentPrice else bookAverageCost
        val prevClose = when {
            hasLiveQuote && quote.previousClose > 0f -> quote.previousClose.toDouble()
            hasLiveQuote -> (quote.currentPrice - quote.change).takeIf { it > 0.0 } ?: quote.currentPrice
            else -> currentPrice
        }

        val marketValue = holdingShares * currentPrice
        val bookUnrealizedPnl = if (isOpen) marketValue - bookCostBasis else 0.0
        val unrealizedPnl = if (isOpen) {
            when (costMethod) {
                PortfolioCostMethod.NET_BREAKEVEN -> marketValue - cycleNetCost
                PortfolioCostMethod.WEIGHTED_AVERAGE -> bookUnrealizedPnl
            }
        } else {
            0.0
        }
        val unrealizedReturnPct = if (isOpen) {
            val denom = if (investedCost > PORTFOLIO_EPSILON) investedCost else cycleBoughtCost
            if (denom > PORTFOLIO_EPSILON) (unrealizedPnl / denom) * 100.0 else 0.0
        } else {
            0.0
        }
        val cumulativePnl = bookUnrealizedPnl + realizedPnl
        val cumulativeReturnPct = if (totalBoughtCost > PORTFOLIO_EPSILON) (cumulativePnl / totalBoughtCost) * 100.0 else 0.0

        val dailyBase = startOfDayShares * prevClose + todayBuyCost
        val dailyPnl = if (hasLiveQuote || todaySellProceeds > 0.0) {
            val endOfDayValue = if (hasLiveQuote) marketValue else (holdingShares * prevClose)
            (endOfDayValue + todaySellProceeds) - dailyBase
        } else {
            0.0
        }
        val dailyReturnPct = if (dailyBase > PORTFOLIO_EPSILON) (dailyPnl / dailyBase) * 100.0 else 0.0
        if (dailyBase > PORTFOLIO_EPSILON) {
            totalDailyBase += dailyBase
        }

        rawPositions.add(
            StockPositionSummary(
                symbol = symbol,
                market = market,
                holdingShares = holdingShares,
                averageCost = averageCost,
                investedCost = investedCost,
                totalBoughtCost = totalBoughtCost,
                totalSoldProceeds = totalSoldProceeds,
                currentPrice = currentPrice,
                previousClose = prevClose,
                hasLiveQuote = hasLiveQuote,
                marketValue = marketValue,
                unrealizedPnl = unrealizedPnl,
                unrealizedReturnPct = unrealizedReturnPct,
                realizedPnl = realizedPnl,
                cumulativePnl = cumulativePnl,
                cumulativeReturnPct = cumulativeReturnPct,
                dailyPnl = dailyPnl,
                dailyReturnPct = dailyReturnPct,
                transactionCount = ordered.size,
                bookAverageCost = bookAverageCost,
                breakevenAverageCost = breakevenAverageCost,
                bookUnrealizedPnl = bookUnrealizedPnl
            )
        )
    }

    val totalMarketValue = rawPositions.sumOf { it.marketValue }
    val positionsWithWeights = rawPositions.map { pos ->
        val weight = if (totalMarketValue > PORTFOLIO_EPSILON && pos.isOpen) {
            (pos.marketValue / totalMarketValue) * 100.0
        } else {
            0.0
        }
        pos.copy(weightPct = weight)
    }

    val openPositions = positionsWithWeights
        .filter { it.isOpen }
        .sortedByDescending { it.marketValue }
    val closedPositions = positionsWithWeights
        .filter { !it.isOpen }
        .sortedByDescending { abs(it.realizedPnl) }

    val totalInvestedCost = openPositions.sumOf { it.investedCost }
    val totalCumulativeBoughtCost = positionsWithWeights.sumOf { it.totalBoughtCost }
    val totalBookUnrealizedPnl = openPositions.sumOf { it.bookUnrealizedPnl }
    val totalUnrealizedPnl = openPositions.sumOf { it.unrealizedPnl }
    val totalUnrealizedDenom = if (totalInvestedCost > PORTFOLIO_EPSILON) {
        totalInvestedCost
    } else {
        openPositions.sumOf { it.totalBoughtCost }
    }
    val totalUnrealizedReturnPct = if (totalUnrealizedDenom > PORTFOLIO_EPSILON) {
        (totalUnrealizedPnl / totalUnrealizedDenom) * 100.0
    } else {
        0.0
    }
    val totalRealizedPnl = positionsWithWeights.sumOf { it.realizedPnl }
    val totalCumulativePnl = totalBookUnrealizedPnl + totalRealizedPnl
    val totalCumulativeReturnPct = if (totalCumulativeBoughtCost > PORTFOLIO_EPSILON) {
        (totalCumulativePnl / totalCumulativeBoughtCost) * 100.0
    } else {
        0.0
    }
    val totalDailyPnl = positionsWithWeights.sumOf { it.dailyPnl }
    val totalDailyReturnPct = if (totalDailyBase > PORTFOLIO_EPSILON) {
        (totalDailyPnl / totalDailyBase) * 100.0
    } else {
        0.0
    }

    return PortfolioSummary(
        market = market,
        totalInvestedCost = totalInvestedCost,
        totalCumulativeBoughtCost = totalCumulativeBoughtCost,
        totalMarketValue = totalMarketValue,
        totalUnrealizedPnl = totalUnrealizedPnl,
        totalUnrealizedReturnPct = totalUnrealizedReturnPct,
        totalRealizedPnl = totalRealizedPnl,
        totalCumulativePnl = totalCumulativePnl,
        totalCumulativeReturnPct = totalCumulativeReturnPct,
        totalDailyPnl = totalDailyPnl,
        totalDailyReturnPct = totalDailyReturnPct,
        openPositions = openPositions,
        closedPositions = closedPositions,
        positionsBySymbol = positionsWithWeights.associateBy { it.symbol },
        allQuotesLoaded = allQuotesLoaded,
        costMethod = costMethod,
        sellOutcomesByTxId = sellOutcomesByTxId
    )
}

internal fun formatWithCommas(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "0"
    val neg = value < 0.0
    val absVal = abs(value)
    val factor = 10.0.pow(decimals)
    val scaled = (absVal * factor).roundToLong()
    val intPart = if (decimals > 0) scaled / factor.roundToLong() else scaled
    val fracPart = if (decimals > 0) scaled % factor.roundToLong() else 0L

    val intStr = intPart.toString()
    val sb = StringBuilder()
    val firstGroup = intStr.length % 3
    for (i in intStr.indices) {
        if (i > 0 && (i - firstGroup) % 3 == 0) sb.append(',')
        sb.append(intStr[i])
    }
    if (decimals > 0) {
        sb.append('.')
        val fracStr = fracPart.toString().padStart(decimals, '0')
        sb.append(fracStr)
    }
    val prefix = if (neg && scaled != 0L) "-" else ""
    return "$prefix$sb"
}

internal fun formatPortfolioCurrency(
    amount: Double,
    isTwMarket: Boolean,
    signed: Boolean = false
): String {
    if (!amount.isFinite()) return if (isTwMarket) "NT$0" else "$0.00"
    val decimals = if (isTwMarket) 0 else 2
    val factor = 10.0.pow(decimals)
    val scaled = (abs(amount) * factor).roundToLong()
    val sign = when {
        scaled == 0L -> ""
        amount < 0.0 -> "-"
        signed && amount > 0.0 -> "+"
        else -> ""
    }
    val prefix = if (isTwMarket) "NT$" else "$"
    return "$sign$prefix${formatWithCommas(abs(amount), decimals)}"
}

internal fun formatPortfolioUnitPrice(price: Double, isTwMarket: Boolean): String {
    if (!price.isFinite() || price <= 0.0) return "--"
    val prefix = if (isTwMarket) "" else "$"
    return "$prefix${formatWithCommas(price, 2)}"
}

internal fun formatPortfolioCostPrice(cost: Double, isTwMarket: Boolean): String {
    if (!cost.isFinite()) return "--"
    val prefix = if (isTwMarket) "" else "$"
    val scaled = (abs(cost) * 100.0).roundToLong()
    if (scaled == 0L) return "${prefix}0.00"
    return if (cost < 0.0) {
        "-${prefix}${formatWithCommas(abs(cost), 2)}"
    } else {
        "$prefix${formatWithCommas(cost, 2)}"
    }
}

internal fun formatPortfolioShares(shares: Double): String {
    if (!shares.isFinite()) return "0"
    val roundedInt = shares.roundToLong()
    if (abs(shares - roundedInt.toDouble()) < 1e-6) {
        return formatWithCommas(roundedInt.toDouble(), 0)
    }
    val raw = formatWithCommas(shares, 4)
    return raw.trimEnd('0').trimEnd('.')
}

internal fun formatPortfolioSignedPercent(pct: Double): String {
    if (!pct.isFinite()) return "0.00%"
    val scaled = (abs(pct) * 100.0).roundToLong()
    val sign = when {
        scaled == 0L -> ""
        pct > 0.0 -> "+"
        else -> "-"
    }
    return "$sign${formatWithCommas(abs(pct), 2)}%"
}

enum class PortfolioChartRange(
    val code: String,
    val label: String,
    val maxPoints: Int?,
    val isIntraday: Boolean = false
) {
    ONE_DAY("1D", "當天", null, isIntraday = true),
    FIVE_DAYS("5D", "當周", null, isIntraday = true),
    ONE_MONTH("1M", "當月", 22, isIntraday = false),
    SIX_MONTHS("6M", "半年", 130, isIntraday = false),
    ONE_YEAR("1Y", "一年", 252, isIntraday = false),
    ALL("ALL", "全部", null, isIntraday = false);

    companion object {
        fun fromCode(code: String?): PortfolioChartRange =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ONE_MONTH
    }
}

data class PortfolioIntradayBar(
    val epochSec: Long,
    val date: String,
    val timeHHmm: String,
    val price: Double
)

data class PortfolioIntradaySeries(
    val bars: List<PortfolioIntradayBar> = emptyList(),
    val previousClose: Double? = null
)

data class PortfolioValuePoint(
    val date: String,
    val marketValue: Double,
    val investedCost: Double,
    val unrealizedPnl: Double,
    val realizedPnl: Double,
    val cumulativePnl: Double,
    val returnPct: Double,
    val displayTime: String = date,
    val axisLabel: String = ""
)

data class PortfolioValueHistoryState(
    val market: String = "TW",
    val selectedRange: PortfolioChartRange = PortfolioChartRange.ONE_MONTH,
    val points: List<PortfolioValuePoint> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

private class ReplaySymbolLedger {
    var holdingShares: Double = 0.0
    var bookCostBasis: Double = 0.0
    var cycleNetCost: Double = 0.0
    var totalBoughtCost: Double = 0.0
    var realizedPnl: Double = 0.0
    var lastKnownPrice: Double = 0.0
}

private fun applyTradeTransactionToLedger(ledger: ReplaySymbolLedger, tx: TradeTransaction) {
    val qty = tx.shares
    val price = tx.price
    val fee = tx.fee.coerceAtLeast(0.0)
    when (tx.type) {
        TradeType.BUY -> {
            val txCost = qty * price + fee
            ledger.holdingShares += qty
            ledger.bookCostBasis += txCost
            ledger.cycleNetCost += txCost
            ledger.totalBoughtCost += txCost
            if (ledger.lastKnownPrice <= 0.0) {
                ledger.lastKnownPrice = price
            }
        }

        TradeType.SELL -> {
            val sellQty = minOf(qty, ledger.holdingShares)
            if (sellQty > PORTFOLIO_EPSILON) {
                val avgBeforeSell = if (ledger.holdingShares > PORTFOLIO_EPSILON) {
                    ledger.bookCostBasis / ledger.holdingShares
                } else 0.0
                val costRemoved = avgBeforeSell * sellQty
                val proceeds = sellQty * price - fee
                ledger.realizedPnl += (proceeds - costRemoved)
                ledger.holdingShares -= sellQty
                if (ledger.holdingShares <= PORTFOLIO_EPSILON) {
                    ledger.holdingShares = 0.0
                    ledger.bookCostBasis = 0.0
                    ledger.cycleNetCost = 0.0
                } else {
                    ledger.bookCostBasis = (ledger.bookCostBasis - costRemoved).coerceAtLeast(0.0)
                    ledger.cycleNetCost -= proceeds
                }
                if (ledger.lastKnownPrice <= 0.0) {
                    ledger.lastKnownPrice = price
                }
            }
        }
    }
}

private fun snapshotLedgersValuePoint(
    date: String,
    displayTime: String,
    axisLabel: String,
    symbols: List<String>,
    ledgers: Map<String, ReplaySymbolLedger>,
    useLiveQuote: Boolean,
    quotes: Map<String, StockQuote?>,
    costMethod: PortfolioCostMethod
): PortfolioValuePoint {
    var totalMarketValue = 0.0
    var totalInvestedCost = 0.0
    var totalBookCost = 0.0
    var totalRealizedPnl = 0.0
    var totalBoughtCost = 0.0

    for (sym in symbols) {
        val ledger = ledgers[sym] ?: continue
        val isOpen = ledger.holdingShares > PORTFOLIO_EPSILON
        val effectivePrice = if (useLiveQuote) {
            val live = quotes[sym]?.currentPrice?.takeIf { it.isFinite() && it > 0.0 }
            live ?: ledger.lastKnownPrice.takeIf { it > 0.0 }
                ?: (if (isOpen) ledger.bookCostBasis / ledger.holdingShares else 0.0)
        } else {
            ledger.lastKnownPrice.takeIf { it > 0.0 }
                ?: (if (isOpen) ledger.bookCostBasis / ledger.holdingShares else 0.0)
        }

        if (isOpen) {
            totalMarketValue += ledger.holdingShares * effectivePrice
            totalBookCost += ledger.bookCostBasis
            totalInvestedCost += when (costMethod) {
                PortfolioCostMethod.NET_BREAKEVEN -> ledger.cycleNetCost
                PortfolioCostMethod.WEIGHTED_AVERAGE -> ledger.bookCostBasis
            }
        }
        totalRealizedPnl += ledger.realizedPnl
        totalBoughtCost += ledger.totalBoughtCost
    }

    val totalBookUnrealized = totalMarketValue - totalBookCost
    val totalUnrealized = totalMarketValue - totalInvestedCost
    val totalCumulativePnl = totalBookUnrealized + totalRealizedPnl
    val returnPct = if (totalBoughtCost > PORTFOLIO_EPSILON) {
        (totalCumulativePnl / totalBoughtCost) * 100.0
    } else 0.0

    return PortfolioValuePoint(
        date = date,
        marketValue = totalMarketValue,
        investedCost = totalInvestedCost,
        unrealizedPnl = totalUnrealized,
        realizedPnl = totalRealizedPnl,
        cumulativePnl = totalCumulativePnl,
        returnPct = returnPct,
        displayTime = displayTime,
        axisLabel = axisLabel
    )
}

internal fun computePortfolioValueHistory(
    market: String,
    transactions: List<TradeTransaction>,
    priceHistoryBySymbol: Map<String, List<Pair<String, Double>>>,
    quotes: Map<String, StockQuote?>,
    todayDate: String,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN
): List<PortfolioValuePoint> {
    val marketTx = transactions
        .filter { it.market.equals(market, ignoreCase = true) }
        .mapNotNull { tx ->
            val sym = normalizePortfolioSymbol(tx.symbol, market)
            if (sym.isEmpty() || tx.shares <= PORTFOLIO_EPSILON || tx.price <= 0.0) null
            else tx.copy(symbol = sym)
        }
        .sortedWith(
            compareBy<TradeTransaction> { it.date }
                .thenBy { it.createdAtEpochSec }
                .thenBy { it.id }
        )

    if (marketTx.isEmpty()) return emptyList()

    val symbols = marketTx.map { it.symbol }.distinct()
    val firstTxDate = marketTx.first().date
    val endDate = if (todayDate >= marketTx.last().date) todayDate else marketTx.last().date

    // Build per-symbol date -> close maps and collect all relevant dates in [firstTxDate, endDate]
    val closeBySymbol = HashMap<String, Map<String, Double>>(symbols.size)
    val dateSet = LinkedHashSet<String>()
    val ledgers = HashMap<String, ReplaySymbolLedger>(symbols.size)

    for (sym in symbols) {
        val ledger = ReplaySymbolLedger()
        ledgers[sym] = ledger
        val rawSeries = priceHistoryBySymbol[sym].orEmpty()
        if (rawSeries.isNotEmpty()) {
            val map = HashMap<String, Double>(rawSeries.size)
            var latestBeforeFirstDate = ""
            var latestBeforeFirstPrice = 0.0
            for ((d, close) in rawSeries) {
                if (!close.isFinite() || close <= 0.0) continue
                map[d] = close
                if (d in firstTxDate..endDate) {
                    dateSet.add(d)
                } else if (d < firstTxDate && d >= latestBeforeFirstDate) {
                    latestBeforeFirstDate = d
                    latestBeforeFirstPrice = close
                }
            }
            closeBySymbol[sym] = map
            if (latestBeforeFirstPrice > 0.0) {
                ledger.lastKnownPrice = latestBeforeFirstPrice
            }
        } else {
            closeBySymbol[sym] = emptyMap()
        }
    }

    val txByDate = marketTx.groupBy { it.date }
    for (txDate in txByDate.keys) {
        dateSet.add(txDate)
    }
    if (todayDate >= firstTxDate) {
        dateSet.add(todayDate)
    }

    val sortedDates = dateSet.sorted()
    val result = ArrayList<PortfolioValuePoint>(sortedDates.size)

    for (date in sortedDates) {
        // 1. Apply all transactions occurring on this date
        txByDate[date]?.forEach { tx ->
            val ledger = ledgers[tx.symbol] ?: return@forEach
            applyTradeTransactionToLedger(ledger, tx)
        }

        // 2. Update prices from historical close
        for (sym in symbols) {
            val ledger = ledgers[sym] ?: continue
            val histClose = closeBySymbol[sym]?.get(date)
            if (histClose != null && histClose > 0.0) {
                ledger.lastKnownPrice = histClose
            }
        }

        result.add(
            snapshotLedgersValuePoint(
                date = date,
                displayTime = date,
                axisLabel = "",
                symbols = symbols,
                ledgers = ledgers,
                useLiveQuote = (date == todayDate),
                quotes = quotes,
                costMethod = costMethod
            )
        )
    }

    return result
}

internal fun computePortfolioIntradayValueHistory(
    market: String,
    transactions: List<TradeTransaction>,
    intradayBySymbol: Map<String, PortfolioIntradaySeries>,
    quotes: Map<String, StockQuote?>,
    todayDate: String,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN,
    isOneDay: Boolean
): List<PortfolioValuePoint> {
    val marketTx = transactions
        .filter { it.market.equals(market, ignoreCase = true) }
        .mapNotNull { tx ->
            val sym = normalizePortfolioSymbol(tx.symbol, market)
            if (sym.isEmpty() || tx.shares <= PORTFOLIO_EPSILON || tx.price <= 0.0) null
            else tx.copy(symbol = sym)
        }
        .sortedWith(
            compareBy<TradeTransaction> { it.date }
                .thenBy { it.createdAtEpochSec }
                .thenBy { it.id }
        )

    if (marketTx.isEmpty()) return emptyList()

    val symbols = marketTx.map { it.symbol }.distinct()
    val ledgers = HashMap<String, ReplaySymbolLedger>(symbols.size)
    val barsBySymbol = HashMap<String, List<PortfolioIntradayBar>>(symbols.size)

    var latestBarDate = ""
    for (sym in symbols) {
        val ledger = ReplaySymbolLedger()
        ledgers[sym] = ledger
        val series = intradayBySymbol[sym]
        val validBars = series?.bars
            ?.filter { it.price.isFinite() && it.price > 0.0 && it.date.isNotBlank() }
            ?.sortedBy { it.epochSec }
            .orEmpty()
        barsBySymbol[sym] = validBars
        val lastDateForSym = validBars.lastOrNull()?.date
        if (lastDateForSym != null && lastDateForSym > latestBarDate) {
            latestBarDate = lastDateForSym
        }
        val seedPrice: Double = series?.previousClose?.takeIf { it.isFinite() && it > 0.0 }
            ?: quotes[sym]?.previousClose?.toDouble()?.takeIf { it.isFinite() && it > 0.0 }
            ?: validBars.firstOrNull()?.price
            ?: quotes[sym]?.currentPrice?.takeIf { it.isFinite() && it > 0.0 }
            ?: 0.0
        if (seedPrice > 0.0) {
            ledger.lastKnownPrice = seedPrice
        }
    }

    if (latestBarDate.isBlank()) {
        // Fallback when no intraday bars were returned: emit a single live snapshot
        for (tx in marketTx) {
            ledgers[tx.symbol]?.let { applyTradeTransactionToLedger(it, tx) }
        }
        return listOf(
            snapshotLedgersValuePoint(
                date = todayDate,
                displayTime = "$todayDate 即時",
                axisLabel = "即時",
                symbols = symbols,
                ledgers = ledgers,
                useLiveQuote = true,
                quotes = quotes,
                costMethod = costMethod
            )
        )
    }

    // Collect merged timeline of (epochSec -> (date, timeHHmm, map[symbol -> price]))
    val barTimeMeta = HashMap<Long, Pair<String, String>>()
    val priceAtEpoch = HashMap<Long, MutableMap<String, Double>>()

    for (sym in symbols) {
        val symBars = barsBySymbol[sym].orEmpty()
        val filteredBars = if (isOneDay) {
            symBars.filter { it.date == latestBarDate }
        } else {
            symBars
        }
        for (bar in filteredBars) {
            if (bar.epochSec !in barTimeMeta) {
                barTimeMeta[bar.epochSec] = bar.date to bar.timeHHmm
            }
            priceAtEpoch.getOrPut(bar.epochSec) { HashMap() }[sym] = bar.price
        }
    }

    val sortedEpochs = barTimeMeta.keys.sorted()
    if (sortedEpochs.isEmpty()) return emptyList()

    val result = ArrayList<PortfolioValuePoint>(sortedEpochs.size + 1)
    var txCursor = 0

    // For 1D, apply all transactions up through max(latestBarDate, todayDate) so even trades logged
    // on a holiday/weekend still reflect current holdings across the latest trading session.
    val oneDayCutoffDate = if (todayDate > latestBarDate) todayDate else latestBarDate
    if (isOneDay) {
        while (txCursor < marketTx.size && marketTx[txCursor].date <= oneDayCutoffDate) {
            val tx = marketTx[txCursor++]
            ledgers[tx.symbol]?.let { applyTradeTransactionToLedger(it, tx) }
        }
    }

    for (epoch in sortedEpochs) {
        val (barDate, timeHHmm) = barTimeMeta[epoch] ?: continue

        if (!isOneDay) {
            while (txCursor < marketTx.size && marketTx[txCursor].date <= barDate) {
                val tx = marketTx[txCursor++]
                ledgers[tx.symbol]?.let { applyTradeTransactionToLedger(it, tx) }
            }
        }

        priceAtEpoch[epoch]?.forEach { (sym, px) ->
            ledgers[sym]?.lastKnownPrice = px
        }

        val displayTime = if (timeHHmm.isNotBlank()) "$barDate $timeHHmm" else barDate
        val axisLabel = when {
            isOneDay -> timeHHmm.ifBlank { barDate.takeLast(5) }
            barDate.length >= 10 -> "${barDate.substring(5, 7)}/${barDate.substring(8, 10)}"
            else -> barDate
        }
        result.add(
            snapshotLedgersValuePoint(
                date = barDate,
                displayTime = displayTime,
                axisLabel = axisLabel,
                symbols = symbols,
                ledgers = ledgers,
                useLiveQuote = false,
                quotes = quotes,
                costMethod = costMethod
            )
        )
    }

    // Apply any remaining transactions (e.g. entered on todayDate after latestBarDate)
    while (txCursor < marketTx.size) {
        val tx = marketTx[txCursor++]
        ledgers[tx.symbol]?.let { applyTradeTransactionToLedger(it, tx) }
    }

    // Append/sync final live point if live quotes reflect a newer value
    val hasAnyLiveQuote = symbols.any { (quotes[it]?.currentPrice ?: 0.0) > 0.0 }
    if (hasAnyLiveQuote) {
        val livePoint = snapshotLedgersValuePoint(
            date = todayDate,
            displayTime = "$todayDate 即時",
            axisLabel = if (isOneDay) "即時" else {
                if (todayDate.length >= 10) "${todayDate.substring(5, 7)}/${todayDate.substring(8, 10)}" else todayDate
            },
            symbols = symbols,
            ledgers = ledgers,
            useLiveQuote = true,
            quotes = quotes,
            costMethod = costMethod
        )
        val last = result.lastOrNull()
        val valueDiff = if (last != null) abs(livePoint.marketValue - last.marketValue) else Double.POSITIVE_INFINITY
        val costDiff = if (last != null) abs(livePoint.investedCost - last.investedCost) else Double.POSITIVE_INFINITY
        if (last == null || valueDiff >= 0.01 || costDiff >= 0.01) {
            result.add(livePoint)
        }
    }

    return result
}

internal fun filterPortfolioValuePointsByRange(
    points: List<PortfolioValuePoint>,
    range: PortfolioChartRange
): List<PortfolioValuePoint> {
    val limit = range.maxPoints ?: return points
    if (points.size <= limit) return points
    return points.takeLast(limit)
}

internal fun formatPortfolioCompactCurrency(value: Double, isTwMarket: Boolean): String {
    if (!value.isFinite()) return if (isTwMarket) "0" else "$0"
    val neg = value < 0.0
    val absVal = abs(value)
    val sign = if (neg && absVal >= 0.5) "-" else ""
    return if (isTwMarket) {
        when {
            absVal >= 100_000_000.0 -> "${sign}${formatWithCommas(absVal / 100_000_000.0, 2)}億"
            absVal >= 10_000.0 -> {
                val wan = absVal / 10_000.0
                val decimals = if (wan >= 100.0) 0 else 1
                "${sign}${formatWithCommas(wan, decimals)}萬"
            }
            else -> "${sign}${formatWithCommas(absVal, 0)}"
        }
    } else {
        when {
            absVal >= 1_000_000.0 -> "${sign}$${formatWithCommas(absVal / 1_000_000.0, 2)}M"
            absVal >= 10_000.0 -> "${sign}$${formatWithCommas(absVal / 1_000.0, 1)}K"
            absVal >= 1_000.0 -> "${sign}$${formatWithCommas(absVal / 1_000.0, 2)}K"
            else -> "${sign}$${formatWithCommas(absVal, 0)}"
        }
    }
}
