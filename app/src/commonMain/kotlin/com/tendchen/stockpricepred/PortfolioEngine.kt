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
    val weightPct: Double = 0.0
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
    val allQuotesLoaded: Boolean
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
 * Calculates moving weighted average cost, unrealized/realized/cumulative P&L,
 * and exact intraday (daily) P&L for all symbols in a given market ("US" or "TW").
 *
 * Daily P&L accounts for same-day buys & sells accurately:
 *   dailyPnl = (currentValue + todaySellProceeds) - (startOfDayShares * prevClose + todayBuyCost)
 */
internal fun calculatePortfolioSummary(
    market: String,
    transactions: List<TradeTransaction>,
    quotes: Map<String, StockQuote?>,
    todayDate: String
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
            allQuotesLoaded = true
        )
    }

    val groupedBySymbol = marketTxs.groupBy { normalizePortfolioSymbol(it.symbol, market) }
    val rawPositions = mutableListOf<StockPositionSummary>()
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
        var costBasis = 0.0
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
                    costBasis += txCost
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
                        val avgBeforeSell = if (holdingShares > PORTFOLIO_EPSILON) costBasis / holdingShares else 0.0
                        val costRemoved = avgBeforeSell * sellQty
                        val proceeds = sellQty * price - fee
                        realizedPnl += (proceeds - costRemoved)
                        holdingShares -= sellQty
                        if (holdingShares <= PORTFOLIO_EPSILON) {
                            holdingShares = 0.0
                            costBasis = 0.0
                        } else {
                            costBasis = (costBasis - costRemoved).coerceAtLeast(0.0)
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

        val averageCost = if (holdingShares > PORTFOLIO_EPSILON) costBasis / holdingShares else 0.0
        val quote = quotes[symbol]
        val hasLiveQuote = quote != null && quote.currentPrice > 0.0
        if (holdingShares > PORTFOLIO_EPSILON && !hasLiveQuote) {
            allQuotesLoaded = false
        }

        val currentPrice = if (hasLiveQuote) quote.currentPrice else averageCost
        val prevClose = when {
            hasLiveQuote && quote.previousClose > 0f -> quote.previousClose.toDouble()
            hasLiveQuote -> (quote.currentPrice - quote.change).takeIf { it > 0.0 } ?: quote.currentPrice
            else -> currentPrice
        }

        val marketValue = holdingShares * currentPrice
        val unrealizedPnl = if (holdingShares > PORTFOLIO_EPSILON) marketValue - costBasis else 0.0
        val unrealizedReturnPct = if (costBasis > PORTFOLIO_EPSILON) (unrealizedPnl / costBasis) * 100.0 else 0.0
        val cumulativePnl = unrealizedPnl + realizedPnl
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
                investedCost = costBasis,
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
                transactionCount = ordered.size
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
    val totalUnrealizedPnl = openPositions.sumOf { it.unrealizedPnl }
    val totalUnrealizedReturnPct = if (totalInvestedCost > PORTFOLIO_EPSILON) {
        (totalUnrealizedPnl / totalInvestedCost) * 100.0
    } else {
        0.0
    }
    val totalRealizedPnl = positionsWithWeights.sumOf { it.realizedPnl }
    val totalCumulativePnl = totalUnrealizedPnl + totalRealizedPnl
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
        allQuotesLoaded = allQuotesLoaded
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
