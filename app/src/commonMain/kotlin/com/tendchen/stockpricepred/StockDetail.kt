package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

expect fun currentEpochSeconds(): Long

expect fun shouldRecordWebVisit(): Boolean

expect fun platformDisplayName(): String

enum class DetailTab(val title: String) {
    TRADING("交易面"),
    TECHNICAL("技術面"),
    FUNDAMENTAL("基本面")
}

data class TradeTick(
    val time: String,
    val price: Double,
    val volume: Double,
    val isLots: Boolean
)

data class OrderBookLevel(
    val level: Int,
    val price: Double?,
    val priceLabel: String,
    val volume: Long
)

data class TwOrderBook(
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>
)

data class PriceVolumeLevel(
    val price: Double,
    val priceLabel: String,
    val volumeLots: Long
)

data class StockDetail(
    val symbol: String,
    val isTwMarket: Boolean,
    val referencePrice: Double? = null,
    val recentTrades: List<TradeTick> = emptyList(),
    val orderBook: TwOrderBook? = null,
    val priceVolumes: List<PriceVolumeLevel> = emptyList(),
    val lastUpdated: String = "",
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class TechnicalPoint(
    val date: String,
    val close: Double,       // 日均線 (1MA / 收盤價)
    val ma5: Double?,        // 周均線 (5MA)
    val ma20: Double?,       // 月均線 (20MA)
    val volume: Double,      // 台股為張數、美股為股數
    val rsi14: Double?,      // 14日 RSI (0~100)
    val isUp: Boolean,
    val open: Double = close,
    val high: Double = close,
    val low: Double = close,
    val k9: Double? = null,  // 9日 KD 指標 K 值 (0~100)
    val d9: Double? = null   // 9日 KD 指標 D 值 (0~100)
)

data class TechnicalData(
    val symbol: String,
    val isTwMarket: Boolean,
    val points: List<TechnicalPoint> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class MonthlyRevenuePoint(
    val year: Int,
    val month: Int,          // 1..12
    val revenue: Double      // 原始金額 (TWD)
)

data class FundamentalMetricPoint(
    val label: String,       // e.g. "24Q1", "2024"
    val periodDate: String,  // e.g. "2024-03-31"
    val value: Double
)

data class AnnualEpsSummary(
    val year: Int,
    val totalEps: Double,
    val quarterCount: Int
)

data class DividendPayout(
    val exDate: String,
    val cashDividend: Double,
    val stockDividend: Double = 0.0
)

data class AnnualDividendSummary(
    val year: Int,
    val cashDividend: Double,
    val stockDividend: Double = 0.0,
    val payoutCount: Int = 1,
    val payouts: List<DividendPayout> = emptyList()
) {
    val totalDividend: Double get() = cashDividend + stockDividend
}

data class FundamentalData(
    val symbol: String,
    val isTwMarket: Boolean,
    val currency: String = "TWD",
    val monthlyRevenues: List<MonthlyRevenuePoint> = emptyList(),
    val quarterlyRevenues: List<FundamentalMetricPoint> = emptyList(),
    val grossMargins: List<FundamentalMetricPoint> = emptyList(),
    val epsSeries: List<FundamentalMetricPoint> = emptyList(),
    val annualEpsSummaries: List<AnnualEpsSummary> = emptyList(),
    val annualDividends: List<AnnualDividendSummary> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class VisitStats(
    val date: String = "",
    val dailyCount: Long = 0L,
    val totalCount: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)
