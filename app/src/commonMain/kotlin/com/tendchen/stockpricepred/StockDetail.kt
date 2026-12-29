package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

expect fun currentEpochSeconds(): Long

expect fun shouldRecordVisit(): Boolean

expect fun visitPlatformKey(): String

expect fun platformDisplayName(): String

enum class DetailTab(val title: String) {
    TRADING("交易面"),
    TECHNICAL("技術面"),
    FUNDAMENTAL("基本面"),
    NEWS("消息面")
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

enum class IntradaySession(val label: String) {
    PRE_MARKET("盤前"),
    REGULAR("盤中"),
    POST_MARKET("盤後"),
    OVERNIGHT("夜盤")
}

data class IntradayPoint(
    val timestampSec: Long,
    val timeLabel: String,
    val price: Double,
    val vwap: Double,
    val volume: Double,
    val session: IntradaySession = IntradaySession.REGULAR
)

data class StockDetail(
    val symbol: String,
    val isTwMarket: Boolean,
    val referencePrice: Double? = null,
    val openPrice: Double? = null,
    val dayHigh: Double? = null,
    val dayLow: Double? = null,
    val limitUpPrice: Double? = null,
    val limitDownPrice: Double? = null,
    val totalVolume: Long? = null,
    val innerVolume: Long? = null,
    val outerVolume: Long? = null,
    val innerPercent: Double? = null,
    val outerPercent: Double? = null,
    val avgPrice: Double? = null,
    val amplitudePercent: Double? = null,
    val intradayPoints: List<IntradayPoint> = emptyList(),
    val recentTrades: List<TradeTick> = emptyList(),
    val orderBook: TwOrderBook? = null,
    val priceVolumes: List<PriceVolumeLevel> = emptyList(),
    val extendedSessionLabel: String? = null,
    val extendedPrice: Double? = null,
    val extendedChange: Double? = null,
    val extendedPercentChange: Double? = null,
    val extendedTime: String? = null,
    val regularClosePrice: Double? = null,
    val overnightTrackHigh: Double? = null,
    val overnightTrackLow: Double? = null,
    val overnightTrackCount: Int = 0,
    val latestPrice: Double? = null,
    val latestPriceTime: String? = null,
    val regularSessionEndMin: Int? = null,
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
    val label: String,       // e.g. "24Q1", "2024", "27Q1估"
    val periodDate: String,  // e.g. "2024-03-31"
    val value: Double,
    val isEstimate: Boolean = false,
    val estimateLow: Double? = null,
    val estimateHigh: Double? = null,
    val analystCount: Int? = null,
    val yoyGrowthPct: Double? = null
)

data class AnnualEpsSummary(
    val year: Int,
    val totalEps: Double,
    val quarterCount: Int,
    val periodEndDate: String = "",
    val isFiscalYear: Boolean = false,
    val isEstimate: Boolean = false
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
    val accountsReceivables: List<FundamentalMetricPoint> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class VisitStats(
    val date: String = "",
    val dailyCount: Long = 0L,
    val totalCount: Long = 0L,
    val webDailyCount: Long = 0L,
    val webTotalCount: Long = 0L,
    val appDailyCount: Long = 0L,
    val appTotalCount: Long = 0L,
    val onlineCount: Long? = null,
    val webOnlineCount: Long = 0L,
    val appOnlineCount: Long = 0L,
    val hasPlatformBreakdown: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

enum class AfterHoursDetailType {
    INSTITUTIONAL,
    MAIN_FORCE,
    MARGIN_SHORT,
    BROKERS,
    CALENDAR
}

data class InstitutionalDayRecord(
    val date: String,
    val displayDate: String,
    val foreignBuyLots: Long,
    val foreignSellLots: Long,
    val foreignNetLots: Long,
    val foreignHoldPercent: Double? = null,
    val trustBuyLots: Long,
    val trustSellLots: Long,
    val trustNetLots: Long,
    val dealerBuyLots: Long,
    val dealerSellLots: Long,
    val dealerNetLots: Long,
    val totalBuyLots: Long,
    val totalSellLots: Long,
    val totalNetLots: Long,
    val closePrice: Double? = null,
    val changePercent: Double? = null,
    val volumeLots: Long? = null
)

data class MainForceDayRecord(
    val date: String,
    val displayDate: String,
    val netLots: Long,
    val overbuyLots: Long = 0L,
    val oversellLots: Long = 0L,
    val tradeVolumeRate: Double? = null,
    val closePrice: Double? = null,
    val changePercent: Double? = null
)

data class BrokerTradeRecord(
    val rank: Int,
    val brokerName: String,
    val buyLots: Long,
    val sellLots: Long,
    val netLots: Long,
    val volumeSharePercent: Double,
    val nextDayFlipCount: Int = 0,
    val buyAppearances: Int = 0
) {
    val isDetectedShortFlipper: Boolean
        get() = nextDayFlipCount >= 2 &&
            buyAppearances >= 2 &&
            (nextDayFlipCount.toDouble() / buyAppearances.toDouble()) >= 0.5
}

data class DayTradeRatioRecord(
    val date: String,
    val displayDate: String,
    val dayTradeLots: Long,
    val totalVolumeLots: Long? = null,
    val dayTradeRatioPercent: Double? = null,
    val buyAmount: Double = 0.0,
    val sellAmount: Double = 0.0,
    val shortSellSuspended: Boolean = false
)

enum class FlipperRiskLevel(val label: String) {
    LOW("偏低"),
    MODERATE("留意賣壓"),
    HIGH("賣壓警示")
}

data class BrokerFlipperMatch(
    val brokerName: String,
    val latestNetBuyLots: Long,
    val volumeSharePercent: Double,
    val nextDayFlipCount: Int,
    val buyAppearances: Int
)

data class OvernightFlipperSummary(
    val latestDate: String,
    val analyzedDays: Int,
    val flipperBuyers: List<BrokerFlipperMatch>,
    val totalFlipperBuyLots: Long,
    val totalFlipperVolumeSharePct: Double,
    val riskLevel: FlipperRiskLevel,
    val summary: String
)

enum class CalendarEventCategory(val label: String) {
    SHAREHOLDERS_MEETING("股東會"),
    EX_DIVIDEND("除息"),
    EX_RIGHTS("除權"),
    CASH_INCREASE_EX_RIGHTS("現增除權"),
    CASH_INCREASE_PAYMENT("現增繳款"),
    CASH_INCREASE_LISTING("現增上市"),
    EX_RIGHTS_LISTING("除權上市")
}

data class StockCalendarEvent(
    val date: String,
    val category: CalendarEventCategory,
    val title: String,
    val detail: String = ""
)

data class MarginShortDayRecord(
    val date: String,
    val displayDate: String,
    val marginBuyLots: Long = 0L,
    val marginSellLots: Long = 0L,
    val marginCashRepaymentLots: Long = 0L,
    val marginChangeLots: Long,
    val marginBalanceLots: Long,
    val marginLimitLots: Long = 0L,
    val shortBuyLots: Long = 0L,
    val shortSellLots: Long = 0L,
    val shortCashRepaymentLots: Long = 0L,
    val shortChangeLots: Long,
    val shortBalanceLots: Long,
    val offsetLots: Long = 0L,
    val closePrice: Double? = null,
    val changePercent: Double? = null
) {
    val marginUsagePercent: Double?
        get() = if (marginLimitLots > 0L) (marginBalanceLots.toDouble() / marginLimitLots.toDouble()) * 100.0 else null

    val shortMarginRatioPercent: Double?
        get() = if (marginBalanceLots > 0L) (shortBalanceLots.toDouble() / marginBalanceLots.toDouble()) * 100.0 else null
}

data class AfterHoursData(
    val symbol: String,
    val institutionalDays: List<InstitutionalDayRecord> = emptyList(),
    val mainForceDays: List<MainForceDayRecord> = emptyList(),
    val mainForce20DaySum: Long = 0L,
    val marginShortDays: List<MarginShortDayRecord> = emptyList(),
    val brokerDate: String = "",
    val brokerTotalVolumeLots: Long = 0L,
    val topBrokers: List<BrokerTradeRecord> = emptyList(),
    val dayTradeDays: List<DayTradeRatioRecord> = emptyList(),
    val overnightFlipperSummary: OvernightFlipperSummary? = null,
    val calendarEvents: List<StockCalendarEvent> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class StockNewsItem(
    val title: String,
    val summary: String,
    val link: String,
    val publishedAt: String,
    val source: String = ""
)

data class StockNewsData(
    val symbol: String,
    val items: List<StockNewsItem> = emptyList(),
    val analystArticles: List<StockNewsItem> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

data class NewsArticleContent(
    val url: String,
    val title: String,
    val source: String = "",
    val publishedAt: String = "",
    val paragraphs: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class AnalystTrendPeriod(
    val period: String,
    val strongBuy: Int,
    val buy: Int,
    val hold: Int,
    val sell: Int,
    val strongSell: Int
) {
    val total: Int get() = strongBuy + buy + hold + sell + strongSell
}

data class AnalystRatingEvent(
    val date: String,
    val firm: String,
    val action: String,
    val fromGrade: String = "",
    val toGrade: String = "",
    val priceTargetAction: String = "",
    val priorPriceTarget: Double? = null,
    val currentPriceTarget: Double? = null
)

data class AnalystTargetSummary(
    val currentPrice: Double? = null,
    val targetLow: Double? = null,
    val targetMean: Double? = null,
    val targetMedian: Double? = null,
    val targetHigh: Double? = null,
    val numberOfAnalysts: Int? = null,
    val recommendationMean: Double? = null,
    val recommendationKey: String = ""
)

data class QuarterlyConsensusEstimate(
    val period: String,                  // "0q" (當季待公布), "+1q" (下一季)
    val endDate: String,                 // e.g. "2027-01-31"
    val label: String,                   // e.g. "27Q1估"
    val epsAvg: Double? = null,
    val epsLow: Double? = null,
    val epsHigh: Double? = null,
    val epsAnalysts: Int? = null,
    val epsGrowthPct: Double? = null,
    val revenueAvg: Double? = null,
    val revenueLow: Double? = null,
    val revenueHigh: Double? = null,
    val revenueAnalysts: Int? = null,
    val revenueGrowthPct: Double? = null
) {
    val hasEps: Boolean get() = epsAvg != null && epsAvg.isFinite()
    val hasRevenue: Boolean get() = revenueAvg != null && revenueAvg.isFinite() && revenueAvg > 0.0
}

data class AnalystInsightsData(
    val symbol: String,
    val trendPeriods: List<AnalystTrendPeriod> = emptyList(),
    val targetSummary: AnalystTargetSummary? = null,
    val recentRatings: List<AnalystRatingEvent> = emptyList(),
    val quarterlyEstimates: List<QuarterlyConsensusEstimate> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
) {
    val hasAnyData: Boolean
        get() = trendPeriods.any { it.total > 0 } ||
            (targetSummary != null && (targetSummary.targetMean != null || targetSummary.targetHigh != null || targetSummary.targetLow != null)) ||
            recentRatings.isNotEmpty() ||
            quarterlyEstimates.any { it.hasEps || it.hasRevenue }
}

enum class SectorBoard(
    val code: String,
    val label: String,
    val isTwMarket: Boolean
) {
    TW_LISTED("TW_LISTED", "上市類股", true),
    TW_OTC("TW_OTC", "上櫃類股", true),
    US_SECTORS("US_SECTORS", "美股類股", false);

    companion object {
        fun fromCode(code: String): SectorBoard =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: TW_LISTED
    }
}

data class SectorPerformanceItem(
    val code: String,
    val name: String,
    val price: Double,
    val change: Double,
    val percentChange: Double
)

data class MarketSectorsData(
    val isTwMarket: Boolean,
    val board: SectorBoard = if (isTwMarket) SectorBoard.TW_LISTED else SectorBoard.US_SECTORS,
    val sectors: List<SectorPerformanceItem> = emptyList(),
    val lastUpdated: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)
